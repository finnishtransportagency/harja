const kelvollinenEdn = '{:formaattiversio "1.0.0" :puu [{:komponentti :pino :lapset [{:komponentti :nappi :asetukset {:teksti "Tallenna"}}]}]}';
const virheellinenEdn = '{:formaattiversio "1.0.0" :puu [{:komponentti :pino :lapset [{:komponentti :ei-tuettu}]}]}';
const testiprofiilit = {
  jvh: {
    headers: {
      OAM_REMOTE_USER: 'jvh',
      OAM_GROUPS: 'Jarjestelmavastaava',
      OAM_ORGANIZATION: 'Liikennevirasto',
      OAM_USER_FIRST_NAME: 'Jalmari',
      OAM_USER_LAST_NAME: 'Järjestelmävastuuhenkilö',
      OAM_USER_MAIL: 'jalmari@example.com',
      OAM_USER_MOBILE: '0400000000',
    },
  },
  ilmanJvhOikeutta: {
    headers: {
      OAM_REMOTE_USER: 'tero',
      OAM_GROUPS: 'ELY_Peruskayttaja',
      OAM_ORGANIZATION: 'Pohjois-Pohjanmaa',
      OAM_USER_FIRST_NAME: 'Tero',
      OAM_USER_LAST_NAME: 'Toripolliisi',
      OAM_USER_MAIL: 'tero.toripolliisi@example.com',
      OAM_USER_MOBILE: '0400000001',
    },
  },
};

function asetaTodennusHeaderit(testiprofiili, verkkovirheet = []) {
  const omaAlkupera = new URL(Cypress.config('baseUrl')).origin;
  cy.intercept({ url: `${omaAlkupera}/**`, middleware: true }, (pyynto) => {
    Object.entries(testiprofiili.headers).forEach(([avain, arvo]) => {
      pyynto.headers[avain.toLowerCase()] = arvo;
    });
    pyynto.on('response', (vastaus) => {
      if (vastaus.statusCode >= 400) {
        verkkovirheet.push(`${vastaus.statusCode} ${pyynto.url}`);
      }
    });
    pyynto.continue();
  });
}

function odotaKayttajaValmiiksi(testiprofiili) {
  cy.get('#kayttajatiedot-linkki')
    .should('contain', testiprofiili.headers.OAM_USER_FIRST_NAME);
}

function vieraileTarkastelussa(testiprofiili) {
  const verkkovirheet = [];
  asetaTodennusHeaderit(testiprofiili, verkkovirheet);
  cy.visit('/#hallinta/hallinta-tyokalut/ui-komponenttien-tarkastelu?', {
    headers: testiprofiili.headers,
    onBeforeLoad(win) {
      cy.stub(win.console, 'error').as('konsolivirhe');
    },
  });
  cy.get('#app').should(($app) => {
    expect($app.children(), 'sovellus on renderöity').to.have.length.greaterThan(0);
  });
  odotaKayttajaValmiiksi(testiprofiili);
  return verkkovirheet;
}

function varmistaLatausOnnistui(verkkovirheet) {
  cy.get('@konsolivirhe').should('not.have.been.called');
  cy.then(() => {
    expect(verkkovirheet, 'odottamattomat HTTP-virheet').to.deep.equal([]);
  });
}

function kirjoitaEdn(edn) {
  cy.get('[data-cy=ui-simulaattori-syote]')
    .clear()
    .type(edn, { parseSpecialCharSequences: false });
}

function korvaaEdnKerralla(edn) {
  cy.get('[data-cy=ui-simulaattori-syote]').then(($syote) => {
    const syote = $syote[0];
    const ikkuna = syote.ownerDocument.defaultView;
    const arvonAsetin = Object.getOwnPropertyDescriptor(ikkuna.HTMLTextAreaElement.prototype, 'value').set;
    arvonAsetin.call(syote, edn);
    syote.dispatchEvent(new ikkuna.Event('input', { bubbles: true }));
  });
}

function gridinEdn(rivimaara, sivukoko = 1, teksti = 'Rivi') {
  const rivit = Array.from({ length: rivimaara }, (_, indeksi) =>
    `{:id ${indeksi + 1} :nimi "${teksti} ${indeksi + 1}"}`).join(' ');
  return `{:formaattiversio "1.0.0" :puu [{:komponentti :perusgrid :asetukset {:sivuta ${sivukoko} :sarakkeet [{:nimi :nimi :otsikko "Nimi"}] :rivit [${rivit}]}}]}`;
}

