(ns harja.tyokalut.design.vie
  "Koko komponenttivienti yhdellä komennolla: `lein design vie <hakemisto> [--url http://localhost:3001]`.

  Ketju: ennakkotarkistukset -> vanhan tuotoksen siivous -> komponenttilista rekisteristä ->
  Cypress-ajo (aliprosessi) -> kokoaminen ja kattavuustarkistus (`komponenttivienti/vie!`).
  Cypressin ja Leiningenin diagnostiikka menee stderriin, stdout sisältää vain koneluettavan tuloksen (JSON).
  Poistumiskoodit: 0 = ok, 1 = löydös (Cypress-ajo, virheellinen komponentti tai kattavuus), 2 = käyttövirhe
  (argumentit, tuloshakemisto, instanssi tai Cypress puuttuu)."
  (:require [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [harja.tyokalut.design.komponenttivienti :as komponenttivienti])
  (:import (java.io File)
           (java.net HttpURLConnection URL)))

(def ^:private oletus-url "http://localhost:3001")
(def ^:private cypress "node_modules/.bin/cypress")
(def ^:private spec "cypress/e2e/hallinta/ui_komponenttien_tarkastelu_vienti.cy.js")

;; Viennin tuottamat polut tuloshakemistossa; muuta sisältöä ei ylikirjoiteta eikä poisteta.
(def ^:private tuotokset #{"raaka" "komponenttilista.json" "komponentit.html" "manifesti.json"})

(defn parsi-argumentit
  "Palauttaa {:hakemisto :url} tai {:virhe \"...\"}."
  [argumentit]
  (let [[hakemisto & loput] argumentit
        valinnat (partition-all 2 loput)]
    (cond
      (nil? hakemisto) {:virhe "vie vaatii tuloshakemiston."}
      (some #(or (not= "--url" (first %)) (nil? (second %))) valinnat)
      {:virhe "Tuntematon tai puutteellinen valinta. Sallittu: --url <osoite>."}
      :else {:hakemisto hakemisto
             :url (or (some-> (last valinnat) second) oletus-url)})))

(defn tarkista-tuloshakemisto
  "Palauttaa {:virhe \"...\"} tai {:polku <absoluuttinen polku>}. Hakemiston on oltava repositorion
  ulkopuolella, eikä siinä saa olla muuta kuin viennin omia tuotoksia."
  [juuri hakemisto]
  (try
    (let [polku (str (komponenttivienti/tarkista-ulkopuolinen juuri hakemisto))
          sisalto (when (.isDirectory (io/file polku)) (map #(.getName ^File %) (.listFiles (io/file polku))))
          vieraat (remove tuotokset sisalto)]
      (if (seq vieraat)
        {:virhe (str "Tuloshakemisto " polku " ei ole viennin tuottama (siinä on: " (str/join ", " (sort vieraat)) "). Käytä tyhjää tai uutta hakemistoa.")}
        {:polku polku}))
    (catch Exception e
      {:virhe (ex-message e)})))

(defn siivoa!
  "Poistaa edellisen ajon tuotokset, jotta vanhaa raakadataa ei jää mukaan."
  [polku]
  (doseq [nimi tuotokset
          :let [^File tiedosto (io/file polku nimi)]
          :when (.exists tiedosto)]
    (if (.isDirectory tiedosto)
      (doseq [^File f (reverse (file-seq tiedosto))] (.delete f))
      (.delete tiedosto))))

(defn tuontikomento [polku]
  (str "openpencil import " polku "/komponentit.html --components --no-icon-names -o " polku "/komponentit.fig"))

(defn cypress-komento
  "Cypress-ajon komento ja ympäristömuuttujat."
  [url polku]
  {:komento [cypress "run"
             "--config" (str "baseUrl=" url ",video=false,screenshotOnRunFailure=false")
             "--reporter" "spec"
             "--spec" spec]
   :ymparisto {"CYPRESS_KOMPONENTTIVIENTI_OUT" polku}})

(defn- instanssi-vastaa? [url]
  (try
    (let [^HttpURLConnection yhteys (.openConnection (URL. url))]
      (.setConnectTimeout yhteys 3000)
      (.setReadTimeout yhteys 10000)
      (.getResponseCode yhteys)
      true)
    (catch Exception _ false)))

(defn- aja-cypress!
  "Ajaa Cypressin ja ohjaa sen tulosteen stderriin. Palauttaa poistumiskoodin."
  [url polku]
  (let [{:keys [komento ymparisto]} (cypress-komento url polku)
        rakentaja (doto (ProcessBuilder. ^java.util.List komento)
                    (.redirectErrorStream true))]
    (.putAll (.environment rakentaja) ymparisto)
    (let [prosessi (.start rakentaja)]
      (with-open [lukija (io/reader (.getInputStream prosessi))]
        (doseq [rivi (line-seq lukija)]
          (binding [*out* *err*] (println rivi))))
      (.waitFor prosessi))))

(defn- tulos [koodi stdout stderr]
  {:koodi koodi :stdout (or stdout "") :stderr (if (seq stderr) (str stderr "\n") "")})

(defn suorita
  "Palauttaa {:koodi :stdout :stderr}."
  [argumentit]
  (let [{:keys [hakemisto url virhe]} (parsi-argumentit argumentit)
        {:keys [polku] :as tarkistus} (when-not virhe (tarkista-tuloshakemisto "." hakemisto))
        virhe (or virhe (:virhe tarkistus))]
    (cond
      virhe (tulos 2 nil virhe)
      (not (.exists (io/file cypress))) (tulos 2 nil (str "Cypress puuttuu (" cypress "). Aja npm install."))
      (not (instanssi-vastaa? url)) (tulos 2 nil (str "Harja-instanssi ei vastaa osoitteessa " url ". Käynnistä kehitysinstanssi tai anna --url."))
      :else
      (try
        (siivoa! polku)
        (komponenttivienti/kirjoita-lista! "." polku)
        (let [cypress-koodi (aja-cypress! url polku)]
          (if-not (zero? cypress-koodi)
            (tulos 1 nil (str "Cypress-ajo päättyi koodiin " cypress-koodi "; vienti ei ole kokonainen."))
            (let [{:keys [yhteensa virheita puuttuu tuntemattomat]} (komponenttivienti/vie! "." polku)
                  loydokset (cond-> []
                              (pos? virheita) (conj (str virheita " komponenttia epäonnistui, katso manifesti.json"))
                              (seq puuttuu) (conj (str "Viennistä puuttuu rekisterin komponentteja: " (str/join ", " puuttuu)))
                              (seq tuntemattomat) (conj (str "Viennissä on komponentteja, joita ei ole rekisterissä: " (str/join ", " tuntemattomat))))]
              (tulos (if (seq loydokset) 1 0)
                (str (json/generate-string {:html (str polku "/komponentit.html")
                                            :manifesti (str polku "/manifesti.json")
                                            :komponentteja yhteensa
                                            :tuonti (tuontikomento polku)})
                  "\n")
                (str/join "\n" (cons (str "Komponentteja " yhteensa ", virheellisiä " virheita) loydokset))))))
        (catch Exception e
          (tulos 2 nil (str (ex-message e) " " (ex-data e))))))))
