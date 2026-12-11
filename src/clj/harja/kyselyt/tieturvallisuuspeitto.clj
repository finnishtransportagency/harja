(ns harja.kyselyt.tieturvallisuuspeitto
  (:require [jeesql.core :refer [defqueries]]))

(defqueries "harja/kyselyt/tieturvallisuuspeitto.sql")

(declare hae-laskettavat-jaksot hae-yoajon-alku hae-ajon-rajaukset laske-urakan-jakso
  hae-peittokartan-jakso tallenna-urakan-jakso! hae-erittely)
