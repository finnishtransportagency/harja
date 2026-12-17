(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.leikkikentta
  "Layout-leikkikenttä: valitaan asettelukomponentti ja sen asetukset, ja esikatselu sekä
  kopioitava hiccup-koodi päivittyvät samasta tilasta."
  (:require [clojure.string :as str]
            [reagent.core :as r]
            [harja.ui.perus :as ui]))

(def ^:private asettelukomponentit [:pino :vaaka :ruudukko])
(def ^:private rakennekomponentit [:sailio :osio])
(def ^:private rakenteet (into asettelukomponentit rakennekomponentit))
(def ^:private valit [:minimi :pieni :keskipieni :keski :suuri :erittain-suuri :valtava])
(def ^:private sisennykset [:ei :minimi :pieni :keski :suuri])
(def ^:private tasaukset [:alku :keskelle :loppu :valiin])
(def ^:private palstamaarat [1 2 3 4 5 6])

(def ^:private kayttotarkoitukset
  [{:id :sivun-runko
    :nimi "Sivun runko"
    :polku [:sailio :osio]
    :perustelu "Säiliö rajaa sivun leveyden ja osio ryhmittelee sisällön. Osio omistaa omien lastensa välin."}
   {:id :lomakeosio
    :nimi "Lomakeosio"
    :polku [:osio]
    :perustelu "Osio antaa lomakealueelle otsikon ja omistaa kenttien välisen välin. Pinolle ei ole lisätarvetta."}
   {:id :toimintorivi
    :nimi "Toimintorivi"
    :polku [:vaaka]
    :perustelu "Vaaka asettaa painikkeet tai muut toiminnot riviin ja ohjaa niiden tasausta."}
   {:id :palstasisalto
    :nimi "Kortit palstoihin"
    :polku [:ruudukko]
    :lehtikomponentti :kortti
    :perustelu "Ruudukko jakaa kortit palstoihin. Jokainen kortti omistaa oman sisällönsä välin."}
   {:id :useita-osioita
    :nimi "Useita osioita sivulla"
    :polku [:sailio :pino]
    :lehtikomponentti :osio
    :perustelu "Säiliö rajaa sivun leveyden ja pino omistaa itsenäisten osioiden välisen välin."}])

(def ^:private vertailuryhmat
  [{:id :asettelu
    :otsikko "1. Valitse asettelu"
    :kuvaus "Pino, vaaka ja ruudukko ratkaisevat sen, miten lapset sijoittuvat."
    :komponentit asettelukomponentit}
   {:id :rakenne
    :otsikko "2. Lisää rakenne vain tarvittaessa"
    :kuvaus "Säiliö rajaa sivun mitat. Osio lisää otsikon ja semanttisen sisältöalueen."
    :komponentit rakennekomponentit}])

(def ^:private oletukset
  {:kayttotarkoitus :lomakeosio
   :rakenne :pino
   :vali :keski
   :sisennys :pieni
   :tasaus :alku
   :palstoja 2})

(defn- lapset [sisennys]
  (for [i (range 1 4)]
    ^{:key i}
    [ui/laatikko {:savy :neutraali :reuna :neutraali :sisennys sisennys :vali :pieni}
     (str "Lapsi " i)]))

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
  [{:keys [rakenne vali sisennys tasaus palstoja]} tunnus]
  (case rakenne
    :sailio (into [ui/sailio {}] (lapset sisennys))
    :osio (into [ui/osio {:id (str tunnus "-osio")
                          :otsikko "Osion otsikko"
                          :vali vali}]
            (lapset sisennys))
    :pino (into [ui/pino {:vali vali}] (lapset sisennys))
    :vaaka (into [ui/vaaka {:vali vali :tasaus tasaus}] (lapset sisennys))
    :ruudukko (into [ui/ruudukko {:palstoja palstoja :vali vali}] (lapset sisennys))))

