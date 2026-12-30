(ns harja.kyselyt.ajastetut-tehtavat-kyselyt
  (:require [jeesql.core :refer [defqueries]]))

(defqueries "harja/kyselyt/ajastetut_tehtavat_kyselyt.sql"
  {:positional? true})

(declare lisaa_ajastettu_tehtava!
  hae-viimeisin-onnistunut-ajokerta
  aloita-jatkuva-ajo<!
  paivita-jatkuvan-ajon-tila!
  pyyda-jatkuvan-ajon-pysaytysta!
  paata-keskeytyneet-tieturvallisuuspeiton-ajot!
  jatkuvan-ajon-pysaytys-pyydetty
  hae-viimeisin-jatkuva-ajo
  hae-jatkuvan-ajon-historia
  aloita-tieturvallisuuspeiton-paivitys<!
  paata-tieturvallisuuspeiton-paivitys!
  paivita-tieturvallisuuspeiton-paivityksen-edistyminen!
  hae-viimeisin-tieturvallisuuspeiton-yritys
  hae-viimeisin-onnistunut-tieturvallisuuspeiton-paivitys)

(defn aloita-jatkuva-ajo-lokilla<!
  "Sovittaa jatkuvan ajon lokirajauksen tietokannan INSERT-kyselylle.
  Yleinen ajomoottori ei tunne näitä tietokantasarakkeita."
  [db parametrit]
  (let [loki-rajaus (if (contains? parametrit :loki-rajaus)
                      (:loki-rajaus parametrit)
                      {})
        sallitut-avaimet #{:urakka_id :hoitokauden_alkuvuosi :evk_id}]
    (when-not (map? loki-rajaus)
      (throw (ex-info "Jatkuvan ajon lokirajaus ei ole map"
               {:kentta :loki-rajaus
                :odotettu "map, joka sisältää vain sallitut tietokanta-avaimet"
                :todellinen-tyyppi (type loki-rajaus)})))
    (when-let [tuntematon (seq (remove sallitut-avaimet (keys loki-rajaus)))]
      (throw (ex-info "Jatkuvan ajon lokirajauksessa on tuntemattomia kenttiä"
               {:kentta (first tuntematon)
                :odotettu sallitut-avaimet
                :todellinen-tyyppi (type (get loki-rajaus (first tuntematon)))})))
    (let [parametrit (dissoc parametrit :loki-rajaus)
          loki-parametrit (merge {:urakka_id nil
                                  :hoitokauden_alkuvuosi nil
                                  :evk_id nil}
                            (select-keys loki-rajaus sallitut-avaimet))
          parametrit (merge parametrit loki-parametrit)]
      (doseq [[kentta odotettu?] [[:urakka_id #(or (nil? %) (pos-int? %))]
                                  [:evk_id #(or (nil? %) (pos-int? %))]
                                  [:hoitokauden_alkuvuosi #(or (nil? %) (int? %))]]]
        (let [arvo (get parametrit kentta)]
          (when-not (odotettu? arvo)
            (throw (ex-info "Jatkuvan ajon lokirajauksen skalaari ei vastaa sopimusta"
                     {:kentta kentta
                      :odotettu (if (= kentta :hoitokauden_alkuvuosi)
                                  "nil tai kokonaisluku"
                                  "nil tai positiivinen kokonaisluku")
                      :todellinen-tyyppi (type arvo)})))))
      (aloita-jatkuva-ajo<! db parametrit))))
