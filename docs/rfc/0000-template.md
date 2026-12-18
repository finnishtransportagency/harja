# RFC: Muutoksen nimi

<!--
**TÄRKEÄ OHJE AGENTILLE:**
Kun käyttäjä pyytää luomaan, luonnostelemaan tai täyttämään RFC:n, tarkista ensin, löytyykö
`.github/agents/rfc-challenger.agent.md`. Jos et jo toimi `rfc-challenger`-agenttina, käynnistä se, jos käyttäjä
sen sallii. Muuten pyydä käyttäjää valitsemaan `rfc-challenger` itse. Jos agenttia ei löydy tai sitä ei voi valita,
kerro siitä ja auta kysymyksillä, mutta älä luonnostele RFC:tä tai muokkaa tiedostoja.
Noudata Challengerin haastattelu- ja hyväksyntäohjeita. Käyttäjä valitsee ratkaisun ja viimeistelee RFC:n itse.

* Kopioi tämä templaatti tiedostoksi `docs/rfc/NNNN-lyhyt-kuvaus.md`.
* Käytä seuraavaa vapaata nelinumeroista juoksevaa numeroa ja lisää sen jälkeen lyhyt RFC:n ideaa kuvaava nimi
(esim. `0001-lyhyt-kuvaus.md`).
* Kirjoita RFC aina suomeksi ja avaa sille oma uusi PR.
* Tavoittele korkeintaan yhtä sivua.
* Jaa luonnos ajoissa tiimille, kun idean suuntaa voi vielä muuttaa.
Keskustelkaa ongelmasta ja ratkaisusuunnasta ennen yksityiskohtaista suunnittelua tai toteutusta.
-->

## 1. Ongelma ja tavoite

<!-- 
* Mikä nykytilassa ei toimi, kenelle ja miksi asiaan kannattaa tarttua nyt? 
* Mistä tiedämme, että ongelma on ratkaistu?
-->

## 2. Ehdotus ja rajaukset

<!--
* Kuvaa ratkaisun pääidea muutamalla virkkeellä: mitä Harjan toiminnassa tai rakenteessa muuttuu ja miten se 
ratkaisee ongelman? 
* Nimeä olennaiset osat tai rajapinnat tarvittaessa.
* Mitä ei tässä ratkaista, minkä pitää säilyä ennallaan ja mitkä reunaehdot tai riippuvuudet
ohjaavat ratkaisua? 
* Jätä tarkat toteutusyksityiskohdat myöhempään suunnitteluun.
-->

## 3. Vaihtoehdot ja vertailu

<!--
* Kirjaa ehdotus ja aidosti harkitut vaihtoehdot, myös nykytilan säilyttäminen tai lykkäys,
jos ne ovat realistisia. 
* Vertaa niitä 1–2 virkkeellä per vaihtoehto samoilla ratkaisun kannalta olennaisilla kriteereillä (esim. yhteensopivuus, käyttöönoton riski, ylläpito).
* **Ratkaiseva ero:** Kirjaa konkreettinen syy, miksi vaihtoehtoa ehdotetaan, ei viedä eteenpäin tai lykätään.
* Jos arvio riippuu avoimesta oletuksesta, kirjaa mitä pitää varmistaa ennen valintaa.
* Jos vaihtoehto lykätään, kerro tarvittaessa, milloin tai millä ehdolla siihen palataan.

Kopioi alla oleva malli tämän kommentin ulkopuolelle kullekin vaihtoehdolle.
Kirjoita otsikkoon vain vaihtoehdon nimi. Merkitse tila tekstissä: ehdotettu, avoin,
valittu, ei valittu tai lykätty.

### Kertasiirtymä

**Tila:** Ei valittu. Kertasiirtymä välttäisi kahden rajapintaversion ylläpidon, mutta osaa integraatioista ei voida 
migratoida samassa julkaisussa, vaan ne pitää migratoida useammassa osassa.
-->

## 4. Vaikutukset ja riskit (Blast Radius)

### Keihin ja mihin muutos vaikuttaa?

<!--
* Nimeä olennaiset käyttäjäryhmät, Harjan osat tai integraatiot, joihin muutos vaikuttaa.
-->

### Mikä voi rikkoutua?

<!--
* Kuvaa, kuinka laaja vaikutus olisi ja miten olennaisimpia riskejä voi pienentää.
* Jos ratkaisussa käytetään tekoälyä, kuvaa miten sen riskit tai kustannukset voisivat muuttaa ajateltua ratkaisua, eli
esimerkiksi rajata tekoälyn käyttöä, johtaa toisen toteutustavan valintaan tai tekoälyn käytön kokonaan pois jättämiseen.
-->

## 5. Kysymykset tiimille

<!-- 
* Mihin kaipaat palautetta? 
* Mitkä oletukset tai avoimet kysymykset voivat vielä muuttaa suuntaa? 
-->

## 6. Tekoälyn suunniteltu käyttö (tarvittaessa)

<!--
* Kuvaa 1–2 virkkeellä, mihin tekoälyä aiotaan käyttää suunnittelussa tai toteutuksessa,
  jos sen rooli on merkittävä (esim. arkkitehtuuri, laajan moduulin toteutus tai migraatio).
  Muuten jätä osio pois.
* Toteutunut käyttö ja tehdyt tarkistukset kirjataan myöhemmin tarkempaan suunnitelmaan
  tai ADR:ään, jos sellainen tehdään.
-->

## Keskustelun lopputulos

<!--
* Täytä keskustelun jälkeen: Kerro hyvin lyhyesti mikä suunta lopulta valittiin ja mikä ratkaisi valinnan?
* Päivitä vaihtoehtojen tilat ja perustelut vertailuun (kohta 3), älä toista niitä tässä turhaan.
* Nosta esiin suunnittelua sitovat reunaehdot ja ennen toteutusta varmistettavat oletukset.
-->
