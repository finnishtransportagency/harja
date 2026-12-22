(ns harja.views.hallinta.tyokalut.ajastukset-nakyma
  "Työkalu tuotannon ajastusten käynnistämiseen käsin. Vain testiympäristöissä näkyvät ajot ovat omalla välilehdellään (Testiympäristön ajot).
  Uusissa ajonäkymissä kannattaa hyödyntää harja.ui.ajon-hallinta-komponentteja;
  rajaukset ja mittarit ovat tehtäväkohtaisia."
  (:require [harja.ui.debug :as debug]
            [tuck.core :refer [tuck]]
            [harja.domain.oikeudet :as oikeudet]
            [harja.ui.komponentti :as komp]
            [harja.ui.napit :as napit]
            [harja.tiedot.istunto :as istunto]
            [harja.ui.yleiset :as yleiset]
            [harja.tiedot.hallinta.tyokalut.ajastukset-tiedot :as ajastukset-tiedot]
            [harja.views.hallinta.tyokalut.tieturvallisuuspeitto-nakyma :as tieturvallisuuspeitto-nakyma]))

(defn ajastukset-listattuna [e! app]
  [:div.ajastukset-asettelu
   [:div.ajastukset-ajot
    [:div.row
     [:div.col-md-6
      [tieturvallisuuspeitto-nakyma/paivitys
       e! (:tieturvallisuuspeitto app)]]]
    [:div.row
     [:div.col-md-6
      [tieturvallisuuspeitto-nakyma/historiataytto
       e! (:tieturvallisuuspeiton-historiataytto app)]]]
    [:div.row
     [:div.col-md-6
      [tieturvallisuuspeitto-nakyma/jumittunut-ajo e! app]]]]
   [:aside.ajastukset-kehittajaohje
    [yleiset/info-laatikko :neutraali "Kehittäjälle"
     [:div "Ajon tilan, edistymisen ja ohjainten näyttämiseen käytetään yhteisiä komponentteja harja.ui.ajon-hallinta. Jatkuville ajoille on harja.palvelin.tyokalut.jatkuva-ajo. Uusi ajo tarvitsee tehtäväkohtaisen sovittimen, ja uuden ajotyypin lisääminen voi edellyttää tietokantamuutosta."]
     nil {:luokka "ajastukset-kehittajaohje-laatikko"}]]])

(defn nayta-ajastukset* [e! _app]
  (if (oikeudet/voi-kirjoittaa? oikeudet/hallinta-toteumatyokalu)
    (komp/luo
      (komp/sisaan-ulos
        #(e! (ajastukset-tiedot/->AloitaAjastustenTilaseuranta))
        #(e! (ajastukset-tiedot/->LopetaAjastustenTilaseuranta)))
      (fn [e! app]
        [:div
         [debug/debug app]
         [:h2 "Ajastukset"]
         [ajastukset-listattuna e! app]]))
    [:div "Ei oikeuksia"]))

(defn nayta-ajastukset []
  [tuck ajastukset-tiedot/tila nayta-ajastukset*])

(defn kasikaynnistykset-listattuna
  "Ajot, joita ei ole tarkoitettu tuotantoon. Yöajo tekee saman päivittäin ja Sampo-integraatio luo maksuerät."
  [e! app]
  [:div.ajastukset-asettelu
   [:div.ajastukset-ajot
    [:div.row
     [:div.col-md-6
      [:h3 "Suunniteltujen kustannusten siirto toteumiksi"]]]

    [:div.row
     [:div.col-md-6 "Harjassa on kolmenlaisia suunniteltuja (eli budjetoituja) kustannuksia, joista ei tehdä erillistä kulua. Reilusti suurin osa
   suunnitelluista summista (budjetoidut summat) tehdään kuluna harjaan. Näitä ovat mm. Hankinnat, Rahavaraukset.
   Johto- ja hallintokorvaukset, Erillishankinnat ja Hoidonjohtopalkkiot on sellaisia suunniteltuja kuluja (budjetoituja kuluja), joista ei koskaan tehdä kuluja.
   Ne lasketaan kuluksi automaattisesti. Ne löytyy siis maksueriltä, kustannusten seurannasta, välikatselmuksesta yms.
   Jotta ne voidaan löytää noissa näkymissä, ne täytyy siirtää kustannusarvoitu_tyo ja johto_ja_hallintokorvaus tauluista toteutuneet_kustannukset -tauluun.
   Tuo siirto tapahtuu automaattiesti joka kuukausi 10. päivä. Jos haluat siirtää nuo kustannukset heti, voit käynnistää tämän ajon."]]
    [:div.row {:style {:margin-top "1rem"}}
     [:div.col-md-6
      (if (:kustannusarvioidut-tyot-toteumiksi-kaynnissa app)
        [:div "Ajo käynnissä"]
        [:div [napit/tallenna "Siirrä suunnitellut kustannukset toteumiksi"
               #(e! (ajastukset-tiedot/->AjaKustannusarvioidutTyotToteumiksi))]])]]

    [:div.row
     [:div.col-md-6
      [:h3 "Maksuerien alustus hoidon urakoille"]]]
    [:div.row
     [:div.col-md-6
      "Hoidon urakoille luodaan maksuerät Sampo-integraation yhteydessä. Joskus integraatio ei ole käynnissä (esim. lokaalisti testatessa)
     tai integraatiossa on ollut ongelmia, jolloin maksueriä ei ole luotu. Tällöin voit käynnistää tämän ajon, joka luo maksuerät hoidon urakoille."]]
    [:div.row {:style {:margin-top "1rem"}}
     [:div.col-md-6
      (if (:maksuerat-kaynnissa app)
        [:div "Ajo käynnissä"]
        [:div [napit/tallenna "Muodosta maksuerät"
               #(e! (ajastukset-tiedot/->AjaKasitteleUrakatMaksueriksi))]])]]]])

(defn nayta-kasikaynnistykset* [e! app]
  (if (and (istunto/ominaisuus-kaytossa? :toteumatyokalu)
        (oikeudet/voi-kirjoittaa? oikeudet/hallinta-toteumatyokalu))
    [:div
     [debug/debug app]
     [:h2 "Testiympäristön ajot"]
     [yleiset/info-laatikko :huolto
      "Näkyy vain lokaalissa kehitysympäristössä, ei tuotannossa."
      "Tuotannossa kustannusten siirto tehdään yöajona ja maksuerät Sampo-integraation yhteydessä."
      nil {:luokka "ajastukset-ymparistohuomio"}]
     [kasikaynnistykset-listattuna e! app]]
    [:div "Ei oikeuksia"]))

(defn nayta-kasikaynnistykset []
  [tuck ajastukset-tiedot/tila nayta-kasikaynnistykset*])
