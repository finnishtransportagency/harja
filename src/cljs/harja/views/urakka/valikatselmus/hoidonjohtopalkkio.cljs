(ns harja.views.urakka.valikatselmus.hoidonjohtopalkkio
  (:require [harja.ui.patternfly :as pf]
            [harja.ui.modal :as modal]
            [harja.ui.yleiset :as yleiset]
            [harja.tiedot.urakka.urakka :as tila]
            [harja.fmt :as fmt]
            [harja.tiedot.urakka.valikatselmus.valikatselmus-tiedot :as valikatselmus-tiedot]
            [harja.views.urakka.valikatselmus.yhteiset :as valikatselmus-yhteiset]))

(defn- laskenta-modaali [paatos]
  [:div
   [:div.flex-row
    [:p.yla-selite-korkea "Hoidonjohtopalkkioon tehdään muutos, jos hoitovuoden lopun tavoitehinta ilman indeksitarkistuksia muuttuu"
     [:span.laskenta-rivi-lukema " > 5% "] "tarjouksen mukaisen tavoitehintaan verrattuna."]]

   [pf/tietorivi "Hoitovuoden lopun tavoitehinta ilman indeksitarkistuksia"
    (fmt/euro-opt (:hv_lopun_indkorjaamaton_tavoitehinta paatos)) {:vahva? true}]

   [pf/tietorivi "Tarjouksen mukainen tavoitehinta"
    (fmt/euro-opt (:tarjouksen_tavoitehinta paatos)) {:vahva? true}]

   [pf/tietorivi (str "Muutosprosentti ("
                   (fmt/euro-opt (:hv_lopun_indkorjaamaton_tavoitehinta paatos)) " / "
                   (fmt/euro-opt (:tarjouksen_tavoitehinta paatos)) " - 1) * 100")
    [:<> (fmt/desimaaliluku (:muutosprosentti paatos) 1) "%"] {:vahva? true}]

   (when-not (= 0 (:hoidonjohtopalkkio_muutos paatos))
     [pf/tietorivi "Hoitovuoden indeksikorjattu hoidonjohtopalkkio"
      (fmt/euro-opt (:hoidonjohtopalkkio paatos)) {:vahva? true}])

   (when-not (= 0 (:hoidonjohtopalkkio_muutos paatos))
     [:div.row.laskenta-kaava
      [:div.laskenta-rivi-lukema.laskenta-avattuna "Hoidonjohtopalkkion muutos ="]
      [:div.laskenta-rivi-matalampi (str "(" (fmt/euro-opt (:hv_lopun_indkorjaamaton_tavoitehinta paatos)) " / "
                                      (fmt/euro-opt (:tarjouksen_tavoitehinta paatos)) " - 1) * "
                                      (fmt/euro-opt (:hoidonjohtopalkkio paatos))
                                      " = ")
       [:span.laskenta-rivi-matalampi.laskenta-rivi-lukema (fmt/euro-opt (:hoidonjohtopalkkio_muutos paatos))]]])])

(defn paatos [e! paatos voi-muokata? tallennus-kesken? avatut-paatokset]
  (let [paatos-avain :hoidonjohtopalkkion-muutos
        paatos-tehty? (some? (:id paatos))
        on-oikeudet? (valikatselmus-yhteiset/onko-oikeudet-tehda-paatos? (-> @tila/yleiset :urakka :id))]
    ^{:key (str "paatos-" (name paatos-avain))}
    [pf/kortti {:isExpanded (not (contains? avatut-paatokset paatos-avain))}
     [valikatselmus-yhteiset/paatosotsikko-ja-avaus e! "Hoidonjohtopalkkion muutos" paatos-tehty? paatos-avain avatut-paatokset
      (valikatselmus-tiedot/->AvaaPaatos paatos-avain)]
     (when (and (:hoitovuosi-kesken? paatos) (not (contains? avatut-paatokset paatos-avain)))
       [pf/kortin-avautuva-sisalto
        [pf/kortin-sisalto {:className "pf-v6-l-stack pf-m-gutter"}
         [:p "Sisältö nähtävillä vasta, kun hoitokausi päättyy."]]])

     (when (and (not (:hoitovuosi-kesken? paatos)) (not (contains? avatut-paatokset paatos-avain)))
       [pf/kortin-avautuva-sisalto
        [pf/kortin-sisalto {:className "pf-v6-l-stack pf-m-gutter"}
         [:div
          [:p.pf-v6-u-mb-md "Hoidonjohtopalkkioon tehdään muutos, jos hoitovuoden lopun tavoitehinta ilman indeksitarkistuksia muuttuu"
           [:strong " > 5% "] "tarjouksen mukaisen tavoitehintaan verrattuna."]

          [:div
           [pf/tietorivi "Muutosprosentti"
            [:<> (fmt/desimaaliluku (:muutosprosentti paatos) 1) "%"] {:vahva? true}]

           [pf/tietorivi "Hoidonjohtopalkkion muutos"
            (fmt/euro-opt false (:hoidonjohtopalkkio_muutos paatos)) {:vahva? true}]

           [:div.pf-v6-u-my-md
            [yleiset/linkki "Näytä laskenta"
             (fn [] (modal/nayta! {:otsikko "Laskenta"
                                   :otsikko-muotoilut {:font-size "32px"}
                                   :body-tyyli {:margin-bottom "24px"}
                                   :content-tyyli {:padding-top "24px" :padding-bottom "24px"}
                                   :footer [pf/toimintopainike "secondary" "Sulje" #(modal/piilota!) {}]
                                   :footer-tyyli {:text-align "left"}}
                      [laskenta-modaali paatos]))
             {:luokka "pf-v6-c-button pf-m-link pf-m-inline"}]]

           [pf/erotin {:className "pf-v6-u-my-md"}]



           [:div
            [:div [pf/ilmoitus "info" (str
                                        (if (= 0 (:hoidonjohtopalkkio_muutos paatos))
                                          "Tavoitehinnan muutos on pienempi kuin 5%. Ei muuteta hoidonjohtopalkkiota."
                                          "Päätöksen tallentaminen luo kulun Harjaan. Kulua ei lasketa tavoitehintaan."))
                   nil]]

            [valikatselmus-yhteiset/paatosnapit paatos-tehty? on-oikeudet? paatos tallennus-kesken? (and (not (:virheet paatos)) voi-muokata?)
             ;; Vahvista
             #(e! (valikatselmus-tiedot/->TallennaHoidonjohtopalkkionMuutospaatos paatos))
             ;; Peru päätös
             #(e! (valikatselmus-tiedot/->HaeKetjutetustiKumoutuvatPaatokset
                    paatos
                    (fn [] (e! (valikatselmus-tiedot/->PeruValikatselmusPaatos paatos)))))]

            (when (:virheet paatos)
              [:div.pf-v6-u-mt-md
               [pf/ilmoitus "warning" "Et voi vahvistaa päätöstä, sillä osa pohjatiedoista puuttuu"
                (:virheet paatos)]])]]]]])]))
