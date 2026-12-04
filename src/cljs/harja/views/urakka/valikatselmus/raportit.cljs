(ns harja.views.urakka.valikatselmus.raportit
  (:require [harja.ui.patternfly :as pf]
            [harja.ui.ikonit :as ikonit]
            [harja.tiedot.urakka.urakka :as tila]
            [harja.tiedot.urakka.valikatselmus.valikatselmus-tiedot :as valikatselmus-tiedot]
            [harja.tiedot.urakka.siirtymat :as siirtymat]
            [harja.views.urakka.valikatselmus.yhteiset :as valikatselmus-yhteiset]))

(defn raportit [e! {:keys [urakkaid virhe id] :as paatos} tallennus-kesken? hoitokauden-alkuvuosi avatut-paatokset]
  (let [paatos-avain :valikatselmuspoytakirjaan-liitettavat-raportit
        paatos-tehty? (some? id)
        on-oikeudet? (valikatselmus-yhteiset/onko-oikeudet-tehda-paatos? (-> @tila/yleiset :urakka :id))
        hallintayksikko-id (-> @tila/yleiset :urakka :hallintayksikko :id)
        voi-muokata? (not (:virhe paatos))]

    ^{:key (str "paatos-" (name paatos-avain))}
    [pf/kortti {:isExpanded (not (contains? avatut-paatokset paatos-avain))}
     [valikatselmus-yhteiset/paatosotsikko-ja-avaus e! "Raportit" paatos-tehty? paatos-avain avatut-paatokset
      (valikatselmus-tiedot/->AvaaPaatos paatos-avain)]

     (when (not (contains? avatut-paatokset paatos-avain))
       [pf/kortin-avautuva-sisalto
        [pf/kortin-sisalto {:className "pf-v6-l-stack pf-m-gutter"}
         [:div

          [:div.pf-v6-u-mb-md
           [:p "Tarkista, että seuraavien raporttien luvut ovat oikein ja liitä raportit välikatselmuspöytäkirjaan. Hoitovuoden raportointi lukitaan 31.12." (inc hoitokauden-alkuvuosi)]]

          [pf/pino {:hasGutter true}

           [pf/toimintopainike "secondary" "Ympäristöraportti"
            #(siirtymat/avaa-raportti :ymparistoraportti hallintayksikko-id urakkaid hoitokauden-alkuvuosi)
            {:ikoni [ikonit/livicon-document-full]}]

           [pf/toimintopainike "secondary" "Laskutusyhteenveto"
            #(siirtymat/avaa-raportti :laskutusyhteenveto-tyomaa hallintayksikko-id urakkaid hoitokauden-alkuvuosi)
            {:ikoni [ikonit/livicon-document-full]}]

           [pf/toimintopainike "secondary" "Tehtävämääräraportti"
            #(siirtymat/avaa-raportti :tehtavamaarat hallintayksikko-id urakkaid hoitokauden-alkuvuosi)
            {:ikoni [ikonit/livicon-document-full]}]]

          [pf/erotin {:className "pf-v6-u-my-md"}]

          [:div.pf-v6-u-mt-md
           [valikatselmus-yhteiset/paatosnapit paatos-tehty? on-oikeudet? paatos tallennus-kesken? (and voi-muokata? (not virhe))
            ;; Vahvista
            #(e! (valikatselmus-tiedot/->TallennaPoytakirjanRaporttiPaatos paatos))
            ;; Peru päätös
            #(e! (valikatselmus-tiedot/->HaeKetjutetustiKumoutuvatPaatokset
                   paatos
                   (fn [] (e! (valikatselmus-tiedot/->PeruValikatselmusPaatos paatos)))))]]]]])]))
