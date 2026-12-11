(ns harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu.simulaattori-ikonit
  (:require [harja.ui.ikonit :as ikonit]))

(defn renderoi [tunnus]
  (case tunnus
    :lisaa [ikonit/livicon-plus]
    :vahvista [ikonit/harja-icon-status-selected]
    :peruuta [ikonit/harja-icon-action-undo]
    :lataa [ikonit/harja-icon-action-download]
    :raportti [ikonit/livicon-document-full]
    :huomio [ikonit/harja-icon-status-alert]
    nil))
