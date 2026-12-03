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

(def ^:private vertailun-ohjeet
  {:sailio {:kayta-kun "Rajaat leveyden ja keskität sisällön, esim. lomakkeen tai kortin"
            :ala-kayta-kun "Elementtejä pitää pinota tai ryhmitellä otsikon alle"}
   :osio {:kayta-kun "Ryhmittelet sisältöä otsikon alle, esim. lomakeosion"
          :ala-kayta-kun "Tarvitset vain välin elementtien väliin"}
   :pino {:kayta-kun "Asetat elementit päällekkäin yhtä väliä käyttäen"
          :ala-kayta-kun "Elementtien pitää olla riviin"}
   :vaaka {:kayta-kun "Asetat elementit riviin ja haluat tasata ne"
           :ala-kayta-kun "Sisältö on pitkä lista, joka ei mahdu riviin"}
   :ruudukko {:kayta-kun "Jaat sisällön tasaisiin palstoihin"
              :ala-kayta-kun "Sisältö on vain yksi rivi tai pino"}})

(defn- esikatselu-hiccup
  "Esikatselu renderöidään samasta tilasta kuin kopioitava koodi. `tunnus` erottaa
  id-arvot, kun sama komponentti näytetään useaan kertaan."
  [{:keys [rakenne vali tasaus palstoja]} tunnus]
  (case rakenne
    :sailio (into [ui/sailio {}] (lapset))
    :osio (into [ui/osio {:id (str tunnus "-osio")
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

(defn- vertailu
  "Renderöi jokaisen rakenteen samalla lapsijoukolla oletusasetuksin, jotta erot näkyvät rinnakkain."
  []
  [:div.ui-tarkastelu-leikkikentta-vertailu
   {:data-cy "ui-komponenttien-tarkastelu-leikkikentta-vertailu"}
   (for [rakenne rakenteet]
     (let [ohje (get vertailun-ohjeet rakenne)]
       ^{:key rakenne}
       [:div.ui-tarkastelu-leikkikentta-vertailu-kortti
        [:h4 (name rakenne)]
        [:p [:strong "Käytä kun: "] (:kayta-kun ohje)]
        [:p [:strong "Älä käytä kun: "] (:ala-kayta-kun ohje)]
        [:div.ui-tarkastelu-variaatio-esimerkki
         (esikatselu-hiccup (assoc oletukset :rakenne rakenne) (str "vertailu-" (name rakenne)))]]))])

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
        (esikatselu-hiccup tila "leikkikentta")]
       [:pre.ui-tarkastelu-leikkikentta-koodi
        {:data-cy "ui-komponenttien-tarkastelu-leikkikentta-koodi"}
        (koodi-teksti tila)]
       [vertailu]])))
