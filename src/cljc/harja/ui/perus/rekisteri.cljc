(ns harja.ui.perus.rekisteri
  "Komponenttien tarkastelusivun rekisteri: komponenttien kuvaus datana.

  Rekisteri on tarkastelusivun kortin, navigaation ja sopimusruudun yhteinen lähde. Uusi
  komponentti lisätään tänne ensin, ja sen esikatselu liitetään samalla `:id`:llä
  `register!`-kutsulla tarkastelusivun cljs-puolella. Jokainen id esiintyy `register!`-kutsussa
  täsmälleen kerran.

  Rekisterissä ei ole renderöintiä, jotta sen eheys voidaan testata JVM:llä. Järjestelmän
  yleiskuva ja review-portti ovat tiedostossa `src/cljc/harja/ui/perus/README.md`.

  Merkinnän kentät (`virheet` valvoo kaikkia):
  - `:suositus`: `:uuteen-ui` (suositeltu oletus), `:kaytossa` (tuettu, tunnettu käyttötapaus),
    `:vanha` (uusiin käyttökohteisiin kielletty) tai `:ei-suositusta` (avoin päätös tai tunnettu este).
  - `:korvaa`: tekstivektori vanhoista vastineista, tyhjä jos korvattavaa ei ole. Komponentti ei
    korvaa itseään. Poistettu API voi säilyä listassa migraatioiden lähdeviitteenä.
  - `:legacy-paatos`: `:aktiivinen` tai `:legacy`. Ilman päätöstä arvo johdetaan suosituksesta
    (ks. `legacy-paatos`); eksplisiittinen arvo ohittaa johdetun.
  - `:bootstrap-tila`: ks. `bootstrap-tilat`. `:ei-riippuvuutta` ei salli `:bootstrap-luokat`-arvoa.
  - `:asetukset`: tuotanto-API. `:asetukset` ja `:slotit` ovat pakollisia avaimia mutta saavat olla
    tyhjiä (esim. `murupolku`). `:tilat` ja `:sallitut-vanhemmat` eivät saa olla tyhjiä.
    Uudella merkinnällä, jolla on `:id`-asetus, `:data-cy` käyttää sitä oletusarvona.
    Komponentti ilman `:id`:tä dokumentoi `:data-cy`:n erillisenä, valinnaisena asetuksena.
  - `:sallitut-vanhemmat`: komponenttien id:t (tai `:sivu`), joiden lapsena komponentti saa olla.
    Ryhmä-id tai rooli ei kelpaa. Simulaattori hylkää muut yhdistelmät, joten kun layout-komponentti
    (`pino`, `suodatinrivi`, `toimintoryhma`, `panel`) saa uuden tyypillisen lapsen, lisää
    layout-komponentin id lapsen vanhempiin. `sallitut-lapset` johdetaan tästä eikä sitä ylläpidetä erikseen.
  - Asetuksen kuvauksen sopimusavaimet (`harja.ui.perus.asetusvalidointi` ajaa ne komponenteissa ja
    simulaattorissa): `:tyyppi`, `:pakollinen?`, `:pakollinen-kun` (toisen asetuksen avain),
    `:arvot` tai `:sanasto`, `:ei-tyhja?`, `:avaimet` (map-asetuksen sisäiset asetukset) ja
    `:alkio` (vektorin alkion kuvaus). Komponentin API muuttuu siis vain tässä; sopimustesti
    (`komponenttisopimus_test`) varmistaa, että komponentti noudattaa kuvausta.
  - `:simulaattori-asetukset`: korvaa saman avaimen tuotantoasetuksen EDN-muodossa, esimerkiksi
    `tabs :valilehdet` tai `muokkausgrid :rivit` ilman tuotantoatomia.
  - `:simulaattori-asettaa`: Näitä asetuksia ei anneta simulaattorin syötteessä. Esimerkiksi
    liitteiden esikatseluun ei anneta oikean urakan tai liitteen tunnusta.
  - `:simulaattori-slotit`: EDN-lapsipuun pakolliset määrärajat, esim. `:kentta {:min 1 :max 1}`.
    Avaimen pitää kuulua `:slotit`-joukkoon.
  - `:nimeamispoikkeukset`: joukko asetusnimiä. Sallii uudessa merkinnässä (`:uuteen-ui`) yksittäisen
    kielletyn asetusnimen, kun se on jo käytössä olevan API:n osa. Turha poikkeus hylätään.
  - `:yhteiset-variantit`: palautekomponentin `:variantit` yhdistetään yhteiseen sanastoon
    (`palaute-variantit`) kartalla. Kartta saa olla osittainen.

  Komponentteja, joilla ei ole simulaattorin rendereriä, on tarkoituksella: komponentit, jotka
  käyttävät globaalia tilaa tai overlayta (`murupolku`, `navbar`, `viesti`, `modal`, `sivupalkki`,
  `toast-viesti`, `leijuke`, `varmista-kayttajalta`), sekä vanha Bootstrap-rakenne (`dropdown`, `rivi`).
  Kartta (`harja.ui.openlayers/openlayers`) ei ole rekisterissä lainkaan: se vaatii kutsujalta
  `mapspec`-argumentin, käyttää jaettua tilaa (`the-kartta`, `komento-ch`, klik- ja hover-käsittelijät),
  joten instansseja on vain yksi, ja globaali kartta renderöidään kerran `harja.views.main`-näkymässä.
  Näkymät ohjaavat karttaa `harja.tiedot.navigaatio`-funktioilla (`vaihda-kartan-koko!`,
  `kartan-edellinen-koko`, `kartta-nakyvissa?`) ja tasoja `kartta-tasot/taso-paalle!`- ja `taso-pois!`-funktioilla."
  (:require [clojure.string :as str]
            [harja.ui.perus.sanasto :as sanasto]))

(def ankkuri-etuliite "ui-komponenttien-tarkastelu-")

(def ryhmat
  "Navigaation ryhmät esitysjärjestyksessä."
  [{:id :layout :nimi "Layout"}
   {:id :sisalto :nimi "Sisältö"}
   {:id :alasvedot :nimi "Alasvedot"}
   {:id :toiminnot :nimi "Toiminnot"}
   {:id :lomakkeet :nimi "Lomakkeet"}
   {:id :gridit :nimi "Gridit"}
   {:id :palautteet :nimi "Palautteet"}
   {:id :portatut :nimi "Portatut Bootstrap-komponentit"}])

