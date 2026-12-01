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

(defn peitto-yhteenveto [urakat peitetty-avain]
  (doseq [rivi urakat
          avain [:tieturvallisuuspeitto_vaadittu_pituus peitetty-avain]
          :let [arvo (avain rivi)]]
    (when-not (or (nil? arvo) (number? arvo))
      (throw (ex-info "Tieturvallisuuspeiton pituus ei ole kelvollinen"
                      {:avain avain
                       :arvo arvo
                       :tyyppi (type arvo)}))))
  (let [kooste-rivit (filter #(some? (:tieturvallisuuspeitto_vaadittu_pituus %)) urakat)]
    (when-let [puutteellinen-rivi
               (first (remove #(some? (peitetty-avain %)) kooste-rivit))]
      (throw (ex-info "Tieturvallisuuspeiton peitetty pituus puuttuu"
                      {:rivi puutteellinen-rivi
                       :avain peitetty-avain})))
    (if (empty? kooste-rivit)
      {:peitetty-pituus nil
       :vaadittu-pituus nil
       :prosentti nil}
      (let [vaadittu-pituus (reduce + 0 (map :tieturvallisuuspeitto_vaadittu_pituus kooste-rivit))
            peitetty-pituus (reduce + 0 (map peitetty-avain kooste-rivit))]
        {:peitetty-pituus peitetty-pituus
         :vaadittu-pituus vaadittu-pituus
         :prosentti (when-not (zero? vaadittu-pituus)
                      (* 100.0 (/ peitetty-pituus vaadittu-pituus)))}))))
