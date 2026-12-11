(ns harja.kyselyt.kustannusarvioidut-tyot
  (:require [jeesql.core :refer [defqueries]]))

(defqueries "harja/kyselyt/kustannusarvioidut_tyot.sql"
  {:positional? false})

(declare merkitse-maksuerat-likaisiksi! hae-rahavarauskustannus
  hae-tavoitehinnan-ulkopuolisen-rahavarauksen-toimenpideinstanssi
  merkitse-kustannussuunnitelmat-likaisiksi! hae-urakan-suunnitellut-tavoitehinnan-ulkopuoliset-rahavaraukset
  hae-tavoitehinnan-ulkopuolinen-rahavarauskustannus)
