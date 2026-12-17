(ns harja.ui.napit
  (:require [clojure.string :as str]
            [harja.ui.ikonit :as ikonit]
            [harja.ui.viesti :as viesti]
            [harja.ui.modal :as modal]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.yleiset :as y]
            [goog.events.EventType :as EventType]
            [reagent.core :refer [atom] :as r]
            [reagent.dom :as rdom]
            [harja.asiakas.kommunikaatio :as k]
            [harja.loki :refer [log]]

            [cljs.core.async :refer [<!]]
            [harja.ui.komponentti :as komp]
            [harja.ui.dom :as dom]
            [harja.loki :as loki]
            [harja.ui.yleiset :as yleiset])
  (:require-macros [cljs.core.async.macros :refer [go]]))

(defn palvelinkutsu-nappi
  [teksti kysely asetukset]
  "Nappi, jonka painaminen laukaisee palvelukutsun.

  Kyselyn pitää olla funktio, joka palauttaa kanavan.

  Asetukset ovat valinnaisia. Mahdolliset arvot ja niiden oletusarvot ovat:
  - luokka (nappi-ensisijainen)
  - virheviesti (Virhe tapahtui)
  - title. Asetetaan buttonin titleksi. Älä ylikäytä.
  https://www.paciellogroup.com/blog/2012/01/html5-accessibility-chops-title-attribute-use-and-abuse/

  - ikoni. Oletuksena haetaan luokan perusteella, mutta on mahdollista antaa myös itse.
  - virheen-esitystapa, joko :modal tai :flash
    * Nappi käyttää harja.ui.yleiset/modalia ja viestia

  - suljettava-virhe? (false)
    * Jos virhe on suljettava, annetaan inline viestille oikeaan yläkulmaan rasti.
    * Oletuksena viestit suljetaan aina, kun tätä nappia painetaan uudelleen
  - disabled (false)
    * jos true, nappi on disabloitu aina
  - id. button elementin DOM id

  Napille voi callbackeja asetuksissa:
  - kun-valmis: kutsutaan AINA jos annettu. Kutsutaan ENSIMMÄISENÄ!
  - kun-virhe: kutsutaan, kun palvelinkutsu epäonnistuu
  - kun-onnistuu: kutsutaan, kun palvelinkutsu onnistuu."

  (let [kysely-kaynnissa? (atom false)
        nayta-virheviesti? (atom false)]
    (fn [teksti kysely asetukset]
      (let [luokka (if (nil? (:luokka asetukset)) "nappi-ensisijainen" (name (:luokka asetukset)))
            ikoni (:ikoni asetukset)
            virheviestin-nayttoaika (:virheviestin-nayttoaika asetukset)
            virheviesti (or (:virheviesti asetukset) "Virhe tapahtui.")
            virheen-esitystapa (case (:virheen-esitystapa asetukset)
                                 :modal :modal
                                 :flash :flash
                                 :flash)
            suljettava-virhe? (or (:suljettava-virhe? asetukset) false)
            sulkemisfunktio #(reset! nayta-virheviesti? false)
            asetukset-nayta-virheviesti? (get asetukset :nayta-virheviesti? true)
            kun-valmis (:kun-valmis asetukset)
            kun-virhe (:kun-virhe asetukset)
            kun-onnistuu (:kun-onnistuu asetukset)
            data-cy (:data-cy asetukset)]

        [:span
         [:button
          (merge
            {:id       (:id asetukset)
             :disabled (or @kysely-kaynnissa? (:disabled asetukset))
             :class    (if (or @kysely-kaynnissa? (:disabled asetukset))
                         (str luokka " disabled")
                         luokka)
             :on-click #(do
                          (.preventDefault %)
                          (.stopPropagation %)
                          (reset! kysely-kaynnissa? true)
                          (reset! nayta-virheviesti? false)
                          (go (let [tulos (<! (kysely))]
                                (reset! kysely-kaynnissa? false)
                                (when kun-valmis (kun-valmis tulos))
                                (if (not (k/virhe? tulos))
                                  (when kun-onnistuu
                                    (kun-onnistuu tulos))
                                  (do
                                    (log "VIRHE PALVELINKUTSUSSA!" (pr-str tulos))
                                    (reset! nayta-virheviesti? true)
                                    (when kun-virhe (kun-virhe tulos)))))))
             :title    (:title asetukset)}
            (when data-cy
              {:data-cy data-cy}))

          (if (and @kysely-kaynnissa? ikoni) [y/ajax-loader nil {:luokka (:ajax-luokka asetukset)}] ikoni) (when ikoni (str " ")) teksti]
         (when (and @nayta-virheviesti? asetukset-nayta-virheviesti?)
           (case virheen-esitystapa
             :flash (do
                      (viesti/nayta! virheviesti :warning (or virheviestin-nayttoaika
                                                              viesti/viestin-nayttoaika-keskipitka))
                      (sulkemisfunktio)
                      nil)
             :modal (do (modal/nayta! {:otsikko "Virhe tapahtui" :sulje sulkemisfunktio} virheviesti) nil)))]))))

