(ns harja.kyselyt.ajastetut-tehtavat-kyselyt
(:require [jeesql.core :refer [defqueries]]))

(defqueries "harja/kyselyt/ajastetut_tehtavat_kyselyt.sql"
  {:positional? true})

(declare lisaa_ajastettu_tehtava!
  hae-viimeisin-onnistunut-ajokerta
         aloita-jatkuva-ajo<!
         paivita-jatkuvan-ajon-tila!
         pyyda-jatkuvan-ajon-pysaytysta!
         jatkuvan-ajon-pysaytys-pyydetty
         hae-viimeisin-jatkuva-ajo
  aloita-tieturvallisuuspeiton-paivitys<!
  paata-tieturvallisuuspeiton-paivitys!
  paivita-tieturvallisuuspeiton-paivityksen-edistyminen!
  hae-viimeisin-tieturvallisuuspeiton-yritys
  hae-viimeisin-onnistunut-tieturvallisuuspeiton-paivitys)
