# Komponenttijärjestelmä (`harja.ui.perus`)

Käytä yhteisiä komponentteja uusissa näkymissä ja korvaa vanhoja osia vähitellen.
Järjestelmävastaava voi kokeilla komponentteja Hallinnan Työkalut-välilehdellä
kohdassa **UI-komponenttien tarkastelu**.

## Mistä tieto löytyy

| Kysymys | Lähde |
| --- | --- |
| Mikä komponentti valitaan ja miten sivu rakennetaan? | [Skillin](../../../../../.github/skills/komponenttijarjestelma/references/views.md) "Start here" -taulukko |
| Komponentin public API, tila, suositus, Bootstrap-riippuvuus, vanhempisuhteet | `rekisteri.cljc` tai `lein design komponentit :id <id>`; suodatettu kysely palauttaa vain osuvat komponentit |
| Rekisterimerkinnän kenttien säännöt | `rekisteri.cljc`:n ns-docstring; `rekisteri-test` valvoo niitä |
| Simulaattorin kopioitava rakennemalli ja EDN:n dataraja | [`esimerkkisivut/`](./esimerkkisivut/README.md) |
| Jaetut visuaaliset arvot (`:savy`, `:vali`, `:leveys` ja muut) | [`sanasto.cljc`](./sanasto.cljc) ja Sanastot-näkymä; omistajasääntö on [komponenttijärjestelmän skillissä](../../../../../.github/skills/komponenttijarjestelma/references/vocabularies.md) |
| Komponentin toiminta selaimessa | Tarkastelusivu |
| Komponentin kehittäminen ja validointi | [Skill](../../../../../.github/skills/komponenttijarjestelma/SKILL.md), [komponentin kehittäminen](../../../../../.github/skills/komponenttijarjestelma/references/component-development.md) ja [validointi](../../../../../.github/skills/komponenttijarjestelma/references/validation.md) |
| Livi-pudotusvalikon tavoitesopimus (poistetaan porttauksen jälkeen) | [livi_pudotusvalikko_tavoite.md](./livi_pudotusvalikko_tavoite.md) |

Yksittäinen vanha toteutus ei ole uusi käyttöliittymäsopimus. Älä kopioi
rekisterin kenttiä, komponenttiluetteloa tai toteutuksen hetkellisiä rajoituksia
Markdowniin: ne vanhenevat, kun rekisteri muuttuu.

## Pienin tuotantonäkymän käyttöesimerkki

Uusi näkymä käyttää `harja.ui.perus`-facadea. Komponenttien todellinen API tulee
aina rekisteristä; alla oleva rakenne osoittaa, miten API kääntyy
tuotantonäkymän Hiccupiksi:

```clojure
(ns harja.views.urakka.esimerkki-nakyma
  (:require [harja.ui.perus :as ui]))

(defn yhteenveto [data]
  [ui/sailio {:leveys :suuri
              :sisareuna :keski
              :data-cy "urakka-yhteenveto-sailio"}
   [ui/osio {:id "urakka-yhteenveto"
             :otsikko "Urakan yhteenveto"}
    [ui/kortti {:id "urakka-yhteenveto-tila"
                :otsikko "Tila"}
     [ui/tekstirooli {:teksti (str "Toteumia: " (:toteumien-maara data))}]]]])
```

Näkymä omistaa datan `data`-parametrina eikä siirrä sitä shared-komponenttiin.
EDN-esimerkkien `{:komponentti ... :lapset [...]}`-muoto on vain
simulaattoridataa. Älä kopioi sitä sellaisenaan ClojureScript-näkymään.

## Pysyvät vastuut

- Näkymä omistaa domain-datan, tilan, haut, oikeudet, validoinnin ja
  callback-päätökset.
- Shared-komponentti omistaa renderöinnin, DOM-rakenteen, saavutettavuuden,
  vuorovaikutuksen ja vakaat ankkurit.
- Domain-tilaa, Tuck-tapahtumia tai backend-kutsuja ei siirretä
  shared-komponenttiin.
- Uusi UI ei lisää suoraa Bootstrap-markupia, näkymäkohtaista yleis-CSS:ää,
  vapaata pikseliarvoa tai komponentin ulkomarginaaleja.
- Vanhempi omistaa lasten välin nimetyn `gap`-tokenin avulla.
- Uudessa komponentissa, jolla on `:id`, `:data-cy` on oletuksena `:id`.
  Komponentti, jolla ei ole `:id`:tä, dokumentoi `:data-cy`:n erillisenä
  asetuksena.
- Käyttöpaikka antaa komponentille vakaan `:id`:n, kun komponentin API sisältää
  sen.
