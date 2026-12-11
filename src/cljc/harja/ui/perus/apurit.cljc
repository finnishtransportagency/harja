(ns harja.ui.perus.apurit
  (:require [clojure.string :as str]))

(defn luokat [& luokat]
  (str/join " " (remove str/blank? luokat)))
