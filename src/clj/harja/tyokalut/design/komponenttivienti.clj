(ns harja.tyokalut.design.komponenttivienti
  "Kokoaa Cypressin tallentamat komponenttien raakasnapshotit yhdeksi HTML-tiedostoksi design-työkalulle.

  Cypress (cypress/e2e/hallinta/ui_komponenttien_tarkastelu_vienti.cy.js) ajaa selaimessa vain DOM-sarjoittimen
  (tools/komponenttivienti/sarjoitin.js) ja kirjoittaa jokaisesta komponentista `<out>/raaka/<nro>-<id>.json`.
  Ikonien korvaus, normalisointi ja kokoaminen tehdään täällä. Vienti ei tunne yksittäisiä komponentteja."
  (:require [cheshire.core :as json]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [harja.ui.perus.rekisteri :as rekisteri])
  (:import (java.io File)
           (javax.xml.parsers DocumentBuilderFactory)
           (org.w3c.dom Element)))

(def ikonifontit
  "Fontin nimi (kuten CSS:n font-family) -> SVG-fontin polku repositorion juuresta.
  Sama nimilista annetaan Cypress-specissä sarjoittimelle."
  {"harja-icons" "resources/public/fonts/harja-icons.svg"})

(def ^:private tiedosto "komponentit.html")

;; Fontti

