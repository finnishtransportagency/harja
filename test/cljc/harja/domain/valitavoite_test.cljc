(ns harja.domain.valitavoite-test
  (:require [clojure.test :refer [deftest is testing]]
            [harja.domain.valitavoite :as vt]))

;; Päivämäärät ovat java.util.Date -arvoja, joten testi ajetaan vain JVM:llä
#?(:clj
   (deftest myohastynyt-test
     (let [mennyt #inst "2000-01-01T00:00:00.000-00:00"
           tuleva #inst "2999-01-01T00:00:00.000-00:00"]
       (testing "Ei takarajaa ei ole myöhässä"
         (is (false? (vt/myohastynyt? {:takaraja nil :valmispvm nil}))))
       (testing "Takaraja ylitetty ilman valmistumista on myöhässä"
         (is (true? (vt/myohastynyt? {:takaraja mennyt :valmispvm nil}))))
       (testing "Takaraja tulevaisuudessa ei ole myöhässä"
         (is (false? (vt/myohastynyt? {:takaraja tuleva :valmispvm nil}))))
       (testing "Valmistunut takarajan jälkeen on myöhässä"
         (is (true? (vt/myohastynyt? {:takaraja mennyt
                                      :valmispvm #inst "2001-01-01T00:00:00.000-00:00"}))))
       (testing "Takarajapäivänä kellonajan kanssa valmistunut ei ole myöhässä"
         (is (false? (vt/myohastynyt? {:takaraja #inst "2001-01-01T12:00:00.000-00:00"
                                       :valmispvm #inst "2001-01-01T15:00:00.000-00:00"}))))
       (testing "Valmistunut ennen takarajaa ei ole myöhässä"
         (is (false? (vt/myohastynyt? {:takaraja tuleva
                                       :valmispvm mennyt})))))))
