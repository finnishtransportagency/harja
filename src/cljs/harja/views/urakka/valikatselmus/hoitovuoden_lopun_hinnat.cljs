(ns harja.views.urakka.valikatselmus.hoitovuoden-lopun-hinnat
  (:require [harja.ui.patternfly :as pf]
            [harja.tiedot.urakka.urakka :as tila]
            [harja.fmt :as fmt]
            [harja.tiedot.urakka.valikatselmus.valikatselmus-tiedot :as valikatselmus-tiedot]
            [harja.views.urakka.valikatselmus.yhteiset :as valikatselmus-yhteiset]))

(defn paatos [e! paatos oikeudet-muokata? tallennus-kesken? avatut-paatokset]
  (let [paatos-avain :hoitovuoden-lopun-tavoite-ja-kattohinta
        paatos-tehty? (some? (:id paatos))
        on-oikeudet? (valikatselmus-yhteiset/onko-oikeudet-tehda-paatos? (-> @tila/yleiset :urakka :id))]

    ^{:key (str "paatos-" (name paatos-avain))}
    [pf/kortti {:isExpanded (not (contains? avatut-paatokset paatos-avain))}
     [valikatselmus-yhteiset/paatosotsikko-ja-avaus e! "Hoitovuoden lopun tavoite- ja kattohinta" paatos-tehty? paatos-avain avatut-paatokset
      (valikatselmus-tiedot/->AvaaPaatos paatos-avain)]

     (when (not (contains? avatut-paatokset paatos-avain))
       [pf/kortin-avautuva-sisalto
        [pf/kortin-sisalto {:className "pf-v6-l-stack pf-m-gutter"}
         [:div
          [:div
           [:div
            [pf/tietorivi "Hoitovuoden alun indeksikorjattu tavoitehinta"
             [:strong (fmt/euro-opt false (:tavoitehinta_ennen paatos))] {:vahva? true}]
            [pf/tietorivi "Tavoitehinnan muutokset"
             [:strong (fmt/euro-opt false true (:tavoitehinnan_muutokset paatos))] {:vahva? true}]
            ;; Jos urakalle on asetettu parametriksi, että tavoitehintaan vaikuttaa myös hoitovuoden lopun indeksikorjaukset
            (when (:lisaa_tavoitehintaan_lopunindeksikorjaus paatos)
              [pf/tietorivi "Hoitovuoden lopun indeksikorjaus"
               [:strong (fmt/euro-opt false (:hoitokauden_lopun_indeksikorjaus paatos))] {:vahva? true}])

            [pf/tietorivi "Hoitovuoden lopun tavoitehinta"
             (fmt/euro-opt false (:tavoitehinta_jalkeen paatos)) {:vahva? true}]
            [pf/tietorivi [:<> [:div.pf-v6-u-font-size-lg "Hoitovuoden lopun kattohinta"] [:div.pf-v6-u-font-size-sm (str (fmt/piste->pilkku (:kattohintakerroin paatos)) " x hoitovuoden lopun tavoitehinta")]]
             (fmt/euro-opt false (:kattohinta paatos)) {:vahva? true}]]
           [pf/erotin {:className "pf-v6-u-my-md"}]

           (when (:virheet paatos)
             [:div
              [pf/ilmoitus "warning" "Et voi vahvistaa päätöstä, sillä osa pohjatiedoista puuttuu"
               (:virheet paatos)]])

           [:div
            [valikatselmus-yhteiset/paatosnapit paatos-tehty? on-oikeudet? paatos tallennus-kesken?
             (or (not on-oikeudet?) (not (:virheet paatos)))
             ;; Vahvista
             #(e! (valikatselmus-tiedot/->TallennaHoitokaudenlopunHintapaatos paatos))
             ;; Peru päätös
             #(e! (valikatselmus-tiedot/->HaeKetjutetustiKumoutuvatPaatokset
                    paatos
                    (fn [] (e! (valikatselmus-tiedot/->PeruValikatselmusPaatos paatos)))))]]]]]])]))
