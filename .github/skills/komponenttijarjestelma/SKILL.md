---
name: komponenttijarjestelma
description: Harjan komponenttijärjestelmän (harja.ui.perus, komponenttirekisteri, UI-komponenttien tarkastelusivu, Sivusimulaattori ja esimerkkisivut) kehittäminen ja oikea käyttö. Käytä aina kun lisäät tai muutat shared-komponenttia, rekisterimerkintää, esimerkkisivua (.edn), komponentin LESS-tiedostoa tai rakennat uutta näkymää shared-komponenteilla. Sisältää välisäännön (gap, ei ulkomarginaaleja), API- ja DOM-sopimuksen, työjärjestyksen ja validoinnin.
---

# Komponenttijärjestelmä

Harjan uusi UI rakennetaan komponenttirekisterin kautta, ensisijaisesti shared-komponenteista (`harja.ui.perus`). Käyttöpaikan source of truth on komponenttirekisteri: käytä rekisteröidyn komponentin API:a, vaikka sen nykyinen toteutus olisi legacy-namespacessa, kuten `harja.ui.kentat/tee-kentta`. Älä käytä raakaa HTML-markupia, jos vastaava rekisteröity komponentti löytyy. Toteutusnamespace ei yksin ratkaise, onko komponentin käyttö sallittua. Tämä skill kertoo, miten järjestelmää kehitetään ja käytetään. Pysyvä sopimus ja review-portti on [README:ssä](../../../src/cljc/harja/ui/perus/README.md); lue se, kun muutat sopimusta, rekisteriä tai simulaattoria. Design-dokumentin CLI-validoinnin ohje on [design-dokumentin validaattorissa](design-dokumentin-validaattori.md). Esimerkkisivun muoto ja simulaattorin dataraja ovat [esimerkkisivut/README.md](../../../src/cljc/harja/ui/perus/esimerkkisivut/README.md)-tiedostossa.

Design-dokumentti ja generoitu katalogi ovat EDN-muodossa (formaattiversio 1.0.0); CLI:n virheraportti on JSON. `lein design katalogi` tulostaa katalogin stdoutiin ja `lein design katalogi <polku>` kirjoittaa sen tiedostoon. `lein design generoi` päivittää katalogin polkuun `resources/design-sopimus/katalogi.edn`. Katalogi sisältää design-tuetut komponentit, sanastot ja tokenit, mutta ei rekisterin tuotantometadataa. Dokumentin `sisaltotunniste` on informatiivinen ja lasketaan katalogin sisällöstä; sitä ei tallenneta katalogiin. Vanha `julkaisuversio` ei estä validointia.

## Aloita tästä

| Käyttötapaus | Aloita rakenteesta |
| --- | --- |
| Sivu | `sailio` → `osio` → `pino`, `vaaka`, `ruudukko` tai `kortti` |
| Lomake | `lomake` → `kenttaryhma` → rekisteröity syöte → `toimintoryhma` |
| Suodatus ja listaus | `suodatinrivi` → syötteet → `perusgrid` |
| Tietosisältö | `kortti` + `tietolista` |
| Palaute | `tilaviesti`; toteuta flash-ilmoitus `viesti`-API:n kautta |

1. Hae sopimus: `lein design komponentit :id <id>` tai `:ryhma <ryhma>`. Suodatettu kysely palauttaa vain osuvat komponentit; koko komponentti- ja esimerkkikatalogi haetaan ilman suodattimia. Lue vähintään `:suositus`, `:asetukset`, `:slotit`, `:sallitut-vanhemmat`, `:tilat`, `:sanastot` ja `:bootstrap-tila`. Älä päättele API:a komponentin tyyleistä tai vanhasta käyttöpaikasta.
2. `:uuteen-ui` on sallittu lähtökohta. `:kaytossa` edellyttää tunnettua käyttötapausta, `:ei-suositusta` poikkeuksen perustelua ja `:vanha` ei ole uuden näkymän oletus.
3. Valitse lähin EDN-esimerkki hakemistosta `src/cljc/harja/ui/perus/esimerkkisivut/` ja säilytä sen rakenne, vanhempisuhteet ja `data-cy`-ankkureiden malli. EDN on simulaattorin tietorakenne, ei tuotantonäkymän lähdekoodi: käännä se rekisterin API:n mukaisiksi `[ui/komponentti asetukset lapset]`-kutsuiksi. Jos komponentti tai yhdistelmä puuttuu, lisää ensin sopimus rekisteriin. Älä korvaa puuttuvaa rakennetta näkymäkohtaisella CSS:llä.

