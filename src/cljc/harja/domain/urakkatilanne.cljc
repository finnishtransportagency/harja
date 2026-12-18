(ns harja.domain.urakkatilanne)

(defn- summaa-maarat [urakat avain]
  (let [arvot (map avain urakat)]
    (when-let [virheellinen (first (remove #(or (nil? %) (number? %)) arvot))]
      (throw (ex-info "Kojelaudan mittarin määrä ei ole kelvollinen"
               {:avain avain
                :arvo virheellinen
                :tyyppi (type virheellinen)})))
    (some->> arvot
      (remove nil?)
      seq
      (reduce + 0))))

(defn valitavoite-yhteenveto [urakat]
  {:toteutuneet
   (summaa-maarat urakat :valitavoitteet_toteutuneet)
   :eraantyneet
   (summaa-maarat urakat :valitavoitteet_eraantyneet)})

(def ^:private +valitavoitteiden-hyvaksytty-osuus+ 0.75)

(defn valitavoitteiden-tila [{:keys [toteutuneet eraantyneet]}]
  (cond
    (or (nil? toteutuneet) (nil? eraantyneet) (zero? eraantyneet)) nil
    (= toteutuneet eraantyneet) :valmis
    (>= toteutuneet (* +valitavoitteiden-hyvaksytty-osuus+ eraantyneet)) :kesken
    :else :hylatty))

(defn tyhjia-jaksoja-yhteenveto [urakat]
  {:tyhjia-jaksoja
   (or (summaa-maarat urakat :tieturvallisuuspeitto_tyhjia_jaksoja) 0)})

(defn osittain-tyhjia?
  "Tosi, kun osa jaksoista on tyhjiä, mutta kaikkia ei ole. Kaikki tyhjät jaksot säilyttävät 'Ei tarkastuksia' -tilan."
  [urakat]
  (let [tyhjia (:tyhjia-jaksoja (tyhjia-jaksoja-yhteenveto urakat))
        jaksoja (or (summaa-maarat urakat :tieturvallisuuspeitto_jaksoja) 0)]
    (< 0 tyhjia jaksoja)))

(defn peitto-yhteenveto [urakat peitetty-avain]
  (when-let [virheellinen (first (remove #(boolean? (:tieturvallisuuspeitto_vaatimus %)) urakat))]
    (throw (ex-info "Tieturvallisuuspeiton vaatimus ei ole kelvollinen"
             {:rivi virheellinen})))
  (doseq [rivi urakat
          avain [:tieturvallisuuspeitto_vaadittu_pituus peitetty-avain]
          :let [arvo (avain rivi)]]
    (when-not (or (nil? arvo) (number? arvo))
      (throw (ex-info "Tieturvallisuuspeiton pituus ei ole kelvollinen"
               {:avain avain
                :arvo arvo
                :tyyppi (type arvo)}))))
  (let [vaatimus-rivit (filter :tieturvallisuuspeitto_vaatimus urakat)
        kooste-rivit (filter #(some? (:tieturvallisuuspeitto_vaadittu_pituus %))
                       vaatimus-rivit)]
    (when-let [puutteellinen-rivi
               (first (remove #(some? (peitetty-avain %)) kooste-rivit))]
      (throw (ex-info "Tieturvallisuuspeiton peitetty pituus puuttuu"
               {:rivi puutteellinen-rivi
                :avain peitetty-avain})))
    (if (empty? kooste-rivit)
      {:lasketut 0
       :vaatimukset (count vaatimus-rivit)
       :peitetty-pituus nil
       :vaadittu-pituus nil
       :prosentti nil}
      (let [vaadittu-pituus (reduce + 0 (map :tieturvallisuuspeitto_vaadittu_pituus kooste-rivit))
            peitetty-pituus (reduce + 0 (map peitetty-avain kooste-rivit))]
        {:lasketut (count kooste-rivit)
         :vaatimukset (count vaatimus-rivit)
         :peitetty-pituus peitetty-pituus
         :vaadittu-pituus vaadittu-pituus
         :prosentti (when-not (zero? vaadittu-pituus)
                      (* 100.0 (/ peitetty-pituus vaadittu-pituus)))}))))

(defn peittokartta-jaksot [rivit urakka-id]
  (when-not (pos-int? urakka-id)
    (throw (ex-info "Peittokartan urakka-id ei ole kelvollinen"
             {:urakka-id urakka-id})))
  (->> rivit
    (filter #(= urakka-id (:urakka-id %)))
    (sort-by :jakso-alku)
    vec))

(defn peittokartan-vertailun-oletustila [poikkeaa?]
  (when-not (boolean? poikkeaa?)
    (throw (ex-info "Peittokartan poikkeamatieto ei ole kelvollinen"
             {:poikkeaa? poikkeaa?
              :tyyppi (type poikkeaa?)})))
  {:muutosilmoitus-nakyvilla? poikkeaa?
   :vertailu-auki? poikkeaa?})
