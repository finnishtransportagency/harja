(ns harja.kyselyt.tieturvallisuuspeitto
  (:require [jeesql.core :refer [defqueries]]))

(defqueries "harja/kyselyt/tieturvallisuuspeitto.sql")

(declare hae-puuttuvat-jaksot laske-urakan-jakso hae-erittely tallenna-urakan-jakso!)

