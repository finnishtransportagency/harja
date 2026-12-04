(ns harja.views.urakka.valikatselmus.valikatselmus-nakyma
  (:require [tuck.core :as tuck]

            [harja.fmt :as fmt]
            [harja.pvm :as pvm]
            [harja.ui.patternfly :as pf]
            [harja.ui.ikonit :as ikonit]
            [harja.ui.yleiset :as yleiset]

            [harja.tiedot.navigaatio :as nav]
            [harja.tiedot.istunto :as istunto]
            [harja.tiedot.urakka.urakka :as tila]
            [harja.tiedot.urakka :as urakan-tiedot]
            [harja.tiedot.urakka.kulut.yhteiset :as t-yhteiset]
            [harja.tiedot.urakka.valikatselmus.valikatselmus-tiedot :as valikatselmus-tiedot]

            [harja.ui.komponentti :as komp]
            [harja.domain.roolit :as roolit]
            [harja.domain.lupaus-domain :as lupaus-domain]
            [harja.views.urakka.valikatselmus.raportit :as raportit]
            [harja.views.urakka.valikatselmus.lupaukset :as lupaukset]
            [harja.views.urakka.valikatselmus.hintapaatokset :as hintapaatokset]
            [harja.views.urakka.valikatselmus.indeksikorjaus :as indeksikorjaus]
            [harja.views.urakka.valikatselmus.yhteiset :as valikatselmus-yhteiset]
            [harja.views.urakka.valikatselmus.hoidonjohtopalkkio :as hoidonjohtopalkkio]
            [harja.views.urakka.valikatselmus.yhteenveto.yhteenveto :as yhteevetolaatikko]
            [harja.views.urakka.valikatselmus.tavoitehinnan-muutokset :as tavoitehinnan-muutokset]
            [harja.views.urakka.valikatselmus.hoitovuoden-lopun-hinnat :as hoitovuoden-lopun-hinnat])
  (:require-macros [harja.tyokalut.ui :refer [for*]]))

(defn- onko-hoitokausi-tulevaisuudessa? [hoitokausi nykyhetki]
  (let [hoitokauden-alkuvuosi (pvm/vuosi (first hoitokausi))
        nykykuukausi (pvm/kuukausi nykyhetki)
        nykyvuosi (pvm/vuosi nykyhetki)
        vastaus (cond
                  ;; Alkaa samana vuonna, mutta ei olla vielä syksyssä tarpeeksi pitkällä
                  (and
                    (= hoitokauden-alkuvuosi nykyvuosi)
                    (< nykykuukausi 10))
                  true
                  ;; On alkanut aiempana vuonna
                  (< hoitokauden-alkuvuosi nykyvuosi)
                  false
                  ;; Alkaa myöhemmin vuoden perusteella
                  (> hoitokauden-alkuvuosi nykyvuosi)
                  true
                  (and
                    (= hoitokauden-alkuvuosi nykyvuosi)
                    (= nykykuukausi 10))
                  false
                  ;; Jää vain tapaukset, joissa hoitovuosi ei ole tulevaisuudessa
                  :else false)]
    vastaus))

(defn- onko-hoitokausi-urakkakauden-jalkeen? [hoitokausi urakan-loppuvuosi]
  (let [hoitokauden-loppuvuosi (pvm/vuosi (second hoitokausi))]
    (> hoitokauden-loppuvuosi urakan-loppuvuosi)))

(defn- onko-hoitokausi-ennen-urakkakautta? [hoitokausi urakan-alkuvuosi]
  (let [hoitokauden-alkuvuosi (pvm/vuosi (first hoitokausi))]
    (< hoitokauden-alkuvuosi urakan-alkuvuosi)))

