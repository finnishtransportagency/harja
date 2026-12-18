(ns harja.tyokalut.design
  "Design-työkalujen yhtenäinen sisäänkäynti: `lein design <alikomento>`.

  Alikomennot:
    validoi [--esimerkki] <polku.edn|-> validoi design-dokumentin tai esimerkkisivun
    ero <dokumentti.edn|-> [vanha.edn]   vertaa dokumenttia katalogiin (JSON stdoutiin)
    katalogi [polku]                     vie katalogin EDN:nä stdoutiin tai polkuun
    generoi [--tarkista]                 kirjoita generoidut tuotokset tai tarkista ne
    komponentit [:id x] [:ryhma y] [--visuaali <hakemisto>]  komponenttirekisteri EDN:nä stdoutiin (+ viennin tiedot)
    vie <hakemisto> [--url <osoite>]     koko komponenttivienti yhdellä komennolla (vaatii kehitysinstanssin ja Cypressin)
    komponenttilista <hakemisto>         kirjoita vietävät komponentit (rekisteristä) tiedostoon <hakemisto>/komponenttilista.json
    vie-komponentit <hakemisto>          kokoa Cypressin raakasnapshotit (<hakemisto>/raaka) yhdeksi HTML:ksi ja tarkista kattavuus rekisteriä vasten

  Poistumiskoodit: 0 = ok, 1 = löydös (virheellinen dokumentti, vanhentunut tuotos),
  2 = käyttövirhe (tuntematon alikomento, väärä argumenttimäärä, tuntematon suodatin).
  Stdout sisältää vain koneluettavan tuloksen; ihmisluettava teksti ja diagnostiikka menevät stderriin.

  Alikomentojen toteutukset ovat harja.tyokalut.design-nimiavaruuden alaisuudessa."
  (:require [cheshire.core :as json]
            [clojure.string :as str]
            [harja.tyokalut.design.ero :as ero]
            [harja.tyokalut.design.generoi :as generoi]
            [harja.tyokalut.design.katalogi :as katalogi]
            [harja.tyokalut.design.komponentit :as komponentit]
            [harja.tyokalut.design.komponenttivienti :as komponenttivienti]
            [harja.tyokalut.design.validoi :as validoi]
            [harja.tyokalut.design.vie :as vie]))

(def ^:private kayttoohje
  (str "Käyttö: lein design <alikomento>\n"
    "  validoi [--esimerkki] <polku.edn|->\n"
    "  ero <dokumentti.edn|-> [vanha-katalogi.edn]\n"
    "  katalogi [polku]\n"
    "  generoi [--tarkista]\n"
    "  komponentit [:id x] [:ryhma y] [--visuaali <hakemisto>]\n"
    "  vie <hakemisto> [--url <osoite>]\n"
    "  komponenttilista <hakemisto>\n"
    "  vie-komponentit <hakemisto>\n"
    "Koodit: 0 = ok, 1 = löydös, 2 = käyttövirhe"))

(defn- rivi [teksti]
  (when (seq teksti)
    (if (.endsWith ^String teksti "\n") teksti (str teksti "\n"))))

(defn- tulos
  "Normalisoi työkalun tuloksen muotoon {:koodi n :stdout s :stderr s}; tyhjät kentät ovat \"\"."
  [koodi stdout stderr]
  {:koodi koodi
   :stdout (or stdout "")
   :stderr (or (rivi stderr) "")})

(defn- kayttovirhe [viesti]
  (tulos 2 nil (str viesti "\n" kayttoohje)))

(defn- dokumentti-tulos
  "Eroraportin JSON palautetaan stdoutiin, muut tulosteet stderriin."
  [{:keys [koodi tuloste json?]}]
  (if json?
    (tulos koodi tuloste nil)
    (tulos koodi nil tuloste)))

(defn- sopimus-tulos
  "Katalogin EDN palautetaan stdoutiin, muut viestit stderriin."
  [{:keys [koodi viesti json?]}]
  (if json?
    (tulos koodi viesti nil)
    (tulos koodi nil viesti)))

