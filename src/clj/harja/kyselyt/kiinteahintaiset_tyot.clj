(ns harja.kyselyt.kiinteahintaiset-tyot
  (:require [jeesql.core :refer [defqueries]]))

(defqueries "harja/kyselyt/kiinteahintaiset_tyot.sql"
  {:positional? true})

(declare merkitse-maksuerat-likaisiksi-hoidonjohdossa! merkitse-kustannussuunnitelmat-likaisiksi!)
