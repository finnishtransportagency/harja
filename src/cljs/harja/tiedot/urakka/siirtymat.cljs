(ns harja.tiedot.urakka.siirtymat
  "Määrittelee siirtymiä, joilla pääsee suoraan linkittämään syvälle järjestelmään.
  Joissain näkymissä halutaan tarjota käyttäjälle kätevyyden nimissä nappi, jolla pääsee
  suoraan urakan tietoihin syvälle. Tämä vaatii useita eri tietoatomien manipulaatioita
  ja on hyvä keskittää yhteen paikkaan."
  (:require [clojure.string :as str]
            [cljs.core.async :refer [<!] :as async]

            [harja.pvm :as pvm]
            [harja.tiedot.urakka :as urakka]
            [harja.tiedot.navigaatio :as nav]
            [harja.asiakas.kommunikaatio :as k]
            [harja.domain.oikeudet :as oikeudet]
            [harja.ui.nakymasiirrin :as siirrin]
            [harja.tiedot.navigaatio.reitit :as reitit]
            [harja.tiedot.urakka.urakka :as urakka-tila]
            [harja.tiedot.urakka.paallystys :as paallystys]
            [harja.tiedot.urakka.pot2.pot2-tiedot :as pot2-tiedot]
            [harja.tiedot.urakka.toteumat.varusteet :as varusteet]
            [harja.tiedot.urakka.toteumat.kokonaishintaiset-tyot :as kokonaishintaiset-tyot])
  (:require-macros [cljs.core.async.macros :refer [go]]))

(defn- hae-toteuman-siirtymatiedot [toteuma-id]
  (k/post! :siirry-toteuma toteuma-id))

(defn- hae-paallystysilmoituksen-tiedot [{:keys [paallystyskohde-id urakka-id :paikkauskohde?]}]
  (k/post! :urakan-paallystysilmoitus-paallystyskohteella {:paallystyskohde-id paallystyskohde-id
                                                           :urakka-id urakka-id
                                                           :paikkauskohde? paikkauskohde?}))

(defn- odota-arvoa
  "Pollaa annettua atomia 100ms välein kunnes sen arvo on tosi arvo-pred mukaan.
  Lopettaa odotuksen, jos arvo ei täsmää timeout-ms kuluessa. Palauttaa kanavan,
  jonka arvo on true jos atomissa on odotettu arvo ja false jos odottaminen lopetettiin."
  [atomi arvo-pred timeout-ms]
  (let [lopeta-odotus (async/timeout timeout-ms)]
    (go
      (loop [[v ch] (alts! [lopeta-odotus (async/timeout 100)])]
        (if (= ch lopeta-odotus)
          false
          (if (arvo-pred @atomi)
            true
            (recur (alts! [lopeta-odotus (async/timeout 100)]))))))))


(defn nayta-varustetoteuma!
  "Navigoi annetun urakan tietoihin ja näyttää varustetoteuman tiedot."
  [toteuma-id]
  (go
    (let [{:keys [urakka-id hallintayksikko-id aikavali]}
          (<! (hae-toteuman-siirtymatiedot toteuma-id))]

      (varusteet/valitse-toteuman-idlla! toteuma-id)

      (nav/aseta-valittu-valilehti! :toteumat :varusteet)
      (nav/aseta-valittu-valilehti! :urakat :toteumat)
      (nav/aseta-valittu-valilehti! :sivu :urakat)

      (nav/aseta-hallintayksikko-ja-urakka-id! hallintayksikko-id urakka-id)

      (urakka/valitse-aikavali! (:alku aikavali) (:loppu aikavali)))))