(defn nappi
  "Yleinen nappikomponentti, jota voi muokata optioilla.
   Yleensä kannattaa tämän sijaan käyttää tarkemmin määriteltyjä nappeja.

   Optiot:
   ikoninappi?                Jos true, nappi piirretään pienenä ja siihen mahtuu yksi ikoni
   disabled                   boolean. Jos true, nappi on disabloitu.
   luokka                     Luokka napille (string, erota välilyönnillä jos useita).
   variantti                  Valitsee napin tyylin :nappivariantti-sanastosta
                              Ilman varianttia nappi käyttää aiempaa tyyliään
   ikoni                      Nappiin piirrettävä ikonikomponentti.
   sticky?                    Jos true, nappi naulataan selaimen yläreunaan scrollatessa alas.
   title                      Nappiin liitettävä title-teksti (tooltip)
   style                      Nappiin liitettävä style
   tallennus-kaynnissa?       Jos true, piirretään ajax-loader.
   aria-pressed               Kertoo ruudunlukijalle, onko nappi valittu
   data-cy                   data-cy tunniste helpompaan e2e testaukseen.

   Näitä käytetään alemmissa tarkemmin määritellyissä napeissa alla
   vayla-tyyli?               Käyttää tuoreempaa Väylä-tyyliä
   teksti-nappi?              Tekstimuotoinen ei borderia tai taustaa -nappi"
  ([teksti toiminto] (nappi teksti toiminto {}))
  ([teksti toiminto {:keys [disabled luokka ikoni tallennus-kaynnissa? data-attributes
                            sticky? ikoninappi? title style ikoni-oikealle? aria-label data-cy] :as optiot}]
   (let [naulattu? (atom false)
         disabled? (atom disabled)
         napin-etaisyys-ylareunaan (atom nil)
         maarita-sticky! (fn []
                           (if (and
                                 sticky?
                                 (not @disabled?)
                                 (> (dom/scroll-sijainti-ylareunaan) (+ @napin-etaisyys-ylareunaan 20)))
                             (reset! naulattu? true)
                             (reset! naulattu? false)))
         kasittele-scroll-event (fn [this _]
                                  (maarita-sticky!))
         kasittele-resize-event (fn [this _]
                                  (maarita-sticky!))]
     (komp/luo
       (when sticky?
         (komp/dom-kuuntelija js/window
                              EventType/SCROLL kasittele-scroll-event
                              EventType/RESIZE kasittele-resize-event))
       (when sticky?
         (komp/kun-muuttuu (fn [_ _ {:keys [disabled] :as optiot}]
                             (reset! disabled? disabled)
                             (maarita-sticky!))))
       (when sticky?
         (komp/piirretty #(reset! napin-etaisyys-ylareunaan
                                  (dom/elementin-etaisyys-dokumentin-ylareunaan
                                    (rdom/dom-node %)))))
       (fn [teksti toiminto {:keys [disabled luokka variantti ikoni tallennus-kaynnissa? toiminto-args data-attributes tabindex type
                                    ikoni-oikealle? esta-prevent-default? aria-pressed] :as optiot}]
         [:button
          (merge
            {:class     (str (when disabled "disabled ")
                             (when @naulattu? "nappi-naulattu ")
                             (when ikoninappi? "nappi-ikoni ")
                             (when variantti
                               (str (sanasto/nappi-luokka variantti) " "))
                             luokka)
             :tab-index tabindex
             ;; false pitää välittää, jotta ruudunlukija voi kertoa, ettei nappia ole valittu
             :aria-pressed (when (some? aria-pressed) (str aria-pressed))
             :aria-label (or aria-label
                           teksti)
             :data-cy data-cy
             :disabled  disabled
             :style     style
             :title     title
             :type      (or type
                          "button")
             :on-click  #(do
                           (when-not esta-prevent-default?
                             (.preventDefault %)
                             (.stopPropagation %))
                           (apply toiminto toiminto-args))}
            (when (and data-attributes (every? #(and (keyword? %)
                                                     (re-find #"^data-" (name %)))
                                               (keys data-attributes)))
              data-attributes))
          (when tallennus-kaynnissa?
            [y/ajax-loader nil {:luokka "poista-ajax-loader-valistykset"}])
          (when tallennus-kaynnissa?
            " ")

          (if (and ikoni
                   (not tallennus-kaynnissa?))
            (if (str/blank? teksti)
              ikoni
              (if ikoni-oikealle?
                [ikonit/teksti-ja-ikoni teksti ikoni]
                [ikonit/ikoni-ja-teksti ikoni teksti]))
            teksti)])))))

