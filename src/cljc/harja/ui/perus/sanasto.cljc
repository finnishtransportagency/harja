(ns harja.ui.perus.sanasto
  "Jaettujen komponenttiasetusten nimetyt arvot ja CSS-luokat.")

(def sanastot
  {:vali {:arvot #{:pieni :keski :suuri}
           :oletus :keski}
   :sivuleveys {:arvot #{:pieni :keski :suuri}
                :oletus :suuri}})

(defn- arvo [sanasto annettu-arvo]
  (let [{:keys [arvot oletus]} (get sanastot sanasto)
        arvo (or annettu-arvo oletus)]
    (assert (some? arvot) (str "Tuntematon sanasto: " sanasto))
    (assert (contains? arvot arvo) (str "Tuntematon arvo sanastolle " sanasto ": " arvo))
    arvo))

(defn luokat
  "Palauttaa sanaston CSS-luokan. Arvon puuttuessa käytetään sanaston oletusta.

  Kolmiargumenttinen muoto säilyttää komponentin nykyisen luokkaetuliitteen."
  ([sanasto]
   (luokat sanasto nil))
  ([sanasto annettu-arvo]
   (str "ui-" (name sanasto) "-" (name (arvo sanasto annettu-arvo))))
  ([luokka-etuliite sanasto annettu-arvo]
   (str luokka-etuliite "-" (name (arvo sanasto annettu-arvo)))))