(defn valikatselmus-otsikko-ja-tiedot [e! {:keys [tallennus-kesken?] :as app}]
  (let
    [urakan-nimi (:nimi @nav/valittu-urakka)
     valittu-hoitokausi (:valittu-hoitokausi app)
     urakan-alkuvuosi (pvm/vuosi (:alkupvm @nav/valittu-urakka))
     urakan-loppuvuosi (pvm/vuosi (:loppupvm @nav/valittu-urakka))
     urakan-kesto-vuosina (- urakan-loppuvuosi urakan-alkuvuosi)
     hoitokaudet (into [] (range urakan-alkuvuosi (+ urakan-kesto-vuosina urakan-alkuvuosi)))
     hoitokausi-tulevaisuudessa? (onko-hoitokausi-tulevaisuudessa? valittu-hoitokausi (pvm/nyt))
     hoitokausi-menneisyydessa? (valikatselmus-yhteiset/onko-hoitokausi-menneisyydessa? valittu-hoitokausi (pvm/nyt) urakan-alkuvuosi)
     jvh? (roolit/jvh? @istunto/kayttaja)]
    
    [pf/pino {:hasGutter true}
     [pf/ruudukko {:hasGutter true}
      [pf/ruutu {:span 12 :md 6}
       [pf/otsikko {:headingLevel "h1" :size "2xl"} "Välikatselmus"]
       [pf/sisalto {:component "p" :className "pf-v6-u-mb-0"} urakan-nimi]]
      [pf/ruutu {:span 12 :md 6}
       [pf/yksittaisvalinta
        {:id "valikatselmus-hoitovuosi"
         :aria-label "Hoitovuosi"
         :valinta (pvm/vuosi (first valittu-hoitokausi))
         :disabled? tallennus-kesken?
         :data-cy "hoitokausi-valinta"
         :vaihtoehdot hoitokaudet
         :muotoile #(fmt/hoitokauden-jarjestysluku-ja-alku-ja-loppupvm % hoitokaudet "Hoitovuosi")
         :valitse! (fn [vuosi]
                     (e! (valikatselmus-tiedot/->ValitseHoitokausi (:id @nav/valittu-urakka) vuosi))
                     (e! (t-yhteiset/->NollaaValikatselmuksenPaatokset)))}]]]

     ;; Varoitetaan kaikkia muita paitsi järjestelmävalvojaa.
     (when (and hoitokausi-tulevaisuudessa? (not jvh?))
       [pf/ilmoitus "warning" "Hoitovuodelle ei voi tässä vaiheessa tehdä välikatselmusta." nil])
     (when (and hoitokausi-menneisyydessa? (not jvh?))
       [pf/ilmoitus "warning" "Hoitovuosi on lukittu vuoden vaihteessa ja välikatselmusta ei voi enää muokata." nil])]))

