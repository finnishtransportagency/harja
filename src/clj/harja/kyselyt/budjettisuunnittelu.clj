(ns harja.kyselyt.budjettisuunnittelu
  (:require [harja.domain.mhu :as mhu]
            [harja.pvm :as pvm]
            [jeesql.core :refer [defqueries]]))

(defqueries "harja/kyselyt/budjettisuunnittelu.sql"
  {:positional? false})

(declare lisaa-suunnitelmalle-tila hae-urakan-tavoitehintojen-tilat hae-budjettitavoite hae-valikatselmus-siirrot-ed-vuodelta
  onko-kustannussuunnitelma-vahvistettu hae-suunnitelman-tilat paivita-kiinteahintaiset-tyot-indeksille!
  paivita-kustannusarvioidut-tyot-indeksille! paivita-johto-ja-hallintokorvaus-indeksille!
  paivita-urakka-tavoite-indeksille! tallenna-budjettitavoite<! paivita-budjettitavoite<!
  paivita-yksikkohintaiset-tyot-indeksille! hae-urakoiden-tarjoushinnat paivita-tarjoushinta<! lisaa-tarjoushinta<!
  hae-kiinteat-kustannukset hae-arvioidut-kustannukset hae-johto-ja-hallintokorvauksen-tehtavaryhma
  hae-johto-ja-hallintokorvauksen-toimenpide johto-ja-hallintokorvaukset-analytiikan-kustannustensuunnitteluun
  vahvista-tai-kumoa-indeksikorjaukset-jh-korvauksille! merkitse-urakan-tavoitteiden-indeksikorjaukset-vahvistetuksi!
  hae-suunnitelman-osan-tila-hoitovuodelle vahvista-suunnitelman-osa-hoitovuodelle
  kumoa-suunnitelman-osan-vahvistus-hoitovuodelle hae-johto-ja-hallintokorvaukset hae-omat-johto-ja-hallintokorvaukset
  hae-urakan-omat-jh-toimenkuvat lisaa-oma-johto-ja-hallintokorvaus-toimenkuva<!)

(defn redusoi-suunnitelutilat
  [tilat tila]
  (let [{:keys [hoitovuosi osio vahvistettu]} tila
        osio (keyword osio)]
    (assoc-in tilat [osio hoitovuosi] vahvistettu)))

(defn urakan-tavoitehintojen-tilat [db urakka-id]
  (hae-urakan-tavoitehintojen-tilat db {:urakka urakka-id}))

(defn budjettitavoite-vuodelle [db urakka-id hoitokauden-alkuvuosi]
  (->>
    (hae-budjettitavoite db {:urakka urakka-id})
    (filter #(= hoitokauden-alkuvuosi (:hoitokauden-alkuvuosi %)))
    first))

(defn paivita-kustannusuunnitelman-tila [db kayttaja-id urakka-id urakan-alkupvm kasiteltavat-vuodet osio-tyyppi]
  (doseq [vuosi kasiteltavat-vuodet
          :let [osion-tila (osio-tyyppi
                             (reduce redusoi-suunnitelutilat
                               {} (hae-suunnitelman-tilat db {:urakka urakka-id})))
                hoitokauden-nro (pvm/paivamaara->mhu-hoitovuosi-nro
                                  urakan-alkupvm
                                  (pvm/->pvm (str "01.11." vuosi)))
                vuoden-tila (when osion-tila
                              (get osion-tila hoitokauden-nro))
                _ (when-not vuoden-tila
                    ;; Lisätään vain rivi tauluun, ei vahvisteta mitään tiloja
                    (lisaa-suunnitelmalle-tila db {:urakka urakka-id
                                                     :hoitovuosi hoitokauden-nro
                                                     :osio (mhu/osio-kw->osio-str osio-tyyppi)
                                                     :luoja kayttaja-id
                                                     :vahvistaja nil
                                                     :vahvistettu false
                                                     :vahvistus_pvm nil}))]]))
