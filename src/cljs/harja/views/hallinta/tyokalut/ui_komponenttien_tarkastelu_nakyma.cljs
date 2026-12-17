(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu-nakyma
  "UI-komponenttien tarkastelusivu.

  Komponentit kuvataan rekisterissä (`harja.ui.perus.rekisteri`) ja niiden esikatselut
  rekisteröidään ryhmäkohtaisissa tiedostoissa `register!`-kutsulla samalla `:id`:llä."
  (:require [reagent.core :as r]
            [harja.ui.perus :as ui]
            [harja.ui.perus.esimerkkisivut :as esimerkkisivut]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.alasvedot]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.gridit]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.kehys :as kehys]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.leikkikentta :as leikkikentta]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.lomakkeet]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.palautteet]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.portatut]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.rekisterointi :as rekisterointi]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.toiminnot]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.simulaattori :as simulaattori]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.sanastot :as sanastot]))

(defn- simulaattorin-navigaatioryhmat []
  (conj (esimerkkisivut/ryhmittele)
    {:id :oma-syote
     :nimi "Oma sisältö"
     :komponentit [{:id :oma-syote :nimi "Muokkaa omaa lähdettä (EDN tai JSON)"}]}))

(defn ui-komponenttien-tarkastelu []
  (r/with-let [valittu (r/atom (-> rekisteri/komponentit first :id))
               valittu-nakyma (r/atom :komponentit)
               simulaattori-koko-levea? (r/atom false)]
    (let [ryhmat (rekisteri/ryhmittele)
          komponentti (rekisteri/hae @valittu)
          ryhman-nimi (some #(when (= (:id %) (:ryhma komponentti)) (:nimi %)) rekisteri/ryhmat)
          esikatselu (rekisterointi/esikatselu @valittu)
          simulaattori? (= :simulaattori @valittu-nakyma)
          sanastot? (= :sanastot @valittu-nakyma)
          leikkikentta? (= :leikkikentta @valittu-nakyma)]
      [kehys/kehys
       {:otsikko "UI-komponenttien tarkastelu"
        :kuvaus "Aloita tästä: säiliö → osio → kortti, ruudukko tai lomake. Tarkista rekisterin suositus ennen käyttöä."
        :koko-levea? @simulaattori-koko-levea?}
       [ui/pino {}
        [kehys/navigaatio
         {:otsikko "Näkymät"
          ;; Näkymälista tarvitsee oman data-cy:n, jotta sen otsikon id eroaa komponenttilistan id:stä
          :data-cy "ui-komponenttien-tarkastelu-nakymat"
          :ryhmat [{:id :nakyma :nimi "Työkalut"
                    :komponentit [{:id :komponentit :nimi "Komponentit"}
                                  {:id :sanastot :nimi "Sanastot"}
                                  {:id :simulaattori :nimi "Sivusimulaattori"}
                                  {:id :leikkikentta :nimi "Layout-leikkikenttä"}]}]
          :valittu @valittu-nakyma
          :nayta-elinkaaripaatos? false
          :valitse-fn #(reset! valittu-nakyma %)}]
        (if simulaattori?
          [kehys/navigaatio
           {:otsikko "Esimerkkisivut"
            :ryhmat (simulaattorin-navigaatioryhmat)
            :valittu (or @simulaattori/valittu-esimerkki :oma-syote)
            :nayta-elinkaaripaatos? false
            :data-cy "ui-komponenttien-tarkastelu-esimerkkiluettelo"
            :valitse-fn simulaattori/valitse-esimerkki!}]
          [kehys/navigaatio
           {:otsikko "Komponentit"
            :ryhmat ryhmat
            :valittu @valittu
            :valitse-fn #(do (reset! valittu %)
                           (reset! valittu-nakyma :komponentit))}])]
       (cond
         simulaattori?
         [kehys/sisalto {:nimi "Sivusimulaattori"
                         :kuvaus (or (:kuvaus (esimerkkisivut/hae @simulaattori/valittu-esimerkki))
                                   "Muokkaa omaa EDN- tai JSON-lähdettä.")}
          "Työkalut"
          ;; Uuden esimerkin valinta nollaa syötteet ja tallennusviestin
          ^{:key @simulaattori/valittu-esimerkki}
          [simulaattori/sivu simulaattori-koko-levea?]]

         sanastot?
         [kehys/sisalto {:nimi "Sanastot"
                         :kuvaus "Jaetut visuaaliset arvot, oletukset ja komponenttirekisterin käyttöpaikat."}
          "Työkalut"
          [sanastot/sivu #(do (reset! valittu %)
                            (reset! valittu-nakyma :komponentit))]]

         leikkikentta?
         [kehys/sisalto {:nimi "Layout-leikkikenttä"
                         :kuvaus "Valitse asettelukomponentti ja sen asetukset. Esikatselu ja koodi päivittyvät samasta tilasta."}
          "Työkalut"
          [leikkikentta/sivu]]

         :else
         [kehys/sisalto komponentti ryhman-nimi [esikatselu komponentti]])
       (if (or simulaattori? sanastot? leikkikentta?)
         nil
         [kehys/sopimus komponentti])])))
