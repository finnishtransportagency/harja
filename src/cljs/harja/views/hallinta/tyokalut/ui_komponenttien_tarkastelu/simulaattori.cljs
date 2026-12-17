(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.simulaattori
  "Rekisteröidyistä shared-komponenteista rakennettu rajattu sivusimulaattori."
  (:require [cljs.pprint :as pprint]
            [cljs.reader :as reader]
            [clojure.string :as str]
            [reagent.core :as r]
            [harja.ui.kentat :as kentat]
            [harja.ui.napit :as napit]
            [harja.ui.perus :as ui]
            [harja.ui.perus.esimerkkisivut :as esimerkkisivut]
            [harja.ui.perus.design-sopimus :as design-sopimus]
            [harja.ui.perus.simulaattori :as sopimus]
            [harja.ui.perus.tokenit :as tokenit]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.rekisterointi :as rekisterointi]))

(def ^:private oletusesimerkki :lomake-perus)

(defn- puu-tekstina [puu]
  (str/trim (with-out-str (pprint/pprint puu))))

(defn- esimerkin-teksti [id]
  (puu-tekstina (:puu (esimerkkisivut/hae id))))

(defonce valittu-esimerkki (r/atom oletusesimerkki))
(defonce ^:private editori
  (r/atom {:formaatti :edn :teksti (esimerkin-teksti oletusesimerkki)}))

;; Käytä samaa komponenttilistaa joka tarkistuksessa, myös kun käyttäjä kirjoittaa kenttään
(def ^:private katalogi (delay (design-sopimus/katalogi)))

(defn- json-virhe [{:keys [koodi polku viesti korjaus]}]
  (str (name koodi) " " (if (str/blank? polku) "/" polku) ": " viesti
    (when korjaus (str " Korjaus: " korjaus))))

(defn- lue-edn [teksti]
  (try
    (let [puu (reader/read-string teksti)]
      (if (and (sequential? puu) (every? map? puu))
        (let [virheet (sopimus/virheet puu)]
          (if (seq virheet) {:virheet virheet} {:puu puu}))
        {:virheet ["Lähteen pitää olla lista komponenttisolmuja."]}))
    (catch :default e
      {:virheet [(str "EDN-lukuvirhe: " (.-message e))]})))

(defn- lue-syote [{:keys [formaatti teksti]}]
  (cond
    (str/blank? teksti)
    {:virheet ["Syöte on tyhjä. Lisää komponenttisolmuja tai palauta esimerkki."]}

    (= :json formaatti)
    ;; JSON-tarkistus käy samalla läpi komponentit ja niiden asetukset
    (let [{:keys [virheet puu]} (design-sopimus/tarkista @katalogi teksti)]
      (if (seq virheet) {:virheet (mapv json-virhe virheet)} {:puu puu}))

    :else (lue-edn teksti)))