(def luonteet
  "Mikä komponentti on: yksittäinen shared-komponentti vai niistä koottu kokonaisuus."
  #{:shared-komponentti :shared-rakenne})

(def bootstrap-tilat
  "Komponentin riippuvuus Bootstrapista. Teksti näytetään tarkastelusivulla."
  {:ei-riippuvuutta {:teksti "Ei Bootstrap-riippuvuutta"}
   :osittain-riippuvainen {:teksti "Osittain Bootstrap-riippuvainen"}
   :riippuvainen {:teksti "Bootstrap-riippuvainen"}
   :maarittelematta {:teksti "Bootstrap-tila määrittelemättä"}})

(def roolit
  "Komponentin rooli rakenteessa. Jokaisella komponentilla on täsmälleen yksi rooli."
  #{:syote :toiminto :lomake :asettelu :taulukko :rakenne :sisalto :navigaatio :palaute :overlay})

(def simulaattori-ikonit
  "EDN-puun ikonitunnukset sanaston kanonisesta arvojoukosta."
  (get-in sanasto/sanastot [:ikoni :arvot]))

(def asetustyypit
  "Komponentin asetuksen tyyppi. Näytetään sopimusruudussa."
  #{:merkkijono :numero :boolean :funktio :keyword :map :hiccup :vektori :atomi :muu :yksi-naista})

;; Molemmat gridit käyttävät samoja saraketyyppejä myös EDN:n validoinnissa
(def saraketyypit {:string "merkkijono" :numero "numero" :euro "numero"})

(def ^:private valikon-vaihtoehdon-sopimus
  {:vaihtoehdot [{:kuvaus {:tyyppi :merkkijono}}
                 {:kuvaus {:tyyppi :map
                           :avaimet {:arvo {:tyyppi :muu :pakollinen? true}
                                     :nimi {:tyyppi :merkkijono :pakollinen? true}}}
                  :avaimet {:arvo {:vaihtoehdot [{:kuvaus {:tyyppi :merkkijono}}
                                                 {:kuvaus {:tyyppi :keyword}}
                                                 {:kuvaus {:tyyppi :numero}}]}
                            :nimi {}}}]})

(def ^:private ruudukon-palstamaarat #{1 2 3 4 5 6})

(def ^:private ruudukon-palstamaara
  {:tyyppi :numero :arvot ruudukon-palstamaarat})

(def ^:private ruudukon-palstamaarakartta
  {:tyyppi :map
   :avaimet {:oletus (assoc ruudukon-palstamaara :pakollinen? true)
             :kapea (assoc ruudukon-palstamaara :pakollinen? true)}})

(def ^:private checkbox-nimen-sopimus
  {:tyyppi :yksi-naista
   :vaihtoehdot [{:tyyppi :merkkijono}
                 {:tyyppi :keyword :arvot #{:kaikki}}]})

(def ^:private perusgridin-varatut-riviavaimet
  #{:rivityyppi :colspan :oikealle? :yhteenveto :yhteenveto-vayla
    :korosta :korosta-hennosti :korosta-harmaa :himmennetty :valkoinen
    :lihavoi :rivin-luokka :isanta-rivin-id :poistettu :koskematon})

(def ^:private perusgridin-rivisarakkeet
  {:sarakkeet "sarakkeet"
   :oletus-tyyppi :oletus
   :tyypit (assoc saraketyypit :oletus "merkkijono-tai-numero")})

(def ^:private perusgridin-rivin-sopimus
  {:kuvaus {:tyyppi :muu}
   :vaihtoehdot [{:kuvaus {:tyyppi :map
                           :avaimet {:id {:tyyppi :numero :pakollinen? true}}}
                  :avaimet {:id {}}
                  :dynaamiset-avaimet perusgridin-rivisarakkeet}
                 {:kuvaus {:tyyppi :map
                           :avaimet {:rivityyppi {:tyyppi :keyword :pakollinen? true :arvot #{:otsikko}}
                                     :teksti {:tyyppi :merkkijono :pakollinen? true :ei-tyhja? true}}}
                  :avaimet {:rivityyppi {} :teksti {}}}
                 {:kuvaus {:tyyppi :map
                           :avaimet {:id {:tyyppi :muu :pakollinen? true}
                                     :rivityyppi {:tyyppi :keyword :pakollinen? true :arvot #{:yhteenveto}}}}
                  :avaimet {:id {:vaihtoehdot [{:kuvaus {:tyyppi :numero}}
                                               {:kuvaus {:tyyppi :keyword}}]}
                            :rivityyppi {}}
                  :dynaamiset-avaimet perusgridin-rivisarakkeet}]})

(def ^:private komponentit-maaritys
  [{:id :livi-pudotusvalikko
    :nimi "Livi-pudotusvalikko"
    :ryhma :alasvedot
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :legacy-paatos :aktiivinen
    :korvaa ["perus/valintaryhma" "kentat/tee-kentta :valinta"]
    :slotit #{:arvo :vaihtoehdot}
    :tilat #{:normaali :tyhja :virhe :estetty}
    :sallitut-vanhemmat #{:kenttaryhma :suodatinrivi :pino :vaaka :osio :ruudukko}
    :bootstrap-tila :riippuvainen
    :kuvaus "Yksivalinta nykyisille näkymille. Valikko käyttää Bootstrapia. Näppäimistö- ja ruudunlukijatuki on vielä kesken."
    :funktio "harja.ui.yleiset/pudotusvalikko"
    :asetukset {:otsikko {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Valikon otsikko."}
                :optiot {:tyyppi :map :pakollinen? true :oletus nil :kuvaus "Valikon asetukset, esim. :auki-fn!, :kiinni-fn!, :elementin-id, :wrap-luokka, :vayla-tyyli?."}
                :valinnat {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Vaihtoehdot vektorina tai mappina."}}
    :simulaattori-asetukset {:optiot {:tyyppi :map :pakollinen? false :oletus {} :kuvaus "Renderer luo tilan ja callbackit."
                                      :avaimet {:data-cy {:tyyppi :merkkijono :kuvaus "Valikon E2E-tunniste."}}}
                             :valinta {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Valikon näkyvä aloitusarvo. Simulaattorin renderer omistaa myöhemmät muutokset."}}
    :design-sopimus {:asetukset {:otsikko {}
                                 :valinnat {:alkio (assoc valikon-vaihtoehdon-sopimus :kuvaus {:tyyppi :muu})}
                                 :valinta valikon-vaihtoehdon-sopimus
                                 :optiot {:simulaattori-asetus? true
                                          :avaimet {:data-cy {}}}}}}
   {:id :checkbox-pudotusvalikko
    :nimi "Checkbox-pudotusvalikko"
    :ryhma :alasvedot
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :suodatin :suodatinrivi}
    :bootstrap-tila :riippuvainen
    :kuvaus "Pudotusvalikko, jossa on monivalinta-checkboxit. Rakentuu livi-pudotusvalikon päälle, joten käyttää .dropdown- ja .dropdown-menu-rakennetta."
    :funktio "harja.ui.valinnat/checkbox-pudotusvalikko"
    :design-sopimus {:asetukset {:valinnat {:alkio {:avaimet {:nimi {:vaihtoehdot [{:kuvaus {:tyyppi :merkkijono}}]}
                                                          :valittu? {}}}}
                                 :teksti {:vaihtoehdot [{:kuvaus {:tyyppi :merkkijono}}
                                                        {:kuvaus {:tyyppi :vektori}
                                                         :alkio {:kuvaus {:tyyppi :merkkijono}}}]}}}
    :asetukset {:valinnat {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Vaihtoehdot, joissa on :nimi ja :valittu?. Lisäavaimet säilyvät callbackille."
                           :alkio {:tyyppi :map :dynaaminen? true
                                   :avaimet {:id {:tyyppi :muu}
                                             :nimi (assoc checkbox-nimen-sopimus :pakollinen? true)
                                             :valittu? {:tyyppi :boolean :pakollinen? true}}}}
                :valitse-fn {:tyyppi :funktio :pakollinen? true :oletus nil :kuvaus "Kutsutaan valinnan ja valitun tilan kanssa: (fn [valinta valittu?])."}
                :teksti {:tyyppi :muu :pakollinen? true :oletus nil :kuvaus "Näytettävä teksti. Vektorina [yksikko monikko], jolloin valintojen määrä lisätään eteen."}
                :asetukset {:tyyppi :map :pakollinen? false :oletus nil :kuvaus "Livi-pudotusvalikon asetukset, esim. :kaikki-valinta-fn, :fmt, :valintojen-maara."}}}
   {:id :checkbox
    :nimi "Checkbox"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo}
    :tilat #{:normaali :estetty}
    :sallitut-vanhemmat #{:pino :suodatin :suodatinrivi}
    :bootstrap-tila :riippuvainen
    :kuvaus "Yksittäinen valintaruutu tekstillä, esim. suodattimen 'Näytä vain puutteelliset'. Käyttää kenttäkirjaston checkbox-tyyppiä."
    :funktio "harja.ui.kentat/tee-kentta"
    :asetukset {:teksti {:tyyppi :muu :pakollinen? true :oletus nil :kuvaus "Valintaruudun näytettävä teksti."}
                :arvo {:tyyppi :boolean :pakollinen? true :oletus nil :kuvaus "Valintaruudun tila."}
                :vaihda-fn {:tyyppi :funktio :pakollinen? true :oletus nil :kuvaus "Kutsutaan uudella arvolla (fn [valittu?])."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}}
    :simulaattori-asetukset {:tila-avain {:tyyppi :keyword :pakollinen? false :oletus nil :kuvaus "Simulaattorin jaetun datatilan avain."}
                             :disabled? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Estää valinnan simulaattorissa."}
                             :iso-clickalue? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Laajentaa klikattavaa aluetta simulaattorissa."}}
    :design-sopimus {:asetukset {:teksti {:tyyppi :merkkijono} :data-cy {}
                                 :tila-avain {:simulaattori-asetus? true}
                                 :disabled? {:simulaattori-asetus? true}
                                 :iso-clickalue? {:simulaattori-asetus? true}}}}
   {:id :hoitokausi
    :simulaattori-asettaa #{:hoitokaudet}
    :nimi "Hoitokausi"
    :ryhma :alasvedot
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo :vaihtoehdot}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :suodatin :suodatinrivi}
    :bootstrap-tila :riippuvainen
    :kuvaus "Hoitokauden valinta pudotusvalikosta. Rakentuu livi-pudotusvalikon päälle. Ei lue urakkaa itse, vaan saa hoitokaudet parametrina. Urakkakohtainen otsikko ja tuck-variantti eivät ole tässä."
    :funktio "harja.ui.valinnat/hoitokausi"
    :asetukset {:hoitokaudet {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Hoitokaudet muodossa [alkupvm loppupvm]."}
                :valittu-hoitokausi-atom {:tyyppi :atomi :pakollinen? true :oletus nil :kuvaus "Valitun hoitokauden atomi. Käytetään, jos valitse-fn puuttuu."}
                :valitse-fn {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan valitulla hoitokaudella. Jos puuttuu, valinta menee atomiin."}
                :asetukset {:tyyppi :map :pakollinen? false :oletus {} :kuvaus "Optiot: :disabled ja :disabloi-tulevat-hoitokaudet?."}}
    :design-sopimus {:asetukset {}}}
   {:id :ikoni-ja-teksti
    :nimi "Ikoni ja teksti"
    :ryhma :sisalto
    :luonne :shared-komponentti
    :rooli :sisalto
    :suositus :kaytossa
    :korvaa []
    :slotit #{}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :pino :toimintoryhma :vaaka :osio :ruudukko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Ikoni ja teksti vierekkäin. Ikonin ja tekstin väli tulee Harjan omasta luokasta."
    :funktio "harja.ui.ikonit/ikoni-ja-teksti"
    :sanastot {:ikoni :ikoni}
    :asetukset {:ikoni {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Ikonikomponentti."}
                :teksti {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Teksti ikonin oikealla puolella."}}
    :simulaattori-asetukset {:ikoni {:tyyppi :keyword :arvot simulaattori-ikonit :pakollinen? false :oletus nil :kuvaus "Nimetty simulaattori-ikoni."}}
    :design-sopimus {:asetukset {:teksti {} :ikoni {:simulaattori-asetus? true}}}}
   {:id :nappi
    :nimi "Nappi"
    :ryhma :toiminnot
    :luonne :shared-komponentti
    :rooli :toiminto
    :suositus :kaytossa
    :korvaa []
    :slotit #{:toiminto}
    :tilat #{:normaali :estetty :lataus}
    :sallitut-vanhemmat #{:pino :suodatinrivi :toimintoryhma :vaaka :osio :ruudukko}
    :design-sopimus {:asetukset {:teksti {} :disabled {} :variantti {} :ikoni {:simulaattori-asetus? true}
                                 :data-cy {} :tallennus-kaynnissa? {}}}
    :bootstrap-tila :osittain-riippuvainen
    :funktio "harja.ui.napit/nappi"
    :asetukset {:teksti {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Napin teksti."}
                :toiminto {:tyyppi :funktio :pakollinen? true :oletus nil :kuvaus "Klikkauksen käsittelijä."}
                :disabled {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Jos true, nappi on disabloitu."}
                :aria-pressed {:tyyppi :boolean :pakollinen? false :kuvaus "Valintapainikkeen tila. Jätä pois tavalliselta napilta."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Napin CSS-luokat, välilyönnillä erotettuna. Vanha polku säilyy; käytä uudessa koodissa :variantti-asetusta."}
                :variantti {:tyyppi :keyword :pakollinen? false :oletus nil :kuvaus "Napin nimetty variantti. Ilman asetusta nappi ei lisää variantti-luokkaa (taaksepäin yhteensopiva)."}
                :ikoni {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Nappiin piirrettävä ikonikomponentti."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :tallennus-kaynnissa? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Jos true, piirtää latausindikaattorin."}}
    :sanastot {:variantti :nappivariantti
               :ikoni :ikoni}
    :simulaattori-asetukset {:ikoni {:tyyppi :keyword :arvot simulaattori-ikonit :pakollinen? false :oletus nil :kuvaus "Nimetty simulaattorinappi-ikoni."}}
    :kuvaus "Yhteinen toimintopainike. Renderöi oman button-elementin. :variantti valitsee nimetyn tyylin; käyttöpaikan :luokka voi edelleen tuoda Bootstrapin btn-luokat."}
   {:id :murupolku
    :nimi "Murupolku"
    :ryhma :toiminnot
    :luonne :shared-komponentti
    :rooli :navigaatio
    :suositus :kaytossa
    :korvaa []
    :slotit #{}
    :tilat #{:normaali :piilotettu}
    :sallitut-vanhemmat #{:sivu}
    :bootstrap-tila :riippuvainen
    :bootstrap-luokat ["col-sm-7" "col-sm-5" "dropdown" "dropdown-menu" "dropdown-toggle" "open" "hide"]
    :funktio "harja.views.murupolku/murupolku"
    :kuvaus "Sovelluksenlaajuinen navigaatio: hallintayksikön, urakan, urakoitsijan ja urakkatyypin valinta. Renderöidään kerran sivun yläosaan, ja se lukee navigaation tiloja itse. Kiinteät id:t (esim. alasveto-urakka) estävät toisen instanssin renderöinnin samalle sivulle."
    :asetukset {}}
   {:id :linkki
    :nimi "Linkki"
    :ryhma :toiminnot
    :luonne :shared-komponentti
    :rooli :toiminto
    :suositus :uuteen-ui
    :korvaa []
    :slotit #{:teksti :toiminto}
    :tilat #{:normaali :disabloitu}
    :sallitut-vanhemmat #{:sivu :pino :toimintoryhma :vaaka :osio :ruudukko}
    :bootstrap-tila :ei-riippuvuutta
    :funktio "harja.ui.yleiset/linkki"
    :sanastot {:ikoni :ikoni}
    :design-sopimus {:asetukset {:otsikko {:tyyppi :merkkijono} :ikoni {} :disabloitu? {}}}
    :kuvaus "Toimintolinkki, joka kutsuu käyttöpaikan funktiota. Disabloituna näkyy tekstinä ilman href-linkkiä."
    :asetukset {:otsikko {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Linkin teksti tai sisältö."}
                :toiminto {:tyyppi :funktio :pakollinen? true :oletus nil :kuvaus "Kutsutaan klikkauksella."}
                :disabloitu? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Jos true, linkki ei ole klikattava."}
                :style {:tyyppi :map :pakollinen? false :oletus nil :kuvaus "Inline-tyylit."}
                :ikoni {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Ikonikomponentti otsikon edessä."}
                :stop-propagation {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Jos true, klikkaus ei kupli ylemmille elementeille."}
                :block? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Jos true, linkki on display block."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Linkin CSS-luokka."}}
    :simulaattori-asetukset {:ikoni {:tyyppi :keyword :arvot simulaattori-ikonit :pakollinen? false :oletus nil :kuvaus "Nimetty simulaattorilinkki-ikoni."}}}
   {:id :suodatin
    :nimi "Suodatin"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:kentta}
    :tilat #{:normaali :tyhja :virhe}
    :sallitut-vanhemmat #{:suodatinrivi :pino :vaaka :osio :ruudukko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Suodattimen label ja kenttä. Käytössä tarjoushintojen näkymässä. Simulaattorissa suodatin renderöi lapsenaan yhden rekisteröidyn kentän ja välittää sille id:n; ilman lasta se renderöi tekstikentän."
    :funktio "harja.ui.perus.lomakkeet.suodatin/suodatin"
    :sanastot {:leveys :leveys}
    :asetukset {:otsikko {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Suodattimen valinnainen otsikko. Ilman otsikkoa lapsi käyttää syötealueen korkeutta."}
                :id {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Suodattimen id."}
                :leveys {:tyyppi :keyword :pakollinen? false :kuvaus "Suodattimen leveys: :pieni, :keski, :suuri, :sisalto (sisällön mitan mukaan) tai :taysi."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}}
    :simulaattori-slotit {:kentta {:max 1}}
    :design-sopimus {:asetukset {:otsikko {} :leveys {} :data-cy {}}}}
   {:id :tekstikentta
    :nimi "Tekstikenttä"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :kenttaryhma :suodatin :suodatinrivi}
    :bootstrap-tila :osittain-riippuvainen
    :kuvaus "Yksirivinen tekstikenttä. Arvo ja muutoksen käsittely omistaa käyttöpaikka. Lomake-tilassa kenttä saa Bootstrapin form-control-luokan."
    :funktio "harja.ui.kentat/tee-kentta"
    :asetukset {:tyyppi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Kentän tyyppi, tässä :string."}
                :arvo {:tyyppi :atomi :pakollinen? true :oletus nil :kuvaus "Atomi, johon arvo tallennetaan."}
                :placeholder {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Paikkamerkkiteksti."}
                :elementin-id {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Input-elementin id."}
                :disabled? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, kenttä on disabloitu."}
                :lomake? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, kenttä on lomakkeen osa."}}
    :design-sopimus {:asetukset {:placeholder {} :disabled? {}}}
    :simulaattori-asetukset {:tila-avain {:tyyppi :keyword :pakollinen? false :oletus nil :kuvaus "Simulaattorin jaetun datatilan avain."}}}
   {:id :numerokentta
    :nimi "Numerokenttä"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :kenttaryhma :suodatin}
    :bootstrap-tila :osittain-riippuvainen
    :kuvaus "Numerokenttä muotoilee arvon ja hyväksyy vain sallitut luvut. Lomake-tilassa kenttä saa Bootstrapin form-control-luokan."
    :funktio "harja.ui.kentat/tee-kentta"
    :asetukset {:tyyppi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Kentän tyyppi, tässä :numero."}
                :arvo {:tyyppi :atomi :pakollinen? true :oletus nil :kuvaus "Atomi, johon arvo tallennetaan."}
                :desimaalien-maara {:tyyppi :numero :pakollinen? false :oletus nil :kuvaus "Suurin sallittu desimaalien määrä."}
                :kokonaisosan-maara {:tyyppi :numero :pakollinen? false :oletus nil :kuvaus "Suurin sallittu kokonaisosan pituus."}
                :kokonaisluku? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, sallitaan vain kokonaisluvut."}
                :vaadi-ei-negatiivinen? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, negatiiviset arvot hylätään."}
                :elementin-id {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Input-elementin id."}
                :lomake? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, kenttä on lomakkeen osa."}}
    :design-sopimus {:asetukset {:desimaalien-maara {:kokonaisluku? true :minimi 0 :maksimi 308}
                                 :kokonaisosan-maara {:kokonaisluku? true :minimi 1}
                                 :kokonaisluku? {} :vaadi-ei-negatiivinen? {}}}}
   {:id :paivamakentta
    :nimi "Päivämääräkenttä"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :kenttaryhma}
    :bootstrap-tila :osittain-riippuvainen
    :kuvaus "Päivämääräkenttä valintakalenterilla. Arvon ja validoinnin omistaa käyttöpaikka."
    :funktio "harja.ui.kentat/tee-kentta"
    :asetukset {:tyyppi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Kentän tyyppi, tässä :pvm."}
                :arvo {:tyyppi :atomi :pakollinen? true :oletus nil :kuvaus "Atomi, johon päivämäärä tallennetaan."}
                :placeholder {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Paikkamerkkiteksti."}
                :elementin-id {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Input-elementin id."}
                :disabled? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, kenttä on disabloitu."}
                :lomake? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, kenttä on lomakkeen osa."}}
    :design-sopimus {:asetukset {:placeholder {} :disabled? {}}}}
   {:id :tekstialue
    :nimi "Tekstialue"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :kenttaryhma}
    :bootstrap-tila :osittain-riippuvainen
    :kuvaus "Monirivinen tekstikenttä. Arvo ja muutoksen käsittely omistaa käyttöpaikka."
    :funktio "harja.ui.kentat/tee-kentta"
    :asetukset {:tyyppi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Kentän tyyppi, tässä :text."}
                :arvo {:tyyppi :atomi :pakollinen? true :oletus nil :kuvaus "Atomi, johon teksti tallennetaan."}
                :placeholder {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Paikkamerkkiteksti."}
                :elementin-id {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Tekstialueen id."}
                :disabled? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, tekstialue on disabloitu."}
                :lomake? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, tekstialue on lomakkeen osa."}}
    :design-sopimus {:asetukset {:placeholder {} :disabled? {}}}}
   {:id :sahkopostikentta
    :nimi "Sähköpostikenttä"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :suodatin :kenttaryhma}
    :bootstrap-tila :osittain-riippuvainen
    :kuvaus "Sähköpostiosoitteen syöttökenttä selaimen omalla tyypillä. Lomake-tilassa kenttä saa Bootstrapin form-control-luokan."
    :funktio "harja.ui.kentat/tee-kentta"
    :design-sopimus {:asetukset {:placeholder {} :disabled? {}}}
    :asetukset {:tyyppi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Kentän tyyppi, tässä :email."}
                :arvo {:tyyppi :atomi :pakollinen? true :oletus nil :kuvaus "Atomi, johon arvo tallennetaan."}
                :placeholder {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Paikkamerkkiteksti."}
                :on-focus {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan kentän fokusoituessa."}
                :on-blur {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan kentältä poistuttaessa."}
                :disabled? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, kenttä on disabloitu."}
                :lomake? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, kenttä on lomakkeen osa."}}}
   {:id :puhelinkentta
    :nimi "Puhelinkenttä"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :suodatin}
    :bootstrap-tila :osittain-riippuvainen
    :kuvaus "Puhelinnumeron syöttökenttä. Lomake-tilassa kenttä saa Bootstrapin form-control-luokan, ellei vayla-tyyli? ole päällä."
    :funktio "harja.ui.kentat/tee-kentta"
    :design-sopimus {:asetukset {:placeholder {} :disabled? {}}}
    :asetukset {:tyyppi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Kentän tyyppi, tässä :puhelin."}
                :arvo {:tyyppi :atomi :pakollinen? true :oletus nil :kuvaus "Atomi, johon arvo tallennetaan."}
                :placeholder {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Paikkamerkkiteksti."}
                :pituus {:tyyppi :numero :pakollinen? false :oletus nil :kuvaus "Kentän merkkipituus."}
                :vayla-tyyli? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, käyttää Väylä-tyylin kenttää."}
                :disabled? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, kenttä on disabloitu."}
                :lomake? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, kenttä on lomakkeen osa."}}}
   {:id :valintaruutu
    :nimi "Valintaruutu"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :suodatin}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Yksittäinen valintaruutu, jonka tila on boolean-atomi tai atomi, jonka arvo on true, false tai ::indeterminate."
    :funktio "harja.ui.kentat/tee-kentta"
    :asetukset {:tyyppi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Kentän tyyppi, tässä :checkbox."}
                :arvo {:tyyppi :atomi :pakollinen? true :oletus nil :kuvaus "Atomi, johon valinta tallennetaan."}
                :teksti {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Ruudun vieressä näkyvä teksti."}
                :disabled? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, ruutu on disabloitu."}
                :iso-clickalue? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, koko alue on klikattava."}
                :valitse! {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan valinnan muuttuessa."}}
    :simulaattori-asetukset {:data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Simulaattorin E2E-tunniste."}}
    :design-sopimus {:asetukset {:teksti {} :disabled? {} :iso-clickalue? {} :data-cy {:simulaattori-asetus? true}}}}
   {:id :raksiboksi
    :nimi "Raksiboksi"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo :komponentti :info}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :suodatin :sivu}
    :bootstrap-tila :riippuvainen
    :kuvaus "Valintaruutu teksti- ja infoalueella. Käärii valintaruudun span.raksiboksi-elementtiin ja input-group-rakenteeseen, joten Bootstrap-luokat tulevat mukaan."
    :funktio "harja.ui.kentat/raksiboksi"
    :design-sopimus {:asetukset {:teksti {} :tiivis? {} :disabled? {}}}
    :asetukset {:teksti {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Ruudun vieressä näkyvä teksti."}
                :toiminto {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan valinnan muuttuessa."}
                :tiivis? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, ruutu on tiiviimmässä muodossa."}
                :disabled? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, ruutu on disabloitu."}
                :komponentti {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Valinnaisesti ruudun viereen renderöitävä komponentti."}
                :info-teksti {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Infoteksti, joka näytetään nayta-infoteksti?-asetuksen ollessa true."}
                :nayta-infoteksti? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, info-teksti näytetään."}}}
   {:id :radiokentta
    :nimi "Radiokenttä"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :suodatin}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Vaihtoehdoista yksi valitaan radiopainikkeella. Arvo on atomi."
    :funktio "harja.ui.kentat/tee-kentta"
    :design-sopimus {:asetukset {:valinnat {:alkio {:tyyppi :merkkijono}} :disabled? {}}}
    :asetukset {:tyyppi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Kentän tyyppi, tässä :radio."}
                :arvo {:tyyppi :atomi :pakollinen? true :oletus nil :kuvaus "Atomi, johon valinta tallennetaan."}
                :valinnat {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Valittavat vaihtoehdot." :alkio {:tyyppi :muu}}
                :valinta-nayta {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Muodostaa vaihtoehdon näytettävän tekstin."}
                :valinta-arvo {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Muodostaa vaihtoehdon arvon."}
                :disabled? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, kenttä on disabloitu."}}}
   {:id :checkbox-ryhma
    :nimi "Checkbox-ryhmä"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :suodatin}
    :bootstrap-tila :osittain-riippuvainen
    :bootstrap-luokat ["col-sm-"]
    :kuvaus "Monivalinta, jossa arvo on joukko. Yksi palsta ei käytä Bootstrap-luokkia, useampi palsta käyttää col-sm-*-luokkia."
    :funktio "harja.ui.kentat/tee-kentta"
    :design-sopimus {:asetukset {:vaihtoehdot {:alkio {:tyyppi :merkkijono}} :palstoja {} :disabloi {}}}
    :asetukset {:tyyppi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Kentän tyyppi, tässä :checkbox-group."}
                :arvo {:tyyppi :atomi :pakollinen? true :oletus nil :kuvaus "Atomi, johon valitut arvot tallennetaan."}
                :vaihtoehdot {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Valittavat vaihtoehdot." :alkio {:tyyppi :muu}}
                :vaihtoehto-nayta {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Muodostaa vaihtoehdon näytettävän tekstin."}
                :palstoja {:tyyppi :numero :pakollinen? false :oletus nil :kuvaus "Vaihtoehtojen palstamäärä."}
                :disabloi {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, ryhmä on disabloitu."}}}
   {:id :radio-group
    :nimi "Radio-ryhmä (tee-kentta)"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:arvo}
    :tilat #{:normaali :tyhja :estetty}
    :sallitut-vanhemmat #{:pino :suodatin :kenttaryhma}
    :bootstrap-tila :osittain-riippuvainen
    :bootstrap-luokat ["radio"]
    :kuvaus "Vaihtoehdoista yksi valitaan radiopainikkeella. Vayla-tyylissä käytetään omaa markupia, muuten Bootstrapin radio-luokkaa."
    :funktio "harja.ui.kentat/tee-kentta"
    :design-sopimus {:asetukset {:vaihtoehdot {:alkio {:tyyppi :merkkijono}} :nayta-rivina? {} :vayla-tyyli? {} :disabloitu? {}}}
    :asetukset {:tyyppi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Kentän tyyppi, tässä :radio-group."}
                :vaihtoehdot {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Valittavat vaihtoehdot." :alkio {:tyyppi :muu}}
                :vaihtoehto-nayta {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Muodostaa vaihtoehdon näytettävän tekstin."}
                :vaihtoehto-arvo {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Muodostaa vaihtoehdon arvon."}
                :oletusarvo {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Valitaan, jos arvoa ei ole vielä asetettu."}
                :nayta-rivina? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Näyttää vaihtoehdot vierekkäin."}
                :vayla-tyyli? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Käyttää Väylän radio-markupia."}
                :disabloitu? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, ryhmä on disabloitu."}}}
   {:id :valinta
    :nimi "Valinta (tee-kentta)"
    :ryhma :alasvedot
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :vanha
    :korvaa []
    :slotit #{:arvo :vaihtoehdot}
    :tilat #{:normaali :tyhja :virhe :estetty}
    :sallitut-vanhemmat #{:pino :kenttaryhma}
    :bootstrap-tila :riippuvainen
    :kuvaus "Pudotusvalikko tee-kentän kautta. Renderöi livi-pudotusvalikon, joka käyttää Bootstrapin dropdown-luokkaa. Uuteen UI:hin suositellaan livi-pudotusvalikkoa."
    :funktio "harja.ui.kentat/tee-kentta"
    :asetukset {:tyyppi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Kentän tyyppi, tässä :valinta."}
                :valinnat {:tyyppi :vektori :pakollinen? false :oletus nil :kuvaus "Valittavat vaihtoehdot. Vaihtoehto tai valinnat-fn on pakollinen."}
                :valinnat-fn {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Muodostaa vaihtoehdot käyttöpaikan datasta."}
                :valinta-nayta {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Muodostaa vaihtoehdon näytettävän tekstin."}
                :valinta-arvo {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Muodostaa vaihtoehdon arvon."}
                :elementin-id {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Kentän id."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :disabled? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, kenttä on disabloitu."}}}
   {:id :dropdown
    :nimi "Dropdown-valikko"
    :ryhma :toiminnot
    :luonne :shared-komponentti
    :rooli :navigaatio
    :suositus :ei-suositusta
    :korvaa []
    :slotit #{:otsikko :kohteet}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :pino :toimintoryhma}
    :bootstrap-tila :riippuvainen
    :bootstrap-luokat ["dropdown-toggle" "dropdown-menu"]
    :kuvaus "Otsikko ja vaihtoehtolista. Ei lomakekenttä. Avautumisen tila ei kuulu komponenttiin, joten esikatselu näyttää vain otsikon."
    :funktio "harja.ui.bootstrap/dropdown"
    :asetukset {:title {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Valikon otsikko."}
                :items {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Valikon kohteet, jokainen kääritään li-elementtiin."}}}
   {:id :pino
    :nimi "Pino"
    :ryhma :layout
    :luonne :shared-komponentti
    :rooli :asettelu
    :suositus :uuteen-ui
    :korvaa []
    :slotit #{:lapset}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:lomake :sivu :pino :vaaka :osio :ruudukko :panel :kortti :sailio :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Pystysuuntainen asettelu, joka omistaa lasten väliset välit."
    :funktio "harja.ui.perus.layout.pino/pino"
    :sanastot {:vali :vali}
    :design-sopimus {:asetukset {:vali {} :data-cy {}}}
    :asetukset {:vali {:tyyppi :keyword :pakollinen? false :kuvaus "Lasten väli: :minimi, :pieni, :keskipieni, :keski, :suuri, :erittain-suuri tai :valtava."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka."}}}
   {:id :vaaka
    :nimi "Vaaka"
    :ryhma :layout
    :luonne :shared-komponentti
    :rooli :asettelu
    :suositus :uuteen-ui
    :korvaa ["Rajauston sisäinen flex-rivi"]
    :slotit #{:lapset}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :pino :vaaka :panel :kortti :toimintoryhma :suodatinrivi :sailio :osio :ruudukko :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Vaakasuuntainen flex-asettelu, joka omistaa lasten välit, rivityksen ja tasaukset."
    :funktio "harja.ui.perus.layout.vaaka/vaaka"
    :sanastot {:vali :vali :tasaus :paatasaus :ristitasaus :ristitasaus}
    :asetukset {:vali {:tyyppi :keyword :pakollinen? false :kuvaus "Lasten väli: :minimi, :pieni, :keskipieni, :keski, :suuri, :erittain-suuri tai :valtava."}
                :rivita? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Rivittää lapset seuraavalle riville tilan loppuessa."}
                :tasaus {:tyyppi :keyword :pakollinen? false :kuvaus "Päätasaus: :alku, :keskelle, :loppu tai :valiin."}
                :ristitasaus {:tyyppi :keyword :pakollinen? false :kuvaus "Ristitasaus: :alku, :keskelle, :loppu tai :venyta."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka."}}
    :design-sopimus {:asetukset {:vali {} :tasaus {} :ristitasaus {} :rivita? {} :data-cy {}}}}
   {:id :sailio
    :nimi "Säiliö"
    :ryhma :layout
    :luonne :shared-komponentti
    :rooli :asettelu
    :suositus :uuteen-ui
    :korvaa ["Sivukohtainen sisällön max-width- ja reunus-LESS"]
    :slotit #{:lapset}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu}
    :design-sopimus {:asetukset {:leveys {} :sisareuna {} :keskita? {} :data-cy {}}}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Rajoittaa sivusisällön leveyden ja vaakasuuntaisen sisäreunan nimettyjen tokenien avulla. Oletuksena ei aseta ulkomarginaaleja. Valinnainen keskitys vaakasuunnassa."
    :funktio "harja.ui.perus.layout.sailio/sailio"
    :sanastot {:leveys :sailio-leveys :sisareuna :vali}
    :asetukset {:leveys {:tyyppi :keyword :pakollinen? false :kuvaus "Sisällön enimmäisleveys: :pieni, :keski, :suuri tai :taysi."}
                :sisareuna {:tyyppi :keyword :pakollinen? false :kuvaus "Vaakasuuntainen sisäreuna: :minimi, :pieni, :keskipieni, :keski, :suuri, :erittain-suuri tai :valtava."}
                :keskita? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Keskittää säiliön vaakasuunnassa, kun sisältö on rajattua leveyttä kapeampi."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka."}}}
   {:id :tekstirooli
    :nimi "Tekstirooli"
    :ryhma :sisalto
    :luonne :shared-komponentti
    :rooli :sisalto
    :suositus :uuteen-ui
    :korvaa ["Sivukohtainen kappale-markup"]
    :slotit #{}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :sailio :pino :vaaka :lomake :osio :ruudukko :kortti :panel :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Turvallinen datavetoinen teksti. Komponentti ei tulkitse HTML:ää, valitsee tekstin kappale- tai rivielementin eikä omista ulkomarginaalia."
    :funktio "harja.ui.perus.sisalto.tekstirooli/tekstirooli"
    :sanastot {:tyyli :tekstityyli
               :vari :tekstivari}
    :asetukset {:teksti {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Näytettävä kappaleteksti."}
                :tyyli {:tyyppi :keyword :pakollinen? false :kuvaus "Tekstin typografinen tyyli: perus tai alaotsikko."}
                :vari {:tyyppi :keyword :pakollinen? false :kuvaus "Tekstin semanttinen väri: perus, toissijainen, varoitus, onnistui tai virhe."}
                :elementti {:tyyppi :keyword :arvot #{:kappale :rivi} :pakollinen? false :oletus :kappale :kuvaus "Tekstin semanttinen elementti: kappale (p) tai rivi (span)."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka juurielementille."}}
    :design-sopimus {:asetukset {:teksti {} :tyyli {} :vari {} :data-cy {}}}}
   {:id :koodi
    :nimi "Koodi"
    :ryhma :sisalto
    :luonne :shared-komponentti
    :rooli :sisalto
    :suositus :uuteen-ui
    :korvaa ["Sivukohtainen pre/code-lohko"]
    :slotit #{}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :sailio :pino :vaaka :osio :ruudukko :kortti :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Esilaskettu teksti monospace-lohkossa. Pitkät rivit rullautuvat lohkon sisällä, eikä teksti tulkita HTML:nä."
    :funktio "harja.ui.perus.sisalto.koodi/koodi"
    :design-sopimus {:asetukset {:teksti {} :data-cy {}}}
    :asetukset {:teksti {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Näytettävä kooditeksti."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka juurielementille."}}}
   {:id :puu
    :nimi "Puu"
    :ryhma :sisalto
    :luonne :shared-komponentti
    :rooli :sisalto
    :suositus :ei-suositusta
    :legacy-paatos :legacy
    :korvaa ["Sivukohtainen ul/li-puu"]
    :slotit #{}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :sailio :pino :vaaka :osio :ruudukko :kortti :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Sisäkkäinen luettelo solmuista. Solmu on {:teksti \"...\" :lapset [...]}, jossa :teksti on ei-tyhjä merkkijono ja :lapset on valinnainen lista samassa muodossa. Virheellinen solmumuoto keskeyttää renderöinnin."
    :funktio "harja.ui.perus.sisalto.puu/puu"
    :asetukset {:solmut {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Solmut muodossa {:teksti ... :lapset [...]}."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka juurielementille."}}}
   {:id :laatikko
    :nimi "Laatikko"
    :ryhma :layout
    :luonne :shared-komponentti
    :rooli :rakenne
    :suositus :uuteen-ui
    :korvaa ["Sivukohtainen värillinen sisältöwrapper"]
    :slotit #{:lapset}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :sailio :pino :vaaka :osio :ruudukko :kortti :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Yleinen sisältölaatiko, jonka pinta, reuna, sisennys ja leveys valitaan nimetyistä sanastoista. Laatikko ei omista ulkomarginaalia."
    :funktio "harja.ui.perus.sisalto.laatikko/laatikko"
    :sanastot {:savy :savy
               :reuna :reuna
               :sisennys :sisennys
               :ylasisennys :ylasisennys
               :oikeasisennys :oikeasisennys
               :alasisennys :alasisennys
               :vasensisennys :vasensisennys
               :vali :vali
               :leveys :leveys}
    :asetukset {:savy {:tyyppi :keyword :pakollinen? false :kuvaus "Laatikon pintasävy."}
                :reuna {:tyyppi :keyword :pakollinen? false :kuvaus "Laatikon reunasävy."}
                :sisennys {:tyyppi :keyword :pakollinen? false :kuvaus "Laatikon sisäreuna sisennyssanaston mukaan."}
                :ylasisennys {:tyyppi :keyword :pakollinen? false :kuvaus "Laatikon yläreunan sisennys; ohittaa yleisen sisennyksen."}
                :oikeasisennys {:tyyppi :keyword :pakollinen? false :kuvaus "Laatikon oikean reunan sisennys; ohittaa yleisen sisennyksen."}
                :alasisennys {:tyyppi :keyword :pakollinen? false :kuvaus "Laatikon alareunan sisennys; ohittaa yleisen sisennyksen."}
                :vasensisennys {:tyyppi :keyword :pakollinen? false :kuvaus "Laatikon vasemman reunan sisennys; ohittaa yleisen sisennyksen."}
                :vali {:tyyppi :keyword :pakollinen? false :kuvaus "Laatikon lasten väli: :minimi, :pieni, :keskipieni, :keski, :suuri, :erittain-suuri tai :valtava."}
                :leveys {:tyyppi :keyword :pakollinen? false :kuvaus "Laatikon leveys."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka juurielementille."}}
    :design-sopimus {:asetukset {:savy {:arvot #{:ei :neutraali}}
                                 :sisennys {} :ylasisennys {} :oikeasisennys {}
                                 :alasisennys {} :vasensisennys {} :vali {} :leveys {} :reuna {} :data-cy {}}}}
   {:id :osio
    :nimi "Osio"
    :ryhma :layout
    :luonne :shared-komponentti
    :rooli :rakenne
    :suositus :uuteen-ui
    :korvaa ["Sivukohtainen otsikollinen wrapper-rakenne"]
    :slotit #{:lapset}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :pino :vaaka :panel :kortti :sailio :osio :ruudukko :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Semanttinen, otsikollinen sisältöalue. Käyttöpaikan antama id yhdistää osion ja otsikon."
    :funktio "harja.ui.perus.layout.osio/osio"
    :design-sopimus {:asetukset {:otsikko {:tyyppi :merkkijono} :otsikkotaso {} :vali {} :data-cy {:simulaattori-asetus? true}}}
    :sanastot {:vali :vali}
    :asetukset {:id {:tyyppi :merkkijono :pakollinen? true :ei-tyhja? true :oletus nil :kuvaus "Vakaa osion id ja saavutettavuusyhteyden perusta."}
                :otsikko {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Osion otsikko."}
                :otsikkotaso {:tyyppi :numero :arvot #{1 2 3 4 5 6} :pakollinen? false :oletus 2 :kuvaus "Otsikkoelementin taso 1–6."}
                :vali {:tyyppi :keyword :pakollinen? false :kuvaus "Otsikon ja sisällön sekä sisällön lasten väli: :minimi, :pieni, :keskipieni, :keski, :suuri, :erittain-suuri tai :valtava."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste, oletuksena id."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka."}}
    :simulaattori-asetukset {:data-cy {:tyyppi :merkkijono :pakollinen? true :ei-tyhja? true :oletus nil :kuvaus "Vakaa osion id, aria-labelledby-yhteys ja E2E-ankkuri simulaattorissa."}}}
   {:id :ruudukko
    :nimi "Ruudukko"
    :ryhma :layout
    :luonne :shared-komponentti
    :rooli :asettelu
    :suositus :uuteen-ui
    :korvaa ["Sivukohtainen CSS-grid ja Bootstrapin row/col-*"]
    :slotit #{:lapset}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :pino :vaaka :panel :kortti :sailio :osio :laatikko}
    :design-sopimus {:asetukset {:palstoja {:kuvaus-katalogiin? true
                                            :vaihtoehdot [{:kuvaus ruudukon-palstamaara}
                                                          {:kuvaus ruudukon-palstamaarakartta
                                                           :avaimet {:oletus {} :kapea {}}}]}
                                 :jako {} :vali {} :data-cy {}}}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Rajattu 1–6-palstainen grid. Numeromuodossa kapealla käytetään yhtä palstaa; kartalla voi valita kapean palstamäärän tasaiselle jaolle."
    :funktio "harja.ui.perus.layout.ruudukko/ruudukko"
    :sanastot {:vali :vali
               :jako :ruudukko-jako}
    :asetukset {:palstoja {:tyyppi :yksi-naista :arvot ruudukon-palstamaarat
                           :vaihtoehdot [ruudukon-palstamaara ruudukon-palstamaarakartta]
                           :pakollinen? false :oletus 2
                           :kuvaus "Palstamäärä 1–6 tai kartta {:oletus 3 :kapea 2}; kartta vaatii tasaisen jaon."}
                :jako {:tyyppi :keyword :pakollinen? false :kuvaus "Ruudukon palstajako: tasainen, 1/4, 2/1, 5/7 tai 7/5. 1/4 on kapea sivupalkki ja sisältö. Epäsymmetrinen jako ohittaa palstojen määrän."}
                :vali {:tyyppi :keyword :pakollinen? false :kuvaus "Lasten väli: :minimi, :pieni, :keskipieni, :keski, :suuri, :erittain-suuri tai :valtava."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka."}}}
   {:id :kortti
    :nimi "Kortti"
    :ryhma :layout
    :luonne :shared-komponentti
    :rooli :rakenne
    :suositus :uuteen-ui
    :korvaa ["bootstrap/panel" "Sivukohtainen otsake- ja sisältöwrapper"]
    :slotit #{:otsake :sisalto :alatunniste}
    :tilat #{:normaali :tyhja :auki :kiinni}
    :sallitut-vanhemmat #{:sivu :sailio :pino :vaaka :osio :ruudukko :kortti :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Yhteen kuuluvaa sisältöä ryhmittelevä kortti. Otsake, sisältö ja alatunniste ovat erillisiä alueita; käyttöpaikka antaa sisällön, toiminnon ja tilan."
    :funktio "harja.ui.perus.sisalto.kortti/kortti"
    :design-sopimus {:asetukset {:otsikko {:tyyppi :merkkijono} :otsikkotaso {} :kuvaus {:tyyppi :merkkijono}
                                 :toiminto {:tyyppi :merkkijono}
                                 :merkki {:avaimet {:teksti {}
                                                    :savy {:oletus :ei}
                                                    :muoto {:oletus :pilleri}}}
                                 :merkki-sijainti {} :sisennys {} :ylasisennys {} :oikeasisennys {}
                                 :alasisennys {} :vasensisennys {} :vali {} :savy {} :reuna {}
                                 :avattava? {} :auki? {} :data-cy {:simulaattori-asetus? true}}}
    :sanastot {:savy :savy :reuna :reuna :sisennys :sisennys
               :ylasisennys :ylasisennys :oikeasisennys :oikeasisennys
               :alasisennys :alasisennys :vasensisennys :vasensisennys
               :vali :vali}
    :asetukset {:id {:tyyppi :merkkijono :pakollinen? true :ei-tyhja? true :oletus nil :kuvaus "Vakaa kortin id ja otsikkoyhteyden perusta."}
                :otsikko {:tyyppi :hiccup :pakollinen? false :pakollinen-kun :avattava? :oletus nil :kuvaus "Kortin otsikko. Pakollinen avattavalla kortilla."}
                :otsikkotaso {:tyyppi :numero :arvot #{1 2 3 4 5 6} :pakollinen? false :oletus 3 :kuvaus "Otsikkoelementin taso 1–6."}
                :kuvaus {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Otsikon alla näytettävä kuvaus."}
                :toiminto {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Otsakkeen oikean reunan toiminto."}
                :merkki {:tyyppi :map :pakollinen? false :oletus nil :kuvaus "Valinnainen otsakkeen tila- tai päätösmerkki karttana {:teksti ... :savy ... :muoto ...}."
                         :avaimet {:teksti {:tyyppi :merkkijono :pakollinen? true :ei-tyhja? true :kuvaus "Merkin teksti."}
                                   :savy {:tyyppi :keyword :sanasto :savy :pakollinen? false :kuvaus "Merkin pintasävy."}
                                   :muoto {:tyyppi :keyword :sanasto :merkki-muoto :pakollinen? false :kuvaus "Merkin muoto."}}}
                :merkki-sijainti {:tyyppi :keyword :arvot #{:oikealle :otsikon-jalkeen} :pakollinen? false :oletus :oikealle :kuvaus "Merkin sijainti: otsakkeen oikea reuna tai heti otsikon jälkeen."}
                :alatunniste {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Kortin alatunniste, esimerkiksi toiminnot."}
                :sisennys {:tyyppi :keyword :pakollinen? false :kuvaus "Kortin sisäreuna sisennyssanaston mukaan."}
                :ylasisennys {:tyyppi :keyword :pakollinen? false :kuvaus "Kortin yläreunan sisennys; ohittaa yleisen sisennyksen."}
                :oikeasisennys {:tyyppi :keyword :pakollinen? false :kuvaus "Kortin oikean reunan sisennys; ohittaa yleisen sisennyksen."}
                :alasisennys {:tyyppi :keyword :pakollinen? false :kuvaus "Kortin alareunan sisennys; ohittaa yleisen sisennyksen."}
                :vasensisennys {:tyyppi :keyword :pakollinen? false :kuvaus "Kortin vasemman reunan sisennys; ohittaa yleisen sisennyksen."}
                :vali {:tyyppi :keyword :pakollinen? false :kuvaus "Kortin sisällön lasten väli: :minimi, :pieni, :keskipieni, :keski, :suuri, :erittain-suuri tai :valtava."}
                :savy {:tyyppi :keyword :pakollinen? false :kuvaus "Kortin pintasävy."}
                :reuna {:tyyppi :keyword :pakollinen? false :kuvaus "Kortin reunasävy. Sävy ei muuta kortin pintaa."}
                :avattava? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Kun true, kortin sisältö avataan saavutettavalla kontrolloidulla painikkeella."}
                :auki? {:tyyppi :boolean :pakollinen? false :pakollinen-kun :avattava? :oletus nil :kuvaus "Avattavan kortin kontrolloitu avoimuustila. Pakollinen avattavalla kortilla."}
                :vaihda-fn {:tyyppi :funktio :pakollinen? false :pakollinen-kun :avattava? :oletus nil :kuvaus "Saadaan (vaihda-fn uusi-auki?-arvo), kun avauspainiketta painetaan. Pakollinen avattavalla kortilla."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste, oletuksena id."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka juurielementille."}}
    :simulaattori-asetukset {:data-cy {:tyyppi :merkkijono :pakollinen? true :ei-tyhja? true :oletus nil :kuvaus "Vakaa kortin id ja E2E-ankkuri simulaattorissa."}}}
   {:id :merkki
    :nimi "Merkki"
    :ryhma :palautteet
    :luonne :shared-komponentti
    :rooli :palaute
    :suositus :uuteen-ui
    :korvaa ["sivukohtainen badge-merkki"]
    :slotit #{}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :sailio :pino :vaaka :osio :ruudukko :kortti :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Lyhyt tila- tai päätösteksti jaetulla pintasävyllä. Syy ja teksti tulevat käyttöpaikalta."
    :funktio "harja.ui.perus.sisalto.merkki/merkki"
    :sanastot {:savy :savy :muoto :merkki-muoto}
    :design-sopimus {:asetukset {:teksti {} :savy {} :muoto {} :data-cy {}}}
    :asetukset {:id {:tyyppi :merkkijono :pakollinen? true :ei-tyhja? true :oletus nil :kuvaus "Vakaa merkin id."}
                :teksti {:tyyppi :merkkijono :pakollinen? true :ei-tyhja? true :oletus nil :kuvaus "Merkin näytettävä teksti."}
                :savy {:tyyppi :keyword :pakollinen? false :kuvaus "Merkin pintasävy."}
                :muoto {:tyyppi :keyword :pakollinen? false :kuvaus "Merkin muoto: pyöristetty pilleri tai tuotantotunniste."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste, oletuksena id."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka juurielementille."}}
    :simulaattori-asetukset {:data-cy {:tyyppi :merkkijono :pakollinen? true :ei-tyhja? true :oletus nil :kuvaus "Vakaa merkin id ja E2E-ankkuri simulaattorissa."}}}
   {:id :suodatinrivi
    :nimi "Suodatinrivi"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :asettelu
    :suositus :uuteen-ui
    :korvaa []
    :slotit #{:suodattimet}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :pino :vaaka :osio :ruudukko}
    :design-sopimus {:asetukset {:data-cy {}}}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Rivittyvä rivi suodattimille."
    :funktio "harja.ui.perus.lomakkeet.suodatinrivi/suodatinrivi"
    :asetukset {:data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka."}}}
   {:id :toimintoryhma
    :nimi "Toimintoryhmä"
    :ryhma :toiminnot
    :luonne :shared-komponentti
    :rooli :asettelu
    :suositus :kaytossa
    :korvaa []
    :slotit #{:toiminnot}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:lomake :sivu :pino :vaaka :osio :ruudukko :kortti :laatikko}
    :design-sopimus {:asetukset {:data-cy {}}}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Ryhmittelee käyttöpaikan toimintopainikkeet. Painikkeet tulevat käyttöpaikalta."
    :funktio "harja.ui.perus.toiminnot.toimintoryhma/toimintoryhma"
    :asetukset {:data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka."}}}
   {:id :tilaviesti
    :nimi "Tilaviesti"
    :ryhma :palautteet
    :luonne :shared-komponentti
    :rooli :palaute
    :suositus :uuteen-ui
    :korvaa []
    :slotit #{}
    :tilat #{:lataus :onnistui :virhe}
    :sallitut-vanhemmat #{:lomake :sivu :pino :vaaka :osio :ruudukko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Lataus-, onnistumis- tai virhetila käyttöpaikan antamalla viestillä. Säiliö näkyy aina, tyhjä viesti ei näy."
    :funktio "harja.ui.perus.palaute.tilaviesti/tilaviesti"
    :design-sopimus {:asetukset {:tila {} :viesti {} :data-cy {}}}
    :asetukset {:tila {:tyyppi :keyword :arvot #{:lataus :onnistui :virhe} :pakollinen? true :oletus nil :kuvaus "Tila: :lataus, :onnistui tai :virhe."}
                :viesti {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Näytettävä viesti."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka."}}}
   {:id :kenttaryhma
    :nimi "Kenttäryhmä"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :rakenne
    :suositus :uuteen-ui
    :korvaa []
    :slotit #{:kentta}
    :tilat #{:normaali :virhe}
    :sallitut-vanhemmat #{:lomake :pino :vaaka :osio :ruudukko :kortti :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :nimeamispoikkeukset #{:disabled?}
    :kuvaus "Label, yksi rekisteröity lapsikenttä sekä valinnainen ohje ja virhe. Kenttäryhmä välittää callbackissa id:n, ARIA-yhteydet ja disabled-tilan. Kenttä omistaa arvon; wrapper ei validoi tai muuta sitä."
    :funktio "harja.ui.perus.lomakkeet.kenttaryhma/kenttaryhma"
    :sanastot {:leveys :leveys}
    :asetukset {:otsikko {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Labelin teksti."}
                :id {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Kentän id, johon label ja ohje yhdistyvät."}
                :leveys {:tyyppi :keyword :pakollinen? false :kuvaus "Kenttäryhmän leveys: :pieni, :keski, :suuri, :sisalto (sisällön mitan mukaan) tai :taysi."}
                :ohje {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Ohjeteksti kentän alla."}
                :virhe {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Virheteksti. Näkyy, kun arvo on annettu."}
                :pakollinen? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Merkitsee labelin pakolliseksi."}
                :disabled? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Estää lapsikentän muokkaamisen."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste. Simulaattori käyttää tätä vakiona elementti-id:nä."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka."}}
    :design-sopimus {:asetukset {:otsikko {} :ohje {} :virhe {} :pakollinen? {} :disabled? {} :leveys {} :data-cy {}}}
    :simulaattori-asetukset {:data-cy {:tyyppi :merkkijono :pakollinen? false :ei-tyhja? true :oletus nil :kuvaus "Valinnainen E2E-tunniste; puuttuessa simulaattori käyttää vakioankkuria."}}
    :simulaattori-slotit {:kentta {:min 1 :max 1}}}
   {:id :lomake
    :nimi "Lomake"
    :ryhma :lomakkeet
    :luonne :shared-rakenne
    :rooli :lomake
    :suositus :uuteen-ui
    :korvaa []
    :slotit #{:kentat :toiminnot :tila}
    :tilat #{:normaali :lataus :virhe :onnistui}
    :sallitut-vanhemmat #{:sivu :pino :vaaka :osio :ruudukko :panel :kortti :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Kokoaa kenttä-, pino-, toiminto- ja tilaviestirakenteet form-elementiksi. Käyttöpaikka omistaa arvot, tallennusehdon ja submit-callbackin; lomake estää selaimen oletuslähetyksen. Vanhan `harja.ui.lomake`-skeeman apurit (`ryhma`, `rivi`, `lomake-spacer`, `::lomake/col-luokka`) ovat skeeman osia, eivätkä rekisterikomponentteja. `col-luokka`n oletusarvot ovat Bootstrapin gridluokkia (esim. `col-xs-12 col-sm-6 col-md-5 col-lg-4`), joten uudessa UI:ssa niitä ei käytetä."
    :funktio "harja.ui.perus.lomakkeet.lomake/lomake"
    :sanastot {:vali :vali}
    :asetukset {:id {:tyyppi :merkkijono :pakollinen? true :ei-tyhja? true :oletus nil :kuvaus "Vakaa lomakkeen id."}
                :otsikko {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Valinnainen lomakkeen otsikko. Lomake yhdistää sen formiin aria-labelledby-suhteella."}
                :submit-fn {:tyyppi :funktio :pakollinen? true :oletus nil :kuvaus "Käyttöpaikan callback natiivin submit-tapahtuman jälkeen."}
                :vali {:tyyppi :keyword :pakollinen? false :kuvaus "Lasten väli: :minimi, :pieni, :keskipieni, :keski, :suuri, :erittain-suuri tai :valtava."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste, oletuksena id."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka juurielementille."}}
    :design-sopimus {:asetukset {:otsikko {:tyyppi :merkkijono} :vali {} :data-cy {}}}
    :simulaattori-asetukset {:data-cy {:tyyppi :merkkijono :pakollinen? false :ei-tyhja? true :oletus nil :kuvaus "Valinnainen E2E-tunniste; puuttuessa simulaattori käyttää vakioankkuria."}}}
   {:id :rivi
    :nimi "Rivi"
    :ryhma :layout
    :luonne :shared-komponentti
    :rooli :asettelu
    :suositus :vanha
    :korvaa []
    :slotit #{:sarake}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:pino :sivu}
    :bootstrap-tila :riippuvainen
    :bootstrap-luokat ["row"]
    :kuvaus "Asettelurivi, jossa sarakkeet jakavat tilan tasan koon mukaan. Sarakkeiden koon ja rivin luokan välittää käyttöpaikka."
    :funktio "harja.ui.yleiset/rivi"
    :asetukset {:koko {:tyyppi :muu :pakollinen? true :oletus nil :kuvaus "Numero tai mäppi {:lg :md :xs}."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Rivin CSS-luokka."}
                :sarakkeet {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Rivin sarakkeet."}}}
   {:id :panel
    :nimi "Panel"
    :ryhma :layout
    :luonne :shared-komponentti
    :rooli :rakenne
    :suositus :vanha
    :legacy-paatos :legacy
    :korvaa []
    :slotit #{:otsikko :sisalto}
    :tilat #{:normaali :tyhja}
    :sallitut-vanhemmat #{:sivu :pino :vaaka :osio :ruudukko}
    :bootstrap-tila :riippuvainen
    :bootstrap-luokat ["panel" "panel-default" "panel-heading" "panel-body"]
    :kuvaus "Vanha panel-wrapper Bootstrapin panel-rakenteella. Uuteen UI:hin käytetään korttia."
    :funktio "harja.ui.bootstrap/panel"
    :asetukset {:otsikko {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Paneelin otsikko. Jos annettu, sisältö on toinen argumentti."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Paneelin CSS-luokka."}
                :sisalto {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Paneelin sisältö."}}}
   {:id :perusgrid
    :nimi "Perusgrid"
    :ryhma :gridit
    :luonne :shared-komponentti
    :rooli :taulukko
    :suositus :kaytossa
    :korvaa []
    :slotit #{}
    :tilat #{:normaali :tyhja :vetolaatikko :ryhmaotsikko :sivutettu :yhteenveto}
    :sallitut-vanhemmat #{:sivu :pino :vaaka :osio :ruudukko :panel :kortti :laatikko}
    :bootstrap-tila :riippuvainen
    :kuvaus "Taulukkonäkymä rivien ja sarakkeiden esittämiseen. Simulaattori tukee rekisteröidyn vetolaatikon, ryhmäotsikon, sivutuksen ja valmiiksi lasketun yhteenvetorivin. Funktioita, vapaata Hiccupia tai yhteenvetolaskentaa ei hyväksytä EDN-sopimuksessa. Paneelin ja napin luokat ovat vielä Bootstrapin panel- ja btn-xs-luokkia."
    :funktio "harja.ui.grid/grid"
    :anatomia {:kuvaus "Otsikkorivi ja datarivit muodostuvat samoista sarakkeista samassa järjestyksessä. Leveys on sarakkeiden suhteellinen osuus, kun kaikilla on numeerinen leveys."
               :sarakeasetukset [:nimi :otsikko :leveys :tyyppi :solu]
               :osat {:otsikkorivi {:kuvaus "Yksi otsikkosolu kutakin saraketta kohti." :tokenit [:savy-neutraali-tausta]}
                      :datarivi {:kuvaus "Yksi solu kutakin saraketta kohti; arvo haetaan riviltä sarakkeen nimellä." :tokenit [:savy-neutraali-teksti]}
                      :solu {:kuvaus "Arvotyypit ovat :string, :numero ja :euro; solutyypit ovat :linkki ja :tila-indikaattori. Oletussisäreuna on pystysuunnassa :vali-pieni ja vaakasuunnassa :vali-keski." :tokenit [:vali-pieni :vali-keski]}}}
    ;; Design-sopimus: datarivit ja sarakkeet. Rivin avaimet, paitsi :id, ovat sarakkeiden :nimi-arvoja.
    ;; Sarakkeella ilman :tyyppi-avainta arvo on merkkijono tai numero. Vetolaatikko jää pois,
    ;; koska sen sisältö tarvitsee erillisen sopimuksen.
    :design-sopimus {:asetukset {:otsikko {} :tyhja {} :data-cy {}
                                 :sivuta {:vaihtoehdot [{:kuvaus {:tyyppi :numero} :kokonaisluku? true :minimi 1}]}
                                 :tunniste {:arvot #{:id}}
                                 :sarakkeet {:alkio {:kuvaus {:tyyppi :map :avaimet {:nimi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Sarakkeen avain riveillä."}
                                                                                     :otsikko {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Sarakkeen otsikko."}
                                                                                     :leveys {:tyyppi :numero :pakollinen? false :oletus nil :kuvaus "Sarakkeen suhteellinen leveys."}
                                                                                     :solu {:tyyppi :keyword :pakollinen? false :oletus nil :arvot #{:linkki :tila-indikaattori} :kuvaus "Simulaattorin rekisteröity solutyyppi."}
                                                                                     :tyyppi {:tyyppi :keyword :pakollinen? false :oletus nil :arvot (set (keys saraketyypit)) :kuvaus "Sarakkeen arvotyyppi. :euro käyttää euromuotoilua, kun kaikille sarakkeille on annettu :leveys; muutoin tuotantogridin tyyppimuotoilu voi puuttua. Omaa formaattia ei voi antaa design-dokumentissa. Puuttuessa arvo on merkkijono tai numero."}}}
                                                     :avaimet {:nimi {:kielletyt-arvot perusgridin-varatut-riviavaimet} :otsikko {} :leveys {} :solu {} :tyyppi {:kuvaus-katalogiin? true}}}}
                                 :rivit {:alkio perusgridin-rivin-sopimus :yksilollinen-avain :id}}}
    :asetukset {:otsikko {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Taulukon otsikko."}
                :tyhja {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Teksti, joka näytetään kun rivejä ei ole."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Taulukon E2E-tunniste."}
                :tunniste {:tyyppi :keyword :pakollinen? false :oletus nil :kuvaus "Taulukon tunniste."}
                :vetolaatikko {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Rivin alle avattava sisältö. :rivin-tiedot piirtää rivin tiedot. {:tyyppi :muokkausgrid :rivit-avain ... :sarakkeet [...]} piirtää rivin nimeämän muokattavan datan. Vaatii :vetolaatikon-tila-sarakkeen."}
                :sivuta {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Rivejä sivulla. Arvon pitää olla positiivinen kokonaisluku. Tuottaa ylä- ja tarvittaessa alareunan sivutuskontrollit."}
                :sarakkeet {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Sarakkeiden määrittelyt." :alkio {:tyyppi :map}}
                :rivit {:tyyppi :vektori :pakollinen? true :oletus nil :alkio {:tyyppi :map} :kuvaus "Datarivit sekä nimetyt erikoisrivit. Ryhmäotsikko annetaan muodossa {:rivityyppi :otsikko :teksti \"Otsikko\"}. Yhteenvetorivi on {:rivityyppi :yhteenveto ...} ja käyttää sarakkeiden nimiä. Tyhjä ja vetolaatikko ovat komponentin tuottamia vakiorivityyppejä."}}
    :simulaattori-asetukset {:suodattimet {:tyyppi :vektori :pakollinen? false :oletus [] :kuvaus "Datavetoiset simulaattorisuodattimet, joiden tila luetaan jaetusta tila-avaimesta."}}}
   {:id :muokkausgrid
    :nimi "Muokkausgrid"
    :ryhma :gridit
    :luonne :shared-komponentti
    :rooli :taulukko
    :suositus :kaytossa
    :korvaa []
    :slotit #{}
    :tilat #{:normaali :tyhja :muokkaus}
    :sallitut-vanhemmat #{:sivu :pino :vaaka :osio :ruudukko :panel :kortti :laatikko}
    :bootstrap-tila :riippuvainen
    :kuvaus "Muokattava taulukko. Rivien muutokset kulkevat käyttöpaikan muutos-callbackin kautta. Paneelin rakenne on vielä Bootstrapin panel-luokkia."
    :funktio "harja.ui.grid/muokkaus-grid"
    :design-sopimus {:asetukset {:otsikko {} :tyhja {} :voi-muokata? {} :voi-lisata? {}
                                 :sarakkeet {:alkio {:avaimet {:nimi {} :otsikko {} :tyyppi {} :leveys {} :muokattava? {}}}}
                                 :rivit {:alkio {:avaimet {:id {}}
                                                 :dynaamiset-avaimet {:sarakkeet "sarakkeet"
                                                                      :tyypit saraketyypit}}}}}
    :asetukset {:otsikko {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Taulukon otsikko."}
                :tyhja {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Teksti, joka näytetään kun rivejä ei ole."}
                :voi-muokata? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, rivejä voi muokata."}
                :voi-lisata? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, rivejä voi lisätä."}
                :voi-kumota? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, muutokset voi kumota."}
                :muutos {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan muutosten yhteydessä."}
                :sarakkeet {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Sarakkeiden määrittelyt."
                            :alkio {:tyyppi :map :avaimet {:nimi {:tyyppi :keyword :pakollinen? true :oletus nil :kuvaus "Sarakkeen avain riveillä."}
                                                           :otsikko {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Sarakkeen otsikko."}
                                                           :tyyppi {:tyyppi :keyword :pakollinen? true :oletus nil :arvot (set (keys saraketyypit)) :kuvaus "Sarakkeen arvotyyppi."}
                                                           :leveys {:tyyppi :numero :pakollinen? false :kuvaus "Sarakkeen suhteellinen leveys."}
                                                           :muokattava? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, sarakkeen arvon voi muokata."}}}}
                :rivit-atomi {:tyyppi :atomi :pakollinen? true :oletus nil :kuvaus "Atomi, jossa rivit ovat."}
                :rivit {:tyyppi :vektori :pakollinen? false :oletus nil :kuvaus "Rivit datana (mappeja :id-avaimella). Vain simulaattorille: renderöijä luo itse atomin."
                        ;; Rivin avaimet, jotka eivät ole :id, ovat sarakkeiden :nimi-arvoja (dynaamiset).
                        :alkio {:tyyppi :map :dynaaminen? true :avaimet {:id {:tyyppi :numero :pakollinen? true :oletus nil :kuvaus "Rivin tunniste."}}}}}
    :simulaattori-asetukset {:rivit {:tyyppi :vektori :pakollinen? true :kuvaus "Simulaattori rakentaa riveistä atomin."}}}
   {:id :tabs
    :nimi "Tabs"
    :ryhma :portatut
    :luonne :shared-komponentti
    :rooli :navigaatio
    :suositus :kaytossa
    :korvaa []
    :slotit #{:otsikot :sisallot}
    :tilat #{:normaali :ei-kayttooikeutta}
    :sallitut-vanhemmat #{:sivu}
    :bootstrap-tila :riippuvainen
    :bootstrap-luokat ["nav" "nav-tabs" "nav-pills" "active"]
    :kuvaus "Aktiivinen välilehtikomponentti, joka käyttää edelleen Bootstrapin nav-, tab- ja active-luokkia."
    :funktio "harja.ui.bootstrap/tabs"
    ;; Design-sopimus: välilehdet datana [{:otsikko :teksti}], sama muoto kuin simulaattorissa.
    :design-sopimus {:asetukset {:classes {}
                                 :valilehdet {:alkio {:avaimet {:otsikko {} :teksti {}}}}}}
    :asetukset {:active {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Aktiivisen välilehden avain."}
                :style {:tyyppi :map :pakollinen? false :oletus nil :kuvaus "Tyylit."}
                :classes {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "CSS-luokat."}
                :on-change {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan välilehden vaihtuessa."}
                :valilehdet {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Välilehdet datana: [{:otsikko ... :teksti ...}]. Simulaattori ja design-sopimus käyttävät tätä muotoa."
                             :alkio {:tyyppi :map :avaimet {:otsikko {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Välilehden otsikko."}
                                                            :teksti {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Välilehden teksti."}}}}}}
   {:id :navbar
    :nimi "Navbar"
    :ryhma :portatut
    :luonne :shared-komponentti
    :rooli :navigaatio
    :suositus :kaytossa
    :korvaa []
    :slotit #{:header :vasen :oikea}
    :tilat #{:normaali :suljettu :avoin}
    :sallitut-vanhemmat #{:sivu}
    :bootstrap-tila :riippuvainen
    :bootstrap-luokat ["navbar" "navbar-default" "navbar-header" "navbar-toggle" "navbar-collapse" "navbar-nav" "navbar-right" "container-fluid" "sr-only" "icon-bar" "collapse" "in" "nav"]
    :kuvaus "Sovelluksen vanha navbar-komponentti Bootstrapin navbar-, nav- ja collapse-rakenteella."
    :funktio "harja.ui.bootstrap/navbar"
    :asetukset {:options {:tyyppi :map :pakollinen? false :oletus nil :kuvaus "Navigaation asetukset."}
                :header {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Navigaation otsikko."}
                :itemit {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Navigaation kohdat."}
                :right {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Kohdat, jotka erotetaan oikeaan reunaan."}}}
   {:id :viesti
    :nimi "Viesti"
    :ryhma :palautteet
    :luonne :shared-komponentti
    :rooli :palaute
    :suositus :kaytossa
    :korvaa ["yleiset/toast-viesti" "viesti/nayta-toast!"]
    :slotit #{:sisalto}
    :tilat #{:normaali}
    :variantit #{:success :info :warning :danger}
    :yhteiset-variantit {:onnistui :success :info :info :varoitus :warning :virhe :danger}
    :sallitut-vanhemmat #{:sivu}
    :bootstrap-tila :riippuvainen
    :bootstrap-luokat ["modal" "modal-backdrop" "in" "flash-viesti" "alert" "alert-"]
    :kuvaus "Aktiivinen flash-viesti, joka renderöi yhä Bootstrapin modal- ja alert-rakenteen."
    :funktio "harja.ui.viesti/nayta!"
    :asetukset {:viesti {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Näytettävä viesti."}
                :luokka {:tyyppi :keyword :pakollinen? false :oletus nil :kuvaus "Viestin tyyppi: :success, :info, :warning tai :danger."}
                :kesto {:tyyppi :numero :pakollinen? false :oletus nil :kuvaus "Kuinka kauan viesti näytetään."}}}
   {:id :sivupalkki
    :nimi "Sivupalkki"
    :ryhma :palautteet
    :luonne :shared-komponentti
    :rooli :overlay
    :suositus :kaytossa
    :korvaa []
    :slotit #{:sisalto}
    :tilat #{:avoin :suljettu}
    :sallitut-vanhemmat #{:pino :sivu}
    :bootstrap-tila :ei-riippuvuutta
    :funktio "harja.ui.sivupalkki/oikea"
    :kuvaus "Oikealle avautuva sivupalkki sisällölle. Avaamisen ja sulkemisen päättää käyttöpaikka. Komponentti siirtää fokuksen sisältöön ja palauttaa sen avautumista edeltäneeseen elementtiin. Ulkoasu tulee luokasta overlay-oikealla."
    :asetukset {:leveys {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Sivupalkin leveys, esim. \"600px\"."}
                :jarjestys {:tyyppi :numero :pakollinen? true :oletus nil :kuvaus "1 on leveä normaali sivupalkki, 2 kapeampi päälle avattava."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Korvaa oletusluokan overlay-oikealla."}
                :sulku-fn {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan, kun taustaa klikataan. Taustan klikkaus sulkee sivupalkin vain, jos tämä on annettu."}
                :sisalto {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Sivupalkin koko sisältö."}}}
   {:id :liitteet
    :simulaattori-asettaa #{:urakka-id :tallennetut-liitteet}
    :nimi "Liitteet"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :syote
    :suositus :kaytossa
    :korvaa []
    :slotit #{:liite}
    :tilat #{:normaali :kuva :linkki}
    :sallitut-vanhemmat #{:pino :sivu}
    :bootstrap-tila :osittain-riippuvainen
    :funktio "harja.ui.liitteet/liitteet-ja-lisays"
    :kuvaus "Tallennettujen liitteiden listaus ja uuden liitteen lisäys urakkaan. Oikeustarkistus tehdään komponentin sisällä. Kuvaliitteet avautuvat modal-ikkunassa, joten komponentti on osittain Bootstrap-riippuvainen. Pelkän liitetiedoston (liitetiedosto) näyttäminen ei vaadi urakka-id:tä."
    :asetukset {:urakka-id {:tyyppi :numero :pakollinen? true :oletus nil :kuvaus "Urakka, johon liite lisätään."}
                :tallennetut-liitteet {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Kantaan tallennetut liitteet."}
                :uusi-liite-teksti {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäysnapin teksti."}
                :uusi-liite-atom {:tyyppi :atomi :pakollinen? false :oletus nil :kuvaus "Atomi, johon uuden liitteen tiedot tallennetaan."}
                :grid? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Optimoi näytön gridiin."}
                :disabled? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Disabloi lisäysnapin."}
                :lisaa-usea-liite? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Sallii usean liitteen lisäämisen."}
                :salli-poistaa-tallennettu-liite? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Sallii kantaan tallennetun liitteen linkityksen poiston."}
                :poista-tallennettu-liite-fn {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan, kun tallennettu liite vahvistetaan poistettavaksi."}}}
   {:id :modal
    :nimi "Modal"
    :ryhma :portatut
    :luonne :shared-komponentti
    :rooli :overlay
    :suositus :kaytossa
    :korvaa []
    :slotit #{:otsikko :sisalto}
    :tilat #{:avoin :suljettu}
    :sallitut-vanhemmat #{:sivu}
    :bootstrap-tila :riippuvainen
    :bootstrap-luokat ["modal" "modal-dialog" "modal-content"]
    :kuvaus "Modaali näytetään sivun päätason modal-kontissa. Avaamisen ehdot ja sulkemisen seuraukset omistaa näkymä."
    :funktio "harja.ui.modal/nayta!"
    :asetukset {:otsikko {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Modaalin otsikko."}
                :sulje {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan modaalin sulkeutuessa."}
                :sulje-fn {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan sulkemispainikkeen tai sulkemisen yhteydessä."}
                :sulje-ruksista-fn {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan, kun modaali suljetaan ruksista."}
                :modaalin-fokus-elementti {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Elementti, joka saa fokuksen modaalin avautuessa."}
                :leveys {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Modaalin leveys."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Modaalin CSS-luokka."}
                :footer {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Modaalin alaosa."}
                :sisalto {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Modaalin sisältö."}}}
   {:id :dropdown-panel
    :nimi "Dropdown-panel"
    :ryhma :portatut
    :luonne :shared-komponentti
    :rooli :rakenne
    :suositus :ei-suositusta
    :legacy-paatos :legacy
    :korvaa []
    :slotit #{:otsikko :sisalto}
    :tilat #{:auki :kiinni}
    :sallitut-vanhemmat #{:sivu}
    :bootstrap-tila :riippuvainen
    :kuvaus "Otsikolla varustettu paneeli, jonka sisältö näkyy vain auki ollessa. Ei käytössä vielä missään näkymässä."
    :funktio "harja.ui.bootstrap/dropdown-panel"
    :asetukset {:open {:tyyppi :atomi :pakollinen? false :oletus nil :kuvaus "Atomi, jossa avoin-tila on."}
                :style {:tyyppi :map :pakollinen? false :oletus nil :kuvaus "Tyylit."}
                :otsikko {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Paneelin otsikko."}
                :sisalto {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Paneelin sisältö, näytetään kun paneeli on auki."}}}
   {:id :varmista-kayttajalta
    :nimi "Varmista käyttäjältä"
    :ryhma :palautteet
    :luonne :shared-komponentti
    :rooli :overlay
    :suositus :kaytossa
    :korvaa []
    :slotit #{:otsikko :sisalto :napit}
    :tilat #{:avoin :suljettu}
    :sallitut-vanhemmat #{:sivu}
    :bootstrap-tila :riippuvainen
    :kuvaus "Modaali, jossa käyttäjältä varmistetaan toiminnon suoritus. Rakentuu modal-komponentin päälle. Toiminto ajetaan vain hyväksynnällä."
    :funktio "harja.ui.varmista-kayttajalta/varmista-kayttajalta"
    :asetukset {:otsikko {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Dialogin otsikko."}
                :sisalto {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Dialogin sisältö."}
                :hyvaksy {:tyyppi :muu :pakollinen? true :oletus nil :kuvaus "Hyväksyntäpainikkeen teksti tai elementti."}
                :toiminto-fn {:tyyppi :funktio :pakollinen? true :oletus nil :kuvaus "Toiminto, joka ajetaan käyttäjän hyväksyessä."}
                :peruuta-txt {:tyyppi :merkkijono :pakollinen? false :oletus "Peruuta" :kuvaus "Peruuta-painikkeen teksti."}
                :napit {:tyyppi :vektori :pakollinen? false :oletus [:hyvaksy :peruuta] :kuvaus "Footerin napit: :hyvaksy, :peruuta, :takaisin, :tallenna, :uusi tai :poista."}
                :modal-luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Modaalin CSS-luokka."}}}
   {:id :ajax-loader
    :nimi "Latausindikaattori"
    :ryhma :palautteet
    :luonne :shared-komponentti
    :rooli :palaute
    :suositus :kaytossa
    :korvaa []
    :slotit #{}
    :tilat #{:lataus}
    :sallitut-vanhemmat #{:pino :sivu}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Latauskuva ja optionaalinen viesti. Näkyy, kun sisältö on hakuvaiheessa."
    :funktio "harja.ui.yleiset/ajax-loader"
    :design-sopimus {:asetukset {:viesti {} :sama-rivi? {}}}
    :asetukset {:viesti {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Latausviesti."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "CSS-luokka."}
                :sama-rivi? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, indikaattori on samalla rivillä."}}}
   {:id :vihje
    :nimi "Pikkuvihje"
    :ryhma :palautteet
    :luonne :shared-komponentti
    :rooli :palaute
    :suositus :kaytossa
    :korvaa []
    :slotit #{}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:pino :sivu :osio :kortti :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Kevyt ohjeteksti kuvakkeella. Käytetään kenttien ja otsikoiden yhteydessä."
    :funktio "harja.ui.yleiset/vihje"
    :design-sopimus {:asetukset {:teksti {}}}
    :asetukset {:teksti {:tyyppi :merkkijono :pakollinen? true :oletus nil :kuvaus "Vihjeen teksti."}
                :luokka {:tyyppi :keyword :pakollinen? false :oletus nil :kuvaus "Vihjeen tyyppi."}
                :ikonin-koko {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Ikonin koko."}}}
   {:id :tooltip
    :simulaattori-asettaa #{:komponentti}
    :nimi "Tooltip"
    :ryhma :palautteet
    :luonne :shared-komponentti
    :rooli :overlay
    :suositus :uuteen-ui
    :korvaa []
    :slotit #{:komponentti}
    :tilat #{:normaali :tooltip-disabloitu}
    :sallitut-vanhemmat #{:pino :sivu}
    :bootstrap-tila :riippuvainen
    :bootstrap-luokat ["tooltip" "tooltip-inner" "tooltip-arrow"]
    :kuvaus "Kietoo olemassa olevan komponentin ja näyttää sisällön hoverilla tai fokuksella. Eroaa vihjeestä, joka näkyy aina. Sijainti lasketaan komponentin mukaan, paitsi piilotetuissa elementeissä, joissa käytetään wrapperin-kokoa."
    :funktio "harja.ui.yleiset/tooltip"
    :design-sopimus {:asetukset {:sisalto {:tyyppi :merkkijono} :suunta {} :leveys {} :tooltip-disabloitu? {}}}
    :asetukset {:komponentti {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Komponentti, jolle tooltip asetetaan."}
                :sisalto {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Tooltipin teksti tai hiccup-html."}
                :suunta {:tyyppi :keyword :arvot #{:vasen :oikea :ylos :alas} :pakollinen? false :oletus nil :kuvaus ":vasen, :oikea, :ylos tai :alas."}
                :leveys {:tyyppi :keyword :arvot #{:levea :ohut} :pakollinen? false :oletus nil :kuvaus ":levea tai :ohut."}
                :wrapper-luokka {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Lisäluokka tai luokkavektori wrapperille."}
                :wrapperin-koko {:tyyppi :map :pakollinen? false :oletus nil :kuvaus "Wrapperin koko {:leveys :korkeus}, kun automaattinen mittaus ei onnistu."}
                :tooltip-disabloitu? {:tyyppi :boolean :pakollinen? false :oletus nil :kuvaus "Jos true, palautetaan vain komponentti ilman tooltipia."}}}
   {:id :toast-viesti
    :nimi "Toast-viesti"
    :ryhma :palautteet
    :luonne :shared-komponentti
    :rooli :palaute
    :suositus :kaytossa
    :korvaa []
    :slotit #{:teksti}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:pino :sivu}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Pieni inline-ilmoitus ikonilla. Luokka \"varoitus\" vaihtaa ikonin ja värin. Eroaa flash-viestistä (viesti), joka näytetään ruudun reunassa."
    :funktio "harja.ui.yleiset/toast-viesti"
    :asetukset {:teksti {:tyyppi :muu :pakollinen? true :oletus nil :kuvaus "Viestin teksti merkkijonona tai hiccup-komponenttina."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "\"varoitus\" tai tyhjä (neutraali/onnistunut)."}}}
   {:id :leijuke
    :nimi "Leijuke"
    :ryhma :palautteet
    :luonne :shared-komponentti
    :rooli :overlay
    :suositus :kaytossa
    :korvaa []
    :slotit #{:otsikko :sisalto :toiminnot}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:pino :sivu}
    :bootstrap-tila :riippuvainen
    :bootstrap-luokat ["pull-left" "pull-right"]
    :kuvaus "Sisällön päälle absoluuttisesti sijoitettava paneeli. Avautuu ylös tai alas tilan mukaan. Sulkeutuu ruksilla tai ESC-näppäimellä. Toimintonapit ovat napit-komponentin nappeja. Vihjeleijukkeet rakentuvat tämän päälle, mutta niitä ei ole rekisteröity erikseen."
    :funktio "harja.ui.leijuke/leijuke"
    :asetukset {:sulje! {:tyyppi :funktio :pakollinen? true :oletus nil :kuvaus "Kutsutaan ruksin tai ESC-näppäimen painamisesta."}
                :otsikko {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Leijukkeen otsikko (merkkijono tai hiccup)."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka leijukkeelle."}
                :tallenna-fn {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Näyttää Tallenna-napin."}
                :peruuta-fn {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Näyttää Peruuta-napin."}
                :tyhjenna-fn {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Näyttää Tyhjennä-napin."}
                :sulje-fn {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Näyttää Sulje-napin."}}}
   {:id :tietoja
    :nimi "Tietonäkymä"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :rakenne
    :suositus :vanha
    :legacy-paatos :legacy
    :korvaa []
    :slotit #{:otsikot-ja-arvot}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :pino :vaaka :osio :ruudukko :panel :kortti :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Geneerinen otsikko-arvo-rivinäkymä. Rivit, joiden arvo on tyhjä, jätetään pois."
    :funktio "harja.ui.yleiset/tietoja"
    :asetukset {:class {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka juurielementille (div.tietoja)."}
                :tietokentan-leveys {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Tietokentän minimileveys, esim. \"150px\"."}
                :kavenna? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Jättää tyhjää tilaa tietorivien väliin."}
                :jata-kaventamatta {:tyyppi :muu :pakollinen? false :oletus #{} :kuvaus "Otsikot, joita ei kavenneta."}
                :otsikot-omalla-rivilla? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Otsikot ovat blockeja omilla riveillään."}
                :otsikot-samalla-rivilla {:tyyppi :muu :pakollinen? false :oletus #{} :kuvaus "Otsikot, jotka ovat samalla rivillä."}
                :tyhja-rivi-otsikon-jalkeen {:tyyppi :muu :pakollinen? false :oletus #{} :kuvaus "Otsikot, joiden jälkeen tulee tyhjä rivi."}
                :piirra-viivat? {:tyyppi :boolean :pakollinen? false :oletus true :kuvaus "Piirtää viivat otsikoiden ja arvojen alle."}
                :tietorivi-luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka jokaiselle tietoriville."}
                :rivit {:tyyppi :vektori :pakollinen? false :oletus nil :kuvaus "Rivit datana: vektori [otsikko arvo] -pareja. Vain simulaattorille."}}}
   {:id :tietolista
    :nimi "Tietolista"
    :ryhma :sisalto
    :luonne :shared-komponentti
    :rooli :sisalto
    :suositus :uuteen-ui
    :korvaa ["yleiset/tietoja" "yleiset/kaksi-palstaa-otsikkoja-ja-arvoja"]
    :slotit #{}
    :tilat #{:normaali :tyhja}
    :sallitut-vanhemmat #{:sivu :sailio :pino :vaaka :osio :ruudukko :kortti :panel :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Responsiivinen semanttinen otsikko-arvo-lista. Pitkät arvot rivityvät, nil-arvot jätetään pois ja otsikkoleveys valitaan nimetyllä tokenilla."
    :funktio "harja.ui.perus.sisalto.tietolista/tietolista"
    :sanastot {:otsikkoleveys :tietolista-otsikkoleveys :arvojen-tasaus :tekstintasaus}
    ;; EDN:ssä otsikko ja arvo annetaan tekstinä, jotta niihin ei voi syöttää Hiccupia
    :design-sopimus {:asetukset {:rivit {:alkio {:avaimet {:otsikko {:tyyppi :merkkijono}
                                                           :arvo {:tyyppi :merkkijono :nullable? true}
                                                           :sisennys {}
                                                           :korostettu? {}}}}
                                 :otsikkoleveys {}
                                 :arvojen-tasaus {}
                                 :tiivis? {}
                                 :viivat? {}
                                 :data-cy {}}}
    :asetukset {:rivit {:tyyppi :vektori :pakollinen? true :oletus nil :kuvaus "Rivit karttoina [{:otsikko ... :arvo ...}]. Rivikohtaiset valinnaiset asetukset: :sisennys (:vali-sanasto; ei asetusta = ei sisennystä) ja :korostettu?. Arvo voi olla merkkijono tai Hiccup."
                        :alkio {:tyyppi :map
                                :avaimet {:otsikko {:tyyppi :hiccup :pakollinen? true :kuvaus "Rivin otsikko."}
                                          :arvo {:tyyppi :muu :pakollinen? true :kuvaus "Rivin arvo. nil-arvoinen rivi jätetään pois."}
                                          :sisennys {:tyyppi :keyword :sanasto :vali :pakollinen? false :kuvaus "Rivin sisennys."}
                                          :korostettu? {:tyyppi :boolean :pakollinen? false :kuvaus "Korostaa rivin."}}}}
                :otsikkoleveys {:tyyppi :keyword :pakollinen? false :kuvaus "Otsikkopalstan leveys: :pieni, :keski tai :suuri."}
                :arvojen-tasaus {:tyyppi :keyword :pakollinen? false :kuvaus "Arvopalstan tekstin tasaus: :alku, :keskelle tai :loppu. Kapealla näytöllä tasaus palaa alkuun."}
                :tiivis? {:tyyppi :boolean :pakollinen? false :oletus false :kuvaus "Käyttää pienempää pystysuuntaista sisäreunaa."}
                :viivat? {:tyyppi :boolean :pakollinen? false :oletus true :kuvaus "Piirtää rivien erottimet."}
                :data-cy {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "E2E-testien tunniste."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka juurielementille."}}}
   {:id :kaksi-palstaa-otsikkoja-ja-arvoja
    :nimi "Kaksipalstainen tietonäkymä"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :rakenne
    :suositus :vanha
    :korvaa []
    :slotit #{:otsikot-ja-arvot}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :pino :panel :kortti :laatikko}
    :bootstrap-tila :riippuvainen
    :bootstrap-luokat ["container" "row" "col-md-4" "col-md-8"]
    :kuvaus "Vanha kaksipalstainen otsikko-arvo-rivinäkymä Bootstrapin grid-luokilla. Käytössä vain käyttäjän tietojen näkymässä (haku). Uuteen käyttöön tulee :tietoja."
    :funktio "harja.ui.yleiset/kaksi-palstaa-otsikkoja-ja-arvoja"
    :asetukset {:class {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Lisäluokka juurielementille (div.tietoja.container)."}
                :rivit {:tyyppi :vektori :pakollinen? false :oletus nil :kuvaus "Rivit datana: vektori [otsikko arvo] -pareja. Vain simulaattorille."}}}
   {:id :taulukkotietonakyma
    :nimi "Taulukkotietonäkymä"
    :ryhma :lomakkeet
    :luonne :shared-komponentti
    :rooli :taulukko
    :suositus :vanha
    :legacy-paatos :legacy
    :korvaa []
    :slotit #{:otsikot-ja-arvot}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:sivu :pino :vaaka :osio :ruudukko :panel :kortti :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Otsikko-arvo-rivit taulukkona. Rivit, joiden arvo on tyhjä, jätetään pois."
    :funktio "harja.ui.yleiset/taulukkotietonakyma"
    :asetukset {:style {:tyyppi :map :pakollinen? false :oletus nil :kuvaus "Juurielementin tyylit (div.taulukko-tietonakyma)."}
                :table-style {:tyyppi :map :pakollinen? false :oletus nil :kuvaus "Taulukon tyylit (table)."}
                :rivit {:tyyppi :vektori :pakollinen? false :oletus nil :kuvaus "Rivit datana: vektori [otsikko arvo] -pareja. Vain simulaattorille."}}}
   {:id :tila-indikaattori
    :nimi "Tila-indikaattori"
    :ryhma :palautteet
    :luonne :shared-komponentti
    :rooli :palaute
    :suositus :kaytossa
    :korvaa []
    :slotit #{:teksti}
    :tilat #{:normaali}
    :sallitut-vanhemmat #{:pino :sivu :perusgrid :muokkausgrid}
    :bootstrap-tila :osittain-riippuvainen
    :bootstrap-luokat ["caption"]
    :funktio "harja.ui.yleiset/tila-indikaattori"
    :kuvaus "Pallo ja teksti tilan näyttämiseen. Tila on käyttöpaikan antama merkkijono. Ilman class-skeemaa tunnistetaan tilat tilattu, ehdotettu, valmis, ei-tehda, hylatty ja kesken. Muut tilat saavat tyylin tila-ehdotettu."
    :design-sopimus {:asetukset {:tila {:tyyppi :merkkijono}}}
    :asetukset {:tila {:tyyppi :muu :pakollinen? true :oletus nil :kuvaus "Näytettävä tila merkkijonona."}
                :fmt-fn {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Muotoilee tilan tekstiksi. Oletuksena tila sellaisenaan."}
                :class-skeema {:tyyppi :map :pakollinen? false :oletus nil :kuvaus "Tilan ja CSS-luokan vastaavuudet."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Tekstiosan CSS-luokka."}
                :wrapper-luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Ulkoisen div-elementin CSS-luokka."}}}
   {:id :info-laatikko
    :nimi "Info-laatikko"
    :ryhma :palautteet
    :luonne :shared-komponentti
    :rooli :palaute
    :suositus :kaytossa
    :korvaa []
    :slotit #{:ensisijainen :toissijainen}
    :tilat #{:normaali}
    :variantit #{:varoitus :onnistunut :neutraali :vahva-ilmoitus :huolto}
    ;; Legacy `:varoitus` on punainen ja tarkoittaa käytössä virhettä; keltainen varoitus on `:vahva-ilmoitus`.
    :yhteiset-variantit {:onnistui :onnistunut :info :neutraali :varoitus :vahva-ilmoitus :virhe :varoitus}
    :sallitut-vanhemmat #{:sivu :pino :vaaka :osio :ruudukko :panel :kortti :laatikko}
    :bootstrap-tila :ei-riippuvuutta
    :kuvaus "Tyypitelty ilmoitus ensisijaisella ja toissijaisella viestillä. Sulkeminen on valinnainen."
    :funktio "harja.ui.yleiset/info-laatikko"
    :sanastot {:ikoni :ikoni}
    :design-sopimus {:asetukset {:tyyppi {} :ensisijainen-viesti {:tyyppi :merkkijono}
                                 :toissijainen-viesti {:tyyppi :merkkijono} :ikoni {}}}
    :asetukset {:tyyppi {:tyyppi :keyword :arvot #{:varoitus :onnistunut :neutraali :vahva-ilmoitus :huolto} :pakollinen? true :oletus nil :kuvaus "Laatikon tyyppi."}
                :ensisijainen-viesti {:tyyppi :hiccup :pakollinen? true :oletus nil :kuvaus "Pääviesti."}
                :toissijainen-viesti {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Toissijainen viesti."}
                :ikoni {:tyyppi :hiccup :pakollinen? false :oletus nil :kuvaus "Info-laatikon ikonikomponentti."}
                :leveys {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Laatikon leveys."}
                :luokka {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "CSS-luokka."}
                :sulje-fn {:tyyppi :funktio :pakollinen? false :oletus nil :kuvaus "Kutsutaan laatikon sulkemisen yhteydessä."}
                :sulje-nappi-id {:tyyppi :merkkijono :pakollinen? false :oletus nil :kuvaus "Sulkemisnapin id."}
                :reunan-voimakkuus {:tyyppi :muu :pakollinen? false :oletus nil :kuvaus "Reunan voimakkuus."}}
    :simulaattori-asetukset {:ikoni {:tyyppi :keyword :arvot simulaattori-ikonit :pakollinen? false :oletus nil :kuvaus "Nimetty simulaattori-infoikoni."}}}])

(def ^:private legacy-sanastot
  "Sanastot, joiden oletusta ei johdeta: :nappivariantti säilyttää rekisterin nil-oletuksen (D6)."
  #{:nappivariantti})

(defn- taydenna-sanastoista
  "Täydentää :sanastot-viitatut asetukset sanaston :arvot- ja :oletus-arvoilla."
  [komponentti]
  (reduce-kv
    (fn [komponentti asetus sanasto-id]
      (let [maaritys (get sanasto/sanastot sanasto-id)
            johdettu (select-keys maaritys (if (legacy-sanastot sanasto-id)
                                             [:arvot]
                                             [:arvot :oletus]))]
        (update-in komponentti [:asetukset asetus] merge johdettu)))
    komponentti
    (:sanastot komponentti)))

(def komponentit
  (mapv taydenna-sanastoista komponentit-maaritys))

(def ^:private komponentit-idlla (into {} (map (juxt :id identity)) komponentit))

(defn ankkuri
  "Komponentin vakaa juuriankkuri (data-cy). Johdetaan id:stä, ei tallenneta erikseen."
  [{:keys [id]}]
  (str ankkuri-etuliite (name id)))

(defn api-teksti
  "Muodostaa komponentin :asetukset-kartasta ihmisluettavan API-kuvauksen.
  Pakolliset asetukset merkitään sulkeissa."
  [{:keys [funktio asetukset]}]
  (str funktio ": {"
    (str/join ", "
      (for [[avain {:keys [tyyppi pakollinen?]}] (sort-by key asetukset)]
        (str avain " " tyyppi (when pakollinen? " (pakollinen)"))))
    "}"))

(defn hae
  "Komponentti id:llä tai nil."
  ([id] (get komponentit-idlla id))
  ([komponentit id]
   (first (filter #(= id (:id %)) komponentit))))

(defn sallitut-lapset
  "Johdetaan kanonisesta :sallitut-vanhemmat -tiedosta käänteinen vanhempi -> lapset -näkymä."
  ([] (sallitut-lapset komponentit))
  ([komponentit]
   (reduce (fn [tulos {:keys [id sallitut-vanhemmat]}]
             (reduce #(update %1 %2 (fnil conj #{}) id) tulos sallitut-vanhemmat))
     {}
     komponentit)))

(defn simulaattori-asetukset
  "Simulaattorin sallimat asetukset. Simulaattorikohtainen muoto korvaa saman avaimen tuotantoasetuksen."
  [{:keys [asetukset simulaattori-asetukset]}]
  ;; Jos valinnainen vector annetaan, sen sisältö tarkistetaan normaalisti
  ;; Jos asetuksen tyyppi muuttuu, käytetään vain uuden tyypin sääntöjä
  (merge-with (fn [tuotanto simulaattori]
                (if (= (:tyyppi tuotanto) (:tyyppi simulaattori))
                  (merge tuotanto simulaattori)
                  simulaattori))
    (or asetukset {}) (or simulaattori-asetukset {})))

(defn ryhmittele
  "Palauttaa vain ne ryhmät, joissa on komponentteja: [{:id :nimi :komponentit [...]}]."
  ([] (ryhmittele ryhmat komponentit))
  ([ryhmat komponentit]
   (into []
     (keep (fn [{:keys [id] :as ryhma}]
             (when-let [ryhman-komponentit (seq (filter #(= id (:ryhma %)) komponentit))]
               (assoc ryhma :komponentit (vec ryhman-komponentit)))))
     ryhmat)))

(def suositukset
  "Komponentin käyttötila: uusi oletus, tuettu nykykäyttö, vanha vaihtoehto tai avoin päätös."
  #{:uuteen-ui :kaytossa :vanha :ei-suositusta})

(def suositus-tekstit
  "Komponentin käyttötilan ihmisluettava nimi tarkastelusivulle."
  {:uuteen-ui "Suositeltu uuteen UI:hin"
   :kaytossa "Tuettu käytössä oleva komponentti"
   :vanha "Vanha komponentti"
   :ei-suositusta "Ei suositusta – käyttötapaus tai korvaaja puuttuu"})

(defn suositus-teksti
  "Palauttaa komponentin käyttötilan ihmisluettavan nimen."
  [{:keys [suositus]}]
  (get suositus-tekstit suositus (str suositus)))

(def legacy-paatokset
  "Komponentin elinkaaren päätös. Puuttuva eksplisiittinen päätös johdetaan suosituksesta."
  {:aktiivinen {:teksti "Aktiivinen"
                :lyhyt-teksti "Aktiivinen"}
   :legacy {:teksti "Legacy — uusi käyttö kielletty"
            :lyhyt-teksti "Legacy"}
   :paatamatta {:teksti "Legacy-päätös puuttuu"
                :lyhyt-teksti "Päätös puuttuu"}})

(defn legacy-paatos
  "Palauttaa komponentin elinkaaripäätöksen.

  Eksplisiittinen `:legacy-paatos` ohittaa johdetun arvon. `:uuteen-ui` ja `:kaytossa`
  ovat aktiivisia, `:vanha` on legacy ja `:ei-suositusta` ilman päivitystä jää avoimeksi."
  [{:keys [legacy-paatos suositus]}]
  (or legacy-paatos
    (case suositus
      :uuteen-ui :aktiivinen
      :kaytossa :aktiivinen
      :vanha :legacy
      :paatamatta)))

(def uusien-merkintojen-kielletyt-avaimet
  "Vanhoja asetusavaimia, joita uusi merkintä ei käytä. Vanhat merkinnät saavat käyttää niitä."
  #{:class :classes :disabled? :disabloi :valitse-fn :valinta-fn})

(def palaute-variantit
  "Palautekomponenttien yhteinen varianttisanasto. Palautekomponentti, jolla on `:variantit`,
  kertoo `:yhteiset-variantit`-kartassa, minkä oman arvonsa se käyttää kustakin yhteisestä variantista.
  Kartta voi olla osittainen, kun komponentilla ei ole vastinetta kaikille variantille."
  #{:onnistui :info :varoitus :virhe})

(defn- uusien-merkintojen-nimeamisvirheet
  "Uudessa merkinnässä asetusnimien on noudatettava yhtenäistä nimeämistä.
  `:nimeamispoikkeukset` listaa jo käytössä olevat asetukset, joiden nimeä ei voi muuttaa."
  [{:keys [id suositus asetukset nimeamispoikkeukset]}]
  (when (= :uuteen-ui suositus)
    (concat
      (for [avain (keys asetukset)
            :when (and (uusien-merkintojen-kielletyt-avaimet avain)
                    (not (contains? nimeamispoikkeukset avain)))]
        (str id ": kielletty asetusnimi " avain))
      (for [[avain {:keys [tyyppi]}] asetukset
            :let [nimi (name avain)]
            virhe [(when (and (str/ends-with? nimi "-fn") (not= :funktio tyyppi))
                     (str id ": " avain " on -fn-asetus, tyypin pitää olla :funktio"))
                   (when (and (str/ends-with? nimi "?") (not= :boolean tyyppi))
                     (str id ": " avain " on ?-asetus, tyypin pitää olla :boolean"))]
            :when virhe]
        virhe))))

(defn- nimeamispoikkeusten-virheet
  "Poikkeus on sallittu vain asetukselle, joka on komponentilla ja jonka nimi on kielletty."
  [{:keys [id asetukset nimeamispoikkeukset]}]
  (when (some? nimeamispoikkeukset)
    (if (set? nimeamispoikkeukset)
      (for [avain nimeamispoikkeukset
            :when (not (and (contains? asetukset avain)
                         (uusien-merkintojen-kielletyt-avaimet avain)))]
        (str id ": turha nimeämispoikkeus " avain))
      [(str id ": nimeamispoikkeukset on oltava joukko")])))

(defn- yhteisten-varianttien-virheet
  "Palautekomponentin `:variantit` vaativat `:yhteiset-variantit`-kartan, jonka avaimet kuuluvat
  yhteiseen sanastoon."
  [{:keys [id rooli variantit yhteiset-variantit]}]
  (let [vieraat (remove palaute-variantit (keys yhteiset-variantit))]
    (concat
      (when (and (= :palaute rooli) (seq variantit) (not (seq yhteiset-variantit)))
        [(str id ": palautekomponentin variantit vaativat yhteiset-variantit-kartan")])
      (when (and (some? yhteiset-variantit) (not (map? yhteiset-variantit)))
        [(str id ": yhteiset-variantit on oltava kartta")])
      (when (and (map? yhteiset-variantit) (seq vieraat))
        [(str id ": tuntemattomat yhteiset variantit " (vec vieraat))]))))

(defn- sanastoviitteisten-kuvausten-virheet
  "Sanastoa luettelevassa asetuskuvauksessa pitää olla kaikki sanaston arvot."
  [{:keys [id sanastot asetukset]}]
  (for [[asetus sanasto-id] sanastot
        :let [kuvaus (get-in asetukset [asetus :kuvaus])
              arvot (get-in sanasto/sanastot [sanasto-id :arvot])
              mainitut-arvot (if (string? kuvaus)
                               (filter #(str/includes? kuvaus (str %)) arvot)
                               [])]
        :when (and (seq mainitut-arvot)
                (not= (set mainitut-arvot) arvot))]
    (str id " :" asetus " -kuvauksessa on vain osa sanaston " sanasto-id " arvoista")))

(defn- asetusten-sopimusvirheet
  "Sopimusavainten (`:pakollinen-kun`, `:ei-tyhja?`, `:avaimet`, `:alkio`, `:sanasto`) eheys.
  `polku` on virheviestin etuliite."
  [polku asetukset]
  (mapcat
    (fn [[avain {:keys [tyyppi pakollinen-kun ei-tyhja? avaimet alkio] sanasto-id :sanasto :as kuvaus}]]
      (let [nimi (str polku avain)]
        (concat
          (when (and (some? pakollinen-kun) (not (contains? asetukset pakollinen-kun)))
            [(str nimi ": pakollinen-kun viittaa tuntemattomaan asetukseen " pakollinen-kun)])
          (when (and ei-tyhja? (not= :merkkijono tyyppi))
            [(str nimi ": ei-tyhja? sopii vain merkkijonolle")])
          (when (and (some? sanasto-id) (not (contains? sanasto/sanastot sanasto-id)))
            [(str nimi ": tuntematon sanasto " sanasto-id)])
          (when (and (some? avaimet) (not= :map tyyppi))
            [(str nimi ": avaimet sopii vain map-tyypille")])
          (when (and (some? alkio) (not= :vektori tyyppi))
            [(str nimi ": alkio sopii vain vektoritypille")])
          (when (map? avaimet)
            (asetusten-sopimusvirheet (str nimi ".") avaimet))
          (when (map? alkio)
            (asetusten-sopimusvirheet (str nimi "[].") {:alkio alkio})))))
    asetukset))

(defn- design-vaihtoehto-sallittu? [kuvaus rajaus]
  (let [tyyppi (:tyyppi kuvaus)]
    (cond
      (contains? #{:merkkijono :numero :boolean :keyword} tyyppi) true
      (= :hiccup tyyppi) (= :merkkijono (:tyyppi rajaus))
      (contains? #{:muu :yksi-naista} tyyppi) (or (and (= :muu tyyppi) (= :merkkijono (:tyyppi rajaus)))
                        (and (seq (:vaihtoehdot rajaus))
                          (every? #(design-vaihtoehto-sallittu? (:kuvaus %) %) (:vaihtoehdot rajaus))))
      (= :vektori tyyppi) (when-let [alkio (:alkio rajaus)]
                            (design-vaihtoehto-sallittu? (or (:kuvaus alkio) (:alkio kuvaus)) alkio))
      (= :map tyyppi) (and (contains? rajaus :avaimet)
                        (every? (fn [[avain kentta]]
                                  (design-vaihtoehto-sallittu?
                                    (or (get-in kuvaus [:avaimet avain]) (:kuvaus kentta)) kentta))
                          (:avaimet rajaus)))
      :else false)))

(defn design-sopimuksen-asetus-sallittu?
  "Sallii datana esitettävät asetukset sekä Hiccupin turvallisesti rajattuna merkkijonoksi tai sanastoksi."
  [{:keys [tyyppi arvot] :as kuvaus} sanasto-id kentan-design]
  (boolean (or (contains? #{:merkkijono :boolean :numero} tyyppi)
             (and (= :keyword tyyppi) (or (some? sanasto-id) (seq arvot) (seq (:arvot kentan-design))))
             (and (= :hiccup tyyppi)
               (or (some? sanasto-id) (= :merkkijono (:tyyppi kentan-design))))
             (and (contains? #{:muu :yksi-naista} tyyppi)
               (or (and (= :muu tyyppi) (= :merkkijono (:tyyppi kentan-design)))
                 (and (seq (:vaihtoehdot kentan-design))
                   (every? #(design-vaihtoehto-sallittu? (:kuvaus %) %) (:vaihtoehdot kentan-design)))))
             (and (contains? #{:vektori :map} tyyppi)
               (design-vaihtoehto-sallittu? {:tyyppi tyyppi :alkio (:alkio kuvaus) :avaimet (:avaimet kuvaus)} kentan-design)))))

(defn- design-sopimuksen-saavutettavat
  "Viedyt komponentit, jotka ovat saavutettavissa juuresta (:sivu) sallittujen vanhempien ketjua pitkin.
  Lapsella ei tarvitse olla :sivua vanhempanaan; riittää, että jokin sen vanhemmista on saavutettava."
  [komponentit]
  (let [viedyt (filter :design-sopimus komponentit)]
    (loop [saavutettu #{:sivu}]
      (let [uudet (set (for [{:keys [id sallitut-vanhemmat]} viedyt
                             :when (and (not (contains? saavutettu id))
                                     (some saavutettu sallitut-vanhemmat))]
                         id))]
        (if (empty? uudet)
          saavutettu
          (recur (into saavutettu uudet)))))))

(defn- design-sopimuksen-virheet
  "Viedyn komponentin :design-sopimus-merkinnän eheys (R5)."
  [komponentit]
  (let [saavutettavat (design-sopimuksen-saavutettavat komponentit)]
    (for [{:keys [id sanastot sallitut-vanhemmat design-sopimus] :as komponentti} komponentit
          :when design-sopimus
          :let [asetukset (simulaattori-asetukset komponentti)]
          virhe (concat
                  (for [[avain {:keys [arvot] :as kentan-design}] (:asetukset design-sopimus)
                        :let [sanasto-id (get sanastot avain)
                              maaritys (when (or (not (:simulaattori-asetus? kentan-design))
                                               (contains? (:simulaattori-asetukset komponentti) avain))
                                         (get asetukset avain))]
                        virhe [(when-not maaritys
                                 (str id ": design-sopimuksen asetus " avain " puuttuu asetuksista"))
                               (when (and maaritys
                                       (not (or (and (= :tila-avain avain)
                                                  (:simulaattori-asetus? kentan-design)
                                                  (= :keyword (:tyyppi maaritys)))
                                              (design-sopimuksen-asetus-sallittu? maaritys sanasto-id kentan-design))))
                                 (str id ": design-sopimus ei tue asetusta " avain))
                               (when (and arvot sanasto-id
                                       (not (every? (get-in sanasto/sanastot [sanasto-id :arvot]) arvot)))
                                 (str id ": design-sopimuksen rajatut arvot eivät ole sanaston osajoukko: " avain))
                               (when (and (some? arvot) (not (set? arvot)))
                                 (str id ": design-sopimuksen :arvot pitää olla joukko: " avain))
                               (when (and (= :keyword (:tyyppi maaritys)) (set? arvot)
                                       (or (not-every? keyword? arvot)
                                         (and (:arvot maaritys) (not-every? (:arvot maaritys) arvot))))
                                 (str id ": design-sopimuksen arvot eivät vastaa asetuksen avainsanoja: " avain))]
                        :when virhe]
                    virhe)
                  (when-not (contains? saavutettavat id)
                    [(str id ": viety komponentti ei ole saavutettavissa juuresta :sivu sallittujen vanhempien kautta")]))]
      virhe)))

(defn virheet
  "Palauttaa rekisterin eheysongelmat tekstinä. Tyhjä lista tarkoittaa, että rekisteri on kunnossa."
  ([] (virheet ryhmat komponentit))
  ([ryhmat komponentit]
   (let [ryhma-idt (set (map :id ryhmat))
         vanhempi-idt (into #{:sivu} (map :id) komponentit)
         tuplat (fn [avain]
                  (->> komponentit (map avain) frequencies
                    (keep (fn [[arvo maara]] (when (> maara 1) arvo)))))
         joukko? (fn [arvo] (and (set? arvo) (seq arvo)))]
     (vec
       (concat
         (for [arvo (tuplat :id)] (str "Tuplaid: " arvo))
         (for [{:keys [id ryhma luonne bootstrap-tila bootstrap-luokat nimi kuvaus funktio asetukset rooli slotit tilat
                       sallitut-vanhemmat variantit suositus korvaa simulaattori-asetukset simulaattori-slotit
                       legacy-paatos] :as komponentti} komponentit
               virhe [(when-not (contains? suositukset suositus)
                        (str id ": tuntematon tai puuttuva suositus " suositus))
                      (when (and (some? legacy-paatos)
                              (not (contains? #{:aktiivinen :legacy} legacy-paatos)))
                        (str id ": tuntematon legacy-paatos " legacy-paatos))
                      (when-not (and (vector? korvaa) (every? string? korvaa))
                        (str id ": korvaa on oltava tekstivektori"))
                      (when-not (contains? ryhma-idt ryhma) (str id ": tuntematon ryhmä " ryhma))
                      (when-not (contains? luonteet luonne) (str id ": tuntematon luonne " luonne))
                      (when-not (contains? bootstrap-tilat bootstrap-tila)
                        (str id ": tuntematon bootstrap-tila " bootstrap-tila))
                      (when-not (or (nil? bootstrap-luokat) (and (vector? bootstrap-luokat) (every? string? bootstrap-luokat)))
                        (str id ": bootstrap-luokat on oltava tekstivektori"))
                      (when (and (= :ei-riippuvuutta bootstrap-tila) (seq bootstrap-luokat))
                        (str id ": ei-riippuvuutta-komponentilla ei voi olla bootstrap-luokat"))
                      (when-not (every? seq [nimi kuvaus funktio]) (str id ": nimi, kuvaus tai funktio puuttuu"))
                      ;; Komponentti ilman parametreja (esim. murupolku) kuvataan tyhjällä kartalla.
                      (when-not (map? asetukset) (str id ": asetukset puuttuvat"))
                      (when-let [virheelliset (seq (remove (comp asetustyypit :tyyppi val) asetukset))]
                        (str id ": tuntemattomat asetustyypit " (mapv (comp :tyyppi val) virheelliset)))
                      (when-let [avaimet (:simulaattori-asettaa komponentti)]
                        (when-not (and (set? avaimet) (every? #(contains? asetukset %) avaimet))
                          (str id ": simulaattori-asettaa saa sisältää vain tuotantoasetusten avaimia")))
                      (when (and (some? simulaattori-asetukset) (not (map? simulaattori-asetukset)))
                        (str id ": simulaattori-asetukset on oltava kartta"))
                      (when (and (map? simulaattori-asetukset)
                              (not (every? asetustyypit (map (comp :tyyppi val) simulaattori-asetukset))))
                        (str id ": simulaattori-asetuksella on tuntematon tyyppi"))
                      (when (and (some? simulaattori-slotit)
                              (not (every? slotit (keys simulaattori-slotit))))
                        (str id ": tuntematon simulaattori-slotti " (vec (remove slotit (keys simulaattori-slotit)))))
                      (when-not (contains? roolit rooli) (str id ": tuntematon tai puuttuva rooli " rooli))
                      (when-not (set? slotit) (str id ": slotit puuttuvat"))
                      (when-not (joukko? tilat) (str id ": tilat puuttuvat tai ovat tyhjät"))
                      (when-not (joukko? sallitut-vanhemmat)
                        (str id ": sallitut-vanhemmat puuttuvat tai ovat tyhjät"))
                      (when-let [tuntemattomat (seq (remove vanhempi-idt sallitut-vanhemmat))]
                        (str id ": tuntemattomat vanhemmat " (vec tuntemattomat)))
                      (when (and (contains? komponentti :variantit) (not (joukko? variantit)))
                        (str id ": variantit ovat tyhjät tai eivät ole joukko"))
                      (when (and (joukko? variantit) (some #(contains? tilat %) variantit))
                        (str id ": variantit ja tilat menevät päällekkäin"))]
               :when virhe]
           virhe)
         (for [{:keys [id] :as komponentti} komponentit
               virhe (concat (map #(str id ": asetus " %)
                               (asetusten-sopimusvirheet "" (simulaattori-asetukset komponentti)))
                       (uusien-merkintojen-nimeamisvirheet komponentti)
                       (nimeamispoikkeusten-virheet komponentti)
                       (yhteisten-varianttien-virheet komponentti)
                       (sanastoviitteisten-kuvausten-virheet komponentti))]
           virhe)
         (design-sopimuksen-virheet komponentit))))))
