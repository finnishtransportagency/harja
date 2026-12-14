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
(defonce ^:private syote (r/atom (esimerkin-teksti oletusesimerkki)))

(defonce ^:private formaatti (r/atom :edn))

(defn- lue-json
  "Validoi JSON-syötteen design-sopimuksella. Palauttaa {:puu ...} tai {:koneelliset-virheet [...]}."
  [teksti]
  (let [{:keys [virheet puu]} (design-sopimus/tarkista teksti)]
    (if (seq virheet)
      {:koneelliset-virheet virheet}
      {:puu puu})))

(defn- lue-syote
  "Lukee syötteen datana. Palauttaa {:puu ...}, {:virhe teksti} tai {:koneelliset-virheet [...]}."
  [teksti]
  (cond
    (str/blank? teksti)
    {:virhe "Syöte on tyhjä. Lisää komponenttisolmuja tai palauta esimerkki."}

    (= :json @formaatti)
    (lue-json teksti)

    :else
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

(defn- json-tekstina [puu]
  (.stringify js/JSON
              (clj->js {"formaattiversio" tokenit/formaattiversio
                        "julkaisuversio" tokenit/julkaisuversio
                        "puu" (design-sopimus/edn->json puu)})
              nil 2))

(defn- vaihda-formaatti!
  "Muuntaa kelvollisen lähteen toiseen formaattiin. Kelvoton lähde jää sellaisenaan."
  [uusi]
  (let [{:keys [puu]} @luettu-syote]
    (when (and (not= uusi @formaatti) puu)
      (reset! syote (if (= :json uusi) (json-tekstina puu) (puu-tekstina puu))))
    (reset! formaatti uusi)))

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
      (reset! syote (esimerkin-teksti esimerkki-id))
      (reset! formaatti :edn))))

(defn- syotekentta
  "Poikkeus: raaka textarea. Shared tekstialue (`kentat/tee-kentta :text`) katkaisee muutokset
  oletuksena 256 merkkiin eikä tue `:data-cy`-asetusta, joten EDN-lähde ei mahdu siihen."
  []
  [ui/pino {:vali :pieni}
   [ui/vaaka {:vali :pieni}
    [napit/nappi "EDN" #(vaihda-formaatti! :edn)
     {:variantti (if (= :edn @formaatti) :ensisijainen :toissijainen)
      :data-cy "ui-simulaattori-formaatti-edn"}]
    [napit/nappi "JSON" #(vaihda-formaatti! :json)
     {:variantti (if (= :json @formaatti) :ensisijainen :toissijainen)
      :data-cy "ui-simulaattori-formaatti-json"}]]
   [:label {:for "ui-simulaattori-syote"} (if (= :json @formaatti) "JSON-lähde" "EDN-lähde")]
   [:textarea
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
    [ui/kortti {:id "ui-simulaattori-lahde"
                :data-cy "ui-simulaattori-lahde"
                :otsikko "Deklaratiivinen lähde"
                :kuvaus "Tämä rakennemalli annetaan validoinnille ja rendererille."
                :merkki {:teksti "Data"}}
     [ui/tekstirooli {:teksti "Syöte" :tyyli :alaotsikko}]
     [syotekentta]
     (when (and puu (not virhe))
       [ui/pino {:vali :pieni}
        [ui/koodi {:teksti (pr-str puu)}]
        (when (sopimus/kelvollinen? puu)
          [ui/pino {:vali :pieni}
           [ui/tekstirooli {:teksti "Komponenttipuu" :tyyli :alaotsikko}]
           [ui/puu {:solmut (puu-solmut puu)
                    :data-cy "ui-simulaattori-puu"}]])])]))

(defn- solmun-sisalto [solmu tila]
  (if-let [renderoi (rekisterointi/renderoi (:komponentti solmu))]
    (renderoi solmu tila #(solmun-sisalto % tila))
    [ui/tilaviesti {:tila :virhe
                    :viesti (str "Komponenttia ei voi renderöidä: " (:komponentti solmu))}]))

(defn- validointi []
  (let [{:keys [puu virhe koneelliset-virheet]} @luettu-syote
        virheet (cond
                  virhe [virhe]
                  koneelliset-virheet (map-indexed
                                        (fn [i {:keys [koodi polku viesti korjaus]}]
                                          {:indeksi i
                                           :teksti (str (name koodi) " " (if (str/blank? polku) "/" polku) ": " viesti
                                                        (when korjaus (str " Korjaus: " korjaus)))})
                                        koneelliset-virheet)
                  :else (sopimus/virheet puu))]
    (if (seq virheet)
      [ui/laatikko {:savy :virhe :reuna :virhe :data-cy "ui-simulaattori-validointi"}
       [ui/pino {:vali :pieni :data-cy "ui-simulaattori-virheet"}
        [ui/tekstirooli {:teksti "Validointi epäonnistui" :tyyli :alaotsikko}]
        (map-indexed
          (fn [i virhe]
            ^{:key i} [ui/tilaviesti {:tila :virhe
                                      :viesti (if (map? virhe) (:teksti virhe) virhe)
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
    (if (and (nil? virhe) (some? puu) (sopimus/kelvollinen? puu))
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
             ^{:key indeksi} [solmun-sisalto solmu tila])))]
      [ui/kortti {:id "ui-simulaattori-esikatselu"
                  :data-cy "ui-simulaattori-esikatselu"
                  :otsikko "Renderöity esikatselu"}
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
                            :data-cy "ui-simulaattori-tila"}])]]])))
