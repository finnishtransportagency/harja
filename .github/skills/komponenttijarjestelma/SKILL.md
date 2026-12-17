---
name: komponenttijarjestelma
description: Käytä, kun rakennat Harjan näkymää yhteisillä komponenteilla tai muutat harja.ui.perus-komponentteja, rekisteriä, sanastoja, LESS-tyylejä, tarkastelusivua tai Sivusimulaattorin esimerkkejä.
---

# Komponenttijärjestelmä

## Aloita tästä

| Tarve | Rakenne |
| --- | --- |
| Sivun leveys ja sisäreunat | `sailio` |
| Otsikollinen sisältö | `osio` |
| Sisältö allekkain, rinnakkain tai sarakkeissa | `pino`, `vaaka` tai `ruudukko` |
| Lomake | `lomake`, kentille `kenttaryhma` ja painikkeille `toimintoryhma` |
| Suodatus ja listaus | `suodatinrivi` ja `perusgrid` |
| Yhteenveto | `kortti` ja `tietolista` |
| Palaute | Sivun sisällä `tilaviesti`, tilapäiseen ilmoitukseen `viesti` |

Tarkista [rekisteristä](../../../src/cljc/harja/ui/perus/rekisteri.cljc) tai komennolla
`lein design komponentit :id kortti` komponentin suositus, kutsuttava funktio, asetukset,
sallitut vanhemmat ja Bootstrap-riippuvuus. Ryhmän saa esimerkiksi komennolla
`lein design komponentit :ryhma lomakkeet`. Myös vanhassa nimiavaruudessa voi olla tuettu komponentti.

