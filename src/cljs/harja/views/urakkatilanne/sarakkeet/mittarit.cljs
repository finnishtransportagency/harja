(ns harja.views.urakkatilanne.sarakkeet.mittarit
  (:require [harja.domain.urakkatilanne :as urakkatilanne]
            [harja.fmt :as fmt]
            [harja.pvm :as pvm]
            [harja.tiedot.urakkatilanne.kojelauta :as tiedot]
            [harja.ui.ikonit :as ikonit]
            [harja.ui.yleiset :as yleiset]))

(defn- nykyisen-hoitokauden-alkuvuosi []
  (pvm/vuosi (first (pvm/paivamaaran-hoitokausi (pvm/nyt)))))

(defn mittariotsikko
  ([otsikko ohje]
   (mittariotsikko otsikko ohje :alas))
  ([otsikko ohje suunta]
   [:div.kojelauta-mittariotsikko
    [:span otsikko]
    [yleiset/tooltip {:suunta suunta :leveys :levea}
     [:span.kojelauta-mittariotsikko-info
      {:tab-index 0
       :role "button"
       :aria-label ohje}
      (ikonit/nelio-info 16)]
     ohje]]))

(defn- valitavoite-teksti [{:keys [toteutuneet eraantyneet]}]
  (cond
    (or (nil? toteutuneet) (nil? eraantyneet)) "Lähtötieto puuttuu"
    (zero? eraantyneet) "Ei erääntyneitä"
    :else (str toteutuneet " / " eraantyneet
            " (" (fmt/prosentti (/ (* 100.0 toteutuneet) eraantyneet)) ")")))

(defn valitavoitteet-sarake [rivi]
  (let [yhteenveto (urakkatilanne/valitavoite-yhteenveto [rivi])
        tila (urakkatilanne/valitavoitteiden-tila yhteenveto)
        teksti (valitavoite-teksti yhteenveto)]
    (if tila
      [yleiset/tila-indikaattori (name tila) {:fmt-fn (constantly teksti)}]
      teksti)))

(defn valitavoitteet-yhteenveto [urakat]
  (valitavoite-teksti
    (urakkatilanne/valitavoite-yhteenveto urakat)))

(def ^:private tarkka-avain :tieturvallisuuspeitto_tarkka_pituus)
(def ^:private toleroitu-avain :tieturvallisuuspeitto_toleroitu_pituus)

(def tarkastuspeitto-otsikko "Tieturvallisuus\u00ADtarkastukset")

(def tarkastuspeitto-ohje
  (str "Tieturvallisuustarkastusten peitto: kuinka suuri osa vaadittavasta tieverkosta on tarkastettu "
    "hoitovuoden suljetuilla 14 vuorokauden jaksoilla. "
    "Tarkka peitto lasketaan 1 metrin tarkkuudella. "
    "Toleranssipeitossa sallitaan 100 metrin poikkeama ja 24 tunnin lisäaika."))

(defn- peitto-tila-teksti
  "Palauttaa selitteen, jos prosenttia ei voi näyttää. Rivin tila on annettu vain yksittäiselle urakalle."
  [urakat kooste tila]
  (cond
    (zero? (:vaatimukset kooste)) "Ei vaatimusta"
    (and (= 1 (count urakat))
      (= false (:tieturvallisuuspeitto_vaatimus (first urakat))))
    "Ei vaatimusta"
    (= "ei-vaadittua-verkkoa" tila) "Ei vaadittua tieverkkoa"
    (= "ei-tarkastuksia" tila) "Ei tarkastuksia"
    (some? (:prosentti kooste)) nil
    (and (nil? (:vaadittu-pituus kooste))
      (some #(= (nykyisen-hoitokauden-alkuvuosi) (:hoitokauden_alkuvuosi %)) urakat))
    "Jakso käynnissä"
    (nil? (:vaadittu-pituus kooste)) "Ei laskettu"
    :else "Ei vaadittua tieverkkoa"))

(defn- peitto-rivi [nimi kooste]
  [:div
   [:span.kojelauta-tarkastuspeitto-nimi nimi]
   [:span.kojelauta-tarkastuspeitto-arvo (fmt/prosentti (:prosentti kooste))]])

(defn tarkastuspeitto-sarake [e! rivi]
  (let [tila (:tieturvallisuuspeitto_tila rivi)
        tarkka (urakkatilanne/peitto-yhteenveto [rivi] tarkka-avain)
        toleroitu (urakkatilanne/peitto-yhteenveto [rivi] toleroitu-avain)
        tila-teksti (peitto-tila-teksti [rivi] tarkka tila)]
    [:div.kojelauta-tarkastuspeitto
     (if tila-teksti
       [:span.kojelauta-tarkastuspeitto-tila tila-teksti]
       [:<>
        [peitto-rivi "Tarkka" tarkka]
        [peitto-rivi "Toleranssi" toleroitu]
        (when (urakkatilanne/osittain-tyhjia? [rivi])
          [yleiset/tila-indikaattori "kesken"
           {:fmt-fn (constantly "Osasta jaksoja puuttuu tarkastuksia")}])
        (when (= "puutteellinen" tila)
          [yleiset/tila-indikaattori "kesken"
           {:fmt-fn (constantly "Puutteellisia tarkastuksia")}])
        [:a.klikattava.alleviivaa
         {:href "#"
          :data-cy "avaa-tieturvallisuuspeiton-erittely"
          :title "Lataa jaksokohtainen erittely CSV-tiedostona"
          :on-click (fn [event]
                      (.preventDefault event)
                      (e! (tiedot/->LataaTieturvallisuusErittely (:id rivi))))}
         (ikonit/livicon-download) " Lataa erittely"]
        (when (pos? (or (:tieturvallisuuspeitto_jaksoja rivi) 0))
          [:a.klikattava.alleviivaa
           {:href "#"
            :data-cy "avaa-tieturvallisuuspeiton-peittokartta"
            :title "Avaa peittojakson kartta"
            :on-click (fn [event]
                        (.preventDefault event)
                        (e! (tiedot/->AvaaTieturvallisuusPeittokartta
                             (:id rivi)
                             (:nimi rivi))))}
           (ikonit/kartta-24 12 12) " Avaa peittokartalla"])])]))

(defn tarkastuspeitto-yhteenveto [urakat]
  (let [tarkka (urakkatilanne/peitto-yhteenveto urakat tarkka-avain)
        toleroitu (urakkatilanne/peitto-yhteenveto urakat toleroitu-avain)
        yhteenveto (or (peitto-tila-teksti urakat tarkka nil)
                     (str "Tarkka " (fmt/prosentti (:prosentti tarkka))
                       ", toleranssi " (fmt/prosentti (:prosentti toleroitu))))
        yhteenveto (if (urakkatilanne/osittain-tyhjia? urakat)
                     (str yhteenveto ", osasta jaksoja puuttuu tarkastuksia")
                     yhteenveto)]
    (if (pos? (:vaatimukset tarkka))
      (str yhteenveto " (" (:lasketut tarkka) " / "
        (:vaatimukset tarkka) " urakkaa laskettu)")
      yhteenveto)))