### Layoutin valinta

Valitse ensin asettelu käyttötarkoituksen mukaan, lisää rakenne vain tarvittaessa.

- `pino`: lapset peräkkäin pystyssä. Oletus yhdelle sisältövirralle.
- `vaaka`: samalle riville kuuluva sisältö, esimerkiksi napit ja lyhyet tiedot.
- `ruudukko`: samankaltaiset kohteet sarakkeissa, esimerkiksi kortit. Pysyvään yhden palstan sisältöön käytä `pino`a. Tukee 7/5-, 5/7-, 2/1- ja 1/4-jakoja; 1/4 on kapea sivupalkki ja sisältö, 2/1 on otsake- ja toimintorivin pieni hallittu epäsymmetria, ei vapaa palstaleveys.
- `osio`: otsikollinen alue, joka omistaa lastensa välin. Älä lisää sen alle `pino`a pelkän välin vuoksi; `pino` tarvitaan vain itsenäisen aliryhmän rajaamiseen.
- `sailio`: ei välejä eikä otsikkoa, rajaa vain leveyden ja sisäreunan (vastaa yleisen UI-frameworkin `Container`ia). Nimeä `sivu` ei käytetä, koska `:sivu` on simulaattorin komponenttipuun tekninen juurivanhempi.

Yleiset yhdistelmät: sivun runko `sailio` → `osio`, useita osioita `sailio` → `pino` → `osio`-komponentteja, toimintorivi `vaaka`, korttiryhmä `ruudukko` → `kortti`. Tarkastelusivun Layout-leikkikenttä kysyy käyttötarkoituksen ja tuottaa kopioitavan rakenteen.

## Sijainnit

| Osa | Sijainti |
| --- | --- |
| Shared-komponentit | `src/cljc/harja/ui/perus/<ryhma>/<komponentti>.cljc`; facade `src/cljc/harja/ui/perus.cljc` |
| Jaettujen asetusarvojen sanasto | `src/cljc/harja/ui/perus/sanasto.cljc`, `dev-resources/less/komponentit/sanasto.less` |
| Rekisteri (data, eheystarkistus, kenttien säännöt ns-docstringissä) | `src/cljc/harja/ui/perus/rekisteri.cljc`; tulostus `lein design komponentit` |
| Asetusten validointimoottori (rekisteristä johdettu, komponentit ja simulaattori) | `src/cljc/harja/ui/perus/asetusvalidointi.cljc` |
| Simulaattori (EDN-puun validointi) | `src/cljc/harja/ui/perus/simulaattori.cljc` |
| Esimerkkisivut (EDN) ja niiden ohje | `src/cljc/harja/ui/perus/esimerkkisivut/*.edn`, `esimerkkisivut/README.md` |
| Sopimus ja review-portti | `src/cljc/harja/ui/perus/README.md` |
| Tarkastelusivu ja esikatselut | `src/cljs/harja/views/hallinta/tyokalut/ui_komponenttien_tarkastelu/*.cljs` |
| Tyylit | `dev-resources/less/komponentit/` |
| Testit | `test/cljc/harja/ui/perus_test.cljc`, `test/cljc/harja/ui/perus/*_test.cljc`, `test/clj/harja/ui/perus/*_test.clj` |

## Rajaus

