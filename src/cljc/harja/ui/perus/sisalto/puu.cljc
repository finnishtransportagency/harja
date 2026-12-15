(ns harja.ui.perus.sisalto.puu
  (:require [clojure.string :as str]
            [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn- solmuvirheet [polku solmu]
  (cond
    (not (map? solmu))
    [(str "puu: solmu " polku " ei ole map")]

    (or (not (string? (:teksti solmu)))
        (str/blank? (:teksti solmu)))
    [(str "puu: solmu " polku " tarvitsee ei-tyhjän :teksti-merkkijonon")]

    (not (or (nil? (:lapset solmu)) (sequential? (:lapset solmu))))
    [(str "puu: solmun " polku " :lapset pitää olla lista")]

    :else
    (mapcat (fn [indeksi lapsi] (solmuvirheet (str polku "." indeksi) lapsi))
            (range)
            (:lapset solmu))))

(defn puun-virheet
  "Palauttaa virheilmoitukset puun solmuille. Tyhjä vektori tarkoittaa kelvollista puuta.
  Tarkistus on rekursiivinen, joten sisäkkäinen virheellinen solmu havaitaan."
  [solmut]
  (if-not (sequential? solmut)
    ["puu: :solmut pitää olla lista"]
    (vec (mapcat (fn [indeksi solmu] (solmuvirheet (str indeksi) solmu))
                 (range)
                 solmut))))

(defn- puun-lista [solmut {:keys [data-cy luokka]}]
  [:ul {:class (apurit/luokat "ui-puu" luokka)
        :data-cy data-cy}
   (for [[indeksi solmu] (map-indexed vector solmut)]
     ^{:key indeksi}
     [:li {:class "ui-puu-solmu"}
      [:span {:class "ui-puu-teksti"} (:teksti solmu)]
      (when (seq (:lapset solmu))
        (puun-lista (:lapset solmu) {}))])])

(defn puu
  "Sisäkkäinen luettelo solmuista. Solmu on {:teksti \"...\" :lapset [...]}, jossa :teksti on
  ei-tyhjä merkkijono ja :lapset on valinnainen lista samassa muodossa. Hierarkia näytetään
  sisennyksellä. Komponentti ei aseta ulkomarginaalia."
  [{:keys [solmut] :as asetukset}]
  (asetusvalidointi/varmista! :puu asetukset)
  (let [virheet (puun-virheet solmut)]
    (assert (empty? virheet) (str/join "; " virheet)))
  (puun-lista solmut asetukset))
