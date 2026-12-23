(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.simulaattori-ikonit
  (:require [harja.ui.ikonit :as ikonit]
            [harja.ui.perus.sanasto :as sanasto]))

(def ^:private renderoijat
  {:lisaa [ikonit/livicon-plus]
   :vahvista [ikonit/harja-icon-status-selected]
   :peruuta [ikonit/harja-icon-action-undo]
   :lataa [ikonit/harja-icon-action-download]
   :raportti [ikonit/livicon-document-full]
   :huomio [ikonit/harja-icon-status-alert]})

(defn renderoi [tunnus]
  (when (and tunnus (not= "" tunnus))
    (assert (sanasto/arvo? :ikoni tunnus)
      (str "Tuntematon ikonitunnus " tunnus ". Käytä sanaston :ikoni arvoa."))
    (let [ikoni (get renderoijat tunnus)]
      (assert ikoni
        (str "Ikonisanaston renderoija puuttuu tunnukselta " tunnus "."))
      ikoni)))
