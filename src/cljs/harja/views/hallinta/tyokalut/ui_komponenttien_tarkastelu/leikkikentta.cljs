(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.leikkikentta
  "Layout-leikkikenttä: valitaan asettelukomponentti ja sen asetukset, ja esikatselu sekä
  kopioitava hiccup-koodi päivittyvät samasta tilasta."
  (:require [reagent.core :as r]
            [harja.ui.perus :as ui]))

(def ^:private rakenteet [:sailio :osio :pino :vaaka :ruudukko])
(def ^:private valit [:pieni :keski :suuri])
(def ^:private tasaukset [:alku :keskelle :loppu :valiin])
(def ^:private palstamaarat [1 2 3 4 5 6])

(def ^:private oletukset
  {:rakenne :pino
   :vali :keski
   :tasaus :alku
   :palstoja 2})

(defn- lapset []
  (for [i (range 1 4)]
    ^{:key i}
    [:div.ui-tarkastelu-leikkikentta-lapsi (str "Lapsi " i)]))

(defn- esikatselu-hiccup
  "Esikatselu renderöidään samasta tilasta kuin kopioitava koodi."
  [{:keys [rakenne vali tasaus palstoja]}]
  (case rakenne
    :sailio (into [ui/sailio {}] (lapset))
    :osio (into [ui/osio {:id "leikkikentta-osio"
                          :otsikko "Osion otsikko"
                          :vali vali}]
            (lapset))
    :pino (into [ui/pino {:vali vali}] (lapset))
    :vaaka (into [ui/vaaka {:vali vali :tasaus tasaus}] (lapset))
    :ruudukko (into [ui/ruudukko {:palstoja palstoja :vali vali}] (lapset))))

(defn- koodi-teksti
  "Hiccup-kutsu, jonka käyttäjä voi kopioida. Lapset on jätetty näyttämättä lyhyyden vuoksi."
  [{:keys [rakenne vali tasaus palstoja]}]
  (let [asetukset (case rakenne
                    :sailio ""
                    :osio (str " {:id \"osio\" :otsikko \"Otsikko\" :vali :" (name vali) "}")
                    :pino (str " {:vali :" (name vali) "}")
                    :vaaka (str " {:vali :" (name vali) " :tasaus :" (name tasaus) "}")
                    :ruudukko (str " {:palstoja " palstoja " :vali :" (name vali) "}"))]
    (str "[ui/" (name rakenne) asetukset " ...lapset]")))

(defn- valitsin
  "Poikkeus: raaka select, koska lomakekomponentit eivät tue tässä tarvittavaa kontrollia ilman päätöstä."
  [{:keys [id nimi arvo vaihtoehdot]} muutos-fn]
  [:label {:for id}
   [:span nimi]
   [:select {:id id
             :data-cy id
             :value (str arvo)
             :on-change #(muutos-fn (.. % -target -value))}
    (for [vaihtoehto vaihtoehdot]
      ^{:key vaihtoehto}
      [:option {:value (str vaihtoehto)} (if (keyword? vaihtoehto) (name vaihtoehto) (str vaihtoehto))])]])

(defn- ohjaimet [asetukset]
  (let [{:keys [rakenne vali tasaus palstoja]} @asetukset]
    [:div.ui-tarkastelu-variaatiot-ohjaimet
     [valitsin {:id "ui-leikkikentta-rakenne" :nimi "Rakenne" :arvo (name rakenne)
                :vaihtoehdot (map name rakenteet)}
      #(swap! asetukset assoc :rakenne (keyword %))]
     [valitsin {:id "ui-leikkikentta-vali" :nimi "Väli" :arvo (name vali)
                :vaihtoehdot (map name valit)}
      #(swap! asetukset assoc :vali (keyword %))]
     (when (= rakenne :vaaka)
       [valitsin {:id "ui-leikkikentta-tasaus" :nimi "Tasaus (vaaka)" :arvo (name tasaus)
                  :vaihtoehdot (map name tasaukset)}
        #(swap! asetukset assoc :tasaus (keyword %))])
     (when (= rakenne :ruudukko)
       [valitsin {:id "ui-leikkikentta-palstoja" :nimi "Palstoja (ruudukko)" :arvo palstoja
                  :vaihtoehdot palstamaarat}
        #(swap! asetukset assoc :palstoja (js/parseInt % 10))])]))

(defn sivu
  "Layout-leikkikentän näkymä. Tila on paikallinen, joten se ei vuoda muihin tarkastelusivun näkymiin."
  []
  (r/with-let [asetukset (r/atom oletukset)]
    (let [tila @asetukset]
      [:section.ui-tarkastelu-leikkikentta
       {:data-cy "ui-komponenttien-tarkastelu-leikkikentta"}
       [ohjaimet asetukset]
       [:div.ui-tarkastelu-variaatio-esimerkki
        {:data-cy "ui-komponenttien-tarkastelu-leikkikentta-esikatselu"}
        (esikatselu-hiccup tila)]
       [:pre.ui-tarkastelu-leikkikentta-koodi
        {:data-cy "ui-komponenttien-tarkastelu-leikkikentta-koodi"}
        (koodi-teksti tila)]])))