(defn- koodi-teksti
  "Hiccup-kutsu, jonka käyttäjä voi kopioida. Lapset on jätetty näyttämättä lyhyyden vuoksi."
  [{:keys [rakenne vali sisennys tasaus palstoja]}]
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
  [polku tila tunnus lehtikomponentti]
  (let [[rakenne & loput] polku
        komponentti (case rakenne
                      :sailio ui/sailio
                      :osio ui/osio
                      :pino ui/pino
                      :vaaka ui/vaaka
                      :ruudukko ui/ruudukko)
        sisalto (if (seq loput)
                  [(suositus-hiccup loput tila tunnus lehtikomponentti)]
                  (case lehtikomponentti
                    :osio (for [i (range 1 3)]
                            ^{:key i}
                            [ui/osio {:id (str tunnus "-osio-" i)
                                      :otsikko (str "Osio " i)
                                      :vali (:vali tila)}
                             [ui/laatikko {:savy :neutraali :reuna :neutraali :sisennys :pieni :vali :pieni}
                              (str "Osion " i " sisältö")]])
                    :kortti (for [i (range 1 4)]
                              ^{:key i}
                              [ui/kortti {:id (str tunnus "-kortti-" i)
                                          :otsikko (str "Kortti " i)}
                               [ui/laatikko {:savy :neutraali :reuna :neutraali :sisennys :pieni :vali :pieni}
                               (str "Kortin " i " sisältö")]])
                    (lapset)))]
    (into [komponentti (rakenne-asetukset rakenne tila tunnus)] sisalto)))

(defn- suositus-koodi
  [polku tila sisennys lehtikomponentti]
  (let [[rakenne & loput] polku
        asetukset (rakenne-asetukset rakenne tila "suositus")
        sisennys-teksti (apply str (repeat sisennys "  "))
        lapsi (if (seq loput)
                (str "\n" (suositus-koodi loput tila (inc sisennys) lehtikomponentti))
                (case lehtikomponentti
                  :osio (str "\n"
                             (apply str (repeat (inc sisennys) "  "))
                             "[ui/osio {:id \"osio-1\" :otsikko \"Osio 1\"}\n"
                             (apply str (repeat (+ 2 sisennys) "  "))
                             " ...sisalto]\n"
                             (apply str (repeat (inc sisennys) "  "))
                             "[ui/osio {:id \"osio-2\" :otsikko \"Osio 2\"}\n"
                             (apply str (repeat (+ 2 sisennys) "  "))
                             " ...sisalto]")
                  :kortti (str "\n"
                               (apply str (repeat (inc sisennys) "  "))
                               "[ui/kortti {:id \"kortti-1\" :otsikko \"Kortti 1\"}\n"
                               (apply str (repeat (+ 2 sisennys) "  "))
                               " ...sisalto]\n"
                               (apply str (repeat (inc sisennys) "  "))
                               "...muut-kortit")
                  (str "\n" (apply str (repeat (inc sisennys) "  ")) "...lapset")))]
    (str sisennys-teksti
         "[ui/" (name rakenne) " " (pr-str asetukset)
         lapsi
         "\n" sisennys-teksti "]")))

