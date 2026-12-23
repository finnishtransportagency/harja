(ns harja.views.hallinta
  "Päätason sivu Hallinta, josta kaikkeen ylläpitötyöhön pääsee käsiksi."
  (:require [harja.ui.bootstrap :as bs]
            [harja.domain.oikeudet :as oikeudet]
            [harja.ui.ikonit :as ikonit]
            [harja.domain.roolit :as roolit]
            [harja.tiedot.navigaatio :as nav]
            [harja.views.toimenpidekoodit :as tp]
            [harja.views.hallinta.indeksit :as i]
            [harja.views.hallinta.yhteydenpito :as yhteydenpito]
            [harja.views.hallinta.lampotilat :as lampotilat]
            [harja.views.hallinta.urakoiden-lyhytnimet :as lyhytnimet]
            [harja.views.hallinta.integraatiotilanne :as integraatiotilanne]
            [harja.views.hallinta.tyokalut.hairiot :as hairiot]
            [harja.views.hallinta.tyokalut.kayttoliittyma-inventaario :as kayttoliittyma-inventaario]
            [harja.views.hallinta.valtakunnalliset-valitavoitteet :as valitavoitteet]
            [harja.views.hallinta.api-jarjestelmatunnukset :as api-jarjestelmatunnukset]
            [harja.views.vesivaylat.hallinta :as vu]
            [harja.views.hallinta.raporttien-suoritustieto :as raporttien-suoritustieto]
            [harja.views.hallinta.jarjestelma-asetukset :as jarjestelma-asetukset]
            [harja.views.hallinta.tyokalut.toteumatyokalu-nakyma :as toteumatyokalu-nakyma]
            [harja.views.hallinta.tyokalut.ilmoitustyokalu-nakyma :as ilmoitustyokalu-nakyma]
            [harja.views.hallinta.tyokalut.tyomaapaivakirjatyokalu-nakyma :as paivakirjatyokalu-nakyma]
            [harja.views.hallinta.tyokalut.talvihoitoreitit-tyokalu-nakyma :as talvihoitoreitit-tyokalu-nakyma]
            [harja.views.hallinta.tyokalut.tieosoitteet-nakyma :as tieosoitteet-nakyma]
            [harja.views.hallinta.tyokalut.ajastukset-nakyma :as ajastukset-nakyma]
            [harja.views.hallinta.tyokalut.raporttityokalu-nakyma :as raporttityokalu-nakyma]
            [harja.views.hallinta.tyokalut.laatupoikkeamasanktiotyokalu-nakyma :as laatupoikkeamasanktiotyokalu-nakyma]
            [harja.views.hallinta.tyokalut.ui-komponenttien-tarkastelu-nakyma :as ui-komponenttien-tarkastelu-nakyma]
            [harja.views.hallinta.koulutusvideot :as koulutusvideot]
            [harja.views.hallinta.palauteluokitukset :as pl]
            [harja.views.hallinta.viestitestaus-nakyma :as viestinakyma]
            [harja.views.hallinta.urakkatiedot.tehtava-nakyma :as tehtava-nakyma]
            [harja.views.hallinta.urakkatiedot.vesivayla-tehtava-nakyma :as vesivayla-tehtava-nakyma]
            [harja.views.hallinta.tarjoushinnat :as tarjoushinnat]
            [harja.views.hallinta.rahavaraukset :as rahavaraukset]
            [harja.views.hallinta.urakkatiedot.toimenkuvat-nakyma :as toimenkuvat-nakyma]
            [harja.views.hallinta.urakkatiedot.lupaukset-nakyma :as lupaukset]
            [harja.views.hallinta.urakkatiedot.paallystysilmoitukset-nakyma :as paallystysilmoitukset]
            [harja.views.hallinta.rahavarausten-tehtavat :as rahavarausten-tehtavat]
            [harja.views.hallinta.urakkahenkilot :as urakkahenkilot]
            [harja.views.hallinta.urakkatiedot.urakkaparametrit-nakyma :as urakkaparametrit]
            [harja.views.hallinta.urakkatiedot.sanktio-profiilit-nakyma :as sanktio-profiilit]
            [harja.tiedot.istunto :as istunto]))

