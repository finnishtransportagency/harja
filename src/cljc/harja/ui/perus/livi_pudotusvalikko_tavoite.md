# Livi-pudotusvalikon tavoitesopimus

Tämä on `livi-pudotusvalikko`-komponentin tavoitesopimus myöhemmälle
porttausviipaleelle. Rekisteri omistaa komponentin nykyisen suosituksen,
Bootstrap-tilan, public API:n ja `:korvaa`-suhteet; niitä ei toisteta täällä.

## Vastuunjako

Käyttöpaikka omistaa arvon, vaihtoehdot, domain-rajoitukset, validoinnin,
näkyvät tekstit, disabloinnin ja tiedon valitusta vaihtoehdosta.

Komponentti omistaa triggerin, label-suhteen, popupin, fokuksen,
näppäimistövuorovaikutuksen, ARIA-suhteet ja valitun vaihtoehdon
tilaindikaation. Uusi käyttöpaikka antaa vakaan `:elementin-id`:n, josta
komponentti johtaa triggerin, popupin ja labelin id-suhteet.

Tilasiirtymien callbackit (`:auki-fn!` ja `:kiinni-fn!`) kuvaavat yhtä avaus-
tai sulkemistapahtumaa riippumatta siitä, tapahtuuko se hiirellä vai
näppäimistöllä. Ne eivät omista DOM- tai fokuslogiikkaa.

## Käyttöluokat

| Luokka | Sopimus |
| --- | --- |
| Yksinkertainen valinta | Yksi tekstiarvo. |
| Ryhmitelty valinta | Komponentti ylläpitää ryhmäotsikot ja järjestyksen. |
| Disabloitu vaihtoehto | Näppäimistö ohittaa vaihtoehdon. |
| Komponenttirivi | Sallittu rivikomponentti, mutta sama valinta- ja fokusmalli. |
| Monivalinta | Ei kuulu tähän komponenttiin; käytä checkbox-sopimusta. |
| Haku | Vaatii oman public API:n ja testinsä. |
| Action menu | Ei ole arvovalinta; vaatii oman komponentin. |

## Tavoite

- Triggerin saavutettava nimi tulee näkyvästä labelista.
- Trigger on select-only combobox, jolla on vakaat id:t, `aria-expanded`,
  `aria-controls` ja popup-suhde.
- Popup käyttää `listbox`-roolia, vaihtoehto `option`-roolia ja valittu
  vaihtoehto `aria-selected`-tilaa.
- Enter ja Space avaa tai sulkee triggerin.
- Nuolet avaavat listan ja siirtävät fokusta valittuun tai reunimmaiseen
  sallittuun vaihtoehtoon.
- Lista ohittaa disabloidut vaihtoehdot. Enter valitsee, Escape sulkee ja
  palauttaa fokuksen triggeriin.
- Tab sulkee listan viivyttämättä selaimen normaalia etenemistä.
- Ulkopuolinen klikkaus sulkee listan, mutta ei siirrä fokusta pois
  klikattavasta kohteesta.
- Hiirellä tai näppäimistöllä tehty valinta sulkee listan. Näppäimistövalinta
  palauttaa fokuksen triggeriin.
- Typeahead säilyttää vähintään nykyisen yhden merkin yhteensopivuuden.
  Useamman merkin jono ja aikakatkaisu päätetään erikseen acceptance
  criteriassa.

## Varmennus

Rekisteritesti tarkistaa komponentin käyttöpäätöksen ja korvaussuhteen.
Hiccup- tai rekisteritesti ei riitä todistamaan fokusta, näppäimistöä tai
ARIA-tiloja. Toteutusviipaleen selainpassi testaa triggerin, listan, optionin,
avaamisen, sulkemisen, nuolet, Enterin, Spacen, Tabin, Escapen, typeaheadin,
valinnan ja ulkopuolisen klikkauksen.

Nykyisen toteutuksen puuteluetteloa ei ylläpidetä tässä. Tavoitetta verrataan
toteutukseen hyväksymis- ja selainpassissa muutoshetkellä.
