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
            [harja.ui.perus.simulaattori :as sopimus]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.rekisterointi :as rekisterointi]))

(def ^:private oletusesimerkki :lomake-perus)

(defn- puu-tekstina [puu]
  (str/trim (with-out-str (pprint/pprint puu))))

(defn- esimerkin-teksti [id]
  (puu-tekstina (:puu (esimerkkisivut/hae id))))

(defonce valittu-esimerkki (r/atom oletusesimerkki))
(defonce ^:private syote (r/atom (esimerkin-teksti oletusesimerkki)))

(defn- lue-syote
  "Lukee syötteen datana. Palauttaa {:puu ...} tai {:virhe teksti}."
  [teksti]
  (if (str/blank? teksti)
    {:virhe "Syöte on tyhjä. Lisää EDN-lista komponenttisolmuja tai palauta esimerkki."}
    (try
      (let [solmut (reader/read-string teksti)]
        (if (and (sequential? solmut) (every? map? solmut))
          {:puu solmut}
          {:virhe "Lähteen pitää olla lista komponenttisolmuja."}))
      (catch :default e
        {:virhe (str "EDN-lukuvirhe: " (.-message e))}))))

(def ^:private luettu-syote
  ;; Jaettu reaktio: syöte luetaan kerran, vaikka kolme paneelia käyttää tulosta.
  (r/track #(lue-syote @syote)))

(defn- puun-rakenne
  [solmut]
  [:ul
   (for [[indeksi solmu] (map-indexed vector solmut)]
     ^{:key indeksi}
     [:li
      [:code (some-> (:komponentti solmu) name)]
      (when (seq (:lapset solmu))
        [puun-rakenne (:lapset solmu)])])])

(defn valitse-esimerkki! [id]
  (let [esimerkki-id (when-not (= :oma-syote id) id)]
    (reset! valittu-esimerkki esimerkki-id)
    (when esimerkki-id
      (reset! syote (esimerkin-teksti esimerkki-id)))))

(defn- syotekentta
  "Poikkeus: raaka textarea. Shared tekstialue (`kentat/tee-kentta :text`) katkaisee muutokset
  oletuksena 256 merkkiin eikä tue `:data-cy`-asetusta, joten EDN-lähde ei mahdu siihen."
  []
  [:div.ui-simulaattori-syotteet
   [:label {:for "ui-simulaattori-syote"} "EDN-lähde"]
   [:textarea.ui-simulaattori-syote
    {:id "ui-simulaattori-syote"
     :data-cy "ui-simulaattori-syote"
     :rows 12
     :spell-check false
     :value @syote
     :on-change #(reset! syote (.. % -target -value))}]
   [napit/nappi "Palauta esimerkki"
    #(valitse-esimerkki! (or @valittu-esimerkki oletusesimerkki))
    {:variantti :toissijainen
     :data-cy "ui-simulaattori-palauta"}]])

(defn lahde
  []
  (let [{:keys [puu virhe]} @luettu-syote]
    [:section.ui-simulaattori-lahde {:data-cy "ui-simulaattori-lahde"}
     [:header.ui-simulaattori-paneelin-otsake
      [:div
       [:p.ui-tarkastelu-ylaotsikko "Syöte"]
       [:h3 "Deklaratiivinen lähde"]]
      [:span.ui-simulaattori-merkki "Data"]]
     [:p.ui-simulaattori-kuvaus "Tämä rakennemalli annetaan validoinnille ja rendererille."]
     [syotekentta]
     (when-not virhe
       [:div
        [:pre.ui-simulaattori-koodi [:code (pr-str puu)]]
        [:div.ui-simulaattori-puu
         [:h4 "Komponenttipuu"]
         [puun-rakenne puu]]])]))

(defn- solmun-sisalto [solmu tila]
  (if-let [renderoi (rekisterointi/renderoi (:komponentti solmu))]
    (renderoi solmu tila #(solmun-sisalto % tila))
    [:p {:role "alert"} (str "Komponenttia ei voi renderöidä: " (:komponentti solmu))]))

(defn- validointi []
  (let [{:keys [puu virhe]} @luettu-syote
        virheet (if virhe [virhe] (sopimus/virheet puu))]
    (if (seq virheet)
      [:section.ui-simulaattori-validointi {:data-cy "ui-simulaattori-validointi"}
       [:div {:data-cy "ui-simulaattori-virheet"}
        [:h3 "Validointi epäonnistui"]
        (for [virhe virheet]
          ^{:key virhe} [:p {:role "alert"} virhe])]]
      [:section.ui-simulaattori-validointi {:data-cy "ui-simulaattori-validointi"}
       [ui/tilaviesti {:tila :onnistui
                       :viesti "Lähde on kelvollinen ja voidaan renderöidä."
                       :data-cy "ui-simulaattori-validointi-tila"}]])))

(defn- sivutilavalinta [sivutila]
  [:div {:id "ui-simulaattori-sivutila"
         :data-cy "ui-simulaattori-sivutila"
         :role "radiogroup"
         :aria-labelledby "ui-simulaattori-sivutila-otsikko"}
   [:p.ui-tarkastelu-ylaotsikko {:id "ui-simulaattori-sivutila-otsikko"} "Sivun tila"]
   [kentat/tee-kentta
    {:tyyppi :radio-group
     :vaihtoehdot (mapv :id sopimus/sivutilat)
     :vaihtoehto-nayta #(-> % sopimus/sivutila :nimi)
     :nayta-rivina? true
     :vayla-tyyli? true}
    sivutila]])

(defn- koko-levea-tila-nappi
  "Poikkeus: raaka button, koska `napit/nappi` ei välitä `aria-pressed`-tilaa."
  [koko-levea?]
  [:button {:type "button"
            :class (str "nappi-toissijainen"
                        (when @koko-levea? " aktiivinen"))
            :data-cy "ui-simulaattori-koko-levea"
            :aria-pressed (str @koko-levea?)
            :on-click #(swap! koko-levea? not)}
   (if @koko-levea?
     "Palaa normaalitilaan"
     "Koko leveä tila")])

(defn- puu [tila]
  (let [{:keys [puu virhe]} @luettu-syote]
    (if (and (nil? virhe) (sopimus/kelvollinen? puu))
      [:section.ui-simulaattori-paneeli.ui-simulaattori-esikatselu {:data-cy "ui-simulaattori-esikatselu"}
       [:header.ui-simulaattori-paneelin-otsake
        [:div
         [:p.ui-tarkastelu-ylaotsikko "Tulos"]
         [:h3 "Renderöity esikatselu"]]
        [:span.ui-simulaattori-merkki.ui-simulaattori-merkki-tulos "UI"]]
       [:p.ui-simulaattori-kuvaus "Tämä alue on rendererin tuottama käyttöliittymä."]
       (let [{:keys [id tilaviesti]} (sopimus/sivutila @(:sivutila tila))]
         (if tilaviesti
           [ui/tilaviesti
            (assoc tilaviesti
              :data-cy (str "ui-simulaattori-sivutila-" (name id)))]
           (for [[indeksi solmu] (map-indexed vector puu)]
             ^{:key indeksi} [solmun-sisalto solmu tila])))]
      [:section.ui-simulaattori-paneeli.ui-simulaattori-esikatselu {:data-cy "ui-simulaattori-esikatselu"}
       [:header.ui-simulaattori-paneelin-otsake
        [:h3 "Renderöity esikatselu"]]
       [ui/tilaviesti {:tila :virhe
                       :viesti "Esikatselua ei renderöidä, koska lähde ei ole kelvollinen."
                       :data-cy "ui-simulaattori-esikatselu-virhe"}]])))

(defn sivu [koko-levea?]
  (r/with-let [valinta (r/atom :hoito)
               tila (r/atom :normaali)
               sivutila (r/atom :normaali)
               arvot (r/atom {})]
    (let [tila-atomi {:valinta valinta :tila tila :sivutila sivutila}
          tila-atomi (assoc tila-atomi :arvot arvot)
          valittu (esimerkkisivut/hae @valittu-esimerkki)]
      [:main {:data-cy "ui-komponenttien-sivusimulaattori"}
       [:header
        [:p "Deklaratiivinen näkymä"]
        [:h2 "Sivusimulaattori"]
        [:p (or (:kuvaus valittu)
                "Muokkaa omaa EDN-lähdettä ja tarkista sen validointi.")]]
       [ui/pino {:data-cy "ui-simulaattori"}
        [:div.ui-simulaattori-tyokalurivi
         [sivutilavalinta sivutila]
         [koko-levea-tila-nappi koko-levea?]]
        [:div.ui-simulaattori-tyopoyta {:data-cy "ui-simulaattori-tyopoyta"}
         [puu tila-atomi]
         [validointi]]
        (when-not @koko-levea?
          [lahde])
        (if (= :onnistui @tila)
          [ui/tilaviesti {:tila :onnistui
                          :viesti "Muutokset ovat päivittyneet esikatseluun."
                          :data-cy "ui-simulaattori-tila"}]
          [:p.ui-simulaattori-tila {:data-cy "ui-simulaattori-tila"}
           "Valitse arvo ja tarkista renderöity tulos."])]])))