- Vanha design-dokumentti saa jättää lomakkeen tai kenttäryhmän `:data-cy`-asetuksen
  pois. Sivusimulaattori käyttää silloin vakioankkuria (`ui-simulaattori-lomake`
  tai `ui-simulaattori-kenttaryhma`); uuden dokumentin kannattaa antaa oma tunniste.
- Katalogissa edelleen sallitut legacy-`:luokka`-asetukset säilyvät simulaattorissa
  ja välittyvät renderöijälle. Muut suojatut CSS-asetukset eivät kuulu simulaattorin
  syötteeseen.

## Nimiavaruudet

Uudet komponentit löytyvät nimiavaruuksista `harja.ui.perus.<ryhma>.<komponentti>`.
Näkymä voi käyttää niitä yhteisen `harja.ui.perus`-nimiavaruuden kautta.
`harja.ui.komponentti` sisältää Reagent-komponentin elinkaaren apufunktiot, kuten `komp/luo`.

## Käsitteet

Design-dokumentti ja generoitu katalogi ovat EDN-muodossa. CLI ja Sivusimulaattori käyttävät samaa dokumenttivalidaattoria.

- **Design-sopimus**: design-dokumentin säännöt ja katalogi.
- **Design-dokumentti**: designerin tai agentin tuottama EDN-dokumentti. `:formaattiversio` on muotoa `major.minor.patch`; major-version on oltava sama ja dokumentin version korkeintaan katalogin versio. Nykyinen katalogiversio on "1.0.0".
- **Katalogi**: generoitu `katalogi.edn`, jonka voi viedä komennolla `lein design katalogi`.
- **Rekisteri**: komponenttien kanoninen data (`harja.ui.perus.rekisteri`).
- **Asetusvalidointi**: komponentin ajonaikainen asetusten tarkistus rekisterin datasta.

## Asetussopimus

Kuvaa komponentin asetukset tiedostossa [rekisteri.cljc](rekisteri.cljc).
`asetusvalidointi/varmista!` tarkistaa tuotantokutsun, kun assertit ovat käytössä.
Sivusimulaattori tarkistaa syötteen aina ennen esikatselua.

- `:asetukset` kuvaa tuotantokutsua. Rekisteri täydentää sanastoihin sidottujen asetusten arvot.
- `:simulaattori-asetukset` kertoo, mikä muuttuu esikatselussa. Esimerkiksi muokkausgridille
  annetaan rivit datana. Renderöijä luo niistä atomin.
