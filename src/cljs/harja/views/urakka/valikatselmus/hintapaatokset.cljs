(ns harja.views.urakka.valikatselmus.hintapaatokset
  (:require [clojure.string :as str]
            [reagent.core :as r :refer [atom]]

            [harja.ui.ikonit :as ikonit]
            [harja.ui.pf-kentat :as pf-kentat]
            [harja.ui.patternfly :as pf]
            [harja.ui.modal :as modal]
            [harja.ui.yleiset :as yleiset]
            [harja.tiedot.urakka.urakka :as tila]
            [harja.fmt :as fmt]
            [harja.tiedot.urakka.valikatselmus.valikatselmus-tiedot :as valikatselmus-tiedot]
            [harja.validointi :as validointi]
            [harja.views.urakka.valikatselmus.yhteiset :as valikatselmus-yhteiset]))

(defn tavoitehinnan-ylitys [e! paatos voi-muokata? tallennus-kesken? avatut-paatokset]
  (let [paatos-avain :tavoitehinnan-ylitys
        paatos-tehty? (some? (:id paatos))
        on-oikeudet? (valikatselmus-yhteiset/onko-oikeudet-tehda-paatos? (-> @tila/yleiset :urakka :id))]
    ^{:key (str "paatos-" (name paatos-avain))}
    [pf/kortti {:isExpanded (not (contains? avatut-paatokset paatos-avain))}

     [valikatselmus-yhteiset/paatosotsikko-ja-avaus e! "Tavoitehinnan ylitys" paatos-tehty? paatos-avain avatut-paatokset
      (valikatselmus-tiedot/->AvaaPaatos paatos-avain)]

     (when tallennus-kesken?
       [yleiset/ajax-loader-pieni "Tallennetaan tietoja..."])

     (when (not (contains? avatut-paatokset paatos-avain))
       [pf/kortin-avautuva-sisalto
        [pf/kortin-sisalto
         [pf/pino {:hasGutter true}
          [pf/tietorivi "Tavoitehinnan ylitys"
           (fmt/euro-opt false (:ylityksen_maara paatos)) {:vahva? true}]
          [pf/tietorivi (str "Tilaaja maksaa (" (:tilaajan_prosentti paatos) " %)")
           (fmt/euro-opt false (:tilaaja_maksaa paatos)) {:vahva? true}]
          [pf/tietorivi (str "Urakoitsija maksaa (" (:urakoitsijan_prosentti paatos) " %)")
           (fmt/euro-opt false (:urakoitsija_maksaa paatos)) {:vahva? true}]

          [pf/erotin]

          [:div
           (when (:virheet paatos)
             [pf/ilmoitus "warning" "Et voi vahvistaa päätöstä, sillä osa pohjatiedoista puuttuu"
              (:virheet paatos)])
           [valikatselmus-yhteiset/paatosnapit paatos-tehty? on-oikeudet? paatos tallennus-kesken?
            (and voi-muokata? (not (:virheet paatos)))
            ;; Vahvista
            #(e! (valikatselmus-tiedot/->TallennaTavoitehinnanYlitysPaatos paatos))
            ;; Peru päätös
            #(e! (valikatselmus-tiedot/->HaeKetjutetustiKumoutuvatPaatokset
                   paatos
                   (fn [] (e! (valikatselmus-tiedot/->PeruValikatselmusPaatos paatos)))))]]]]])]))