(defn paatoskomponentit [e! {:keys [valittu-hoitokausi tallennus-kesken? paatokset
                                    kumottava-paatos-nimi tehdyt-kumoutuvat-paatokset nayta-kumoa-modal? peru-fn] :as app}]
  (let [urakan-alkuvuosi (pvm/vuosi (-> @tila/yleiset :urakka :alkupvm))
        nykyhetki (pvm/nyt)
        poikkeusvuosi? (lupaus-domain/vuosi-19-20? urakan-alkuvuosi)
        hoitokauden-alkuvuosi (pvm/vuosi (first valittu-hoitokausi))
        avatut-paatokset (:avatut-paatokset app)
        oikeudet-muokata? (or (roolit/jvh? @istunto/kayttaja)
                            (and
                              (valikatselmus-yhteiset/onko-oikeudet-tehda-paatos? (-> @tila/yleiset :urakka :id))
                              (not (onko-hoitokausi-tulevaisuudessa? valittu-hoitokausi nykyhetki))
                              (or
                                poikkeusvuosi?
                                (not (valikatselmus-yhteiset/onko-hoitokausi-menneisyydessa? valittu-hoitokausi nykyhetki urakan-alkuvuosi)))))
        hoitovuosi-kesken? (pvm/valissa? nykyhetki (first valittu-hoitokausi) (second valittu-hoitokausi))
        hoitokausi-tulevaisuudessa? (onko-hoitokausi-tulevaisuudessa? valittu-hoitokausi (pvm/nyt))]

    [pf/pino {:hasGutter true}
     (when (or hoitovuosi-kesken? hoitokausi-tulevaisuudessa?)
       [pf/pino {:hasGutter true}
        (when hoitovuosi-kesken?
          [pf/ilmoitus "info" "Hoitovuosi ei ole vielä päättynyt."
           (str "Välikatselmuksen päätökset voi tallentaa 1.10. " (pvm/vuosi (second valittu-hoitokausi)) " alkaen. "
             (when (<= urakan-alkuvuosi 2024) " Voit lisätä tavoitehinnan muutoksia myös kesken hoitovuoden."))])
        (when hoitokausi-tulevaisuudessa?
          [pf/ilmoitus "info" "Hoitovuosi ei ole vielä alkanut." nil])])

     [pf/pino {:hasGutter true}
      [pf/modaali {:variant "medium"
                   :isOpen nayta-kumoa-modal?
                   :aria-labelledby "valikatselmus-peruminen-otsikko"
                   :onClose #(e! (valikatselmus-tiedot/->SuljePaatosModal))}
       ^{:key "otsikko"}
       [pf/modaalin-otsake {:title "Haluatko perua päätöksen?"
                            :labelId "valikatselmus-peruminen-otsikko"}]
       ^{:key "sisalto"}
       [pf/modaalin-sisalto
        (if tallennus-kesken?
          [pf/jousto {:alignItems {:default "alignItemsCenter"}}
           [pf/lataus {:size "md" :aria-label "Haetaan tietoja..."}]
           [:span "Haetaan tietoja..."]]
          [pf/pino {:hasGutter true}
           [:p "“" [:strong kumottava-paatos-nimi] "“"
            (str "-päätöksen peruminen peruuttaa myös automaattiset kulut, "
              "bonus- tai sanktiomaksut sekä tietojen lukitukset, jotka mahdollisesti syntyivät päätöksestä.")]
           (when (> (count tehdyt-kumoutuvat-paatokset) 0)
             [:div
              [:p "Päätöksen peruminen peruuttaa myös seuraavat päätökset:"]
              [:ul.pf-v6-c-list
               (for* [x tehdyt-kumoutuvat-paatokset]
                 [:li (:nimi x)])]])])]
       ^{:key "toiminnot"}
       [pf/modaalin-toiminnot
        [pf/toimintopainike "primary" "Kyllä, peru päätös" #(peru-fn)
         {:disabled tallennus-kesken?}]
        [pf/toimintopainike "secondary" "Peruuta"
         #(e! (valikatselmus-tiedot/->SuljePaatosModal))
         {:disabled tallennus-kesken?}]]]

      (doall
        (for* [paatos paatokset]
          (cond
            (= (ffirst paatos) :lupaukset) [lupaukset/lupauspaatos e! (second (first paatos)) oikeudet-muokata? tallennus-kesken? hoitokauden-alkuvuosi avatut-paatokset]
            (= (ffirst paatos) :tavoitehinnan-muutokset) [tavoitehinnan-muutokset/tavoitehinnan-muutokset e! (second (first paatos)) oikeudet-muokata? tallennus-kesken? avatut-paatokset (:tavoitehinnan-muutokset app)]
            (= (ffirst paatos) :tavoitehinnan-pysyvat-muutokset) [tavoitehinnan-muutokset/tavoitehinnan-muutokset-2025 e! (second (first paatos)) oikeudet-muokata? tallennus-kesken? avatut-paatokset]
            (= (ffirst paatos) :tavoitehinnan-ylitys) [hintapaatokset/tavoitehinnan-ylitys e! (second (first paatos)) oikeudet-muokata? tallennus-kesken? avatut-paatokset]
            (= (ffirst paatos) :tavoitehinnan-alitus) [hintapaatokset/tavoitehinnan-alitus e! (second (first paatos)) tallennus-kesken? avatut-paatokset]
            (= (ffirst paatos) :kattohinnan-ylitys) [hintapaatokset/kattohinnan-ylitys e! (second (first paatos)) oikeudet-muokata? tallennus-kesken? avatut-paatokset]
            (= (ffirst paatos) :valikatselmuspoytakirjaan-liitettavat-raportit) [raportit/raportit e! (second (first paatos)) tallennus-kesken? hoitokauden-alkuvuosi avatut-paatokset]
            (= (ffirst paatos) :hoitovuoden-lopun-indeksikorjaus) [indeksikorjaus/paatos e! (second (first paatos)) oikeudet-muokata? tallennus-kesken? avatut-paatokset]
            (= (ffirst paatos) :hoidonjohtopalkkion-muutos) [hoidonjohtopalkkio/paatos e! (second (first paatos)) oikeudet-muokata? tallennus-kesken? avatut-paatokset]
            (= (ffirst paatos) :hoitovuoden-lopun-tavoite-ja-kattohinta) [hoitovuoden-lopun-hinnat/paatos e! (second (first paatos)) oikeudet-muokata? tallennus-kesken? avatut-paatokset]
            :else nil)))]]))

(defn- varmista-hoitokauden-alkuvuosi [valittu-hoitokausi]
  (let [hoitokausi-urakkakauden-jalkeen? (when-not (nil? valittu-hoitokausi) (onko-hoitokausi-urakkakauden-jalkeen? valittu-hoitokausi (pvm/vuosi (-> @tila/yleiset :urakka :loppupvm))))
        hoitokausi-ennen-urakkakautta? (when-not (nil? valittu-hoitokausi) (onko-hoitokausi-ennen-urakkakautta? valittu-hoitokausi (pvm/vuosi (-> @tila/yleiset :urakka :alkupvm))))]

    (cond
      (and (nil? valittu-hoitokausi) (pvm/jalkeen? (pvm/nyt) (-> @tila/yleiset :urakka :loppupvm)))
      (dec (pvm/vuosi (-> @tila/yleiset :urakka :loppupvm)))

      (and (nil? valittu-hoitokausi) (pvm/ennen? (pvm/nyt) (-> @tila/yleiset :urakka :alkupvm)))
      (pvm/vuosi (-> @tila/yleiset :urakka :alkupvm))

      (and (not hoitokausi-ennen-urakkakautta?) (not hoitokausi-urakkakauden-jalkeen?) (not (nil? valittu-hoitokausi)))
      (pvm/vuosi (first valittu-hoitokausi))

      (and (nil? valittu-hoitokausi) (pvm/valissa? (pvm/nyt) (-> @tila/yleiset :urakka :alkupvm) (-> @tila/yleiset :urakka :loppupvm)))
      ;; Jos ollaan hoitokauden alussa eli 10,11,12 kuukaudessa, niin annetaan vuosi. Muuten pudotetaan siitä yksi vuosi pois.
      (if (>= (pvm/kuukausi (pvm/nyt)) 10)
        (pvm/vuosi (pvm/nyt))
        (dec (pvm/vuosi (pvm/nyt))))

      :else
      (if hoitokausi-urakkakauden-jalkeen?
        (dec (pvm/vuosi (-> @tila/yleiset :urakka :loppupvm)))
        (pvm/vuosi (-> @tila/yleiset :urakka :alkupvm))))))

(defn valikatselmus* [e! app]
  (let [valittu-hoitokausi (or @urakan-tiedot/valittu-hoitokausi (:valittu-hoitokausi app))
        hoitokauden-alkuvuosi (varmista-hoitokauden-alkuvuosi valittu-hoitokausi)]
    (komp/luo
      (komp/lippu valikatselmus-tiedot/valikatselmus-nakymassa?)
      (komp/piirretty (fn [this]
                        (let [valittu-urakka-id @nav/valittu-urakka-id]
                          (e! (valikatselmus-tiedot/->HaeValikatselmuksenTiedot
                                valittu-urakka-id
                                hoitokauden-alkuvuosi)))))
      (fn [e! app]
        (let [nakyma-app (if (nil? (:valittu-hoitokausi app))
                           (assoc app
                             :hoitokauden-alkuvuosi hoitokauden-alkuvuosi
                             :valittu-hoitokausi
                             [(pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
                              (pvm/paivan-lopussa
                                (pvm/hoitokauden-loppupvm
                                  (inc hoitokauden-alkuvuosi)))])
                           app)]
          [pf/osio {:hasBodyWrapper false
                    :isPlain true
                    :className "harja-pf-nakyma pf-v6-u-font-family-text pf-v6-u-font-size-md pf-v6-u-text-color-regular"}
           (if (:haku-kaynnissa? nakyma-app)
             [:div.valikatselmus-haku
              [yleiset/ajax-loader-pieni "Haetaan välikatselmuksen tietoja..."]]
             [pf/ruudukko {:hasGutter true}
              [pf/ruutu {:span 12 :xl 7}
               [pf/pino {:hasGutter true}
                [valikatselmus-otsikko-ja-tiedot e! nakyma-app]
                [paatoskomponentit e! nakyma-app]]]
              [pf/ruutu {:span 12 :xl 5}
               [yhteevetolaatikko/yhteenvetolaatikko e! nakyma-app]]])])))))

(defn valikatselmus []
  (tuck/tuck tila/valikatselmus valikatselmus*))