(defn- sopimus-komento [komento polku]
  (try
    (sopimus-tulos (if (= komento "export")
                     (katalogi/suorita (generoi/tuotokset) polku)
                     (generoi/suorita komento (generoi/tuotokset) polku)))
    (catch Exception e
      (tulos 1 nil (str (ex-message e) " " (ex-data e))))))

(defn suorita
  "Ajaa alikomennon ja palauttaa {:koodi n :stdout merkkijono :stderr merkkijono}.
  `stdin` on funktio, joka palauttaa vakiosyötteen tekstinä (käytetään `-`-polun kanssa)."
  [argumentit stdin]
  (let [[alikomento & parametrit] argumentit]
    (case alikomento
      "validoi" (if (or (= 1 (count parametrit))
                      (and (= 2 (count parametrit)) (= "--esimerkki" (first parametrit))))
                  (let [{:keys [koodi virheet varoitukset tuloste]} (validoi/suorita parametrit stdin)]
                    (tulos koodi
                      (when (not= 2 koodi) (str (json/generate-string {:virheet virheet :varoitukset (or varoitukset [])}) "\n"))
                      tuloste))
                  (kayttovirhe "validoi vaatii tasan yhden polun (tai -)."))

      "ero" (if (<= 1 (count parametrit) 2)
              (dokumentti-tulos (ero/suorita argumentit stdin))
              (kayttovirhe "ero vaatii polun (tai -) ja valinnaisen vanhan katalogin."))

      "katalogi" (if (<= (count parametrit) 1)
                   (sopimus-komento "export" (first parametrit))
                   (kayttovirhe "katalogi ottaa enintään yhden polun."))

      "generoi" (case (vec parametrit)
                  [] (sopimus-komento "kirjoita" nil)
                  ["--tarkista"] (sopimus-komento "tarkista" nil)
                  (kayttovirhe (str "Tuntematon generoi-argumentti: " (pr-str parametrit))))

      "komponentit" (let [{:keys [koodi stdout stderr]} (komponentit/suorita parametrit)]
                      (if (= 2 koodi)
                        (tulos 2 nil (str stderr "\nKäyttö: lein design komponentit [:id x] [:ryhma y] [--visuaali <hakemisto>]"))
                        (tulos koodi stdout stderr)))

      "vie" (vie/suorita parametrit)

      "komponenttilista" (if (= 1 (count parametrit))
                           (try
                             (komponenttivienti/kirjoita-lista! "." (first parametrit))
                             (tulos 0 nil (str "Komponenttilista kirjoitettu: " (first parametrit) "/komponenttilista.json"))
                             (catch Exception e
                               (tulos 2 nil (str (ex-message e) " " (ex-data e)))))
                           (kayttovirhe "komponenttilista vaatii tasan yhden hakemiston."))

      "vie-komponentit" (if (= 1 (count parametrit))
                          (try
                            (let [{:keys [yhteensa virheita puuttuu tuntemattomat]} (komponenttivienti/vie! (first parametrit))
                                  kattavuusvirhe (cond-> []
                                                   (seq puuttuu) (conj (str "Viennistä puuttuu rekisterin komponentteja: " (str/join ", " puuttuu)))
                                                   (seq tuntemattomat) (conj (str "Viennissä on komponentteja, joita ei ole rekisterissä: " (str/join ", " tuntemattomat))))]
                              (tulos (if (or (pos? virheita) (seq kattavuusvirhe)) 1 0) nil
                                (str/join "\n" (cons (str "Komponentteja " yhteensa ", virheellisiä " virheita) kattavuusvirhe))))
                            (catch Exception e
                              (tulos 2 nil (str (ex-message e) " " (ex-data e)))))
                          (kayttovirhe "vie-komponentit vaatii tasan yhden hakemiston."))

      (kayttovirhe (if alikomento
                     (str "Tuntematon alikomento: " alikomento)
                     "Anna alikomento.")))))

(defn -main [& argumentit]
  (let [{:keys [koodi stdout stderr]} (suorita argumentit #(slurp *in*))]
    (when (seq stdout) (print stdout) (flush))
    (when (seq stderr) (binding [*out* *err*] (print stderr) (flush)))
    (shutdown-agents)
    (System/exit koodi)))
