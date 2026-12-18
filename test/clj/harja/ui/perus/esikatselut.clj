(ns harja.ui.perus.esikatselut
  "Lukee testejä varten, mitä esikatseluja tarkastelusivulle on lisätty"
  (:require [clojure.java.io :as io]
            [clojure.string :as str]))

(defn- lue-rekisteroinnit [tiedosto]
  ;; Testi etsii jokaiselle komponentille (register! ...) -kutsun
  (binding [*read-eval* false]
    (with-open [lukija (java.io.PushbackReader. (io/reader tiedosto))]
      (into []
        (keep (fn [lomake]
                (when (and (seq? lomake) (= 'register! (first lomake)))
                  (let [[_ id renderoijat] lomake]
                    (assoc renderoijat :id id)))))
        (take-while #(not= ::loppu %) (repeatedly #(read lukija false ::loppu)))))))

(def rekisteroinnit
  (->> (file-seq (io/file "src/cljs/harja/views/hallinta/tyokalut/ui_komponenttien_tarkastelu"))
    (filter #(str/ends-with? (str %) ".cljs"))
    (mapcat lue-rekisteroinnit)
    vec))

(def renderoitavat
  (into #{} (comp (filter :renderoi) (map :id)) rekisteroinnit))
