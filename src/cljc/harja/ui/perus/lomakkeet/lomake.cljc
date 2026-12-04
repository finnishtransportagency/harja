(ns harja.ui.perus.lomakkeet.lomake
  (:require [clojure.string :as str]
            [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]))

(defn lomake
  "Kokoaa rekisteröidyt lomakelapset lomakkeeksi ja delegoi submitin käyttöpaikalle."
  [{:keys [id otsikko submit-fn data-cy luokka vali]
    :or {vali :keski}} & lapset]
  {:pre [(and (string? id) (not (str/blank? id)))
         (fn? submit-fn)]}
  (let [otsikko-id (when otsikko (str id "-otsikko"))
        alku [:form {:id id
                     :class (apurit/luokat "ui-lomake" (sanasto/luokat :vali vali) luokka)
                     :data-cy (or data-cy id)
                     :aria-labelledby otsikko-id
                     :on-submit (fn [tapahtuma]
                                  #?(:clj ((:preventDefault tapahtuma))
                                     :cljs (.preventDefault tapahtuma))
                                  (submit-fn))}]]
    (into (cond-> alku
            otsikko (conj [:h2 {:id otsikko-id
                                :class "ui-lomake-otsikko"}
                           otsikko]))
      lapset)))