(defn nayta-kokonaishintainen-toteuma!
  "Navigoi annetun urakan tietoihin ja näyttää kokonaishintaisen toteuman tiedot."
  [toteuma-id]
  (go
    (let [{:keys [aikavali tehtavat alkanut
                  urakka-id hallintayksikko-id
                  jarjestelmanlisaama] :as siirtyma}
          (<! (hae-toteuman-siirtymatiedot toteuma-id))
          [alku loppu] (pvm/paivan-aikavali alkanut)
          {:keys [toimenpidekoodi toimenpideinstanssi]} (first tehtavat)]

      (nav/esta-url-paivitys!)

      ;; Valitse oikea toimenpideinstanssi
      (urakka/valitse-toimenpideinstanssi-koodilla! toimenpideinstanssi)

      ;; Valitaan sivuksi kok.hint. toteumat
      (nav/aseta-valittu-valilehti! :sivu :urakat)
      (nav/aseta-valittu-valilehti! :urakat :toteumat)
      (nav/aseta-valittu-valilehti! :toteumat :kokonaishintaiset-tyot)


      ;; Valitse toteuman urakka ja sen hallintayksikkö
      (nav/aseta-hallintayksikko-ja-urakka-id! hallintayksikko-id urakka-id)

      (nav/salli-url-paivitys!)

      ;; Valitse aikaväliksi sama kuin tienäkymän valinnoissa
      (kokonaishintaiset-tyot/valitse-aikavali! alku loppu)


      (let [pvm (pvm/paivan-alussa alkanut)
            tpk toimenpidekoodi
            jarj? jarjestelmanlisaama]
        ;; Aukaistaan vetolaatikko, joka sisältää tämän toteuman, valmiiksi
        (kokonaishintaiset-tyot/avaa-toteuma! urakka-id pvm tpk jarj?)

        ;; Valitaan päiväkohtainen tehtävä kartalle
        (kokonaishintaiset-tyot/valitse-paivakohtainen-tehtava! pvm tpk)

        ;; Valitaan yksittäinen toteuma katsottavaksi
        (kokonaishintaiset-tyot/valitse-paivan-toteuma-id! [urakka-id pvm tpk jarj?] toteuma-id))

      ;; Tämä joudutaan tekemään valitettavasti odotuksella, koska toteumien
      ;; pääkomponentti asettaa sisään tullessa kartalle koon :S
      (go
        (when (<! (odota-arvoa kokonaishintaiset-tyot/nakymassa? true? 1000))
          (nav/vaihda-kartan-koko! :L))))))

(defn avaa-paallystysilmoitus!
  "Navigoi päällystysilmoitukseen näyttäen tiedot."
  [{:keys [paallystyskohde-id kohteen-urakka-id kohteen-evk-id]}]
  (go
    (let [{:keys [yllapitokohde-id urakka-id hallintayksikko-id] :as vastaus}
          (<! (hae-paallystysilmoituksen-tiedot {:paallystyskohde-id paallystyskohde-id
                                                 :urakka-id kohteen-urakka-id}))
          valittu-urakka-id @nav/valittu-urakka-id
          navigaation-hallintayksikko-id (or kohteen-evk-id hallintayksikko-id)
          pot-versio (:versio vastaus)
          vastaus (if (= 1 pot-versio)
                    (paallystys/muotoile-osoitteet-ja-alustatoimet vastaus)
                    (pot2-tiedot/pot2-haun-vastaus->lomakedata vastaus kohteen-urakka-id))
          nykyinen-valilehti-taso1 (@reitit/url-navigaatio :sivu)
          nykyinen-valilehti-taso2 (nav/valittu-valilehti :urakat)
          nykyinen-valilehti-taso3 (nav/valittu-valilehti :kohdeluettelo-paallystys)]
      (nav/esta-url-paivitys!)
      ;; aseta urakka ja hy jos tarpeen
      (when-not (and valittu-urakka-id (= valittu-urakka-id kohteen-urakka-id urakka-id)
                  (= @nav/valittu-hallintayksikko-id navigaation-hallintayksikko-id))
        (nav/aseta-hallintayksikko-ja-urakka-id! navigaation-hallintayksikko-id urakka-id))

      ;; Vaihdetaan välilehtiä jos tarvetta
      (when-not (= nykyinen-valilehti-taso1 :urakat)
        (nav/aseta-valittu-valilehti! :sivu :urakat))

      (when-not (= nykyinen-valilehti-taso2 :kohdeluettelo-paallystys)
        (nav/aseta-valittu-valilehti! :urakat :kohdeluettelo-paallystys))

      (when-not (= nykyinen-valilehti-taso3 :paallystysilmoitukset)
        (nav/aseta-valittu-valilehti! :kohdeluettelo-paallystys :paallystysilmoitukset))

      (nav/salli-url-paivitys!)
      (when (= paallystyskohde-id yllapitokohde-id) ; estä pääsy toiseen ilmoitukseen esim. spoofaamalla ypk-id
        ;; Deeppi harppuuna: avataan päällystysilmoitus asettamalla päällystystieto ns:n atomiin data
        (swap! paallystys/tila assoc :paallystysilmoitus-lomakedata
          (assoc vastaus
            :kirjoitusoikeus?
            (oikeudet/voi-kirjoittaa? oikeudet/urakat-kohdeluettelo-paallystysilmoitukset
              urakka-id)))))))

