# Tunnistetut tuotantokomponenttien korjaukset

Komponenttijärjestelmän työssä tunnistetut korjaukset tuotantokomponentteihin
(`src/cljs/harja/ui/`, `src/cljs/harja/views/`). Jokainen korjaus tehdään omana
muutoksenaan omalla validoinnillaan, ei komponenttijärjestelmän muutoksen
yhteydessä. Kun korjaus on tehty, poista rivi.

| Korjaus | Kohde | Riski | Vaadittu validointi |
| --- | --- | --- | --- |
| Alasvedon 4 px:n marginaali suodatinrivillä. `.label-ja-alasveto` nostaa alasvedon muiden kenttien yläpuolelle, ja tarjoushinnat-pilotissa linjaus epäonnistuu. Rajattu vaihtoehto: `.ui-suodatinrivi .label-ja-alasveto { margin: 0 }`, joka ei vaikuta tuotantoon, koska `.ui-suodatinrivi` on vain uudessa järjestelmässä. | `styles.less` (`.label-ja-alasveto`), `yleiset.cljs` (`pudotusvalikko`) | Globaali muutos koskee noin 20 tuotantotiedostoa. Sivukohtaiset ylikirjoitukset (`yllapito_kustannukset_tyylit.less`, `tarkastukset.less`, `kulujenkirjaus.less`) voivat muuttua. | Ennen–jälkeen-kuvat 4–5 sivulta, esimerkiksi kulujenkirjaus, valinnat, kojelauta ja kululomake. Tarjoushinnat 1920 px ja 800 px leveydellä. |
| `:vayla-tyyli?` ei vaikuta kenttätyyppeihin `:email` ja `:text`, joten niiden input ja textarea jäävät ilman Väylä-luokkia (`form-control` vain `lomake?`-tilassa). Sähköpostin ja tekstialueen simulaattorikortit eivät siksi näytä Väylä-tyyliä. | `kentat.cljs` | Tyyli muuttuu kaikissa näiden tyyppien tuotantokentissä. | Selainpassi sähköposti-, tekstikenttä- ja tekstialuekäyttöpaikoissa. Tyyppitesti, joka varmistaa, että jokainen kenttätyyppi saa Väylä-luokat. |
| `tee-kentta` ei tue `aria-describedby`- eikä `aria-invalid`-attribuutteja. Shared `tee-kentta :text` katkaisee muutokset oletuksena 256 merkkiin eikä tue `:data-cy`-asetusta; `radio-group` ei tue `:data-cy`- eikä `:id`-asetusta. | `kentat.cljs` (`tee-kentta`) | Muutos koskee kenttien virheilmoituksia, joten käyttäytyminen voi muuttua. | Selainpassi virhetilassa ja saavutettavuustarkistus. |
| Tarjoushinnat-näkymän `urakka-haku-id` on render-aikainen `gensym`. | Tarjoushinnat-näkymä | Id ei ole vakaa, joten vakaa `data-cy`-ankkuri ja label-suhde eivät onnistu. | Selainpassi. |
| Liitteiden sijainti kululomakkeessa. | Kululomakkeen näkymä | Layoutpäätös, ei tekninen riski. | Päätös ennen toteutusta. |

## Selvittämättä

Lomakekomponenttien (esimerkiksi alasveto ja nappi) keskittäminen samalla
vaaka-layoutilla. Keskittämistä on testattu vain `sailio`-komponentilla
(`:keskita?`).
