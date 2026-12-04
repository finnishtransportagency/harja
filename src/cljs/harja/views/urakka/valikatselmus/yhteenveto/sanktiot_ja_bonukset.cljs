(ns harja.views.urakka.valikatselmus.yhteenveto.sanktiot-ja-bonukset
  (:require [harja.fmt :as fmt]
            [harja.ui.patternfly :as pf]
            [harja.domain.laadunseuranta.sanktio :as sanktiot-domain]
            [harja.tiedot.navigaatio :as nav]
            [harja.tiedot.urakka :as tiedot-urakka]
            [harja.views.urakka.valikatselmus.yhteenveto.luvut :as luvut]
            [harja.tiedot.urakka.valikatselmus.valikatselmus-tiedot :as valikatselmus-tiedot]))


(defn osio-bonukset [{:keys [paatokset]}
                     {:keys [yhteenvedon-tiedot]}]
  (let [lupauspaatos (valikatselmus-tiedot/ota-paatos paatokset :lupaukset)
        lupausbonus (or (luvut/arvo-paatoksesta lupauspaatos :lupausbonus) 0)

        asiakastyytyvaisyysbonus (apply + (map (fn [bonus]
                                                 (if (= (:tyyppi bonus) "asiakastyytyvaisyysbonus")
                                                   (:rahasumma bonus)
                                                   0))
                                            (:bonukset yhteenvedon-tiedot)))

        muut-bonukset (apply + (map (fn [bonus]
                                      (if (not (contains? #{"asiakastyytyvaisyysbonus" "lupausbonus"} (:tyyppi bonus)))
                                        (:rahasumma bonus)
                                        0))
                                 (:bonukset yhteenvedon-tiedot)))]

    [pf/kortti {:component "section" :aria-live "polite"}
     [pf/kortin-otsake
      [pf/kortin-nimi
       [pf/otsikko {:headingLevel "h3" :size "lg"} "Bonukset"]]]
     [pf/kortin-sisalto
      [pf/tietorivi "Lupausbonus" (fmt/euro-opt false lupausbonus)]

      [pf/tietorivi "Bonus tienkäyttäjien hyvästä palvelusta ja urakoitsijan innovatiivisuudesta"
       (fmt/euro-opt false asiakastyytyvaisyysbonus)]

      [pf/tietorivi "Muut bonukset" (fmt/euro-opt false muut-bonukset)]]]))


(defn osio-sanktiot [{:keys [paatokset urakan-parametrit hoitokauden-alkuvuosi]}
                     {:keys [yhteenvedon-tiedot]}]
  (let [lupauspaatos (valikatselmus-tiedot/ota-paatos paatokset :lupaukset)
        lupaussanktio (if (luvut/arvo-paatoksesta lupauspaatos :lupaussanktio)
                        ;; Päätökseen ei tallenneta sanktiota negatiivisena, kuten sanktio tauluun.
                        (* -1 (luvut/arvo-paatoksesta lupauspaatos :lupaussanktio)) 0)

        ;; Tulee omalle rivillensä
        laskutusrajan-ylitys-sanktiot (apply + (map (fn [sanktio]
                                                      (if (= "laskutus_yli_laskutusrajan" (:sakkoryhma sanktio))
                                                        (+ (:maara sanktio) (:indeksikorjaus sanktio))
                                                        0))
                                                 (:sanktiot yhteenvedon-tiedot)))

        ;; Niputa muut sanktiot, poissulje laskutusraja, lupaus ja arvovähennykset
        muut-sanktiot (apply + (map (fn [sanktio]
                                      (if (not (contains? #{"lupaussanktio"
                                                            "arvonvahennyssanktio"
                                                            "laskutus_yli_laskutusrajan"}
                                                 (:sakkoryhma sanktio)))
                                        (+ (:maara sanktio) (:indeksikorjaus sanktio))
                                        0))
                                 (:sanktiot yhteenvedon-tiedot)))
        ;; Nämä arvonvähennykset eivät vaikuta tavoitehintaan.
        arvonvahennykset-yht (apply + (map (fn [sanktio]
                                             (if (= "arvonvahennyssanktio" (:sakkoryhma sanktio))
                                               (+ (:maara sanktio) (:indeksikorjaus sanktio))
                                               0))
                                        (:sanktiot yhteenvedon-tiedot)))

        ;; Jos arvonvähennykset vaikuttaa tavoitehintaan, niin niitä ei näytetä enää tässä.
        nayta-arvonvahennykset? (not (sanktiot-domain/arvonvahennykset-vaikuttaa-tavoitehintaan? @nav/valittu-urakka @tiedot-urakka/valittu-hoitokausi))]

    [pf/kortti {:component "section" :aria-live "polite"}
     [pf/kortin-otsake
      [pf/kortin-nimi
       [pf/otsikko {:headingLevel "h3" :size "lg"} "Sanktiot"]]]
     [pf/kortin-sisalto
      [pf/tietorivi "Lupaussanktio" (fmt/euro-opt false lupaussanktio)]

      ;; Laskutusraja sanktiot ovat vain uudemmille urakoille
      (when (true? (:laskutusraja_kaytossa urakan-parametrit))
        [pf/tietorivi "Laskutus yli laskutusrajan -sanktiot" (fmt/euro-opt false laskutusrajan-ylitys-sanktiot)])

      [pf/tietorivi "Muut sanktiot" (fmt/euro-opt false muut-sanktiot)]

      ;; Vanhemmat urakat, arvovähennykset tulee tänne
      ;; 26 eteenpäin näkyy taas ylemmässä yhteenvedossa
      (when nayta-arvonvahennykset?
        [pf/tietorivi "Arvonvähennykset" (fmt/euro-opt false arvonvahennykset-yht)])]]))


(defn osio-hoidonjohtopalkkio [{:keys [paatokset]} _luvut]
  (let [hoidonjohtopalkkiopaatos (valikatselmus-tiedot/ota-paatos paatokset :hoidonjohtopalkkion-muutos)
        hoidonjohtopalkkion-muutos (or (luvut/arvo-paatoksesta hoidonjohtopalkkiopaatos :hoidonjohtopalkkio_muutos) 0)]

    [pf/kortti {:component "section" :aria-live "polite"}
     [pf/kortin-otsake
      [pf/kortin-nimi
       [pf/otsikko {:headingLevel "h3" :size "lg"} "Hoidonjohtopalkkion muutos"]]]
     [pf/kortin-sisalto
      ;; Jos hoidonjohtopalkkio on positiivinen, niin se on urakoitsijan saatavia.
      ;; Jos hoitovuoden lopun tavoitehinta ilman indeksitarkastuksia on enemmmän kuin 5% suurempi kuin tarjouksen tavoitehinta
      ;; niin hoidonjohtopalkkiota muutetaan. Jos se ei ole muuttunut yli 5%, niin muutos on nolla ja silloin näytetään nollaa.
      [pf/tietorivi "Hoidonjohtopalkkion muutos" (fmt/euro-opt false (or hoidonjohtopalkkion-muutos 0))]]]))
