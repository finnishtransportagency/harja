(ns harja.ui.ajon-hallinta
    (:require [harja.ui.napit :as napit]))

(defn- tila-avain [tila]
       (if (keyword? tila) tila (keyword tila)))

(defn tila
      [{:keys [data-cy tila kaynnissa? ei-tehty-teksti]}]
      [:div {:data-cy data-cy}
       (if kaynnissa?
           "Ajo käynnissä"
           (case (tila-avain tila)
                 nil (or ei-tehty-teksti "Ajoa ei ole vielä tehty")
                 :aloitettu "Ajo aloitettu"
                 :kaynnissa "Ajo käynnissä"
                 :budjetti-taynna "Aikabudjetti täynnä"
                 :pysaytetty "Ajo pysäytetty"
                 :pysaytys-pyydetty "Pysäytystä odotetaan"
                 :valmis "Valmis"
                 :ok "Onnistui"
                 :virhe "Epäonnistui"
                 :lukossa "Ajo lukossa"
                 "Tila tuntematon"))])

(defn ohjaimet
      [{:keys [data-cy kaynnissa? pysaytys-pyydetty? voi-kaynnistaa?
               kaynnista! pysayta! kaynnistysteksti]}]
      [:div {:data-cy data-cy
             :style {:display "flex"
                     :align-items "center"
                     :gap "1rem"}}
       [napit/tallenna
        (or kaynnistysteksti "Käynnistä")
        kaynnista!
        {:disabled (or kaynnissa? (not voi-kaynnistaa?))
         :tallennus-kaynnissa? kaynnissa?
         :data-cy (str data-cy "-kaynnista")}]
       (when kaynnissa?
             [napit/yleinen-toissijainen
              (if pysaytys-pyydetty? "Pysäytystä pyydetty" "Pysäytä")
              pysayta!
              {:disabled pysaytys-pyydetty?
               :data-cy (str data-cy "-pysayta")}])])