function tarkistaKelvollinenEsikatselu() {
  cy.get('[data-cy=ui-simulaattori-validointi-tila]')
    .should('contain', 'Lähde on rakenteellisesti kelvollinen')
    .and('contain', 'Validointi ei takaa tuotantokäyttäytymistä');
  cy.get('[data-cy=ui-simulaattori-esikatselu-virhe]').should('not.exist');
  cy.get('[data-cy=ui-simulaattori-esikatselu]')
    .contains('button', 'Tallenna').should('be.visible');
}

function valitseEsimerkkisivu(nimi) {
  cy.get('[data-cy=ui-komponenttien-tarkastelu-esimerkkiluettelo]')
    .contains('button', nimi)
    .click();
  cy.get('[data-cy=ui-komponenttien-tarkastelu-esimerkkiluettelo]')
    .find('button[aria-pressed="true"]')
    .should('contain', nimi);
  cy.get('[data-cy=ui-simulaattori-esikatselu]')
    .should('be.visible');
}

function tarkistaAnkkurit(ankkurit) {
  ankkurit.forEach((ankkuri) => {
    cy.get(`[data-cy=${ankkuri}]`)
      .first()
      .scrollIntoView()
      .should('be.visible');
  });
}

function painaJaTarkistaValinta(valinta, teksti, vaylaTyyli = false) {
  if (vaylaTyyli) {
    cy.get(`${valinta}.select-default, ${valinta} .select-default`).should('be.visible');
  }
  cy.get(valinta).within(() => {
    cy.get('button').click();
    cy.contains('a', teksti).click();
    cy.get('button').should('contain', teksti);
    if (vaylaTyyli) {
      cy.get('button').click();
      cy.get('.listan-arvo-valittu').should('be.visible');
      cy.get('button').click();
    }
  });
}

function avaaTarkastelu(nakyma, visitOptions = {}) {
  const {
    profiili = testiprofiilit.jvh,
    headers,
    verkkovirheet = [],
    ...cypressOptions
  } = visitOptions;
  const aktiivinenProfiili = headers ? { headers } : profiili;
  asetaTodennusHeaderit(aktiivinenProfiili, verkkovirheet);
  cy.visit('/#hallinta/hallinta-tyokalut/ui-komponenttien-tarkastelu?', {
    ...cypressOptions,
    headers: headers || profiili.headers,
  });
  cy.get('#app').should(($app) => {
    expect($app.children(), 'sovellus on renderöity').to.have.length.greaterThan(0);
  });
  odotaKayttajaValmiiksi(aktiivinenProfiili);
  cy.get(`[data-cy=ui-komponenttien-tarkastelu-${nakyma}-valinta]`, { timeout: 120000 }).click();
}

describe('UI-komponenttien tarkastelun käyttöoikeudet', () => {
  it('näyttää sivun järjestelmävastaavalle ja seuraa suoraa reittiä ennen navigointia', () => {
    const verkkovirheet = vieraileTarkastelussa(testiprofiilit.jvh);
    cy.get('[data-cy=ui-komponenttien-tarkastelu-simulaattori-valinta]')
      .should('be.visible')
      .click();
    cy.get('[data-cy=ui-simulaattori-esikatselu]').should('be.visible');
    varmistaLatausOnnistui(verkkovirheet);
  });

  it('piilottaa tarkasteluvälilehden ja suoran reitin sisällön ilman JVH-oikeutta', () => {
    const verkkovirheet = vieraileTarkastelussa(testiprofiilit.ilmanJvhOikeutta);
    cy.get('[data-cy="tabs-taso2-UI-komponenttien tarkastelu"]').should('not.exist');
    cy.contains('a', 'Hallinta').should('not.exist');
    cy.contains('a', 'Urakat').should('be.visible');
    cy.get('[data-cy=ui-komponenttien-tarkastelu-sivu]').should('not.exist');
    cy.get('[data-cy=ui-komponenttien-tarkastelu-simulaattori-valinta]').should('not.exist');
    cy.contains('UI-komponenttien tarkastelu').should('not.exist');
    varmistaLatausOnnistui(verkkovirheet);
  });
});

