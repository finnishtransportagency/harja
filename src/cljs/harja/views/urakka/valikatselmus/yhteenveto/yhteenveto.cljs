(ns harja.views.urakka.valikatselmus.yhteenveto.yhteenveto
  (:require [harja.domain.laadunseuranta.sanktio :as sanktiot-domain]
            [harja.fmt :as fmt]
            [harja.asiakas.kommunikaatio :as k]
            [harja.tiedot.urakka :as tiedot-urakka]
            [harja.transit :as t]
            [harja.pvm :as pvm]

            [harja.ui.ikonit :as ikonit]
            [harja.ui.napit :as napit]

            [harja.tiedot.navigaatio :as nav]
            [harja.tiedot.urakka.urakka :as tila]
            [harja.tiedot.urakka.valikatselmus.valikatselmus-tiedot :as valikatselmus-tiedot]

            [harja.views.urakka.valikatselmus.yhteenveto.luvut :as luvut]
            [harja.views.urakka.valikatselmus.yhteenveto.sanktiot-ja-bonukset :as bonukset]))


(defn osio-lopun-tavoite-ja-katto
  [{:keys [urakan-parametrit hoitokauden-alkuvuosi]}
   {:keys [hoitovuoden-alun-indeksikorjattu-tavoitehinta tavoitehinnan-oikaisut-24-urakoille
           kirjallisesti-sovitut-muutokset menneet-pysyvat-muutokset
           toteumiin-perustuvat-muutokset-yht pysyvat-muutokset-toteuma-muutokset-yht
           thv-arvonvahennykset-yht hoitokauden_lopun_indeksikorjaus
           hoitovuoden-lopun-tavoitehinta hoitovuoden-lopun-kattohinta]}]
  (let [;; Täällä näytetään arvonvähennykset, jos ne kuuluvat tavoitehintaan
        nayta-arvonvahennykset? (sanktiot-domain/arvonvahennykset-vaikuttaa-tavoitehintaan? @nav/valittu-urakka @tiedot-urakka/valittu-hoitokausi)
        ;; Lasketaan tässä lopullinen tavoitehinnan muutokset yhteenvetoarvo - 25 urakoille
        tavoitehinnan-muutokset-yhteenveto-25 (+ pysyvat-muutokset-toteuma-muutokset-yht thv-arvonvahennykset-yht)
        ;; Tavoitehinnan muutokset -24 urakoille ja 2026 vuonna -24 urakoille
        tavoitehinnan-muutokset-yhteenveto-24 (+ tavoitehinnan-oikaisut-24-urakoille thv-arvonvahennykset-yht)]

    ;; Tämä :aria-live on tässä ruudunlukijaa varten, jotta se jätä tätä DOM:ssa 
    ;; linkin jälkeen olevaa h3-otsikkoa lukematta (tapahtui ainakin Windowsin Lukija-toiminnolla)
    [:<>
     [:div.row {:style {:display "flex"
                        :padding-bottom "8px"
                        :align-items "center"}}
      [:div.col-md-6 {:style {:padding-left "0"}}
       [:h2.yhteenveto "Yhteenveto"]]
      [:div.col-md-6 {:style {:padding-right "0"}}
       [:form.pull-right {:target "_blank" :method "POST"
                          :action (k/pdf-url :raportointi)}
        [:input {:type "hidden" :name "parametrit"
                 :value (t/clj->transit {:nimi :valikatselmusraportti
                                         :konteksti "urakka"
                                         :urakka-id (-> @tila/yleiset :urakka :id)
                                         :parametrit {:alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
                                                      :loppupvm (pvm/paivan-lopussa
                                                                  (pvm/hoitokauden-loppupvm
                                                                    (inc hoitokauden-alkuvuosi)))}})}]
        [napit/tallenna "Tallenna PDF" (constantly true)
         {:ikoni (ikonit/harja-icon-action-download) :luokka "nappi-toissijainen" :type "submit"
          :esta-prevent-default? true}]]]]
     [:div.valikatselmus-yhteenveto.osio {:aria-live "polite"}


      [:h3.padding-bottom-16 "Hoitovuoden lopun tavoite- ja kattohinta"]

      [:div.flex-row.summa-rivi-ylin
       [:span "Hoitovuoden alun indeksikorjattu tavoitehinta"]
       [:span (fmt/euro-opt false hoitovuoden-alun-indeksikorjattu-tavoitehinta)]]

      (when menneet-pysyvat-muutokset
        [:div.flex-row.summa-rivi
         [:span.sisennys "• Edellisten hoitovuosien pysyvien muutosten osuus (indeksikorjattu)"]
         [:span (fmt/euro-opt false menneet-pysyvat-muutokset)]])

      (if (:muutosten_hallinta urakan-parametrit)
        ;; ----------------------------------------------------
        ;; Uudemmat urakat
        ;; Pysyvät muutokset ja toteutumiin perustuvat muutokset
        [:<>
         [:div.flex-row.summa-rivi
          [:span "Tavoitehinnan muutokset"]
          [:span (str (when (> tavoitehinnan-muutokset-yhteenveto-25 0) "+")
                   (fmt/euro-opt false tavoitehinnan-muutokset-yhteenveto-25))]]

         (when kirjallisesti-sovitut-muutokset
           [:div.flex-row.summa-rivi
            [:span.sisennys "• Kirjallisesti sovitut muutokset"]
            [:span (str (when (> kirjallisesti-sovitut-muutokset 0) "+")
                     (fmt/euro-opt false kirjallisesti-sovitut-muutokset))]])

         [:div.flex-row.summa-rivi
          [:span.sisennys "• Toteumiin perustuvat muutokset"]
          [:span (str (when (> toteumiin-perustuvat-muutokset-yht 0) "+")
                   (fmt/euro-opt false toteumiin-perustuvat-muutokset-yht))]]

         ;; MHU 25
         ;; Vanhemmilla urakoilla tämä näkyy sanktiot osiossa
         (when nayta-arvonvahennykset?
           [:div.flex-row.summa-rivi
            [:span.sisennys "• Arvonvähennysten tavoitehintamuutokset"]
            [:span (fmt/euro-opt false thv-arvonvahennykset-yht)]])]


        ;; ----------------------------------------------------
        ;; Vanhemmat urakat
        ;; Käsin kirjatut tavoitehinnan oikaisut
        [:<>
         [:div.flex-row.summa-rivi
          [:span "Tavoitehinnan muutokset"]
          [:span (str (when (> tavoitehinnan-muutokset-yhteenveto-24 0) "+")
                   (fmt/euro-opt false tavoitehinnan-muutokset-yhteenveto-24))]]

         (when nayta-arvonvahennykset?
           [:div.flex-row.summa-rivi
            [:span "• Arvonvähennysten tavoitehintamuutokset"]
            [:span (fmt/euro-opt false thv-arvonvahennykset-yht)]])])


      [:div.flex-row.summa-rivi
       [:span "Hoitovuoden lopun indeksikorjaus"]
       [:span (fmt/euro-opt false hoitokauden_lopun_indeksikorjaus)]]

      [:hr]

      [:div.flex-row.summa-rivi
       [:span.laskenta-rivi-lukema "Hoitovuoden lopun tavoitehinta"]
       [:span.laskenta-rivi-lukema (fmt/euro-opt false hoitovuoden-lopun-tavoitehinta)]]

      [:div.flex-row.summa-rivi
       [:span.laskenta-rivi-lukema "Hoitovuoden lopun kattohinta"]
       [:span.laskenta-rivi-lukema (fmt/euro-opt false hoitovuoden-lopun-kattohinta)]]]]))


