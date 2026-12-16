# Design-dokumentin validaattorin käyttöohje

## Aineisto

Aloita generoidusta EDN-katalogista `resources/design-sopimus/katalogi.edn` ja tiketin briefistä.
Katalogi sisältää vain design-tuetut komponentit ja niiden design-asetukset,
sanastot ja tokenit. Tuotantometadata on rekisterissä, ei katalogissa. Kirjoita
dokumentti katalogin `formaattiversio`-arvolla. Dokumentin `sisaltotunniste` on
valinnainen vihje, joka lasketaan katalogin sisällöstä eikä sisälly katalogitiedostoon.
Nykyisen tunnisteen saa `lein design ero` -raportin kentästä
`sisaltotunniste.nykyinen`. Vanha `julkaisuversio` on valinnainen informatiivinen
kenttä, ei validointiportti.


## Dokumentti

Kirjoita UTF-8-koodattu EDN-tiedosto, jossa ovat `:formaattiversio` ja `:puu`. Versio on `"1.0.0"`; sanastoarvot ovat keywordeja ja tekstit merkkijonoja. Kokonaislukujen on oltava välillä -9007199254740991–9007199254740991, jotta ne säilyvät samoina myös JavaScriptissä. Desimaaliluvun on oltava äärellinen; sen tarkkuus määräytyy liukulukuesityksen mukaan:

```edn
{:formaattiversio "1.0.0"
 :puu [{:komponentti :pino
        :asetukset {:vali :keski}
        :lapset [{:komponentti :laatikko
                  :asetukset {:data-cy "esimerkki"}}]}]}
```
Käytä komponenttien rekisteröityjä asetuksia ja nimettyjä arvoja; älä anna
vapaita CSS-mittoja. `data-cy`-ankkurit ovat vapaaehtoisia, mutta niiden pitää noudattaa
katalogin muotoa. Käytä katalogiin vietyjä komponentteja ja niiden design-asetuskuvauksen
mukaisia arvoja. Rekisterin tuotantoasetukset eivät sellaisenaan anna lupaa käyttää
asetuksia design-dokumentissa. Puuttuva tokenisidonta ei automaattisesti kiellä sanastoarvoa.
Sopimusero ei luokittele tuotantoasetusten muutoksia; ne tarkistetaan rekisterin
diffistä ja rekisterin sopimustestillä.

Muokkausgridin `rivit`-arvoissa jokaisella rivillä pitää olla yksilöllinen numeerinen
`id`. Sarakkeiden nimien on oltava yksilöllisiä, ja rivin muiden avainten ja arvojen
on vastattava määriteltyjä sarakkeita ja niiden tyyppejä.

Pudotusvalikon `:valinnat` on vektori, jonka alkiot ovat merkkijonoja tai karttoja
`{:arvo :tunnus :nimi "Nimi"}`. Kartan `:arvo` voi olla myös merkkijono tai numero.
`:valinta` voi olla jokin näistä alkioista. `:optiot`-kartassa sallitaan vain
`:data-cy`; tila ja callbackit ovat rendererin vastuulla. Katalogin tyyppi
`:yksi-naista` kertoo vaihtoehtoiset alkiotyypit `:vaihtoehdot`-vektorissa.

## Validointi ja virheen korjaus

Aja tiedostolle:

```bash
lein design validoi polku/design.edn
```

Voit antaa EDN-tekstin myös stdinistä:

```bash
cat polku/design.edn | lein design validoi -
```

Kelvollinen dokumentti tulostaa `OK`-kuittauksen stderriin ja palauttaa exit-koodin `0`. Stdout sisältää JSON-raportin, jonka `virheet`-taulukko on kelvolliselle dokumentille tyhjä.
Virheellinen dokumentti palauttaa exit-koodin `1`. Tulosteessa on yksi rivi virhettä
kohti: `koodi polku viesti Korjaus: ohje`. Käytä koodia ja dokumenttipolkua (esim. `/puu/0/asetukset/vali`)
virhekohdan paikantamiseen, korjaa ohjeen mukaisesti ja aja komento uudelleen. EDN-syntaksivirhe ja kielletty arvo ilmoitetaan koneellisella virhekoodilla; tarkka koodi määräytyy toteutuksessa.
Puuttuva tiedosto tai väärä käyttö palauttaa exit-koodin `2`.

