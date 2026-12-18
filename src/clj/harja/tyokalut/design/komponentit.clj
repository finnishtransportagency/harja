(ns harja.tyokalut.design.komponentit
  "Tulostaa UI-komponenttirekisterin EDN:nä ilman appia, tietokantaa tai selainta.
  Tulos on `{:komponentit [...] :esimerkit [...]}`. Komponentit sisältävät rekisterimerkinnän
  kaikki avaimet ja lisäksi `:ankkuri`; funktioarvot jätetään pois.
  Käyttö: lein design komponentit [:id nappi] [:ryhma lomakkeet] [--visuaali <hakemisto>]
  `--visuaali` liittää jokaiseen komponenttiin viennin manifestin tiedot avaimella
  `:visuaali {:kerros :leveys :korkeus :varoitukset :arviot}` (nil, jos komponenttia ei ole viety).
  Manifesti luetaan tiedostosta `<hakemisto>/manifesti.json`; jos sen commit poikkeaa nykyisestä,
  stderriin tulostetaan varoitus. Ilman lippua komento ei lue tiedostoja eikä käynnistä selainta.
  Suodattimet annetaan avain-arvo-pareina. Ilman suodattimia tulos sisältää myös kaikki
  esimerkkisivut; suodatettu tulos sisältää vain osuvat komponentit. Tuntematon suodatin, pariton
  argumenttimäärä sekä tuntematon `:id` tai `:ryhma` tulostavat virheen stderriin ja päättyvät
  koodilla 2 (käyttövirhe)."
  (:require [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [clojure.walk :as walk]
            [harja.tyokalut.design.komponenttivienti :as komponenttivienti]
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

(defn erota-visuaali
  "Irrottaa `--visuaali <hakemisto>` argumenteista: {:argumentit [...] :visuaali hakemisto} tai {:virhe \"...\"}."
  [argumentit]
  (let [[ennen [lippu hakemisto & jalkeen]] (split-with #(not= "--visuaali" %) argumentit)]
    (cond
      (nil? lippu) {:argumentit (vec argumentit)}
      (nil? hakemisto) {:virhe "--visuaali vaatii viennin hakemiston"}
      :else {:argumentit (vec (concat ennen jalkeen)) :visuaali hakemisto})))

(defn liita-visuaali
  "Liittää komponentteihin viennin manifestin tiedot `:id`:llä. Palauttaa {:tulos [...] :puuttuu [id ...]}."
  [komponentit manifesti]
  (let [merkinnat (into {} (map (juxt :id identity)) (:komponentit manifesti))
        liitetyt (mapv (fn [komponentti]
                         (let [{:keys [id leveys korkeus varoitukset arviot virhe]} (get merkinnat (name (:id komponentti)))]
                           (assoc komponentti :visuaali
                             (when (and id (not virhe))
                               {:kerros id :leveys leveys :korkeus korkeus :varoitukset varoitukset :arviot arviot}))))
                   komponentit)]
    {:tulos liitetyt
     :puuttuu (mapv (comp name :id) (remove :visuaali liitetyt))}))

(defn vanhentunut-varoitus
  "Varoitusteksti, kun manifestin commit poikkeaa nykyisestä; muuten nil."
  [manifesti nykyinen]
  (when (not= (:commit manifesti) nykyinen)
    (str "Varoitus: vienti on vanhentunut (viennin commit " (some-> (:commit manifesti) (subs 0 7))
      ", nykyinen " (some-> nykyinen (subs 0 7)) "). Aja `lein design vie` uudelleen.")))

(defn- lue-manifesti [hakemisto]
  (let [tiedosto (io/file hakemisto "manifesti.json")]
    (when (.exists tiedosto)
      (json/parse-string (slurp tiedosto) true))))

(defn- suorita-visuaalilla [argumentit hakemisto]
  (if-let [manifesti (lue-manifesti hakemisto)]
    (let [{:keys [tulos esimerkit virhe] :as vastaus} (muotoile (parsi-argumentit argumentit))]
      (if virhe
        {:koodi 2 :stderr virhe}
        (let [{liitetyt :tulos puuttuu :puuttuu} (liita-visuaali tulos manifesti)
              vanhentunut (vanhentunut-varoitus manifesti (komponenttivienti/nykyinen-commit "."))
              varoitukset (cond-> []
                            vanhentunut (conj vanhentunut)
                            (seq puuttuu)
                            (conj (str "Varoitus: viennissä ei ole tietoa komponenteista: " (str/join ", " puuttuu))))]
          (cond-> {:koodi 0
                   :stdout (str (pr-str (cond-> {:komponentit liitetyt}
                                          (contains? vastaus :esimerkit) (assoc :esimerkit esimerkit)))
                             "\n")}
            (seq varoitukset) (assoc :stderr (str/join "\n" varoitukset))))))
    {:koodi 2 :stderr (str "Viennin manifesti.json puuttuu hakemistosta " hakemisto ". Aja `lein design vie <hakemisto>`.")}))

(defn suorita
  "Palauttaa {:koodi n :stdout merkkijono} tai {:koodi 2 :stderr merkkijono} käyttövirheissä.
  Suodattamaton tai osuva tulos on EDN stdoutissa; käyttövirheet ovat koodilla 2. `--visuaali` voi
  lisäksi palauttaa varoituksia :stderr-kentässä koodilla 0."
  [argumentit]
  (let [{:keys [virhe visuaali] :as eroteltu} (erota-visuaali argumentit)
        argumentit (:argumentit eroteltu)]
    (cond
      virhe {:koodi 2 :stderr virhe}
      (tarkista-argumentit argumentit) {:koodi 2 :stderr (tarkista-argumentit argumentit)}
      visuaali (suorita-visuaalilla argumentit visuaali)
      :else
      (let [{:keys [tulos esimerkit virhe] :as vastaus} (muotoile (parsi-argumentit argumentit))]
        (if virhe
          {:koodi 2 :stderr virhe}
          {:koodi 0
           :stdout (str (pr-str (cond-> {:komponentit tulos}
                                  (contains? vastaus :esimerkit) (assoc :esimerkit esimerkit)))
                     "\n")})))))

(defn -main [& argumentit]
  (let [{:keys [koodi stdout stderr]} (suorita argumentit)]
    (when stdout (print stdout) (flush))
    (when stderr (binding [*out* *err*] (println stderr)))
    (System/exit koodi)))
