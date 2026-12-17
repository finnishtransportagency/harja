(ns harja.ui.perus.tokenit
  "Kanoninen tokenilähde: primitiivit (seitsemän väliä ja kaksi väriä) ja niihin viittaavat
  semanttiset tokenit. Arvot ovat merkkijonoja, jotta tuotokset eivät riipu lokaalista.
  LESS-tuotos generoidaan `lein design generoi` -komennolla; tämä nimiavaruus ei tunne
  sanastoa, rekisteriä eikä generaattoria."
  (:require [clojure.string :as str]))

(def formaattiversio
  "Rakenteen yhteensopivuus: muuttuu vain, kun dokumentin tai katalogin rakenne muuttuu."
  "1.0.0")

(def primitiivit
  "Tunnus -> {:tyyppi :mitta|:vari, :arvo merkkijono, :yksikko (vain mitalla), :less vanha LESS-nimi}."
  {:mitta-4 {:tyyppi :mitta :arvo "0.25" :yksikko :rem :less "valistys-4"}
   :mitta-8 {:tyyppi :mitta :arvo "0.5" :yksikko :rem :less "valistys-8"}
   :mitta-12 {:tyyppi :mitta :arvo "0.75" :yksikko :rem :less "valistys-12"}
   :mitta-16 {:tyyppi :mitta :arvo "1" :yksikko :rem :less "valistys-16"}
   :mitta-24 {:tyyppi :mitta :arvo "1.5" :yksikko :rem :less "valistys-24"}
   :mitta-32 {:tyyppi :mitta :arvo "2" :yksikko :rem :less "valistys-32"}
   :mitta-48 {:tyyppi :mitta :arvo "3" :yksikko :rem :less "valistys-48"}
   :harmaa-25 {:tyyppi :vari :arvo "#191919" :less "gray25"}
   :harmaa-240 {:tyyppi :vari :arvo "#F0F0F0" :less "gray240"}})

(def semanttiset
  "Tunnus -> {:tyyppi, :viittaus primitiivin tai toisen semanttisen tokenin tunnus}."
  {:vali-minimi {:tyyppi :mitta :viittaus :mitta-4}
   :vali-pieni {:tyyppi :mitta :viittaus :mitta-8}
   :vali-keskipieni {:tyyppi :mitta :viittaus :mitta-12}
   :vali-keski {:tyyppi :mitta :viittaus :mitta-16}
   :vali-suuri {:tyyppi :mitta :viittaus :mitta-24}
   :vali-erittain-suuri {:tyyppi :mitta :viittaus :mitta-32}
   :vali-valtava {:tyyppi :mitta :viittaus :mitta-48}
   :savy-neutraali-tausta {:tyyppi :vari :viittaus :harmaa-240}
   :savy-neutraali-teksti {:tyyppi :vari :viittaus :harmaa-25}})

(defn ratkaise
  "Seuraa viittausketjun primitiiviin. Palauttaa {:id primitiivin-tunnus :token primitiivi}
  tai {:virhe :tuntematon-token|:sykli, :id tunnus}."
  ([id] (ratkaise primitiivit semanttiset id))
  ([primitiivit semanttiset id]
   (loop [nykyinen id
          nahdyt #{}]
     (cond
       (contains? nahdyt nykyinen) {:virhe :sykli :id nykyinen}
       (contains? semanttiset nykyinen) (recur (get-in semanttiset [nykyinen :viittaus])
                                               (conj nahdyt nykyinen))
       (contains? primitiivit nykyinen) {:id nykyinen :token (get primitiivit nykyinen)}
       :else {:virhe :tuntematon-token :id nykyinen}))))

(defn arvo-merkkijono
  "Primitiivin arvo LESS/CSS-muodossa: `1` + `:rem` -> `1rem`, väri sellaisenaan."
  [{:keys [tyyppi arvo yksikko]}]
  (case tyyppi
    :mitta (str arvo (name yksikko))
    :vari arvo))

(defn validoi
  "Palauttaa tokenidatan virheet vektorina (tyhjä = kelvollinen)."
  ([] (validoi primitiivit semanttiset))
  ([primitiivit semanttiset]
   (let [lessit (keep :less (vals primitiivit))]
     (vec
       (remove nil?
         (concat
         (for [[id {:keys [tyyppi arvo yksikko less]}] primitiivit
               :let [virhe (cond
                             (not (string? arvo)) :arvo-ei-merkkijono
                             (not (string? less)) :less-puuttuu
                             (and (= tyyppi :mitta) (not= yksikko :rem)) :yksikko
                             (and (= tyyppi :mitta) (not (re-matches #"\d+(\.\d+)?" arvo))) :mitan-muoto
                             (and (= tyyppi :vari) (not (re-matches #"#[0-9A-F]{6}" arvo))) :varin-muoto
                             (not (#{:mitta :vari} tyyppi)) :tyyppi)]
               :when virhe]
           {:virhe virhe :id id})
         (for [[less n] (frequencies lessit)
               :when (> n 1)]
           {:virhe :less-duplikaatti :less less})
         (for [id (keys semanttiset)
               :let [{:keys [virhe] :as tulos} (ratkaise primitiivit semanttiset id)]]
           (if virhe
             (assoc tulos :semanttinen id)
             (when (not= (get-in semanttiset [id :tyyppi]) (get-in tulos [:token :tyyppi]))
               {:virhe :tyyppi-ei-vastaa :id id})))
         (when-let [limittain (seq (filter #(and (contains? primitiivit %) (contains? semanttiset %))
                                           (keys semanttiset)))]
           (map (fn [id] {:virhe :tunnus-paallekkain :id id}) limittain))))))))

(defn less-rivit
  "Primitiivien LESS-määritelmät järjestettynä tunnuksen mukaan (`@nimi: arvo;`)."
  ([] (less-rivit primitiivit))
  ([primitiivit]
   (->> primitiivit
        (sort-by (comp name key))
        (map (fn [[_ {:keys [less] :as token}]]
               (str "@" less ": " (arvo-merkkijono token) ";"))))))

(defn less-tiedosto
  "Generoidun LESS-tiedoston koko sisältö. Otsikko kirjoitetaan `//`-riveinä, jotta lessc ei
  kopioi sitä CSS:ään."
  []
  (str (str/join "\n"
                 (concat ["// GENEROITU TIEDOSTO - ÄLÄ MUOKKAA KÄSIN."
                          "// Lähde: src/cljc/harja/ui/perus/tokenit.cljc"
                          "// Päivitä komennolla: lein design generoi"]
                         (less-rivit)))
       "\n"))