(defn avaa-paikkausten-pot!
  "Navigoi paikkausten päällystysilmoituksiin ja avaa pot lomake."
  [{:keys [paallystyskohde-id kohteen-urakka-id valittu-urakka-id] :as tiedot}]
  (go
    (let [vastaus (<! (hae-paallystysilmoituksen-tiedot {:paallystyskohde-id paallystyskohde-id
                                                         :urakka-id kohteen-urakka-id
                                                         :paikkauskohde? true}))
          pot-versio (:versio vastaus)
          vastaus (if (= 1 pot-versio)
                    (paallystys/muotoile-osoitteet-ja-alustatoimet vastaus)
                    (pot2-tiedot/pot2-haun-vastaus->lomakedata vastaus kohteen-urakka-id))
          muut-tiedot (apply dissoc vastaus paallystys/perustiedot-avaimet)
          vastaus (merge vastaus muut-tiedot)]
      ;; Aseta oikea välilehti
      (nav/aseta-valittu-valilehti! :kohdeluettelo-paikkaukset :paikkausten-paallystysilmoitukset)
      ;; Päivitetään app-stateen pot lomakkeen tiedot, jotka on mukiloitu letissä oikeaksi
      (swap! urakka-tila/paikkauskohteet assoc :paallystysilmoitus-lomakedata
        (assoc vastaus
          :kirjoitusoikeus?
          (oikeudet/voi-kirjoittaa? oikeudet/urakat-kohdeluettelo-paallystysilmoitukset
            valittu-urakka-id))))))