(defn harmaa
  ([toiminto] (harmaa "Unohdit laittaa tekstin" toiminto {}))
  ([teksti toiminto] (harmaa teksti toiminto {}))
  ([teksti toiminto {:keys [luokka ikoni valittu?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            (into {}
                                  (filter second
                                          {:luokka
                                           (str
                                             (when valittu? "valittu ")
                                             " " luokka)
                                           :ikoni  ikoni})))]))

(defn kotiin
  ([toiminto] (kotiin "Kotiin" toiminto {}))
  ([teksti toiminto] (kotiin teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka (str
                                       (cond
                                         (and vayla-tyyli?
                                              teksti-nappi?) "button-secondary-text"
                                         vayla-tyyli? "button-secondary-default"
                                         :else "nappi-toissijainen") " " luokka)
                             :ikoni  (ikonit/harja-icon-navigation-home)})]))

(defn ylos
  ([toiminto] (ylos "Ylös" toiminto {}))
  ([teksti toiminto] (ylos teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka (str
                                       (cond
                                         (and vayla-tyyli?
                                              teksti-nappi?) "button-secondary-text"
                                         vayla-tyyli? "button-secondary-default"
                                         :else "nappi-toissijainen") " " luokka)
                             :ikoni  (ikonit/livicon-chevron-up)})]))

(defn alas
  ([toiminto] (alas "Alas" toiminto {}))
  ([teksti toiminto] (alas teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka (str
                                       (cond
                                         (and vayla-tyyli?
                                              teksti-nappi?) "button-secondary-text"
                                         vayla-tyyli? "button-secondary-default"
                                         :else "nappi-ensisijainen") " " luokka)
                             :ikoni  (ikonit/livicon-chevron-down)})]))

(defn takaisin
  ([toiminto] (takaisin "Takaisin" toiminto {}))
  ([teksti toiminto] (takaisin teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka (str
                                       (cond
                                         (and vayla-tyyli?
                                              teksti-nappi?) "button-secondary-text"
                                         vayla-tyyli? "button-secondary-default"
                                         :else "nappi-toissijainen") " " luokka)
                             :ikoni  (ikonit/livicon-chevron-left)})]))

(defn uusi
  ([toiminto] (uusi "Uusi" toiminto {}))
  ([teksti toiminto] (uusi teksti toiminto {}))
  ([teksti toiminto {:keys [luokka disabled vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka   (str (cond
                                              (and vayla-tyyli?
                                                   teksti-nappi?) "button-primary-text"
                                              vayla-tyyli? "button-primary-default"
                                              :else "nappi-ensisijainen") " " luokka)
                             :ikoni    (ikonit/livicon-plus)
                             :disabled disabled})]))

