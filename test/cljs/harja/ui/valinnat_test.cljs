(ns harja.ui.valinnat-test
  (:require [cljs.test :as t :refer-macros [deftest is]]
            [harja.testutils.shared-testutils :as u]
            [harja.ui.valinnat :as valinnat]
            [reagent.core :as r])
  (:require-macros [harja.testutils.macros :refer [komponenttitesti]]))

(t/use-fixtures :each u/komponentti-fixture)

(deftest checkbox-pudotusvalikko-valittaa-koko-vaihtoehdon-callbackille
  (let [muutos (r/atom nil)
        valinta {:id 7 :arvo :hoito :evknumero 123
                 :nimi :kaikki :valittu? false}]
    (komponenttitesti
      [valinnat/checkbox-pudotusvalikko
       [valinta]
       #(reset! muutos [%1 %2])
       "Valinta"
       {}]
      (.click (u/sel1 "input[type='checkbox']"))
      --
      (is (= [valinta true] @muutos)))))
