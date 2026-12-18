(ns harja.tyokalut.json-validointi-v2-test
  (:require [clojure.test :refer [deftest is]]
            [harja.palvelin.integraatiot.api.tyokalut.virheet :as virheet]
            [harja.tyokalut.json-validointi-v2 :as json]))

(deftest networknt-validioi-draft-2020-12-skeeman
  (let [json-data "{\"huomiot\":[{\"tunniste\":{\"id\":1}}]}"
        validoi (json/tee-validaattori
                 "api-v2/schemas/kirjaus-response.schema.json")]
    (is (nil? (validoi json-data)))))

(deftest networknt-hylkaa-virheellisen-datan
  (let [json-data "{\"huomiot\":[{\"tunniste\":{\"id\":\"ei-numero\"}}]}"
        validoi (json/tee-validaattori
                 "api-v2/schemas/kirjaus-response.schema.json")]
    (try
      (validoi json-data)
      (is false "NetworkNT ei hylännyt virheellistä JSON-dataa")
      (catch Throwable virhe
        (is (= virheet/+invalidi-json+
               (:type (ex-data virhe))))))))