Vanha `julkaisuversio` ei enää aiheuta `tuntematon-julkaisuversio`-virhettä,
eikä kentän tai sisältötunnisteen vaihtaminen korjaa sisältövirheitä. Vertaa
vanhaa exportia nykyiseen sopimukseen alla kuvatulla erokomennolla, korjaa
validaattorin ilmoittamat virheet ja aja validointi uudelleen.

Vanhoja JSON-dokumentteja tai -katalogeja ei tueta; ne hylätään selvällä virheellä. CLI:n koneluettava virheraportti pysyy JSONina. Validointi tehdään runtime-validaattorilla; JSON Schemaa ei ole käytössä.
Komento ei kirjoita syötetiedostoa eikä kutsu design-sopimuksen generaattoria.
`lein design generoi --tarkista` tarkistaa vain generaattorin tuotokset, ei tätä dokumenttia.

## Vanhan designin päivitys

Oletuksena päivitä design uusimpaan sopimukseen, älä pyydä vanhan runtime-version
ylläpitoa. Säilytä tarkoitus, tekstit, lapsijärjestys ja `data-cy`-ankkurit;
perustele rakenteelliset muutokset ja raportoi myös ratkaisemattomat päätökset.

1. Hanki dokumenttiin kuuluva vanha export erikseen, esimerkiksi
   `git show <ref>:<EDN-katalogin-polku>`. Erokomento ei
   itse käytä Gitiä. Vie nykyinen sopimus `lein design katalogi` -komennolla
   tai tiedostoon komennolla `lein design katalogi nykyinen-katalogi.edn`.
2. Aja `lein design ero design.edn vanha-katalogi.edn`. `erot`
   kuvaa koko katalogia, `havainnot` dokumentin polkuja ja vaikutuksia. Tarkista
   vertailurajoitteet ja tunnisteiden yhteys ennen historiallisten vaikutusten
   tulkintaa. Vanha täysi EDN-katalogi ja tallennetun sisältötunnisteen sisältävä
   katalogi hylätään virheellä `vaara-formaatti`; käytä kavennettua katalogia.
   Yhteensopiva lisäys ei vaadi dokumentin muuttamista.
3. Jos snapshot puuttuu, aja `lein design ero design.edn`: saat
   nykyisen diagnostiikan, et historiaa. Jos korvaus on monitulkintainen, kysy
   päätöstä; älä poista sisältöä hiljaa tai valitse lähintä tokenia. Tuntematonta
   formaattia ei saa tulkita nykyiseksi pelkällä version vaihdolla: hanki
   formaatin kuvaus ja tarvittava muunnos ennen jatkamista.
4. Korjaa dokumentti, kirjaa perustelut ja ratkaisemattomat kohdat, validoi
   tavallisella CLI:llä ja tarkista sama EDN-dokumentti tuoreessa Sivusimulaattorissa.

## Esikatselu ja hyväksyntä

1. Avaa Harjassa **Hallinta → Työkalut → UI-komponenttien tarkastelu → Sivusimulaattori**.
2. Liitä sama, CLI:llä kelvolliseksi todettu EDN-dokumentti Sivusimulaattorin syötekenttään.
3. Varmista validointipaneelista, että virheitä ei ole, ja tarkista renderöity esikatselu.
4. Tallenna hyväksyntäpolulle komennon tuloste, exit-koodi ja esikatselun tila.

Ennen komponenttitukien tai muiden luokitteluun vaikuttavien muutosten tekemistä
toista alkuperäinen syöte komennolla ja kirjaa runtime-validaattorin `koodi` ja `polku`.
Jos alkuperäinen syöte puuttuu, muutosta ei tehdä; hanki ensin toistettava syöte.