- Tuotannossa olevia komponentteja (`src/cljs/harja/ui/`, `src/cljs/harja/views/`) ei muokata komponenttijärjestelmän muutoksen yhteydessä. Uusi järjestelmä rakennetaan ja validoidaan erillään niistä. Tunnistettu tuotantokorjaus kirjataan omaksi issueksi tai tehtäväksi ja toteutetaan erillään.
- Bootstrap-käyttöpaikkoja ei porteta tämän skillin perusteella. Tunnista Bootstrap-riippuvuus, kirjaa se rekisterin `:bootstrap-tila`-arvoon ja kerro käyttäjälle. Älä korjaa sitä. Porttaus tehdään erillisenä viipaleena `bootstrap-porttaus`-skillillä.
- Älä yhdistä samaan muutokseen komponentin rakentamista, Bootstrap-porttausta, laajaa CSS-modernisointia ja nimeämisremonttia.
- Älä siirrä domain-tilaa, backend-kutsuja tai domain-laskentaa komponenttiin. Näkymä omistaa datan ja päätökset, komponentti omistaa renderöinnin, DOM-rakenteen, saavutettavuuden ja `data-cy`-ankkurit.
- Älä lisää doo- tai PhantomJS-testejä.

## Välisääntö (pakollinen)

Komponentit eivät omista ulkoreunojaan. Vanhempi omistaa lasten välin `gap`-ominaisuudella ja nimetyllä tokenilla (`:pieni`, `:keski`, `:suuri`, LESS: `@ui-vali-*`). Sama periaate on MUI `Stack`, Chakra `VStack` ja Every Layoutin `Stack`.

- Komponentin juurielementti ei aseta `margin-top`-, `margin-bottom`- tai `margin`-arvoa, joka olisi muu kuin `0` tai `auto`. Vaakakeskitys (`margin-inline: auto`) on sallittu.
- Säiliö, joka sijoittaa lapsia, omistaa niiden välin. Myös sisäinen sisältö-wrapper (`.ui-osio-sisalto`, `.ui-kortti-sisalto`) on `display: flex; flex-direction: column` ja sillä on `gap`.
- Jos lapset ovat kiinni toisissaan, korjaa vanhemman gap. Älä lisää lapselle marginaalia, spacer-CSS:ää, `* + *`-valitsinta tai `:margin`-asetusta API:in.
- Sivun ylä- ja alareunan tila on vanhemman paddingia, ei marginaalia.
- Älä kääri valinnaista sisältöä tyhjään wrapperiin. Gap luo välin myös tyhjän lapsen ympärille.
- Legacy-komponentit ja raa'at `<p>`-elementit tuovat omat globaalit marginaalinsa gapin päälle. Älä korjaa niitä tässä vaiheessa. Käytä esikatseluissa ja esimerkeissä `div`-elementtejä tai komponentteja ja kirjaa legacy-marginaali käyttäjälle.
- Valvonta: `lein test :only harja.ui.perus.valit-test`. Uusi säiliökomponentti ei ole valmis ennen kuin sisarten väli on mitattu selaimessa (`getBoundingClientRect`: väli = token).

## Sanastot ja komponenttien poikkeukset

Jaetut visuaaliset arvot määritellään kerran CLJC:ssä ja kerran LESSissä. Käyttöpaikka antaa nimetyn arvon komponentin public API:hin; se ei valitse sanaston CSS-luokkaa tai custom propertya itse.

Ainoa lähde on [`sanasto.cljc`](../../../src/cljc/harja/ui/perus/sanasto.cljc) (arvot, oletukset, `:kuvaus`, `:omistaja`, `:less`, `:kanavat`). `:kanavat` sisältää joukkona sanaston CSS-luokkien kirjoittamat custom propertyt; renderer- ja legacy-sanastolla joukko on tyhjä. Sanastojen käyttöpaikat näkyvät Sanastot-näkymässä ja rekisterissä (`:sanastot`). Älä kopioi arvolistaa tähän dokumenttiin.

Omistaja kertoo, missä sanaston merkitys päätetään: `:jaettu` on yleinen sanasto, jota useat komponentit voivat käyttää, kun taas komponentti-id:n omistama sanasto kuuluu vain kyseisen komponentin public API:in. `:legacy` säilytetään vain yhteensopivuussyistä eikä sille tehdä uusia käyttöpaikkoja. Valitse komponentin oma omistaja, kun arvojen merkitys ei ole siirrettävissä toiseen komponenttiin; käytä jaettua omistajaa vain, kun sama merkitys säilyy komponenteista riippumatta.