(defn avaa-toteuma-listaus! [{:keys [paikkauskohde-id] :as tiedot}]
  (go
    ;; Aseta oikea välilehti
    (nav/aseta-valittu-valilehti! :kohdeluettelo-paikkaukset :toteumat)
    (swap! urakka-tila/paikkaustoteumat assoc :harja.domain.paikkaus/toteumataulukon-tilat #{paikkauskohde-id})))

(defn avaa-valikatselmus
  "Anna valittu-hoitokausi muodossa [#inst '2018-10-01' #inst '2019-09-30']"
  [hallintayksikko-id urakka-id valittu-hoitokausi]
  (go
    (let [app-state {:valikatselmus-auki? true
                     :hoitokauden-alkuvuosi (pvm/vuosi (first valittu-hoitokausi))
                     :valittu-hoitokausi valittu-hoitokausi}]
      (do
        (nav/esta-url-paivitys!)
        (nav/aseta-hallintayksikko-ja-urakka-id! hallintayksikko-id urakka-id)
        (nav/aseta-valittu-valilehti! :sivu :urakat)
        (nav/aseta-valittu-valilehti! :urakat :valikatselmus)
        (nav/salli-url-paivitys!)
        (swap! urakka-tila/valikatselmus merge app-state)))))

(defn tee-siirrin-valikatselmukseen
  "Passataan string, palauttaa [:span <teksti>]
  Jossa formatoituna siirtymä välikatselmukseen"
  [teksti urakka-id hy valittu-alkuvuosi]
  (into
    [:span]
    (map (fn [s]
           ;; Muuttaa sanan linkiksi joka siirtyy välikatselmukseen
           (if (str/includes? s "välikatselm")
             [:a.klikattava.alleviivaa
              {:href (str "/#urakat/valikatselmus?&hy=" hy "&u=" urakka-id)
               :on-click #(avaa-valikatselmus hy urakka-id
                            [(pvm/hoitokauden-alkupvm valittu-alkuvuosi)
                             (pvm/hoitokauden-loppupvm (inc valittu-alkuvuosi))])}
              s]
             s)))
    (re-seq #"\S+|\s+" teksti)))

(defn avaa-lupaukset [hoitokauden-alkuvuosi]
  (go
    (let [app-state {:valittu-hoitokausi [(pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
                                          (pvm/paivan-lopussa (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi)))]}]
      (do
        ;; Aseta oikea välilehti - ensin otetaan 2. tason tabi ja sitten 1. tason tabi. Sivua ei tarvitse vaihtaa.
        (nav/aseta-valittu-valilehti! :valitavoitteet :lupaukset)
        (nav/aseta-valittu-valilehti! :urakat :valitavoitteet)
        (swap! urakka-tila/lupaukset merge app-state)))))

(defn avaa-lupaukset-valitussa-urakassa
  [hallintayksikko-id urakka-id hoitokauden-alkuvuosi]
  (go
    (let [app-state {:valittu-hoitokausi [(pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
                                          (pvm/paivan-lopussa (pvm/hoitokauden-loppupvm (inc hoitokauden-alkuvuosi)))]}]
      (do
        (nav/esta-url-paivitys!)
        (nav/aseta-hallintayksikko-ja-urakka-id! hallintayksikko-id urakka-id)
        (nav/aseta-valittu-valilehti! :sivu :urakat)
        (nav/aseta-valittu-valilehti! :urakat :valitavoitteet)
        (nav/aseta-valittu-valilehti! :valitavoitteet :lupaukset)
        (nav/salli-url-paivitys!)
        (swap! urakka-tila/lupaukset merge app-state)))))

(defn kustannusten-seurantaan [osio]
  (go
    (let [app-state {}]
      (do
        ;; Aseta oikea välilehti - ensin otetaan 2. tason tabi ja sitten 1. tason tabi. Sivua ei tarvitse vaihtaa.
        (nav/aseta-valittu-valilehti! :suunnittelu :kustannussuunnitelma)
        (nav/aseta-valittu-valilehti! :urakat :suunnittelu)
        (swap! urakka-tila/suunnittelu-kustannussuunnitelma merge app-state)))))

(defn avaa-toteumat []
  (nav/aseta-valittu-valilehti! :urakat :toteumat))

(defn paallystysten-kohdeluetteloon
  []
  (nav/aseta-valittu-valilehti! :kohdeluettelo-paallystys :paallystyskohteet))

(defn siirry-annettuun-valilehteen
  "Yleiskäyttöinen siirtymäfunktio, jonne annetaan hallintayksikkö-id ja urakka-id, sekä kolmen välilehden avain minne siirtyä, sekä halutessaan app-state mikä välitetään annetulle atomille"
  [hallintayksikko-id urakka-id {:keys [taso1 taso2 taso3 app-state app-state-atom resetoi-scroll?]}]
  (assert (integer? hallintayksikko-id) "oltava integer")
  (assert (integer? urakka-id) "oltava integer")
  (assert (keyword? taso1) "oltava keyword")
  (assert (keyword? taso2) "oltava keyword")
  (go
    (do
      (when resetoi-scroll?
        ;; Resetoi selaimen scroll yläosaan tarpeen vaatiessa
        (siirrin/resetoi-scroll {:siirry-heti? true}))
      (nav/esta-url-paivitys!)
      (nav/aseta-hallintayksikko-ja-urakka-id! hallintayksikko-id urakka-id)
      (nav/aseta-valittu-valilehti! :sivu taso1)
      (nav/aseta-valittu-valilehti! taso1 taso2)
      (nav/aseta-valittu-valilehti! taso2 taso3)
      (nav/salli-url-paivitys!)
      (when (and app-state app-state-atom)
        (swap! app-state-atom merge app-state)))))

(defn avaa-raportti [raporttiavain hallintayksikko-id urakka-id hoitokauden-alkuvuosi]
  (go
    (do
      ;; Kokeile asettaa ensin raportti
      (nav/aseta-hallintayksikko-ja-urakka-id! hallintayksikko-id urakka-id)
      (nav/aseta-valittu-valilehti! :sivu :raportit)
      (nav/aseta-valittu-valilehti! :raportit raporttiavain)
      (nav/salli-url-paivitys!))))