(defn- tavoitehinnan-laskentamodaali [paatos]
  (let []
    [:div
     [:div.pf-v6-l-flex.pf-m-justify-content-space-between.pf-m-space-items-md
      [:p "Mikäli toteutuneiden hankintakustannusten, johto- ja hallintakorvauksen sekä hoidonjohtopalkkion yhteisarvo alittaa kyseisen hoitovuoden tavoitehinnan, maksetaan
      urakoitsijalle tavoitepalkkiota 30% hoitovuoden tavoitehinnan alituksesta."]]
     [:div.pf-v6-l-flex.pf-m-justify-content-space-between.pf-m-space-items-md
      [:p "Jos tavoitepalkkio > 3 %, siirretään ylittävä osuus seuraavan hoitovuoden hoitotöiden hankintakustannuksiin alennukseksi."]]
     [:div.pf-v6-l-flex.pf-m-justify-content-space-between.pf-m-space-items-md
      [:p "Poikkeus: viimeisenä hoitovuonna ei ole siirtomahdollisuutta. Tavoitepalkkio maksetaan täysimääräisesti koko viimeisen vuoden hoitovuoden
      lopun tavoitehinnan alittavasta osuudesta."]]]))

(defn tavoitehinnan-alitus [e! paatos tallennus-kesken? avatut-paatokset]
  (let [paatos-avain :tavoitehinnan-alitus
        paatos-tehty? (some? (:id paatos))
        on-oikeudet? (valikatselmus-yhteiset/onko-oikeudet-tehda-paatos? (-> @tila/yleiset :urakka :id))]
    ^{:key (str "paatos-" (name paatos-avain))}
    [pf/kortti {:isExpanded (not (contains? avatut-paatokset paatos-avain))}
     [valikatselmus-yhteiset/paatosotsikko-ja-avaus e! "Tavoitehinnan alitus" paatos-tehty? paatos-avain avatut-paatokset
      (valikatselmus-tiedot/->AvaaPaatos paatos-avain)]
     (when (not (contains? avatut-paatokset paatos-avain))
       [pf/kortin-avautuva-sisalto
        [pf/kortin-sisalto
         [pf/pino {:hasGutter true}
          [pf/tietorivi "Tavoitehinnan alitus"
           (fmt/euro-opt false (:alituksen_maara paatos)) {:vahva? true}]
          [pf/tietorivi (str "Tavoitepalkkio (" (:tavoitepalkkion_maksuprosentti paatos) " %)")
           (fmt/euro-opt false (:tavoitepalkkio paatos)) {:vahva? true}]
          (when-not (:viimeinen_hoitokausi paatos)
            [:div.pf-v6-l-flex.pf-m-justify-content-space-between.pf-m-space-items-md
             [:div.pf-v6-u-font-size-sm (str "max. " (:tavoitepalkkion_maksimi_prosentti paatos) "% hoitovuoden alun indeksikorjatusta tavoitehinnasta.")]])
          ;; Näytetään siirron määrä vain, jos sitä on. Esim viimeisenä vuotena ei siirretä mitään.
          (when (and (:siirron_maara paatos) (not= 0 (:siirron_maara paatos)))
            [pf/tietorivi "Siirretään seuraavan vuoden hankintakustannuksiin alennukseksi"
             (fmt/euro-opt false (:siirron_maara paatos)) {:vahva? true}])

          [:div.pf-v6-u-my-md
           [yleiset/linkki "Näytä laskenta"
            (fn [] (modal/nayta! {:otsikko "Laskenta"
                                  :otsikko-muotoilut {:font-size "32px"}
                                  :body-tyyli {:margin-bottom "16px"}
                                  :content-tyyli {:padding-top "24px" :padding-bottom "24px"}
                                  :footer [pf/toimintopainike "secondary" "Sulje" #(modal/piilota!) {:ikoni [ikonit/sulje]}]
                                  :footer-tyyli {:text-align "left"}}
                     [tavoitehinnan-laskentamodaali paatos]))]]

          [pf/erotin]

          ;; Päätöksenteko napit tai mahdollinen virhe
          [:div
           (when (:virheet paatos)
             [pf/ilmoitus "warning" "Et voi vahvistaa päätöstä, sillä osa pohjatiedoista puuttuu"
              (:virheet paatos)])

           [valikatselmus-yhteiset/paatosnapit paatos-tehty? on-oikeudet? paatos tallennus-kesken? (not (:virheet paatos))
            ;; Vahvista 
            #(e! (valikatselmus-tiedot/->TallennaTavoitehinnanAlitusPaatos paatos))
            ;; Peru päätös 
            #(e! (valikatselmus-tiedot/->HaeKetjutetustiKumoutuvatPaatokset
                   paatos
                   (fn [] (e! (valikatselmus-tiedot/->PeruValikatselmusPaatos paatos)))))]]]]])]))

(defn kattohinnan-ylitys [e! paatos voi-muokata? tallennus-kesken? avatut-paatokset]
  (let [paatos-avain :kattohinnan-ylitys
        paatos-tehty? (some? (:id paatos))
        siirra? (:siirra? paatos)
        paatos-tallennukseen (dissoc paatos :virhe) ;; Virhettä ei virheen tapahtumisen jälkeen tarvita enää tallennusnapeissa.
        on-oikeudet? (valikatselmus-yhteiset/onko-oikeudet-tehda-paatos? (-> @tila/yleiset :urakka :id))
        siirrettava (atom (if (:siirrettava_maara paatos) (:siirrettava_maara paatos) 0))
        siirtorajoitus? (when (:siirtorajoitus_prosentti paatos) true)
        siirron-rajoitus-virhe? (or (and (string? (:virhe paatos))
                                      (str/includes? (:virhe paatos) "Siirron rajoitus ylitetty."))
                                  (and siirtorajoitus?
                                    (number? @siirrettava)
                                    (number? (:maksimi_siirrettava_maara paatos))
                                    (> @siirrettava (:maksimi_siirrettava_maara paatos))))]
    ^{:key (str "paatos-" (name paatos-avain))}
    [pf/kortti {:isExpanded (not (contains? avatut-paatokset paatos-avain))}

     [valikatselmus-yhteiset/paatosotsikko-ja-avaus e! "Kattohinnan ylitys" paatos-tehty? paatos-avain avatut-paatokset
      (valikatselmus-tiedot/->AvaaPaatos paatos-avain)]

     (when tallennus-kesken?
       [yleiset/ajax-loader-pieni "Tallennetaan tietoja..."])

     (when (not (contains? avatut-paatokset paatos-avain))
       [pf/kortin-avautuva-sisalto
        [pf/kortin-sisalto
         [pf/pino {:hasGutter true}
          [pf/tietorivi "Kattohinnan ylitys"
           (fmt/euro-opt false (:ylityksen_maara paatos)) {:vahva? true}]
          (when (and (not paatos-tehty?) (not (:viimeinen_hoitokausi paatos)))
            [pf/lomake {:className "pf-v6-u-p-md"
                        :onSubmit #(.preventDefault %)}
             [:div.pf-v6-l-flex.pf-m-justify-content-space-between.pf-m-space-items-md
              [:div
               [pf-kentat/valintaruutu
                {:input-id "kattohinta-siirretaan"
                 :disabled? (or paatos-tehty? false)
                 :teksti "Aseta siirrettävä määrä (€)"}
                (r/wrap
                  siirra?
                  (fn [uusi-arvo]
                    (e! (valikatselmus-tiedot/->PaivitaKattohinnanSiirtoCheckbox uusi-arvo))))]]
              [:div (when (and siirra? siirtorajoitus?) {:class "pf-v6-u-mb-sm"})
               (when siirra?
                 [pf-kentat/otsikollinen-eurokentta {:otsikko "Siirrettävä määrä (€)"
                                                     :alaotsikko (when siirtorajoitus? (str "Max. " (fmt/euro-opt false (:maksimi_siirrettava_maara paatos)) "*"))
                                                     :kentta-params {:tyyppi :euro
                                                                     :teksti-oikealla ""
                                                                     :desimaalien-maara 2
                                                                     :piilota-yksikko-otsikossa? true
                                                                     :nimi :siirto
                                                                     :veda-oikealle? true
                                                                     :pakollinen? true
                                                                     :virhe? siirron-rajoitus-virhe?
                                                                     :muokattu? true
                                                                     :elementin-id "kattohinta-ylitys-siirto"
                                                                     :toiminta-f #(e! (valikatselmus-tiedot/->PaivitaKattohinnanSiirtoMaara %))
                                                                     :on-blur #(e! (valikatselmus-tiedot/->PaivitaKattohinnanSiirtoMaara @siirrettava))
                                                                     :disabled? (or paatos-tehty? false)}
                                                     :arvo-atom siirrettava}])]]
             (when (and siirra? siirtorajoitus?)
               [:div.pf-v6-u-font-size-sm
                [:p "*Enintään 3% laskettuna hoitovuoden lopun kattohinnasta."]])])

          [pf/tietorivi "Urakoitsija maksaa"
           (fmt/euro-opt false (:urakoitsija_maksaa paatos)) {:vahva? true}]
          (when (and (:siirrettava_maara paatos) (> (:siirrettava_maara paatos) 0))
            [pf/tietorivi "Siirretään seuraavalle hoitovuodelle"
             (fmt/euro-opt false (:siirrettava_maara paatos)) {:vahva? true}])
          [pf/erotin]

          [:div
           (when (:virheet paatos)
             [pf/ilmoitus "warning" "Et voi vahvistaa päätöstä, sillä osa pohjatiedoista puuttuu"
              (:virheet paatos)])

           ;; Päätöksenteko napit
           [valikatselmus-yhteiset/paatosnapit paatos-tehty? on-oikeudet? paatos-tallennukseen tallennus-kesken?
            (and voi-muokata? (not (:virheet paatos)))
            ;; Vahvista
            #(e! (valikatselmus-tiedot/->TallennaKattohinnanYlitysPaatos paatos-tallennukseen))
            ;; Peru päätös
            #(e! (valikatselmus-tiedot/->HaeKetjutetustiKumoutuvatPaatokset
                   paatos
                   (fn [] (e! (valikatselmus-tiedot/->PeruValikatselmusPaatos paatos)))))]]]]])]))
