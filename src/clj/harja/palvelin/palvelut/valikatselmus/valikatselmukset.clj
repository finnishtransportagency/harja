(ns harja.palvelin.palvelut.valikatselmus.valikatselmukset
  (:require [harja.fmt :as fmt]
            [taoensso.timbre :as log]
            [clojure.string :as string]
            [clojure.java.jdbc :as jdbc]
            [specql.core :refer [columns]]
            [slingshot.slingshot :refer [throw+]]
            [com.stuartsierra.component :as component]

            [harja.pvm :as pvm]
            [harja.tyokalut.functor :refer [fmap]]
            [harja.tyokalut.yleiset :refer [round2] :as yleiset]

            [harja.domain.urakka :as urakka]
            [harja.domain.oikeudet :as oikeudet]
            [harja.domain.lupaus-domain :as lupaus-domain]
            [harja.domain.muokkaustiedot :as muokkaustiedot]
            [harja.domain.kulut.valikatselmus :as valikatselmus]
            [harja.domain.valikatselmus :as valikatselmus-domain]
            [harja.domain.kulut.kustannusten-seuranta :as kustannusten-seuranta]

            [harja.kyselyt.urakat :as q-urakat]
            [harja.kyselyt.kulut :as kulut-kyselyt]
            [harja.kyselyt.konversio :as konversio]
            [harja.kyselyt.indeksit :as indeksi-kyselyt]
            [harja.kyselyt.paatos-kyselyt :as paatos-kyselyt]
            [harja.kyselyt.valikatselmus :as valikatselmus-q]
            [harja.kyselyt.rahavaraukset :as rahavaraus-kyselyt]
            [harja.kyselyt.jarjestelman-tila :as jarjestelma-kyselyt]
            [harja.kyselyt.budjettisuunnittelu :as budjettisuunnittelu-q]

            [harja.palvelin.palvelut.indeksit :as indeksipalvelu]
            [harja.palvelin.palvelut.toteumat :as toteumat-palvelu]
            [harja.palvelin.palvelut.valikatselmus.apurit :as v-apurit]
            [harja.palvelin.palvelut.kulut.paatos-apurit :as paatos-apurit]
            [harja.palvelin.palvelut.muutos.muutos-palvelu :as muutos-palvelu]
            [harja.palvelin.palvelut.lupaus.lupaus-palvelu :as lupaus-palvelu]
            [harja.palvelin.palvelut.laadunseuranta :as laadunseuranta-palvelu]
            [harja.palvelin.palvelut.valikatselmus.paatosnakyvyyskone :as paatoskone]
            [harja.palvelin.komponentit.http-palvelin :refer [julkaise-palvelu poista-palvelut]]
            [harja.palvelin.komponentit.pdf-vienti :as pdf-vienti]
            [harja.palvelin.palvelut.kulut.kustannusten-seuranta :as kustannusten-seuranta-palvelu]))

(defn hoitokaudet-vektorimuotoon
  "Muuntaa hoitokaudet {:alkupvm .. :loppupvm ..} -muodosta vektoreiksi [alkupvm loppupvm],
   missä loppupvm on hoitokauden viimeinen sekunti (alkuperäinen loppupvm + 24h - 1s)."
  [hoitokaudet]
  (mapv (fn [{:keys [alkupvm loppupvm]}]
          [alkupvm loppupvm])
    hoitokaudet))

(defn heita-virhe [viesti]
  (throw+ viesti))

(defn tarkista-valikatselmusten-urakkatyyppi [urakka toimenpide]
  (let [toimenpide-teksti (case toimenpide
                            :paatos "Urakan päätöksiä"
                            :tavoitehinnan-oikaisu "Tavoitehinnan oikaisuja"
                            :kattohinnan-oikaisu "Kattohinnan oikaisuja")]
    (when-not (= "teiden-hoito" (:tyyppi urakka))
      (throw+ {:type "Error"
               :virheet {:koodi "ERROR" :viesti (str toimenpide-teksti " saa tehdä ainoastaan teiden hoitourakoille")}}))))

(defn oikaistu-tavoitehinta-vuodelle [db urakka-id hoitokauden-alkuvuosi]
  (:tavoitehinta-oikaistu
    (budjettisuunnittelu-q/budjettitavoite-vuodelle db urakka-id hoitokauden-alkuvuosi)))

(defn tarkista-kattohinta-suurempi-kuin-tavoitehinta [db urakka-id hoitokauden-alkuvuosi uusi-kattohinta]
  (let [oikaistu-tavoitehinta (oikaistu-tavoitehinta-vuodelle db urakka-id hoitokauden-alkuvuosi)]
    (when-not oikaistu-tavoitehinta
      (throw+ {:type "Error"
               :virheet {:koodi "ERROR" :viesti "Oikaistua tavoitehintaa ei ole saatavilla, joten uutta kattohintaa ei voida asettaa"}}))
    (when-not (>= uusi-kattohinta oikaistu-tavoitehinta)
      (throw+ {:type "Error"
               :virheet {:koodi "ERROR" :viesti "Kattohinnan täytyy olla suurempi kuin tavoitehinta"}}))))

(defn hae-hoitovuoden-indeksiluvut [db urakkaid hoitovuosi]
  (let [;; Palauttaa indeksit kuukausinumeroilla
        indeksit (indeksi-kyselyt/hae-urakan-hoitovuoden-indeksit-kuukausinimilla db {:urakkaid urakkaid
                                                                                      :vuosi hoitovuosi})
        ;; Muokataan kuukausinumerot kuukausien nimiksi
        indeksiluvut (map (fn [rivi]
                            (let [kuukausinimi (pvm/kk-pitka-fmt (:kuukausi rivi))]
                              (-> rivi
                                (assoc :kuukausi (str (:vuosi rivi) " " kuukausinimi))
                                (dissoc :vuosi))))
                       indeksit)]
    indeksiluvut))

#_(defn- hae-hoitovuoden-lopun-tavoitehinta [db urakkaid valittu-hoitovuosi urakan-alkuvuosi]
  (when (< urakan-alkuvuosi 2024)
    (valikatselmus-q/hae-hoitokauden-lopun-indeksikorjaamaton-tavoitehinta
      db {:urakka-id urakkaid
          :hoitokauden-alkuvuosi valittu-hoitovuosi})))

(defn- hae-hoitovuoden-alun-tavoitehinta-ilman-indeksitarkistuksia [db urakkaid valittu-hoitovuosi]
  (valikatselmus-q/hae-hoitokauden-alun-indeksikorjaamaton-tavoitehinta
    db {:urakka-id urakkaid
        :hoitokauden-alkuvuosi valittu-hoitovuosi}))

