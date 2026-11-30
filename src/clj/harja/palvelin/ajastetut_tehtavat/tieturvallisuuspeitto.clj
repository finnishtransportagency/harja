(ns harja.palvelin.ajastetut-tehtavat.tieturvallisuuspeitto
  (:require [clojure.spec.alpha :as s]
            [com.stuartsierra.component :as component]
            [harja.kyselyt.kayttajat :as kayttajat-kyselyt]
            [harja.kyselyt.tieturvallisuuspeitto :as q]
            [harja.palvelin.tyokalut.ajastettu-tehtava :as ajastettu-tehtava]
            [harja.palvelin.tyokalut.lukot :as lukot]
            [taoensso.timbre :as log]))

(def +laskentaversio+ 1)
(def +lukon-vanhenemisaika-sekunteina+ (* 3 60 60))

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
(s/def ::verkko_luotu (s/nilable inst?))
(s/def ::urakka-id pos-int?)
(s/def ::jakso-alku inst?)
(s/def ::jakso-loppu inst?)
(s/def ::laskentatulos
  (s/keys :req-un [::vaadittu_pituus ::tarkka_pituus ::toleroitu_pituus
                   ::tarkka_pois_suljettu_pituus ::toleroitu_pois_suljettu_pituus
                   ::tarkastuksia ::api_tarkastuksia ::ui_tarkastuksia
                   ::puutteellisia_tarkastuksia ::laskennan_tila]
          :opt-un [::verkko_luotu]))
(s/def ::laskettava-jakso
  (s/keys :req-un [::urakka-id ::jakso-alku ::jakso-loppu]))

(defn- varmista-laskettava-jakso! [jakso]
  (when-not (s/valid? ::laskettava-jakso jakso)
    (throw (ex-info "Tieturvallisuuspeiton laskettava jakso ei vastaa odotettua muotoa"
                    {:selitys (s/explain-data ::laskettava-jakso jakso)})))
  jakso)

(defn- varmista-laskentatulos! [tulos]
  (when-not (s/valid? ::laskentatulos tulos)
    (throw (ex-info "Tieturvallisuuspeiton laskentatulos ei vastaa odotettua muotoa"
                    {:selitys (s/explain-data ::laskentatulos tulos)})))
  (when (or (> (:tarkka_pituus tulos) (:vaadittu_pituus tulos))
            (> (:toleroitu_pituus tulos) (:vaadittu_pituus tulos))
            (> (:tarkka_pituus tulos) (:toleroitu_pituus tulos)))
    (throw (ex-info "Tieturvallisuuspeiton laskennan invariantti rikkoutui"
                    {:tulos tulos})))
  tulos)

(defn laske-puuttuvat-jaksot
  [db laskenta-aika]
  (when-not (instance? java.util.Date laskenta-aika)
    (throw (ex-info "Laskenta-aika ei ole päivämäärä" {:laskenta-aika laskenta-aika})))
  (let [integraatiokayttaja
        (first (kayttajat-kyselyt/hae-kayttaja-kayttajanimella
                 db {:kayttajanimi "Integraatio"}))]
    (when-not (:id integraatiokayttaja)
      (throw (ex-info "Integraatiokäyttäjää ei löytynyt tieturvallisuuspeiton laskentaan" {})))
    (let [puuttuvat-jaksot (q/hae-puuttuvat-jaksot
                             db
                             {:laskenta_aika laskenta-aika
                              :laskentaversio +laskentaversio+})]
      (doseq [{:keys [urakka-id jakso-alku jakso-loppu]}
              (map varmista-laskettava-jakso! puuttuvat-jaksot)]
        (let [tulos (varmista-laskentatulos!
                      (first
                        (q/laske-urakan-jakso
                          db {:urakka_id urakka-id
                              :jakso_alku jakso-alku
                              :jakso_loppu jakso-loppu})))]
          (q/tallenna-urakan-jakso!
            db
            (merge tulos
              {:laskentaversio +laskentaversio+
               :jakso_alku jakso-alku
               :jakso_loppu jakso-loppu
               :urakka_id urakka-id
               :luoja (:id integraatiokayttaja)}))))
      (count puuttuvat-jaksot))))

(defn- ajasta [db]
  (ajastettu-tehtava/ajasta-paivittain
    [2 30 0]
    (fn [_]
      (lukot/yrita-ajaa-lukon-kanssa
        db
        "tieturvallisuuspeiton_laskenta"
        #(let [maara (laske-puuttuvat-jaksot db (java.util.Date.))]
           (log/info "Tieturvallisuuspeiton laskenta käsitteli" maara "urakka-jaksoa."))
        +lukon-vanhenemisaika-sekunteina+))))

(defrecord TieturvallisuuspeitonLaskenta []
  component/Lifecycle
  (start [{db :db :as this}]
    (assoc this ::poista-ajastus (ajasta db)))
  (stop [{poista ::poista-ajastus :as this}]
    (poista)
    (dissoc this ::poista-ajastus)))

