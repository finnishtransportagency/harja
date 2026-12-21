(ns harja.ui.ajon-hallinta
  "Yhteiset käyttöliittymäkomponentit ajojen tilan ja edistymisen näyttämiseen sekä käynnistämiseen ja pysäyttämiseen."
  (:require [harja.domain.ajon-kattavuus :as kattavuus]
            [harja.ui.napit :as napit]))

(defn- tila-avain [tila]
  (if (keyword? tila) tila (keyword tila)))

(defn osio
  [{:keys [data-cy otsikko kuvaus]} & sisalto]
  (into
    [:section {:data-cy data-cy
               :style {:display "flex"
                       :flex-direction "column"
                       :gap "1rem"}}
     (when otsikko [:h3 otsikko])
     (when kuvaus [:div kuvaus])]
    sisalto))

(defn tietorivi
  [{:keys [data-cy otsikko]} sisalto]
  [:div {:data-cy data-cy}
   [:strong otsikko]
   sisalto])

(defn edistyminen
  [{:keys [data-cy maara teksti-ennen teksti-jalkeen]}]
  (when (some? maara)
    [:div {:data-cy data-cy}
     teksti-ennen maara teksti-jalkeen]))

(defn tila-teksti
  [tila ei-tehty-teksti]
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
    "Tila tuntematon"))

(defn tila
  [{:keys [data-cy tila kaynnissa? ei-tehty-teksti]}]
  [:div {:data-cy data-cy}
   (if kaynnissa?
     "Ajo käynnissä"
     (tila-teksti tila ei-tehty-teksti))])

(defn- taulukko
  [{:keys [data-cy sarakkeet rivit rivin-avain lopetusrivi]}]
  [:table {:style {:width "100%"
                   :border-collapse "collapse"}}
   [:thead
    (into [:tr]
      (for [{:keys [otsikko]} sarakkeet]
        [:th {:style {:text-align "left"
                      :padding "0.25rem 0.5rem"}}
         otsikko]))]
   (cond-> (into [:tbody]
             (for [rivi rivit]
               (into [:tr {:key (rivin-avain rivi)
                           :data-cy (str data-cy "-rivi")}]
                 (for [{:keys [arvo]} sarakkeet]
                   [:td {:style {:padding "0.25rem 0.5rem"}}
                    (arvo rivi)]))))
     lopetusrivi
     (conj (into [:tr {:data-cy (str data-cy "-yhteensa")
                       :style {:font-weight "bold"}}]
             (for [{:keys [arvo]} sarakkeet]
               [:td {:style {:padding "0.25rem 0.5rem"}}
                (arvo lopetusrivi)]))))])

(defn ajohistoria
  "Geneerinen ajohistoriataulukko: jokainen sarake on `{:otsikko \"..\" :arvo (fn [rivi] ..)}`.
  Tyhjää historiaa ei näytetä."
  [{:keys [data-cy otsikko sarakkeet rivit]}]
  (when (seq rivit)
    [:div {:data-cy data-cy}
     [:strong otsikko]
     [taulukko {:data-cy data-cy
                :sarakkeet sarakkeet
                :rivit rivit
                :rivin-avain :id}]]))

(def ^:private kattavuuden-sarakkeet
  [{:otsikko "Ryhmä" :arvo #(or (:ryhma-nimi %) "Yhteensä")}
   {:otsikko "Odotettu" :arvo :odotettu}
   {:otsikko "Tallennettu" :arvo :tallennettu}
   {:otsikko "Vanhentunut" :arvo :vanhentunut}
   {:otsikko "Jäljellä" :arvo #(kattavuus/jaljella %)}])

(defn kattavuus
  "Geneerinen kattavuustarkistus: rivit ja yhteenveto ovat muotoa `harja.domain.ajon-kattavuus`.
  Tarkistus on raskas, joten se käynnistetään vain painikkeesta."
  [{:keys [data-cy kaynnissa? virhe? virheviesti rivit yhteenveto tarkista!]}]
  [:div {:data-cy data-cy
         :style {:display "flex"
                 :flex-direction "column"
                 :gap "0.5rem"}}
   [:div {:style {:display "flex"
                  :align-items "center"
                  :gap "1rem"}}
    [napit/yleinen-toissijainen
     "Tarkista kattavuus"
     tarkista!
     {:disabled kaynnissa?
      :data-cy (str data-cy "-tarkista")}]
    [:span "Näyttää, kuinka paljon rajauksesta on vielä ajamatta tai vanhentunut. Tarkistus on raskas."]]
   (cond
     kaynnissa? [:div "Tarkistetaan..."]
     virhe? [:div {:data-cy (str data-cy "-virhe")}
             (or virheviesti "Kattavuuden tarkistus epäonnistui.")]
     (nil? yhteenveto) nil
     (empty? rivit) [:div {:data-cy (str data-cy "-tyhja")} "Rajauksella ei ole laskettavia jaksoja."]
     :else
     [:<>
      [:div {:data-cy (str data-cy "-yhteenveto")}
       (str "Jäljellä " (:jaljella yhteenveto) " jaksoa ("
         (- (:odotettu yhteenveto) (:tallennettu yhteenveto)) " puuttuu, "
         (:vanhentunut yhteenveto) " vanhentunutta).")]
      [taulukko {:data-cy data-cy
                 :sarakkeet kattavuuden-sarakkeet
                 :rivit rivit
                 :rivin-avain :ryhma-id
                 :lopetusrivi yhteenveto}]])])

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
