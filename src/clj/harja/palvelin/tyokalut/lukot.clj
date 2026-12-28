(ns harja.palvelin.tyokalut.lukot
  "Lukkojen käyttäminen tietokannan kanssa. Mahdollistaa joko toiminnon ajamisen niin, että se ajetaan vain, jos
  lukko saadaan asetettua tai että jäädään odottamana lukon avautumista. Tarvitaan mm. monistetussa
  palvelinympäristössä, jossa tiettyjä toimintoja halutaan ajaa vain yhdellä nodella kerrallaan. Oletuksena kaikki lukot
  vanhenevat tunnin kuluessa."
  (:require [clojure.java.jdbc :as jdbc]
            [clojure.string :as str]
            [harja.kyselyt.lukot :as lukko]
            [taoensso.timbre :as log]))

(defn- istuntolukon-tulos! [rivit kentta kuvaus]
  (let [rivi (when (and (sequential? rivit) (= 1 (count rivit))) (first rivit))]
    (when-not (and (map? rivi) (boolean? (get rivi kentta)))
      (throw (ex-info (str "Istuntolukon " kuvaus " ei sisällä yhtä totuusarvoa")
               {:kentta kentta
                :odotettu "yksi rivi, jossa totuusarvo"
                :tuloksen-tyyppi (type rivit)
                :arvon-tyyppi (type (get rivi kentta))})))
    (get rivi kentta)))

(defn- katkaise-yhteys! [yhteys virhe]
  (try
    (.abort ^java.sql.Connection (:connection yhteys)
            (reify java.util.concurrent.Executor
              (execute [_ tehtava] (.run ^Runnable tehtava))))
    (catch Exception sulkemisvirhe
      (.addSuppressed virhe sulkemisvirhe))))

(defn- vapauta-istuntolukko! [yhteys nimiavaruus tunniste]
  (when-not (istuntolukon-tulos!
              (lukko/vapauta-istuntolukko yhteys nimiavaruus tunniste) :vapautettu "vapautustulos")
    (throw (ex-info "Istuntolukon vapautus epäonnistui" {:tunniste tunniste}))))

(defn aja-istuntolukolla [db tunniste suorita]
  (when-not (and (string? tunniste) (not (str/blank? tunniste)))
    (throw (ex-info "Istuntolukon tunnisteen on oltava epätyhjä merkkijono"
             {:kentta :tunniste :tyyppi (type tunniste)})))
  (when-not (fn? suorita)
    (throw (ex-info "Istuntolukon suorita-kentän on oltava funktio"
             {:kentta :suorita :tyyppi (type suorita)})))
  (jdbc/with-db-connection [yhteys db]
    (let [nimiavaruus "harja.ajot"
          saatu (try
                  (istuntolukon-tulos!
                    (lukko/varaa-istuntolukko yhteys nimiavaruus tunniste) :saatu "varaustulos")
                  (catch Exception e
                    (katkaise-yhteys! yhteys e)
                    (throw e)))]
      (if-not saatu
        {:tila :lukossa}
        (let [tulos (try
                      ;; Uusinta tarvitsee oman yhteyden, kun ajon yhteys suorittaa pitkää kyselyä.
                      (suorita (with-meta yhteys (assoc (meta yhteys) ::alkuperainen-db db)))
                      (catch Throwable ajovirhe
                        ;; Ajon virhe on alkuperäinen syy, joten vapautuksen virhe ei saa korvata sitä.
                        (try
                          (vapauta-istuntolukko! yhteys nimiavaruus tunniste)
                          (catch Throwable vapautusvirhe
                            (log/error vapautusvirhe "Istuntolukon vapautus epäonnistui ajon virheen jälkeen" tunniste)
                            (.addSuppressed ajovirhe vapautusvirhe)
                            (katkaise-yhteys! yhteys ajovirhe)))
                        (throw ajovirhe)))]
          (try
            (vapauta-istuntolukko! yhteys nimiavaruus tunniste)
            (catch Throwable vapautusvirhe
              (katkaise-yhteys! yhteys vapautusvirhe)
              (throw vapautusvirhe)))
          tulos)))))

