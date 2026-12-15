(ns harja.ui.perus.lomakkeet.lomake
  (:require [harja.ui.perus.apurit :as apurit]
            [harja.ui.perus.sanasto :as sanasto]
            [harja.ui.perus.asetusvalidointi :as asetusvalidointi]))

(defn lomake
  "Kokoaa rekisteröidyt lomakelapset lomakkeeksi ja delegoi submitin käyttöpaikalle."
  [{:keys [id otsikko submit-fn data-cy luokka vali]
    :or {vali :keski}
    :as asetukset} & lapset]
  (asetusvalidointi/varmista! :lomake asetukset)
  (let [otsikko-id (when otsikko (str id "-otsikko"))
        alku [:form {:id id
                     :class (apurit/luokat "ui-lomake" (sanasto/luokka :vali vali) luokka)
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
