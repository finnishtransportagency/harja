(ns harja.kyselyt.tieturvallisuuspeitto
  (:require [jeesql.core :refer [defqueries]]))

(defqueries "harja/kyselyt/tieturvallisuuspeitto.sql")

(declare hae-puuttuvat-jaksot hae-ajon-rajaukset laske-urakan-jakso
  tallenna-urakan-jakso! hae-erittely)

