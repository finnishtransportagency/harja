(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.gridit
  (:require [reagent.core :as r]
            [clojure.string :as str]

            [harja.ui.grid :as grid]
            [harja.ui.yleiset :as yleiset]
            [harja.ui.perus.rekisteri :as rekisteri]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.kehys :as kehys]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.rekisterointi :refer [register!]]))

(def ^:private sarakkeet
  [{:otsikko "Nimi" :nimi :nimi :leveys 2}
   {:otsikko "Määrä" :nimi :maara :leveys 1}
   {:otsikko "Yks." :nimi :yksikko :leveys 0.5 :muokattava? (constantly false)}])

(def ^:private rivit
  [{:id 1 :nimi "Sorastus" :maara 12 :yksikko "tn"}
   {:id 2 :nimi "Paikkaus" :maara 4 :yksikko "kpl"}])

(defn- perusgrid [komponentti]
  [kehys/kortti komponentti
   [:p "Taulukko rivien ja sarakkeiden esittämiseen. Sarakkeet ja rivit tulevat käyttöpaikalta."]
   [:div {:data-cy (kehys/ankkuri komponentti "-grid")}
    [grid/grid {:otsikko "Perusgrid"
                :tyhja "Ei rivejä."
                :tunniste :id}
     sarakkeet
     rivit]]])

(defn- muokkausgrid [komponentti]
  (r/with-let [rivit (r/atom {1 {:id 1 :nimi "Murske" :maara 10 :yksikko "tn"}
                              2 {:id 2 :nimi "Sora" :maara 5 :yksikko "tn"}})]
    [kehys/kortti komponentti
     [:p "Muokkausgrid käsittelee rivit atomissa. Muutokset kulkevat käyttöpaikan muutos-callbackille."]
     [:div {:data-cy (kehys/ankkuri komponentti "-grid")}
      [grid/muokkaus-grid {:otsikko "Muokkausgrid"
                           :tyhja "Ei muokattavia rivejä."
                           :voi-muokata? true
                           :voi-lisata? false
                           :voi-kumota? false
                           :muutos (fn [_] nil)}
       [{:otsikko "Nimi" :nimi :nimi :tyyppi :string :leveys 2}
        {:otsikko "Määrä" :nimi :maara :tyyppi :numero :leveys 1}
        {:otsikko "Yks." :nimi :yksikko :muokattava? (constantly false) :leveys 0.5}]
       rivit]]]))

;; EDN ei voi sisältää funktioita, joten solutyypit rekisteröidään avaimilla.
;; Tuntematon :solu-avain näyttää sarakkeen tekstinä.
(def ^:private solutyypit
  {:tila-indikaattori (fn [nimi]
                        (fn [rivi _opts]
                          (when-some [tila (get rivi nimi)]
                            [yleiset/tila-indikaattori (str tila)])))
   ;; Linkki ei navigoi simulaattorissa, joten klikkaus vain estetään.
   :linkki (fn [nimi]
             (fn [rivi _opts]
               [:a {:href "#"
                    :on-click (fn [e] (.preventDefault e))}
                (str (get rivi nimi))]))})

(defn- simulaattorin-sarake [sarake]
  (let [solu (get solutyypit (:solu sarake))]
    (cond-> (select-keys sarake [:otsikko :nimi :leveys :tyyppi])
      solu (assoc :tyyppi :komponentti
             :komponentti (solu (:nimi sarake))))))

;; Vetolaatikon sisältö valitaan avaimella, koska EDN ei voi sisältää funktioita.
(declare muokkausgrid-simulaattorissa-sisalto
  suodatetut-rivit)

(def ^:private vetolaatikot
  {:rivin-tiedot (fn [rivi]
                   [:dl.vetolaatikon-tiedot
                    (for [[avain arvo] (dissoc rivi :id)]
                      ^{:key (str avain)}
                      [:div
                       [:dt (name avain)]
                       [:dd (str arvo)]])])})

(defn- vetolaatikko-rivit [{:keys [vetolaatikko tunniste]} rivit]
  (let [rivintunniste (or tunniste :id)]
    (if (map? vetolaatikko)
      (let [{:keys [rivit-avain] :as asetukset} vetolaatikko]
        (into {}
          (map (fn [rivi]
                 [(rivintunniste rivi)
                  [muokkausgrid-simulaattorissa-sisalto
                   {:asetukset (assoc (dissoc asetukset :tyyppi :rivit-avain)
                                 :rivit (get rivi rivit-avain))}]]))
          (remove :rivityyppi rivit)))
      (when-let [piirra (get vetolaatikot vetolaatikko)]
        (into {} (map (fn [rivi] [(rivintunniste rivi) (piirra rivi)]))
          (remove :rivityyppi rivit))))))