- `:simulaattori-asettaa` estää esikatselun käyttäjää syöttämästä renderöijän omia arvoja.
- `:design-sopimus` rajaa, mitä asetuksia [EDN-esimerkissä](esimerkkisivut/README.md#esimerkkisivu-design-dokumenttina) voi käyttää.

## Mitä tarkistaa muutoksessa

Tarkista, että komponentin esimerkki toimii ja sen ohje vastaa todellista kutsua.
Kokeile myös tyhjää sisältöä, virhetilaa ja näppäimistökäyttöä. Kun muutat vanhaa
komponenttia, tarkista myös nykyinen käyttöpaikka ilman uusia asetuksia.
Rekisterissä on edelleen Bootstrapia käyttäviä komponentteja. Tarkista kunkin
komponentin tila erikseen.

## Design-työkalut: `lein design`

Generoitu EDN-katalogi sijaitsee polussa `resources/design-sopimus/katalogi.edn`.

Kaikki design-työkalut kutsutaan yhdellä komennolla `lein design <alikomento>`.
Stdout sisältää vain koneluettavan tuloksen (JSON tai EDN); ihmisluettava teksti ja
korjausohjeet menevät stderriin.

| Komento | Tarkoitus | stdout | Poistumiskoodi |
|---|---|---|---|
| `lein design validoi [--esimerkki] <polku.edn\|->` | Validoi design-dokumentin tai `--esimerkki`-lipulla esimerkkisivun | JSON: `virheet` (OK ja löydökset myös stderriin) | 0 kelvollinen, 1 löydös, 2 käyttövirhe |
| `lein design ero <polku.edn\|-> [vanha.edn]` | Sopimuseron JSON | JSON | 0 ok, 1 löydös, 2 käyttövirhe |
| `lein design katalogi [polku]` | Vie nykyinen katalogi | EDN (ilman polkua) | 0 ok, 1 virhe, 2 käyttövirhe |
| `lein design generoi` | Kirjoita generoidut tuotokset | tyhjä | 0 ok, 1 virhe |
| `lein design generoi --tarkista` | Tarkista tuotosten ajantasaisuus, ei kirjoita | tyhjä | 0 ajan tasalla, 1 vanhentunut tai puuttuva, 2 käyttövirhe |
| `lein design komponentit [:id x] [:ryhma y]` | Komponenttirekisterin kysely | EDN | 0 ok, 2 käyttövirhe |

CLI:n virheraportti on JSONia; vanhat JSON-dokumentit ja -katalogit hylätään selvällä virheellä.

Koodi 2 tarkoittaa käyttövirhettä (tuntematon alikomento tai argumentti). Vanhat
aliakset `komponenttirekisteri`, `design-dokumentti` ja `design-sopimus` on poistettu.

Design-dokumentin voi validoida komennolla
`lein design validoi <polku.edn|->`. Komento käyttää samaa runtime-validaattoria
kuin Sivusimulaattori; osallistujan työvaiheet ja hyväksyntäpolku ovat
[validaattorin käyttöohjeessa](../../../../../.github/skills/komponenttijarjestelma/references/design-document-validator.md).

Vie nykyinen sopimus stdoutiin komennolla `lein design katalogi` tai
valittuun tiedostoon komennolla `lein design katalogi nykyinen-katalogi.edn`.
Generoitua katalogia ei muokata käsin. Se sisältää design-tuetut komponentit,
niiden design-asetukset, sanastot ja tokenit, mutta ei rekisterin tuotantometadataa.
Dokumentin valinnainen `sisaltotunniste` lasketaan katalogin sisällöstä eikä sitä
tallenneta katalogiin. Tunniste ja vanha valinnainen `julkaisuversio` ovat
informatiivisia; niiden muuttaminen ei korjaa sisältövirheitä. Nykyisen tunnisteen
saa `lein design ero` -raportin kentästä `sisaltotunniste.nykyinen`. Sopimusero ei
luokittele tuotantoasetusten muutoksia: ne tarkistetaan rekisterin diffistä ja
rekisterin sopimustestillä.

Sopimuseron ja nykyisen dokumenttidiagnostiikan saa JSONina:

```bash
lein design ero design.edn vanha-katalogi.edn
lein design ero design.edn
lein design ero - vanha-katalogi.edn
```

Vanha katalogi hankitaan erikseen esimerkiksi komennolla
`git show <ref>:<EDN-katalogin-polku>`; erokomento ei aja
Gitiä eikä muokkaa syötteitä. Ilman vertailupohjaa tai sen puuttuessa saadaan
nykyisen sopimuksen diagnostiikka, mutta muutoshistoriaa ei päätellä. Vanhan
katalogin puuttuvat komponenttikohtaiset oletukset ilmoitetaan rajoitteina,
ei arvata. Vertailupohjan tunniste lasketaan sen sisällöstä. Jos dokumentin
tunniste ei vastaa vertailupohjaa, historiallisia dokumenttivaikutuksia ei päätellä.
Jos tunniste puuttuu, raportoituja vaikutuksia ei pidä tulkita varmoiksi ennen
kuin yhteys on varmistettu erikseen. Vanha täysi EDN-katalogi ja tallennetun
tunnisteen sisältävä katalogi hylätään virheellä `vaara-formaatti`. `erot` sisältää koko katalogin
luokitellut muutokset, `havainnot` dokumenttipolut (esim. `/puu/0/asetukset/vali`) ja ohjeet;
sisältötunnisteen poikkeama on vihje,
ei validoinnin korvike. JSON tulee stdoutiin myös sisältövirheissä. Exit-koodi
on 0 kelvolliselle dokumentille, 1 sisältö- tai kokorajavirheelle ja 2 käyttö- tai
lukuvirheelle; kelvollisen dokumentin mahdolliset tokenivaikutukset eivät yksin
tee siitä virheellistä. Tuntematon formaatti pysäyttää sisältödiagnostiikan.

Päivitä vanha design oletuksena uusimpaan sopimukseen: säilytä tarkoitus, tekstit,
lapsijärjestys ja ankkurit, ja perustele rakenteelliset muutokset. Älä muuta
dokumenttia vain yhteensopivan lisäyksen vuoksi. Puuttuva snapshot estää tarkan
historiapäätelmän; monitulkintainen korvaus vaatii päätöksen, eikä tuntematonta
formaattia saa korjata pelkällä version vaihdolla. Raportoi ratkaisemattomat
kohdat. Validoi korjattu EDN CLI:llä ja tarkista se tuoreessa Sivusimulaattorissa;
tarkemmat työvaiheet ovat yllä linkitetyssä käyttöohjeessa.