(defn- testiymparistovalilehti
  "Välilehti, joka näkyy vain testi- ja kehitysympäristössä (:toteumatyokalu-ominaisuus)."
  [teksti]
  {:teksti teksti
   :ikoni [ikonit/livicon-wrench]
   :vihje "Näkyy vain lokaalissa kehitysympäristössä, ei tuotannossa"})

(defn hallinta []
  [bs/tabs {:style :tabs :classes "tabs-taso1"
            :active (nav/valittu-valilehti-atom :hallinta)}

   "Urakkatiedot"
   :hallinta-urakat
   ^{:key "urakoiden-hallinta"}
   [bs/tabs {:style :tabs :classes "tabs-taso2"
             :active (nav/valittu-valilehti-atom :hallinta-urakat)}

    "Indeksit"
    :indeksit
    (when (oikeudet/hallinta-indeksit)
      ^{:key "indeksit"}
      [i/indeksit-elementti])


    "Tehtävät"
    :tehtavat
    (when (oikeudet/hallinta-tehtavat)
      ^{:key "tehtävät"}
      [tp/toimenpidekoodit])


    "Välitavoitteet"
    :valtakunnalliset-valitavoitteet
    (when (oikeudet/hallinta-valitavoitteet)
      ^{:key "valtakunnalliset-valitavoitteet"}
      [valitavoitteet/valitavoitteet])

    "Urakkanimet"
    :lyhytnimet
    (when (oikeudet/hallinta-indeksit) ; ei uutta roolia roolit exceliin
      ^{:key "lyhytnimet"}
      [lyhytnimet/urakoiden-lyhytnimet])

    "Lämpötilat"
    :lampotilat
    (when (oikeudet/hallinta-lampotilat)
      ^{:key "lämpötilat"}
      [lampotilat/lampotilat])

    "Vesiväyläurakat"
    :vesivayla-hallinta
    (when (and (istunto/ominaisuus-kaytossa? :vesivayla)
            (oikeudet/hallinta-vesivaylat))
      ^{:key "vesivaylaurakat"}
      [vu/vesivayla-hallinta])

    "MHU Tehtäväryhmät ja tehtävät"
    :tehtavatjatehtavaryhmat
    (when true
      ^{:key "tehtavaryhmatjatehtavat"}
      [tehtava-nakyma/tehtavat])

    "VHU tehtäväryhmät ja tehtävät"
    :vesivayla-tehtavaryhmatjatehtavat
    (when (and (istunto/ominaisuus-kaytossa? :vesivayla)
            (oikeudet/hallinta-jarjestelmaasetukset))
      ^{:key "vesivayla-tehtavaryhmatjatehtavat"}
      [vesivayla-tehtava-nakyma/vesivayla-tehtavat])

    "MHU tarjoushinnat"
    :mhu-tarjoushinnat
    (when (oikeudet/hallinta-tarjoushinnat)
      ^{:key "mhu-tarjoushinnat"}
      [tarjoushinnat/tarjoushinnat])

    "Lupaukset"
    :lupaukset
    (when (oikeudet/hallinta-lupaukset)
      ^{:key "lupaukset"}
      [lupaukset/lupaukset])

    "Paallystysilmoitukset"
    :paallystysilmoitukset
    (when (oikeudet/hallinta-paallystysilmoitukset)
      ^{:key "paallystysilmoitukset"}
      [paallystysilmoitukset/paallystysilmoitukset])

    "Rahavaraukset"
    :rahavaraukset
    (when (oikeudet/hallinta-rahavaraukset)
      ^{:key "rahavaraukset"}
      [rahavaraukset/rahavaraukset])

    "Rahavarausten tehtävät"
    :rahavarausten-tehtavat
    (when (oikeudet/hallinta-rahavaraukset)
      ^{:key "rahavarausten-tehtavat"}
      [rahavarausten-tehtavat/rahavarausten-tehtavat])

    "Toimenkuvat"
    :toimenkuvat
    (when (oikeudet/hallinta-rahavaraukset)
      ^{:key "rahavaraukset"}
      [toimenkuvat-nakyma/toimenkuvat])

    "Urakoiden henkilöt"
    :urakkahenkilot
    (when (oikeudet/hallinta-urakkahenkilot)
      ^{:key "urakkahenkilot"}
      [urakkahenkilot/urakkahenkilot])

    "Urakan parametrit"
    :urakkaparametrit
    ;; Käytetään samaa oikeutta kuin Urakoiden henkilöt -näkymässä, koska omaa oikeutta ei ole tarpeen tehdä.
    (when (oikeudet/hallinta-urakkahenkilot)
      ^{:key "urakkaparametrit"}
      [urakkaparametrit/urakkaparametrit])

    "Sanktio- ja bonusprofiilit"
    :sanktio-profiilit
    (when (oikeudet/hallinta-laadunseuranta-profiilit)
      ^{:key "sanktio-profiilit"}
      [sanktio-profiilit/sanktio-profiilit])]

   "Seuranta"
   :hallinta-seuranta
   ^{:key "seuranta"}
   [bs/tabs {:style :tabs :classes "tabs-taso2"
             :active (nav/valittu-valilehti-atom :hallinta-seuranta)}

    "Integraatiotilanne"
    :integraatiotilanne
    (when (oikeudet/hallinta-integraatiotilanne)
      ^{:key "integraatiotilanne"}
      [integraatiotilanne/integraatiotilanne])


    "Raporttitiedot"
    :raporttitiedot
    (when (oikeudet/hallinta-indeksit)
      ^{:key "raporttien-suoritustieto"}
      [raporttien-suoritustieto/raporttien-suoritustieto])]

   "Järjestelmän hallinta"
   :hallinta-jarjestelma
   ^{:key "jarjestelma"}
   [bs/tabs {:style :tabs :classes "tabs-taso2"
             :active (nav/valittu-valilehti-atom :hallinta-jarjestelma)}

    "API-järjestelmätunnukset"
    :api-jarjestelmatunnukset
    (when (oikeudet/hallinta-api-jarjestelmatunnukset)
      ^{:key "jarjestelmatunnukset"}
      [api-jarjestelmatunnukset/api-jarjestelmatunnukset-paakomponentti])

    "Järjestelmäasetukset"
    :jarjestelma-asetukset
    (when true
      ^{:key "jarjestelma-asetukset"}
      [jarjestelma-asetukset/jarjestelma-asetukset])

    "Koulutusvideot"
    :koulutusvideot
    (when (oikeudet/voi-kirjoittaa? oikeudet/hallinta-koulutusvideot)
      ^{:key "koulutusvideot"}
      [koulutusvideot/nakyma])

    "Palauteluokitukset"
    :palauteluokitukset
    (when (oikeudet/hallinta-palautevayla)
      ^{:key "palauteluokitukset"}
      [pl/palauteluokitukset])]

   "Työkalut"
   :hallinta-tyokalut
   ^{:key "tyokalut"}
   [bs/tabs {:style :tabs :classes "tabs-taso2"
             :active (nav/valittu-valilehti-atom :hallinta-tyokalut)}

    "Yhteydenpito"
    :yhteydenpito
    (when (oikeudet/hallinta-yhteydenpito)
      ^{:key "yhteydenpito"}
      [yhteydenpito/yhteydenpito])

    "Häiriöilmoitukset"
    :hairioilmoitukset
    (when (oikeudet/hallinta-hairioilmoitukset)
      ^{:key "integraatioloki"}
      [hairiot/hairiot])

    (testiymparistovalilehti "Toteumatyökalu")
    :toteumatyokalu
    (when (and (istunto/ominaisuus-kaytossa? :toteumatyokalu)
            (oikeudet/voi-kirjoittaa? oikeudet/hallinta-toteumatyokalu))
      ^{:key "toteumatyokalu"}
      [toteumatyokalu-nakyma/simuloi-toteuma])

    (testiymparistovalilehti "Ilmoitustyökalu")
    :ilmoitustyokalu
    (when (and (istunto/ominaisuus-kaytossa? :toteumatyokalu)
            (oikeudet/voi-kirjoittaa? oikeudet/hallinta-toteumatyokalu))
      ^{:key "ilmoitustyokalu"}
      [ilmoitustyokalu-nakyma/simuloi-ilmoitus])

    (testiymparistovalilehti "Työmaapäiväkirjatyökalu")
    :tyomaapaivakirjatyokalu
    (when (and (istunto/ominaisuus-kaytossa? :toteumatyokalu)
            (oikeudet/voi-kirjoittaa? oikeudet/hallinta-toteumatyokalu))
      ^{:key "tyomaapaivakirjatyokalu"}
      [paivakirjatyokalu-nakyma/simuloi-tyomaapaivakirja])

    (testiymparistovalilehti "Talvihoitoreittityökalu")
    :talvihoitoreittityokalu
    (when (and (istunto/ominaisuus-kaytossa? :toteumatyokalu)
            (oikeudet/voi-kirjoittaa? oikeudet/hallinta-toteumatyokalu))
      ^{:key "talvihoitoreittityokalu"}
      [talvihoitoreitit-tyokalu-nakyma/simuloi-talvihoitoreitti])

    (testiymparistovalilehti "Tieosoitteet")
    :tieosoitteet
    (when (and (istunto/ominaisuus-kaytossa? :toteumatyokalu)
            (oikeudet/voi-kirjoittaa? oikeudet/hallinta-toteumatyokalu))
      ^{:key "tieosoitteet"}
      [tieosoitteet-nakyma/tieosoitteet])

    "Ajastukset"
    :ajastukset
    (when (oikeudet/voi-kirjoittaa? oikeudet/hallinta-toteumatyokalu)
      ^{:key "ajastukset"}
      [ajastukset-nakyma/nayta-ajastukset])

    (testiymparistovalilehti "Testiympäristön ajot")
    :ajojen-kasinkaynnistys
    (when (and (istunto/ominaisuus-kaytossa? :toteumatyokalu)
            (oikeudet/voi-kirjoittaa? oikeudet/hallinta-toteumatyokalu))
      ^{:key "ajojen-kasinkaynnistys"}
      [ajastukset-nakyma/nayta-kasikaynnistykset])

    (testiymparistovalilehti "Raporttityökalut")
    :raportittityokalut
    (when (and (istunto/ominaisuus-kaytossa? :toteumatyokalu)
            (oikeudet/voi-kirjoittaa? oikeudet/hallinta-toteumatyokalu))
      ^{:key "raporttityokalut"}
      [raporttityokalu-nakyma/nayta-raporttityokalut])

    (testiymparistovalilehti "Sanktiotyökalu")
    :sanktiotyokalu
    (when (and (istunto/ominaisuus-kaytossa? :toteumatyokalu)
            (oikeudet/voi-kirjoittaa? oikeudet/hallinta-toteumatyokalu))
      ^{:key "sanktiotyokalu"}
      [laatupoikkeamasanktiotyokalu-nakyma/laheta-sanktio])

    "UI-komponenttien tarkastelu"
    :ui-komponenttien-tarkastelu
    (when (roolit/jvh? @istunto/kayttaja)
      ^{:key "ui-komponenttien-tarkastelu"}
      [ui-komponenttien-tarkastelu-nakyma/ui-komponenttien-tarkastelu])

    "Viestitestaus"
    :viestitestaus
    (when true
      ^{:key "viestitestaus"}
      [viestinakyma/viestitestaus])

    "UI-inventaario"
    :kayttoliittyma-inventaario
    (when (roolit/jvh? @istunto/kayttaja)
      [kayttoliittyma-inventaario/kayttoliittyma-inventaario])]])
