(ns harja.domain.tieturvallisuuspeitto
  (:require [clojure.spec.alpha :as s]
            [harja.domain.ajastukset :as ajastukset]))

(def +peittolaskennan-alkuvuosi+ 2023)
(def +peittolaskennan-kayttoonottopaiva+ "2023-10-01")
(def +peittolaskennan-lukon-tunniste+ "tieturvallisuuspeiton_laskenta")
(def +historiatayton-ajotyyppi+ "tieturvallisuuspeiton_historiataytto")

(defn peittopituudet-jarjestyksessa?
  "Tarkistaa muodoltaan validoitujen peittopituuksien keskinäisen järjestyksen."
  [vaadittu tarkka toleroitu]
  (not (or (> tarkka vaadittu)
         (> toleroitu vaadittu)
         (> tarkka toleroitu))))

(s/def ::pituus (s/and number? #(<= 0 %)))
(s/def ::maara nat-int?)
(s/def ::vaadittu_pituus ::pituus)
(s/def ::tarkka_pituus ::pituus)
(s/def ::toleroitu_pituus ::pituus)
(s/def ::tarkka_pois_suljettu_pituus ::pituus)
(s/def ::toleroitu_pois_suljettu_pituus ::pituus)
(s/def ::tarkastuksia ::maara)
(s/def ::api_tarkastuksia ::maara)
(s/def ::ui_tarkastuksia ::maara)
(s/def ::puutteellisia_tarkastuksia ::maara)
(s/def ::laskennan_tila
  #{"valmis" "puutteellinen" "ei-vaadittua-verkkoa" "ei-tarkastuksia"})
(s/def ::tarkastusten_aikasumma (s/and number? (complement neg?)))
(s/def ::verkko_luotu (s/nilable inst?))
(s/def ::urakka-id pos-int?)
(s/def ::evk-id pos-int?)
(s/def ::hoitokauden-alkuvuosi
  (s/and int? #(>= % +peittolaskennan-alkuvuosi+)))
(s/def ::erankoko (s/and pos-int? #(<= % 1000)))
(s/def ::yoajon-alku inst?)
(s/def ::jakso-alku inst?)
(s/def ::jakso-loppu inst?)
(s/def ::kohde #{:kaikki :urakka :elinvoimakeskus})
;; Säilyttää kyselyvalidoinnin HTTP-virheselityksen aiemman spec-nimen.
(s/def ::maksimikesto-sekunteina (s/get-spec ::ajastukset/maksimikesto-sekunteina))
;; Käsinajon rajaus on historiatäyttöä vapaampi: kohde ja aikabudjetti
;; eivät ole pakollisia, mutta eräkoko on sallittu.
(s/def ::ajon-kysely
  (s/keys :opt-un [::urakka-id ::evk-id ::hoitokauden-alkuvuosi ::erankoko]))
(def +oletus-taukokerroin+ 1)
(def +maksimi-taukokerroin+ 5)
;; Tauko jakson jälkeen = kerroin * jakson kesto. Nolla poistaa tauon.
(s/def ::taukokerroin
  (s/and number? #(<= 0 % +maksimi-taukokerroin+)))
(s/def ::laskettavat? boolean?)
(s/def ::ajotietojen-kysely
  (s/nilable (s/keys :opt-un [::laskettavat?])))
(s/def ::urakka-nimi string?)
(s/def ::evk-nimi string?)
(s/def ::tyyppi string?)
(s/def ::kattavuuskysely
  (s/keys :req-un [::tyyppi]
    :opt-un [::urakka-id ::evk-id ::hoitokauden-alkuvuosi]))
(s/def ::rajausrivi
  (s/keys :req-un [::urakka-id ::urakka-nimi ::evk-id ::evk-nimi
                   ::hoitokauden-alkuvuosi]))
(s/def ::ajon-rajaus
  (s/keys :opt-un [::urakka-id ::evk-id ::hoitokauden-alkuvuosi ::erankoko ::yoajon-alku]))
(s/def ::historiatayton-rajaus
  (s/and
    (s/keys :req-un [::kohde ::maksimikesto-sekunteina]
      :opt-un [::urakka-id ::evk-id ::hoitokauden-alkuvuosi ::taukokerroin])
    (fn [{:keys [kohde urakka-id evk-id] :as tiedot}]
      (and (every? #{:kohde :maksimikesto-sekunteina :urakka-id :evk-id
                     :hoitokauden-alkuvuosi :taukokerroin}
             (keys tiedot))
        (case kohde
          :kaikki (and (nil? urakka-id) (nil? evk-id))
          :urakka (and (pos-int? urakka-id) (nil? evk-id))
          :elinvoimakeskus (and (pos-int? evk-id) (nil? urakka-id))
          false)))))
(s/def ::laskentatulos
  (s/keys :req-un [::vaadittu_pituus ::tarkka_pituus ::toleroitu_pituus
                   ::tarkka_pois_suljettu_pituus ::toleroitu_pois_suljettu_pituus
                   ::tarkastuksia ::api_tarkastuksia ::ui_tarkastuksia
                   ::puutteellisia_tarkastuksia ::laskennan_tila ::tarkastusten_aikasumma]
    :opt-un [::verkko_luotu]))
(s/def ::laskettava-jakso
  (s/keys :req-un [::urakka-id ::jakso-alku ::jakso-loppu]))

(defn rajaus-vastaa-laskettavia-jaksoja?
  [rajaukset {:keys [urakka-id evk-id hoitokauden-alkuvuosi]}]
  (or (not (or urakka-id evk-id hoitokauden-alkuvuosi))
    (boolean
      (some
        (fn [rivi]
          (and (or (nil? urakka-id) (= urakka-id (:urakka-id rivi)))
            (or (nil? evk-id) (= evk-id (:evk-id rivi)))
            (or (nil? hoitokauden-alkuvuosi)
              (= hoitokauden-alkuvuosi (:hoitokauden-alkuvuosi rivi)))))
        rajaukset))))