describe('UI-komponenttien sanastot', () => {
  it('näyttää kortin ja laatikon sekä poistaa tiiviillä kortilla otsakkeen ja sisällön välin', () => {
    avaaTarkastelu('kortti');
    cy.get('[data-cy=ui-komponenttien-tarkastelu-kortti-variaatio]')
      .should('contain', 'Valitse sävy')
      .find('header').should('have.css', 'padding-bottom', '0px');
    cy.get('[data-cy=ui-komponenttien-tarkastelu-kortti-variaatio]')
      .find('.ui-kortti-sisalto').should('not.have.css', 'padding-top', '0px');
    cy.get('[data-cy=ui-variaatio-kortti-tiiviys]').contains('label', /^tiivis$/).click();
    cy.get('[data-cy=ui-komponenttien-tarkastelu-kortti-variaatio]')
      .find('.ui-kortti-sisalto').should('have.css', 'padding-top', '0px');
    cy.get('[data-cy=ui-variaatio-kortti-tiiviys]').contains('label', /^normaali$/).click();
    cy.get('[data-cy=ui-komponenttien-tarkastelu-kortti-variaatio]')
      .find('.ui-kortti-sisalto').should('not.have.css', 'padding-top', '0px');
    cy.get('[data-cy=ui-komponenttien-tarkastelu-laatikko-valinta]').click();
    cy.get('[data-cy=ui-komponenttien-tarkastelu-laatikko-variaatio]')
      .should('be.visible');
  });

  it('ryhmittelee sanastot omistajan ja käyttötarkoituksen mukaan myös haussa', () => {
    avaaTarkastelu('sanastot');

    cy.get('[data-cy=ui-sanastot-osio-yleiset-asettelu]')
      .should('contain', 'Asettelu ja välistys')
      .find('[data-cy=ui-sanasto-vali]').should('exist');
    cy.get('[data-cy=ui-sanastot-osio-komponentin-omat]')
      .contains('h3', 'Komponentin omat').should('have.text', 'Komponentin omat');
    cy.get('[data-cy=ui-sanastot-osio-komponentin-omat-asettelu]')
      .find('[data-cy=ui-sanasto-ruudukko-jako]').should('exist');
    cy.get('[data-cy=ui-sanastot-osio-legacy-muoto]')
      .find('[data-cy=ui-sanasto-nappivariantti]').should('exist');

    // Haulla "sävy" pitää löytää :savy, vaikka avaimessa ei ole ääkkösiä
    cy.get('[data-cy=ui-sanastot-haku]').find('input').type('sävy');
    cy.get('[data-cy=ui-sanasto-savy]').should('exist');
    cy.get('[data-cy=ui-sanastot-haku]').find('input').clear().type('ruudukko-jako');
    cy.get('[data-cy=ui-sanastot-tulosmaara]').should('contain', '1 sanasto');
    cy.get('[data-cy=ui-sanastot-osio-komponentin-omat-asettelu]')
      .find('[data-cy=ui-sanasto-ruudukko-jako]').should('exist');
    cy.get('[data-cy=ui-sanastot-osio-yleiset]').should('not.exist');
    cy.get('[data-cy=ui-sanastot-osio-legacy]').should('not.exist');

    cy.get('[data-cy=ui-sanastot-haku]').find('input').clear().type('ei-osumia');
    cy.get('[data-cy=ui-sanastot-ei-osumia]').should('be.visible');
    cy.get('[data-cy=ui-sanastot-haku-tyhjenna]').click();
    cy.get('[data-cy=ui-sanasto-vali]').should('exist');
  });
});

