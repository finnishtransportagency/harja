(ns harja.domain.ajastukset
  (:require [clojure.spec.alpha :as s]))

(s/def ::id pos-int?)
(s/def ::kaynnistetty inst?)
(s/def ::valmistunut (s/nilable inst?))
(s/def ::kasitelty-maara (s/nilable nat-int?))
(s/def ::onnistunut (s/nilable boolean?))
(s/def ::virheviesti (s/nilable string?))
;; Ajolokin tila on merkkijono, vaikka ajonaikainen tila on avainsana.
(s/def ::tila
  #{"aloitettu" "kaynnissa" "budjetti-taynna" "pysaytetty" "valmis" "virhe"})
(s/def ::rajaus map?)
(s/def ::virhe-tiedot (s/nilable map?))

(def +minimi-aikabudjetti-sekunteina+ 60)
(def +maksimi-aikabudjetti-sekunteina+ (* 24 60 60))

(s/def ::maksimikesto-sekunteina
  (s/and int?
    #(<= harja.domain.ajastukset/+minimi-aikabudjetti-sekunteina+
         %
         harja.domain.ajastukset/+maksimi-aikabudjetti-sekunteina+)))

(def +historiatayton-kohteet+
  [{:id :kaikki :nimi "Kaikki"}
   {:id :urakka :nimi "Urakka"}
   {:id :elinvoimakeskus :nimi "Elinvoimakeskus"}])

(def +kaikki-hoitovuodet+ :kaikki-hoitovuodet)

(defn historiatayton-hoitovuodet
  [kohde valittu-urakka-id valittu-evk-id urakat]
  (->> urakat
    (filter
      (fn [urakka]
        (case kohde
          :urakka (= valittu-urakka-id (:id urakka))
          :elinvoimakeskus (= valittu-evk-id (:evk-id urakka))
          true)))
    (mapcat :hoitovuodet)
    distinct
    sort
    vec))

(defn historiatayton-rajaus-valmis?
  [kohde valittu-urakka-id valittu-evk-id]
  (case kohde
    :urakka (pos-int? valittu-urakka-id)
    :elinvoimakeskus (pos-int? valittu-evk-id)
    :kaikki true
    false))

(defn historiatayton-maksimiaika-kelvollinen?
  [minimiaika maksimiaika valittu-aika]
  (and (some? valittu-aika)
    (<= minimiaika valittu-aika maksimiaika)))

(defn historiatayton-kaynnissa? [viimeisin-ajo]
  (contains? #{"aloitettu" "kaynnissa"}
    (some-> viimeisin-ajo :tila name)))

(defn historiatayton-virhe [viimeisin-ajo]
  (let [{:keys [urakka-id jakso-alku jakso-loppu]}
        (get-in viimeisin-ajo [:virhe-tiedot :tyoyksikko])
        aikakatkaisu? (= "aikakatkaisu" (get-in viimeisin-ajo [:virhe-tiedot :syy]))]
    (when urakka-id
      (str "Virhe urakassa " urakka-id
        ", jaksolla " jakso-alku " – " jakso-loppu "."
        (when aikakatkaisu?
          " Jakson laskenta ylitti aikarajan ja keskeytettiin.")))))
