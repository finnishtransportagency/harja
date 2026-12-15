(ns harja.palvelin.palvelut.hallinta.kayttoliittyma-inventaario-palvelu
  (:require [com.stuartsierra.component :as component]

            [harja.domain.roolit :as roolit]
            [harja.domain.kayttoliittyma-inventaario :as inventaario]

            [harja.kyselyt.kayttoliittyma-inventaario :as kyselyt]
            [harja.palvelin.komponentit.http-palvelin :refer [julkaise-palvelu poista-palvelut]]))


(defn- hae-tarkistetut-kohteet [db kayttaja]
  (roolit/vaadi-rooli kayttaja roolit/jarjestelmavastaava)
  (mapv :id (kyselyt/hae-tarkistetut-kohteet db)))


(defn- tallenna-tarkistus [db kayttaja {:keys [id tarkistettu?]}]
  (roolit/vaadi-rooli kayttaja roolit/jarjestelmavastaava)
  (when-not (and
              (boolean? tarkistettu?)
              (some #(= (:id %) id) inventaario/kohteet))
    (throw (IllegalArgumentException. "Virheellinen käyttöliittymäinventaarion kohde tai tarkistustieto.")))

  (let [data {:id id :tarkistettu? tarkistettu?}]
    (kyselyt/tallenna-tarkistus! db data)
    data))


(defrecord KayttoliittymaInventaario []
  component/Lifecycle
  (start [{:keys [http-palvelin db] :as this}]

    (julkaise-palvelu http-palvelin :hae-kayttoliittyma-inventaario
      (fn [kayttaja _]
        (hae-tarkistetut-kohteet db kayttaja)))

    (julkaise-palvelu http-palvelin :tallenna-kayttoliittyma-inventaarion-tarkistus
      (fn [kayttaja tieto]
        (tallenna-tarkistus db kayttaja tieto)))
    this)

  (stop [{:keys [http-palvelin] :as this}]
    (poista-palvelut http-palvelin
      :hae-kayttoliittyma-inventaario
      :tallenna-kayttoliittyma-inventaarion-tarkistus)
    this))