(defn- simulaattorin-rivi [indeksi rivi]
  (case (:rivityyppi rivi)
    :otsikko (grid/otsikko (:teksti rivi)
               {:id (or (:id rivi) (str "simulaattori-otsikko-" indeksi))})
    :yhteenveto (-> rivi
                  (dissoc :rivityyppi)
                  (assoc :yhteenveto true))
    rivi))

(defn- perusgrid-simulaattorissa [solmu tila _lapsi-fn]
  (let [{:keys [otsikko tyhja tunniste sivuta sarakkeet rivit suodattimet] :as asetukset} (:asetukset solmu)
        naytettavat-rivit (suodatetut-rivit rivit suodattimet tila)]
    [:div {:data-cy "ui-simulaattori-perusgrid"}
     ;; Sivutettu esikatselu aloittaa alusta, kun datan koko tai sivukoko muuttuu.
     ^{:key (str sivuta "-" (count naytettavat-rivit))}
     [grid/grid (cond-> {:otsikko otsikko
                         :tyhja (or tyhja "Ei rivejä.")
                         :tunniste (or tunniste :id)
                         :sivuta sivuta}
                  (:data-cy asetukset)
                  (assoc :data-cy (:data-cy asetukset))
                  (:vetolaatikko asetukset)
                  (assoc :vetolaatikot (vetolaatikko-rivit asetukset naytettavat-rivit)))
      (mapv simulaattorin-sarake sarakkeet)
      (mapv simulaattorin-rivi (range) naytettavat-rivit)]]))

(defn- muokkausgridin-sarake [sarake]
  (cond-> (select-keys sarake [:otsikko :nimi :leveys :desimaalien-maara])
    ;; EDN-tarkistus ja esikatselu käyttävät samaa saraketyyppien listaa
    (contains? rekisteri/saraketyypit (:tyyppi sarake)) (assoc :tyyppi (:tyyppi sarake))
    (contains? sarake :muokattava?) (assoc :muokattava? (constantly (:muokattava? sarake)))))

(defn- suodatin-osuu? [rivi {:keys [tyyppi tila-avain rivi-avain]} arvot]
  (case tyyppi
    :sisaltaa-teksti
    (let [haku (str (get arvot tila-avain ""))]
      (or (str/blank? haku)
        (str/includes? (str/lower-case (str (get rivi rivi-avain)))
          (str/lower-case haku))))

    :totuus
    (or (not (true? (get arvot tila-avain)))
      (true? (get rivi rivi-avain)))

    true))

(defn- suodatetut-rivit [rivit suodattimet tila]
  (if (seq suodattimet)
    (let [arvot @(:arvot tila)]
      (loop [jaljella rivit
             odottava-otsikko nil
             tulos []]
        (if-let [rivi (first jaljella)]
          (if (= :otsikko (:rivityyppi rivi))
            (recur (rest jaljella) rivi tulos)
            (if (every? #(suodatin-osuu? rivi % arvot) suodattimet)
              (recur (rest jaljella)
                nil
                (cond-> tulos
                  odottava-otsikko (conj odottava-otsikko)
                  true (conj rivi)))
              (recur (rest jaljella) odottava-otsikko tulos)))
          tulos)))
    rivit))

(defn- muokkausgrid-simulaattorissa-sisalto [solmu]
  (r/with-let [rivit (r/atom (into {} (map (juxt :id identity)) (get-in solmu [:asetukset :rivit])))]
    (let [{:keys [otsikko tyhja voi-muokata? voi-lisata? sarakkeet]} (:asetukset solmu)]
      [:div {:data-cy "ui-simulaattori-muokkausgrid"}
       ;; nil ei ole muokkausgridissä sama kuin false, joten booleanit annetaan aina.
       [grid/muokkaus-grid {:otsikko otsikko
                            :tyhja (or tyhja "Ei muokattavia rivejä.")
                            :voi-muokata? (boolean voi-muokata?)
                            :voi-lisata? (boolean voi-lisata?)
                            :voi-kumota? false
                            :muutos (fn [_] nil)}
        (mapv muokkausgridin-sarake sarakkeet)
        rivit]])))

(defn- muokkausgrid-simulaattorissa [solmu _tila _lapsi-fn]
  [muokkausgrid-simulaattorissa-sisalto solmu])

(register! :perusgrid {:esikatselu perusgrid
                       :renderoi perusgrid-simulaattorissa})
(register! :muokkausgrid {:esikatselu muokkausgrid
                          :renderoi muokkausgrid-simulaattorissa})
