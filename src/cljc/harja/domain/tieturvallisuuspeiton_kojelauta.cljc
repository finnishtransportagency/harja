(ns harja.domain.tieturvallisuuspeiton-kojelauta
  "Kojelaudan tieturvallisuuspeiton kysely- ja vastausmuodot."
  (:require [clojure.spec.alpha :as s]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]
            [harja.geo :as geo]))

(s/def ::pituus (s/nilable number?))
(s/def ::prosentti (s/nilable number?))
(s/def ::ei-negatiivinen-pituus ::peitto-domain/pituus)
(s/def ::urakka-id pos-int?)
(s/def ::evk-id pos-int?)
(s/def ::urakka-nimi string?)
(s/def ::evk-nimi string?)
(s/def ::jakso-alku inst?)
(s/def ::jakso-loppu inst?)
(s/def ::vaadittu-pituus ::pituus)
(s/def ::tarkka-pituus ::pituus)
(s/def ::toleroitu-pituus ::pituus)
(s/def ::tarkka-prosentti ::prosentti)
(s/def ::toleroitu-prosentti ::prosentti)
(s/def ::pois-suljettu-tarkka-pituus ::pituus)
(s/def ::pois-suljettu-toleroitu-pituus ::pituus)
(s/def ::tarkastuksia nat-int?)
(s/def ::api-tarkastuksia nat-int?)
(s/def ::ui-tarkastuksia nat-int?)
(s/def ::puutteellisia-tarkastuksia nat-int?)
(s/def ::laskennan-tila ::peitto-domain/laskennan_tila)
(s/def ::laskentaversio pos-int?)
(s/def ::verkko-luotu (s/nilable inst?))
(s/def ::edellinen-verkko-luotu (s/nilable inst?))
(s/def ::laskettu inst?)
(s/def ::peittokartta-tunniste
  #{:vaadittu-verkko :tarkastusreitit :tarkka-peitto
    :toleroitu-peitto :vain-toleranssipeitto :kattamaton-verkko
    :pois-suljettu-verkko})
(s/def ::peittokartta-geometria (s/nilable ::geo/geometria))
(s/def ::tunniste ::peittokartta-tunniste)
(s/def ::geometria ::peittokartta-geometria)
(s/def ::lahde string?)
(s/def ::srid #(= 3067 %))
(s/def ::peittokarttataso
  (s/keys :req-un [::tunniste ::geometria
                   ::pituus ::lahde ::srid]))
(s/def ::peittokarttatasot (s/every ::peittokarttataso :min-count 7 :max-count 7))
(s/def ::tasot ::peittokarttatasot)
(s/def ::peittokartta-haku
  (s/keys :req-un [::urakka-id ::jakso-alku]))
(s/def ::tarkka-pois-suljettu-pituus ::ei-negatiivinen-pituus)
(s/def ::toleroitu-pois-suljettu-pituus ::ei-negatiivinen-pituus)
(s/def ::peittokartta-jakso-rivi
  (s/keys :req-un [::urakka-id ::urakka-nimi ::evk-id ::evk-nimi
                   ::jakso-alku ::jakso-loppu ::vaadittu-pituus
                   ::tarkka-pituus ::toleroitu-pituus
                   ::tarkka-pois-suljettu-pituus
                   ::toleroitu-pois-suljettu-pituus
                   ::tarkastuksia ::api-tarkastuksia ::ui-tarkastuksia
                   ::puutteellisia-tarkastuksia ::laskennan-tila
                   ::laskentaversio ::verkko-luotu ::laskettu]))
(s/def ::vaadittu_pituus ::ei-negatiivinen-pituus)
(s/def ::tarkka_pituus ::ei-negatiivinen-pituus)
(s/def ::toleroitu_pituus ::ei-negatiivinen-pituus)
(s/def ::tarkka_pois_suljettu_pituus ::ei-negatiivinen-pituus)
(s/def ::toleroitu_pois_suljettu_pituus ::ei-negatiivinen-pituus)
(s/def ::tarkastusreitit_pituus ::ei-negatiivinen-pituus)
(s/def ::kattamaton_verkko_pituus ::ei-negatiivinen-pituus)
(s/def ::vain_toleranssipeitto_pituus ::ei-negatiivinen-pituus)
(s/def ::pois_suljettu_verkko_pituus ::ei-negatiivinen-pituus)
(s/def ::api_tarkastuksia nat-int?)
(s/def ::ui_tarkastuksia nat-int?)
(s/def ::puutteellisia_tarkastuksia nat-int?)
(s/def ::laskennan_tila ::laskennan-tila)
(s/def ::tarkastusten_aikasumma ::peitto-domain/tarkastusten_aikasumma)
(s/def ::verkko_luotu (s/nilable inst?))
(s/def ::geometrioiden_srid ::srid)
(s/def ::peittokartta-laskenta
  (s/keys :req-un [::vaadittu_pituus ::tarkka_pituus ::toleroitu_pituus
                   ::tarkka_pois_suljettu_pituus
                   ::toleroitu_pois_suljettu_pituus
                   ::tarkastuksia ::api_tarkastuksia ::ui_tarkastuksia
                   ::puutteellisia_tarkastuksia ::laskennan_tila
                   ::tarkastusreitit_pituus ::vain_toleranssipeitto_pituus
                   ::kattamaton_verkko_pituus
                   ::pois_suljettu_verkko_pituus ::geometrioiden_srid
                   ::tarkastusten_aikasumma ::verkko_luotu]))
(s/def ::erittelyrivi
  (s/keys :req-un [::urakka-id ::evk-id ::urakka-nimi ::evk-nimi
                   ::jakso-alku ::jakso-loppu ::vaadittu-pituus
                   ::tarkka-pituus ::toleroitu-pituus ::tarkka-prosentti
                   ::toleroitu-prosentti ::pois-suljettu-tarkka-pituus
                   ::pois-suljettu-toleroitu-pituus ::tarkastuksia
                   ::api-tarkastuksia ::ui-tarkastuksia
                   ::puutteellisia-tarkastuksia ::laskennan-tila
                   ::laskentaversio ::laskettu]
    :opt-un [::verkko-luotu ::edellinen-verkko-luotu]))
(s/def ::peittokartta-kooste
  (s/keys :req-un [::vaadittu-pituus ::tarkka-pituus ::toleroitu-pituus
                   ::tarkka-prosentti ::toleroitu-prosentti
                   ::tarkka-pois-suljettu-pituus ::toleroitu-pois-suljettu-pituus
                   ::tarkastuksia ::api-tarkastuksia ::ui-tarkastuksia
                   ::puutteellisia-tarkastuksia ::laskennan-tila
                   ::verkko-luotu]
    :opt-un [::laskettu]))
(s/def ::urakka (s/keys :req-un [::urakka-id ::urakka-nimi ::evk-id ::evk-nimi]))
(s/def ::jakso (s/keys :req-un [::jakso-alku ::jakso-loppu]))
(s/def ::tallennettu ::peittokartta-kooste)
(s/def ::uudelleen-laskettu ::peittokartta-kooste)
(s/def ::poikkeaa? boolean?)
(s/def ::peittokartta-vastaus
  (s/keys :req-un [::urakka ::jakso ::laskentaversio
                   ::tallennettu ::uudelleen-laskettu ::tasot ::srid ::poikkeaa?]))
