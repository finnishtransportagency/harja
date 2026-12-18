(ns harja.tyokalut.json-validointi-v2
  (:require [harja.palvelin.integraatiot.api.tyokalut.virheet :as virheet]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [taoensso.timbre :as log]
            [slingshot.slingshot :refer [throw+]])
  (:import (com.networknt.schema InputFormat SchemaLocation SchemaRegistry SpecificationVersion)
           (com.networknt.schema.resource InputStreamSource ResourceLoader SchemaLoader)))

(defn- formatoi-validointivirheet [skeema validointivirheet]
  (str skeema ": " (str/join "\n" validointivirheet)))

(defn- kasittele-validointivirheet [skeema validointivirheet]
  (log/warn (format "JSON ei ole validia (skeema: %s)." skeema))
  (throw+ {:type    virheet/+invalidi-json+
           :virheet [{:koodi  virheet/+invalidi-json-koodi+
                      :viesti (str "JSON ei ole validia: "
                                   (formatoi-validointivirheet skeema validointivirheet))}]}))

(defn- tee-networknt-resurssilataaja []
  (reify ResourceLoader
    (getResource [_ iri]
      (try
        (let [stream (io/input-stream (java.net.URI. (str iri)))]
          (reify InputStreamSource
            (getInputStream [_] stream)))
        (catch java.io.IOException _ nil)))))

(def networknt-skeemarekisteri
  (let [resurssilataaja (tee-networknt-resurssilataaja)
        skeemalataaja (-> (SchemaLoader/builder)
                          (.resourceLoaders
                           (reify java.util.function.Consumer
                             (accept [_ resurssilataajat]
                               (.add ^com.networknt.schema.resource.ResourceLoaders$Builder
                                     resurssilataajat
                                     resurssilataaja))))
                          (.build))]
    (-> (SchemaRegistry/builder)
        (.defaultDialectId (.getDialectId SpecificationVersion/DRAFT_2020_12))
        (.schemaLoader skeemalataaja)
        (.build))))

(defn- lue-skeema* [skeemaresurssin-polku]
  (let [resurssi (io/resource skeemaresurssin-polku)]
    (when-not resurssi
      (throw (ex-info "JSON-skeeman resurssia ei löytynyt"
                      {:skeemaresurssin-polku skeemaresurssin-polku})))
    (.getSchema networknt-skeemarekisteri
                (SchemaLocation/of (str resurssi))
                (slurp resurssi)
                InputFormat/JSON)))

(def lue-skeema (memoize lue-skeema*))

(defn validoi
  [skeemaresurssin-polku json]
  (let [validointivirheet (try
                            (let [skeema (lue-skeema skeemaresurssin-polku)]
                              (.validate skeema json InputFormat/JSON))
                            (catch Exception e
                              [e]))]
    (when (seq validointivirheet)
      (kasittele-validointivirheet
       skeemaresurssin-polku
       (mapv #(.getMessage %) validointivirheet)))))

(defn tee-validaattori
  [skeemaresurssin-polku]
  (let [skeema (lue-skeema skeemaresurssin-polku)]
    (fn [json]
      (let [validointivirheet (try
                                (.validate skeema json InputFormat/JSON)
                                (catch Exception e
                                  [e]))]
        (when (seq validointivirheet)
          (kasittele-validointivirheet
           skeemaresurssin-polku
           (mapv #(.getMessage %) validointivirheet)))))))
