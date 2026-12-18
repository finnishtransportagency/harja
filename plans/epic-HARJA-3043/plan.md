# HARJA-3043: katselmointihaaran merge-valmius

## Overview

Korjataan PR:n [#4966](https://github.com/finnishtransportagency/harja/pull/4966) katselmoinnissa havaitut regressiot haarassa `komponenttijarjestelma_katselmointi`. Vertailupohja on `20357d1dcc73a9ade22a898bdd457975b5a0dc92` ja katselmoitu head `78917fd9fc2c3978a2333a76026100f2508f5e68`. Tarkista ennen toteutusta, ovatko havainnot edelleen voimassa.

## Requirements

- Estävät löydökset korjataan tai ratkaistaan hyväksytyllä sopimuspäätöksellä ennen mergeä.
- Varoitukset käsitellään tiketeissä 07–09; mahdollinen siirto myöhemmäksi vaatii erillisen päätöksen.
- Vanhat käyttäjät, design-dokumentit ja rekisterin public API säilyvät yhteensopivina, ellei erillistä muutosta hyväksytä.
- Koko sovelluksen selainhyväksyntä ja muuttuneiden tiedostojen formatointi varmennetaan ennen mergeä.

## Technical Architecture

- Käyttäjä → `harja.ui.yleiset` / `harja.ui.kentat` → komponentin tila ja DOM; lomakkeiden ja valikoiden saavutettavuus kuuluu komponentille.
- `harja.ui.perus.rekisteri` → `asetusvalidointi` ja `design-sopimus` → generoitu EDN-katalogi → `lein design` ja sivusimulaattori. Rekisteri omistaa API-kuvauksen; renderöivä komponentti ja sanasto määrittävät todellisen oletuskäyttäytymisen.
- `harja.tyokalut.design.ero` vertaa nykyistä ja vanhaa katalogia. Puuttuva tieto on raportoitava epävarmuutena, ei pääteltynä yhteensopivuutena.
- `sanasto.less` ja `layout/ruudukko` määrittävät responsiivisen ruudukon; vanhempi vastaa komponenttien väleistä.
- Käyttöoikeudet ja sivusimulaattorin tila jäävät nykyisten näkymien vastuulle; DB-, migraatio- tai write API -muutosta ei ole tunnistettu.
- Riski: vanha katalogi ei välttämättä sisällä riittävää tietoa. Säilytä vertailurajoitteet ja testaa myös historiallinen syöte.

## Implementation Steps

Tiketit 01–09 voidaan aloittaa rinnakkain, ellei tiketti ilmaise päätösriippuvuutta. Tiketit 01–06 ja 10 ovat merge-estäviä; 07–09 käsittelevät katselmoinnin varoituksia. Tiketin 10 lopullinen tarkistus tehdään muiden jälkeen.

1. [01 Saavutettava pudotusvalinta](tickets/01-dropdown-accessibility/ticket.md)
2. [02 Responsiivinen ruudukko](tickets/02-responsive-grid/ticket.md)
3. [03 Monivalinnan sopimus](tickets/03-multiselect-contract/ticket.md)
4. [04 Katalogin sisäkkäiset oletukset](tickets/04-catalog-defaults/ticket.md)
5. [05 Katalogien vertailu](tickets/05-catalog-comparison/ticket.md)
6. [06 Design-dokumenttien yhteensopivuus](tickets/06-document-compatibility/ticket.md)
7. [07 Simulaattorin tila](tickets/07-simulator-state/ticket.md)
8. [08 Päivämäärävalitsimen estäminen](tickets/08-disabled-date-picker/ticket.md)
9. [09 Tarkastelusivun oikeudet ja testaus](tickets/09-review-page-permissions/ticket.md)
10. [10 Formatointi](tickets/10-formatting/ticket.md)

## Testing

- Aja kunkin tiketin kohdennetut testit ja selainpolku sekä `lein design generoi --tarkista` katalogiin vaikuttavien muutosten jälkeen.
- Aja muutetuille Clojure-, ClojureScript- ja EDN-tiedostoille projektin cljfmt-tarkistus. Erota uudet virheet pohjahaaran ennestään olevista; ratkaise generoidun EDN:n muotoilu generaattorin determinististä tulosta rikkomatta.
- Varmista lopuksi koko PR:n keskeiset polut: pudotusvalinnat, kortit, lomakkeet, esimerkkisivut, virheellinen ja kelvollinen EDN sekä kapeat ja leveät näkymät. Tallenna komennot ja tulokset PR:ään.
- Katselmoinnin aiempi rajattu testiajo: 162 testiä, 1 292 väitettä, 0 virhettä; se ei korvaa uusia regressiotestejä eikä koko sovelluksen selainhyväksyntää.

## Specification Readiness

- Status: ready
- Sources checked: PR #4966, katselmointiraportit, nimetyt toteutukset/testit ja tikettien UI-sopimukset.
- Decisions and repository assumptions: katalogi generoidaan lähteistä, ei muokata käsin; vanha public API säilytetään oletusarvoisesti.
- Approved decisions:
  - Tiketti 05.2: vanhempisuhteen lisäys ja poisto ovat rikkovia muutoksia, koska lapsen sallittu käyttöympäristö muuttuu ja aiempi sopimus määritteli kaikki vanhempisuhdemuutokset rikkoviksi.
  - Tiketti 06: vanhat `:luokka`-asetukset säilyvät design-dokumenteissa yhteensopivuussyistä; vanhoja dokumentteja ei saa hylätä hiljaisesti eikä niiden käyttäjiltä edellytetä migraatiota.
- Owner: PR:n vastuuhenkilö ja tiimi.

## UI Contract Gate

- Status: approved
- Canonical contracts: käyttöliittymätikettien `ui-spec.md`-tiedostot.
- Evidence: uudet Cypress- ja CLI-regressiot on lisätty; ei-JVH-polku tarkistaa toteutuvan `Viestitestaus`-tabin sekä puuttuvan JVH-tarkastelusisällön. Katalogi tarkistetaan deterministisellä generaattorilla; `lein design generoi` kirjoitti kahdesti tyhjän listan ja `lein design generoi --tarkista` läpäisi.
- Open review items: suora `cljfmt check resources/design-sopimus/katalogi.edn` tuottaa saman koko tiedoston normalisointidiffin sekä base- että head-versiolle. Poikkeama on tunnettu ja pohjasta periytyvä Warn, ei tämän PR:n uusi lähdekoodin formatointivirhe. Selainajo on ympäristöstä riippuvana avoin Warn; toimivaa Harja-instanssia ja PhantomJS:ää ei ole käytettävissä.
- Design Contract: Impact: smoke; Source: ticket UI specs.

## Ticket Gate

- Status: approved
- Epic: `plans/epic-HARJA-3043/`
- Decision: reviewn uudet toiminnalliset Blockit on korjattu task-commiteissa. Task 10:n suora katalogin cljfmt-poikkeama on dokumentoitu base/head-vertailulla Warniksi käyttäjän päätöksen mukaisesti; formaattikonfiguraatio ei sulje EDN-tiedostoja yleisesti pois. Generaattorin determinismi ja kohdennetut tarkistukset on kirjattu Validation-osaan. Selainajoa ei ole tehty eikä tätä gatea kuvata selainajon hyväksynnäksi. Tikettien Validation-tekstit ovat paikallisesti päivitettyjä; ticket/task-tiedostot ovat repositoryn ignore-säännön vuoksi untracked.