(def ^:private luettu-syote
  ;; Luetaan lähde kerran esikatselua, virhelistaa ja komponenttipuuta varten
  (r/track #(lue-syote @editori)))

(defn- json-tekstina [puu]
  (.stringify js/JSON
    (clj->js {"formaattiversio" tokenit/formaattiversio
              "puu" (design-sopimus/edn->json puu)})
    nil 2))

(defn- muunna-lahde [puu formaatti]
  (let [teksti (if (= :json formaatti)
                 (json-tekstina puu)
                 (puu-tekstina puu))
        lahde {:formaatti formaatti :teksti teksti}]
    ;; Uudesta tekstistä pitää saada takaisin samat komponentit asetuksineen
    (when (= puu (:puu (lue-syote lahde)))
      lahde)))

(defn- vaihda-formaatti! [uusi-formaatti]
  (let [{:keys [formaatti teksti edellinen]} @editori
        {:keys [puu]} @luettu-syote]
    (cond
      (= uusi-formaatti formaatti)
      nil

      ;; Jos käyttäjä vaihtoi vain muotoa, palauta alkuperäinen teksti kommentteineen
      (and edellinen (= puu (:puu edellinen)))
      (reset! editori {:formaatti uusi-formaatti :teksti (:teksti edellinen)})

      (nil? puu)
      (swap! editori assoc :huomautus "Korjaa lähteen virheet ennen muunnosta.")

      :else
      (if-let [muunnettu (muunna-lahde puu uusi-formaatti)]
        (reset! editori (assoc muunnettu :edellinen {:teksti teksti :puu puu}))
        (let [esimerkin-nimi (:nimi (esimerkkisivut/hae oletusesimerkki))]
          (swap! editori assoc :huomautus
            (str "Muunnos ei onnistu ilman tietojen menetystä. Lähde säilyi ennallaan. "
              "JSON-muotoa voi kokeilla esimerkillä ”" esimerkin-nimi "”.")))))))

(defn- puu-solmut
  "Muuntaa komponenttipuun ui/puu-komponentin solmuiksi."
  [solmut]
  (mapv (fn [solmu]
          {:teksti (some-> (:komponentti solmu) name)
           :lapset (puu-solmut (:lapset solmu))})
        solmut))

(defn valitse-esimerkki! [id]
  (let [esimerkki-id (when-not (= :oma-syote id) id)]
    (reset! valittu-esimerkki esimerkki-id)
    (when esimerkki-id
      (reset! editori {:formaatti :edn :teksti (esimerkin-teksti esimerkki-id)}))))

(defn- syotekentta
  "Poikkeus: raaka textarea. Shared tekstialue (`kentat/tee-kentta :text`) katkaisee muutokset
  oletuksena 256 merkkiin eikä tue `:data-cy`-asetusta, joten EDN-lähde ei mahdu siihen."
  []
  (let [{:keys [formaatti teksti huomautus]} @editori]
    [ui/pino {:vali :pieni}
     [ui/vaaka {:vali :pieni}
      (for [kohde [:edn :json]
            :let [valittu? (= kohde formaatti)]]
        ^{:key kohde}
        [napit/nappi (str/upper-case (name kohde)) #(vaihda-formaatti! kohde)
         {:variantti (if valittu? :ensisijainen :toissijainen)
          :aria-pressed valittu?
          :data-cy (str "ui-simulaattori-formaatti-" (name kohde))}])]
     (when huomautus
       [ui/tilaviesti {:tila :virhe :viesti huomautus}])
     [:label {:for "ui-simulaattori-syote"} (if (= :json formaatti) "JSON-lähde" "EDN-lähde")]
     [:textarea
      {:id "ui-simulaattori-syote"
       :data-cy "ui-simulaattori-syote"
       :rows 12
       :spell-check false
       :value teksti
       :on-change #(reset! editori {:formaatti formaatti :teksti (.. % -target -value)})}]
     [napit/nappi "Palauta esimerkki"
      #(valitse-esimerkki! (or @valittu-esimerkki oletusesimerkki))
      {:variantti :toissijainen
       :data-cy "ui-simulaattori-palauta"}]]))

(defn lahde
  []
  (let [{:keys [puu]} @luettu-syote]
    [ui/kortti {:id "ui-simulaattori-lahde"
                :data-cy "ui-simulaattori-lahde"
                :otsikko "Deklaratiivinen lähde"
                :kuvaus "Tämä rakennemalli annetaan validoinnille ja rendererille."
                :merkki {:teksti "Data"}}
     [ui/tekstirooli {:teksti "Syöte" :tyyli :alaotsikko}]
     [syotekentta]
     (when puu
       [ui/pino {:vali :pieni}
        [ui/koodi {:teksti (pr-str puu)}]
        [ui/tekstirooli {:teksti "Komponenttipuu" :tyyli :alaotsikko}]
        [ui/puu {:solmut (puu-solmut puu)
                 :data-cy "ui-simulaattori-puu"}]])]))

(defn- solmun-sisalto [tila solmu]
  ;; Pidä sama lapsi-fn, jotta Reagent säilyttää kenttien fokuksen ja käyttäjän syöttämät arvot
  (r/with-let [lapsi-fn (partial solmun-sisalto tila)]
    (if-let [renderoi (rekisterointi/renderoi (:komponentti solmu))]
      [renderoi solmu tila lapsi-fn]
      [ui/tilaviesti {:tila :virhe
                      :viesti (str "Komponenttia ei voi renderöidä: " (:komponentti solmu))}])))

(defn- validointi []
  (let [{:keys [virheet]} @luettu-syote]
    (if (seq virheet)
      [ui/laatikko {:savy :virhe :reuna :virhe :data-cy "ui-simulaattori-validointi"}
       [ui/pino {:vali :pieni :data-cy "ui-simulaattori-virheet"}
        [ui/tekstirooli {:teksti "Validointi epäonnistui" :tyyli :alaotsikko}]
        (map-indexed
          (fn [i virhe]
            ^{:key i} [ui/tilaviesti {:tila :virhe
                                      :viesti virhe
                                      :data-cy (str "ui-simulaattori-virhe-" i)}])
          virheet)]]
      [ui/laatikko {:savy :onnistui :reuna :onnistui :data-cy "ui-simulaattori-validointi"}
       [ui/pino {:vali :pieni}
        [ui/tilaviesti {:tila :onnistui
                        :viesti "Lähde on kelvollinen ja voidaan renderöidä."
                        :data-cy "ui-simulaattori-validointi-tila"}]]])))

(defn- sivutilavalinta [sivutila]
  [ui/pino {:vali :pieni}
   [ui/tekstirooli {:teksti "Sivun tila" :tyyli :alaotsikko}]
   [:div {:id "ui-simulaattori-sivutila"
          :data-cy "ui-simulaattori-sivutila"
          :role "radiogroup"
          :aria-label "Sivun tila"}
    [kentat/tee-kentta
     {:tyyppi :radio-group
      :vaihtoehdot (mapv :id sopimus/sivutilat)
      :vaihtoehto-nayta #(-> % sopimus/sivutila :nimi)
      :nayta-rivina? true
      :vayla-tyyli? true}
     sivutila]]])

(defn- koko-levea-tila-nappi [koko-levea?]
  [napit/nappi (if @koko-levea? "Palaa normaalitilaan" "Koko leveä tila")
   #(swap! koko-levea? not)
   {:variantti :toissijainen
    :aria-pressed @koko-levea?
    :data-cy "ui-simulaattori-koko-levea"}])

(defn- puu [tila]
  (let [{:keys [puu]} @luettu-syote]
    (if puu
      [ui/kortti {:id "ui-simulaattori-esikatselu"
                  :data-cy "ui-simulaattori-esikatselu"
                  :otsikko "Renderöity esikatselu"
                  :kuvaus "Tämä alue on rendererin tuottama käyttöliittymä."
                  :merkki {:teksti "UI"}}
       [ui/tekstirooli {:teksti "Tulos" :tyyli :alaotsikko}]
       (let [{:keys [id tilaviesti]} (sopimus/sivutila @(:sivutila tila))]
         (if tilaviesti
           [ui/tilaviesti
            (assoc tilaviesti
              :data-cy (str "ui-simulaattori-sivutila-" (name id)))]
           (for [[indeksi solmu] (map-indexed vector puu)]
             ;; Nollaa kentät, kun niiden määrittely muuttuu
             ;; Pelkkä vaihto EDN:stä JSONiin säilyttää käyttäjän valinnat
             ^{:key [indeksi (hash solmu)]} [solmun-sisalto tila solmu])))]
      [ui/kortti {:id "ui-simulaattori-esikatselu"
                  :data-cy "ui-simulaattori-esikatselu"
                  :otsikko "Renderöity esikatselu"}
       [ui/tilaviesti {:tila :virhe
                       :viesti "Esikatselua ei renderöidä, koska lähde ei ole kelvollinen."
                       :data-cy "ui-simulaattori-esikatselu-virhe"}]])))

(defn sivu [koko-levea?]
  (r/with-let [tila (r/atom :normaali)
               sivutila (r/atom :normaali)
               tila-atomi {:tila tila :sivutila sivutila :arvot (r/atom {})}]
    [:div {:data-cy "ui-komponenttien-sivusimulaattori"}
     [ui/sailio {:leveys (if @koko-levea? :taysi :suuri)}
      [ui/pino {:data-cy "ui-simulaattori"}
       [ui/vaaka {:rivita? true}
        [sivutilavalinta sivutila]
        [koko-levea-tila-nappi koko-levea?]]
       [ui/pino {:vali :suuri :data-cy "ui-simulaattori-tyopoyta"}
        [puu tila-atomi]
        [validointi]]
       (when-not @koko-levea?
         [lahde])
       (if (= :onnistui @tila)
         [ui/tilaviesti {:tila :onnistui
                         :viesti "Muutokset ovat päivittyneet esikatseluun."
                         :data-cy "ui-simulaattori-tila"}]
         [ui/tekstirooli {:teksti "Valitse arvo ja tarkista renderöity tulos."
                          :data-cy "ui-simulaattori-tila"}])]]]))