(defn hyvaksy
  ([toiminto] (hyvaksy "OK" toiminto {}))
  ([teksti toiminto] (hyvaksy teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka (str (cond
                                            (and vayla-tyyli?
                                                 teksti-nappi?) "button-positive-text"
                                            vayla-tyyli? "button-positive-default"
                                            :else "nappi-ensisijainen") " " luokka)})]))

(defn peruuta
  ([toiminto] (peruuta "Peruuta" toiminto {}))
  ([teksti toiminto] (peruuta teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka (str (cond
                                            (and vayla-tyyli?
                                                 teksti-nappi?) "button-negative-text"
                                            vayla-tyyli? "button-negative-default"
                                            :else "nappi-toissijainen") " " luokka)})]))

(defn yleinen
  "Hyödynnä tätä, mikäli valmiista napeista mikään ei oikein osu tarpeeseen."
  ([teksti tyyppi toiminto] (yleinen teksti tyyppi toiminto {}))
  ([teksti tyyppi toiminto {:keys [disabled luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka   (case tyyppi
                                         :ensisijainen (str (cond
                                                              (and vayla-tyyli?
                                                                   teksti-nappi?) "button-primary-text"
                                                              vayla-tyyli? "button-primary-default"
                                                              :else "nappi-ensisijainen") " " luokka)
                                         :toissijainen (str (cond
                                                              (and vayla-tyyli?
                                                                   teksti-nappi?) "button-secondary-text"
                                                              vayla-tyyli? "button-secondary-default"
                                                              :else "nappi-toissijainen") " " luokka))
                             :disabled disabled})]))

(defn yleinen-ensisijainen
  ([teksti toiminto] (yleinen-ensisijainen teksti toiminto {}))
  ([teksti toiminto {:keys [disabled luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka   (str (cond
                                              (and vayla-tyyli?
                                                   teksti-nappi?) "button-primary-text"
                                              vayla-tyyli? "button-primary-default"
                                              :else "nappi-ensisijainen") " " luokka)
                             :disabled disabled})]))

(defn yleinen-toissijainen
  ([teksti toiminto] (yleinen-toissijainen teksti toiminto {}))
  ([teksti toiminto {:keys [disabled luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka (str (cond
                                            (and vayla-tyyli?
                                                 teksti-nappi?) "button-secondary-text"
                                            vayla-tyyli? "button-secondary-default"
                                            :else "nappi-toissijainen") " " luokka)
                             :disabled disabled})]))

(defn yleinen-reunaton
  ([teksti toiminto] (yleinen-reunaton teksti toiminto {}))
  ([teksti toiminto {:keys [luokka] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka (str "nappi-reunaton" " " luokka)})]))

(defn kielteinen
  ([teksti toiminto] (kielteinen teksti toiminto {}))
  ([teksti toiminto {:keys [disabled luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka   (str (cond
                                              (and vayla-tyyli?
                                                   teksti-nappi?) "button-negative-text"
                                              vayla-tyyli? "button-negative-default"
                                              :else "nappi-kielteinen") " " luokka)
                             :disabled disabled})]))

(defn sulje
  ([toiminto] (yleinen-toissijainen "Sulje" toiminto {}))
  ([teksti toiminto] (yleinen-toissijainen teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi? ei-ikonia?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka (str (cond
                                            (and vayla-tyyli?
                                                 teksti-nappi?) "button-secondary-text"
                                            vayla-tyyli? "button-secondary-default"
                                            :else "nappi-toissijainen") " " luokka)
                             :ikoni (when-not ei-ikonia? (ikonit/sulje))})]))