Käyttöpaikka antaa sanaston public API:hin, esimerkiksi `(sanasto/luokat {:savy :savy} asetukset)` tai `(sanasto/luokat {:leveys :leveys} asetukset)`.

- Oletuksellisen sanaston luokka asetetaan myös oletusarvolla. Jos `:oletus` on eksplisiittisesti `nil`, puuttuva asetus ei tuota luokkaa.
- Luokkanimitörmäysten automaattinen vahti ei todista dynaamisten LESSin `mixin`-, `each`- ja `:extend`-rakenteiden alkuperää. Tarkista tällaiset sanastoluokkiin vaikuttavat muutokset erikseen katselmoinnissa, mukaan lukien importit, kutsuketjut ja nimetyt legacy-poikkeukset; vihreä testitulos ei osoita täydellistä kattavuutta.
- Komponentin juureen lisätään `kanavaeristys.less`-tiedostossa `:where(.ui-<komponentti>)`-sääntö, joka asettaa kunkin sidotun sanaston kaikki `:kanavat` arvoon `initial`. Nollaspecificity varmistaa, että oma tokenluokka voittaa järjestyksestä riippumatta. Sisäisiä wrappereita ei nollata: ne perivät oman komponentin arvot. Huomioi myös komponentin sisäiset kanavat ja sisäelementeillä käytetyt sanastot. Sanastottomien `koodi`- ja `puu`-komponenttien nykyinen periytyminen säilytetään myös muiden komponenttien läpi. Esimerkiksi tietolista ei nollaa `--ui-vali`-kanavaa: sen `:sisennys` asettaa tokenin suoraan rivin `dt`- ja `dd`-elementeille, joilta myös niiden jälkeläiset perivät sen. Uusi sanastosidonta vaatii vastaavan resetin ja testin. Arvottomalle käytölle on tarvittaessa määriteltävä CSS-fallback; nykyiset oletusluokat säilyvät.
- Rekisterimerkintään lisätään `:sanastot`, esimerkiksi `{:savy :savy}` tai `{:leveys :leveys}`. Rekisterin asetuksen `:arvot` ja `:oletus` vastaa `sanasto.cljc`-määritelmää.
- Käyttöpaikka ei aseta luokkia kuten `:luokka "ui-savy-info"`, `:luokka "ui-leveys-pieni"` tai `:tyyli [:savy-info]`. `:luokka` on lisäluokka käyttöpaikan muulle identiteetille, ei sanaston kiertotie.
- Jos komponentti tarvitsee toistuvan visuaalisen poikkeuksen tai uuden nimetyn arvon, lisää se sanastoon ennen käyttöpaikkaa. Vaiheet: [Lisää arvo tai sanasto](#lisää-arvo-tai-sanasto).
- Älä tee yhden käyttöpaikan poikkeuksesta vapaata CSS:ää, pikseliarvoa, utility-luokkaa tai komponenttikohtaista map-muotoista `:tyyli`-listaa. Hyväksytyn poikkeuksen on oltava nimetty, validoitu ja kaikkien käyttämien komponenttien jaettava.

## Lisää arvo tai sanasto

Tämä kohta on ainoa paikka, jossa uuden arvon tai sanaston lisäämisen vaiheet kuvataan. Sanastovirheiden viestit viittaavat tähän kohtaan.

Tarkista ensin [Sanastot ja komponenttien poikkeukset](#sanastot-ja-komponenttien-poikkeukset). Yhden käyttöpaikan tarpeeseen arvoa ei lisätä, katso [Milloin arvoa ei lisätä](#milloin-arvoa-ei-lisätä).

### Uusi arvo olemassa olevaan sanastoon

Esimerkki: `:tekstityyli`-sanastoon lisätään arvo `:muistutus`.

1. Lisää arvo `:arvot`-joukkoon tiedostossa `src/cljc/harja/ui/perus/sanasto.cljc`. Arvon on oltava ASCII-avainsana.

```clojure
:tekstityyli {:kuvaus "Tekstin tyyli: perus, alaotsikko tai muistutus."
              :omistaja :jaettu
              :less "sanasto.less"
              :kanavat #{"--ui-teksti-koko" "--ui-teksti-paino" "--ui-teksti-rivikorkeus"}
              :arvot #{:perus :alaotsikko :muistutus}
              :oletus :perus}
```

2. Lisää vastaava LESS-luokka tiedostoon `dev-resources/less/komponentit/sanasto.less`. Luokan nimi on `.ui-<sanasto>-<arvo>`. Käytä värejä vain muuttujina tiedostosta `dev-resources/less/vayla/colors.less`.

```less
.ui-tekstityyli-muistutus {
  --ui-teksti-koko: 0.875rem;
  --ui-teksti-paino: 400;
  --ui-teksti-rivikorkeus: 1.25rem;
}
```

3. Rekisteriä ei muuteta. Rekisterimerkintä viittaa sanastoon, ei yksittäiseen arvoon.

4. Jos rekisterin asetuskuvaus luettelee sanaston arvoja, sen pitää sisältää kaikki sanaston arvot `:arvo`-muodossa. Muuten kuvaus ei saa luetella arvoja. Rekisterin eheystesti valvoo tätä, joten aja se uuden arvon lisäämisen jälkeen.

5. Aja `lein test :only harja.ui.perus.sanasto-less-test`. Testi on punainen, kunnes arvo ja LESS-luokka vastaavat toisiaan.

### Uusi sanasto

Esimerkki: uusi sanasto `:varjo` arvoilla `:ei`, `:kevyt` ja `:syva`.

1. Lisää sanasto `sanastot`-karttaan tiedostossa `src/cljc/harja/ui/perus/sanasto.cljc`. Komponentin oman sanaston nimi alkaa omistajan komponentti-id:llä ja yhdysmerkillä, esimerkiksi `:merkki-muoto`. Jaetun sanaston nimi kuvaa yleistä merkitystä. Aseta `:oletus` ja vähintään yksi arvo. Asteikoille (pieni → suuri) anna `:jarjestys`-vektori ja kääri määritelmä `asteikko`-funktioon, jolloin `:arvot` johdetaan siitä ja tarkastelu näyttää arvot oikeassa järjestyksessä. Merkitys- ja tasaussanastot johdetaan jaetuista joukoista (`savyt`, `tasaukset`).

```clojure
:varjo {:kuvaus "Varjon syvyys kortilla."
        :omistaja :jaettu
        :less "sanasto.less"
        :kanavat #{"--ui-varjo"}
        :arvot #{:ei :kevyt :syva}
        :oletus :ei}
```

2. LESS-luokkien etuliite johdetaan nimestä (`ui-<sanasto>`), joten sitä ei lisätä erikseen. Poikkeus on legacy-sanasto, jolla on `:etuliite`-avain.

3. Lisää jokaiselle arvolle LESS-luokka tiedostoon `dev-resources/less/komponentit/sanasto.less`. Luokka asettaa custom propertyn, jota komponentti lukee.

```less
.ui-varjo-ei {
  --ui-varjo: none;
}

.ui-varjo-kevyt {
  --ui-varjo: 0 1px 2px @gray150;
}

.ui-varjo-syva {
  --ui-varjo: 0 4px 8px @gray100;
}
```

4. Lisää rekisterimerkintään `:sanastot {:varjo :varjo}` ja käytä komponentissa `(sanasto/luokat {:varjo :varjo} asetukset)`.

5. Aja `lein test :only harja.ui.perus.sanasto-less-test` ja `lein test :only harja.ui.perus.sanasto-kaytto-test`. Tarkastelunäkymän sanastokortit luodaan samasta `sanastot`-kartasta, joten uusi sanasto näkyy siellä ilman erillistä muutosta.

### Milloin arvoa ei lisätä

Jos arvo tarvitaan vain yhdessä käyttöpaikassa, älä lisää sitä sanastoon. Käytä kohdan [Sanastot ja komponenttien poikkeukset](#sanastot-ja-komponenttien-poikkeukset) sääntöä: poikkeus on nimetty, validoitu ja kaikkien käyttävien komponenttien jaettava.

## Komponentin kehittäminen

Työjärjestys on pakollinen. Älä aloita toteutuksesta.

1. **Tunnista käyttöpaikka.** Mikä näkymä, mikä on datan canonical source, mitkä ovat normaali-, lataus-, tyhjä- ja virhetilat, mitä saavutettavuusvaatimuksia on. Hae käyttöaste (`grep`) ja tarkista rekisteri (`lein design komponentit :ryhma lomakkeet`). Älä tee komponenttia pelkän abstraktion vuoksi tai ennen kuin toinen todellinen käyttöpaikka osoittaa tarpeen.
2. **Lukitse API ja DOM-sopimus.** Argumentit ja oletukset, callbackit, roolit, fokus, `data-cy`-ankkurit, sallitut poikkeukset. Pidä API pienenä ja säilytä se ennallaan, jos komponentti on jo käytössä. Älä sido käyttöpaikkaa komponentin sisäiseen DOM-rakenteeseen tai CSS-luokkiin.
3. **Lisää rekisterimerkintä** (`rekisteri.cljc`): `:id`, `:ryhma`, `:nimi`, `:kuvaus`, `:funktio`, `:asetukset`, `:slotit`, `:tilat`, `:sallitut-vanhemmat`, `:sanastot`, `:suositus`, `:korvaa`, `:bootstrap-tila`. Kun layout-komponentti saa uuden tyypillisen lapsen, lisää layout-komponentin id lapsen `:sallitut-vanhemmat`-joukkoon. Lisää `:sanastot`, kun public API käyttää jaettua arvosanastoa.
4. **Lisää esikatselu tarkastelusivulle** ryhmän tiedostoon: `(register! :id {:esikatselu ... :renderoi ...})`. Jokainen id esiintyy `register!`-kutsussa täsmälleen kerran. Kortin pitää näyttää käyttötarkoitus, public API, normaalitila ja rajatilat, toteutustila sekä juuri- ja lapsiankkurit.
5. **Kirjoita kapea regressiotesti ennen laajaa käyttöä** (`perus_test.cljc`): renderöinti, normaali- ja rajatilat, callbackit, saavutettavuusankkurit, vakaa `data-cy`, virheelliset tokenit (`asetusvalidointi/varmista!` heittää). Todenna, että testi epäonnistuu ilman muutosta.
6. **Toteuta** komponentti ja LESS. Komponentin alussa kutsutaan `(asetusvalidointi/varmista! :id asetukset)`; älä kirjoita asetuksille omia `:pre`-tarkistuksia, vaan kuvaa säännöt rekisterin `:asetukset`-kuvauksessa (`:tyyppi`, `:pakollinen?`, `:pakollinen-kun`, `:ei-tyhja?`, `:sanasto`). Tyylit tulevat Väylä-tokeneista (`colors.less`, `typography.less`, `@ui-vali-*`), rem-yksiköillä.
7. **Validoi** (ks. alla).

### Nimeäminen ja API-sopimus

- Suomenkielinen, viivapohjainen ja litteä nimeäminen (`ui-kortti-otsikko`). Ei BEM-nimeämistä (`__`, `--`).
- Uuden merkinnän (`:suositus :uuteen-ui`) asetuksissa: `:luokka` (ei `:class`), `:disabled` (ei `:disabled?`), `:vaihda-fn` (ei `:valitse-fn`/`:valinta-fn`). `-fn`-päätteisen asetuksen tyyppi on `:funktio` ja `?`-päätteisen `:boolean`.
- Käyttöpaikka antaa komponentille vakaan `:id`:n, kun komponentin API sisältää sen. Komponentti ei generoi id:tä renderöinnissä, vaan johtaa siitä tarvittavat DOM-yhteydet.
- Uudessa komponentissa, jolla on `:id`, `:data-cy` on oletuksena `:id`. Komponentti ilman `:id`:tä saa `:data-cy`:n erillisenä asetuksena tarvittaessa. `:luokka` lisätään juurielementille.
- Valinta välitetään callbackille täsmälleen siinä muodossa kuin vaihtoehto annettiin.
- Tokenit ovat nimettyjä (`:pieni`, `:keski`, `:suuri`). Vapaata CSS:ää tai pikseliarvoja ei välitetä asetuksina.
- Simulaattorin EDN ei sisällä Hiccupia tai funktioita. `:ikoni` annetaan `sanasto.cljc`:n `:ikoni`-sanaston arvona, ja renderer ratkaisee tunnuksen olemassa olevaan `harja.ui.ikonit`-komponenttiin.
- Sama `:ikoni`-sanasto koskee nappia, linkkiä, `ikoni-ja-teksti`-komponenttia ja info-laatikkoa; käyttöpaikka ei valitse CSS-luokkaa tai fontti-ikoniin viittaavaa merkkijonoa.
- `merkki` käyttää oletuksena pilleriä. Tiivis suorakaiteinen tilamerkki valitaan `:muoto :tunniste`. `kortti` sijoittaa merkin oletuksena otsakkeen oikeaan reunaan tai opt-in `:merkki-sijainti :otsikon-jalkeen`.

## Komponenttien käyttö (näkymät ja esimerkkisivut)

- Uuteen näkymäkoodiin ei lisätä suoraa Bootstrap-markupia: `.row`, `.col-*`, `.form-group`, `.panel`, `.dropdown`, `.dropdown-menu`. Ei myöskään näkymäkohtaista CSS:ää komponentin sisäisen rakenteen hallintaan eikä marginaaleja lasten välin tekemiseen.
- Jos sopivaa komponenttia ei ole, tee ensin pieni shared-komponentti ja sen tarkastelukortti. Uuden komponentin sisäinen toteutus saa käyttää vanhaa toteutusta väliaikaisesti, jos API ja DOM-sopimus säilyvät.
- Sivurakenne: ks. "Layoutin valinta". `kortti` ei aseta ulkomarginaalia, joten väli tulee ympäröivältä `osio`lta tai `pino`lta.
- Uusi esimerkkisivu lisätään EDN-tiedostona (`esimerkkisivut/<snake_case>.edn`): `{:id ... :nimi ... :kuvaus ... :puu [...]}`. Ei funktioita, symboleja eikä hiccupia. Käytä vain komponentteja, joilla on simulaattorin `:renderoi`. Lähtökohdaksi sopii lähin olemassa oleva esimerkki, ja sen `:data-cy`-ankkurien malli säilytetään.
- Esimerkit ladataan käännösaikaisella makrolla. EDN-muutos ei laukaise Figwheel-reloadia: kosketa `esimerkkisivut.cljc`-tiedostoa tai käännä uudelleen.

## Validointi

Aja pienin kattava joukko:

```
lein design komponentit :id <id>        # rekisterin sisältö
lein test :only harja.ui.perus.valit-test
lein test harja.ui.perus-test harja.ui.perus.rekisteri-test harja.ui.perus.asetusvalidointi-test harja.ui.perus.komponenttisopimus-test harja.ui.perus.simulaattori-test harja.ui.perus.esimerkkisivut-test harja.ui.perus.bootstrap-luokat-test
npm run build-css                          # kun LESS muuttui
lein compile-dev                           # kun CLJS muuttui
```

Rakennetestit kattavat vain cljc-puolen hiccupin. CLJS-esikatselut ja CSS-käyttäytyminen validoidaan selaimessa Playwrightilla (`playwright-cli`).

### Selainvalidointi

- Dev-sovellus: `http://localhost:3000/`. Todennus tulee `OAM_*`-headereista, joten aseta ne `page.context().setExtraHTTPHeaders({...})`-kutsulla ennen navigointia (esim. `OAM_REMOTE_USER: jvh`, `OAM_GROUPS: Jarjestelmavastaava`, `OAM_ORGANIZATION: Liikennevirasto` sekä nimi-, sähköposti- ja puhelinheaderit). Pelkkä sivun avaus näyttää "Todennusvirhe".
- Tarkastelusivu: Hallinta → Työkalut-välilehti → "UI-komponenttien tarkastelu". Suora hash-osoite ei toimi, vaan klikkaa välilehdet (`.tabs-taso1`, `.tabs-taso2`). Sivun sisällä "Sivusimulaattori" ja esimerkkivalitsin (`data-cy=ui-simulaattori-esimerkki`) renderöivät EDN-esimerkit.
- CSS tarjoillaan `http://localhost:3001/css/application.css`-osoitteesta. `npm run build-css` päivittää sen, mutta selain voi käyttää välimuistia. Avaa selainsessio uudelleen, jos tyylit eivät päivity.
- Mittaa väli luvuilla, älä silmällä: `getBoundingClientRect().top - edellinen.bottom` pitää olla tokenin arvo (`:pieni` 8 px, `:keski` 16 px, `:suuri` 24 px).
- Tarkista normaali-, tyhjä-, lataus-, virhe- ja kapea tila tarpeen mukaan sekä pitkät tekstit.
- `scrollWidth === viewport` todistaa vain vaakavierityksen puuttumisen, ei screenshot-replikaation paikan, leveyden tai rivityksen. Kun pilotti toistaa tuotantonäkymää, ota tuotannosta ja pilotista samat `getBoundingClientRect`-mitat vakaille `data-cy`-ankkureille ja kontrollien näkyville syöte-elementeille.
- Jos tuotannossa kaksi kontrollia on samalla rivillä, niiden pystysuorien keskipisteiden ero on korkeintaan 4 px myös pilotissa. Käytä nimettyä `:leveys`-arvoa; fit-content-tapaukseen käytetään `:leveys :sisalto`, ei vapaata CSS:ää tai pikseliarvoa.
- Kontrollien mitan tai tuotantoa vastaavan rivisijoittelun muutos ei ole `hyväksytty normalisointi` ilman omaa perusteltua hyväksyntää. Älä hyväksy replikaatiota pelkästä toiminnallisuudesta tai siitä, ettei sivu vuoda.
- Vertaa myös typografista hierarkiaa: `font-size`, `font-weight` ja `line-height` pää- ja alaotsikolle sekä kontrollin labelille.
- Vertaa ryhmien DOM-rajat: yksi tuotannon reunakortti on yksi pilottikortti, viisi tuotannon yhteenvetolohkoa ei saa korvata yhdellä pinnalla.
- Vertaa korostettujen tilalohkojen reunus- ja taustaväri sekä sisälohkon suora vanhempi. Puuttuva vihreä/punainen tilareuna ei ole hyväksytty normalisointi.
- Laske ikonit kontekstista: nappi, linkki, info-laatikko ja otsakkeen tila. Tarkista sekä luokka että määrä tuotantoa vasten; pelkkä ikonialueen leveys ei riitä.
- Vertaa kontrollien suoraa rivi-/pinoasemaa; `scrollWidth === viewport` ei todista tätä.

Pienin uudelleenkäytettävä kontrollimittaus:

```js
const keskiY = elementti => {
  const rect = elementti.getBoundingClientRect();
  return rect.y + rect.height / 2;
};
const ero = Math.abs(keskiY(ekaKontrolli) - keskiY(tokaKontrolli));
if (ero > 4) throw new Error(`Kontrollit eivät ole samalla rivillä: ${ero}px`);
```

- Siivoa väliaikaiset tiedostot ja palvelimet lopuksi.

## Valmis kun

- API ja DOM-ankkurit on dokumentoitu rekisterissä ja tarkastelusivulla sekä testattu
- komponentti löytyy tarkastelusivulta ja `:bootstrap-tila` on rekisterissä ajan tasalla
- välisääntö täyttyy ja `valit-test` menee läpi
- domain-tila pysyy näkymän vastuulla
- olemassa olevia Bootstrap-käyttöpaikkoja ei ole muutettu
- selainpolku toimii normaalitilassa ja olennaisessa rajatilassa
- visuaalireferenssin otsake-, ryhmä- ja tilalohkojen rect- sekä computed-style-mittaukset on kirjattu

## Lopputiivistys

Kerro lopuksi: toteutuiko komponentti vai jäikö se kesken, mitä jäi tekemättä, seuraavat 1–3 askelta ja suositeltu seuraava komponentti tai UI-alue.
