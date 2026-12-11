(ns harja.views.hallinta.tyokalut.tieturvallisuuspeitto-nakyma-test
  (:require [cljs.test :refer-macros [deftest is]]
            [clojure.string :as str]
            [reagent.dom.server :as server]
            [harja.views.hallinta.tyokalut.tieturvallisuuspeitto-nakyma :as nakyma]))

(def ^:private viimeisin-ajo
  {:tila "kaynnissa"
   :kasitelty-maara 17
   :onnistunut nil
   :mittaus {:kasitellyt-jaksot 17
             :jaljella-olevat-jaksot 8
             :tarkastuksia 34864
             :tarkastuksia-sekunnissa 6.7
             :kesto-ms 5209000
             :arvio-jaljella-ms 2440000
             :viimeisin-jakso {:urakka-id 44
                               :jakso-alku "2026-09-01"
                               :jakso-loppu "2026-09-14"
                               :tila "valmis"
                               :kesto-ms 4100}
             :viimeisin-virhe nil}})

(defn- historiataytto-html [ajo]
  (-> (server/render-to-string
        (nakyma/historiataytto
          (fn [_] nil)
          {:kohde :kaikki
           :viimeisin-ajo ajo
           :urakat []
           :elinvoimakeskukset []
           :minimikesto-minuutteina 1
           :maksimiaika-minuutteina 60
           :maksimikesto-minuutteina 30}))
      ;; Reagent lisää tekstisolmujen väliin kommenttimerkit; poistetaan ne vertailua varten.
    (str/replace #"<!-- -->" "")))

(deftest historiatayton-mittaus-renderoituu-ilman-argumenttivirhetta
  (let [html (historiataytto-html viimeisin-ajo)]
    (is (re-find #"tieturvallisuuspeiton-historiatayton-jaljella" html))
    (is (re-find #"8 jaksoa" html))
    (is (re-find #"34864" html))
    (is (re-find #"6.7 tarkastusta/s" html))
    (is (re-find #"86 min 49 s" html))
    (is (re-find #"40 min 40 s" html))))

(deftest historiatayton-nayttaa-kokonaisedistymisen
  (let [html (historiataytto-html viimeisin-ajo)]
    (is (re-find #"17 / 25 jaksoa" html))
    (is (re-find #"68 %" html))))

(deftest historiatayton-valmis-tyhja-jono-naytetaan-selkeasti
  (let [html (historiataytto-html
               (-> viimeisin-ajo
                 (assoc :kasitelty-maara 0)
                 (assoc-in [:mittaus :jaljella-olevat-jaksot] 0)))]
    (is (re-find #"Kaikki rajauksen jaksot on käsitelty" html))
    (is (not (re-find #"0 / 0 jaksoa" html)))))

(deftest historiatayton-kaikki-hoitovuodet-on-valittava-vaihtoehto
  (let [html (server/render-to-string
               (nakyma/historiataytto
                 (fn [_] nil)
                 {:kohde :urakka
                  :valittu-urakka-id 44
                  :valittu-hoitovuosi :kaikki-hoitovuodet
                  :viimeisin-ajo viimeisin-ajo
                  :urakat [{:id 44 :nimi "Urakka 44" :hoitovuodet [2025]}]
                  :elinvoimakeskukset []
                  :minimikesto-minuutteina 1
                  :maksimiaika-minuutteina 60
                  :maksimikesto-minuutteina 30}))]
    (is (= 2 (count (re-seq #"Kaikki hoitovuodet" html))))))

(deftest historiatayton-nayttaa-viimeisimman-onnistuneen-jakson
  (let [html (historiataytto-html viimeisin-ajo)]
    (is (re-find #"tieturvallisuuspeiton-historiatayton-viimeisin-jakso" html))
    (is (re-find #"Viimeisin onnistunut jakso: " html))
    (is (re-find #"urakka 44" html))
    (is (re-find #"2026-09-01 – 2026-09-14" html))
    (is (re-find #"kesto 4 s" html))))

(deftest historiatayton-nayttaa-epaonnistuneen-jakson-tiedot
  (let [html (historiataytto-html
               (-> viimeisin-ajo
                 (assoc-in [:mittaus :viimeisin-virhe]
                   {:urakka-id 44
                    :jakso-alku "2026-09-01"
                    :jakso-loppu "2026-09-14"
                    :tila "epaonnistunut"
                    :tarkastuksia 0
                    :kesto-ms 2500
                    :viesti "Historiatäytön jakso epäonnistui."})))]
    (is (re-find #"tieturvallisuuspeiton-historiatayton-viimeisin-virhe" html))
    (is (re-find #"Viimeisin epäonnistunut jakso: " html))
    (is (re-find #"urakka 44" html))
    (is (re-find #"2026-09-01 – 2026-09-14" html))
    (is (re-find #"tila epaonnistunut" html))
    (is (re-find #"tarkastuksia 0" html))
    (is (re-find #"kesto 3 s" html))))

(deftest historiatayton-nayttaa-puutteellisen-jakson-datatilana
  (let [html (historiataytto-html
               (-> viimeisin-ajo
                 (assoc-in [:mittaus :viimeisin-jakso :tila] "puutteellinen")
                 (assoc-in [:mittaus :viimeisin-jakso :tarkastuksia] 7)))]
    (is (re-find #"tieturvallisuuspeiton-historiatayton-viimeisin-jakso" html))
    (is (re-find #"tila puutteellinen" html))
    (is (re-find #"tarkastuksia 7" html))
    (is (not (re-find #"tieturvallisuuspeiton-historiatayton-viimeisin-virhe" html))
      "Puutteellinen jakso ei ole epäonnistunut jakso")
    (is (not (re-find #"tieturvallisuuspeiton-historiatayton-jaksovirhe" html))
      "Puutteellinen jakso ei saa näkyä teknisenä virheenä")))

(deftest puuttuva-nopeus-ja-jono-naytetaan-ei-tietoa
  (let [html (historiataytto-html
               (-> viimeisin-ajo
                 (assoc-in [:mittaus :tarkastuksia-sekunnissa] nil)
                 (assoc-in [:mittaus :jaljella-olevat-jaksot] nil)))]
    (is (re-find #"Nopeus: </strong>Ei tietoa</div>" html))
    (is (re-find #"Jäljellä: </strong>Ei tietoa</div>" html))
    (is (not (re-find #"tarkastusta/s" html))
      "Puuttuva nopeus ei saa näkyä paljaana yksikkönä")
    (is (not (re-find #"</strong> jaksoa" html))
      "Puuttuva jonomäärä ei saa näkyä paljaana yksikkönä")))

(deftest tyhja-ajo-naytetaan-ajoa-ei-ole-tehty
  (let [html (historiataytto-html nil)]
    (is (re-find #"Ajoa ei ole vielä tehty" html))
    (is (not (re-find #"tieturvallisuuspeiton-historiatayton-mittaus" html)))
    (is (not (re-find #"tieturvallisuuspeiton-historiatayton-jaksovirhe" html)))))
