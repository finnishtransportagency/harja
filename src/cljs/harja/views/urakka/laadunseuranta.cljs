(ns harja.views.urakka.laadunseuranta
  (:require [tuck.core :as tuck]
            [harja.ui.bootstrap :as bs]

            [harja.tiedot.navigaatio :as nav]
            [harja.tiedot.urakka.laadunseuranta :as urakka-laadunseuranta]
            [harja.views.urakka.laadunseuranta.tarkastukset :as tarkastukset]
            [harja.views.urakka.laadunseuranta.laatupoikkeamat :as laatupoikkeamat]
            [harja.views.urakka.laadunseuranta.sanktiot-ja-bonukset-nakyma :as sanktiot-ja-bonukset-nakyma]
            [harja.views.kanavat.urakka.laadunseuranta.hairiotilanteet :as hairiotilanteet]
            [harja.views.urakka.laadunseuranta.talvihoitoreitit-nakyma :as talvihoitoreitit]
            [harja.ui.komponentti :as komp]
            [harja.domain.oikeudet :as oikeudet]
            [harja.views.urakka.laadunseuranta.siltatarkastukset :as siltatarkastukset]
            [harja.tiedot.urakka :as tiedot-urakka]
            [harja.tiedot.urakka.urakka :as tila]
            [harja.tiedot.istunto :as istunto]
            [harja.domain.urakka :as urakka]))

(defn valilehti-mahdollinen? [valilehti {:keys [tyyppi id] :as urakka}]
  (case valilehti
    :hairiotilanteet (and (istunto/ominaisuus-kaytossa? :vesivayla)
                       (urakka/kanavaurakka? urakka)
                       (oikeudet/urakat-laadunseuranta-hairiotilanteet))

    :tarkastukset (and
                    (not (urakka/vhu-urakka? tyyppi))
                    (or (and (oikeudet/urakat-laadunseuranta-tarkastukset id)
                             (not (urakka/vesivaylaurakka? urakka)))
                        (and
                          (istunto/ominaisuus-kaytossa? :vesivayla)
                          (urakka/vesivaylaurakka? urakka)
                          (oikeudet/urakat-laadunseuranta-tarkastukset id))))
    :laatupoikkeamat (and
                       (not (urakka/vhu-urakka? tyyppi))
                       (or (and (oikeudet/urakat-laadunseuranta-laatupoikkeamat id)
                                (not (urakka/vesivaylaurakka? urakka)))
                           (and
                             (istunto/ominaisuus-kaytossa? :vesivayla)
                             (urakka/vesivaylaurakka? urakka)
                             (oikeudet/urakat-laadunseuranta-laatupoikkeamat id))))
    :sanktiot (or (and
                    ;; Tiemerkinnöillä oma sanktiot ja bonukset kirjaus
                    (not (= :tiemerkinta tyyppi))
                    (not (urakka/vesivaylaurakka? urakka))
                    (oikeudet/urakat-laadunseuranta-sanktiot id))
                (and
                  (istunto/ominaisuus-kaytossa? :vesivayla)
                  (urakka/vesivaylaurakka? urakka)
                  (oikeudet/urakat-laadunseuranta-sanktiot id)))
    :siltatarkastukset (and (or (= :hoito tyyppi) (= :teiden-hoito tyyppi))
                         (oikeudet/urakat-laadunseuranta-siltatarkastukset id))
    :talvihoitoreititys (and
                          (= :teiden-hoito tyyppi)
                          (oikeudet/urakat-laadunseuranta-talvihoitoreititys id))))

(defn laadunseuranta [_ur]
  (komp/luo
    (komp/lippu urakka-laadunseuranta/laadunseurannassa?)
    (fn [ur]
      [bs/tabs
       {:style :tabs :classes "tabs-taso2"
        :active (nav/valittu-valilehti-atom :laadunseuranta)}

       "Tarkastukset" :tarkastukset
       (when (valilehti-mahdollinen? :tarkastukset ur)
         [tarkastukset/tarkastukset])

       "Laatupoikkeamat" :laatupoikkeamat
       (when (valilehti-mahdollinen? :laatupoikkeamat ur)
         [tuck/tuck tila/laatupoikkeamat laatupoikkeamat/laatupoikkeamat])

       (if @tiedot-urakka/yllapitourakka? "Sakot ja bonukset" "Sanktiot ja bonukset") :sanktiot
       (when (valilehti-mahdollinen? :sanktiot ur)
         [tuck/tuck tila/sanktiot-ja-bonukset sanktiot-ja-bonukset-nakyma/sanktiot-ja-bonukset])

       "Siltatarkastukset" :siltatarkastukset
       (when (valilehti-mahdollinen? :siltatarkastukset ur)
         ^{:key "siltatarkastukset"}
         [siltatarkastukset/siltatarkastukset])

       "Häiriötilanteet"
       :hairiotilanteet
       (when (valilehti-mahdollinen? :hairiotilanteet ur)
         [hairiotilanteet/hairiotilanteet])

       "Talvihoitoreititys" :talvihoitoreititys
       (when (valilehti-mahdollinen? :talvihoitoreititys ur)
         [talvihoitoreitit/talvihoitoreitit-nakyma])])))
