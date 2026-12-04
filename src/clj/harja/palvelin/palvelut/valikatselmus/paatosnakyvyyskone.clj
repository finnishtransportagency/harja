(ns harja.palvelin.palvelut.valikatselmus.paatosnakyvyyskone
  (:require [clojure.string :as str]

            [harja.pvm :as pvm]
            [harja.tyokalut.yleiset :refer [round2]]

            [harja.domain.lupaus-domain :as lupaus-domain]
            [harja.palvelin.palvelut.valikatselmus.apurit :as apurit]))

(defn valmistele-lupauspaatokset [db validoinnit-kaytossa? valittu-hoitovuosi urakkaid paatokset toteutuneet-pisteet
                                  luvatut-pisteet tavoitehinta-indeksikorjattu tarjouksen-tavoitehinta indeksi tietokanta-paatokset
                                  urakan-alkuvuosi urakan-parametrit]
  ;; Edeltävät vaatimukset päätöksen tallentamiselle:
  ;; Hoitotovuoden pitää olla päättynyt
  ;; Hoitovuodelle on syötetty tarjouksen tavoitehinta
  ;; Hoitovuodelle on syötetty kaikkien lupausten toteumat
  ;; 2024 vuodesta alkaen Hoitovuoden lopun tavoite- ja kattohinta -päätös pitää olla tehtynä ensin
  (let [virheet (cond-> []
                  (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? valittu-hoitovuosi)))
                  (conj "Hoitovuosi on kesken.")

                  (nil? luvatut-pisteet)
                  (conj "Luvatut pisteet täyttämättä.")

                  (nil? toteutuneet-pisteet)
                  (conj "Toteutuneet pisteet täyttämättä.")

                  (and validoinnit-kaytossa? (or (nil? tarjouksen-tavoitehinta) (nil? tavoitehinta-indeksikorjattu)))
                  (conj "Tarjouksen tavoitehintaa ei ole määritelty.")

                  ;; Vaaditaan hoitovuoden lopun tavoite-ja kattohinta vain jos kuluva hoitovuosi on 2024 tai myöemmin
                  ;; Ja, jos urakka on alkanut 2021 tai myöhemmin
                  (and validoinnit-kaytossa? (>= urakan-alkuvuosi 2021) (<= 2024 valittu-hoitovuosi)
                    (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Hoitovuoden lopun tavoite- ja kattohinta")))
                  (conj "Hoitovuoden lopun tavoite- ja kattohinta -päätöstä ei ole vahvistettu."))

        sanktioprosentti (:lupauspaatoksen_sanktioprosentti urakan-parametrit)
        bonusprosentti (:lupauspaatoksen_bonusprosentti urakan-parametrit)

        ;; Jos laskenta palauttaa nil, bonus- tai sanktioprosentit puuttuvat urakan parametreista
        virheet (if (or (nil? sanktioprosentti) (nil? bonusprosentti))
                  (conj virheet "Lupausbonus- tai sanktioprosentit puuttuvat urakan parametreista.")
                  virheet)

        ;; Lasketaan bonus tai sanktio kanonisella domain-funktiolla
        laskenta-tulos (lupaus-domain/laske-lupauspaatos-bonus-tai-sanktio
                         {:toteutuneet-pisteet toteutuneet-pisteet
                          :luvatut-pisteet luvatut-pisteet
                          :tavoitehinta tarjouksen-tavoitehinta
                          :sanktioprosentti sanktioprosentti
                          :bonusprosentti bonusprosentti})

        ;; Määritä tyyppi laskentatuloksen perusteella - Virhetilanteessa tyypiksi jää "täytetty"
        tyyppi (cond
                 (:lupausbonus laskenta-tulos) "bonus"
                 (:lupaussanktio laskenta-tulos) "sanktio"
                 (:tavoite-taytetty laskenta-tulos) "taytetty"
                 :else "taytetty")

        lupausbonus (:lupausbonus laskenta-tulos)
        lupaussanktio (:lupaussanktio laskenta-tulos)

        ;; Päätöspäivä on käytössä sanktion laskennassa ja siihen asetetaan hoitovuoden päättymispäivä
        paatospaiva (pvm/->pvm (str "31.10." valittu-hoitovuosi))
        ;; Valitaan lupauspäätös, joissa tyyppi täsmää
        lupauspaatos (first (filter
                              (fn [paatos]
                                (and (= (:nimi paatos) "Lupaukset") (= (:tyyppi paatos) tyyppi)))
                              paatokset))
        indeksikorotus (cond
                         (and (= tyyppi "bonus") (:indeksi_kaytossa_bonuksella urakan-parametrit))
                         (apurit/laske-indeksikorotus-lupaukselle db urakkaid paatospaiva indeksi lupausbonus false)

                         (and (= tyyppi "sanktio") (:indeksi_kaytossa_sanktiolla urakan-parametrit))
                         (apurit/laske-indeksikorotus-lupaukselle db urakkaid paatospaiva indeksi lupaussanktio true)

                         :else nil)

        ;; Korvataan koneelta saatu päätös tässä valistellulta
        lupauspaatos (-> lupauspaatos
                       (assoc :tyyppi tyyppi)
                       (assoc :lupaussanktio lupaussanktio)
                       (assoc :lupausbonus lupausbonus)
                       (assoc :tavoitehinta tavoitehinta-indeksikorjattu)
                       (assoc :tarjous_tavoitehinta tarjouksen-tavoitehinta)
                       (assoc :luvatut_pisteet luvatut-pisteet)
                       (assoc :toteutuneet_pisteet toteutuneet-pisteet)
                       (assoc :sanktioprosentti sanktioprosentti)
                       (assoc :bonusprosentti bonusprosentti)
                       (assoc :indeksi indeksi)
                       (assoc :indeksikorotus indeksikorotus)
                       (assoc :hoitovuosi-kesken? (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? valittu-hoitovuosi))))
                       (assoc :virheet (when-not (empty? virheet) virheet)))
        ;; Poista kaikki lupauspäätökset listasta
        paatokset (remove (fn [paatos] (= (:nimi paatos) "Lupaukset")) paatokset)
        ;; Ja lisää muokattu takaisin
        paatokset (sort-by :jarjestys (conj paatokset lupauspaatos))]
    paatokset))


