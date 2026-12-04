(ns harja.views.urakka.valikatselmus.yhteenveto.yhteenveto
  (:require [reagent.core :as r]

            [harja.domain.laadunseuranta.sanktio :as sanktiot-domain]
            [harja.fmt :as fmt]
            [harja.asiakas.kommunikaatio :as k]
            [harja.tiedot.urakka :as tiedot-urakka]
            [harja.transit :as t]
            [harja.pvm :as pvm]

            [harja.ui.ikonit :as ikonit]
            [harja.ui.patternfly :as pf]

            [harja.tiedot.navigaatio :as nav]
            [harja.tiedot.urakka.urakka :as tila]
            [harja.tiedot.urakka.valikatselmus.valikatselmus-tiedot :as valikatselmus-tiedot]

            [harja.views.urakka.valikatselmus.yhteenveto.luvut :as luvut]
            [harja.views.urakka.valikatselmus.yhteenveto.sanktiot-ja-bonukset :as bonukset]))

(defn- tulosotsikko [otsikko summa vari korosta?]
  [:span.pf-v6-l-flex.pf-m-justify-content-space-between.pf-m-align-items-center
   [:span otsikko]
   (if korosta?
     [pf/merkinta {:color vari} summa]
     [:strong summa])])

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
    [pf/pino {:hasGutter true}
     [pf/pinon-osa
      [pf/jousto {:justifyContent {:default "justifyContentSpaceBetween"}
                  :alignItems {:default "alignItemsCenter"}}
       [pf/otsikko {:headingLevel "h2" :size "xl"} "Yhteenveto"]
       [:form {:target "_blank" :method "POST"
               :action (k/pdf-url :raportointi)}
        [:input {:type "hidden" :name "parametrit"
                 :value (t/clj->transit {:nimi :valikatselmusraportti
                                         :konteksti "urakka"
                                         :urakka-id (-> @tila/yleiset :urakka :id)
                                         :parametrit {:alkupvm (pvm/hoitokauden-alkupvm hoitokauden-alkuvuosi)
                                                      :loppupvm (pvm/paivan-lopussa
                                                                  (pvm/hoitokauden-loppupvm
                                                                    (inc hoitokauden-alkuvuosi)))}})}]
        [pf/painike {:variant "secondary"
                     :type "submit"
                     :icon (r/as-element [ikonit/harja-icon-action-download])}
         "Tallenna PDF"]]]]
     [pf/pinon-osa
      [pf/kortti {:component "section" :aria-live "polite"}
       [pf/kortin-otsake
        [pf/kortin-nimi
         [pf/otsikko {:headingLevel "h3" :size "lg"} "Hoitovuoden lopun tavoite- ja kattohinta"]]]

       [pf/kortin-sisalto
        [pf/tietorivi "Hoitovuoden alun indeksikorjattu tavoitehinta"
         (fmt/euro-opt false hoitovuoden-alun-indeksikorjattu-tavoitehinta)]

        (when menneet-pysyvat-muutokset
          [pf/tietorivi "• Edellisten hoitovuosien pysyvien muutosten osuus (indeksikorjattu)"
           (fmt/euro-opt false menneet-pysyvat-muutokset) {:sisennetty? true}])

        (if (:muutosten_hallinta urakan-parametrit)
          ;; ----------------------------------------------------
          ;; Uudemmat urakat
          ;; Pysyvät muutokset ja toteutumiin perustuvat muutokset
          [:<>
           [pf/tietorivi "Tavoitehinnan muutokset" (str (when (> tavoitehinnan-muutokset-yhteenveto-25 0) "+")
                                                     (fmt/euro-opt false tavoitehinnan-muutokset-yhteenveto-25))]

           (when kirjallisesti-sovitut-muutokset
             [pf/tietorivi "• Kirjallisesti sovitut muutokset" (str (when (> kirjallisesti-sovitut-muutokset 0) "+")
                                                                 (fmt/euro-opt false kirjallisesti-sovitut-muutokset)) {:sisennetty? true}])

           [pf/tietorivi "• Toteumiin perustuvat muutokset" (str (when (> toteumiin-perustuvat-muutokset-yht 0) "+")
                                                              (fmt/euro-opt false toteumiin-perustuvat-muutokset-yht)) {:sisennetty? true}]

           ;; MHU 25
           ;; Vanhemmilla urakoilla tämä näkyy sanktiot osiossa
           (when nayta-arvonvahennykset?
             [pf/tietorivi "• Arvonvähennysten tavoitehintamuutokset"
              (fmt/euro-opt false thv-arvonvahennykset-yht) {:sisennetty? true}])]

          ;; ----------------------------------------------------
          ;; Vanhemmat urakat
          ;; Käsin kirjatut tavoitehinnan oikaisut
          [:<>
           [pf/tietorivi "Tavoitehinnan muutokset" (str (when (> tavoitehinnan-muutokset-yhteenveto-24 0) "+")
                                                     (fmt/euro-opt false tavoitehinnan-muutokset-yhteenveto-24))]

           (when nayta-arvonvahennykset?
             [pf/tietorivi "• Arvonvähennysten tavoitehintamuutokset" (fmt/euro-opt false thv-arvonvahennykset-yht)])])

        [pf/tietorivi "Hoitovuoden lopun indeksikorjaus" (fmt/euro-opt false hoitokauden_lopun_indeksikorjaus)]

        [pf/erotin {:className "pf-v6-u-my-md"}]

        [pf/tietorivi "Hoitovuoden lopun tavoitehinta"
         (fmt/euro-opt false hoitovuoden-lopun-tavoitehinta) {:vahva? true}]

        [pf/tietorivi "Hoitovuoden lopun kattohinta"
         (fmt/euro-opt false hoitovuoden-lopun-kattohinta) {:vahva? true}]]]]]))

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
        ;; Täällä näytetään arvonvähennykset, jos ne kuuluvat tavoitehintaan
        nayta-arvonvahennykset? (sanktiot-domain/arvonvahennykset-vaikuttaa-tavoitehintaan? @nav/valittu-urakka @tiedot-urakka/valittu-hoitokausi)]

    [pf/kortti {:component "section" :aria-live "polite"}
     [pf/kortin-otsake
      [pf/kortin-nimi
       [pf/otsikko {:headingLevel "h3" :size "lg"} "Tavoitehintaan kuuluvat toteutuneet kustannukset"]]]
     [pf/kortin-sisalto
      [pf/pino {:hasGutter true}
       [pf/pinon-osa
        [pf/tietorivi "Hankintakustannukset" (fmt/euro-opt false hankintakustannukset)]

        [pf/tietorivi "Erillishankinnat" (fmt/euro-opt false erillishankinnat)]

        [pf/tietorivi "Johto- ja hallintokorvaus" (fmt/euro-opt false johto-ja-hallintokorvaus)]

        [pf/tietorivi "Hoidonjohtopalkkio" (fmt/euro-opt false hoidonjohtopalkkio)]

        (when (:muutosten_hallinta urakan-parametrit)
          [pf/tietorivi "Muutostyöt (erillisrahoitetut)" (fmt/euro-opt false muutokset-toteutunut)])

        (when nayta-arvonvahennykset?
          [pf/tietorivi "Arvonvähennykset" (fmt/euro-opt false thv-arvonvahennykset-yht)])

        (when (> muut-kulut 0)
          [pf/tietorivi "Muut kulut" (fmt/euro-opt false muut-kulut)])

        [pf/erotin {:className "pf-v6-u-my-md"}]

        [pf/tietorivi "Toteutuma yhteensä" (fmt/euro-opt false toteuma-yht) {:vahva? true}]]

       (when tavoitehinnan-ylitys?
         [pf/pinon-osa
          [pf/ilmoitus "danger"
           [tulosotsikko "Tavoitehinnan ylitys" (fmt/euro-opt false tavoitehinnan-ylitys)
            "red" (> tavoitehinnan-ylitys 0)]
           [:<>
            [pf/tietorivi (str "• Urakoitsija maksaa (" (:urakoitsijan_prosentti tavoitehinnan-ylityspaatos) "%)")
             (fmt/euro-opt false (:urakoitsija_maksaa tavoitehinnan-ylityspaatos)) {:sisennetty? true}]
            [pf/tietorivi (str "• Tilaaja maksaa (" (:tilaajan_prosentti tavoitehinnan-ylityspaatos) "%)")
             (fmt/euro-opt false (:tilaaja_maksaa tavoitehinnan-ylityspaatos)) {:sisennetty? true}]]]])

       (when tavoitehinnan-alitus?
         [pf/pinon-osa
          [pf/ilmoitus "success"
           [tulosotsikko "Tavoitehinnan alitus" (fmt/euro-opt false tavoitehinnan-alitus) "green" false]
           [:<>
            [pf/tietorivi "• Tavoitepalkkio" (fmt/euro-opt false tavoitepalkkio) {:sisennetty? true}]
            [pf/tietorivi "• Siirto seuraavan vuoden hankintakustannuksiin"
             (fmt/euro-opt false tavoitehinnan-alennus-siirto) {:sisennetty? true}]]]])

       (when kattohinnan-ylitys?
         [pf/pinon-osa
          [pf/ilmoitus "danger"
           [tulosotsikko "Kattohinnan ylitys" (fmt/euro-opt false kattohinnan-ylitys)
            "red" (and kattohinnan-ylitys (> kattohinnan-ylitys 0))]
           [:<>
            [pf/tietorivi "• Urakoitsija maksaa"
             (fmt/euro-opt false (:urakoitsija_maksaa kattohinnan-ylityspaatos)) {:sisennetty? true}]
            ;; Ei tarvitse näyttää siirtoja viimeisenä hoitovuonna.
            (when-not viimeinen-hoitovuosi?
              [pf/tietorivi "• Siirto seuraavan vuoden hankintakustannuksiin"
               (fmt/euro-opt false kattohinnan-ylitys-siirto) {:sisennetty? true}])]]])]]]))

(defn yhteenvetolaatikko [_e! app]
  (let [luvut (luvut/yhteenveto-luvut app)]
    [pf/pino {:hasGutter true}
     [pf/pinon-osa
      (osio-lopun-tavoite-ja-katto app luvut)]
     [pf/pinon-osa
      (osio-toteutuneet-kustannukset app luvut)]
     [pf/pinon-osa
      (bonukset/osio-bonukset app luvut)]
     [pf/pinon-osa
      (bonukset/osio-sanktiot app luvut)]
     [pf/pinon-osa
      (bonukset/osio-hoidonjohtopalkkio app luvut)]]))
