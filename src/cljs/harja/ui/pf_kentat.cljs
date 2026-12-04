(ns harja.ui.pf-kentat
  "PatternFly-lomakekentät Harjan nykyisellä numeron jäsennyksellä."
  (:require [reagent.core :as r]
            [patternfly.react]

            [harja.ui.kentat :as kentat]))

(def ^:private tekstisyote
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "TextInput")))
(def ^:private valintaruutukomponentti
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "Checkbox")))
(def ^:private lomakeryhma
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "FormGroup")))
(def ^:private aputeksti
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "HelperText")))
(def ^:private aputekstin-osa
  (r/adapt-react-class (aget (aget js/window "PatternFlyReact") "HelperTextItem")))

(defn- numerosyotteen-esitys
  [[_ {:keys [on-change on-blur on-focus on-key-down disabled auto-complete] :as ominaisuudet}]
   {:keys [virhe? muokattu? veda-oikealle? aria-describedby]}]
  [tekstisyote
   (merge
     (select-keys ominaisuudet [:id :value :type :placeholder :size :aria-label :data-cy])
     {:isDisabled (boolean disabled)
      :validated (if (and muokattu? virhe?) "error" "default")
      :style (when veda-oikealle? {:textAlign "end"})
      :aria-describedby aria-describedby
      :autoComplete auto-complete
      :onChange (fn [tapahtuma _] (on-change tapahtuma))
      :onBlur on-blur
      :onFocus on-focus
      :onKeyDown on-key-down})])

(defn eurokentta [asetukset arvo]
  [kentat/numerokentta
   (kentat/eurokentta-asetukset
     (assoc asetukset :syotteen-esitys numerosyotteen-esitys :vayla-tyyli? false))
   arvo])

(defn otsikollinen-eurokentta
  [{:keys [otsikko alaotsikko kentta-params arvo-atom]}]
  (let [kentta-id (:elementin-id kentta-params)
        aputekstin-id (str kentta-id "-aputeksti")]
    [lomakeryhma {:label otsikko :fieldId kentta-id}
     [eurokentta (cond-> kentta-params
                   alaotsikko (assoc :aria-describedby aputekstin-id))
      arvo-atom]
     (when alaotsikko
       [aputeksti {:id aputekstin-id}
        [aputekstin-osa alaotsikko]])]))

(defn valintaruutu [{:keys [teksti disabled? input-id]} arvo]
  [valintaruutukomponentti {:id input-id
                            :label teksti
                            :isLabelWrapped true
                            :isDisabled (boolean disabled?)
                            :isChecked (boolean @arvo)
                            :onChange (fn [_ valittu?] (reset! arvo valittu?))}])
