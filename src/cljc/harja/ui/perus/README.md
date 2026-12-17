# Komponenttijärjestelmä (`harja.ui.perus`)

Käytä yhteisiä komponentteja uusissa näkymissä ja korvaa vanhoja osia vähitellen.
Järjestelmävastaava voi kokeilla komponentteja Hallinnan Työkalut-välilehdellä
kohdassa **UI-komponenttien tarkastelu**.

## Mistä tieto löytyy

| Kysymys | Lähde |
| --- | --- |
| Mikä komponentti valitaan ja miten sivu rakennetaan? | [Skillin](../../../../../.github/skills/komponenttijarjestelma/SKILL.md) "Aloita tästä" -taulukko |
| Komponentin public API, tila, suositus, Bootstrap-riippuvuus, vanhempisuhteet | `rekisteri.cljc` tai `lein design komponentit :id <id>`; suodatettu kysely palauttaa vain osuvat komponentit |
| Rekisterimerkinnän kenttien säännöt | `rekisteri.cljc`:n ns-docstring; `rekisteri-test` valvoo niitä |
| Simulaattorin kopioitava rakennemalli ja EDN:n dataraja | [`esimerkkisivut/`](./esimerkkisivut/README.md) |
| Jaetut visuaaliset arvot (`:savy`, `:vali`, `:leveys` ja muut) | [`sanasto.cljc`](./sanasto.cljc) ja Sanastot-näkymä; omistajasääntö on [komponenttijärjestelmän skillissä](../../../../../.github/skills/komponenttijarjestelma/SKILL.md) |
| Komponentin toiminta selaimessa | Tarkastelusivu |
| Komponentin kehittäminen ja validointi | [Skill](../../../../../.github/skills/komponenttijarjestelma/SKILL.md) |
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

## Nimiavaruudet

Uudet komponentit löytyvät nimiavaruuksista `harja.ui.perus.<ryhma>.<komponentti>`.
Näkymä voi käyttää niitä yhteisen `harja.ui.perus`-nimiavaruuden kautta.
`harja.ui.komponentti` sisältää Reagent-komponentin elinkaaren apufunktiot, kuten `komp/luo`.

## Käsitteet

- **Design-sopimus**: design-dokumentin säännöt ja katalogi.
- **Design-dokumentti**: designerin tai agentin tuottama JSON.
- **Katalogi**: generoitu `katalogi.json`, jonka voi viedä komennolla `lein design katalogi`.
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
- `:design-sopimus` rajaa, mitä voi viedä JSONiin. Katso [muodon vaihto](esimerkkisivut/README.md#edn-ja-json).

## Mitä tarkistaa muutoksessa

Tarkista, että komponentin esimerkki toimii ja sen ohje vastaa todellista kutsua.
Kokeile myös tyhjää sisältöä, virhetilaa ja näppäimistökäyttöä. Kun muutat vanhaa
komponenttia, tarkista myös nykyinen käyttöpaikka ilman uusia asetuksia.
Rekisterissä on edelleen Bootstrapia käyttäviä komponentteja. Tarkista kunkin
komponentin tila erikseen.

## Design-työkalut: `lein design`

Kaikki design-työkalut kutsutaan yhdellä komennolla `lein design <alikomento>`.
Stdout sisältää vain koneluettavan tuloksen (JSON tai EDN); ihmisluettava teksti ja
korjausohjeet menevät stderriin.

| Komento | Tarkoitus | stdout | Poistumiskoodi |
|---|---|---|---|
| `lein design validoi <polku.json\|->` | Validoi design-dokumentin | JSON: `virheet` (OK ja löydökset myös stderriin) | 0 kelvollinen, 1 löydös, 2 käyttövirhe |
| `lein design ero <polku.json\|-> [vanha.json]` | Sopimuseron JSON | JSON | 0 ok, 1 löydös, 2 käyttövirhe |
| `lein design katalogi [polku]` | Vie nykyinen katalogi | JSON (ilman polkua) | 0 ok, 1 virhe, 2 käyttövirhe |
| `lein design generoi` | Kirjoita generoidut tuotokset | tyhjä | 0 ok, 1 virhe |
| `lein design generoi --tarkista` | Tarkista tuotosten ajantasaisuus, ei kirjoita | tyhjä | 0 ajan tasalla, 1 vanhentunut tai puuttuva, 2 käyttövirhe |
| `lein design komponentit [:id x] [:ryhma y]` | Komponenttirekisterin kysely | EDN | 0 ok, 2 käyttövirhe |

Koodi 2 tarkoittaa käyttövirhettä (tuntematon alikomento tai argumentti). Vanhat
aliakset `komponenttirekisteri`, `design-dokumentti` ja `design-sopimus` on poistettu.

Design-dokumentin voi validoida komennolla
`lein design validoi <polku.json|->`. Komento käyttää samaa runtime-validaattoria
kuin Sivusimulaattori; osallistujan työvaiheet ja hyväksyntäpolku ovat
[validaattorin käyttöohjeessa](../../../../../.github/skills/komponenttijarjestelma/design-dokumentin-validaattori.md).

Vie nykyinen sopimus stdoutiin komennolla `lein design katalogi` tai
valittuun tiedostoon komennolla `lein design katalogi nykyinen-katalogi.json`.
Generoitua katalogia ei muokata käsin. `sisaltotunniste` ja vanha valinnainen
`julkaisuversio` ovat informatiivisia; niiden muuttaminen ei korjaa sisältövirheitä.

Sopimuseron ja nykyisen dokumenttidiagnostiikan saa JSONina:

```bash
lein design ero design.json vanha-katalogi.json
lein design ero design.json
lein design ero - vanha-katalogi.json
```

Vanha katalogi hankitaan erikseen esimerkiksi komennolla
`git show <ref>:resources/json/design-sopimus/katalogi.json`; erokomento ei aja
Gitiä eikä muokkaa syötteitä. Ilman vertailupohjaa tai sen puuttuessa saadaan
nykyisen sopimuksen diagnostiikka, mutta muutoshistoriaa ei päätellä. Vanhan
katalogin puuttuvat komponenttikohtaiset oletukset ilmoitetaan rajoitteina,
ei arvata. Jos vertailupohjan tunniste ei vastaa sisältöään tai dokumentin
tunnistetta, historiallisia dokumenttivaikutuksia ei päätellä; jos tunniste
puuttuu, yhteys on varmistettava erikseen. `erot` sisältää koko katalogin
luokitellut muutokset, `havainnot` dokumentin JSON Pointer -polut ja ohjeet;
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
kohdat. Validoi korjattu JSON CLI:llä ja tarkista se tuoreessa Sivusimulaattorissa;
tarkemmat työvaiheet ovat yllä linkitetyssä käyttöohjeessa.