(defn tallenna
  ([toiminto] (tallenna "Tallenna" toiminto {}))
  ([teksti toiminto] (tallenna teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi? data-cy] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:aria-label (or (:aria-label optiot) "Tallenna")
                             :data-cy (or data-cy "Tallenna-nappi")
                             :luokka (str (cond (and vayla-tyyli?
                                                     teksti-nappi?) "button-primary-text"
                                                vayla-tyyli? "button-primary-default"
                                                :else "nappi-ensisijainen") " " luokka)})]))

(defn kumoa
  ([teksti toiminto] (kumoa teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:ikoni  (ikonit/kumoa)
                             :luokka (str (cond
                                            (and vayla-tyyli?
                                                 teksti-nappi?) "button-secondary-text"
                                            vayla-tyyli? "button-secondary-default"
                                            :else "nappi-toissijainen") " " luokka)})]))

;; cyclic dependencies modal-napit-model.. siksi toteutus ikonitns:sään
(def sulje-ruksi ikonit/sulje-ruksi)

(defn poista
  ([teksti toiminto] (poista teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:aria-label "Poista"
                             :tooltip (or (:tooltip optiot) "Poista rivi")
                             :luokka (str (cond
                                            (and
                                              vayla-tyyli?
                                              teksti-nappi?) "button-negative-text"
                                            vayla-tyyli? "button-negative-default"
                                            :else "nappi-kielteinen") " " luokka)
                             :ikoni (ikonit/livicon-trash)})]))

(defn tarkasta
  ([teksti toiminto] (tarkasta teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka (str (cond
                                            (and vayla-tyyli?
                                                 teksti-nappi?) "button-secondary-text"
                                            vayla-tyyli? "button-secondary-default"
                                            :else "nappi-toissijainen") " " luokka)
                             :ikoni  (ikonit/eye-open)})]))

(defn muokkaa
  ([teksti toiminto] (muokkaa teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka (str (cond
                                            (and vayla-tyyli?
                                                 teksti-nappi?) "button-secondary-text"
                                            vayla-tyyli? "button-secondary-default"
                                            :else "nappi-toissijainen") " " luokka)
                             :ikoni  (ikonit/livicon-pen)})]))

(defn avaa
  ([teksti toiminto] (avaa teksti toiminto {}))
  ([teksti toiminto {:keys [luokka vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka (str (cond
                                            (and vayla-tyyli?
                                                 teksti-nappi?) "button-secondary-text"
                                            vayla-tyyli? "button-secondary-default"
                                            :else "nappi-toissijainen") " " luokka)
                             :ikoni  (ikonit/eye-open)})]))

(defn laheta
  ([teksti toiminto] (laheta teksti toiminto {}))
  ([teksti toiminto {:keys [luokka disabled vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka   (str (cond
                                              (and vayla-tyyli?
                                                   teksti-nappi?) "button-primary-text"
                                              vayla-tyyli? "button-primary-default"
                                              :else "nappi-ensisijainen") " " luokka)
                             :ikoni    (ikonit/livicon-upload)
                             :disabled disabled})]))
(defn lataa
  ([teksti toiminto] (laheta teksti toiminto {}))
  ([teksti toiminto {:keys [luokka disabled vayla-tyyli? teksti-nappi?] :as optiot}]
   [nappi teksti toiminto (merge
                            optiot
                            {:luokka   (str (cond
                                              (and vayla-tyyli?
                                                   teksti-nappi?) "button-primary-text"
                                              vayla-tyyli? "button-primary-default"
                                              :else "nappi-ensisijainen") " " luokka)
                             :ikoni    (ikonit/livicon-download)
                             :disabled disabled})]))

;; POT-lomakkeen ja päällystyskohdeluettelon käyttämiä nappeja
(defn nappi-hover-vihjeella
  [{:keys [ikoni disabled? toiminto toiminto-args hover-txt data-attributes wrapper-luokka]}]
  [yleiset/wrap-if true
   [yleiset/tooltip {:wrapper-luokka wrapper-luokka} :% hover-txt]
   [yleinen-ensisijainen ""
    toiminto
    {:ikoni ikoni
     :disabled disabled?
     :luokka "napiton-nappi btn-xs"
     :toiminto-args toiminto-args
     :data-attributes data-attributes}]])
