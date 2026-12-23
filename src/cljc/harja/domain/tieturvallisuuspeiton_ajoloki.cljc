(ns harja.domain.tieturvallisuuspeiton-ajoloki
  "Tieturvallisuuspeiton ajolokin luettujen ja muunnettujen tietojen muodot."
  (:require [clojure.spec.alpha :as s]
            [harja.domain.ajastukset :as ajastukset]
            [harja.domain.tieturvallisuuspeitto :as peitto]))

(s/def ::urakka-id ::peitto/urakka-id)
(s/def ::kasitellyt-jaksot nat-int?)
(s/def ::jaljella-olevat-jaksot (s/nilable nat-int?))
(s/def ::tarkastuksia nat-int?)
(s/def ::kesto-ms nat-int?)
(s/def ::jakso-alku string?)
(s/def ::jakso-loppu string?)
(s/def ::viimeisin-jakso
  (s/nilable
    (s/and
      (s/keys :req-un [::urakka-id ::jakso-alku ::jakso-loppu ::kesto-ms])
      #(string? (:tila %)))))
(s/def ::viimeisin-virhe (s/nilable map?))
(s/def ::mittaus
  (s/nilable
    (s/keys :req-un [::kasitellyt-jaksot ::jaljella-olevat-jaksot
                     ::tarkastuksia ::kesto-ms ::viimeisin-jakso
                     ::viimeisin-virhe])))
;; Vanhoissa lokiriveissä hyväksytään myös nykyistä käynnistyksen alarajaa lyhyempi kesto.
(s/def ::maksimikesto-sekunteina pos-int?)

(defn- ajolokin-rajaus-validoitu? [rivi]
  (and (contains? rivi :urakka-id)
    (contains? rivi :evk-id)
    (contains? rivi :hoitokauden-alkuvuosi)
    (or (nil? (:urakka-id rivi)) (s/valid? ::peitto/urakka-id (:urakka-id rivi)))
    (or (nil? (:evk-id rivi)) (s/valid? ::peitto/evk-id (:evk-id rivi)))
    (or (nil? (:hoitokauden-alkuvuosi rivi))
      (s/valid? ::peitto/hoitokauden-alkuvuosi (:hoitokauden-alkuvuosi rivi)))))

(s/def ::yritysrivi
  (s/and
    (s/keys :req-un [::ajastukset/onnistunut ::ajastukset/kaynnistetty
                     ::ajastukset/valmistunut ::ajastukset/kasitelty-maara
                     ::ajastukset/virheviesti])
    ajolokin-rajaus-validoitu?))
(s/def ::onnistumisrivi
  (s/and
    (s/keys :req-un [::ajastukset/kaynnistetty ::ajastukset/valmistunut
                     ::ajastukset/kasitelty-maara])
    ajolokin-rajaus-validoitu?))
(s/def ::historiatayton-lokirivi
  (s/keys :req-un [::ajastukset/id ::ajastukset/tila ::ajastukset/kaynnistetty
                   ::ajastukset/valmistunut ::ajastukset/kasitelty-maara
                   ::maksimikesto-sekunteina ::ajastukset/onnistunut
                   ::ajastukset/rajaus ::ajastukset/virhe-tiedot ::mittaus]))

;; Ajohistoria on tiivis rivi per ajo, jotta urakka kerrallaan ajettaessa nähdään mitä on ajettu.
(s/def ::urakka-nimi (s/nilable string?))
(s/def ::evk-nimi (s/nilable string?))
(s/def ::hoitokauden-alkuvuosi (s/nilable ::peitto/hoitokauden-alkuvuosi))
(s/def ::ajohistoriarivi
  (s/keys :req-un [::ajastukset/id ::ajastukset/tila ::ajastukset/kaynnistetty
                   ::ajastukset/valmistunut ::ajastukset/kasitelty-maara
                   ::ajastukset/onnistunut ::ajastukset/rajaus ::mittaus
                   ::urakka-nimi ::evk-nimi ::hoitokauden-alkuvuosi]))
