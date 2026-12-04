#_{:clj-kondo/ignore [:namespace-name-mismatch]}
(ns harja.domain.ajastukset-test
    (:require [clojure.test :refer [deftest is]]
              [harja.domain.ajastukset :as ajastukset]))

(deftest historiatayton-hoitovuodet-ovat-rajauskohtaiset
         (let [urakat [{:id 1 :evk-id 10 :hoitovuodet [2024 2023]}
                       {:id 2 :evk-id 10 :hoitovuodet [2025 2024]}
                       {:id 3 :evk-id 20 :hoitovuodet [2026]}]]
              (is (= [2023 2024 2025 2026]
                     (ajastukset/historiatayton-hoitovuodet
                      :kaikki nil nil urakat)))
              (is (= [2023 2024]
                     (ajastukset/historiatayton-hoitovuodet
                      :urakka 1 nil urakat)))
              (is (= [2023 2024 2025]
                     (ajastukset/historiatayton-hoitovuodet
                      :elinvoimakeskus nil 10 urakat)))))

(deftest historiatayton-rajaus-valmis
         (is (ajastukset/historiatayton-rajaus-valmis? :kaikki nil nil))
         (is (not (ajastukset/historiatayton-rajaus-valmis? :urakka nil nil)))
         (is (not (ajastukset/historiatayton-rajaus-valmis? :urakka 0 nil)))
         (is (ajastukset/historiatayton-rajaus-valmis? :urakka 1 nil))
         (is (not (ajastukset/historiatayton-rajaus-valmis? :elinvoimakeskus nil nil)))
         (is (not (ajastukset/historiatayton-rajaus-valmis? :elinvoimakeskus nil -1)))
         (is (ajastukset/historiatayton-rajaus-valmis? :elinvoimakeskus nil 10)))

(deftest historiatayton-maksimiaika-hyvaksyy-vain-rajat
         (is (ajastukset/historiatayton-maksimiaika-kelvollinen? 1 1440 1))
         (is (ajastukset/historiatayton-maksimiaika-kelvollinen? 1 1440 1440))
         (is (not (ajastukset/historiatayton-maksimiaika-kelvollinen? 1 1440 0)))
         (is (not (ajastukset/historiatayton-maksimiaika-kelvollinen? 1 1440 1441)))
         (is (not (ajastukset/historiatayton-maksimiaika-kelvollinen? 1 1440 nil))))

(deftest historiatayton-virhe-esittaa-vain-tyoyksikon-tunnisteen
         (is (= "Virhe urakassa 44, jaksolla 1.10.2025 – 15.10.2025."
                (ajastukset/historiatayton-virhe
                 {:virhe-tiedot
                  {:viesti "palvelimen tekninen virhe"
                   :tyoyksikko
                   {:urakka-id 44
                    :jakso-alku "1.10.2025"
                    :jakso-loppu "15.10.2025"}}})))
         (is (nil? (ajastukset/historiatayton-virhe
                    {:virhe-tiedot {:viesti "palvelimen tekninen virhe"}}))))
