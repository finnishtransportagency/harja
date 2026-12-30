(ns harja.kyselyt.tieturvallisuuspeitto-kyselyt
  (:require [jeesql.core :refer [defqueries]]))

(defqueries "harja/kyselyt/tieturvallisuuspeitto.sql")

(declare hae-laskettavat-tieturvallisuuspeiton-jaksot hae-yoajon-alku hae-tieturvallisuuspeiton-kattavuus hae-ajon-rajaukset laske-urakan-tieturvallisuuspeitto
  hae-peittokartan-jakso tallenna-urakan-jakso! hae-tieturvallisuuspeiton-erittely)