(defn maarita-hv-lopun-tavoitehinta
  "Useimmat päätökset vaativat tietää hoitovuoden lopun tavoitehinnan.
  Sitä ei ole ikävä kyllä tallennettu kantaan valmiiksi.
  Tällä helpperillä määrittetään hoitovuoden lopun tavoitehinta, jossa on mukana indeksikorjauspäätöksen vaikutus, mikäli päätös on tehty.

  Budjettitavoite-vuodelle parametrin sisältämä tavoitehinta-oikaistu arvo sisältää mahdolliset tavoitehinnan oikaisut,
  joita on tehty 2024 ja sitä aemmin alkaneille urakoille."
  [db kayttaja hoitokauden-alkuvuosi valittu-hoitokausi urakka-id urakan-alkuvuosi budjettitavoite-vuodelle
   & [hoitovuoden-alun-tavoitehinta-ilman-indeksikorjausta]]
  (let [urakan-parametrit (first (q-urakat/hae-urakan-parametrit db {:urakkaid urakka-id}))
        ;; Haetaan pysyvät muutokset, jotka vaikuttavat tähän hoitovuoteen
        ;; Haetaan indeksikorjauksen vaatimat tavoitehinnan muutokset
        kirjallisesti-sovitut-muutokset (:kirjallisesti-sovitut-muutokset budjettitavoite-vuodelle)

        ;; Muutosten aiheuttamat muutokset tavoitehinnassa
        muutos-rahavaraukset (rahavaraus-kyselyt/muutosten-rahavaraukset db urakka-id hoitokauden-alkuvuosi)
        ;; Hae kaikki tehtävä ja määrämuutokset - jos ne on urakalla käytössä
        ;; Määrämuutosten hakeminen on superhidasta, kun urakalla on paljon toteumia.
        ;; Joten vältetään sitä, jos mahdollista.
        tehtava-ja-maaramuutokset (when (:muutosten_hallinta urakan-parametrit)
                                    (muutos-palvelu/hae-tehtava-maaramuutokset db kayttaja
                                      {:urakka-id urakka-id
                                       :laskenta-automatiikka? true
                                       :hoitokaudet (hoitokaudet-vektorimuotoon (q-urakat/hae-urakan-hoitokaudet db urakka-id))
                                       :valittu-hoitokausi valittu-hoitokausi}))
        rahavarausmuutos-summa (or (:tavoitehinnan-muutos (last muutos-rahavaraukset)) 0)
        tehtava-ja-maaramuutos-summa (if tehtava-ja-maaramuutokset
                                       (reduce + 0 (keep :tavoitehinnan_muutos tehtava-ja-maaramuutokset))
                                       0)
        taman-vuoden-muutokset-summa (+ (or kirjallisesti-sovitut-muutokset 0) (or tehtava-ja-maaramuutos-summa 0) (or rahavarausmuutos-summa 0))
        taman-vuoden-muutokset-summa (or taman-vuoden-muutokset-summa 0)

        ;; 2025 vuodesta eteenpäin on käytössä vuosittaiset muutoset/pysyvät muutokset
        muutosvaikutus (if (>= 2024 urakan-alkuvuosi) 0 taman-vuoden-muutokset-summa)

        ;; Urakan alkuvuodesta 2025 eteenpäin myös arvonvähennykset vaikuttavat tavoiteintaan. Ja -26 hoitovuodesta eteenpäin myös vanhemmilla urakoilla
        ;; Haetaan siis tavoitehintaan vaikuttavat arvonvähennykset
        tavoitehintaan-vaikuttavat-arvonvahennykset
        (valikatselmus-q/hae-tavoitehintaan-vaikuttavat-arvonvahennykset db {:urakka-id urakka-id
                                                                             :alkupvm (first valittu-hoitokausi)
                                                                             :loppupvm (second valittu-hoitokausi)
                                                                             :hoitokauden-alkuvuosi hoitokauden-alkuvuosi})
        arvonvahennykset-yht (apply + (map #(:maara %) tavoitehintaan-vaikuttavat-arvonvahennykset))
        ;; Jos hv lopun tavoitehinta halutaan laskea ilman hoitovuoden alun indeksikorjausta, niin lasketaan se erikseen
        ;; Tämä pätee vain vanhoille urakoille. Uudemmille (-25 tai uudemmat) lasketaan erikseen muutenkin
        hv-lopun-tavoitehinta-ilman-indeksikorjausta (when hoitovuoden-alun-tavoitehinta-ilman-indeksikorjausta
                                                       (+ hoitovuoden-alun-tavoitehinta-ilman-indeksikorjausta (:oikaisut-summa budjettitavoite-vuodelle)))

        hoitovuoden-lopun-tavoitehinta-ilman-indeksikorjausta (+ (or hv-lopun-tavoitehinta-ilman-indeksikorjausta
                                                                   (:tavoitehinta-oikaistu budjettitavoite-vuodelle)
                                                                   0)
                                                                muutosvaikutus
                                                                arvonvahennykset-yht)]
    ;; Joissakin tilanteissa saadaan kolme desimaalia, joka on euroissa hieman ongelmallista
    (bigdec (round2 2 hoitovuoden-lopun-tavoitehinta-ilman-indeksikorjausta))))

(defn maarita-hv-lopun-tavoitehinta-indeksipaatoksella
  "Useimmat päätökset vaativat tietää hoitovuoden lopun tavoitehinnan.
  Sitä ei ole ikävä kyllä tallennettu kantaan valmiiksi.
   Tällä helpperillä määrittetään hoitovuoden lopun tavoitehinta, jossa on mukana indeksikorjauspäätöksen vaikutus, aina.
  (Joskus aiemmin vaadittiin indeksikorjauspäätös. Uusin versio ei enää vaadi päätöstä)

  Budjettitavoite-vuodelle parametrin sisältämä tavoitehinta-oikaistu arvo sisältää mahdolliset tavoitehinnan oikaisut,
  joita on tehty 2024 ja sitä aemmin alkaneille urakoille."
  [db kayttaja hoitokauden-alkuvuosi valittu-hoitokausi urakka-id urakan-alkuvuosi budjettitavoite-vuodelle hoitovuoden-lopun-indeksikorjaus-summa]
  (let [indeksikorjaamaton-tavoitehinta (maarita-hv-lopun-tavoitehinta db kayttaja hoitokauden-alkuvuosi valittu-hoitokausi urakka-id urakan-alkuvuosi budjettitavoite-vuodelle)
        hoitovuoden-lopun-tavoitehinta (+ indeksikorjaamaton-tavoitehinta (or hoitovuoden-lopun-indeksikorjaus-summa 0))]
    ;; Joissakin tilanteissa saadaan kolme desimaalia, joka on euroissa hieman ongelmallista
    (bigdec (round2 2 hoitovuoden-lopun-tavoitehinta))))

(defn laske-hoitovuoden-lopun-indeksikorjaus [urakan-alkuvuosi hoitokauden-indeksikuukaudet alkuperainen-pisteluku
                                              tavoitehinnan-oikaisut-summa hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta]
  ;; Varmistetaan, että indeksikorjausta, ei tehdä ennenkuin 2024 ja sitä myöhemmille urakoille
  (if (>= urakan-alkuvuosi 2024)
    (let [;; Laske pistelukujen muutos
          pisteet (apply + (map #(round2 1 (:indeksiluku %)) hoitokauden-indeksikuukaudet))
          piste-keskiarvo (if-not (empty? hoitokauden-indeksikuukaudet)
                            (round2 1 (/ pisteet (count hoitokauden-indeksikuukaudet)))
                            0)
          alkuperainen-pisteluku (or alkuperainen-pisteluku 0)

          muutos-prosentteina (v-apurit/laske-muutos-prosentteina piste-keskiarvo alkuperainen-pisteluku)
          ;; Prosenttiosuus otetaan laskentaan mukaan vain 2% ylittävältä osalta
          indeksikorotuksen-prosenttiosuus (if (and muutos-prosentteina (> muutos-prosentteina 2)) (- muutos-prosentteina 2) 0)
          hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta (or hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta 0)
          hoitokauden-lopun-indeksikorjaus (* hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta (/ indeksikorotuksen-prosenttiosuus 100))]
      hoitokauden-lopun-indeksikorjaus)
    0))

(defn laske-muutosten-oikaisujen-arvonvahennyksen-vaikutukset-tavoitehintaan
  "Yhteiskäyttöinen laskentafunktio tavoitehinnan muutosten oikaisujen ja arvonvähennysten vaikutusten laskentaan."
  [urakan-alkuvuosi valittu-hoitovuosi taman-vuoden-muutokset-summa thv-arvonvahennykset-yht]
  (if (<= urakan-alkuvuosi 2024)
    ;; Jos kuluva hoitovuosi on 2026, niin lisätään vielä mahdolliset arvonvähennykset
    (if (>= 2026 valittu-hoitovuosi) thv-arvonvahennykset-yht 0)
    (+ taman-vuoden-muutokset-summa thv-arvonvahennykset-yht)))

(defn laske-lopullinen-hoitovuoden-lopun-kattohinta [tietokanta-paatokset urakan-alkuvuosi kuluva-hoitovuosi
                                                     taman-vuoden-muutokset-summa thv-arvonvahennykset-yht
                                                     hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia hoitovuoden-lopun-indeksikorjaus-summa
                                                     urakan-parametrit]
  ;; -21 vuodesta eteenpäin käytössä on laskennalliset kattohinnat. Sitä ennen kattohinta on voitu syöttää jopa käsin tietokantaan.
  (if (>= urakan-alkuvuosi 2021)
    (let [;; Lasketaan kattohinta -- Etsitään ensin indeksikorjauspäätös
          ;; Default kerroin on 1.1, jos urakan-parametreissa ei ole määritelty kerrointa
          kattohointakerroin (or (:hoitokauden_lopun_kattohinta_kerroin urakan-parametrit) 1.1)
          indeksikorjauspaatos (first (filter #(when (= (:nimi %) "Hoitovuoden lopun indeksikorjaus") %) tietokanta-paatokset))
          hintamuutos (laske-muutosten-oikaisujen-arvonvahennyksen-vaikutukset-tavoitehintaan urakan-alkuvuosi kuluva-hoitovuosi taman-vuoden-muutokset-summa thv-arvonvahennykset-yht)
          hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia (or hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia 0)
          laskennallinen-hoitovuoden-lopun-kattohinta
          (+ hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia
            (* (if (and indeksikorjauspaatos (:id indeksikorjauspaatos)) 0 hoitovuoden-lopun-indeksikorjaus-summa) kattohointakerroin)
            (* hintamuutos kattohointakerroin))]
      laskennallinen-hoitovuoden-lopun-kattohinta)
    hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia))

(defn hae-paatokset [db kayttaja urakkaid valittu-hoitovuosi budjettitavoite-vuodelle
                     toteutuneet-pisteet luvatut-pisteet toteutuneet-kustannukset urakan-parametrit urakan-tiedot
                     tehtava-ja-maaramuutos-summa rahavarausmuutos-summa hoitovuoden-lopun-indeksikorjaus-summa]
  (let [;; Kootaan päätöksiä varten tarvittavat tiedot
        nyt-vuosi (pvm/vuosi (pvm/nyt))
        hoitovuosi-kesken? (pvm/valissa? (pvm/nyt) (pvm/hoitokauden-alkupvm valittu-hoitovuosi) (pvm/hoitokauden-loppupvm (inc valittu-hoitovuosi)))
        jarjestelman-asetukset (first (jarjestelma-kyselyt/hae-jarjestelman-asetukset db))
        indeksi (:indeksi urakan-tiedot)
        urakan-alkuvuosi (-> urakan-tiedot :alkupvm pvm/vuosi)
        urakan-loppuvuosi (dec (-> urakan-tiedot :loppupvm pvm/vuosi)) ;; Viimeisen hoitovuoden alkuvuosi käytännössä
        hoitovuosinro (pvm/paivamaara->mhu-hoitovuosi-nro (:alkupvm urakan-tiedot) (pvm/->pvm (str "1.10." valittu-hoitovuosi)))
        hoitokauden-alkupvm (pvm/hoitokauden-alkupvm valittu-hoitovuosi)
        hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc valittu-hoitovuosi))
        valittu-hoitokausi [hoitokauden-alkupvm hoitokauden-loppupvm]
        mhu+urakka? (= "mhu+" (:sopimustyyppi urakan-tiedot))
        mhu-tyyppi (v-apurit/urakan-hoitotyyppi mhu+urakka?)
        tavoitehinta-vahvistettu? (:exists (first (budjettisuunnittelu-q/onko-kustannussuunnitelma-vahvistettu db
                                                    {:urakkaid urakkaid
                                                     :hoitovuosinro hoitovuosinro})))
        tavoitehinta-indeksikorjattu (:tavoitehinta-indeksikorjattu budjettitavoite-vuodelle)
        oikaistu-tavoitehinta (:tavoitehinta-oikaistu budjettitavoite-vuodelle)
        oikaistu-kattohinta (:kattohinta-oikaistu budjettitavoite-vuodelle)

        hoitokauden-alun-tavoitehinta (valikatselmus-q/hae-hoitokauden-alun-indeksikorjattu-tavoitehinta db {:urakka-id urakkaid :hoitokauden-alkuvuosi valittu-hoitovuosi})
        hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia (:hoitovuoden-lopun-kattohinta budjettitavoite-vuodelle)
        tarjouksen-tavoitehinta (:tarjous-tavoitehinta budjettitavoite-vuodelle)

        muokkaa-kattohinta? (:muokkaa_kattohinta_kasin urakan-parametrit)
        kattohintakerroin (:hoitokauden_lopun_kattohinta_kerroin urakan-parametrit)
        lisaa-hoitokauden-lopun-indeksikorjaus (:lisaa_tavoitehintaan_hoitovuodenlopunindeksikorjaus urakan-parametrit)

        ;; Haetaan indeksikorjauksen vaatimat tavoitehinnan muutokset
        tavoitehinnan-oikaisut (valikatselmus-q/hae-tavoitehinnan-muutokset-hoitokaudelle db {:urakkaid urakkaid :hoitokauden_alkuvuosi valittu-hoitovuosi})
        tavoitehinnan-oikaisut-summa (apply + (map #(or (:summa %) 0) tavoitehinnan-oikaisut))
        ;; Haetaan pysyviin muutoksiin perustuvat tiedot
        kirjallisesti-sovitut-muutokset (:kirjallisesti-sovitut-muutokset budjettitavoite-vuodelle)
        pysyvat-muutokset (:pysyvat-muutokset budjettitavoite-vuodelle)
        muutostyo-muutokset (:muutostyo-muutokset budjettitavoite-vuodelle)
        jjh-muutokset (:jjh-muutokset budjettitavoite-vuodelle)
        ;; Varmistetaan, että urakan muutosten hallinta on päällä
        taman-vuoden-muutokset-summa (if (:muutosten_hallinta urakan-parametrit)
                                       (+ (or kirjallisesti-sovitut-muutokset 0) (or tehtava-ja-maaramuutos-summa 0) (or rahavarausmuutos-summa 0))
                                       0)
        mahdolliset-paatokset (v-apurit/kaikki-mahdolliset-paatokset mhu-tyyppi urakan-alkuvuosi urakan-loppuvuosi valittu-hoitovuosi)
        hoitovuoden-alun-tavoitehinta-ilman-indeksitarkistuksia (hae-hoitovuoden-alun-tavoitehinta-ilman-indeksitarkistuksia db urakkaid valittu-hoitovuosi)
        hv-lopun-tavoitehinta (maarita-hv-lopun-tavoitehinta
                                               db kayttaja valittu-hoitovuosi valittu-hoitokausi urakkaid urakan-alkuvuosi
                                               budjettitavoite-vuodelle)
        hjp-hoitovuoden-lopun-tavoitehinta-ilman-indeksitarkistuksia (maarita-hv-lopun-tavoitehinta
                                                                       db kayttaja valittu-hoitovuosi valittu-hoitokausi urakkaid urakan-alkuvuosi
                                                                       budjettitavoite-vuodelle hoitovuoden-alun-tavoitehinta-ilman-indeksitarkistuksia)
        arvonvahennykset (valikatselmus-q/hae-tavoitehintaan-vaikuttavat-arvonvahennykset db {:urakka-id urakkaid
                                                                                              :alkupvm (first valittu-hoitokausi)
                                                                                              :loppupvm (second valittu-hoitokausi)
                                                                                              :hoitokauden-alkuvuosi valittu-hoitovuosi})
        thv-arvonvahennykset-yht (apply + (map #(:maara %) arvonvahennykset))
        thv-arvonvahennykset-yht (or thv-arvonvahennykset-yht 0)
        ;; Edellisen hoitovuoden syyskuun pisteluku - eli elokuu
        alkuperainen-pisteluku (:arvo (indeksipalvelu/hae-urakan-kuukauden-indeksiarvo db urakkaid valittu-hoitovuosi 8))
        hoitokauden-indeksikuukaudet (hae-hoitovuoden-indeksiluvut db urakkaid valittu-hoitovuosi)

        ;; Hoidonjohtopalkkion suunniteltu määrä
        hjpalkkio (paatos-kyselyt/hae-budjetoitu-hoidonjohtopalkkio-hoitokaudelle db {:urakkaid urakkaid
                                                                                      :alkupvm (pvm/hoitokauden-alkupvm valittu-hoitovuosi)
                                                                                      :loppupvm (pvm/hoitokauden-loppupvm (inc valittu-hoitovuosi))})
        hoidonjohtopalkkio (:budjetoitu_summa_indeksikorjattu (first hjpalkkio))

        hoitovuoden-lopun-indeksikorjaus-summa (laske-hoitovuoden-lopun-indeksikorjaus urakan-alkuvuosi hoitokauden-indeksikuukaudet alkuperainen-pisteluku
                                                                          tavoitehinnan-oikaisut-summa hv-lopun-tavoitehinta)
        hoitovuoden-lopun-indeksikorjattu-tavoitehinta (maarita-hv-lopun-tavoitehinta-indeksipaatoksella db kayttaja valittu-hoitovuosi valittu-hoitokausi urakkaid urakan-alkuvuosi budjettitavoite-vuodelle hoitovuoden-lopun-indeksikorjaus-summa)
        ;; Haetaan tietokantaan mahdollisesti tallennetut päätökset
        tietokanta-paatokset (paatos-kyselyt/hae-paatokset db mahdolliset-paatokset urakkaid valittu-hoitovuosi)

        lopullinen-hoitovuoden-lopun-kattohinta (laske-lopullinen-hoitovuoden-lopun-kattohinta tietokanta-paatokset urakan-alkuvuosi
                                                  valittu-hoitovuosi taman-vuoden-muutokset-summa thv-arvonvahennykset-yht
                                                  hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia hoitovuoden-lopun-indeksikorjaus-summa urakan-parametrit)

        validoinnit-kaytossa? (:valikatselmus_validoinnit_kaytossa jarjestelman-asetukset)

        ;; Valmistellaan päätökset ui:ta varten
        mahdolliset-paatokset (paatoskone/valmistele-lupauspaatokset db validoinnit-kaytossa? valittu-hoitovuosi urakkaid mahdolliset-paatokset toteutuneet-pisteet luvatut-pisteet tavoitehinta-indeksikorjattu tarjouksen-tavoitehinta indeksi tietokanta-paatokset urakan-alkuvuosi urakan-parametrit)
        mahdolliset-paatokset (paatoskone/valmistele-tavoitehinnan-muutospaatos validoinnit-kaytossa? mahdolliset-paatokset oikaistu-tavoitehinta oikaistu-kattohinta muokkaa-kattohinta? valittu-hoitovuosi tavoitehinta-vahvistettu?)
        mahdolliset-paatokset (paatoskone/valmistele-tavoitehinnan-pysyva-muutospaatos validoinnit-kaytossa? mahdolliset-paatokset valittu-hoitovuosi kirjallisesti-sovitut-muutokset pysyvat-muutokset muutostyo-muutokset jjh-muutokset tehtava-ja-maaramuutos-summa rahavarausmuutos-summa thv-arvonvahennykset-yht tavoitehinta-vahvistettu?)
        mahdolliset-paatokset (paatoskone/valmistele-hoitovuoden-lopun-indeksikorjauspaatos validoinnit-kaytossa? mahdolliset-paatokset hoitovuoden-lopun-indeksikorjaus-summa hv-lopun-tavoitehinta oikaistu-tavoitehinta tavoitehinnan-oikaisut taman-vuoden-muutokset-summa thv-arvonvahennykset-yht hoitokauden-indeksikuukaudet alkuperainen-pisteluku valittu-hoitovuosi tietokanta-paatokset tavoitehinta-vahvistettu? urakan-alkuvuosi urakan-parametrit)
        mahdolliset-paatokset (paatoskone/valmistele-hv-lopun-tavoite-ja-kattohinta validoinnit-kaytossa? urakan-alkuvuosi valittu-hoitovuosi mahdolliset-paatokset tavoitehinnan-oikaisut tavoitehinta-indeksikorjattu taman-vuoden-muutokset-summa thv-arvonvahennykset-yht hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia kattohintakerroin hoitovuoden-lopun-indeksikorjaus-summa lisaa-hoitokauden-lopun-indeksikorjaus tietokanta-paatokset tavoitehinta-vahvistettu? urakan-parametrit)
        mahdolliset-paatokset (paatoskone/valmistele-tavoitehinnan-alituspaatos validoinnit-kaytossa? mahdolliset-paatokset urakan-alkuvuosi urakan-loppuvuosi valittu-hoitovuosi hoitokauden-alun-tavoitehinta hoitovuoden-lopun-indeksikorjattu-tavoitehinta toteutuneet-kustannukset tietokanta-paatokset tavoitehinta-vahvistettu? urakan-parametrit)
        mahdolliset-paatokset (paatoskone/valmistele-tavoitehinnan-ylityspaatos validoinnit-kaytossa? urakkaid mahdolliset-paatokset urakan-alkuvuosi urakan-loppuvuosi valittu-hoitovuosi hoitovuoden-lopun-indeksikorjattu-tavoitehinta lopullinen-hoitovuoden-lopun-kattohinta toteutuneet-kustannukset tietokanta-paatokset tavoitehinta-vahvistettu? urakan-parametrit)
        mahdolliset-paatokset (paatoskone/valmistele-kattohinnan-paatokset validoinnit-kaytossa? urakkaid mahdolliset-paatokset lopullinen-hoitovuoden-lopun-kattohinta toteutuneet-kustannukset valittu-hoitovuosi urakan-alkuvuosi urakan-loppuvuosi tietokanta-paatokset tavoitehinta-vahvistettu? urakan-parametrit)
        mahdolliset-paatokset (paatoskone/valmistele-hoidonjohtopalkkionmuutospaatos validoinnit-kaytossa? valittu-hoitovuosi mahdolliset-paatokset hjp-hoitovuoden-lopun-tavoitehinta-ilman-indeksitarkistuksia tarjouksen-tavoitehinta hoidonjohtopalkkio tietokanta-paatokset urakan-alkuvuosi)
        mahdolliset-paatokset (paatoskone/valmistele-raporttipaatos validoinnit-kaytossa? valittu-hoitovuosi mahdolliset-paatokset)

        ;; Keskeneräiselle tai tulevaisuuden hoitovuodelle näytetään vain tietyt päätökset.
        mahdolliset-paatokset (if (and validoinnit-kaytossa? (or (>= valittu-hoitovuosi nyt-vuosi) hoitovuosi-kesken?))
                                ;; Poistetaan kaikki muut päätökset, kuin tässä määritellyt päätökset
                                (filter (fn [paatos]
                                          (when (contains? #{"Hoidonjohtopalkkion muutos" "Lupaukset" "Tavoitehinnan muutokset" "Tavoitehinnan pysyvät muutokset" "Tavoitehinnan alitus"
                                                             "Tavoitehinnan ylitys" "Hoitovuoden lopun tavoite- ja kattohinta"
                                                             "Kattohinnan ylitys" "Välikatselmuspöytäkirjaan liitettävät raportit"} (:nimi paatos))
                                            paatos))
                                  mahdolliset-paatokset)
                                ;; Palautetaan kaikki päätökset, jos ei ole hoitovuosi menossa tai jos validoinnit on poissa päältä
                                mahdolliset-paatokset)

        ;; Poista vielä keskenään ristiriitaiset päätökset
        hvltjk-paatos (first (filter #(when (= (:nimi %) "Hoitovuoden lopun tavoite- ja kattohinta") %) tietokanta-paatokset))
        hoitovuoden-lopun-kattohinta (if (:id hvltjk-paatos) (:kattohinta hvltjk-paatos) hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia)
        mahdolliset-paatokset (paatoskone/filtteroi-mahdolliset-paatokset mahdolliset-paatokset toteutuneet-kustannukset hoitovuoden-lopun-kattohinta hoitovuoden-lopun-indeksikorjattu-tavoitehinta)

        ;; Yhdistä päätökset listaksi. Tietokannasta haetut päätökset ovat tärkeydeltään tärkeämpiä, kuin päätöskoneelta saadut
        paatokset (yleiset/yhdista-mapit :nimi mahdolliset-paatokset tietokanta-paatokset)]
    paatokset))

(defn hae-kustannukset-jarjestettyna [db urakkaid hoitovuosi hoitokauden-alkupvm hoitokauden-loppupvm]
  (let [kustannukset (kustannusten-seuranta-palvelu/hae-urakan-kustannusten-seuranta-paaryhmittain-ilman-validointia
                       db {:urakka-id urakkaid
                           :hoitokauden-alkuvuosi hoitovuosi
                           :alkupvm hoitokauden-alkupvm
                           :loppupvm hoitokauden-loppupvm})
        urakan-sopimustyyppi (:sopimustyyppi (first (q-urakat/hae-urakan-tiedot db urakkaid)))
        ;; Formatoidaan kustannukset ui:ta varten
        kustannukset-jarjestettyna (kustannusten-seuranta/jarjesta-tehtavat kustannukset urakan-sopimustyyppi)]
    kustannukset-jarjestettyna))

(defn hae-valikatselmuksen-tiedot-hoitovuodelle [db kayttaja {:keys [urakkaid hoitovuosi]}]
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-lupaukset kayttaja urakkaid)
  (let [urakan-tiedot (first (q-urakat/hae-urakan-tiedot db urakkaid))
        urakan-alkuvuosi (-> urakan-tiedot :alkupvm pvm/vuosi)
        urakan-parametrit (first (q-urakat/hae-urakan-parametrit db {:urakkaid urakkaid}))
        vanha-urakka? (lupaus-domain/urakka-19-20? urakan-tiedot)
        hoitokauden-alkupvm (pvm/hoitokauden-alkupvm hoitovuosi)
        hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc hoitovuosi))
        valittu-hoitokausi [hoitokauden-alkupvm hoitokauden-loppupvm]

        ;; 2019/2020 vuosille haetaan erilaiset lupausitiedot
        lupaus-parametrit {:urakka-id urakkaid
                           :valittu-hoitokausi valittu-hoitokausi
                           :nykyhetki (pvm/nyt)}
        lupaustiedot (if vanha-urakka?
                       (lupaus-palvelu/hae-kuukausittaiset-pisteet-hoitokaudelle db lupaus-parametrit)
                       (lupaus-palvelu/hae-urakan-lupaustiedot-hoitokaudelle db lupaus-parametrit))
        luvatut-pisteet (get-in lupaustiedot [:lupaus-sitoutuminen :pisteet])
        toteutuneet-pisteet (get-in lupaustiedot [:yhteenveto :pisteet :toteuma])

        tavoitehinnan-muutokset (valikatselmus-q/hae-oikaisut db {::urakka/id urakkaid})
        ;; UI haluaa tavoitehinnan muutokset tietyssä formaatissa. Formatoidaan ne tässä, eikä ui:lla, kuten ennen
        ;; Data on muodossa {vuosi [{data} {data}]}
        ;; Muutetaan se {vuosi {0 {data}
        ;;                      1 {data}}}
        tavoitehinnan-muutokset (fmap #(zipmap (range) (map (fn [o] (-> o
                                                                      (assoc :koskematon true)
                                                                      (assoc :lisays-tai-vahennys (if (neg? (::valikatselmus/summa o))
                                                                                                    :vahennys
                                                                                                    :lisays)))) %))
                                  tavoitehinnan-muutokset)
        kattohinnan-muutokset (valikatselmus-q/hae-kattohinnan-oikaisut db {::urakka/id urakkaid})
        kustannukset-jarjestettyna (hae-kustannukset-jarjestettyna db urakkaid hoitovuosi hoitokauden-alkupvm hoitokauden-loppupvm)
        budjettitavoite (budjettisuunnittelu-q/hae-budjettitavoite db {:urakka urakkaid})
        ;; Otetaan käytyn hoitovuoden budjetti
        budjettitavoite-vuodelle (some #(when (= (:hoitokauden-alkuvuosi %) hoitovuosi) %) budjettitavoite)
        ;; Kustannusten mukana ei tule tarvittavalla tasolla erotettuna bonuksia. Joten haetaan ne erikseen
        bonukset (valikatselmus-q/hae-bonukset db {:urakka-id urakkaid
                                                   :alkupvm hoitokauden-alkupvm
                                                   :loppupvm hoitokauden-loppupvm})
        ;; Kustannusten mukana ei tule tarvittavalla tasolla erotettuna sanktioita. Joten haetaan ne erikseen
        ;; Arvonvähennyssanktiot filtteröidään pois, jos ne vaikuttaa tavoitehintaan, eli -25 urakoilla ja muillakin -26 hoitovuodesta alkaen
        sanktiot (valikatselmus-q/hae-sanktiot db {:urakka-id urakkaid
                                                   :alkupvm hoitokauden-alkupvm
                                                   :loppupvm hoitokauden-loppupvm
                                                   :hoitokauden-alkuvuosi hoitovuosi})

        ;; Arvonvahennykset vaikuttavat tavoitehintaan, joten ne haetaan omana kokonaisuutenaan.
        tavoitehintaan-vaikuttavat-arvonvahennykset
        (valikatselmus-q/hae-tavoitehintaan-vaikuttavat-arvonvahennykset db {:urakka-id urakkaid
                                                                             :alkupvm hoitokauden-alkupvm
                                                                             :loppupvm hoitokauden-loppupvm
                                                                             :hoitokauden-alkuvuosi hoitovuosi})
        toteutuneet-kustannukset (get-in kustannukset-jarjestettyna [:yhteensa :yht-toteutunut-summa])

        ;; Muutosten aiheuttamat muutokset tavoitehinnassa
        muutos-rahavaraukset (rahavaraus-kyselyt/muutosten-rahavaraukset db urakkaid hoitovuosi)
        ;; Hae kaikki tehtävä ja määrämuutokset - jos ne on urakalla käytössä
        ;; Määrämuutosten hakeminen on superhidasta, kun urakalla on paljon toteumia.
        ;; Joten vältetään sitä, jos mahdollista.
        tehtava-ja-maaramuutokset (when (:muutosten_hallinta urakan-parametrit)
                                    (muutos-palvelu/hae-tehtava-maaramuutokset db kayttaja
                                      {:urakka-id urakkaid
                                       :laskenta-automatiikka? true
                                       :hoitokaudet (hoitokaudet-vektorimuotoon (q-urakat/hae-urakan-hoitokaudet db urakkaid))
                                       :valittu-hoitokausi valittu-hoitokausi}))
        rahavarausmuutos-summa (or (:tavoitehinnan-muutos (last muutos-rahavaraukset)) 0)
        tehtava-ja-maaramuutos-summa (if tehtava-ja-maaramuutokset
                                       (reduce + 0 (keep :tavoitehinnan_muutos tehtava-ja-maaramuutokset))
                                       0)
        toteumiin-perustuvat-muutokset-yht (+ rahavarausmuutos-summa tehtava-ja-maaramuutos-summa)

        ;; Edellisen hoitovuoden syyskuun pisteluku - eli elokuu
        alkuperainen-pisteluku (:arvo (indeksipalvelu/hae-urakan-kuukauden-indeksiarvo db urakkaid hoitovuosi 8))
        hoitokauden-indeksikuukaudet (hae-hoitovuoden-indeksiluvut db urakkaid hoitovuosi)
        ;; Haetaan indeksikorjauksen vaatimat tavoitehinnan muutokset
        tavoitehinnan-oikaisut (valikatselmus-q/hae-tavoitehinnan-muutokset-hoitokaudelle db {:urakkaid urakkaid :hoitokauden_alkuvuosi hoitovuosi})
        tavoitehinnan-oikaisut-summa (apply + (map #(or (:summa %) 0) tavoitehinnan-oikaisut))
        hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta (maarita-hv-lopun-tavoitehinta db kayttaja hoitovuosi valittu-hoitokausi urakkaid urakan-alkuvuosi budjettitavoite-vuodelle)
        hoitovuoden-lopun-indeksikorjaus-summa (laske-hoitovuoden-lopun-indeksikorjaus urakan-alkuvuosi hoitokauden-indeksikuukaudet alkuperainen-pisteluku tavoitehinnan-oikaisut-summa hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta)

        paatokset (hae-paatokset db kayttaja urakkaid hoitovuosi budjettitavoite-vuodelle toteutuneet-pisteet luvatut-pisteet
                    toteutuneet-kustannukset urakan-parametrit urakan-tiedot tehtava-ja-maaramuutos-summa rahavarausmuutos-summa hoitovuoden-lopun-indeksikorjaus-summa)
        ;; Wrapataan paatoksen omien avainten alle, jotta käyttöliittymässä on mahdollista näyttää ne oikein
        paatokset (reduce (fn [v paatos]
                            ;; Täydennä viimeiset pakolliset tiedot
                            (let [paatos (merge
                                           (dissoc paatos :nakyvyys_alkaen :hoitotyyppi)
                                           {:urakkaid urakkaid
                                            :hoitokauden_alkuvuosi (pvm/vuosi hoitokauden-alkupvm)})]
                              (conj v {(paatoskone/nimi->avain (:nimi paatos)) paatos})))

                    [] paatokset)

        vastaus {:hoitokauden-alkuvuosi hoitovuosi
                 :urakan-parametrit urakan-parametrit
                 :yhteenveto {:lupaustiedot (dissoc lupaustiedot :lupausryhmat :lahtotiedot)
                              :kustannukset-yhteensa (:yhteensa kustannukset-jarjestettyna)
                              :kustannukset (:taulukon-rivit kustannukset-jarjestettyna)
                              :bonukset bonukset
                              :sanktiot sanktiot
                              :tavoitehintaan-vaikuttavat-arvonvahennykset tavoitehintaan-vaikuttavat-arvonvahennykset
                              :budjettitavoite budjettitavoite-vuodelle
                              :toteumiin-perustuvat-muutokset-yht toteumiin-perustuvat-muutokset-yht
                              :hoitovuoden-lopun-indeksikorjaus-summa hoitovuoden-lopun-indeksikorjaus-summa}
                 :paatokset paatokset
                 :tavoitehinnan-muutokset tavoitehinnan-muutokset
                 :kattohinnan-muutokset kattohinnan-muutokset}]
    vastaus))

;; Kattohinnan oikaisuja tehdään loppuvuodesta välikatselmuksessa 2019-2020 alkaneille urakoille.
;; Asetetaan uusi arvo kattohinnalle.
(defn tallenna-kattohinnan-oikaisu
  [db kayttaja {urakka-id ::urakka/id
                hoitokauden-alkuvuosi ::valikatselmus/hoitokauden-alkuvuosi
                uusi-kattohinta ::valikatselmus/uusi-kattohinta
                :as tiedot}]
  {:pre [(number? urakka-id) (pos-int? hoitokauden-alkuvuosi) (number? uusi-kattohinta) (pos? uusi-kattohinta)]}
  (log/debug "tallenna-kattohinnan-oikaisu :: tiedot" (pr-str tiedot))
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus
    kayttaja
    urakka-id)
  (jdbc/with-db-transaction [db db]
    (let [urakka (first (q-urakat/hae-urakka db urakka-id))
          _ (do
              (tarkista-valikatselmusten-urakkatyyppi urakka :kattohinnan-oikaisu)
              (tarkista-kattohinta-suurempi-kuin-tavoitehinta db urakka-id hoitokauden-alkuvuosi uusi-kattohinta))
          vanha-rivi (valikatselmus-q/hae-kattohinnan-oikaisu db urakka-id hoitokauden-alkuvuosi)
          oikaisu-specql (merge
                           vanha-rivi
                           {::urakka/id urakka-id
                            ::muokkaustiedot/poistettu? false ; Rivi voi olla poistettu aikaisemmin
                            ::muokkaustiedot/luoja-id (:id kayttaja)
                            ::muokkaustiedot/muokkaaja-id (:id kayttaja)
                            ::muokkaustiedot/luotu (pvm/nyt)
                            ::muokkaustiedot/muokattu (pvm/nyt)
                            ::valikatselmus/uusi-kattohinta (bigdec uusi-kattohinta)
                            ::valikatselmus/hoitokauden-alkuvuosi hoitokauden-alkuvuosi})]

      (if (::valikatselmus/kattohinnan-oikaisun-id oikaisu-specql)
        (do (valikatselmus-q/paivita-kattohinnan-oikaisu db oikaisu-specql)
          (valikatselmus-q/hae-kattohinnan-oikaisu db urakka-id hoitokauden-alkuvuosi))
        (valikatselmus-q/tee-kattohinnan-oikaisu db oikaisu-specql))

      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid urakka-id :hoitovuosi hoitokauden-alkuvuosi}))))

(defn poista-kattohinnan-oikaisu [db kayttaja {hoitokauden-alkuvuosi ::valikatselmus/hoitokauden-alkuvuosi urakka-id ::urakka/id :as tiedot}]
  {:pre [(number? urakka-id) (pos-int? hoitokauden-alkuvuosi)]}
  (log/debug "poista-kattohinnan-oikaisu :: tiedot" (pr-str tiedot))
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus
    kayttaja
    urakka-id)
  (jdbc/with-db-transaction [db db]
    (let [urakka (first (q-urakat/hae-urakka db urakka-id))
          _ (tarkista-valikatselmusten-urakkatyyppi urakka :tavoitehinnan-oikaisu)]
      (valikatselmus-q/poista-kattohinnan-oikaisu db urakka-id hoitokauden-alkuvuosi kayttaja)
      (valikatselmus-q/hae-kattohinnan-oikaisu db urakka-id hoitokauden-alkuvuosi)
      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid urakka-id :hoitovuosi hoitokauden-alkuvuosi}))))