- **Tuotantonäkymä.** Käytä [README:n Hiccup-esimerkkiä](../../../src/cljc/harja/ui/perus/README.md#pienin-tuotantonäkymän-käyttöesimerkki)
  ja [yhteistä API:a](../../../src/cljc/harja/ui/perus.cljc). Pidä haut, käyttöoikeudet,
  Tuck-tapahtumat ja liiketoimintasäännöt näkymässä. Säilytä ne ulkoasua vaihtaessasi.
- **Sivusimulaattori.** Aloita lähimmästä [EDN-esimerkistä](../../../src/cljc/harja/ui/perus/esimerkkisivut/README.md).
  Esimerkki kuvaa rakennetta. Se ei sisällä suoritettavaa koodia, Hiccupia tai vapaita tyylejä.
  EDN-tiedostot luetaan käännösaikaan, joten pelkkä tiedoston tallennus ei aina päivitä selainta.
- **Design-JSON.** Tarkista [validaattorin ohje](design-dokumentin-validaattori.md).
  JSON tukee vain osaa simulaattorin komponenteista ja asetuksista.

## Komponentin kehittäminen

1. Etsi nykyiset käyttöpaikat. Tarkista, riittääkö yksi nykyisistä komponenteista tai niiden yhdistelmä.
   Vältä uuden yleiskomponentin tekemistä yhden näkymän erikoistapaukselle.
2. Kuvaa muutos rekisterissä. Määritä sallitut vanhemmat lapsikomponentin tiedoissa.
   Sallittujen lasten lista johdetaan niistä. Käytä yhteistä [asetusvalidointia](../../../src/cljc/harja/ui/perus/asetusvalidointi.cljc),
   esimerkiksi `(asetusvalidointi/varmista! :kortti asetukset)`. Älä kopioi sallittuja arvoja komponenttiin.
3. Lisää uusi toteutus [perus-hakemistoon](../../../src/cljc/harja/ui/perus/) ja julkaise se
   `harja.ui.perus`-nimiavaruudessa. Säilytä käytössä olevat kutsut, callbackien arvot ja DOM-tunnisteet.
   Johda kentän, otsikon, ohjeen ja virheen yhteydet vakaasta tunnisteesta. Välitä kentälle myös sen saamat ARIA-attribuutit.
4. Liitä esikatselu [tarkastelusivulle](../../../src/cljs/harja/views/hallinta/tyokalut/ui_komponenttien_tarkastelu/)
   yhdellä `register!`-kutsulla käyttäen rekisterin tunnusta.
   Lisää `:renderoi`, jos komponenttia voi käyttää simulaattorissa. Renderöijä luo paikallisen tilan
   ja callbackit. Välitä syötteestä vain sallitut asetukset. Tarkista `:data-cy`-vaatimus komponentin
   ja syötemuodon mukaan.
5. Lisää muutosta vastaava testi. Tarkista erityisesti asetuksen puuttuminen, virheellinen arvo
   ja tarvittaessa se, miten valinta tai muu tapahtuma välittyy näkymälle.

Pidä komponentin muuttaminen ja laaja Bootstrapin poisto erillään. Käytä tarkastelusivun
omissa kontrolleissa rekisteröityä komponenttia, kun se sopii tarpeeseen. Perustele tarvittava
HTML-poikkeus koodissa ja testaa sen toiminta. Vanhan komponentin esikatselu saa näyttää sen nykyisen toteutuksen.

## Välisääntö

Vanhempi määrää lasten välin `gap`-ominaisuudella. Valitse nimetty väli
[sanastosta](../../../src/cljc/harja/ui/perus/sanasto.cljc) ja käytä sisäreunoihin paddingia.
Älä lisää lapsen juureen ulkomarginaalia tai ylimääräistä elementtiä välin vuoksi.
Jos valinnainen sisältö puuttuu, jätä myös sen tyhjä kääre pois.

Käytä [komponenttien LESS-muuttujia](../../../dev-resources/less/komponentit/muuttujat.less)
ja Väylän väri- ja typografiamäärittelyjä. Vältä näkymäkohtaista CSS:ää, joka riippuu
komponentin sisäisestä DOM-rakenteesta. Älä lisää suoraa Bootstrap-markupia uuteen näkymään.

## Lisää arvo tai sanasto

1. Muuta [sanastoa](../../../src/cljc/harja/ui/perus/sanasto.cljc). Asteikossa `:jarjestys`
   määrittää myös sallitut arvot. Muissa sanastoissa päivitä `:arvot`. Määritä uudelle sanastolle
   oletus ja omistaja. Käytä `:jaettu`-arvoa, kun merkitys on sama eri komponenteissa.
   Muuten käytä komponentin tunnusta ja aloita sanaston nimi sillä. `:legacy` on vanhoja sidontoja varten.
2. Sido komponentin asetus sanastoon rekisterissä. Käytä komponentissa `sanasto/luokka`-
   tai `sanasto/luokat`-funktiota. Käyttöpaikka antaa nimetyn arvon. Se ei valitse CSS-luokkaa suoraan.
3. Jos sanasto tuottaa CSS:ää, lisää arvolle luokka [sanaston LESS-tiedostoon](../../../dev-resources/less/komponentit/sanasto.less).
   Kirjaa luokan asettamat CSS-muuttujat `:kanavat`-joukkoon. Tarkista [kanavaeristys](../../../dev-resources/less/komponentit/kanavaeristys.less)
   uuden sidonnan yhteydessä. Komponentin juuressa `:where(...)` ja `initial` estävät vanhemman
   arvojen vuotamisen lapselle. Sisäelementit saavat periä oman komponenttinsa arvot.
   Renderöijän ratkaisema arvo, kuten ikoni, ei tarvitse LESS-luokkaa.
4. Jos arvo perustuu yhteiseen [tokeniin](../../../src/cljc/harja/ui/perus/tokenit.cljc),
   päivitä myös sen sidonta. Päivitä generoidut tiedostot alla olevilla komennoilla.

## Validointi

Valitse muutosta koskevat tarkistukset. [README](../../../src/cljc/harja/ui/perus/README.md)
kuvaa komponenttien vastuut ja komentojen paluuarvot.

| Muutos | Tarkistus |
| --- | --- |
| Komponentti tai rekisteri | `lein test harja.ui.perus-test harja.ui.perus.rekisteri-test harja.ui.perus.komponenttisopimus-test` |
| Sanasto tai tyylit | `npm run build-css` ja `lein test harja.ui.perus.sanasto-less-test harja.ui.perus.kanavaeristys-test harja.ui.perus.valit-test` |
| Simulaattori tai esimerkit | `lein test harja.ui.perus.simulaattori-test harja.ui.perus.esimerkkisivut-test harja.ui.perus.design-sopimus-test` |
| Katalogiin tai generoituun LESSiin vaikuttava muutos | `lein design generoi` ja `lein design generoi --tarkista` |

### Selainvalidointi

Avaa [UI-komponenttien tarkastelu](http://localhost:3000/#hallinta/hallinta-tyokalut/ui-komponenttien-tarkastelu?)
tai valitse Hallinnassa **Työkalut** ja **UI-komponenttien tarkastelu**.

- Tarkista tavallinen käyttö ja olennaiset poikkeustilat. Kokeile näppäimistöä, fokusta,
  virheilmoituksia, pitkää tekstiä ja kapeaa näyttöä.
- Mittaa näkyvien sisarusten väli `getBoundingClientRect()`-arvoista. Vertaa sitä selaimen
  laskemaan väliin. Tarkista myös, ettei piilotettu sisältö vie tilaa.
- Kun pilotti jäljittelee nykyistä näkymää, vertaa niitä samalla näytön leveydellä.
  Tarkista näkyvien kenttien leveydet ja rivitys, ryhmien rajat, otsikot, korostukset ja ikonit.
  Käytä vakaita `data-cy`-tunnisteita. Pelkkä vaakavierityksen puuttuminen ei vielä kerro,
  ovatko kentät oikeilla riveillä.