(defn aja-lukkoa-uusien [db tunniste omistaja aikaraja suorita]
  (let [tausta-db (or (::alkuperainen-db (meta db)) db)
        lopeta (promise)
        odotus-ms (* 1000 (max 1 (quot aikaraja 3)))
        uusinta (future
                  (loop []
                    (when (= ::jatka (deref lopeta odotus-ms ::jatka))
                      (try
                        (when-not (lukko/uudista-lukko? tausta-db tunniste omistaja)
                          (log/error "Lukon uusinta epäonnistui" {:tunniste tunniste}))
                        (catch java.sql.SQLException e
                          (log/error e "Lukon uusinta epäonnistui" {:tunniste tunniste})))
                      (recur))))]
    (try
      (suorita)
      (finally
        (deliver lopeta true)
        (when (= ::aikakatkaisu (deref uusinta 1000 ::aikakatkaisu))
          (future-cancel uusinta))))))

(defn aja-toiminto [db tunniste toiminto-fn]
  (try
    (toiminto-fn)
    (catch Exception e
      (throw e))
    (finally
      (log/info "aja-toiminto valmis tunnisteella: " tunniste)
      ;; Jotta vältetään turha uudestaan ajaminen app1 ja app2, ei avata lukkoa toiminnon valmistuttua,
      ;; vaan nojataan lukon vanhenemisaikaan, joka tarkistetaan aseta-lukko SQL-funktiossa.
      ;(lukko/avaa-lukko? db tunniste)
      )))

;; Tämän pitäisi olla optimaalinen default-aika, joka riittä estämään useimmat duplikaattiajot usean noden ympäristössä
;; duplikaatteja on syntynyt erityisesti toistuvaa ajasta-minuutin-valein funktiota käytettäessä
;; 2 minuuttia, eli sekunnit * minuutit, ks. SQL-funktio aseta_lukko
(def default-lukon-vanhenemisaika (* 60 2))

(defn yrita-ajaa-lukon-kanssa
  "Yritä ajaa annettu funktio lukon kanssa. Jos lukko on lukittuna, ei toimintoa ajeta.
  Palauttaa true jos toiminto ajettiin, false muuten.
  Huom! Vanhenemisaika täytyy aina antaa, jotta lukko ei jää virhetilanteessa ikuisesti kiinni."
  ([db tunniste toiminto-fn] (yrita-ajaa-lukon-kanssa db tunniste toiminto-fn default-lukon-vanhenemisaika))
  ([db tunniste toiminto-fn vanhenemisaika]
   (if (lukko/aseta-lukko? db tunniste vanhenemisaika)
     (do
       (log/info (format "Lukkoa: %s ei ole asetettu. Voidaan ajaa toiminto." tunniste))
       (aja-toiminto db tunniste toiminto-fn)
       true)
     (do
       (log/info (format "Lukko: %s on asetettu. Toimintoa ei voida ajaa." tunniste))
       false))))

(defn aja-lukon-kanssa
  "Ajaa toiminnon lukon kanssa. Odottaa kunnes lukko on vapaana.
  Huom! Vanhenemisaika täytyy aina antaa, jotta lukko ei jää virhetilanteessa ikuisesti kiinni."
  ([db tunniste toiminto-fn]
   (aja-lukon-kanssa db tunniste toiminto-fn default-lukon-vanhenemisaika))
  ([db tunniste toiminto-fn vanhenemisaika]
   (aja-lukon-kanssa db tunniste toiminto-fn vanhenemisaika 1))
  ([db tunniste toiminto-fn vanhenemisaika odotusvali]
   (let [odotusvali (* odotusvali 1000)]
     (loop []
       (if (lukko/aseta-lukko? db tunniste vanhenemisaika)
         (aja-toiminto db tunniste toiminto-fn)
         (do
           (Thread/sleep odotusvali)
           (recur)))))))