(defn- elementit [dokumentti nimi]
  (let [solmut (.getElementsByTagName dokumentti nimi)]
    (mapv #(.item solmut %) (range (.getLength solmut)))))

(defn- lue-dokumentti [polku]
  (let [tehdas (DocumentBuilderFactory/newInstance)]
    (.setFeature tehdas "http://xml.org/sax/features/external-general-entities" false)
    (.setFeature tehdas "http://xml.org/sax/features/external-parameter-entities" false)
    (.setFeature tehdas "http://apache.org/xml/features/nonvalidating/load-external-dtd" false)
    (with-open [syote (io/input-stream polku)]
      (.parse (.newDocumentBuilder tehdas) syote))))

(defn- luku [^Element e attribuutti nimi]
  (try
    (Double/parseDouble (.getAttribute e attribuutti))
    (catch NumberFormatException _
      (throw (ex-info (str "Ikonifontti " nimi ": " attribuutti " puuttuu tai ei ole luku") {:fontti nimi})))))

(defn lue-fontti
  "Lukee SVG-fontin glyfit: {:nimi :glyfit {koodipiste {:d :advance}} :units-per-em :ascent :descent}."
  [polku nimi]
  (let [dokumentti (lue-dokumentti polku)
        ^Element fontti (first (elementit dokumentti "font"))
        ^Element face (first (elementit dokumentti "font-face"))]
    (when-not (and fontti face)
      (throw (ex-info (str "Ikonifontti " nimi ": font- tai font-face-elementti puuttuu") {:fontti nimi})))
    {:nimi nimi
     :units-per-em (luku face "units-per-em" nimi)
     :ascent (luku face "ascent" nimi)
     :descent (luku face "descent" nimi)
     :glyfit (into {}
               (for [^Element g (elementit dokumentti "glyph")
                     :when (and (.hasAttribute g "unicode") (.hasAttribute g "d"))]
                 [(.codePointAt (.getAttribute g "unicode") 0)
                  {:d (.getAttribute g "d")
                   :advance (if (.hasAttribute g "horiz-adv-x")
                              (luku g "horiz-adv-x" nimi)
                              (luku fontti "horiz-adv-x" nimi))}]))}))

(defn lataa-ikonifontit
  "Lataa `ikonifontit` repositorion juuresta. Polun on pysyttävä repositorion sisällä."
  ([juuri] (lataa-ikonifontit juuri ikonifontit))
  ([juuri maaritykset]
   (let [juuri-polku (.toPath (.getCanonicalFile (io/file juuri)))]
     (into {}
       (for [[nimi suhteellinen] maaritykset
             :let [polku (.normalize (.resolve juuri-polku ^String suhteellinen))]]
         (do
           (when-not (.startsWith polku juuri-polku)
             (throw (ex-info (str "Ikonifontti " nimi ": polun on oltava repositorion sisällä") {:fontti nimi})))
           [nimi (lue-fontti (.toFile polku) nimi)]))))))

;; Ikonit

(defn- pyorista [n]
  (let [arvo (/ (Math/round (* n 1000.0)) 1000.0)]
    (if (== arvo (Math/rint arvo)) (str (long arvo)) (str arvo))))

(defn- luku-str [n] (if (== n (Math/rint n)) (str (long n)) (str n)))

(defn glyfi-svg
  "Yksi glyfi inline-SVG:nä. SVG-fontin y-akseli kasvaa ylöspäin, SVG:n alaspäin: sama käännös kaikille glyfeille."
  [{:keys [nimi glyfit units-per-em ascent descent]} koodi koko vari]
  (let [{:keys [d advance]} (get glyfit koodi)]
    (when-not d
      (throw (ex-info (format "Tuntematon ikoniglyfi U+%04X fontissa %s" koodi nimi) {:fontti nimi :koodi koodi})))
    (let [korkeus (- ascent descent)
          skaala (/ koko units-per-em)]
      (str "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"" (pyorista (* advance skaala))
        "\" height=\"" (pyorista (* korkeus skaala))
        "\" viewBox=\"0 0 " (luku-str advance) " " (luku-str korkeus)
        "\" fill=\"" vari "\" style=\"display:inline-block;flex:none\">"
        "<path transform=\"translate(0 " (luku-str ascent) ") scale(1 -1)\" d=\"" d "\"/></svg>"))))

(defn korvaa-ikonit
  "Korvaa sarjoittimen `ikoni-paikka`-merkit inline-SVG:llä. Tuntematon fontti tai glyfi pysäyttää korvauksen."
  [html fontit]
  (str/replace html
    #"<ikoni-paikka data-fontti=\"([^\"]*)\" data-koodit=\"([^\"]*)\" data-koko=\"([^\"]*)\" data-vari=\"([^\"]*)\"></ikoni-paikka>"
    (fn [[_ nimi koodit koko vari]]
      (let [fontti (or (get fontit nimi)
                     (throw (ex-info (str "Tuntematon ikonifontti " nimi "; lisää se muuttujaan ikonifontit") {:fontti nimi})))]
        (apply str (for [k (str/split koodit #" ")]
                     (glyfi-svg fontti (Integer/parseInt k 16) (Double/parseDouble koko) vari)))))))

;; Normalisointi ja kokoaminen

(defn normalisoi
  "Generoidut tunnisteet ja aikaleimat korvataan, jotta sama syöte tuottaa samat snapshotit."
  [html]
  (-> html
    (str/replace #"\b\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?(?:Z|[+-]\d{2}:?\d{2})?" "<aikaleima>")
    (str/replace #"(?i)\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\b" "<tunniste>")))

(defn- esc [s]
  (-> (str s) (str/replace "&" "&amp;") (str/replace "<" "&lt;")))

(defn- esc-attr [s]
  (-> (esc s) (str/replace "\"" "&quot;")))

(defn kokoa-dokumentti
  "Kaikki onnistuneet komponentit allekkain yhteen HTML-dokumenttiin. Komponentin ulkokerroksen nimi
  (`id`-attribuutti) on rekisterin `:id`; näyttönimi on vain otsikkoteksti."
  [komponentit]
  (let [runko (str/join "\n"
                (for [{:keys [id nimi html]} komponentit]
                  (str "<div id=\"" (esc-attr id) "\" style=\"display:flex;flex-direction:column;gap:8px;align-items:flex-start\">"
                    "<div style=\"font-family:'Open Sans',sans-serif;font-size:14px;font-weight:700;color:#5c5c5c\">"
                    (esc nimi) "</div>" html "</div>")))]
    (str "<!doctype html>\n<html lang=\"fi\"><head><meta charset=\"utf-8\"><title>Harjan komponentit</title></head>\n"
      "<body style=\"margin:0\"><div id=\"Harjan komponentit\" style=\"display:flex;flex-direction:column;gap:48px;"
      "padding:32px;align-items:flex-start;background-color:#fff\">\n" runko "\n</div></body></html>\n")))

(defn- tarkista-kerrosnimet
  "Sisäkerroksen nimi ei saa olla sama kuin komponentin `:id`, koska ulkokerros tunnistetaan sillä."
  [id html]
  (when (some #{id} (map second (re-seq #" id=\"([^\"]*)\"" html)))
    (throw (ex-info (str "Sisäkerroksen nimi törmää komponentin id:hen " id) {:id id}))))

(defn- kasittele
  "Yksittäisen komponentin virhe kirjataan eikä pysäytä vientiä."
  [fontit {:keys [id nimi tulos virhe]}]
  (let [html-tulos (when-not virhe
                     (try
                       (let [html (normalisoi (korvaa-ikonit (:html tulos) fontit))]
                         (tarkista-kerrosnimet id html)
                         {:html html})
                       (catch Exception e {:virhe (ex-message e)})))
        virhe (or virhe (:virhe html-tulos))]
    (cond-> {:id id :nimi nimi :virhe virhe}
      (:html html-tulos) (assoc :html (:html html-tulos)
                           :leveys (:leveys tulos) :korkeus (:korkeus tulos)
                           :varoitukset (:varoitukset tulos) :arviot (:arviot tulos)))))

(defn kokoa
  "Käsittelee raakasnapshotit (vektori {:id :nimi :tulos :virhe}) ja palauttaa {:html dokumentti :manifesti ...}."
  [raakadata fontit]
  (let [komponentit (mapv #(kasittele fontit %) raakadata)]
    {:html (kokoa-dokumentti (filter :html komponentit))
     :manifesti {:formaattiversio "0.3.0"
                 :tiedosto tiedosto
                 :komponentit (mapv #(dissoc % :html) komponentit)}}))

;; Tiedostot

(defn- lue-raakadata [^File hakemisto]
  (->> (.listFiles (io/file hakemisto "raaka"))
    (filter #(str/ends-with? (.getName ^File %) ".json"))
    (sort-by #(.getName ^File %))
    (mapv #(json/parse-string (slurp %) true))))

(defn tarkista-ulkopuolinen
  "Tuloshakemiston on oltava repositorion ulkopuolella, jotta snapshotit eivät päädy commitiin."
  [juuri out]
  (let [juuri-polku (.toPath (.getCanonicalFile (io/file juuri)))
        out-polku (.toPath (.getCanonicalFile (io/file out)))]
    (when (.startsWith out-polku juuri-polku)
      (throw (ex-info "Tuloshakemiston on oltava repositorion ulkopuolella" {:out (str out)})))
    out-polku))

(defn komponenttilista
  "Vietävät komponentit: kaikki rekisterin komponentit. Cypress käy läpi tämän listan;
  ankkuri ja valintapainike johdetaan rekisterin `ankkuri`-funktiosta. Poissuljettuja ei ole."
  []
  (mapv (fn [komponentti]
          (let [ankkuri (rekisteri/ankkuri komponentti)]
            {:id (name (:id komponentti))
             :nimi (:nimi komponentti)
             :ankkuri ankkuri
             :valinta (str ankkuri "-valinta")}))
    rekisteri/komponentit))

(defn kirjoita-lista!
  "Kirjoittaa `<out>/komponenttilista.json`, jonka Cypress-spec lukee."
  [juuri out]
  (tarkista-ulkopuolinen juuri out)
  (io/make-parents (io/file out "komponenttilista.json"))
  (.mkdirs (io/file out))
  (spit (io/file out "komponenttilista.json")
    (str (json/generate-string (komponenttilista) {:pretty true}) "\n")))

(defn kattavuus
  "Vertaa rekisterin id:itä raakadatan id:ihin. Palauttaa {:puuttuu [...] :tuntemattomat [...]}."
  [rekisterin-idt raaka-idt]
  (let [rekisteri (set rekisterin-idt)
        raaka (set raaka-idt)]
    {:puuttuu (vec (remove raaka rekisterin-idt))
     :tuntemattomat (vec (remove rekisteri raaka-idt))}))

(defn nykyinen-commit
  "HEAD-commitin sha tai nil, jos git ei ole käytettävissä."
  [juuri]
  (try
    (let [{:keys [exit out]} ((requiring-resolve 'clojure.java.shell/sh) "git" "rev-parse" "HEAD" :dir (str juuri))]
      (when (zero? exit) (str/trim out)))
    (catch Exception _ nil)))

(defn vie!
  "Lukee `<out>/raaka/*.json`, kirjoittaa `<out>/komponentit.html` ja `<out>/manifesti.json`.
  Palauttaa {:yhteensa n :virheita n :puuttuu [id] :tuntemattomat [id]}; kaksi viimeistä ovat kattavuuslöydökset."
  ([out] (vie! "." out))
  ([juuri out]
   (tarkista-ulkopuolinen juuri out)
   (let [raakadata (lue-raakadata out)
         {:keys [html manifesti]} (update (kokoa raakadata (lataa-ikonifontit juuri)) :manifesti
                                    assoc :commit (nykyinen-commit juuri))
         komponentit (:komponentit manifesti)]
     (spit (io/file out tiedosto) html)
     (spit (io/file out "manifesti.json") (str (json/generate-string manifesti {:pretty true}) "\n"))
     (merge {:yhteensa (count komponentit)
             :virheita (count (filter :virhe komponentit))}
       (kattavuus (map :id (komponenttilista)) (map :id raakadata))))))