;; Tavoitehinnan oikaisuja tehdään loppuvuodesta välikatselmuksessa.
;; Nämä summataan tai vähennetään alkuperäisestä tavoitehinnasta.
(defn tallenna-tavoitehinnan-oikaisu [db kayttaja tiedot]
  (log/debug "tallenna-tavoitehinnan-oikaisu :: tiedot" (pr-str tiedot))
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-valitavoitteet kayttaja (::urakka/id tiedot))
  (let [urakka-id (::urakka/id tiedot)
        urakka (first (q-urakat/hae-urakka db urakka-id))
        hoitokauden-alkuvuosi (::valikatselmus/hoitokauden-alkuvuosi tiedot)
        _ (do (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus
                kayttaja
                urakka-id)
            (tarkista-valikatselmusten-urakkatyyppi urakka :tavoitehinnan-oikaisu))

        uusi? (= 0 (::valikatselmus/oikaisun-id tiedot))
        tiedot (select-keys tiedot (columns ::valikatselmus/tavoitehinnan-oikaisu))
        oikaisu-specql (merge tiedot {::urakka/id urakka-id
                                      ::muokkaustiedot/luoja-id (:id kayttaja)
                                      ::muokkaustiedot/muokkaaja-id (:id kayttaja)
                                      ::muokkaustiedot/luotu (or (::muokkaustiedot/luotu tiedot) (pvm/nyt))
                                      ::muokkaustiedot/muokattu (pvm/nyt)
                                      ::valikatselmus/summa (bigdec (::valikatselmus/summa tiedot))
                                      ::valikatselmus/hoitokauden-alkuvuosi hoitokauden-alkuvuosi})

        oikaisu-specql (if uusi?
                         (dissoc oikaisu-specql ::valikatselmus/oikaisun-id)
                         oikaisu-specql)]

    (if (and
          (not uusi?)
          (::valikatselmus/oikaisun-id tiedot))
      (valikatselmus-q/paivita-oikaisu db oikaisu-specql)
      (valikatselmus-q/tee-oikaisu db oikaisu-specql))
    ;; Hae välikatselmuksen tiedot
    (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid urakka-id :hoitovuosi hoitokauden-alkuvuosi})))