(defn- valitsin
  "Poikkeus: raaka select, koska lomakekomponentit eivät tue tässä tarvittavaa kontrollia ilman päätöstä."
  [{:keys [id nimi arvo vaihtoehdot]} muutos-fn]
  [ui/vaaka {:vali :pieni :ristitasaus :keskelle}
   [:label {:for id} nimi]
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
    [ui/vaaka {:vali :pieni :rivita? true :ristitasaus :loppu}
     [valitsin {:id "ui-leikkikentta-rakenne" :nimi "Rakenne" :arvo (name rakenne)
                :vaihtoehdot (map name rakenteet)}
      #(swap! asetukset assoc :rakenne (keyword %))]
     [valitsin {:id "ui-leikkikentta-vali" :nimi "Väli" :arvo (name vali)
                :vaihtoehdot (map name valit)}
      #(swap! asetukset assoc :vali (keyword %))]
     [valitsin {:id "ui-leikkikentta-sisennys" :nimi "Sisennys" :arvo (name (:sisennys @asetukset))
                :vaihtoehdot (map name sisennykset)}
      #(swap! asetukset assoc :sisennys (keyword %))]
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
  [ui/pino {:vali :suuri
            :data-cy "ui-komponenttien-tarkastelu-leikkikentta-vertailu"}
   (for [{:keys [id otsikko kuvaus komponentit]} vertailuryhmat]
     ^{:key id}
     [ui/osio {:id (str "ui-leikkikentta-vertailu-" (name id))
               :otsikko otsikko
               :otsikkotaso 3}
      [ui/tekstirooli {:teksti kuvaus :vari :toissijainen}]
      [ui/ruudukko {:palstoja 3 :vali :keski}
       (for [rakenne komponentit]
         (let [ohje (get vertailun-ohjeet rakenne)]
           ^{:key rakenne}
           [ui/kortti {:id (str "ui-leikkikentta-vertailu-kortti-" (name rakenne))
                       :otsikko (name rakenne)
                       :otsikkotaso 4}
            [ui/tekstirooli {:teksti (str "Käytä kun: " (:kayta-kun ohje))}]
            [ui/tekstirooli {:teksti (str "Älä käytä kun: " (:ala-kayta-kun ohje))}]
            [ui/pino {}
             (esikatselu-hiccup (assoc oletukset :rakenne rakenne)
                                (str "vertailu-" (name rakenne)))]]))]])])

(defn- suositus [tila]
  (let [{:keys [polku nimi perustelu lehtikomponentti]}
        (kayttotarkoitus (:kayttotarkoitus tila))]
    [ui/kortti {:id "ui-leikkikentta-suositus"
                :data-cy "ui-komponenttien-tarkastelu-leikkikentta-suositus"
                :otsikko "Suositus"
                :kuvaus (str nimi ": " perustelu)}
     [ui/tekstirooli
      {:teksti (str "Rakenne: "
                 (str/join " → " (map name (cond-> polku
                                             lehtikomponentti (conj lehtikomponentti)))))}]
     [ui/pino {}
      (suositus-hiccup polku tila "suositus" lehtikomponentti)]
     [ui/koodi {:teksti (suositus-koodi polku tila 0 lehtikomponentti)}]]))

(defn sivu
  "Layout-leikkikentän näkymä. Tila on paikallinen, joten se ei vuoda muihin tarkastelusivun näkymiin."
  []
  (r/with-let [asetukset (r/atom oletukset)]
    (let [tila @asetukset]
      [ui/pino {:vali :suuri
                :data-cy "ui-komponenttien-tarkastelu-leikkikentta"}
       [ui/osio {:id "ui-leikkikentta-ohje"
                 :otsikko "Valitse asettelu ennen rakennetta"
                 :otsikkotaso 3}
        [ui/tekstirooli {:teksti "1. Asettelu: pino, vaaka tai ruudukko; väli ohjaa vain lasten väliä."}]
        [ui/tekstirooli {:teksti "2. Sisennys ohjaa sisäreunaa erikseen, ja :ei asettaa sen nollaan."}]
        [ui/tekstirooli {:teksti "3. Rakenne: säiliö tai osio vain, jos sisällölle tarvitaan rajaus tai otsikollinen semantiikka."}]]
       [ui/vaaka {:vali :pieni :rivita? true :ristitasaus :loppu}
        [kayttotarkoitus-valitsin asetukset]]
       [suositus tila]
       [ui/osio {:id "ui-leikkikentta-yksittainen"
                 :otsikko "Kokeile yksittäistä komponenttia"
                 :otsikkotaso 3}
        [ohjaimet asetukset]
        [ui/pino {:data-cy "ui-komponenttien-tarkastelu-leikkikentta-esikatselu"}
         (esikatselu-hiccup tila "leikkikentta")]
        [ui/koodi {:teksti (koodi-teksti tila)
                   :data-cy "ui-komponenttien-tarkastelu-leikkikentta-koodi"}]]
       [vertailu]])))
