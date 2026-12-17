(ns harja.tyokalut.design.generoi
  "Käyttö: lein design generoi [--tarkista] | katalogi [polku]
  Päivittää JSON-katalogin ja LESS-muuttujat
  Komento kirjoittaa vain puuttuvat tai muuttuneet tiedostot
  --tarkista ilmoittaa samoista tiedostoista koodilla 1 ja jättää ne ennalleen
  Virheellisestä komennosta tulee koodi 2"
  (:require [clojure.java.io :as io]
            [clojure.string :as str]
            [harja.tyokalut.design.katalogi :as katalogi]
            [harja.ui.perus.tokenit :as tokenit])
  (:import (java.nio.charset StandardCharsets)
           (java.nio.file Files)))

(def less-polku "dev-resources/less/muuttujat/tokenit-generoitu.less")

(defn tuotokset
  "Palauttaa {suhteellinen-polku sisältö-merkkijono} kaikille generoiduille tiedostoille."
  []
  (when-let [virheet (seq (tokenit/validoi))]
    (throw (ex-info "Tokenidata on virheellinen" {:virheet (vec virheet)})))
  (merge {less-polku (tokenit/less-tiedosto)} (katalogi/json-tuotokset)))

(defn- tavut ^bytes [^String sisalto]
  (.getBytes sisalto StandardCharsets/UTF_8))

(defn- levyn-tavut [polku]
  (let [f (io/file polku)]
    (when (.exists f)
      (Files/readAllBytes (.toPath f)))))

(defn ajantasalla? [polku sisalto]
  (some-> (levyn-tavut polku) (java.util.Arrays/equals (tavut sisalto))))

(defn vanhentuneet
  "Polut, joiden levyllä oleva sisältö ei vastaa odotettua."
  [tuotokset]
  (vec (sort (keep (fn [[polku sisalto]] (when-not (ajantasalla? polku sisalto) polku)) tuotokset))))

(defn kirjoita!
  "Kirjoittaa vain muuttuneet tuotokset. Palauttaa kirjoitettujen polkujen vektorin."
  [tuotokset]
  (vec (for [polku (vanhentuneet tuotokset)]
         (do (io/make-parents polku)
           (Files/write (.toPath (io/file polku)) (tavut (get tuotokset polku))
             (make-array java.nio.file.OpenOption 0))
           polku))))

(defn suorita
  "Palauttaa {:koodi n :viesti merkkijono}."
  [komento tuotokset]
  (case komento
    "kirjoita" {:koodi 0 :viesti (str "Kirjoitettu: " (pr-str (kirjoita! tuotokset)))}
    "tarkista" (if-let [polut (seq (vanhentuneet tuotokset))]
                 {:koodi 1
                  :viesti (str "Vanhentunut tai puuttuva tuotos: " (str/join ", " polut)
                            "\nKorjaa komennolla: lein design generoi")}
                 {:koodi 0 :viesti "Design-sopimuksen tuotokset ovat ajan tasalla."})
    {:koodi 2 :viesti "Käyttö: lein design generoi [--tarkista]"}))
