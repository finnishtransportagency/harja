# Komponenttijärjestelmä (`harja.ui.perus`)

Harjan uusi UI rakennetaan shared-komponenteista. Tämä dokumentti on
järjestelmän pysyvä sopimus ja review-portti. Se ei toista komponenttien
luetteloa tai branch- tai viipalekohtaista tilaa.

Komponentit, rekisteri ja simulaattori ovat tässä hakemistossa. Tarkastelusivu
löytyy sovelluksesta: Hallinta → Työkalut → "UI-komponenttien tarkastelu".

## Mistä tieto löytyy

| Kysymys | Lähde |
| --- | --- |
| Mikä komponentti valitaan ja miten sivu rakennetaan? | [Skillin](../../../../../.github/skills/komponenttijarjestelma/SKILL.md) "Aloita tästä" -taulukko |
| Komponentin public API, tila, suositus, Bootstrap-riippuvuus, vanhempisuhteet | `rekisteri.cljc` tai `lein komponenttirekisteri :id <id>`; suodatettu kysely palauttaa vain osuvat komponentit |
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
    [ui/pino {:vali :keski}
     [ui/kortti {:id "urakka-yhteenveto-tila"
                 :otsikko "Tila"}
      [:div (str "Toteumia: " (:toteumien-maara data))]]]]])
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

Shared-komponentit ovat nimiavaruuksia `harja.ui.perus.<ryhma>.<komponentti>`,
ja `harja.ui.perus` on niiden yhteinen facade. Älä sekoita sitä
`harja.ui.komponentti`-nimiavaruuteen (komponentin elinkaari, `komp/luo`), jota
käyttää yli 160 tiedostoa ja joka ei muutu tässä.

## Asetussopimus

Rekisterin `:asetukset` on ajettava totuuslähde. `sopimus.cljc` validoi sen
perusteella sekä komponenttien sisääntulon (`sopimus/varmista!`) että
simulaattorin EDN-puun, joten sama asetus ei ole kuvattu kahdessa paikassa.
Sopimusavaimet (`:tyyppi`, `:pakollinen?`, `:pakollinen-kun`, `:ei-tyhja?`,
`:sanasto`, `:avaimet`, `:alkio`) on kuvattu `rekisteri.cljc`:n ns-docstringissä.
`komponenttisopimus_test.clj` varmistaa, että jokainen rekisterin sallittu arvo
renderöityy ja että rekisterin ulkopuolinen tai väärätyyppinen asetus
hylätään. Uusi asetus lisätään ensin rekisteriin; komponentin `:or`-oletus
pidetään rekisterin `:oletus`-arvon mukaisena (tätä ei vielä testata).

## v1:n takuu

v1 takaa rekisteröidyn API:n, DOM-ankkurit, tarkastelukortin ja validointipolun
uusille käyttöpaikoille. Se ei takaa kaikkien legacy-komponenttien porttausta,
Bootstrapin poistoa tuotannosta tai kaikkien vanhojen komponenttien
saavutettavuussopimusta.

## Review-portti

Muutos hyväksytään, kun:

- muutos käsittelee yhden komponenttisopimuksen tai yhden tuotantokäyttöpaikan
- public API ja vastuunjako näkyvät rekisterissä ja tarkastelusivulla
- domain-tila pysyy näkymässä
- normaali- ja olennaiset rajatilat sekä saavutettavuusankkurit on validoitu
- rakennetestit (mukaan lukien `komponenttisopimus_test.clj`), editoridiagnostiikka ja tarvittava selainpassi ovat vihreitä
- uusi käyttöpaikka ei lisää suoraa Bootstrap-markupia.

## Rajauksen ulkopuolella

Olemassa olevien Bootstrap-käyttöpaikkojen yleinen porttaus, laaja
nimeämisremontti, tuotantokäyttöpaikan erillinen korjaus sekä
domain-kytkeytyvän komponentin arkkitehtuurimuutos vaativat oman muutoksensa.
Tuotantokomponentteja (`src/cljs/harja/ui/`, `src/cljs/harja/views/`) ei
muokata komponenttijärjestelmän muutoksen yhteydessä.

## Design-dokumentin CLI-validointi

Design-dokumentin voi validoida komennolla
`lein design-dokumentti <polku.json|->`. Komento käyttää samaa runtime-validaattoria
kuin Sivusimulaattori; osallistujan työvaiheet ja hyväksyntäpolku ovat
[validaattorin käyttöohjeessa](../../../../../.github/skills/komponenttijarjestelma/design-dokumentin-validaattori.md).
