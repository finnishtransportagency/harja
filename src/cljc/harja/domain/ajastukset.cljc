(ns harja.domain.ajastukset)

(def +historiatayton-kohteet+
     [{:id :kaikki :nimi "Kaikki"}
      {:id :urakka :nimi "Urakka"}
      {:id :elinvoimakeskus :nimi "Elinvoimakeskus"}])

(defn historiatayton-hoitovuodet
      [kohde valittu-urakka-id valittu-evk-id urakat]
      (->> urakat
        (filter
         (fn [urakka]
             (case kohde
                   :urakka (= valittu-urakka-id (:id urakka))
                   :elinvoimakeskus (= valittu-evk-id (:evk-id urakka))
                   true)))
        (mapcat :hoitovuodet)
        distinct
        sort
        vec))

(defn historiatayton-rajaus-valmis?
      [kohde valittu-urakka-id valittu-evk-id]
      (case kohde
            :urakka (pos-int? valittu-urakka-id)
            :elinvoimakeskus (pos-int? valittu-evk-id)
            :kaikki true
            false))

(defn historiatayton-maksimiaika-kelvollinen?
      [minimiaika maksimiaika valittu-aika]
      (and (some? valittu-aika)
           (<= minimiaika valittu-aika maksimiaika)))

(defn historiatayton-kaynnissa? [viimeisin-ajo]
      (contains? #{"aloitettu" "kaynnissa"}
                 (some-> viimeisin-ajo :tila name)))

(defn historiatayton-virhe [viimeisin-ajo]
      (let [{:keys [urakka-id jakso-alku jakso-loppu]}
            (get-in viimeisin-ajo [:virhe-tiedot :tyoyksikko])]
           (when urakka-id
                 (str "Virhe urakassa " urakka-id
                      ", jaksolla " jakso-alku " – " jakso-loppu "."))))