describe('UI-komponenttien sivusimulaattori', () => {
  const verkkovirheet = [];

  beforeEach(() => {
    verkkovirheet.length = 0;

    avaaTarkastelu('simulaattori', {
      profiili: testiprofiilit.jvh,
      verkkovirheet,
      onBeforeLoad(win) {
        cy.stub(win.console, 'error').as('konsolivirhe');
      },
    });
  });

  afterEach(() => {
    cy.get('@konsolivirhe').should('not.have.been.called');
    cy.then(() => {
      expect(verkkovirheet, 'odottamattomat HTTP-virheet').to.deep.equal([]);
    });
  });

  it('säilyttää valinnan siirryttäessä omaan sisältöön', () => {
    valitseEsimerkkisivu('Lomake: valinta ja tallennus');
    korvaaEdnKerralla(`{:formaattiversio "1.0.0" :puu [{:komponentti :pino :lapset [
      {:komponentti :livi-pudotusvalikko :asetukset {:otsikko "Valinta"
       :valinnat [{:arvo :a :nimi "A"} {:arvo :b :nimi "B"} {:arvo :c :nimi "C"}]
       :valinta {:arvo :a :nimi "A"} :optiot {:data-cy "oma-valinta"}}}]}]}`);
    painaJaTarkistaValinta('[data-cy=oma-valinta]', 'C');
    valitseEsimerkkisivu('Muokkaa omaa lähdettä (EDN)');
    cy.get('[data-cy=oma-valinta]').find('button').should('contain', 'C');
  });

  it('antaa kenttäryhmille yksilölliset ja toimivat saavutettavuustunnisteet', () => {
    korvaaEdnKerralla(`{:formaattiversio "1.0.0" :puu [{:komponentti :pino :lapset [
      {:komponentti :kenttaryhma :asetukset {:otsikko "A" :ohje "Ohje A"} :lapset [{:komponentti :tekstikentta}]}
      {:komponentti :kenttaryhma :asetukset {:otsikko "B" :ohje "Ohje B"} :lapset [{:komponentti :tekstikentta}]}]}]}`);
    const tunnisteet = [];
    ['0-0', '0-1'].forEach((polku) => {
      cy.get(`[data-cy=ui-simulaattori-kenttaryhma-${polku}]`).should('be.visible').should(($ryhma) => {
        const $input = $ryhma.find('input');
        const id = $input.attr('id');
        const ohje = $input.attr('aria-describedby');
        expect(id).to.be.a('string').and.not.be.empty;
        expect(ohje).to.be.a('string').and.not.be.empty;
        expect($ryhma.find('label').attr('for')).to.equal(id);
        expect($ryhma.find('[id]').toArray().some((elementti) => elementti.id === ohje)).to.equal(true);
      }).then(($ryhma) => {
        const $input = $ryhma.find('input');
        tunnisteet.push([$input.attr('id'), $input.attr('aria-describedby')]);
      });
    });
    cy.then(() => {
      expect(new Set(tunnisteet.map(([id]) => id)).size).to.equal(2);
      expect(new Set(tunnisteet.map(([, ohje]) => ohje)).size).to.equal(2);
    });
  });

  it('antaa vanhan dokumentin lomakkeille yksilölliset tunnisteet', () => {
    korvaaEdnKerralla(`{:formaattiversio "1.0.0" :puu [{:komponentti :pino :lapset [
      {:komponentti :lomake :asetukset {:otsikko "A"} :lapset [
        {:komponentti :kenttaryhma :asetukset {:otsikko "Kenttä A" :ohje "Ohje A"} :lapset [{:komponentti :tekstikentta}]}]}
      {:komponentti :lomake :asetukset {:otsikko "B"} :lapset [
        {:komponentti :kenttaryhma :asetukset {:otsikko "Kenttä B" :ohje "Ohje B"} :lapset [{:komponentti :tekstikentta}]}]}]}]}`);
    const tunnisteet = [];
    ['0-0', '0-1'].forEach((polku) => {
      cy.get(`[data-cy=ui-simulaattori-lomake-${polku}]`).should('be.visible').should(($lomake) => {
        expect($lomake.attr('id')).to.be.a('string').and.not.be.empty;
        const otsikko = $lomake.attr('aria-labelledby');
        expect(otsikko).to.be.a('string').and.not.be.empty;
        expect($lomake.find('[id]').toArray().some((elementti) => elementti.id === otsikko)).to.equal(true);
      }).then(($lomake) => {
        tunnisteet.push([$lomake.attr('id'), $lomake.attr('aria-labelledby')]);
      });
      cy.get(`[data-cy=ui-simulaattori-kenttaryhma-${polku}-0]`).should('be.visible');
    });
    cy.then(() => {
      expect(new Set(tunnisteet.map(([id]) => id)).size).to.equal(2);
      expect(new Set(tunnisteet.map(([, otsikko]) => otsikko)).size).to.equal(2);
    });
  });

  it('säilyttää valinnan EDN:n muotoilussa ja palauttaa muuttuneen alkuarvon', () => {
    const edn = (alkuarvo) => `{:formaattiversio "1.0.0" :puu [{:komponentti :pino :lapset [
      {:komponentti :livi-pudotusvalikko :asetukset {:otsikko "Valinta"
       :valinnat [{:arvo :a :nimi "A"} {:arvo :b :nimi "B"} {:arvo :c :nimi "C"}]
       :valinta {:arvo :${alkuarvo} :nimi "${alkuarvo.toUpperCase()}"} :optiot {:data-cy "testi-valinta"}}}]}]}`;
    valitseEsimerkkisivu('Muokkaa omaa lähdettä (EDN)');
    korvaaEdnKerralla(edn('a'));
    cy.get('[data-cy=testi-valinta]').should('contain', 'A');
    painaJaTarkistaValinta('[data-cy=testi-valinta]', 'C');
    korvaaEdnKerralla(`\n${edn('a')}\n`);
    cy.get('[data-cy=testi-valinta]').should('contain', 'C');
    korvaaEdnKerralla(edn('b'));
    cy.get('[data-cy=testi-valinta]').should('contain', 'B');
  });

  it('nollaa esimerkin tilan toiseen esimerkkiin siirryttäessä', () => {
    valitseEsimerkkisivu('Napit ja kentät');
    cy.get('[data-cy=ui-simulaattori-valintaruutu]').find('input').check().should('be.checked');
    valitseEsimerkkisivu('Lomake: valinta ja tallennus');
    valitseEsimerkkisivu('Napit ja kentät');
    cy.get('[data-cy=ui-simulaattori-valintaruutu]').find('input').should('not.be.checked');
  });

  it('validoi kelvollisen lähteen, hylkää virheellisen ja renderöi korjatun lähteen', () => {
    kirjoitaEdn(kelvollinenEdn);
    tarkistaKelvollinenEsikatselu();
    cy.get('[data-cy=ui-simulaattori-lahde]').contains('label', 'EDN-lähde').should('be.visible');
    cy.get('[data-cy=ui-simulaattori-formaatti-json]').should('not.exist');
    cy.get('[data-cy=ui-simulaattori-puu]').should('contain', 'pino').and('contain', 'nappi');

    kirjoitaEdn(virheellinenEdn);
    cy.get('[data-cy=ui-simulaattori-validointi]')
      .should('contain', 'Validointi epäonnistui')
      .and('contain', 'tuntematon-komponentti /puu/0/lapset/0/komponentti');
    cy.get('[data-cy=ui-simulaattori-esikatselu-virhe]')
      .should('contain', 'Esikatselua ei renderöidä');
    cy.get('[data-cy=ui-simulaattori-esikatselu]').contains('button', 'Tallenna').should('not.exist');
    cy.get('[data-cy=ui-simulaattori-puu]').should('not.exist');

    kirjoitaEdn('{:formaattiversio "1.0.0" :puu [');
    cy.get('[data-cy=ui-simulaattori-validointi]').should('contain', 'syntaksi');
    cy.get('[data-cy=ui-simulaattori-esikatselu-virhe]').should('be.visible');

    kirjoitaEdn(kelvollinenEdn);
    tarkistaKelvollinenEsikatselu();
    cy.get('[data-cy=ui-simulaattori-nappi]').click();
    cy.get('[data-cy=ui-simulaattori-tila]')
      .should('contain', 'Muutokset ovat päivittyneet esikatseluun');
  });

  it('näyttää liitekomponentin design-tuen varoituksen myös esimerkin palautuksen jälkeen', () => {
    const tarkistaLiitevaroitus = () => {
      cy.get('[data-cy=ui-simulaattori-syote]')
        .invoke('val').should('contain', ':formaattiversio').and('contain', ':liitteet');
      cy.get('[data-cy=ui-simulaattori-validointi-tila]')
        .should('contain', 'Lähde on rakenteellisesti kelvollinen');
      cy.get('[data-cy=ui-simulaattori-varoitukset]')
        .should('contain', 'ei-design-tukea').and('contain', ':liitteet');
      cy.get('[data-cy=ui-simulaattori-esikatselu]').should('be.visible');
      cy.get('[data-cy=ui-simulaattori-esikatselu-virhe]').should('not.exist');
    };

    valitseEsimerkkisivu('Pilotti: kulujen kirjaus');
    tarkistaLiitevaroitus();
    kirjoitaEdn(kelvollinenEdn);
    tarkistaKelvollinenEsikatselu();
    cy.get('[data-cy=ui-simulaattori-palauta]').click();
    tarkistaLiitevaroitus();
  });

  it('renderöi simulaattorin kortin tiiviillä asetuksella', () => {
    cy.get('[data-cy=ui-simulaattori-syote]').clear().type(
      '{:formaattiversio "1.0.0" :puu [{:komponentti :pino :asetukset {:data-cy "test-pino"} :lapset [{:komponentti :kortti :asetukset {:data-cy "test-kortti" :otsikko "Testikortti" :tiiviys :tiivis}}]}]}',
      { parseSpecialCharSequences: false },
    );
    cy.get('[data-cy=ui-simulaattori-validointi-tila]')
      .should('contain', 'Lähde on rakenteellisesti kelvollinen');
    cy.get('[data-cy="test-kortti"]')
      .find('.ui-kortti-sisalto')
      .should('have.css', 'padding-top', '0px');
  });

  it('näyttää riskit vain numerokentän ja sivutetun gridin esikatselussa', () => {
    kirjoitaEdn('{:formaattiversio "1.0.0" :puu [{:komponentti :pino :lapset [{:komponentti :numerokentta :asetukset {:desimaalien-maara 2}}]}]}');
    cy.get('[data-cy=ui-simulaattori-varoitukset]')
      .should('contain', 'Numerokentän näytetty arvo voi poiketa syötetystä arvosta')
      .and('not.contain', 'Sivutetun gridin');

    kirjoitaEdn('{:formaattiversio "1.0.0" :puu [{:komponentti :perusgrid :asetukset {:sivuta 1 :sarakkeet [{:nimi :nimi :otsikko "Nimi"}] :rivit [{:id 1 :nimi "Rivi"}]}}]}');
    cy.get('[data-cy=ui-simulaattori-varoitukset]')
      .should('contain', 'Sivutetun gridin muuttuva data voi aiheuttaa virheen tuotantokäytössä')
      .and('not.contain', 'Numerokentän');

    kirjoitaEdn(kelvollinenEdn);
    tarkistaKelvollinenEsikatselu();
    cy.get('[data-cy=ui-simulaattori-varoitukset]').should('not.exist');
  });

  it('näyttää gridin otsikko- ja yhteenvetorivit esimerkeissä', () => {
    valitseEsimerkkisivu('Pilotti: lupaukset');
    cy.get('[data-cy=ui-simulaattori-esikatselu]')
      .should('contain', 'Liukkaudentorjunta')
      .and('contain', 'Talvisuunnitelma')
      .and('contain', 'Hionta käynnistyy tavoiteajassa');

    valitseEsimerkkisivu('Pilotti: urakoiden tilanne');
    cy.get('[data-cy=ui-simulaattori-esikatselu]').should('contain', 'Rovaniemen MHU');
    cy.get('[data-cy=ui-simulaattori-perusgrid] [data-cy=perusgrid-sivutus]')
      .first().contains('Seuraava').click();
    cy.get('[data-cy=ui-simulaattori-esikatselu]')
      .should('contain', 'Kuopion MHU')
      .and('contain', 'Yhteensä');
    cy.get('[data-cy=ui-simulaattori-validointi-tila]')
      .should('contain', 'Lähde on rakenteellisesti kelvollinen');
  });

  it('näyttää sivutetun gridin, kun sen data ja sivukoko muuttuvat', () => {
    let alkuperainenGrid;
    korvaaEdnKerralla(gridinEdn(40));
    cy.get('[data-cy=ui-simulaattori-perusgrid]').contains('Rivi 1').should('be.visible');
    cy.get('[data-cy=ui-simulaattori-perusgrid]').then(($grid) => {
      alkuperainenGrid = $grid[0];
    });
    cy.get('[data-cy=ui-simulaattori-perusgrid] [data-cy=perusgrid-sivutus]')
      .first().contains('20').click();
    cy.get('[data-cy=ui-simulaattori-perusgrid]').contains('Rivi 39').should('be.visible');

    korvaaEdnKerralla(gridinEdn(30));
    cy.get('[data-cy=ui-simulaattori-perusgrid]').should(($grid) => {
      expect($grid[0]).to.equal(alkuperainenGrid);
    }).contains('Rivi 1').should('be.visible');
    cy.get('[data-cy=ui-simulaattori-perusgrid] [data-cy=perusgrid-sivutus]')
      .first().contains('2').click();
    cy.get('[data-cy=ui-simulaattori-perusgrid]').contains('Rivi 3').should('be.visible');

    korvaaEdnKerralla(gridinEdn(30, 1, 'Muokattu'));
    cy.get('[data-cy=ui-simulaattori-perusgrid]').contains('Muokattu 3').should('be.visible');
    korvaaEdnKerralla(gridinEdn(30, 2, 'Muokattu'));
    cy.get('[data-cy=ui-simulaattori-perusgrid]').contains('Muokattu 1').should('be.visible');
    korvaaEdnKerralla(gridinEdn(0, 2));
    cy.get('[data-cy=ui-simulaattori-perusgrid]').contains('Ei rivejä.').should('be.visible');
    korvaaEdnKerralla(gridinEdn(1, 2));
    cy.get('[data-cy=ui-simulaattori-perusgrid]').contains('Rivi 1').should('be.visible');
  });

  it('säilyttää esikatselun koko leveässä tilassa ja palatessa', () => {
    kirjoitaEdn(kelvollinenEdn);
    tarkistaKelvollinenEsikatselu();
    cy.get('[data-cy=ui-simulaattori-koko-levea]').click();
    cy.get('[data-cy=ui-simulaattori-koko-levea]').should('have.attr', 'aria-pressed', 'true');
    cy.get('body').should(($sivu) => {
      expect($sivu.find('[data-cy=ui-komponenttien-tarkastelu-esimerkkiluettelo]:visible')).to.have.length(0);
    });
    cy.get('[data-cy=ui-simulaattori-lahde]').should('not.exist');
    tarkistaKelvollinenEsikatselu();
    cy.get('[data-cy=ui-simulaattori-koko-levea]').click();
    cy.get('[data-cy=ui-simulaattori-koko-levea]').should('have.attr', 'aria-pressed', 'false');
    cy.get('[data-cy=ui-komponenttien-tarkastelu-esimerkkiluettelo]').should('be.visible');
    cy.get('[data-cy=ui-simulaattori-syote]').should('have.value', kelvollinenEdn);
    tarkistaKelvollinenEsikatselu();
  });

  it('vaihtaa sivutilaa kelvollisessa esikatselussa ja palaa normaaliin', () => {
    kirjoitaEdn(kelvollinenEdn);
    tarkistaKelvollinenEsikatselu();
    [
      ['Lataus', 'lataus', 'Ladataan sivua'],
      ['Tyhjä', 'tyhja', 'Sivulla ei ole tuloksia'],
      ['Virhe', 'virhe', 'Sivun lataus epäonnistui'],
      ['Ei oikeutta', 'ei-oikeutta', 'Ei käyttöoikeutta'],
    ].forEach(([nimi, id, viesti]) => {
      cy.get('[data-cy=ui-simulaattori-sivutila]').contains('label', nimi).click();
      cy.get('[data-cy=ui-simulaattori-sivutila-' + id + ']').should('contain', viesti);
      cy.get('[data-cy=ui-simulaattori-esikatselu]').contains('button', 'Tallenna').should('not.exist');
    });
    cy.get('[data-cy=ui-simulaattori-sivutila]').contains('label', 'Normaali').click();
    tarkistaKelvollinenEsikatselu();
  });

  it('käyttää listan suodattimia ja lajittelee taulukon', () => {
    valitseEsimerkkisivu('Listaussivu: suodattimet ja taulukko');

    tarkistaAnkkurit([
      'ui-simulaattori-pino',
      'ui-simulaattori-suodatinrivi',
      'ui-simulaattori-hoitokausi',
      'ui-simulaattori-livi-pudotusvalikko',
      'ui-simulaattori-nappi',
      'ui-simulaattori-perusgrid',
    ]);

    cy.get('[data-cy=ui-simulaattori-nappi]').click();
    cy.get('[data-cy=ui-simulaattori-tila]')
      .should('contain', 'Muutokset ovat päivittyneet esikatseluun');

    painaJaTarkistaValinta('[data-cy=ui-simulaattori-livi-pudotusvalikko]', 'Raportit', true);

    cy.get('[data-cy=ui-simulaattori-hoitokausi]').within(() => {
      cy.get('button').click();
      cy.get('li a').first().click();
    });

    cy.get('[data-cy=ui-simulaattori-perusgrid]')
      .find('th')
      .contains('Nimi')
      .click();
  });

  it('valitsee urakkatyypin ja tallentaa lomakkeen', () => {
    valitseEsimerkkisivu('Lomake: valinta ja tallennus');
    tarkistaAnkkurit([
      'ui-simulaattori-lomake-perus',
      'ui-simulaattori-lomake-tyyppi',
      'ui-simulaattori-nappi',
    ]);
    painaJaTarkistaValinta('[data-cy=ui-simulaattori-lomake-tyyppi]', 'Päällyste', true);
    cy.get('[data-cy=ui-simulaattori-nappi]').click();
    cy.get('[data-cy=ui-simulaattori-tila]')
      .should('contain', 'Muutokset ovat päivittyneet esikatseluun');
  });

  it('käyttää nappeja ja vaihtaa eri valikoiden arvoja', () => {
    valitseEsimerkkisivu('Napit ja kentät');
    tarkistaAnkkurit([
      'ui-simulaattori-pino',
      'ui-simulaattori-toimintoryhma',
      'nappi-ensisijainen',
      'ui-simulaattori-linkki',
      'ui-simulaattori-ikoni-ja-teksti',
      'ui-simulaattori-napit-ja-kentat-lomake',
      'ui-simulaattori-tekstikentta',
      'ui-simulaattori-valintaruutu',
      'ui-simulaattori-nappi-valinta-tyyppi',
      'ui-simulaattori-nappi-valinta-toinen',
      'ui-simulaattori-info-laatikko',
    ]);

    cy.get('[data-cy=nappi-ensisijainen]').click();
    cy.get('[data-cy=ui-simulaattori-linkki]').contains('a', 'Linkki').click();
    cy.get('[data-cy=ui-simulaattori-linkki]').should('contain', 'Klikkauksia: 1');
    cy.get('[data-cy=ui-simulaattori-tekstikentta]').find('input').type('Testi');
    cy.get('[data-cy=ui-simulaattori-valintaruutu]').find('input').check();

    painaJaTarkistaValinta('[data-cy=ui-simulaattori-nappi-valinta-tyyppi]', 'Päällyste', true);
    painaJaTarkistaValinta('[data-cy=ui-simulaattori-nappi-valinta-toinen]', 'B', true);
  });

  it('muokkaa kenttiä ja vaihtaa välilehteä', () => {
    // Renderöijien kattavuus -esimerkissä on myös komponentteja, joita EDN-editori ei tue
    korvaaEdnKerralla(`{:formaattiversio "1.0.0"
      :puu [{:komponentti :lomake :asetukset {:data-cy "test-lomake"}
             :lapset [{:komponentti :kenttaryhma :asetukset {:otsikko "Nimi" :data-cy "test-nimi"}
                       :lapset [{:komponentti :tekstikentta}]}
                      {:komponentti :kenttaryhma :asetukset {:otsikko "Määrä" :data-cy "test-maara"}
                       :lapset [{:komponentti :numerokentta}]}]}
            {:komponentti :muokkausgrid
             :asetukset {:voi-muokata? true
                         :sarakkeet [{:otsikko "Nimi" :nimi :nimi :tyyppi :string}]
                         :rivit [{:id 1 :nimi "Sorastus"}]}}
            {:komponentti :tabs
             :asetukset {:valilehdet [{:otsikko "Perustiedot" :teksti "Perustietojen sisältö"}
                                      {:otsikko "Historia" :teksti "Historian sisältö"}]}}]}`);
    cy.get('[data-cy=test-nimi]').find('input').type('Harja');
    cy.get('[data-cy=ui-simulaattori-numerokentta]').find('input').type('12');
    cy.get('[data-cy=ui-simulaattori-muokkausgrid]')
      .find('input')
      .first()
      .should('have.value', 'Sorastus')
      .clear()
      .type('Hiekoitus');

    cy.get('[data-cy=ui-simulaattori-tabs]').contains('a', 'Historia').click();
    cy.get('[data-cy=ui-simulaattori-tabs]').should('contain', 'Historian sisältö');
  });

  it('vaihtaa tilaviestistä tyhjään välilehtilistaan', () => {
    valitseEsimerkkisivu('Tilaviestit ja toiminnot');
    cy.get('[data-cy=ui-simulaattori-esikatselu]').find('[role=alert]').should('exist');

    tarkistaAnkkurit([
      'ui-simulaattori-pino',
      'ui-simulaattori-tilaviesti',
      'ui-simulaattori-toimintoryhma',
      'ui-simulaattori-nappi',
    ]);

    cy.get('[data-cy=ui-simulaattori-nappi]').click();
    cy.get('[data-cy=ui-simulaattori-tila]')
      .should('contain', 'Muutokset ovat päivittyneet esikatseluun');

    kirjoitaEdn('{:formaattiversio "1.0.0" :puu [{:komponentti :tabs :asetukset {:valilehdet []}}]}');

    cy.get('[data-cy=ui-simulaattori-tabs]').should('contain', 'Ei välilehtiä.');
    cy.get('[data-cy=ui-simulaattori-esikatselu]').find('[role=alert]').should('not.exist');
  });
});
