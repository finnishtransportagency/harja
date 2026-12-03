(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.leikkikentta
  "Layout-leikkikenttä: valitaan asettelukomponentti ja sen asetukset, ja esikatselu sekä
  kopioitava hiccup-koodi päivittyvät samasta tilasta."
  (:require [reagent.core :as r]
            [harja.ui.perus :as ui]))

(def ^:private rakenteet [:sailio :osio :pino :vaaka :ruudukko])
(def ^:private valit [:pieni :keski :suuri])
(def ^:private tasaukset [:alku :keskelle :loppu :valiin])
(def ^:private palstamaarat [1 2 3 4 5 6])

(def ^:private kayttotarkoitukset
  [{:id :sivun-runko
    :nimi "Sivun runko"
    :polku [:sailio :osio :pino]
    :perustelu "Säiliö rajaa sivun leveyden, osio ryhmittelee sisällön ja pino asettaa sisällöt allekkain."}
   {:id :lomakeosio
    :nimi "Lomakeosio"
    :polku [:osio :pino]
    :perustelu "Osio antaa lomakealueelle otsikon, ja pino omistaa kenttien pystysuuntaisen välin."}
   {:id :toimintorivi
    :nimi "Toimintorivi"
    :polku [:vaaka]
    :perustelu "Vaaka asettaa painikkeet tai muut toiminnot riviin ja ohjaa niiden tasausta."}
   {:id :palstasisalto
    :nimi "Sisältö palstoihin"
    :polku [:ruudukko]
    :perustelu "Ruudukko jakaa samantyyppiset sisältöalueet tasaisiin palstoihin."}])

(def ^:private oletukset
  {:kayttotarkoitus :lomakeosio
   :rakenne :pino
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

(defn- kayttotarkoitus [id]
  (some #(when (= id (:id %)) %) kayttotarkoitukset))

(defn- rakenne-asetukset
  [rakenne {:keys [vali tasaus palstoja]} tunnus]
  (case rakenne
    :sailio {:leveys :suuri :sisareuna :keski :keskita? true}
    :osio {:id (str tunnus "-osio") :otsikko "Osion otsikko" :vali vali}
    :pino {:vali vali}
    :vaaka {:vali vali :tasaus tasaus}
    :ruudukko {:palstoja palstoja :vali vali}))

(defn- suositus-hiccup
  [polku tila tunnus]
  (let [[rakenne & loput] polku
        komponentti (case rakenne
                      :sailio ui/sailio
                      :osio ui/osio
                      :pino ui/pino
                      :vaaka ui/vaaka
                      :ruudukko ui/ruudukko)
        sisalto (if (seq loput)
                  [(suositus-hiccup loput tila tunnus)]
                  (lapset))]
    (into [komponentti (rakenne-asetukset rakenne tila tunnus)] sisalto)))

(defn- suositus-koodi
  [polku tila sisennys]
  (let [[rakenne & loput] polku
        asetukset (rakenne-asetukset rakenne tila "suositus")
        sisennys-teksti (apply str (repeat sisennys "  "))
        lapsi (if (seq loput)
                (str "\n" (suositus-koodi loput tila (inc sisennys)))
                (str "\n" (apply str (repeat (inc sisennys) "  ")) "...lapset"))]
    (str sisennys-teksti
         "[ui/" (name rakenne) " " (pr-str asetukset)
         lapsi
         "\n" sisennys-teksti "]")))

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
      (let [arvo (if (vector? vaihtoehto) (first vaihtoehto) vaihtoehto)
            teksti (if (vector? vaihtoehto) (second vaihtoehto) vaihtoehto)]
        ^{:key arvo}
        [:option {:value (str arvo)} (if (keyword? teksti) (name teksti) (str teksti))]))]])

(defn- kayttotarkoitus-valitsin [asetukset]
  [valitsin {:id "ui-leikkikentta-kayttotarkoitus"
             :nimi "Mitä rakennat?"
             :arvo (name (:kayttotarkoitus @asetukset))
             :vaihtoehdot (map (fn [{:keys [id nimi]}] [(name id) nimi])
                               kayttotarkoitukset)}
   #(swap! asetukset assoc :kayttotarkoitus (keyword %))])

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
        [:div [:strong "Käytä kun: "] (:kayta-kun ohje)]
        [:div [:strong "Älä käytä kun: "] (:ala-kayta-kun ohje)]
        [:div.ui-tarkastelu-variaatio-esimerkki
         (esikatselu-hiccup (assoc oletukset :rakenne rakenne) (str "vertailu-" (name rakenne)))]]))])

(defn- suositus [tila]
  (let [{:keys [polku nimi perustelu]} (kayttotarkoitus (:kayttotarkoitus tila))]
    [ui/kortti {:id "ui-leikkikentta-suositus"
                :data-cy "ui-komponenttien-tarkastelu-leikkikentta-suositus"
                :otsikko "Suositus"
                :kuvaus (str nimi ": " perustelu)}
     [:div.ui-tarkastelu-leikkikentta-polku
      [:strong "Rakenne: "]
      (interpose " → " (map name polku))]
     [:div.ui-tarkastelu-variaatio-esimerkki
      (suositus-hiccup polku tila "suositus")]
     [:pre.ui-tarkastelu-leikkikentta-koodi
      (suositus-koodi polku tila 0)]]))

(defn sivu
  "Layout-leikkikentän näkymä. Tila on paikallinen, joten se ei vuoda muihin tarkastelusivun näkymiin."
  []
  (r/with-let [asetukset (r/atom oletukset)]
    (let [tila @asetukset]
      [:section.ui-tarkastelu-leikkikentta
       {:data-cy "ui-komponenttien-tarkastelu-leikkikentta"}
       [ui/pino {:vali :suuri}
        [:div.ui-tarkastelu-variaatiot-ohjaimet
         [kayttotarkoitus-valitsin asetukset]]
        [suositus tila]
        [:div.ui-tarkastelu-leikkikentta-yksittainen
         [:h3 "Kokeile yksittäistä komponenttia"]
         [ui/pino {:vali :keski}
          [ohjaimet asetukset]
          [:div.ui-tarkastelu-variaatio-esimerkki
           {:data-cy "ui-komponenttien-tarkastelu-leikkikentta-esikatselu"}
           (esikatselu-hiccup tila "leikkikentta")]
          [:pre.ui-tarkastelu-leikkikentta-koodi
           {:data-cy "ui-komponenttien-tarkastelu-leikkikentta-koodi"}
           (koodi-teksti tila)]]]
        [vertailu]]])))
