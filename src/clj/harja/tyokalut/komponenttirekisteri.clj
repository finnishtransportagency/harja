(ns harja.tyokalut.komponenttirekisteri
  "Tulostaa UI-komponenttirekisterin EDN:nä ilman appia, tietokantaa tai selainta.
  Tulos on `{:komponentit [...] :esimerkit [...]}`. Komponentit sisältävät rekisterimerkinnän
  kaikki avaimet ja lisäksi `:ankkuri`; funktioarvot jätetään pois.
  Käyttö: lein design komponentit [:id nappi] [:ryhma lomakkeet]
  Suodattimet annetaan avain-arvo-pareina. Ilman suodattimia tulos sisältää myös kaikki
  esimerkkisivut; suodatettu tulos sisältää vain osuvat komponentit. Tuntematon suodatin, pariton
  argumenttimäärä sekä tuntematon `:id` tai `:ryhma` tulostavat virheen stderriin ja päättyvät
  koodilla 2 (käyttövirhe)."
  (:require [clojure.string :as str]
            [clojure.walk :as walk]
            [harja.ui.perus.esimerkkisivut :as esimerkkisivut]
            [harja.ui.perus.rekisteri :as rekisteri]))

(def ^:private sallitut-suodattimet #{:id :ryhma})

(defn hae-kaikki []
  rekisteri/komponentit)

(defn hae-esimerkit []
  esimerkkisivut/esimerkkisivut)

(defn parsi-argumentit
  "Muuntaa komentoriviargumentit [\":id\" \"nappi\" ...] suodattimiksi {:id :nappi ...}."
  [argumentit]
  (into {}
        (map (fn [[avain arvo]]
               [(keyword (str/replace avain #"^:" "")) (keyword arvo)]))
        (partition 2 argumentit)))

(defn- poista-funktiot [arvo]
  (walk/postwalk (fn [x] (if (fn? x) nil x)) arvo))

(defn- siisti [komponentti]
  (-> komponentti
      (assoc :ankkuri (rekisteri/ankkuri komponentti))
      poista-funktiot))

(defn tarkista-argumentit
  "Palauttaa virheilmoituksen, jos argumentit eivät ole avain-arvo-pareja sallituille suodattimille."
  [argumentit]
  (cond
    (odd? (count argumentit))
    "Argumentit annetaan avain-arvo-pareina, esim. :id nappi"

    :else
    (when-let [tuntemattomat (seq (remove sallitut-suodattimet
                                          (keys (parsi-argumentit argumentit))))]
      (str "Tuntematon suodatin: " (str/join ", " tuntemattomat)
           ". Sallitut: " (str/join ", " (sort sallitut-suodattimet))))))

(defn muotoile
  "Suodattaa komponentit annetuilla :id tai :ryhma -suodattimilla. Suodattamaton tulos sisältää
  myös esimerkkisivut. Palauttaa {:tulos [...] :esimerkit [...]}, {:tulos [...]} tai
  {:virhe \"...\"}."
  [{:keys [id ryhma]}]
  (let [komponentit (cond->> (hae-kaikki)
                      ryhma (filter #(= ryhma (:ryhma %)))
                      id (filter #(= id (:id %)))
                      :aina vec)]
    (cond
      (and id (empty? komponentit)) {:virhe (str "Tuntematon komponentti id:llä " id)}
      (and ryhma (empty? komponentit)) {:virhe (str "Ryhmästä " ryhma " ei löytynyt komponentteja")}
      :else (cond-> {:tulos (mapv siisti komponentit)}
              (and (nil? id) (nil? ryhma))
              (assoc :esimerkit (mapv poista-funktiot (hae-esimerkit)))))))

(defn suorita
  "Palauttaa {:koodi n :stdout merkkijono} tai {:koodi 2 :stderr merkkijono} käyttövirheissä.
  Suodattamaton tai osuva tulos on EDN stdoutissa; käyttövirheet ovat koodilla 2."
  [argumentit]
  (if-let [virhe (tarkista-argumentit argumentit)]
    {:koodi 2 :stderr virhe}
    (let [{:keys [tulos esimerkit virhe] :as vastaus} (muotoile (parsi-argumentit argumentit))]
      (if virhe
        {:koodi 2 :stderr virhe}
        {:koodi 0
         :stdout (str (pr-str (cond-> {:komponentit tulos}
                                (contains? vastaus :esimerkit) (assoc :esimerkit esimerkit)))
                      "\n")}))))

(defn -main [& argumentit]
  (let [{:keys [koodi stdout stderr]} (suorita argumentit)]
    (when stdout (print stdout) (flush))
    (when stderr (binding [*out* *err*] (println stderr)))
    (System/exit koodi)))
