(ns harja.kyselyt.kayttoliittyma-inventaario
  (:require [jeesql.core :refer [defqueries]]))

(declare hae-tarkistetut-kohteet tallenna-tarkistus!)

(defqueries "harja/kyselyt/kayttoliittyma_inventaario.sql")