(defn valmistele-tavoitehinnan-muutospaatos [validoinnit-kaytossa? paatokset oikaistu-tavoitehinta kattohinta
                                             muokkaa-kattohinta? kuluva-hoitovuosi tavoitehinta-vahvistettu?]
  ;; Edeltävät vaatimukset päätöksen tallentamiselle:
  ;; - Hoitotovuoden pitää olla päättynyt
  ;; Itse muutoksia (vanhalla kielellä oikaisuja) voi tehdä myös kesken hoitovuoden
  (if-not (first (filter #(when (= (:nimi %) "Tavoitehinnan muutokset") %) paatokset))
    paatokset
    (let [virheet (cond-> []
                    (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? kuluva-hoitovuosi)))
                    (conj "Hoitovuosi on kesken.")

                    ;; Tavoitehinnan vahvistaminen on pakko lisätä, koska uutta kustista ei voi vahvistaa, jos muutospäätös on tehty.
                    (and validoinnit-kaytossa? (not tavoitehinta-vahvistettu?))
                    (conj "Kustannussuunnitelma vahvistamatta.")

                    (not oikaistu-tavoitehinta)
                    (conj "Tavoitehinta puuttuu.")

                    (not kattohinta)
                    (conj "Kattohinta puuttuu."))

          ;; Korvataan koneelta saatu päätös tässä valistellulta
          tavoitehinnan-muutospaatos (first (filter #(when (= (:nimi %) "Tavoitehinnan muutokset") %) paatokset))
          tavoitehinnan-muutospaatos (-> tavoitehinnan-muutospaatos
                                       (assoc :tavoitehinta oikaistu-tavoitehinta)
                                       (assoc :kattohinta kattohinta)
                                       (assoc :muokkaa_kattohinta muokkaa-kattohinta?)
                                       (assoc :hoitovuosi-kesken? (not (apurit/hoitovuosi-paattynyt? kuluva-hoitovuosi)))
                                       (assoc :virheet (when-not (empty? virheet) virheet)))
          paatokset (remove (fn [paatos] (= (:nimi paatos) "Tavoitehinnan muutokset")) paatokset)
          paatokset (sort-by :jarjestys (conj paatokset tavoitehinnan-muutospaatos))]
      paatokset)))


(defn valmistele-tavoitehinnan-pysyva-muutospaatos [validoinnit-kaytossa? paatokset kuluva-hoitovuosi
                                                    kirjallisesti-sovitut-muutokset pysyvat-muutokset muutostyo-muutokset
                                                    jjh-muutokset tehtava-ja-maaramuutos-summa rahavarausmuutos-summa
                                                    thv-arvonvahennykset-yht tavoitehinta-vahvistettu?]
  ;; Edeltävät vaatimukset päätöksen tallentamiselle:
  ;; - Hoitotovuoden pitää olla päättynyt

  (if-not (first (filter #(when (= (:nimi %) "Tavoitehinnan pysyvät muutokset") %) paatokset))
    paatokset

    ;; Kokeillaan tähän erilaista lähestymistapaa. Kirjoitetaan validoinnit päätösmäppiin sisälle
    (let [virheet (cond-> []
                    (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? kuluva-hoitovuosi)))
                    (conj "Hoitovuosi on kesken.")

                    ;; Tavoitehinnan vahvistaminen on pakko lisätä, koska uutta kustista ei voi vahvistaa, jos muutospäätös on tehty.
                    (and validoinnit-kaytossa? (not tavoitehinta-vahvistettu?))
                    (conj "Kustannussuunnitelma vahvistamatta."))

          toteumiin-perustuvat-muutokset (+ (or tehtava-ja-maaramuutos-summa 0) (or rahavarausmuutos-summa 0))
          tavoitehinna-muutokset-yhteensa (+ (or kirjallisesti-sovitut-muutokset 0)
                                            (or toteumiin-perustuvat-muutokset 0)
                                            (or thv-arvonvahennykset-yht 0))
          ;; Korvataan koneelta saatu päätös tässä valistellulta
          tavoitehinnan-pysyva-muutospaatos (first (filter #(when (= (:nimi %) "Tavoitehinnan pysyvät muutokset") %) paatokset))
          tavoitehinnan-pysyva-muutospaatos (-> tavoitehinnan-pysyva-muutospaatos
                                              (assoc :kirjallisesti_sovitut_muutokset (or kirjallisesti-sovitut-muutokset 0))
                                              (assoc :pysyvat_muutokset (or pysyvat-muutokset 0))
                                              (assoc :johto_ja_hallintakorvaus_muutokset (or jjh-muutokset 0))
                                              (assoc :muutostyo_muutokset (or muutostyo-muutokset 0))
                                              (assoc :toteumiin_perustuvat_muutokset toteumiin-perustuvat-muutokset)
                                              (assoc :tehtava_ja_maaratoteumamuutokset (or tehtava-ja-maaramuutos-summa 0))
                                              (assoc :rahavarausten_muutokset (or rahavarausmuutos-summa 0))
                                              (assoc :arvonvahennysten_muutokset (or thv-arvonvahennykset-yht 0))
                                              (assoc :tavoitehinnan_muutokset_yhteensa (or tavoitehinna-muutokset-yhteensa 0))
                                              (assoc :hoitovuosi-kesken? (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? kuluva-hoitovuosi))))
                                              (assoc :virheet (when-not (empty? virheet) virheet)))
          paatokset (remove (fn [paatos] (= (:nimi paatos) "Tavoitehinnan pysyvät muutokset")) paatokset)
          paatokset (sort-by :jarjestys (conj paatokset tavoitehinnan-pysyva-muutospaatos))]
      paatokset)))

(defn valmistele-hoitovuoden-lopun-indeksikorjauspaatos [validoinnit-kaytossa? paatokset hoitovuoden-lopun-indeksikorjaus-summa hv_lopun_tavoitehinta_ennen_indkorj oikaistu-tavoitehinta tavoitehinnan-muutokset
                                                         taman-vuoden-muutokset-summa thv-arvonvahennykset-yht hoitokauden-indeksikuukaudet alkuperainen-pisteluku hoitokauden-alkuvuosi
                                                         tietokanta-paatokset tavoitehinta-vahvistettu? urakan-alkuvuosi urakan-parametrit]
  ;; Edeltävät vaatimukset päätöksen tallentamiselle:
  ;; - Hoitotovuoden pitää olla päättynyt
  ;; - Tavoitehinnan muutokset -päätös on tallennettu

  ;; Mikäli indeksikorjauspäätöstä ei ole päätöslistassa, niin ei lisätä sitä
  (if-not (first (filter #(when (= (:nimi %) "Hoitovuoden lopun indeksikorjaus") %) paatokset))
    paatokset
    (let [virheet (cond-> []
                    (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? hoitokauden-alkuvuosi)))
                    (conj "Hoitovuosi on kesken.")

                    (and validoinnit-kaytossa? (not tavoitehinta-vahvistettu?))
                    (conj "Kustannussuunnitelma vahvistamatta.")

                    (and validoinnit-kaytossa? (not (:muutosten_hallinta urakan-parametrit))
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Tavoitehinnan muutokset")))
                    (conj "Tavoitehinnan muutokset -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa? (:muutosten_hallinta urakan-parametrit)
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Tavoitehinnan pysyvät muutokset")))
                    (conj "Tavoitehinnan muutokset -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa? (not (seq hoitokauden-indeksikuukaudet)))
                    (conj "Hoitokauden indekseissä puutteita.")

                    (and validoinnit-kaytossa? (not alkuperainen-pisteluku))
                    (conj "Hoitokauden indeksiluvuissa puutteita."))

          indeksipaatos (first (filter #(when (= (:nimi %) "Hoitovuoden lopun indeksikorjaus") %) paatokset))
          ;; Laske pistelukujen muutos
          pisteet (apply + (map #(round2 1 (:indeksiluku %)) hoitokauden-indeksikuukaudet))
          piste-keskiarvo (if-not (empty? hoitokauden-indeksikuukaudet)
                            (round2 1 (/ pisteet (count hoitokauden-indeksikuukaudet)))
                            0)
          alkuperainen-pisteluku (or alkuperainen-pisteluku 0)
          pistelukujen-muutos (round2 1 (- piste-keskiarvo alkuperainen-pisteluku))
          alkuperaisen-pisteluvun-kuukausi (str "elokuu " hoitokauden-alkuvuosi)
          muutos-prosentteina (apurit/laske-muutos-prosentteina piste-keskiarvo alkuperainen-pisteluku)
          ;; Prosenttiosuus otetaan laskentaan mukaan vain 2% ylittävältä osalta
          indeksikorotuksen-prosenttiosuus (if (and muutos-prosentteina (> muutos-prosentteina 2)) (- muutos-prosentteina 2) 0)
          tavoitehinnan-oikaisut (apply + (map #(or (:summa %) 0) tavoitehinnan-muutokset))
          muutosten-summa (+ (if (>= 2024 urakan-alkuvuosi) tavoitehinnan-oikaisut taman-vuoden-muutokset-summa) thv-arvonvahennykset-yht)
          oikaistu-tavoitehinta (or oikaistu-tavoitehinta 0)
          hv_alun_indkorj_tavoitehinta (- oikaistu-tavoitehinta tavoitehinnan-oikaisut) ;; Meillä on harmillisesti tässä tärkeimmässä tavoitehinta haussa oikaisut mukana

          ;; Lisätään mahdolliset puuttuvat kuukaudet UI:n Pistelukujen keskiarvon laskenta listaukseen.
          puuttuvat-kuukaudet (filter #(not (some (fn [kuukausi] (= (:kuukausi kuukausi) (:kuukausi %))) hoitokauden-indeksikuukaudet))
                                [{:kuukausi (str hoitokauden-alkuvuosi " Syyskuu") :indeksiluku 0}
                                 {:kuukausi (str hoitokauden-alkuvuosi " Lokakuu") :indeksiluku 0}
                                 {:kuukausi (str hoitokauden-alkuvuosi " Marraskuu") :indeksiluku 0}
                                 {:kuukausi (str hoitokauden-alkuvuosi " Joulukuu") :indeksiluku 0}
                                 {:kuukausi (str (+ hoitokauden-alkuvuosi 1) " Tammikuu") :indeksiluku 0}
                                 {:kuukausi (str (+ hoitokauden-alkuvuosi 1) " Helmikuu") :indeksiluku 0}
                                 {:kuukausi (str (+ hoitokauden-alkuvuosi 1) " Maaliskuu") :indeksiluku 0}
                                 {:kuukausi (str (+ hoitokauden-alkuvuosi 1) " Huhtikuu") :indeksiluku 0}
                                 {:kuukausi (str (+ hoitokauden-alkuvuosi 1) " Toukokuu") :indeksiluku 0}
                                 {:kuukausi (str (+ hoitokauden-alkuvuosi 1) " Kesäkuu") :indeksiluku 0}
                                 {:kuukausi (str (+ hoitokauden-alkuvuosi 1) " Heinäkuu") :indeksiluku 0}
                                 {:kuukausi (str (+ hoitokauden-alkuvuosi 1) " Elokuu") :indeksiluku 0}])
          ;;hv_lopun_tavoitehinta_ennen_indkorj (+ hv_alun_indkorj_tavoitehinta muutosten-summa) ;(+ oikaistu-tavoitehinta taman-vuoden-muutokset-summa)
          ;; Korvataan koneelta saatu päätös tässä valistellulta
          indeksipaatos (-> indeksipaatos
                          (assoc :hv_alun_indkorj_tavoitehinta hv_alun_indkorj_tavoitehinta) ;; = Hoitovuoden alun tavoitehinta
                          (assoc :tavoitehinnan_muutokset muutosten-summa)
                          (assoc :hv_lopun_tavoitehinta_ennen_indkorj hv_lopun_tavoitehinta_ennen_indkorj)
                          (assoc :hoitokauden_kuukaudet hoitokauden-indeksikuukaudet)
                          (assoc :puuttuvat_kuukaudet puuttuvat-kuukaudet)
                          (assoc :kuukausien_keskiarvo piste-keskiarvo)
                          (assoc :alkuperainen_pisteluku alkuperainen-pisteluku)
                          (assoc :alkuperaisen_pisteluvun_kuukausi alkuperaisen-pisteluvun-kuukausi)
                          (assoc :pistelukujen_muutos pistelukujen-muutos)
                          (assoc :pistelukujen_muutos_prosentteina muutos-prosentteina)
                          (assoc :indeksikorotuksen_prosenttiosuus indeksikorotuksen-prosenttiosuus)
                          (assoc :hoitokauden_lopun_indeksikorjaus hoitovuoden-lopun-indeksikorjaus-summa)
                          (assoc :virheet (when-not (empty? virheet) virheet)))

          paatokset (remove (fn [paatos] (= (:nimi paatos) "Hoitovuoden lopun indeksikorjaus")) paatokset)
          paatokset (sort-by :jarjestys (conj paatokset indeksipaatos))]
      paatokset)))


(defn valmistele-tavoitehinnan-alituspaatos [validoinnit-kaytossa? paatokset urakan-alkuvuosi urakan-loppuvuosi kuluva-hoitovuosi
                                             hoitokauden-alun-tavoitehinta hoitokauden-lopun-indeksikorjattu-tavoitehinta kustannukset
                                             tietokanta-paatokset tavoitehinta-vahvistettu? urakan-parametrit]
  ;; Edeltävät vaatimukset: Kaikille: Hoitovuoden tulee olla päättynyt
  ;; -24 vuodesta alkaen lisäksi:
  ;; Kustannussuunnitelma vahvistettu
  ;; Tavoitehinnan muutokset tallennettu,
  ;; Hoitovuoden lopun tavoitehintapäätös tallennettu

  ;; Tavoitehinnan alitus päätös täytyy löytyä päätöslistasta. Lisäksi tavoitehinta pitää olla suurempi, kuin kustannukset.
  ;; Muuten ei voida lisätä tavoitehinnan alituspäätöstä ja validoida sitä muuten tarkemmin.
  (if-not (first (filter #(when (= (:nimi %) "Tavoitehinnan alitus") %) paatokset))
    paatokset
    (let [virheet (cond-> []
                    (and validoinnit-kaytossa? (not (:muutosten_hallinta urakan-parametrit))
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Tavoitehinnan muutokset")))
                    (conj "Tavoitehinnan muutokset -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa? (:muutosten_hallinta urakan-parametrit)
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Tavoitehinnan pysyvät muutokset")))
                    (conj "Tavoitehinnan muutokset -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa? (<= 2024 kuluva-hoitovuosi) (not tavoitehinta-vahvistettu?))
                    (conj "Kustannussuunnitelma on vahvistamatta.")

                    (and validoinnit-kaytossa? (>= urakan-alkuvuosi 2021) (<= 2024 kuluva-hoitovuosi)
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Hoitovuoden lopun tavoite- ja kattohinta")))
                    (conj "Hoitovuoden lopun tavoite- ja kattohinta -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? kuluva-hoitovuosi)))
                    (conj "Hoitovuosi on kesken."))
          tavoitehinnan-alitus (if (and hoitokauden-lopun-indeksikorjattu-tavoitehinta kustannukset)
                                 (- hoitokauden-lopun-indeksikorjattu-tavoitehinta kustannukset)
                                 0)
          ;; Poistetaan päätöskokneen tavoitehinna alituspäätös ja muokataan se alla
          tavoitehinnan-alituspaatos (first (filter #(when (= (:nimi %) "Tavoitehinnan alitus") %) paatokset))
          paatokset (remove (fn [paatos] (= (:nimi paatos) "Tavoitehinnan alitus")) paatokset)

          ;; (:tavoitepalkkion_maksimi urakan-parametrit) on maksimiprosentti, jota tavoitepalkkiota voidaan maksaa suhteessa hoitokauden alun indeksikorjattuun tavoitehintaan. Yleisimmin 3%
          maksimi-tavoitepalkkio (if hoitokauden-alun-tavoitehinta
                                   (* (/ (:tavoitepalkkion_maksimi urakan-parametrit) 100) hoitokauden-alun-tavoitehinta)
                                   0)
          tavoitepalkkion-maksuprosentti (:tavoitepalkkion_maksuprosentti urakan-parametrit)
          ;; Tavoitepalkkio on alituksesta max 3% tavoitehinnasta (prosentti tulee parametritaulusta) - Mutta viimeisenä vuotena maksetaan kaikki eli 100% alituksesta
          maksuprosentti (/ (or tavoitepalkkion-maksuprosentti 0) 100)
          laskennallinen-tavoitepalkkio (when tavoitehinnan-alitus (* maksuprosentti tavoitehinnan-alitus))
          ;; Viimeisenä vuotena maksetaan maksuprosentin mukaan. Eli esim 30% alituksesta. (-25 alkavilla 75%)
          ;; Muina vuosina siirrettäväksi summaksi ja tavoitepalkkioksi tulee maksimimaksuprosentin mukainen summa
          viimeinen-hoitokausi? (boolean (= kuluva-hoitovuosi urakan-loppuvuosi))
          tavoitepalkkio (if viimeinen-hoitokausi?
                           laskennallinen-tavoitepalkkio
                           (min maksimi-tavoitepalkkio laskennallinen-tavoitepalkkio))
          ;; Jos alituksesta maksettava tavoitepalkkio on suurempi, kuin 3% tavoitehinnasta, siirretään ylittävä osuus seuraavan hoitovuden alennukseksi - Paitsi tietenkin viimeisenä vuotena
          siirron-maara (if (= urakan-loppuvuosi kuluva-hoitovuosi)
                          nil ;; Viimeisenä vuotena maksetaan kaikki. Eli ei siirretä mitään
                          (when (> laskennallinen-tavoitepalkkio maksimi-tavoitepalkkio)
                            (- laskennallinen-tavoitepalkkio maksimi-tavoitepalkkio)))

          tavoitehinnan-alituspaatos (-> tavoitehinnan-alituspaatos
                                       (assoc :hoitokauden_alun_tavoitehinta hoitokauden-alun-tavoitehinta)
                                       (assoc :hoitokauden_lopun_tavoitehinta hoitokauden-lopun-indeksikorjattu-tavoitehinta)
                                       (assoc :toteutuneet_kustannukset kustannukset)
                                       (assoc :alituksen_maara tavoitehinnan-alitus)
                                       (assoc :siirron_maara siirron-maara)
                                       (assoc :tavoitepalkkio tavoitepalkkio)
                                       (assoc :tavoitepalkkion_maksuprosentti tavoitepalkkion-maksuprosentti)
                                       (assoc :viimeinen_hoitokausi viimeinen-hoitokausi?)
                                       (assoc :tavoitepalkkion_maksimi_prosentti (:tavoitepalkkion_maksimi urakan-parametrit))
                                       (assoc :virheet (when-not (empty? virheet) virheet)))
          paatokset (sort-by :jarjestys (conj paatokset tavoitehinnan-alituspaatos))]
      paatokset)))


(defn valmistele-tavoitehinnan-ylityspaatos [validoinnit-kaytossa? urakkaid paatokset urakan-alkuvuosi
                                             urakan-loppuvuosi kuluva-hoitovuosi hoitovuoden-lopun-indeksikorjattu-tavoitehinta lopullinen-hoitovuoden-lopun-kattohinta
                                             kustannukset tietokanta-paatokset
                                             tavoitehinta-vahvistettu? urakan-parametrit]
  ;; Edeltävät vaatimukset: Kaikille: Hoitovuoden tulee olla päättynyt
  ;; -24 vuodesta alkaen lisäksi:
  ;; Kustannussuunnitelma vahvistettu
  ;; Tavoitehinnan muutokset tallennettu,
  ;; Hoitovuoden lopun tavoitehintapäätös tallennettu

  ;; Mikäli tavoitehinnan ylityspäätöstä ei ole listassa, niin ei lisätä sitä
  (if-not (first (filter #(when (= (:nimi %) "Tavoitehinnan ylitys") %) paatokset))
    paatokset
    (let [virheet (cond-> []
                    (and validoinnit-kaytossa? (<= 2024 kuluva-hoitovuosi) (not tavoitehinta-vahvistettu?))
                    (conj "Kustannussuunnitelma on vahvistamatta.")

                    (and validoinnit-kaytossa? (not (:muutosten_hallinta urakan-parametrit))
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Tavoitehinnan muutokset")))
                    (conj "Tavoitehinnan muutokset -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa? (:muutosten_hallinta urakan-parametrit)
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Tavoitehinnan pysyvät muutokset")))
                    (conj "Tavoitehinnan muutokset -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa? (>= urakan-alkuvuosi 2021) (<= 2024 kuluva-hoitovuosi)
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Hoitovuoden lopun tavoite- ja kattohinta")))
                    (conj "Hoitovuoden lopun tavoite- ja kattohinta -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? kuluva-hoitovuosi)))
                    (conj "Hoitovuosi on kesken."))

          tavoitehinnan-ylitys (cond
                                 ;; Kustannukset on suurempi kuin tavoitehinta ja pienempi kuin kattohinta
                                 (and (> kustannukset hoitovuoden-lopun-indeksikorjattu-tavoitehinta) (<= kustannukset lopullinen-hoitovuoden-lopun-kattohinta))
                                 (- kustannukset hoitovuoden-lopun-indeksikorjattu-tavoitehinta)

                                 ;; Kustannukset on suurempi kuin kattohointa
                                 (and kustannukset lopullinen-hoitovuoden-lopun-kattohinta (> kustannukset lopullinen-hoitovuoden-lopun-kattohinta))
                                 (- lopullinen-hoitovuoden-lopun-kattohinta hoitovuoden-lopun-indeksikorjattu-tavoitehinta)

                                 ;;Toivotaan, että tänne ei mennä koskaan.
                                 :else 0)

          tavoitehinnan-ylityspaatos (first (filter #(when (= (:nimi %) "Tavoitehinnan ylitys") %) paatokset))
          paatokset (remove (fn [paatos] (= (:nimi paatos) "Tavoitehinnan ylitys")) paatokset)

          ;; Jäljelle jäänyt paatos
          tilaajan-prosentti (:tavoitehinnan_ylityksen_tilaajan_maksuprosentti urakan-parametrit)
          urakoitsijan-prosentti (- 100 (or tilaajan-prosentti 0))
          viimeinen-hoitokausi? (boolean (= kuluva-hoitovuosi urakan-loppuvuosi))
          tavoitehinnan-ylityspaatos (-> tavoitehinnan-ylityspaatos
                                       (assoc :urakkaid urakkaid)
                                       (assoc :toteutuneet_kustannukset kustannukset)
                                       (assoc :tavoitehinta (or hoitovuoden-lopun-indeksikorjattu-tavoitehinta 0))
                                       (assoc :toteutuneet_kustannukset (or kustannukset 0))
                                       (assoc :ylityksen_maara tavoitehinnan-ylitys)
                                       (assoc :tilaajan_prosentti tilaajan-prosentti)
                                       (assoc :urakoitsijan_prosentti urakoitsijan-prosentti)
                                       (assoc :tilaaja_maksaa (*
                                                                (/ (or tilaajan-prosentti 0) 100)
                                                                (or tavoitehinnan-ylitys 0)))
                                       (assoc :urakoitsija_maksaa (* (/ urakoitsijan-prosentti 100) (or tavoitehinnan-ylitys 0)))
                                       (assoc :viimeinen_hoitokausi viimeinen-hoitokausi?)
                                       (assoc :virheet (when-not (empty? virheet) virheet)))
          ;; Lisätään muokattu päätös takaisin listaan vain jos tavoitehinnan ylitys on suurempi kuin 0. Muuten päätös poistetaan listasta
          paatokset (if (> tavoitehinnan-ylitys 0)
                      (sort-by :jarjestys (conj paatokset tavoitehinnan-ylityspaatos))
                      paatokset)]
      paatokset)))


(defn valmistele-kattohinnan-paatokset [validoinnit-kaytossa? urakkaid paatokset lopullinen-hoitovuoden-lopun-kattohinta kustannukset
                                        kuluva-hoitovuosi urakan-alkuvuosi urakan-loppuvuosi tietokanta-paatokset tavoitehinta-vahvistettu? urakan-parametrit]
  ;; Edeltävät vaatimukset: Kaikille: Hoitovuoden tulee olla päättynyt
  ;; -24 vuodesta alkaen lisäksi:
  ;; Kustannussuunnitelma vahvistettu
  ;; Tavoitehinnan muutokset tallennettu,
  ;; Hoitovuoden lopun tavoitehintapäätös tallennettu
  ;; Ja vielä lisäksi: Tavoitehinnan ylityspäätös tallennettu

  ;; Mikäli kattohinnan ylityspäätöstä ei ole listassa, niin ei lisätä sitä
  (if-not (first (filter #(when (= (:nimi %) "Kattohinnan ylitys") %) paatokset))
    paatokset
    (let [virheet (cond-> []
                    (and validoinnit-kaytossa? (<= 2024 kuluva-hoitovuosi) (not tavoitehinta-vahvistettu?))
                    (conj "Kustannussuunnitelma on vahvistamatta.")

                    (and validoinnit-kaytossa? (not (:muutosten_hallinta urakan-parametrit))
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Tavoitehinnan muutokset")))
                    (conj "Tavoitehinnan muutokset -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa? (:muutosten_hallinta urakan-parametrit)
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Tavoitehinnan pysyvät muutokset")))
                    (conj "Tavoitehinnan muutokset -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa? (>= urakan-alkuvuosi 2021) (<= 2024 kuluva-hoitovuosi)
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Hoitovuoden lopun tavoite- ja kattohinta")))
                    (conj "Hoitovuoden lopun tavoite- ja kattohinta -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? kuluva-hoitovuosi)))
                    (conj "Hoitovuosi on kesken.")

                    (and validoinnit-kaytossa? (>= urakan-alkuvuosi 2021)
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Tavoitehinnan ylitys")))
                    (conj "Tavoitehinnan ylitys -päätös on vielä tekemättä."))

          kattohinnan-ylityspaatos (first (filter #(= (:nimi %) "Kattohinnan ylitys") paatokset))
          lopullinen-hoitovuoden-lopun-kattohinta (or lopullinen-hoitovuoden-lopun-kattohinta 0)
          ylityksen-maara (- (or kustannukset 0) lopullinen-hoitovuoden-lopun-kattohinta)
          viimeinen-hoitokausi? (boolean (= kuluva-hoitovuosi urakan-loppuvuosi))
          siirtorajoitus-prosentti (:kattohintaylityksen_siirron_prosenttirajoitus urakan-parametrit)
          max-siirrettava-maara (if siirtorajoitus-prosentti
                                  (* siirtorajoitus-prosentti lopullinen-hoitovuoden-lopun-kattohinta) ;; Jos rajoitus on käytössä, niin siirretään max annetun prosentin verran)
                                  ylityksen-maara)
          ;; Pyöristetään kahteen desimaaliin, että on vertailtavissa käyttöliittymässä syötettävän määrän kanssa, eikä olematon ero aiheuta validointivirhettä. Käyttöliittymässä summat ovat aina kahdella desimaalilla.
          max-siirrettava-maara (round2 2 (min max-siirrettava-maara ylityksen-maara))
          ;; Täytetään pakolliset tiedot
          kattohinnan-ylityspaatos (-> kattohinnan-ylityspaatos
                                     (assoc :urakkaid urakkaid)
                                     (assoc :toteutuneet_kustannukset kustannukset)
                                     (assoc :kattohinta lopullinen-hoitovuoden-lopun-kattohinta)
                                     (assoc :ylityksen_maara ylityksen-maara)
                                     (assoc :urakoitsija_maksaa ylityksen-maara)
                                     (assoc :siirra? false) ;; Päätöksen pohjatietoja asetettaessa siirto on aina defaulttina false. Tietokannasta haettaessa tilanne voi olla eri.
                                     (assoc :viimeinen_hoitokausi viimeinen-hoitokausi?)
                                     (assoc :maksimi_siirrettava_maara max-siirrettava-maara)
                                     (assoc :siirtorajoitus_prosentti siirtorajoitus-prosentti)
                                     (assoc :siirrettava_maara 0) ;; Aseta defaulttina nollaksi
                                     (assoc :virheet (when-not (empty? virheet) virheet)))

          paatokset (remove
                      (fn [paatos]
                        (= (:nimi paatos) "Kattohinnan ylitys"))
                      paatokset)
          paatokset (sort-by :jarjestys (conj paatokset kattohinnan-ylityspaatos))]
      paatokset)))


;; Hoitovuoden lopun tavoite- ja kattohinta
(defn valmistele-hv-lopun-tavoite-ja-kattohinta [validoinnit-kaytossa? urakan-alkuvuosi valittu-hoitovuosi mahdolliset-paatokset
                                                 tavoitehinnan-oikaisut tavoitehinta-indeksikorjattu
                                                 taman-vuoden-muutokset-summa thv-arvonvahennykset-yht
                                                 hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia kattohintakerroin hoitovuoden-lopun-indeksikorjaus-summa
                                                 lisaa-hoitokauden-lopun-indeksikorjaus
                                                 tietokanta-paatokset tavoitehinta-vahvistettu? urakan-parametrit]
  ;; Edeltävät vaatimukset päätöksen tallentamiselle:
  ;; Hoitotovuoden pitää olla päättynyt
  ;; Tavoitehinnan muutokset -päätös on tallennettu tai Tavoitehinnan pysyvät muutokset -päätös on tallennettu
  ;; -24/-25 vuosina hoitovuoden lopun indeksikorjaus tulee olla vaihvistettu

  ;; Mikäli Hoitovuoden lopun tavoite- ja kattohinta ei ole päätöslistassa, niin ei lisätä sitä
  (if-not (first (filter #(when (= (:nimi %) "Hoitovuoden lopun tavoite- ja kattohinta") %) mahdolliset-paatokset))
    mahdolliset-paatokset
    (let [virheet (cond-> []
                    (and validoinnit-kaytossa? (:muutosten_hallinta urakan-parametrit)
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Tavoitehinnan pysyvät muutokset")))
                    (conj "Tavoitehinnan muutokset -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa? (false? (:muutosten_hallinta urakan-parametrit))
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Tavoitehinnan muutokset")))
                    (conj "Tavoitehinnan muutokset -päätös on vielä tekemättä.")

                    (and validoinnit-kaytossa?
                      (and
                        (apurit/paatos-mahdollinen? mahdolliset-paatokset "Hoitovuoden lopun indeksikorjaus")
                        (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Hoitovuoden lopun indeksikorjaus"))))
                    (conj "Hoitovuoden lopun indeksikorjaus -päätös on vielä tekemättä.")

                    (not tavoitehinta-indeksikorjattu)
                    (conj "Tavoitehinta puuttuu.")

                    (not hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia)
                    (conj "Kattohinta puuttuu.")

                    (and validoinnit-kaytossa? (<= 2024 valittu-hoitovuosi) (not tavoitehinta-vahvistettu?))
                    (conj "Kustannussuunnitelma on vahvistamatta.")

                    (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? valittu-hoitovuosi)))
                    (conj "Hoitovuosi on kesken."))

          hintapaatos (first (filter #(= (:nimi %) "Hoitovuoden lopun tavoite- ja kattohinta") mahdolliset-paatokset))
          tavoitehinnan-oikaisut-summa (apply + (map #(or (:summa %) 0) tavoitehinnan-oikaisut))
          hintamuutokset-2025-summa (+ taman-vuoden-muutokset-summa thv-arvonvahennykset-yht)
          ;; 2025 vuodesta eteenpäin ei ole käytössä vanhat tavoitehinnan-oikaisut, vaan monimutkaisemmat vuosittaiset muutoset/pysyvät muutokset sekä arvonvähennykset
          kattohinnan-hintamuutos (if (<= urakan-alkuvuosi 2024)
                                    ;; Jos kuluva hoitovuosi on 2026, niin lisätään vielä mahdolliset arvonvähennykset - vanhantyyppiset oikaisut on jo kattohinnassa mukana
                                    (if (>= 2026 valittu-hoitovuosi) thv-arvonvahennykset-yht 0)
                                    hintamuutokset-2025-summa)
          tavoitehinnan-hintamuutos (if (<= urakan-alkuvuosi 2024)
                                      ;; Jos kuluva hoitovuosi on 2026, niin lisätään vielä mahdolliset arvonvähennykset ja vanhantyyppiset oikaisut
                                      (if (>= 2026 valittu-hoitovuosi) (+ tavoitehinnan-oikaisut-summa thv-arvonvahennykset-yht) tavoitehinnan-oikaisut-summa)
                                      hintamuutokset-2025-summa)
          hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia (or hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia 0)

          hoitovuoden-lopun-indeksikorjaus-summa (or hoitovuoden-lopun-indeksikorjaus-summa 0)

          hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta (round2 2
                                                                  (+
                                                                    (or tavoitehinta-indeksikorjattu 0)
                                                                    (or tavoitehinnan-hintamuutos 0)))

          hoitovuoden-lopun-tavoitehinta (bigdec
                                           (round2 2
                                             (+
                                               hoitovuoden-lopun-tavoitehinta-ennen-indeksikorjausta
                                               hoitovuoden-lopun-indeksikorjaus-summa)))

          ;; Lasketaan kattohinta -- Etsitään ensin indeksikorjauspäätös
          indeksikorjauspaatos (first (filter #(when (= (:nimi %) "Hoitovuoden lopun indeksikorjaus") %) tietokanta-paatokset))

          kattohinta-kerroin (or (:hoitokauden_lopun_kattohinta_kerroin urakan-parametrit) 0)

          indeksikorjaus (if (:id indeksikorjauspaatos)
                           0
                           (or hoitovuoden-lopun-indeksikorjaus-summa 0))

          hoitovuoden-lopun-kattohinta (+ (or hoitovuoden-lopun-kattohinta-ennen-indeksia-ja-muutoksia 0)
                                         (* indeksikorjaus kattohinta-kerroin)
                                         (* (or kattohinnan-hintamuutos 0) kattohinta-kerroin))


          ;; Täytetään pakolliset tiedot
          hintapaatos (-> hintapaatos
                        (assoc :nimi "Hoitovuoden lopun tavoite- ja kattohinta") ;; Nimi löytyy, jos päätösten alkuvuosia ei kovakoodaten vaihdeta testitarkoituksissa
                        (assoc :tavoitehinta_ennen tavoitehinta-indeksikorjattu)
                        (assoc :tavoitehinta_jalkeen hoitovuoden-lopun-tavoitehinta)
                        (assoc :tavoitehinnan_muutokset tavoitehinnan-hintamuutos)
                        (assoc :hoitokauden_lopun_indeksikorjaus hoitovuoden-lopun-indeksikorjaus-summa)
                        (assoc :kattohinta hoitovuoden-lopun-kattohinta)
                        (assoc :kattohintakerroin kattohintakerroin)
                        (assoc :lisaa_tavoitehintaan_lopunindeksikorjaus lisaa-hoitokauden-lopun-indeksikorjaus)
                        (assoc :virheet (when-not (empty? virheet) virheet)))

          ;; Siivoa vanha koneelta saatu päätös pois
          paatokset (remove (fn [paatos] (= (:nimi paatos) "Hoitovuoden lopun tavoite- ja kattohinta")) mahdolliset-paatokset)
          paatokset (sort-by :jarjestys (conj paatokset hintapaatos))]
      paatokset)))


(defn valmistele-hoidonjohtopalkkionmuutospaatos [validoinnit-kaytossa? valittu-hoitovuosi paatokset hv-lopun-tavoitehinta-ilman-indeksia
                                                  tarjouksen-tavoitehinta hoidonjohtopalkkio tietokanta-paatokset urakan-alkuvuosi]
  ;; Edeltävät vaatimukset päätöksen tallentamiselle:
  ;; Hoitotovuoden pitää olla päättynyt
  ;; Hoitovuoden lopun tavoitehinta tulee olla vahvistettu

  ;; Varmistetaan, että tarvittavat tiedot on olemassa
  ;; Varmistetaan möys, että päätös on olemassa

  (if-not (first (filter #(= (:nimi %) "Hoidonjohtopalkkion muutos") paatokset))
    paatokset
    (let [virheet (cond-> []
                    (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? valittu-hoitovuosi)))
                    (conj "Hoitovuosi on kesken.")

                    (and validoinnit-kaytossa? (>= urakan-alkuvuosi 2021)
                      (not (apurit/paatos-tallennettu-tietokantaan? tietokanta-paatokset "Hoitovuoden lopun tavoite- ja kattohinta")))
                    (conj "Hoitovuoden lopun tavoite- ja kattohinta -päätös on vielä tekemättä.")

                    (not hv-lopun-tavoitehinta-ilman-indeksia)
                    (conj "Hoitovuoden lopun tavoite puuttuu.")

                    (not tarjouksen-tavoitehinta)
                    (conj "Tarjouksen tavoitehinta puuttuu.")

                    (not hoidonjohtopalkkio)
                    (conj "Hoidonjohtopalkkio puuttuu."))

          paatos (first (filter #(= (:nimi %) "Hoidonjohtopalkkion muutos") paatokset))
          ;; Desimaalien tarkkuus on tärkeää. Käyttöliittymässä kuitenkin käytetään pyöristettyjä lukuja. Taustalla lasketaan raakaluvuilla.
          muutosprosentti-raaka (if (and hv-lopun-tavoitehinta-ilman-indeksia tarjouksen-tavoitehinta (not= 0M tarjouksen-tavoitehinta))
                                  (.divide (bigdec hv-lopun-tavoitehinta-ilman-indeksia) (bigdec tarjouksen-tavoitehinta) 10 BigDecimal/ROUND_HALF_UP)
                                  0)
          hoidonjohtopalkkio (or hoidonjohtopalkkio 0)
          raaka-hoidonjohtopalkkio-muutos (- (* hoidonjohtopalkkio muutosprosentti-raaka) hoidonjohtopalkkio)
          muutosprosentti (round2 1 (* (- muutosprosentti-raaka 1) 100))
          ;; Hoidonjohtopalkkioon tehdään muutos, jos hoitovuoden lopun tavoitehinta ilman indeksitarkistuksia muuttuu enemmän kuin 5%
          ;; tarjouksen mukaiseen tavoitehintaan verrattuna.
          hoidonjohtopalkkio-muutos (if (or (< muutosprosentti -5) (> muutosprosentti 5))
                                      raaka-hoidonjohtopalkkio-muutos
                                      0)

          ;; Täytetään pakolliset tiedot
          paatos (-> paatos
                   (assoc :hv_lopun_indkorjaamaton_tavoitehinta hv-lopun-tavoitehinta-ilman-indeksia)
                   (assoc :tarjouksen_tavoitehinta tarjouksen-tavoitehinta)
                   (assoc :hoidonjohtopalkkio hoidonjohtopalkkio)
                   (assoc :muutosprosentti muutosprosentti)
                   (assoc :hoidonjohtopalkkio_muutos hoidonjohtopalkkio-muutos)
                   (assoc :hoitovuosi-kesken? (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? valittu-hoitovuosi))))
                   (assoc :virheet (when-not (empty? virheet) virheet)))

          paatokset (remove
                      (fn [paatos]
                        (= (:nimi paatos) "Hoidonjohtopalkkion muutos"))
                      paatokset)
          paatokset (sort-by :jarjestys (conj paatokset paatos))]
      paatokset)))


(defn valmistele-raporttipaatos [validoinnit-kaytossa? valittu-hoitovuosi paatokset]
  (if (first (filter #(= (:nimi %) "Välikatselmuspöytäkirjaan liitettävät raportit") paatokset))
    ;; Mikäli raporttipäätös on olemassa
    (let [paatos (first (filter #(= (:nimi %) "Välikatselmuspöytäkirjaan liitettävät raportit") paatokset))
          paatos (if (and validoinnit-kaytossa? (not (apurit/hoitovuosi-paattynyt? valittu-hoitovuosi)))
                   (assoc paatos :virhe "Hoitovuosi on kesken.")
                   paatos)
          paatokset (remove #(= (:nimi %) "Välikatselmuspöytäkirjaan liitettävät raportit") paatokset)]
      (sort-by :jarjestys (conj paatokset paatos)))
    ;; Muuten palautetaan vain alkuperäinen lista
    paatokset))

(defn nimi->avain [nimi]
  (keyword (-> nimi
             str/lower-case
             (str/replace #"ö" "o")
             (str/replace #"ä" "a")
             (str/replace #" " "-")
             (str/replace #"--" "-"))))


(defn filtteroi-mahdolliset-paatokset
  "Poistetaan mahdollisista päätöksistä kaikki päätökset, jotka kuuluvat jo olemassa olevaan luokkaan.
  Esim Lupauspäätöksiä saadaan kolme, mutta niiden järjestysnumero on kaikilla 1, joka
  merkitsee, että ne kuuluvat samaan luokkaan (lupauksiin) ja näin ollen niitä tarvitaan vain yksi."
  [paatokset toteutuneet-kustannukset hoitovuoden-lopun-kattohinta hoitovuoden-lopun-tavoitehinta]
  (let [;; Jos toteuma ei ylitä kattohintaa, niin poistetaan kattohintapäätös
        paatokset (if (or (nil? toteutuneet-kustannukset) (nil? hoitovuoden-lopun-kattohinta)
                        (nil? hoitovuoden-lopun-tavoitehinta) (<= toteutuneet-kustannukset hoitovuoden-lopun-kattohinta))
                    (remove (fn [rivi] (= (:nimi rivi) "Kattohinnan ylitys")) paatokset)
                    paatokset)

        ;; Jos toteuma ei ylitä tavoitehintaan, niin poistetaan tavoihinnan ylityspäätös
        paatokset (if (or (nil? toteutuneet-kustannukset) (nil? hoitovuoden-lopun-tavoitehinta) (<= toteutuneet-kustannukset hoitovuoden-lopun-tavoitehinta))
                    (remove (fn [rivi] (= (:nimi rivi) "Tavoitehinnan ylitys")) paatokset)
                    paatokset)
        ;; Jos toteuma ylittää tavoitehinnan, niin poistetaan tavoihinnan alituspäätös
        paatokset (if (or (nil? toteutuneet-kustannukset) (nil? hoitovuoden-lopun-tavoitehinta) (> toteutuneet-kustannukset hoitovuoden-lopun-tavoitehinta))
                    (remove (fn [rivi] (= (:nimi rivi) "Tavoitehinnan alitus")) paatokset)
                    paatokset)

        ;; Ja jos vielä on päätöksiä, joista on useampi samaa tyyppiä, niin otetaan niistä viimenen :urakan_alkuvuosi parametrin perusteella.
        paatokset (->> paatokset
                    (group-by :avain)
                    (map (fn [[_ paatokset]] (last (sort-by :urakan_alkuvuosi paatokset))))
                    (into []))]
    paatokset))
