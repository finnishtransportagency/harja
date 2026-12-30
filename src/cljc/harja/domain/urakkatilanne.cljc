(ns harja.domain.urakkatilanne
  (:require [clojure.spec.alpha :as s]
            [harja.domain.tieturvallisuuspeitto :as peitto-domain]))

(s/def ::valitavoitteet_eraantyneet nat-int?)
(s/def ::valitavoitteet_toteutuneet nat-int?)
(s/def ::tieturvallisuuspeitto_vaatimus boolean?)
(s/def ::tieturvallisuuspeitto_vaadittu_pituus (s/nilable ::peitto-domain/pituus))
(s/def ::tieturvallisuuspeitto_tarkka_pituus (s/nilable ::peitto-domain/pituus))
(s/def ::tieturvallisuuspeitto_toleroitu_pituus (s/nilable ::peitto-domain/pituus))
(s/def ::tieturvallisuuspeitto_tila (s/nilable ::peitto-domain/laskennan_tila))
(s/def ::tieturvallisuuspeitto_tyhjia_jaksoja (s/nilable nat-int?))
(s/def ::tieturvallisuuspeitto_jaksoja (s/nilable nat-int?))
(s/def ::mittaririvi
  (s/keys :req-un [::valitavoitteet_eraantyneet
                   ::valitavoitteet_toteutuneet
                   ::tieturvallisuuspeitto_vaatimus
                   ::tieturvallisuuspeitto_vaadittu_pituus
                   ::tieturvallisuuspeitto_tarkka_pituus
                   ::tieturvallisuuspeitto_toleroitu_pituus
                   ::tieturvallisuuspeitto_tila
                   ::tieturvallisuuspeitto_jaksoja]
    :opt-un [::tieturvallisuuspeitto_tyhjia_jaksoja]))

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

(defn varmista-mittaririvien-liiketoimintasaannot
  "Tarkistaa muodoltaan validoitujen kojelaudan mittaririvien keskinäiset ehdot."
  [rivit]
  (doseq [{:keys [valitavoitteet_eraantyneet
                  valitavoitteet_toteutuneet
                  tieturvallisuuspeitto_vaadittu_pituus
                  tieturvallisuuspeitto_tarkka_pituus
                  tieturvallisuuspeitto_toleroitu_pituus
                  tieturvallisuuspeitto_tila
                  tieturvallisuuspeitto_jaksoja] :as rivi}
          rivit]
    (when (> valitavoitteet_toteutuneet valitavoitteet_eraantyneet)
      (throw (ex-info "Kojelaudan välitavoitemäärät ovat epäloogiset"
               {:eraantyneet valitavoitteet_eraantyneet
                :toteutuneet valitavoitteet_toteutuneet
                :urakka (:id rivi)})))
    (when (not= (some? tieturvallisuuspeitto_vaadittu_pituus)
            (some? tieturvallisuuspeitto_tarkka_pituus)
            (some? tieturvallisuuspeitto_toleroitu_pituus)
            (some? tieturvallisuuspeitto_tila)
            (some? tieturvallisuuspeitto_jaksoja))
      (throw (ex-info "Kojelaudan tieturvallisuuspeiton pituusjoukko on puutteellinen"
               {:rivi rivi})))
    (when (and tieturvallisuuspeitto_jaksoja
            (zero? tieturvallisuuspeitto_jaksoja))
      (throw (ex-info "Kojelaudan tieturvallisuuspeiton jaksolukumäärä on virheellinen"
               {:jaksoja tieturvallisuuspeitto_jaksoja
                :urakka (:id rivi)})))
    (when (and tieturvallisuuspeitto_vaadittu_pituus
            (not (peitto-domain/peittopituudet-jarjestyksessa?
                   tieturvallisuuspeitto_vaadittu_pituus
                   tieturvallisuuspeitto_tarkka_pituus
                   tieturvallisuuspeitto_toleroitu_pituus)))
      (throw (ex-info "Kojelaudan tieturvallisuuspeiton invariantti rikkoutui"
               {:rivi rivi}))))
  rivit)
