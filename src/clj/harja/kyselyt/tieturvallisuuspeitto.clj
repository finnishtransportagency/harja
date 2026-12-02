(ns harja.kyselyt.tieturvallisuuspeitto
  (:require [jeesql.core :refer [defqueries]]))

(defqueries "harja/kyselyt/tieturvallisuuspeitto.sql")

(declare hae-laskettavat-jaksot hae-ajon-rajaukset laske-urakan-jakso
  hae-diagnostiikka-jakso tallenna-urakan-jakso! hae-erittely)
