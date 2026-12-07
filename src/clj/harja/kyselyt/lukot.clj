(ns harja.kyselyt.lukot
  (:require [jeesql.core :refer [defqueries]])
  (:import (java.util UUID)))

(defqueries "harja/kyselyt/lukot.sql"
  {:positional? true})

(declare aseta-lukko avaa-lukko uudista-lukko vapauta-lukko
         varaa-istuntolukko vapauta-istuntolukko)

(defn varaa-lukko! [db tunniste aikaraja]
  (let [omistaja (str (UUID/randomUUID))]
    (when (:aseta_lukko (first (aseta-lukko db tunniste omistaja aikaraja)))
      omistaja)))

(defn aseta-lukko? [db tunniste aikaraja]
  (some? (varaa-lukko! db tunniste aikaraja)))

(defn avaa-lukko? [db tunniste]
  (:avaa_lukko (first (avaa-lukko db tunniste))))

(defn uudista-lukko? [db tunniste omistaja]
  (true? (:uudistettu (first (uudista-lukko db tunniste omistaja)))))

(defn vapauta-lukko! [db tunniste omistaja]
  (true? (:vapautettu (first (vapauta-lukko db tunniste omistaja)))))
