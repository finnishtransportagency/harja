(ns harja.ui.patternfly
  "PatternFlyn React-komponentit ja Harjan yhteiset esitystavat."
  (:require [reagent.core :as r]
            [patternfly.react]))

(defn- komponentti [nimi]
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") nimi)))

(def ^:private korttikomponentti (komponentti "Card"))
(def kortin-otsake (komponentti "CardHeader"))
(def kortin-nimi (komponentti "CardTitle"))
(def kortin-sisalto (komponentti "CardBody"))
(def kortin-alatunniste (komponentti "CardFooter"))
(def kortin-avautuva-sisalto (komponentti "CardExpandableContent"))
(def otsikko (komponentti "Title"))
(def sisalto (komponentti "Content"))
(def painike (komponentti "Button"))
(def merkinta (komponentti "Label"))
(def erotin (komponentti "Divider"))
(def ^:private pinokomponentti (komponentti "Stack"))
(def pinon-osa (komponentti "StackItem"))
(def ruudukko (komponentti "Grid"))
(def ruutu (komponentti "GridItem"))
(def osio (komponentti "PageSection"))
(def lomake (komponentti "Form"))
(def ponnahdusikkuna (komponentti "Popover"))
(def ^:private modaalikomponentti (komponentti "Modal"))
(def modaalin-otsake (komponentti "ModalHeader"))
(def modaalin-sisalto (komponentti "ModalBody"))
(def modaalin-toiminnot (komponentti "ModalFooter"))
(def lataus (komponentti "Spinner"))
(def jousto (komponentti "Flex"))
(def jouston-osa (komponentti "FlexItem"))
(def ^:private valintakomponentti (komponentti "Select"))
(def ^:private valintalista (komponentti "SelectList"))
(def ^:private valinnan-vaihtoehto (komponentti "SelectOption"))
(def ^:private valintapainike (komponentti "MenuToggle"))
(def ^:private ilmoituskomponentti (komponentti "Alert"))
(def ^:private ilmoituksen-sulkemispainike (komponentti "AlertActionCloseButton"))
(def ^:private kuvauslista (komponentti "DescriptionList"))
(def ^:private kuvausryhma (komponentti "DescriptionListGroup"))
(def ^:private kuvaustermi (komponentti "DescriptionListTerm"))
(def ^:private kuvausarvo (komponentti "DescriptionListDescription"))

(defn kortti [asetukset & lapset]
  (into [korttikomponentti (merge {:isGlass true} asetukset)] lapset))

(defn pino
  "Sisällön korkuinen pino myös sisäkkäisissä ruudukoissa."
  [asetukset & lapset]
  (into [pinokomponentti
         (update asetukset :className #(str "pf-v6-u-h-auto" (when % (str " " %))))]
    lapset))

(defn modaali [asetukset & lapset]
  (into [modaalikomponentti
         (update asetukset :className
           #(str "harja-pf-nakyma pf-v6-u-font-family-text pf-v6-u-font-size-md pf-v6-u-text-color-regular"
              (when % (str " " %))))]
    lapset))

(defn yksittaisvalinta [_]
  (let [avoin? (r/atom false)]
    (fn [{:keys [id valinta vaihtoehdot muotoile valitse! disabled? aria-label data-cy]}]
      [valintakomponentti
       {:selected valinta
        :isOpen @avoin?
        :aria-label aria-label
        :shouldFocusFirstItemOnOpen true
        :shouldFocusToggleOnSelect true
        :onOpenChange #(reset! avoin? %)
        :onSelect (fn [_ arvo]
                    (reset! avoin? false)
                    (valitse! arvo))
        :toggle (fn [nappi]
                  (r/as-element
                    ^{:key id}
                    [valintapainike {:id id
                                     :ref nappi
                                     :isFullWidth true
                                     :isExpanded @avoin?
                                     :isDisabled disabled?
                                     :aria-label aria-label
                                     :data-cy data-cy
                                     :onClick #(swap! avoin? not)}
                     (muotoile valinta)]))}
       ^{:key "vaihtoehdot"}
       [valintalista {:className "pf-v6-u-m-0 pf-v6-u-p-0"}
        (for [arvo vaihtoehdot]
          ^{:key arvo}
          [valinnan-vaihtoehto {:value arvo :isSelected (= arvo valinta)}
           (muotoile arvo)])]])))

(defn- react-sisalto [sisalto]
  (if (vector? sisalto)
    (r/as-element (vary-meta sisalto assoc :key "sisalto"))
    sisalto))

(defn toimintopainike
  ([tyyppi teksti toiminto] (toimintopainike tyyppi teksti toiminto {}))
  ([tyyppi teksti toiminto {:keys [ikoni disabled] :as asetukset}]
   [painike (-> asetukset
              (dissoc :ikoni :disabled)
              (assoc :variant tyyppi
                :type "button"
                :isDisabled (boolean disabled)
                :onClick toiminto
                :icon (when ikoni (react-sisalto ikoni))))
    teksti]))

(defn ilmoitus [_tyyppi _otsikko _sisalto & _]
  (let [suljettu? (r/atom false)]
    (fn [tyyppi otsikko sisalto & [{:keys [suljettava?]}]]
      (when-not @suljettu?
        [ilmoituskomponentti
         (cond-> {:variant tyyppi
                  :variantLabel (case tyyppi
                                  "info" "Tieto"
                                  "warning" "Varoitus"
                                  "danger" "Virhe"
                                  "success" "Onnistui"
                                  "Ilmoitus")
                  :isInline true
                  :title (react-sisalto otsikko)
                  :component "h3"}
           suljettava?
           (assoc :actionClose
             (r/as-element
               [ilmoituksen-sulkemispainike {:aria-label "Sulje ilmoitus"
                                             :onClose #(reset! suljettu? true)}])))
         (when sisalto
           (if (and (coll? sisalto) (every? string? sisalto))
             [:ul.pf-v6-c-list
              (map-indexed (fn [i teksti] ^{:key i} [:li teksti]) sisalto)]
             sisalto))]))))

(defn tietorivi
  "Tiivis nimi–arvo-pari. Arvo voi sisältää myös lomakekentän tai linkin."
  ([nimi arvo] (tietorivi nimi arvo {}))
  ([nimi arvo {:keys [vahva? sisennetty?]}]
   [kuvauslista {:isHorizontal true :isCompact true
                 :className "pf-v6-u-my-0 pf-v6-u-py-xs"}
    [kuvausryhma {:className "pf-v6-l-flex pf-m-nowrap pf-m-space-items-md"}
     [kuvaustermi {:className (str "pf-m-flex-1 "
                                (if vahva? "pf-v6-u-font-weight-bold" "pf-v6-u-font-weight-normal")
                                (when sisennetty? " pf-v6-u-pl-sm"))}
      nimi]
     [kuvausarvo {:className (str "pf-v6-u-m-0 pf-v6-u-text-nowrap"
                               (when vahva? " pf-v6-u-font-weight-bold"))}
      arvo]]]))