(defn osio-toteutuneet-kustannukset
  [{:keys [paatokset hoitokauden-alkuvuosi urakan-parametrit]}
   {:keys [yhteenvedon-tiedot thv-arvonvahennykset-yht
           hoitovuoden-lopun-tavoitehinta hoitovuoden-lopun-kattohinta]}]
  (let [urakan-loppuvuosi (some-> @nav/valittu-urakka :loppupvm pvm/vuosi)
        viimeinen-hoitovuosi? (= hoitokauden-alkuvuosi (dec urakan-loppuvuosi))
        ;; Toteutuneet kustannukset
        ;; Välikatselmuksessa käytetyt Hankintakustannukset ovat eri asia kuin Kustannusten Seurannan Hankintakustannukset/Suunnitellut Hankinnat.
        ;; Välikatselmuksessa Hankintakustannuksiin lisätään toteutuneet Rahavaraukset.
        muutokset-toteutunut (or (get-in yhteenvedon-tiedot [:kustannukset :muutokset-toteutunut]) 0)

        ;; Irrotetaan siirron summa, jotta se voidaan kommunikoida käyttäjälle
        siirrot-edelliselta-vuodelta (or (get-in yhteenvedon-tiedot [:kustannukset :siirto :siirto-toteutunut]) 0)
        hankintakustannukset (or
                               (+ (get-in yhteenvedon-tiedot [:kustannukset :hankintakustannukset-toteutunut])
                                 (get-in yhteenvedon-tiedot [:kustannukset :rahavaraukset-toteutunut]))
                               0)
        erillishankinnat (or (get-in yhteenvedon-tiedot [:kustannukset :erillishankinnat-toteutunut]) 0)
        johto-ja-hallintokorvaus (or (get-in yhteenvedon-tiedot [:kustannukset :johto-ja-hallintokorvaus-toteutunut]) 0)
        ;; Muutosten jjh-muutos tyyppiset kulut eivät kuulu kustannusten seurannassa 
        ;; johto-ja-hallintokorvauksiin ja sen vuoksi ne eivät ole tässä mukana.
        ;; Välikatselmuksen yhteenvedossa niille ei kuitenkaan ole muuta paikkaa, 
        ;; niin ne yhdistetään tässä johto-ja-hallintokorvauksiin
        muutokset (get-in yhteenvedon-tiedot [:kustannukset :muutokset])
        jjh-muutokset (or (:toimenpide-toteutunut-summa (first (filter #(= (:toimenpide %) "Johto- ja hallintokorvauksen muutokset") muutokset))) 0)
        johto-ja-hallintokorvaus (+ johto-ja-hallintokorvaus jjh-muutokset)
        hoidonjohtopalkkio (or (get-in yhteenvedon-tiedot [:kustannukset :hoidonjohdonpalkkio-toteutunut]) 0)
        muut-kulut (or (get-in yhteenvedon-tiedot [:kustannukset :muukulu-tavoitehintainen-toteutunut]) 0)

        toteuma-yht (or (get-in yhteenvedon-tiedot [:kustannukset-yhteensa :yht-toteutunut-summa]) 0)

        ;; Alitukset ja ylitykset
        tavoitehinnan-ylityspaatos (valikatselmus-tiedot/ota-paatos paatokset :tavoitehinnan-ylitys)
        tavoitehinnan-alituspaatos (valikatselmus-tiedot/ota-paatos paatokset :tavoitehinnan-alitus)

        ;; Jos validoinnit on käytössä ja hoitovuosi on kesken, niin päätöksiä ei anneta frontille.
        ;; Lasketaan siis tavoitehinnan ylitys ja alitus olemassa olevista luvuista.
        tavoitehinnan-ylitys (cond
                               ;; Ei ole päätöstä, mutta toteuma on suurempi kuin tavoitehinta ja pienempi kuin kattohinta
                               (and (not (:id tavoitehinnan-ylityspaatos)) (> toteuma-yht hoitovuoden-lopun-tavoitehinta) (<= toteuma-yht hoitovuoden-lopun-kattohinta))
                               (- toteuma-yht hoitovuoden-lopun-tavoitehinta)

                               ;; Ei ole päätöstä ja toteuma on suurempi kuin kattohointa
                               (and (not (:id tavoitehinnan-ylityspaatos)) (> toteuma-yht hoitovuoden-lopun-kattohinta))
                               (- hoitovuoden-lopun-kattohinta hoitovuoden-lopun-tavoitehinta)

                               ;; Jos päätös on, niin käytetään sitä
                               (:id tavoitehinnan-ylityspaatos)
                               (luvut/arvo-paatoksesta tavoitehinnan-ylityspaatos :ylityksen_maara)
                               ;;Toivotaan, että tänne ei mennä koskaan.
                               :else 0)

        tavoitehinnan-alitus (if (and (not tavoitehinnan-alituspaatos) (< toteuma-yht hoitovuoden-lopun-tavoitehinta))
                               (- hoitovuoden-lopun-tavoitehinta toteuma-yht)
                               (or (:alituksen_maara tavoitehinnan-alituspaatos) 0))

        tavoitepalkkio (or (:tavoitepalkkio tavoitehinnan-alituspaatos) 0)
        tavoitehinnan-alennus-siirto (or (:siirron_maara tavoitehinnan-alituspaatos) 0)
        kattohinnan-ylityspaatos (valikatselmus-tiedot/ota-paatos paatokset :kattohinnan-ylitys)

        kattohinnan-ylitys (if (and (not (:id kattohinnan-ylityspaatos)) (> toteuma-yht hoitovuoden-lopun-kattohinta))
                             (- toteuma-yht hoitovuoden-lopun-kattohinta)
                             (luvut/arvo-paatoksesta kattohinnan-ylityspaatos :ylityksen_maara))
        kattohinnan-ylitys-siirto (:siirrettava_maara kattohinnan-ylityspaatos)

        tavoitehinnan-ylitys? (or
                                (:id tavoitehinnan-ylityspaatos)
                                (and
                                  (not (nil? tavoitehinnan-ylitys))
                                  (nil? (:id tavoitehinnan-ylityspaatos))
                                  (not= 0 tavoitehinnan-ylitys)))
        tavoitehinnan-alitus? (or
                                tavoitehinnan-alituspaatos
                                (and
                                  (not tavoitehinnan-alituspaatos)
                                  (not=
                                    ;; 2 desimaaliin pyöristettynä jos summa on sama
                                    (fmt/pyorista-desimaaliin toteuma-yht 2)
                                    (fmt/pyorista-desimaaliin hoitovuoden-lopun-tavoitehinta 2))
                                  (not= 0 tavoitehinnan-alitus)))

        kattohinnan-ylitys? (> kattohinnan-ylitys 0)
        ympyra-class (if (or tavoitehinnan-ylitys? kattohinnan-ylitys?) "punainen" "vihrea")
        ;; Täällä näytetään arvonvähennykset, jos ne kuuluvat tavoitehintaan
        nayta-arvonvahennykset? (sanktiot-domain/arvonvahennykset-vaikuttaa-tavoitehintaan? @nav/valittu-urakka @tiedot-urakka/valittu-hoitokausi)]


    [:div.valikatselmus-yhteenveto.osio {:aria-live "polite"}
     [:h3 "Tavoitehintaan kuuluvat toteutuneet kustannukset"]

     [:div.flex-row.summa-rivi-ylin
      [:span "Hankintakustannukset"]
      [:span (fmt/euro-opt false hankintakustannukset)]]

     (when (not= siirrot-edelliselta-vuodelta 0)
       [:div.flex-row.summa-rivi
        [:span.sisennys "• Siirto edelliseltä vuodelta"]
        [:span (fmt/euro-opt false siirrot-edelliselta-vuodelta)]])

     [:div.flex-row.summa-rivi
      [:span "Erillishankinnat"]
      [:span (fmt/euro-opt false erillishankinnat)]]

     [:div.flex-row.summa-rivi
      [:span "Johto- ja hallintokorvaus"]
      [:span (fmt/euro-opt false johto-ja-hallintokorvaus)]]

     [:div.flex-row.summa-rivi
      [:span "Hoidonjohtopalkkio"]
      [:span (fmt/euro-opt false hoidonjohtopalkkio)]]

     (when (:muutosten_hallinta urakan-parametrit)
       [:div.flex-row.summa-rivi-ylin
        [:span "Muutostyöt (erillisrahoitetut)"]
        [:span (fmt/euro-opt false muutokset-toteutunut)]])

     (when nayta-arvonvahennykset?
       [:div.flex-row.summa-rivi
        [:span "Arvonvähennykset"]
        [:span (fmt/euro-opt false thv-arvonvahennykset-yht)]])

     (when (> muut-kulut 0)
       [:div.flex-row.summa-rivi
        [:span "Muut kulut"]
        [:span (fmt/euro-opt false muut-kulut)]])

     [:hr]

     [:div.flex-row.summa-rivi-ylin
      [:span.laskenta-rivi-lukema "Toteutuma yhteensä"]
      [:span.laskenta-rivi-lukema (fmt/euro-opt false toteuma-yht)]]


     ;; ----------------------------------------------------
     ;; Tavoitehinnan ylitys
     [:div {:class (when (or tavoitehinnan-ylitys? tavoitehinnan-alitus?) (str "toteutuneet-kustannukset " ympyra-class))}
      ;; Ei näytetä tavoitehinnan ylitystä, mikäli ei ole ylitystä
      (when tavoitehinnan-ylitys?
        [:<>
         [:div.flex-row.summa-rivi
          [:h3 {:class (when (> tavoitehinnan-ylitys 0)
                         "negatiivinen-numero")} "Tavoitehinnan ylitys"]

          [:h3.pilleri {:class (when (> tavoitehinnan-ylitys 0)
                                 "negatiivinen-numero")} (fmt/euro-opt false tavoitehinnan-ylitys)]]

         [:div.flex-row.summa-rivi
          [:span.sisennys (str "• Urakoitsija maksaa (" (:urakoitsijan_prosentti tavoitehinnan-ylityspaatos) "%)")]
          [:span (fmt/euro-opt false (:urakoitsija_maksaa tavoitehinnan-ylityspaatos))]]

         [:div.flex-row.summa-rivi
          [:span.sisennys (str "• Tilaaja maksaa (" (:tilaajan_prosentti tavoitehinnan-ylityspaatos) "%)")]
          [:span (fmt/euro-opt false (:tilaaja_maksaa tavoitehinnan-ylityspaatos))]]])


      ;; ----------------------------------------------------
      ;; Tavoitehinnan alitus 
      (when tavoitehinnan-alitus?
        [:<>
         [:div.flex-row.summa-rivi
          [:h3 {:class (when (< 0 tavoitehinnan-alitus)
                         "positiivinen-numero")} "Tavoitehinnan alitus"]

          [:h3 {:class (when (< 0 tavoitehinnan-alitus)
                         "positiivinen-numero summa")} (fmt/euro-opt false tavoitehinnan-alitus)]]

         [:div.flex-row.summa-rivi
          [:span.sisennys "• Tavoitepalkkio"]
          [:span (fmt/euro-opt false tavoitepalkkio)]]

         [:div.flex-row.summa-rivi
          [:span.sisennys "• Siirto seuraavan vuoden hankintakustannuksiin"]
          [:span (fmt/euro-opt false tavoitehinnan-alennus-siirto)]]])]


     ;; ----------------------------------------------------
     ;; Kattohinnan ylitys
     (when kattohinnan-ylitys?
       ;; Näille erillinen border himmeli
       [:div {:class (str "toteutuneet-kustannukset " ympyra-class)}

        [:div.flex-row.summa-rivi
         [:h3 {:class (when (and kattohinnan-ylitys (> kattohinnan-ylitys 0))
                        "negatiivinen-numero")} "Kattohinnan ylitys"]

         [:h3.pilleri {:class (when (and kattohinnan-ylitys (> kattohinnan-ylitys 0))
                                "negatiivinen-numero summa")} (fmt/euro-opt false kattohinnan-ylitys)]]

        [:div.flex-row.summa-rivi
         [:span.sisennys "• Urakoitsija maksaa"]
         [:span (fmt/euro-opt false (:urakoitsija_maksaa kattohinnan-ylityspaatos))]]

        ;; Ei tarvitse näyttää siirtoja viimeisenä hoitovuonna
        (when-not viimeinen-hoitovuosi?
          [:div.flex-row.summa-rivi
           [:span.sisennys "• Siirto seuraavan vuoden hankintakustannuksiin"]
           [:span (fmt/euro-opt false kattohinnan-ylitys-siirto)]])])]))


(defn yhteenvetolaatikko [_e! app]
  (let [luvut (luvut/yhteenveto-luvut app)]
    [:div.valikatselmus-yhteenveto-wrapper
     (osio-lopun-tavoite-ja-katto app luvut)
     (osio-toteutuneet-kustannukset app luvut)
     (bonukset/osio-bonukset app luvut)
     (bonukset/osio-sanktiot app luvut)
     (bonukset/osio-hoidonjohtopalkkio app luvut)]))
