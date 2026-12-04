(ns harja.views.urakka.valikatselmus.lupaukset
  (:require [harja.ui.patternfly :as pf]
            [harja.ui.yleiset :as yleiset]
            [harja.tiedot.urakka.urakka :as tila]
            [harja.fmt :as fmt]
            [harja.tiedot.urakka.valikatselmus.valikatselmus-tiedot :as valikatselmus-tiedot]
            [harja.tiedot.urakka.siirtymat :as siirtymat]
            [harja.views.urakka.valikatselmus.yhteiset :as valikatselmus-yhteiset]))

(defn lupauspaatos [e! paatos voi-muokata? tallennus-kesken? hoitokauden-alkuvuosi avatut-paatokset]
  (let [paatos-avain :lupaukset
        tyyppi (:tyyppi paatos)
        paatos-tehty? (some? (:id paatos))
        alitetut-pisteet (- (:luvatut_pisteet paatos) (:toteutuneet_pisteet paatos))
        ylitetyt-pisteet (- (:toteutuneet_pisteet paatos) (:luvatut_pisteet paatos))
        on-oikeudet? (valikatselmus-yhteiset/onko-oikeudet-tehda-paatos? (-> @tila/yleiset :urakka :id))]

    ^{:key (str "paatos-" (name paatos-avain))}
    [pf/kortti {:isExpanded (not (contains? avatut-paatokset paatos-avain))}
     [valikatselmus-yhteiset/paatosotsikko-ja-avaus e! "Lupaukset" paatos-tehty? paatos-avain avatut-paatokset
      (valikatselmus-tiedot/->AvaaPaatos paatos-avain)]

     (when tallennus-kesken?
       [yleiset/ajax-loader-pieni "Tallennetaan tietoja..."])

     (when (and (not (:hoitovuosi-kesken? paatos)) (not (contains? avatut-paatokset paatos-avain)))
       [pf/kortin-avautuva-sisalto
        [pf/kortin-sisalto {:className "pf-v6-l-stack pf-m-gutter"}
         [:div
          ;; Tuloksia ei näytetä mikäli tarjouksen tavoitehinta puuttuu
          (when (and (< 0 (:toteutuneet_pisteet paatos)) (:tavoitehinta paatos))
            [:div
             [pf/tietorivi "Toteuma"
              (:toteutuneet_pisteet paatos) {:vahva? true}]
             [pf/tietorivi "Luvattu yhteispistemäärä"
              (:luvatut_pisteet paatos) {:vahva? true}]
             [pf/tietorivi "Tulos"
              (cond
                (= "bonus" tyyppi)
                (str "+" ylitetyt-pisteet)

                (= (:luvatut_pisteet paatos) (:toteutuneet_pisteet paatos))
                "0"

                :else
                (str "-" alitetut-pisteet)) {:vahva? true}]])

          [:div.pf-v6-u-my-md
           [harja.ui.yleiset/linkki "Siirry lupauksiin"
            #(siirtymat/avaa-lupaukset hoitokauden-alkuvuosi)
            {:luokka "klikattava alleviivaa"}]]

          ;; Laskentoja ei näytetä, mikäli tarjouksen tavoitehinta puuttuu
          (when (:tarjous_tavoitehinta paatos)
            [:div
             [:div
              (cond
                (= "sanktio" tyyppi)
                [:div
                 [:p (str "Luvatun yhteispistemäärän alittaminen johtaa kutakin alittuvaa pistettä kohden " (:sanktioprosentti paatos) " %
           sanktioon kyseisen hoitovuoden tarjouksen mukaisesta tavoitehinnasta.")]
                 [:p.pf-v6-u-mb-md (str "Lupaussanktio = " alitetut-pisteet
                                     " * " (/ (:sanktioprosentti paatos) 100)
                                     " * " (:tarjous_tavoitehinta paatos)
                                     " = ") [:strong (fmt/euro-opt (:lupaussanktio paatos))]]]
                (= "bonus" tyyppi)
                ^{:key (str "lupaus-" (gensym))}
                [:div
                 [:p (str "Luvatun yhteispistemäärän ylittäminen kutakin ylittävää pistettä kohden tuottaa " (:bonusprosentti paatos) " %
           bonuksen kyseisen hoitovuoden tarjouksen mukaisesta tavoitehinnasta.")]
                 [:p.pf-v6-u-mb-md (str "Lupausbonus = " ylitetyt-pisteet
                                     " * " (/ (:bonusprosentti paatos) 100)
                                     " * " (:tarjous_tavoitehinta paatos)
                                     " = ") [:strong (fmt/euro-opt (:lupausbonus paatos))]]])]

             [:div
              (cond
                (= "bonus" tyyppi)
                [:<>
                 [:div
                  [:div "Lupausbonus:"]
                  [:div [:strong (fmt/euro-opt (:lupausbonus paatos))]
                   (when (not (nil? (:indeksikorotus paatos)))
                     (str " (+ indeksi  " (fmt/euro-opt (:indeksikorotus paatos)) " )"))]]]
                (= "sanktio" tyyppi)
                [:<>
                 [:div
                  [:div "Lupaussanktio:"]
                  [:div [:strong (fmt/euro-opt (:lupaussanktio paatos))]
                   (when (not (nil? (:indeksikorotus paatos)))
                     (str " (+ indeksi  " (fmt/euro-opt (:indeksikorotus paatos)) " )"))]]]
                (= (:luvatut_pisteet paatos) (:toteutuneet_pisteet paatos))
                [:<>
                 [:div.pf-v6-u-font-size-lg "Ei bonusta eikä sanktiota"]])]])

          [pf/erotin {:className "pf-v6-u-my-md"}]

          ;; Jos päätöksessä on virhe, niin näytetään se
          (when (:virheet paatos)
            [:div [pf/ilmoitus "warning" "Et voi vahvistaa päätöstä, sillä osa pohjatiedoista puuttuu"
                   (:virheet paatos)]])

          ;; Muokkaa, eli poista päätös, tai jos sitä ei ole tehty, niin tee päätös
          [valikatselmus-yhteiset/paatosnapit paatos-tehty? on-oikeudet? paatos tallennus-kesken? (and (not (:virheet paatos)) voi-muokata?)
           ;; Vahvista
           #(e! (valikatselmus-tiedot/->TallennaLupausPaatos paatos))
           ;; Peru päätös
           #(e! (valikatselmus-tiedot/->HaeKetjutetustiKumoutuvatPaatokset
                  paatos
                  (fn [] (e! (valikatselmus-tiedot/->PeruValikatselmusPaatos paatos)))))
           #(if (:lupaussanktio paatos)
              [:p "Aluevastaava tekee päätöksen sanktion maksamisesta."]
              [:p "Aluevastaava tekee päätöksen bonuksen maksamisesta."])]]]])

     ;; Ei näytetä sisältöä, mikäli hoitovuosi on kesken
     (when (and (:hoitovuosi-kesken? paatos) (not (contains? avatut-paatokset paatos-avain)))
       [pf/kortin-avautuva-sisalto
        [pf/kortin-sisalto {:className "pf-v6-l-stack pf-m-gutter"}
         [:p "Sisältö nähtävillä vasta, kun hoitokausi päättyy."]]])]))