(defn poista-tavoitehinnan-oikaisu [db kayttaja {::valikatselmus/keys [oikaisun-id] :as tiedot}]
  {:pre [(number? oikaisun-id)]}
  (log/debug "poista-tavoitehinnan-oikaisu :: tiedot" (pr-str tiedot))
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-valitavoitteet kayttaja (::urakka/id tiedot))
  (let [oikaisu (valikatselmus-q/hae-oikaisu db oikaisun-id)
        hoitokauden-alkuvuosi (::valikatselmus/hoitokauden-alkuvuosi oikaisu)
        urakka-id (::urakka/id oikaisu)
        urakka (first (q-urakat/hae-urakka db urakka-id))
        _ (do (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus
                kayttaja
                urakka-id)
            (tarkista-valikatselmusten-urakkatyyppi urakka :tavoitehinnan-oikaisu))]
    (valikatselmus-q/poista-oikaisu db tiedot kayttaja)
    ;; Hae välikatselmuksen tiedot
    (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid urakka-id :hoitovuosi hoitokauden-alkuvuosi})))

(defn tee-lupauspaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/info "palvelu :: tee-lupauspaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [validaatio #{}
          urakka-id (:urakkaid paatos)
          hoitokauden-alkuvuosi (:hoitokauden_alkuvuosi paatos)
          ;; Verrataan tietokannan tavoitehintaa saatuun tavoitehintaan
          tavoitehinta (valikatselmus-q/hae-hoitokauden-alun-indeksikorjattu-tavoitehinta db {:urakka-id urakka-id
                                                                                              :hoitokauden-alkuvuosi hoitokauden-alkuvuosi})
          validaatio (if-not (= (konversio/konvertoi->int tavoitehinta) (konversio/konvertoi->int (:tavoitehinta paatos)))
                       (conj validaatio (str "Tavoitehinta ei täsmää suunnitelman kanssa.
                       Suunniteltu tavoitehinta:" (fmt/euro-opt false false tavoitehinta) "€.
                       Päätöksen mukainen tavoitehinta: " (fmt/euro-opt false false (:tavoitehinta paatos)) " €"))
                       validaatio)
          ;; Jos ollaan tekemässä lupauspäätöstä, josta tulee bonusta
          erilliskustannus_id (when (and (= "bonus" (:tyyppi paatos)) (:lupausbonus paatos))
                                (paatos-apurit/tallenna-lupausbonus db paatos kayttaja))
          ;; Tai jos tulee sakkoja, niin tehdään sanktio
          sanktio_id (when (and (= "sanktio" (:tyyppi paatos)) (:lupaussanktio paatos))
                       (paatos-apurit/tallenna-lupaussanktio db paatos kayttaja))
          paatos (-> paatos
                   (assoc :erilliskustannus_id erilliskustannus_id)
                   (assoc :sanktio_id sanktio_id))
          _ (if (seq validaatio)
              (heita-virhe (str "Virheellinen päätös: " (string/join ", " validaatio)))
              (paatos-kyselyt/tee-lupauspaatos db paatos))]
      ;; Palautetaan koko välikatselmus
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn poista-lupauspaatos [db kayttaja paatos]
  (log/debug "poista-lupauspaatos :: paatos" (pr-str paatos))
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))

  ;; Wrapataan transactioniin, jotta voidaan poistaa myös lupausbonukset ja -sanktiot
  (jdbc/with-db-transaction [db db]
    (let [paatos-tietokannasta (first (paatos-kyselyt/hae-lupauspaatos db {:paatos-id (:id paatos)}))
          ;; Jos paatoksella on erilliskustannus, niin poista bonus
          _ (when (:erilliskustannus_id paatos-tietokannasta)
              (toteumat-palvelu/poista-erilliskustannus db kayttaja
                {:id (:erilliskustannus_id paatos-tietokannasta) :urakka-id (:urakkaid paatos-tietokannasta)}))
          ;; Jos päätöksellä on sanktio, niin poista sanktio
          _ (when (:sanktio_id paatos-tietokannasta)
              (laadunseuranta-palvelu/poista-sanktio db kayttaja
                {:id (:sanktio_id paatos-tietokannasta)
                 :urakka-id (:urakkaid paatos-tietokannasta)}
                true))
          _ (paatos-kyselyt/poista-lupauspaatos db (:urakkaid paatos-tietokannasta) (:id kayttaja) (:id paatos-tietokannasta))]
      ;; Palautetaan koko välikatselmus
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn tee-tavoitehinnan-muutospaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/info "tee-tavoitehinnan-muutospaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [validaatio #{}
          urakka-id (:urakkaid paatos)
          hoitokauden-alkuvuosi (:hoitokauden_alkuvuosi paatos)
          ;; Varmistetaan, että päätöstä ei ole vielä tehty
          olemassaoleva-paatos (first (paatos-kyselyt/hae-tavoitehinnan-muutos-paatokset db {:urakkaid urakka-id
                                                                                             :hoitokauden_alkuvuosi hoitokauden-alkuvuosi}))
          validaatio (if olemassaoleva-paatos
                       (conj validaatio (str "Päätös on jo tehty tälle hoitokaudelle. Päivitä selain."))
                       validaatio)

          ;; Verrataan tietokannan tavoitehintaa saatuun tavoitehintaan
          tavoitehinta (valikatselmus-q/hae-oikaistu-tavoitehinta db {:urakka-id urakka-id
                                                                      :hoitokauden-alkuvuosi hoitokauden-alkuvuosi})
          validaatio (if-not (= (konversio/konvertoi->int tavoitehinta) (konversio/konvertoi->int (:tavoitehinta paatos)))
                       (conj validaatio (str "Tavoitehinta ei täsmää suunnitelman kanssa.
                       Suunniteltu tavoitehinta:" (fmt/euro-opt false false tavoitehinta) "€.
                       Päätöksen mukainen tavoitehinta: " (fmt/euro-opt false false (:tavoitehinta paatos)) " €"))
                       validaatio)
          kattohinta (valikatselmus-q/hae-oikaistu-kattohinta db {:urakka-id urakka-id
                                                                  :hoitokauden-alkuvuosi hoitokauden-alkuvuosi})
          validaatio (if-not (= (konversio/konvertoi->int kattohinta) (konversio/konvertoi->int (:kattohinta paatos)))
                       (conj validaatio (str "Kattohinta ei täsmää suunnitelman kanssa.
                       Suunniteltu kattohinta:" (fmt/euro-opt false false kattohinta) " €.
                       Päätöksen mukainen kattohinta: " (fmt/euro-opt false false (:kattohinta paatos)) " €"))
                       validaatio)
          _ (if (seq validaatio)
              (heita-virhe (str "Virheellinen päätös: " (string/join ", " validaatio)))
              (paatos-kyselyt/tee-tavoitehinnan-muutospaatos db paatos (:id kayttaja)))]

      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn poista-tavoitehinnan-muutospaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "poista-tavoitehinnan-muutospaatos :: paatos" (pr-str paatos))
  ;; Poista päätös
  (paatos-kyselyt/poista-tavoitehinnan-muutospaatos db (:urakkaid paatos) (:id kayttaja) (:id paatos))
  ;; Hae välikatselmuksen tiedot
  (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))

(defn tee-tavoitehinnan-pysyva-muutospaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/info "tee-tavoitehinnan-pysyva-muutospaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [validaatio #{}
          urakka-id (:urakkaid paatos)
          hoitokauden-alkuvuosi (:hoitokauden_alkuvuosi paatos)
          hoitokauden-alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
          hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi))
          valittu-hoitokausi [hoitokauden-alkupvm hoitokauden-loppupvm]
          ;; Varmistetaan, että päätöstä ei ole vielä tehty
          olemassaoleva-paatos (first (paatos-kyselyt/hae-tavoitehinnan-pysyvat-muutospaatokset db {:urakkaid urakka-id
                                                                                                    :hoitokauden_alkuvuosi hoitokauden-alkuvuosi}))
          validaatio (if olemassaoleva-paatos
                       (conj validaatio (str "Päätös on jo tehty tälle hoitokaudelle. Päivitä selain."))
                       validaatio)

          budjettitavoite (budjettisuunnittelu-q/hae-budjettitavoite db {:urakka urakka-id})
          ;; Otetaan käytyn hoitovuoden budjetti
          budjettitavoite-vuodelle (some #(when (= (:hoitokauden-alkuvuosi %) hoitokauden-alkuvuosi) %) budjettitavoite)
          kirjallisesti-sovitut-muutokset (:kirjallisesti-sovitut-muutokset budjettitavoite-vuodelle)
          pysyvat-muutokset (:pysyvat-muutokset budjettitavoite-vuodelle)
          muutostyo-muutokset (:muutostyo-muutokset budjettitavoite-vuodelle)
          jjh-muutokset (:jjh-muutokset budjettitavoite-vuodelle)

          ;; Muutosten aiheuttamat muutokset tavoitehinnassa
          muutos-rahavaraukset (rahavaraus-kyselyt/muutosten-rahavaraukset db urakka-id hoitokauden-alkuvuosi)
          ;; Hae kaikki tehtävä ja määrämuutokset - jos ne on urakalla käytössä
          ;; Määrämuutosten hakeminen on superhidasta, kun urakalla on paljon toteumia.
          ;; Joten vältetään sitä, jos mahdollista.
          tehtava-ja-maaramuutokset (muutos-palvelu/hae-tehtava-maaramuutokset db kayttaja
                                      {:urakka-id urakka-id
                                       :laskenta-automatiikka? true
                                       :hoitokaudet (hoitokaudet-vektorimuotoon (q-urakat/hae-urakan-hoitokaudet db urakka-id))
                                       :valittu-hoitokausi valittu-hoitokausi})
          rahavarausmuutos-summa (or (:tavoitehinnan-muutos (last muutos-rahavaraukset)) 0)

          ;; Haetaan siis tavoitehintaan vaikuttavat arvonvähennykset
          tavoitehintaan-vaikuttavat-arvonvahennykset (valikatselmus-q/hae-tavoitehintaan-vaikuttavat-arvonvahennykset db {:urakka-id urakka-id
                                                                                                                           :alkupvm (first valittu-hoitokausi)
                                                                                                                           :loppupvm (second valittu-hoitokausi)
                                                                                                                           :hoitokauden-alkuvuosi hoitokauden-alkuvuosi})
          thv-arvonvahennykset-yht (apply + (map #(:maara %) tavoitehintaan-vaikuttavat-arvonvahennykset))

          ;; Verrataan kirjallisesti sovittuja muutoksia saatuihin päätöksen arvoihin
          validaatio (if-not (= (konversio/konvertoi->int (or kirjallisesti-sovitut-muutokset 0)) (konversio/konvertoi->int (:kirjallisesti_sovitut_muutokset paatos)))
                       (conj validaatio (str "Päätökseltä tullut kirjallisesti sovittu muutos ei täsmää tallennettujen tietojen kanssa.
                       Järjestelmästä löytyvät kirjallisesti sovitut muutokset:" (fmt/euro-opt false false kirjallisesti-sovitut-muutokset) "€.
                       Päätöksen mukaiset kirjallisesti sovitut muutokset: " (fmt/euro-opt false false (:kirjallisesti_sovitut_muutokset paatos)) " €"))
                       validaatio)

          validaatio (if-not (= (konversio/konvertoi->int (or pysyvat-muutokset 0)) (konversio/konvertoi->int (:pysyvat_muutokset paatos)))
                       (conj validaatio (str "Päätökseltä tullut pysyvä muutos summa ei täsmää tallennettujen tietojen kanssa.
                       Järjestelmästä löytyvät pysyvät muutokset:" (fmt/euro-opt false false pysyvat-muutokset) "€.
                       Päätöksen mukaiset pysyvät muutokset: " (fmt/euro-opt false false (:pysyvat_muutokset paatos)) " €"))
                       validaatio)

          validaatio (if-not (= (konversio/konvertoi->int (or jjh-muutokset 0)) (konversio/konvertoi->int (:johto_ja_hallintakorvaus_muutokset paatos)))
                       (conj validaatio (str "Päätökseltä tullut summa ei täsmää tallennettujen tietojen kanssa. Järjestelmästä löytyvät johto- ja hallintakorvaus muutokset:" (fmt/euro-opt false false jjh-muutokset) "€. Päätöksen mukaiset Johto ja hallintakorvausmuutokset: " (fmt/euro-opt false false (:johto_ja_hallintakorvaus_muutokset paatos)) " €"))
                       validaatio)

          validaatio (if-not (= (konversio/konvertoi->int (or muutostyo-muutokset 0)) (konversio/konvertoi->int (:muutostyo_muutokset paatos)))
                       (conj validaatio (str "Päätökseltä tullut summa ei täsmää tallennettujen tietojen kanssa.
                       Järjestelmästä löytyvät muutostyon muutokset:" (fmt/euro-opt false false muutostyo-muutokset) "€.
                       Päätöksen mukaiset muutöstyön muutokset: " (fmt/euro-opt false false (:muutostyo_muutokset paatos)) " €"))
                       validaatio)

          validaatio (if-not (= (konversio/konvertoi->int (or rahavarausmuutos-summa 0)) (konversio/konvertoi->int (:rahavarausten_muutokset paatos)))
                       (conj validaatio (str "Päätökseltä tullut summa ei täsmää tallennettujen tietojen kanssa.
                       Järjestelmästä löytyvät rahavarausten muutokset:" (fmt/euro-opt false false rahavarausmuutos-summa) "€.
                       Päätöksen mukaiset rahavarausten muutokset: " (fmt/euro-opt false false (:rahavarausten_muutokset paatos)) " €"))
                       validaatio)

          validaatio (if-not (= (konversio/konvertoi->int (or thv-arvonvahennykset-yht 0)) (konversio/konvertoi->int (:arvonvahennysten_muutokset paatos)))
                       (conj validaatio (str "Päätökseltä tullut summa ei täsmää tallennettujen tietojen kanssa.
                       Järjestelmästä löytyvät arvonvähennysten muutokset:" (fmt/euro-opt false false thv-arvonvahennykset-yht) "€.
                       Päätöksen mukaiset rahavarausten muutokset: " (fmt/euro-opt false false (:arvonvahennysten_muutokset paatos)) " €"))
                       validaatio)

          _ (if (seq validaatio)
              (heita-virhe (str "Virheellinen päätös: " (string/join ", " validaatio)))
              (paatos-kyselyt/tee-tavoitehinnan-pysyva-muutospaatos db paatos (:id kayttaja)))]

      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn poista-tavoitehinnan-pysyva-muutospaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "poista-tavoitehinnan-pysyva-muutospaatos :: paatos" (pr-str paatos))
  ;; Poista päätös
  (paatos-kyselyt/poista-tavoitehinnan-pysyva-muutos-paatos<! db {:poistaja (:id kayttaja)
                                                                  :id (:id paatos)})
  ;; Hae välikatselmuksen tiedot
  (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))

(defn tee-tavoitehinnan-alituspaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/info "tee-tavoitehinnan-alituspaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [validaatio #{}
          urakka-id (:urakkaid paatos)
          urakka (first (q-urakat/hae-urakka db urakka-id))
          urakan-alkuvuosi (-> (:alkupvm urakka) pvm/vuosi)
          hoitokauden-alkuvuosi (:hoitokauden_alkuvuosi paatos)
          hoitokauden-alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
          hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi))
          valittu-hoitokausi [hoitokauden-alkupvm hoitokauden-loppupvm]
          viimeinen-hoitovuosi? (= hoitokauden-alkuvuosi (dec (-> urakka :loppupvm pvm/vuosi)))
          budjettitavoite-vuodelle (budjettisuunnittelu-q/budjettitavoite-vuodelle db urakka-id hoitokauden-alkuvuosi)
          oikaistu-tavoitehinta (:tavoitehinta-oikaistu budjettitavoite-vuodelle)

          ;; Verrataan tietokannan hoitokauden_lopun_tavoitehinta saatuun hoitokauden_lopun_tavoitehintaan
          hoitokauden-indeksikuukaudet (hae-hoitovuoden-indeksiluvut db urakka-id hoitokauden-alkuvuosi)
          alkuperainen-pisteluku (:arvo (indeksipalvelu/hae-urakan-kuukauden-indeksiarvo db urakka-id hoitokauden-alkuvuosi 8))
          tavoitehinnan-oikaisut (valikatselmus-q/hae-tavoitehinnan-muutokset-hoitokaudelle db {:urakkaid urakka-id :hoitokauden_alkuvuosi hoitokauden-alkuvuosi})
          tavoitehinnan-oikaisut-summa (apply + (map #(or (:summa %) 0) tavoitehinnan-oikaisut))
          hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta (maarita-hv-lopun-tavoitehinta db kayttaja hoitokauden-alkuvuosi valittu-hoitokausi urakka-id urakan-alkuvuosi budjettitavoite-vuodelle)
          hoitovuoden-lopun-indeksikorjaus-summa (laske-hoitovuoden-lopun-indeksikorjaus urakan-alkuvuosi hoitokauden-indeksikuukaudet alkuperainen-pisteluku tavoitehinnan-oikaisut-summa hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta)
          hoitokauden_lopun_tavoitehinta (maarita-hv-lopun-tavoitehinta-indeksipaatoksella db kayttaja hoitokauden-alkuvuosi valittu-hoitokausi urakka-id urakan-alkuvuosi budjettitavoite-vuodelle hoitovuoden-lopun-indeksikorjaus-summa)
          validaatio (if-not (= (konversio/konvertoi->int hoitokauden_lopun_tavoitehinta) (konversio/konvertoi->int (:hoitokauden_lopun_tavoitehinta paatos)))
                       (conj validaatio (str "Päätöksen hoitokauden lopun tavoitehinta ei täsmää suunnitelman kanssa.
                       Suunniteltu hoitokauden lopun tavoitehinta: " hoitokauden_lopun_tavoitehinta "€.
                       Päätöksessä annettu hoitokauden lopun tavoitehinta: " (:hoitokauden_lopun_tavoitehinta paatos) " €"))
                       validaatio)

          ;; Verrataan tietokannan hoitokauden alun tavoitehintaa saatuun hoitokauden alun tavoitehintaan
          hoitokauden-alun-tavoitehinta (valikatselmus-q/hae-hoitokauden-alun-indeksikorjattu-tavoitehinta db {:urakka-id urakka-id :hoitokauden-alkuvuosi hoitokauden-alkuvuosi})
          validaatio (if-not (= (konversio/konvertoi->int hoitokauden-alun-tavoitehinta) (konversio/konvertoi->int (:hoitokauden_alun_tavoitehinta paatos)))
                       (conj validaatio (str "Päätöksen tavoitehinta ei täsmää suunnitelman kanssa.
                       Suunniteltu hoitokauden alun tavoitehinta:" (fmt/euro-opt false false hoitokauden-alun-tavoitehinta) "€.
                       Päätöksen annettu hoitokauden alun tavoitehinta: " (fmt/euro-opt false false (:hoitokauden_alun_tavoitehinta paatos)) " €"))
                       validaatio)
          ;; Jos validointi on kunnossa, niin luodaan tavoitepalkkiokulu
          kulu_id (when-not (seq validaatio)
                    ;; Viimeisenä hoitovuotena tehdään tilaajalle kululasku koko alituksesta. Muuten vain tavoitepalkkio
                    (if-not viimeinen-hoitovuosi?
                      (paatos-apurit/tallenna-kulu db paatos kayttaja :tavoitehinnan-alitus (:tavoitepalkkio paatos))
                      (paatos-apurit/tallenna-kulu db paatos kayttaja :tavoitehinnan-alitus (:alituksen_maara paatos))))
          paatos (assoc paatos :kulu_id kulu_id)
          _ (if (seq validaatio)
              (heita-virhe (str "Virheellinen päätös: " (string/join ", " validaatio)))
              (paatos-kyselyt/tee-tavoitehinnan-alituspaatos db paatos))]

      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn poista-tavoitehinnan-alituspaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "poista-tavoitehinnan-alituspaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [;; Jos päätöksellä on kulu, niin poisteatan se samalla
          _ (when (:kulu_id paatos)
              (kulut-kyselyt/poista-kulu-tietokannasta db kayttaja
                {:urakka-id (:urakkaid paatos) :id (:kulu_id paatos)}))

          _ (paatos-kyselyt/poista-tavoitehinnan-alituspaatos db (:urakkaid paatos) (:id kayttaja) (:id paatos))]

      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn tee-tavoitehinnan-ylityspaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "tee-tavoitehinnan-ylityspaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [validaatio #{}
          urakka-id (:urakkaid paatos)
          urakan-tiedot (first (q-urakat/hae-urakka db urakka-id))
          urakan-alkuvuosi (-> urakan-tiedot (get :alkupvm) pvm/vuosi)
          hoitokauden-alkuvuosi (:hoitokauden_alkuvuosi paatos)
          hoitokauden-alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
          hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi))
          valittu-hoitokausi [hoitokauden-alkupvm hoitokauden-loppupvm]
          ;; Varmistetaan, että päätöstä ei ole vielä tehty
          olemassaoleva-paatos (first (paatos-kyselyt/hae-tavoitehinnnan-ylitys-paatokset db {:urakkaid urakka-id
                                                                                              :hoitokauden_alkuvuosi hoitokauden-alkuvuosi}))
          validaatio (if olemassaoleva-paatos
                       (conj validaatio (str "Päätös on jo tehty tälle hoitokaudelle. Päivitä selain."))
                       validaatio)

          ;; Verrataan tietokannan tavoitehintaa saatuun tavoitehintaan
          koko-budjettitavoite (budjettisuunnittelu-q/hae-budjettitavoite db {:urakka urakka-id})
          ;; Valitaan tämän käytetyn hoitovuoden budjettitavoite
          budjettitavoite-vuodelle (some #(when (= (:hoitokauden-alkuvuosi %) hoitokauden-alkuvuosi) %) koko-budjettitavoite)


          oikaistu-tavoitehinta (:tavoitehinta-oikaistu budjettitavoite-vuodelle)
          hoitokauden-indeksikuukaudet (hae-hoitovuoden-indeksiluvut db urakka-id hoitokauden-alkuvuosi)
          alkuperainen-pisteluku (:arvo (indeksipalvelu/hae-urakan-kuukauden-indeksiarvo db urakka-id hoitokauden-alkuvuosi 8))
          tavoitehinnan-oikaisut (valikatselmus-q/hae-tavoitehinnan-muutokset-hoitokaudelle db {:urakkaid urakka-id :hoitokauden_alkuvuosi hoitokauden-alkuvuosi})
          tavoitehinnan-oikaisut-summa (apply + (map #(or (:summa %) 0) tavoitehinnan-oikaisut))
          hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta (maarita-hv-lopun-tavoitehinta db kayttaja hoitokauden-alkuvuosi valittu-hoitokausi urakka-id urakan-alkuvuosi budjettitavoite-vuodelle)
          hoitovuoden-lopun-indeksikorjaus-summa (laske-hoitovuoden-lopun-indeksikorjaus urakan-alkuvuosi hoitokauden-indeksikuukaudet alkuperainen-pisteluku tavoitehinnan-oikaisut-summa hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta)

          hoitovuoden-lopun-tavoitehinta (maarita-hv-lopun-tavoitehinta-indeksipaatoksella db kayttaja hoitokauden-alkuvuosi valittu-hoitokausi urakka-id urakan-alkuvuosi budjettitavoite-vuodelle hoitovuoden-lopun-indeksikorjaus-summa)
          validaatio (if-not (= (konversio/konvertoi->int hoitovuoden-lopun-tavoitehinta) (konversio/konvertoi->int (:tavoitehinta paatos)))
                       (conj validaatio (str "Tavoitehinta ei täsmää suunnitelman kanssa.
                       Hoitovuoden lopun tavoitehinta: " (fmt/euro-opt false false hoitovuoden-lopun-tavoitehinta) " €.
                       Päätöksen mukainen tavoitehinta: " (fmt/euro-opt false false (:tavoitehinta paatos)) " €"))
                       validaatio)

          ;; Jos validointi on kunnossa, niin luodaan tavoitehinnan ylityskulu - jonka maksaa urakoitsija
          kulu_id (when-not (seq validaatio)
                    (paatos-apurit/tallenna-kulu db paatos kayttaja :tavoitehinnan-ylitys (:urakoitsija_maksaa paatos)))
          paatos (assoc paatos :kulu_id kulu_id)
          _ (if (seq validaatio)
              (heita-virhe (str "Virheellinen päätös: " (string/join ", " validaatio)))
              (paatos-kyselyt/tee-tavoitehinnan-ylityspaatos db paatos))]

      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn poista-tavoitehinnan-ylityspaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "poista-tavoitehinnan-ylityspaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [;; Jos päätöksellä on kulu, niin poisteatan se samalla
          _ (when (:kulu_id paatos)
              (kulut-kyselyt/poista-kulu-tietokannasta db kayttaja
                {:urakka-id (:urakkaid paatos) :id (:kulu_id paatos)}))
          _ (paatos-kyselyt/poista-tavoitehinnan-ylityspaatos db (:urakkaid paatos) (:id kayttaja) (:id paatos))]
      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn tee-kattohinnan-ylityspaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "tee-kattohinnan-ylityspaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [validaatio #{}
          urakka-id (:urakkaid paatos)
          urakan-tiedot (first (q-urakat/hae-urakan-tiedot db urakka-id))
          urakan-alkuvuosi (-> urakan-tiedot :alkupvm pvm/vuosi)
          urakan-loppuvuosi (-> urakan-tiedot :loppupvm pvm/vuosi)
          urakan-loppuvuoden-alkuvuosi (dec urakan-loppuvuosi) ;; Viimeisen hoitovuoden alkuvuosi käytännössä
          urakan-parametrit (first (q-urakat/hae-urakan-parametrit db urakka-id))
          hoitokauden-alkuvuosi (:hoitokauden_alkuvuosi paatos)
          hoitokauden-alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
          hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi))
          valittu-hoitokausi [hoitokauden-alkupvm hoitokauden-loppupvm]
          ;; Varmistetaan, että päätöstä ei ole vielä tehty
          olemassaoleva-paatos (first (paatos-kyselyt/hae-kattohinta-paatokset db {:urakkaid urakka-id
                                                                                   :hoitokauden_alkuvuosi hoitokauden-alkuvuosi}))
          validaatio (if olemassaoleva-paatos
                       (conj validaatio (str "Päätös on jo tehty tälle hoitokaudelle. Päivitä selain."))
                       validaatio)

          ;; Verrataan tietokannan kattohintaa saatuun kattohintaan
          koko-budjettitavoite (budjettisuunnittelu-q/hae-budjettitavoite db {:urakka urakka-id})
          ;; Valitaan tämän käytetyn hoitovuoden budjettitavoite
          budjettitavoite-vuodelle (some #(when (= (:hoitokauden-alkuvuosi %) hoitokauden-alkuvuosi) %) koko-budjettitavoite)
          hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia (:hoitovuoden-lopun-kattohinta budjettitavoite-vuodelle)
          oikaistu-tavoitehinta (:tavoitehinta-oikaistu budjettitavoite-vuodelle)

          hoitokauden-indeksikuukaudet (hae-hoitovuoden-indeksiluvut db urakka-id hoitokauden-alkuvuosi)
          alkuperainen-pisteluku (:arvo (indeksipalvelu/hae-urakan-kuukauden-indeksiarvo db urakka-id hoitokauden-alkuvuosi 8))

          ;; Haetaan pysyviin muutoksiin perustuvat tiedot
          kirjallisesti-sovitut-muutokset (:kirjallisesti-sovitut-muutokset budjettitavoite-vuodelle)

          muutos-rahavaraukset (rahavaraus-kyselyt/muutosten-rahavaraukset db urakka-id hoitokauden-alkuvuosi)
          tehtava-ja-maaramuutokset (when (:muutosten_hallinta urakan-parametrit)
                                      (muutos-palvelu/hae-tehtava-maaramuutokset db kayttaja
                                        {:urakka-id urakka-id
                                         :laskenta-automatiikka? true
                                         :hoitokaudet (hoitokaudet-vektorimuotoon (q-urakat/hae-urakan-hoitokaudet db urakka-id))
                                         :valittu-hoitokausi valittu-hoitokausi}))
          rahavarausmuutos-summa (or (:tavoitehinnan-muutos (last muutos-rahavaraukset)) 0)
          tehtava-ja-maaramuutos-summa (if tehtava-ja-maaramuutokset
                                         (reduce + 0 (keep :tavoitehinnan_muutos tehtava-ja-maaramuutokset))
                                         0)
          ;; Varmistetaan, että urakan muutosten hallinta on päällä
          taman-vuoden-muutokset-summa (if (:muutosten_hallinta urakan-parametrit)
                                         (+ (or kirjallisesti-sovitut-muutokset 0) (or tehtava-ja-maaramuutos-summa 0) (or rahavarausmuutos-summa 0))
                                         0)
          arvonvahennykset (valikatselmus-q/hae-tavoitehintaan-vaikuttavat-arvonvahennykset db {:urakka-id urakka-id
                                                                                                :alkupvm (first valittu-hoitokausi)
                                                                                                :loppupvm (second valittu-hoitokausi)
                                                                                                :hoitokauden-alkuvuosi hoitokauden-alkuvuosi})
          thv-arvonvahennykset-yht (apply + (map #(:maara %) arvonvahennykset))
          ;; Hoitovuoden lopun kattohintaa ei saada ikävä kyllä suoraa mitenkään tietokannasta. Se täytyy laskea
          tavoitehinnan-oikaisut (valikatselmus-q/hae-tavoitehinnan-muutokset-hoitokaudelle db {:urakkaid urakka-id :hoitokauden_alkuvuosi hoitokauden-alkuvuosi})
          ;; Tavoitehinnan oikaisut on -24 asti käytössä.
          tavoitehinnan-oikaisut-summa (if tavoitehinnan-oikaisut (apply + (map #(or (:summa %) 0) tavoitehinnan-oikaisut)) 0)
          mhu+urakka? (= "mhu+" (:sopimustyyppi urakan-tiedot))
          mhu-tyyppi (v-apurit/urakan-hoitotyyppi mhu+urakka?)
          mahdolliset-paatokset (v-apurit/kaikki-mahdolliset-paatokset mhu-tyyppi urakan-alkuvuosi urakan-loppuvuosi hoitokauden-alkuvuosi)
          ;; Haetaan tietokantaan mahdollisesti tallennetut päätökset
          tietokanta-paatokset (paatos-kyselyt/hae-paatokset db mahdolliset-paatokset urakka-id hoitokauden-alkuvuosi)
          hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta (maarita-hv-lopun-tavoitehinta db kayttaja hoitokauden-alkuvuosi valittu-hoitokausi urakka-id urakan-alkuvuosi budjettitavoite-vuodelle)
          hoitovuoden-lopun-indeksikorjaus-summa (laske-hoitovuoden-lopun-indeksikorjaus urakan-alkuvuosi hoitokauden-indeksikuukaudet alkuperainen-pisteluku tavoitehinnan-oikaisut-summa hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta)
          lopullinen-hoitovuoden-lopun-kattohinta (laske-lopullinen-hoitovuoden-lopun-kattohinta tietokanta-paatokset urakan-alkuvuosi
                                                    hoitokauden-alkuvuosi taman-vuoden-muutokset-summa thv-arvonvahennykset-yht
                                                    hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia hoitovuoden-lopun-indeksikorjaus-summa urakan-parametrit)

          validaatio (if (< (:siirrettava_maara paatos) 0)
                       (conj validaatio (str "Siirrettävä määrä on pienempi 0,00 €."))
                       validaatio)

          validaatio (if (> (:siirrettava_maara paatos) (round2 2 (:ylityksen_maara paatos)))
                       (conj validaatio (str "Siirrettävä määrä on suurempi kuin ylityksen määrä."))
                       validaatio)

          validaatio (if (> (:urakoitsija_maksaa paatos) (:ylityksen_maara paatos))
                       (conj validaatio (str "Urakoitsijan maksu ei voi olla suurempi kuin kattohinnan ylitys."))
                       validaatio)

          validaatio (if (> (+ (:urakoitsija_maksaa paatos) (:siirrettava_maara paatos)) (:ylityksen_maara paatos))
                       (conj validaatio (str "Urakoitsijan ja siirrettävä määrä ylittää maksimiarvon."))
                       validaatio)

          validaatio (if-not (= (konversio/konvertoi->int lopullinen-hoitovuoden-lopun-kattohinta) (konversio/konvertoi->int (:kattohinta paatos)))
                       (conj validaatio (str "Kattohinta ei täsmää suunnitelman kanssa.
                       Hoitovuoden lopun suunniteltu kattohinta:" (fmt/euro-opt false false lopullinen-hoitovuoden-lopun-kattohinta) " €.
                       Päätöksen mukainen kattohinta: " (fmt/euro-opt false false (:kattohinta paatos)) " €"))
                       validaatio)

          ;; Validoi siirto ja 3% rajoitukset, jos ne on annettu
          validaatio (if (and (:kattohintaylityksen_siirron_prosenttirajoitus urakan-parametrit) (> (:siirrettava_maara paatos) (:maksimi_siirrettava_maara paatos)))
                       (conj validaatio (str "Siirron rajoitus ylitetty.
                       Maksimi siirto voi olla " (fmt/euro-opt false false (:maksimi_siirrettava_maara paatos)) " €."))
                       validaatio)

          ;; Validoi siirto viimeisenä hoitovuotena
          validaatio (if (and (= hoitokauden-alkuvuosi urakan-loppuvuoden-alkuvuosi) (> (:siirrettava_maara paatos) 0))
                       (conj validaatio (str "Viimeisenä hoitovuodena ei voida siirtää kuluja seuraavalle vuodelle.
                       Poista siirron osuus."))
                       validaatio)

          ;; Jos validointi on kunnossa, niin luodaan kattohinnan ylityskulu - jonka maksaa urakoitsija
          kulu_id (when-not (seq validaatio)
                    (paatos-apurit/tallenna-kulu db paatos kayttaja :kattohinnan-ylitys (:urakoitsija_maksaa paatos)))
          paatos (assoc paatos :kulu_id kulu_id)
          vastaus (if (seq validaatio)
                    (heita-virhe (str (string/join ", " validaatio)))
                    (do
                      (paatos-kyselyt/tee-kattohinnan-ylityspaatos db paatos)
                      ;; Hae välikatselmuksen tiedot
                      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)})))]
      vastaus)))

(defn poista-kattohinnan-ylityspaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "poista-kattohinnan-ylityspaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [;; Jos päätöksellä on kulu, niin poisteatan se samalla
          _ (when (:kulu_id paatos)
              (kulut-kyselyt/poista-kulu-tietokannasta db kayttaja
                {:urakka-id (:urakkaid paatos) :id (:kulu_id paatos)}))
          _ (paatos-kyselyt/poista-kattohinnan-ylityspaatos db (:urakkaid paatos) (:id kayttaja) (:id paatos))]

      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn tee-hoitokauden-lopun-indeksikorjauspaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "tee-hoitokauden-lopun-indeksikorjauspaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [validaatio #{}
          urakka-id (:urakkaid paatos)
          urakan-tiedot (first (q-urakat/hae-urakan-tiedot db urakka-id))
          urakan-alkuvuosi (-> urakan-tiedot :alkupvm pvm/vuosi)
          hoitokauden-alkuvuosi (:hoitokauden_alkuvuosi paatos)
          hoitokauden-alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
          hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi))
          valittu-hoitokausi [hoitokauden-alkupvm hoitokauden-loppupvm]

          ;; Varmista, että päätöstä ei ole vielä tehty
          olemassaoleva-paatos (first (paatos-kyselyt/hae-indeksikorjauspaatokset db {:urakkaid urakka-id
                                                                                      :hoitokauden_alkuvuosi hoitokauden-alkuvuosi}))
          koko-budjettitavoite (budjettisuunnittelu-q/hae-budjettitavoite db {:urakka urakka-id})
          ;; Valitaan tämän käytetyn hoitovuoden budjettitavoite
          budjettitavoite-vuodelle (some #(when (= (:hoitokauden-alkuvuosi %) hoitokauden-alkuvuosi) %) koko-budjettitavoite)
          validaatio (if olemassaoleva-paatos
                       (conj validaatio (str "Päätös on jo tehty tälle hoitokaudelle. Päivitä selain."))
                       validaatio)

          ;; Verrataan tietokannan tavoitehintaa saatuun tavoitehintaan - tässä tavoitehinnassa ei ole tämän vuoden aktiivisia pysyviä muutoksia, mutta menneet pysyvät muutokset on.
          hk-alun-indkorj-tavoitehinta (:tavoitehinta-indeksikorjattu budjettitavoite-vuodelle)
          _ (println "TIETOKANTA:" hk-alun-indkorj-tavoitehinta "PÄÄTÖS/FRONT:" (:hv_alun_indkorj_tavoitehinta paatos))
          validaatio (if-not (= (konversio/konvertoi->int hk-alun-indkorj-tavoitehinta) (konversio/konvertoi->int (:hv_alun_indkorj_tavoitehinta paatos)))
                       (conj validaatio
                         (str "Hoitovuoden alun indeksikorjattu tavoitehinta ei täsmää suunnitelman kanssa.
                         Suunniteltu hoitokauden alun indeksikorjattu tavoitehinta: " (fmt/euro-opt false false hk-alun-indkorj-tavoitehinta) "€.
                         Päätöksen mukainen tavoitehinta: " (fmt/euro-opt false false (:hv_alun_indkorj_tavoitehinta paatos)) " €"))
                       validaatio)

          ;; Lasketaan hoitovuoden lopun tavoitehinta ennen indeksikorjausta
          ;; Voidaan hakea indeksikorjattu tavoitehinta, koska indeksikorjauspäätöstä ei ole tässä vaiheessa vielä tallennettu, joten sitä ei löydy
          hv-lopun-indeksikorjaamaton-tavoitehinta (maarita-hv-lopun-tavoitehinta db kayttaja hoitokauden-alkuvuosi valittu-hoitokausi urakka-id urakan-alkuvuosi budjettitavoite-vuodelle)

          validaatio (if-not (= (konversio/konvertoi->int hv-lopun-indeksikorjaamaton-tavoitehinta) (konversio/konvertoi->int (:hv_lopun_tavoitehinta_ennen_indkorj paatos)))
                       (conj validaatio (str "Hoitovuoden lopun tavoitehinta ennen indeksikorjausta ei täsmää suunnitelman kanssa.
                       Suunniteltu hoitovuoden lopun indeksikorjaamaton tavoitehinta: " (fmt/euro-opt false false hv-lopun-indeksikorjaamaton-tavoitehinta) "€.
                       Päätöksen mukainen hoitovuoden lopun tavoitehinta ennen indeksikorjausta: " (fmt/euro-opt false false (:hv_lopun_tavoitehinta_ennen_indkorj paatos)) " €"))
                       validaatio)

          _ (if (seq validaatio)
              (heita-virhe (str "Virheellinen päätös: " (string/join ", " validaatio)))
              (paatos-kyselyt/tee-indeksikorjauspaatos db paatos))]
      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn poista-indeksikorjauspaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "poista-indeksikorjauspaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [_ (paatos-kyselyt/poista-indeksikorjauspaatos db (:urakkaid paatos) (:id kayttaja) (:id paatos))]

      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn tee-hv-lopun-tavoite-ja-kattohintapaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "tee-hv-lopun-tavoite-ja-kattohintapaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [validaatio #{}
          urakka-id (:urakkaid paatos)
          urakan-tiedot (first (q-urakat/hae-urakan-tiedot db urakka-id))
          urakan-loppuvuosi (dec (-> urakan-tiedot :loppupvm pvm/vuosi)) ;; Viimeisen hoitovuoden alkuvuosi käytännössä
          urakan-parametrit (first (q-urakat/hae-urakan-parametrit db {:urakkaid urakka-id}))
          urakan-alkuvuosi (-> urakan-tiedot :alkupvm pvm/vuosi)
          hoitokauden-alkuvuosi (:hoitokauden_alkuvuosi paatos)
          hoitokauden-alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
          hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi))
          valittu-hoitokausi [hoitokauden-alkupvm hoitokauden-loppupvm]
          indeksikorjauspaatos (first (paatos-kyselyt/hae-hoitokauden-indeksikorjaus-paatokset db {:urakkaid urakka-id
                                                                                                   :hoitokauden_alkuvuosi hoitokauden-alkuvuosi}))
          ;; Varmista, että päätöstä ei ole vielä tehty
          olemassaoleva-paatos (first (paatos-kyselyt/hae-hoitokauden-lopun-hinta-paatokset db {:urakkaid urakka-id
                                                                                                :hoitokauden_alkuvuosi hoitokauden-alkuvuosi}))
          validaatio (if olemassaoleva-paatos
                       (conj validaatio (str "Päätös on jo tehty tälle hoitokaudelle. Päivitä selain."))
                       validaatio)

          ;; Verrataan tietokannan tavoitehintaa saatuun tavoitehintaan
          koko-budjettitavoite (budjettisuunnittelu-q/hae-budjettitavoite db {:urakka urakka-id})
          ;; Valitaan tämän käytetyn hoitovuoden budjettitavoite
          budjettitavoite-vuodelle (some #(when (= (:hoitokauden-alkuvuosi %) hoitokauden-alkuvuosi) %) koko-budjettitavoite)
          oikaistu-tavoitehinta (:tavoitehinta-oikaistu budjettitavoite-vuodelle)
          hoitokauden-indeksikuukaudet (hae-hoitovuoden-indeksiluvut db urakka-id hoitokauden-alkuvuosi)
          alkuperainen-pisteluku (:arvo (indeksipalvelu/hae-urakan-kuukauden-indeksiarvo db urakka-id hoitokauden-alkuvuosi 8))
          tavoitehinnan-oikaisut (valikatselmus-q/hae-tavoitehinnan-muutokset-hoitokaudelle db {:urakkaid urakka-id :hoitokauden_alkuvuosi hoitokauden-alkuvuosi})
          tavoitehinnan-oikaisut-summa (apply + (map #(or (:summa %) 0) tavoitehinnan-oikaisut))
          hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta (maarita-hv-lopun-tavoitehinta db kayttaja hoitokauden-alkuvuosi valittu-hoitokausi urakka-id urakan-alkuvuosi budjettitavoite-vuodelle)
          hoitovuoden-lopun-indeksikorjaus-summa (laske-hoitovuoden-lopun-indeksikorjaus urakan-alkuvuosi hoitokauden-indeksikuukaudet alkuperainen-pisteluku tavoitehinnan-oikaisut-summa hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta)
          hoitovuoden-lopun-tavoitehinta (maarita-hv-lopun-tavoitehinta-indeksipaatoksella db kayttaja hoitokauden-alkuvuosi valittu-hoitokausi urakka-id urakan-alkuvuosi budjettitavoite-vuodelle hoitovuoden-lopun-indeksikorjaus-summa)
          laskettu-tavoitehinta (round2 2 hoitovuoden-lopun-tavoitehinta)
          paatoksen-tavoitehinta (round2 2 (:tavoitehinta_jalkeen paatos))
          validaatio (if-not (= laskettu-tavoitehinta paatoksen-tavoitehinta)
                       (conj validaatio (str "Hoitovuoden lopun tavoitehinta ei täsmää suunnitelman kanssa.
                       Hoitovuoden lopun tavoitehinta: " (fmt/euro-opt false false hoitovuoden-lopun-tavoitehinta) " €.
                       Päätöksen mukainen tavoitehinta: " (fmt/euro-opt false false (:tavoitehinta_jalkeen paatos)) " €"))
                       validaatio)

          hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia (:hoitovuoden-lopun-kattohinta budjettitavoite-vuodelle)
          mhu+urakka? (= "mhu+" (:sopimustyyppi urakan-tiedot))
          mhu-tyyppi (v-apurit/urakan-hoitotyyppi mhu+urakka?)
          kaikki-mahdolliset-paatokset (v-apurit/kaikki-mahdolliset-paatokset mhu-tyyppi urakan-alkuvuosi urakan-loppuvuosi hoitokauden-alkuvuosi)
          tietokanta-paatokset (paatos-kyselyt/hae-paatokset db kaikki-mahdolliset-paatokset urakka-id hoitokauden-alkuvuosi)
          ;; Haetaan pysyviin muutoksiin perustuvat tiedot
          kirjallisesti-sovitut-muutokset (:kirjallisesti-sovitut-muutokset budjettitavoite-vuodelle)

          muutos-rahavaraukset (rahavaraus-kyselyt/muutosten-rahavaraukset db urakka-id hoitokauden-alkuvuosi)
          tehtava-ja-maaramuutokset (when (:muutosten_hallinta urakan-parametrit)
                                      (muutos-palvelu/hae-tehtava-maaramuutokset db kayttaja
                                        {:urakka-id urakka-id
                                         :laskenta-automatiikka? true
                                         :hoitokaudet (hoitokaudet-vektorimuotoon (q-urakat/hae-urakan-hoitokaudet db urakka-id))
                                         :valittu-hoitokausi valittu-hoitokausi}))
          rahavarausmuutos-summa (or (:tavoitehinnan-muutos (last muutos-rahavaraukset)) 0)
          tehtava-ja-maaramuutos-summa (if tehtava-ja-maaramuutokset
                                         (reduce + 0 (keep :tavoitehinnan_muutos tehtava-ja-maaramuutokset))
                                         0)
          ;; Varmistetaan, että urakan muutosten hallinta on päällä
          taman-vuoden-muutokset-summa (if (:muutosten_hallinta urakan-parametrit)
                                         (+ (or kirjallisesti-sovitut-muutokset 0) (or tehtava-ja-maaramuutos-summa 0) (or rahavarausmuutos-summa 0))
                                         0)
          arvonvahennykset (valikatselmus-q/hae-tavoitehintaan-vaikuttavat-arvonvahennykset db {:urakka-id urakka-id
                                                                                                :alkupvm (first valittu-hoitokausi)
                                                                                                :loppupvm (second valittu-hoitokausi)
                                                                                                :hoitokauden-alkuvuosi hoitokauden-alkuvuosi})
          thv-arvonvahennykset-yht (apply + (map #(:maara %) arvonvahennykset))
          lopullinen-hoitovuoden-lopun-kattohinta (laske-lopullinen-hoitovuoden-lopun-kattohinta tietokanta-paatokset urakan-alkuvuosi
                                                    hoitokauden-alkuvuosi taman-vuoden-muutokset-summa thv-arvonvahennykset-yht
                                                    hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia hoitovuoden-lopun-indeksikorjaus-summa urakan-parametrit)

          validaatio (if-not (= (konversio/konvertoi->int lopullinen-hoitovuoden-lopun-kattohinta) (konversio/konvertoi->int (:kattohinta paatos)))
                       (conj validaatio (str "Kattohinta ei täsmää suunnitelman kanssa.
                       Hoitovuoden lopun kattohinta: " (fmt/euro-opt false false lopullinen-hoitovuoden-lopun-kattohinta) " €.
                       Päätöksen mukainen kattohinta: " (fmt/euro-opt false false (:kattohinta paatos)) " €"))
                       validaatio)

          _ (if (seq validaatio)
              (heita-virhe (str "Virheellinen päätös: " (string/join ", " validaatio)))
              (paatos-kyselyt/tee-hoitokauden-lopun-hintapaatos db paatos))

          ;; Laske lopullinen lupausten kustannusennuste kun välikatselmus on tehty
          _ (let [toteutunut-tavoitehinta (:tavoitehinta_jalkeen paatos)
                  kustannukset-jarjestettyna (hae-kustannukset-jarjestettyna
                                               db urakka-id hoitokauden-alkuvuosi
                                               (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
                                               (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi)))
                  toteutuneet-kustannukset (get-in kustannukset-jarjestettyna [:yhteensa :yht-toteutunut-summa])
                  paatos-pvm (pvm/nyt)
                  user-id (:id kayttaja)]
              (lupaus-palvelu/laske-lopullinen-kustannusennuste!
                db urakka-id hoitokauden-alkuvuosi toteutunut-tavoitehinta
                toteutuneet-kustannukset paatos-pvm user-id))]
      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))


(defn poista-hoitovuoden-lopun-hintapaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "poista-hoitovuoden-lopun-hintapaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [_ (paatos-kyselyt/poista-hoitovuoden-lopun-hintapaatos db (:urakkaid paatos) (:id kayttaja) (:id paatos))]

      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn tee-hoidonjohtopalkkion-muutospaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/info "valikatselmus :: tee-hoidonjohtopalkkion-muutospaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [validaatio #{}
          urakkaid (:urakkaid paatos)
          urakan-tiedot (first (q-urakat/hae-urakan-tiedot db urakkaid))
          urakan-alkuvuosi (-> urakan-tiedot :alkupvm pvm/vuosi)
          hoitokauden-alkuvuosi (:hoitokauden_alkuvuosi paatos)
          hoitokauden-alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
          hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi))
          valittu-hoitokausi [hoitokauden-alkupvm hoitokauden-loppupvm]
          budjettitavoite (budjettisuunnittelu-q/hae-budjettitavoite db {:urakka urakkaid})
          ;; Otetaan käytyn hoitovuoden budjetti
          budjettitavoite-vuodelle (some #(when (= (:hoitokauden-alkuvuosi %) hoitokauden-alkuvuosi) %) budjettitavoite)

          ;; Varmista, että päätöstä ei ole vielä tehty
          olemassaoleva-paatos (first (paatos-kyselyt/hae-hoidonjohtopalkkiopaatokset db {:urakkaid urakkaid
                                                                                          :hoitokauden_alkuvuosi hoitokauden-alkuvuosi}))
          validaatio (if olemassaoleva-paatos
                       (conj validaatio (str "Päätös on jo tehty tälle hoitokaudelle. Päivitä selain."))
                       validaatio)

          ;; Verrataan tietokannan tavoitehintaa saatuun tavoitehintaan
          hoitovuoden-alun-tavoitehinta-ilman-indeksikorjausta (hae-hoitovuoden-alun-tavoitehinta-ilman-indeksitarkistuksia db urakkaid hoitokauden-alkuvuosi)
          hoitokauden-lopun-indeksikorjaamaton-tavoitehinta (maarita-hv-lopun-tavoitehinta
                                                              db kayttaja hoitokauden-alkuvuosi valittu-hoitokausi urakkaid urakan-alkuvuosi
                                                              budjettitavoite-vuodelle hoitovuoden-alun-tavoitehinta-ilman-indeksikorjausta)
          validaatio (if-not (= (konversio/konvertoi->int hoitokauden-lopun-indeksikorjaamaton-tavoitehinta) (konversio/konvertoi->int (:hv_lopun_indkorjaamaton_tavoitehinta paatos)))
                       (conj validaatio (str "Tavoitehinta ei täsmää suunnitelman kanssa.
                       Suunniteltu tavoitehinta:" (fmt/euro-opt false false hoitokauden-lopun-indeksikorjaamaton-tavoitehinta) "€.
                       Päätöksen mukainen tavoitehinta: " (fmt/euro-opt false false (:hv_lopun_indkorjaamaton_tavoitehinta paatos)) " €"))
                       validaatio)
          tarjouksen-tavoitehinta (lupaus-palvelu/maarita-urakan-tavoitehinta db urakkaid (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi))
          validaatio (if-not (= (konversio/konvertoi->int tarjouksen-tavoitehinta) (konversio/konvertoi->int (:tarjouksen_tavoitehinta paatos)))
                       (conj validaatio (str "Tarjouksen tavoitehinta ei täsmää suunnitelman kanssa.
                       Tarjouksen tavoitehinta:" (fmt/euro-opt false false tarjouksen-tavoitehinta) "€.
                       Päätöksen mukainen tarjouksen tavoitehinta: " (fmt/euro-opt false false (:tarjouksen-tavoitehinta paatos)) " €"))
                       validaatio)

          hoidonjohtopalkkio (:budjetoitu_summa_indeksikorjattu
                               (first (paatos-kyselyt/hae-budjetoitu-hoidonjohtopalkkio-hoitokaudelle db {:urakkaid urakkaid
                                                                                                          :alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
                                                                                                          :loppupvm (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi))})))
          validaatio (if-not (= (konversio/konvertoi->int hoidonjohtopalkkio) (konversio/konvertoi->int (:hoidonjohtopalkkio paatos)))
                       (conj validaatio (str "Hoidonjohtopalkkio ei täsmää suunnitelman kanssa.
                       Suunniteltu hoidonjohtopalkkio:" (fmt/euro-opt false false hoidonjohtopalkkio) "€.
                       Päätöksen mukainen hoidonjohtopalkkio: " (fmt/euro-opt false false (:hoidonjohtopalkkio paatos)) " €"))
                       validaatio)
          ;; Luodaan päätöksen mukainen kulu, jos hoitovuoden lopun tavoitehinta poikkeaa yli 5% tarjouksen tavoitehinnasta.
          kulu_id (when (and (not (seq validaatio)) (or (< (:muutosprosentti paatos) -5) (> (:muutosprosentti paatos) 5)))
                    (paatos-apurit/tallenna-kulu db paatos kayttaja :hoidonjohtopalkkion-muutos
                      ;; Osassa päätöksistä summat on ristiriidassa kulujen summien kanssa. Joten ne muokataan aina kululle eri päin.
                      ;; Tehdään se hoidonjohtopalkiolle tässä, niin se menee kululle oikein
                      (* -1 (:hoidonjohtopalkkio_muutos paatos)) false))

          ;; Jos muutosprosentti on yli 5%, niin kulu luodaan, muuten kulua ei luoda. Kulu voi olla siis nil
          paatos (assoc paatos :kulu_id kulu_id)

          _ (if (seq validaatio)
              (heita-virhe (str "Virheellinen päätös: " (string/join ", " validaatio)))
              (paatos-kyselyt/tee-hoidonjohtopalkkiomuutospaatos db paatos))]
      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn poista-hoidonjohtopalkkion-muutospaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "poista-hoidonjohtopalkkion-muutospaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [;; Jos päätöksellä on kulu, niin poisteatan se samalla
          _ (when (:kulu_id paatos)
              (kulut-kyselyt/poista-kulu-tietokannasta db kayttaja
                {:urakka-id (:urakkaid paatos) :id (:kulu_id paatos)}))
          _ (paatos-kyselyt/poista-hoidonjohtopalkkiomuutospaatos db (:urakkaid paatos) (:id kayttaja) (:id paatos))]

      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn tee-poytakirjan-raporttipaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/info "tee-poytakirjan-raporttipaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]

    ;; Varmista, että päätöstä ei ole vielä tehty
    (let [validaatio #{}
          olemassaoleva-paatos (first (paatos-kyselyt/hae-poytakirjan-raporttipaatokset db {:urakkaid (:urakkaid paatos)
                                                                                            :hoitokauden_alkuvuosi (:hoitokauden_alkuvuosi paatos)}))
          validaatio (if olemassaoleva-paatos
                       (conj validaatio (str "Päätös on jo tehty tälle hoitokaudelle. Päivitä selain."))
                       validaatio)

          _ (if (seq validaatio)
              (heita-virhe (str "Virheellinen päätös: " (string/join ", " validaatio)))
              (paatos-kyselyt/tee-poytakirjan-raporttipaatos db paatos))]
      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn poista-poytakirjan-raporttipaatos [db kayttaja paatos]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-kulut-valikatselmus kayttaja (:urakkaid paatos))
  (log/debug "poista-poytakirjan-raporttipaatos :: paatos" (pr-str paatos))
  (jdbc/with-db-transaction [db db]
    (let [_ (paatos-kyselyt/poista-poytakirjan-raporttipaatos db (:urakkaid paatos) (:id kayttaja) (:id paatos))]

      ;; Hae välikatselmuksen tiedot
      (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid (:urakkaid paatos) :hoitovuosi (:hoitokauden_alkuvuosi paatos)}))))

(defn hae-urakan-hintoihin-vaikuttavat-tehdyt-paatokset [db urakkaid mhu-tyyppi urakan-alkuvuosi urakan-loppuvuosi
                                                         kuluva-hoitovuosi toteutuneet-kustannukset
                                                         hoitovuoden-lopun-kattohinta hoitovuoden-lopun-tavoitehinta]
  (let [; Haetaan ensin kaikki mahdolliset päätökset
        mahdolliset-paatokset (v-apurit/kaikki-mahdolliset-paatokset mhu-tyyppi urakan-alkuvuosi urakan-loppuvuosi kuluva-hoitovuosi)
        mahdolliset-paatokset (paatoskone/filtteroi-mahdolliset-paatokset mahdolliset-paatokset toteutuneet-kustannukset hoitovuoden-lopun-kattohinta hoitovuoden-lopun-tavoitehinta)
        ;; Poistetaan mahdollinen raporttipäätös
        mahdolliset-paatokset (remove (fn [rivi] (= (:nimi rivi) "Välikatselmuspöytäkirjaan liitettävät raportit")) mahdolliset-paatokset)
        ;; Haetaan tietokantaan mahdollisesti tallennetut päätökset
        tietokanta-paatokset (paatos-kyselyt/hae-paatokset db mahdolliset-paatokset urakkaid kuluva-hoitovuosi)
        ;; Poistetaan mahdollinen raporttipäätös
        tietokanta-paatokset (remove (fn [rivi] (= (:nimi rivi) "Välikatselmuspöytäkirjaan liitettävät raportit")) tietokanta-paatokset)]
    tietokanta-paatokset))

(defn hae-urakan-mahdolliset-paatokset
  "Yhteinen päätöstenhakufunktio"
  [db kayttaja {:keys [urakkaid kuluva-hoitovuosi]}]
  (let [urakan-tiedot (first (q-urakat/hae-urakan-tiedot db urakkaid))
        urakan-parametrit (first (q-urakat/hae-urakan-parametrit db {:urakkaid urakkaid}))
        urakan-alkuvuosi (-> urakan-tiedot :alkupvm pvm/vuosi)
        urakan-loppuvuosi (dec (-> urakan-tiedot :loppupvm pvm/vuosi)) ;; Viimeisen hoitovuoden alkuvuosi käytännössä
        hoitokauden-alkupvm (pvm/hoitokauden-alkupvm kuluva-hoitovuosi)
        hoitokauden-loppupvm (pvm/hoitokauden-loppupvm (inc kuluva-hoitovuosi))
        valittu-hoitokausi [hoitokauden-alkupvm hoitokauden-loppupvm]
        mhu+urakka? (= "mhu+" (:sopimustyyppi urakan-tiedot))
        mhu-tyyppi (v-apurit/urakan-hoitotyyppi mhu+urakka?)
        ;; Haetaan urakan taloustiedot, jotta tiedetään kuuluuko tavoitehinnan alitus, ylitys ja kattohinta pakettiin
        kustannukset (hae-kustannukset-jarjestettyna db urakkaid kuluva-hoitovuosi
                       (pvm/hoitokauden-alkupvm kuluva-hoitovuosi) (pvm/hoitokauden-loppupvm (inc kuluva-hoitovuosi)))
        toteutuneet-kustannukset (get-in kustannukset [:yhteensa :yht-toteutunut-summa])
        budjettitavoite (budjettisuunnittelu-q/hae-budjettitavoite db {:urakka urakkaid})
        ;; Otetaan käytyn hoitovuoden budjetti
        budjettitavoite-vuodelle (some #(when (= (:hoitokauden-alkuvuosi %) kuluva-hoitovuosi) %) budjettitavoite)
        oikaistu-tavoitehinta (:tavoitehinta-oikaistu budjettitavoite-vuodelle)
        hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia (:hoitovuoden-lopun-kattohinta budjettitavoite-vuodelle)
        hoitokauden-indeksikuukaudet (hae-hoitovuoden-indeksiluvut db urakkaid kuluva-hoitovuosi)
        alkuperainen-pisteluku (:arvo (indeksipalvelu/hae-urakan-kuukauden-indeksiarvo db urakkaid kuluva-hoitovuosi 8))
        tavoitehinnan-oikaisut (valikatselmus-q/hae-tavoitehinnan-muutokset-hoitokaudelle db {:urakkaid urakkaid :hoitokauden_alkuvuosi kuluva-hoitovuosi})
        tavoitehinnan-oikaisut-summa (apply + (map #(or (:summa %) 0) tavoitehinnan-oikaisut))
        hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta (maarita-hv-lopun-tavoitehinta db kayttaja kuluva-hoitovuosi valittu-hoitokausi urakkaid urakan-alkuvuosi budjettitavoite-vuodelle)
        hoitovuoden-lopun-indeksikorjaus-summa (laske-hoitovuoden-lopun-indeksikorjaus urakan-alkuvuosi hoitokauden-indeksikuukaudet alkuperainen-pisteluku tavoitehinnan-oikaisut-summa hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta)

        hoitovuoden-lopun-tavoitehinta (maarita-hv-lopun-tavoitehinta-indeksipaatoksella db kayttaja kuluva-hoitovuosi valittu-hoitokausi urakkaid urakan-alkuvuosi budjettitavoite-vuodelle hoitovuoden-lopun-indeksikorjaus-summa)
        kaikki-mahdolliset-paatokset (v-apurit/kaikki-mahdolliset-paatokset mhu-tyyppi urakan-alkuvuosi urakan-loppuvuosi kuluva-hoitovuosi)
        tietokanta-paatokset (paatos-kyselyt/hae-paatokset db kaikki-mahdolliset-paatokset urakkaid kuluva-hoitovuosi)
        ;; Haetaan pysyviin muutoksiin perustuvat tiedot
        kirjallisesti-sovitut-muutokset (:kirjallisesti-sovitut-muutokset budjettitavoite-vuodelle)

        muutos-rahavaraukset (rahavaraus-kyselyt/muutosten-rahavaraukset db urakkaid kuluva-hoitovuosi)
        tehtava-ja-maaramuutokset (when (:muutosten_hallinta urakan-parametrit)
                                    (muutos-palvelu/hae-tehtava-maaramuutokset db kayttaja
                                      {:urakka-id urakkaid
                                       :laskenta-automatiikka? true
                                       :hoitokaudet (hoitokaudet-vektorimuotoon (q-urakat/hae-urakan-hoitokaudet db urakkaid))
                                       :valittu-hoitokausi valittu-hoitokausi}))
        rahavarausmuutos-summa (or (:tavoitehinnan-muutos (last muutos-rahavaraukset)) 0)
        tehtava-ja-maaramuutos-summa (if tehtava-ja-maaramuutokset
                                       (reduce + 0 (keep :tavoitehinnan_muutos tehtava-ja-maaramuutokset))
                                       0)
        ;; Varmistetaan, että urakan muutosten hallinta on päällä
        taman-vuoden-muutokset-summa (if (:muutosten_hallinta urakan-parametrit)
                                       (+ (or kirjallisesti-sovitut-muutokset 0) (or tehtava-ja-maaramuutos-summa 0) (or rahavarausmuutos-summa 0))
                                       0)
        arvonvahennykset (valikatselmus-q/hae-tavoitehintaan-vaikuttavat-arvonvahennykset db {:urakka-id urakkaid
                                                                                              :alkupvm (first valittu-hoitokausi)
                                                                                              :loppupvm (second valittu-hoitokausi)
                                                                                              :hoitokauden-alkuvuosi kuluva-hoitovuosi})
        thv-arvonvahennykset-yht (apply + (map #(:maara %) arvonvahennykset))
        lopullinen-hoitovuoden-lopun-kattohinta (laske-lopullinen-hoitovuoden-lopun-kattohinta tietokanta-paatokset urakan-alkuvuosi
                                                  kuluva-hoitovuosi taman-vuoden-muutokset-summa thv-arvonvahennykset-yht
                                                  hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia hoitovuoden-lopun-indeksikorjaus-summa urakan-parametrit)

        ; Haetaan ensin kaikki mahdolliset päätökset
        mahdolliset-paatokset (v-apurit/kaikki-mahdolliset-paatokset mhu-tyyppi urakan-alkuvuosi urakan-loppuvuosi kuluva-hoitovuosi)
        mahdolliset-paatokset (paatoskone/filtteroi-mahdolliset-paatokset mahdolliset-paatokset toteutuneet-kustannukset lopullinen-hoitovuoden-lopun-kattohinta hoitovuoden-lopun-tavoitehinta)]
    mahdolliset-paatokset))

(defn- hae-kaikki-mahdolliset-ja-tehdyt-paatokset-valikatselmukseen
  "Palauttaa välikatselmukseen liittyvät mahdolliset ja kaikki tehdyt päätökset."
  [db kayttaja {:keys [urakkaid kuluva-hoitovuosi] :as tiedot}]
  ;; Välikatselmuksen päätösten hakeminen edellyttää urakkasidonnaista oikeutta.
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-lupaukset kayttaja urakkaid)
  (let [mahdolliset-paatokset (hae-urakan-mahdolliset-paatokset db kayttaja tiedot)
        tietokanta-paatokset (paatos-kyselyt/hae-paatokset db mahdolliset-paatokset urakkaid kuluva-hoitovuosi)]
    {:mahdolliset-paatokset mahdolliset-paatokset
     :tietokanta-paatokset tietokanta-paatokset}))

(defn onko-paatoksia-tekematta
  "Päätellään onko jokin päätös vielä tekemättä, mikä voi vaikuttaa lukituksiin. 
  HOX jotkin päätökset lasketaan tästä pois."
  [db kayttaja {:keys [urakkaid kuluva-hoitovuosi] :as tiedot}]
  (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-lupaukset kayttaja urakkaid)
  (let [mahdolliset-paatokset (hae-urakan-mahdolliset-paatokset db kayttaja tiedot)

        ;; Poistetaan mahdollinen raporttipäätös
        mahdolliset-paatokset (remove (fn [rivi] (= (:nimi rivi) "Välikatselmuspöytäkirjaan liitettävät raportit")) mahdolliset-paatokset)
        ;; Haetaan tietokantaan mahdollisesti tallennetut päätökset
        tietokanta-paatokset (paatos-kyselyt/hae-paatokset db mahdolliset-paatokset urakkaid kuluva-hoitovuosi)
        ;; Poistetaan mahdollinen raporttipäätös
        tietokanta-paatokset (remove (fn [rivi] (= (:nimi rivi) "Välikatselmuspöytäkirjaan liitettävät raportit")) tietokanta-paatokset)

        ;; Muodostetaan vastaus
        vastaus (not (or (= (count mahdolliset-paatokset) (count tietokanta-paatokset)) false))]
    vastaus))

(defn hae-ketjutetusti-kumoutuvat-paatokset
  "Syötetään päätös, joka halutaan kumota.
  Palauttaa kaikki riippuvaiset päätökset, jotka kumoutuvat sen mukana."
  [db kayttaja {:keys [urakkaid hoitokauden_alkuvuosi] :as paatos}]
  (oikeudet/vaadi-lukuoikeus oikeudet/urakat-lupaukset kayttaja urakkaid)

  (let [payload {:urakkaid urakkaid :kuluva-hoitovuosi hoitokauden_alkuvuosi}
        kaikki-paatokset (hae-kaikki-mahdolliset-ja-tehdyt-paatokset-valikatselmukseen db kayttaja payload)
        tehdyt-paatokset (:tietokanta-paatokset kaikki-paatokset)

        ;; Kaikki urakan mahdolliset kumoutuvat päätökset
        kaikki-kumoutuvat (v-apurit/hae-ketjutetusti-kumoutuvat-paatokset
                            (hae-urakan-mahdolliset-paatokset db kayttaja payload)
                            (:avain paatos))

        ;; Palauta pelkästään tehdyt päätökset, jotka kumoutuvat
        tehdyt-kumoutuvat-paatokset (->>
                                      (yleiset/yhdista-mapit :nimi kaikki-kumoutuvat tehdyt-paatokset)
                                      (filter :id)
                                      vec)]
    tehdyt-kumoutuvat-paatokset))


(defn poista-yksittainen-paatos
  [db kayttaja {:keys [avain paatostyyppi urakkaid] :as paatos} valittu-urakka-id]
  (when-not (= urakkaid valittu-urakka-id)
    ;; Lopettaa funktion ajon, mikäli jostain syystä päätös mappi sisältää toisen urakan päätöksen
    (throw+ {:type "Error"
             :virheet {:koodi "ERROR"
                       :viesti (str "Yritettiin perua urakan " urakkaid " päätös, valittu urakka: " valittu-urakka-id ".")}}))

  (case avain
    :hoitovuoden-lopun-hinta
    (poista-hoitovuoden-lopun-hintapaatos db kayttaja paatos)

    :tavoitehinnan-ylitys
    (poista-tavoitehinnan-ylityspaatos db kayttaja paatos)

    :tavoitehinnan-alitus
    (poista-tavoitehinnan-alituspaatos db kayttaja paatos)

    :kattohinnan-ylitys
    (poista-kattohinnan-ylityspaatos db kayttaja paatos)

    :hoidonjohtopalkkio
    (poista-hoidonjohtopalkkion-muutospaatos db kayttaja paatos)

    :indeksikorjaus
    (poista-indeksikorjauspaatos db kayttaja paatos)

    :lupaus
    (poista-lupauspaatos db kayttaja paatos)

    :raportti
    (poista-poytakirjan-raporttipaatos db kayttaja paatos)

    :tavoitehinnan-muutokset
    (case paatostyyppi
      "tavoitehinnan-pysyvat-muutokset"
      (poista-tavoitehinnan-pysyva-muutospaatos db kayttaja paatos)

      "tavoitehinnan-muutokset"
      (poista-tavoitehinnan-muutospaatos db kayttaja paatos))))


(defn poista-paatokset-ketjutetusti
  [db kayttaja {:keys [paatos tehdyt-kumoutuvat-paatokset urakka-id] :as _tiedot}]

  (let [{:keys [hoitokauden_alkuvuosi]} paatos
        _ (oikeudet/vaadi-kirjoitusoikeus oikeudet/urakat-lupaukset kayttaja urakka-id)
        ;; Poista itse valittu päätös
        _ (poista-yksittainen-paatos db kayttaja paatos urakka-id)]

    ;; Poista kaikki siihen ketjutetut päätökset
    ;; Tehdään transaktiossa, jotta yksi faili peruu muutkin
    (jdbc/with-db-transaction [conn db]
      (doseq [paatos tehdyt-kumoutuvat-paatokset]
        (poista-yksittainen-paatos conn kayttaja paatos urakka-id)))

    (hae-valikatselmuksen-tiedot-hoitovuodelle db kayttaja {:urakkaid urakka-id :hoitovuosi hoitokauden_alkuvuosi})))


(defrecord Valikatselmukset []
  component/Lifecycle
  (start [this]
    (let [http (:http-palvelin this)
          db (:db this)
          pdf (:pdf-vienti this)]

      (julkaise-palvelu http
        :hae-ketjutetusti-kumoutuvat-paatokset
        (fn [user tiedot]
          (hae-ketjutetusti-kumoutuvat-paatokset db user tiedot)))

      (julkaise-palvelu http
        :poista-paatokset-ketjutetusti
        (fn [user tiedot]
          (poista-paatokset-ketjutetusti db user tiedot)))

      (julkaise-palvelu http
        :tallenna-tavoitehinnan-oikaisu
        (fn [user tiedot]
          (tallenna-tavoitehinnan-oikaisu db user tiedot)))

      (julkaise-palvelu http
        :poista-tavoitehinnan-oikaisu
        (fn [user tiedot]
          (poista-tavoitehinnan-oikaisu db user tiedot)))

      (julkaise-palvelu http
        :tallenna-kattohinnan-oikaisu
        (fn [user tiedot]
          (tallenna-kattohinnan-oikaisu db user tiedot)))

      (julkaise-palvelu (:http-palvelin this)
        :hae-valikatselmuksen-tiedot-hoitovuodelle
        (fn [user tiedot]
          (hae-valikatselmuksen-tiedot-hoitovuodelle (:db this) user tiedot)))

      (julkaise-palvelu (:http-palvelin this)
        :onko-paatoksia-tekematta
        (fn [user tiedot]
          (onko-paatoksia-tekematta (:db this) user tiedot)))

      (julkaise-palvelu (:http-palvelin this)
        :tee-lupauspaatos
        (fn [user tiedot]
          (tee-lupauspaatos (:db this) user tiedot))
        {:kysely-spec ::valikatselmus-domain/lupauspaatos})

      (julkaise-palvelu (:http-palvelin this)
        :tee-tavoitehinnan-muutospaatos
        (fn [user tiedot]
          (tee-tavoitehinnan-muutospaatos (:db this) user tiedot))
        {:kysely-spec ::valikatselmus-domain/tavoitehinnan-muutospaatos})

      (julkaise-palvelu (:http-palvelin this)
        :tee-tavoitehinnan-pysyvamuutospaatos
        (fn [user tiedot]
          (tee-tavoitehinnan-pysyva-muutospaatos (:db this) user tiedot))
        {:kysely-spec ::valikatselmus-domain/tavoitehinnan-pysyva-muutospaatos})

      (julkaise-palvelu (:http-palvelin this)
        :tee-tavoitehinnan-alituspaatos
        (fn [user tiedot]
          (tee-tavoitehinnan-alituspaatos (:db this) user tiedot))
        {:kysely-spec ::valikatselmus-domain/tavoitehinnan-alituspaatos})

      (julkaise-palvelu (:http-palvelin this)
        :tee-tavoitehinnan-ylityspaatos
        (fn [user tiedot]
          (tee-tavoitehinnan-ylityspaatos (:db this) user tiedot))
        {:kysely-spec ::valikatselmus-domain/tavoitehinnan-ylityspaatos})

      (julkaise-palvelu (:http-palvelin this)
        :tee-kattohinnan-ylityspaatos
        (fn [user tiedot]
          (tee-kattohinnan-ylityspaatos (:db this) user tiedot))
        {:kysely-spec ::valikatselmus-domain/kattohinnan-ylityspaatos})

      (julkaise-palvelu (:http-palvelin this)
        :tee-indeksikorjauspaatos
        (fn [user tiedot]
          (tee-hoitokauden-lopun-indeksikorjauspaatos (:db this) user tiedot))
        {:kysely-spec ::valikatselmus-domain/indeksikorjauspaatos})

      (julkaise-palvelu (:http-palvelin this)
        :tee-hv-lopun-tavoite-ja-kattohintapaatos
        (fn [user tiedot]
          (tee-hv-lopun-tavoite-ja-kattohintapaatos (:db this) user tiedot))
        {:kysely-spec ::valikatselmus-domain/hoitokauden-lopun-hintapaatos})

      (julkaise-palvelu (:http-palvelin this)
        :tee-hoidonjohtopalkkion-muutospaatos
        (fn [user tiedot]
          (tee-hoidonjohtopalkkion-muutospaatos (:db this) user tiedot))
        {:kysely-spec ::valikatselmus-domain/hoidonjohtopalkkiomuutospaatos})

      (julkaise-palvelu (:http-palvelin this)
        :tee-poytakirjan-raporttipaatos
        (fn [user tiedot]
          (tee-poytakirjan-raporttipaatos (:db this) user tiedot))
        {:kysely-spec ::valikatselmus-domain/raporttipaatos})
      this))

  (stop [this]
    (poista-palvelut (:http-palvelin this)
      :poista-paatokset-ketjutetusti
      :hae-ketjutetusti-kumoutuvat-paatokset
      :tallenna-tavoitehinnan-oikaisu
      :poista-tavoitehinnan-oikaisu
      :tallenna-kattohinnan-oikaisu
      :hae-valikatselmuksen-tiedot-hoitovuodelle
      :onko-paatoksia-tekematta
      :tee-lupauspaatos
      :tee-tavoitehinnan-muutospaatos
      :tee-tavoitehinnan-pysyvamuutospaatos
      :tee-tavoitehinnan-alituspaatos
      :tee-tavoitehinnan-ylityspaatos
      :tee-kattohinnan-ylityspaatos
      :tee-indeksikorjauspaatos
      :tee-hv-lopun-tavoite-ja-kattohintapaatos
      :tee-hoidonjohtopalkkion-muutospaatos
      :tee-poytakirjan-raporttipaatos)
    this))
