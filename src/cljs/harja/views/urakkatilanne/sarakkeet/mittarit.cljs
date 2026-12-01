(ns harja.views.urakkatilanne.sarakkeet.mittarit
  (:require [harja.domain.urakkatilanne :as urakkatilanne]
            [harja.fmt :as fmt]
            [harja.pvm :as pvm]
            [harja.tiedot.urakkatilanne.kojelauta :as tiedot]
            [harja.ui.ikonit :as ikonit]
            [harja.ui.yleiset :as yleiset]))

(defn- nykyisen-hoitokauden-alkuvuosi []
  (pvm/vuosi (first (pvm/paivamaaran-hoitokausi (pvm/nyt)))))

(defn mittariotsikko [otsikko ohje]
  [:div.kojelauta-mittariotsikko
   [:span otsikko]
   [yleiset/tooltip {:suunta :alas :leveys :levea}
    [:span.kojelauta-mittariotsikko-info
     {:tab-index 0
      :role "button"
      :aria-label ohje}
     (ikonit/nelio-info 16)]
    ohje]])

(defn- valitavoite-teksti [{:keys [toteutuneet eraantyneet]}]
  (cond
    (or (nil? toteutuneet) (nil? eraantyneet)) "Lähtötieto puuttuu"
    (zero? eraantyneet) "Ei erääntyneitä"
    :else (str toteutuneet " / " eraantyneet
            " (" (fmt/prosentti (/ (* 100.0 toteutuneet) eraantyneet)) ")")))

(defn valitavoitteet-sarake [rivi]
  (valitavoite-teksti
    (urakkatilanne/valitavoite-yhteenveto [rivi])))

(defn valitavoitteet-yhteenveto [urakat]
  (valitavoite-teksti
    (urakkatilanne/valitavoite-yhteenveto urakat)))

(defn- puutteellinen-peitto-teksti [toleroitu?]
  (if toleroitu?
    "Toleranssipeitto puutteellinen"
    "Tarkka peitto puutteellinen"))

(defn- peitto-tila-teksti [urakat kooste toleroitu?]
  (let [tilat (set (keep :tieturvallisuuspeitto_tila urakat))]
    (cond
      (contains? tilat "ei-vaadittua-verkkoa") "Vaadittua verkkoa ei ole"
      (contains? tilat "puutteellinen") (puutteellinen-peitto-teksti toleroitu?)
      (contains? tilat "ei-tarkastuksia") "Lähtötieto puuttuu"
      (and (nil? (:vaadittu-pituus kooste))
           (some #(= (nykyisen-hoitokauden-alkuvuosi) (:hoitokauden_alkuvuosi %)) urakat))
      "Jakso käynnissä"
      (nil? (:vaadittu-pituus kooste)) "Lähtötieto puuttuu"
      (zero? (:vaadittu-pituus kooste)) "Vaadittua verkkoa ei ole"
      :else nil)))

(defn- peitto-teksti [urakat peitetty-avain toleroitu?]
  (let [kooste (urakkatilanne/peitto-yhteenveto urakat peitetty-avain)]
    (or (peitto-tila-teksti urakat kooste toleroitu?)
        (fmt/prosentti (:prosentti kooste)))))

(defn peitto-sarake [e! rivi peitetty-avain toleroitu?]
  (let [kooste (urakkatilanne/peitto-yhteenveto [rivi] peitetty-avain)
        teksti (peitto-teksti [rivi] peitetty-avain toleroitu?)]
    [yleiset/tooltip {:suunta :vasen :leveys :levea}
     [:a.klikattava.alleviivaa
      {:href "#"
       :data-cy (if toleroitu?
                  "avaa-toleranssipeiton-erittely"
                  "avaa-tarkan-peiton-erittely")
       :on-click (fn [event]
                   (.preventDefault event)
                   (e! (tiedot/->LataaTieturvallisuusErittely (:id rivi))))}
      teksti]
     [:div
      [:div (str "Vaadittu: " (fmt/pituus-opt (:vaadittu-pituus kooste)))]
      [:div (str "Peitetty: " (fmt/pituus-opt (:peitetty-pituus kooste)))]
      [:div "Avaa erittely, jossa näkyvät myös 20 000-sarjan poissulut."]]]))

(defn peitto-yhteenveto [urakat peitetty-avain toleroitu?]
  (peitto-teksti urakat peitetty-avain toleroitu?))
