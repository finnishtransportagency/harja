(ns harja.views.urakkatilanne.taulukko-hoito
  (:require [harja.pvm :as pvm]
            [harja.ui.grid :as grid]
            [harja.ui.yleiset :refer [ajax-loader]]
            [harja.tiedot.urakkatilanne.kojelauta :as tiedot]

            [harja.views.urakkatilanne.sarakkeet.lupaukset :refer [lupauspisteet-sarake]]
            [harja.views.urakkatilanne.sarakkeet.mittarit :as mittarit]
            [harja.views.urakkatilanne.sarakkeet.valikatselmus :refer [valikatselmus-sarake]]
            [harja.views.urakkatilanne.sarakkeet.poikkeamat :refer [avoimet-poikkeamat-sarake]]
            [harja.views.urakkatilanne.sarakkeet.kustannussuunnitelma :refer [kustannussuunitelman-tila-sarake]]))

(defonce +urakoiden-maara-per-sivu+ 20)


(defn taulukko-hoitourakat [e! {:keys [urakat haku-kaynnissa?]}]
  [grid/grid
   {:otsikko (str "")
    :sivuta +urakoiden-maara-per-sivu+
    :tyhja (if haku-kaynnissa?
             [ajax-loader "Ladataan tietoja"]
             "Ei tietoja, tarkistathan valitut suodattimet.")
    :rivi-jalkeen-fn (fn [urakat]
                       (let [ks-tilojen-yhteenveto (tiedot/ks-tilojen-yhteenveto urakat)
                             valikatselmus-tilojen-yhteenveto (tiedot/valikatselmus-tilojen-yhteenveto urakat)
                             lupaustietojen-yhteenveto (tiedot/lupaustietojen-yhteenveto urakat)
                             poikkeusten-yhteenveto (tiedot/poikkeusten-yhteenveto urakat)
                             valitavoitteet-yhteenveto (mittarit/valitavoitteet-yhteenveto urakat)
                             tarkka-peitto-yhteenveto
                             (mittarit/peitto-yhteenveto
                               urakat :tieturvallisuuspeitto_tarkka_pituus false)
                             toleranssipeitto-yhteenveto
                             (mittarit/peitto-yhteenveto
                               urakat :tieturvallisuuspeitto_toleroitu_pituus true)]
                         (when-not (empty? urakat)
                           [{:teksti "Yhteensä" :luokka "lihavoitu"}
                            {:teksti (str (count urakat) " kpl urakoita") :luokka "lihavoitu"}
                            {:teksti ks-tilojen-yhteenveto :luokka "lihavoitu"}
                            {:teksti valikatselmus-tilojen-yhteenveto :luokka "lihavoitu"}
                            {:teksti lupaustietojen-yhteenveto :luokka "lihavoitu"}
                            {:teksti poikkeusten-yhteenveto :luokka "lihavoitu"}
                            {:teksti valitavoitteet-yhteenveto :luokka "lihavoitu"}
                            {:teksti tarkka-peitto-yhteenveto :luokka "lihavoitu"}
                            {:teksti toleranssipeitto-yhteenveto :luokka "lihavoitu"}])))}
   [{:otsikko "Urakka"
     :tyyppi :string
     :nimi :nimi
     :leveys 8
     :muokattava? (constantly false)}

    {:otsikko "Hoito\u00ADvuosi"
     :muokattava? (constantly false)
     :nimi :hoitokauden_alkuvuosi
     :leveys 7
     :tyyppi :string
     :fmt #(pvm/hoitokausi-str-alkuvuodesta-vuodet %)}

    {:otsikko "Kustannus\u00ADsuunnitelma"
     :muokattava? (constantly false)
     :nimi :ks_tila
     :leveys 15
     :tyyppi :komponentti
     :komponentti (fn [rivi] [kustannussuunitelman-tila-sarake rivi])}

    {:otsikko "Väli\u00ADkatselmus"
     :muokattava? (constantly false)
     :nimi :ks_tila
     :leveys 15
     :tyyppi :komponentti
     :komponentti (fn [rivi] [valikatselmus-sarake rivi])}

    {:otsikko "Lupausten tavoite\u00ADpiste\u00ADmäärä"
     :muokattava? (constantly false)
     :nimi :ks_tila
     :leveys 15
     :tyyppi :komponentti
     :komponentti (fn [rivi] [lupauspisteet-sarake rivi])}

    {:otsikko "Avoimet poikkeamat"
     :muokattava? (constantly false)
     :nimi :ks_tila
     :leveys 15
     :tyyppi :komponentti
     :komponentti (fn [rivi] [avoimet-poikkeamat-sarake rivi])}

    {:otsikko
     [mittarit/mittariotsikko
      "Välitavoitteet määräaikaan"
      "Osoittaja sisältää erääntyneet tavoitteet, jotka valmistuivat takarajaan mennessä. Nimittäjä sisältää kaikki menneet takarajat valitulta hoitovuodelta."]
     :muokattava? (constantly false)
     :nimi :valitavoitteet_toteutuneet
     :leveys 16
     :tyyppi :komponentti
     :komponentti (fn [rivi] [mittarit/valitavoitteet-sarake rivi])}

    {:otsikko
     [mittarit/mittariotsikko
      "Tarkka peitto (1 m)"
      "Suljettujen 14 vuorokauden jaksojen tarkastettu pituus suhteessa vaadittuun verkkoon yhden metrin tarkkuudella. Avaa mittari lataamalla erittely."]
     :muokattava? (constantly false)
     :nimi :tieturvallisuuspeitto_tarkka_pituus
     :leveys 16
     :tyyppi :komponentti
     :komponentti
     (fn [rivi]
       [mittarit/peitto-sarake
        e! rivi :tieturvallisuuspeitto_tarkka_pituus false])}

    {:otsikko
     [mittarit/mittariotsikko
      "Toleranssipeitto (100 m + 24 h)"
      "Suljettujen 14 vuorokauden jaksojen tarkastettu pituus suhteessa vaadittuun verkkoon sadan metrin toleranssilla ja 24 tunnin lisäajalla. Avaa mittari lataamalla erittely."]
     :muokattava? (constantly false)
     :nimi :tieturvallisuuspeitto_toleroitu_pituus
     :leveys 18
     :tyyppi :komponentti
     :komponentti
     (fn [rivi]
       [mittarit/peitto-sarake
        e! rivi :tieturvallisuuspeitto_toleroitu_pituus true])}]
   urakat])
