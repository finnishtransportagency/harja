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

function avaaTarkastelu(nakyma) {
  cy.visit('/#hallinta/hallinta-tyokalut/ui-komponenttien-tarkastelu?');
  cy.get(`[data-cy=ui-komponenttien-tarkastelu-${nakyma}-valinta]`, { timeout: 120000 }).click();
}

describe('UI-komponenttien sanastot', () => {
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
    avaaTarkastelu('simulaattori');
    
    // Seurataan virheitä vasta tarkastelusivun avaamisen jälkeen
    cy.window().then((win) => cy.stub(win.console, 'error').as('konsolivirhe'));
    
    cy.intercept('/_/*', (pyynto) => {
      pyynto.on('response', (vastaus) => {
        if (vastaus.statusCode >= 400) {
          verkkovirheet.push(`${vastaus.statusCode} ${pyynto.url}`);
        }
      });
    });
  });

  afterEach(() => {
    cy.get('@konsolivirhe').should('not.have.been.called');
    cy.then(() => {
      expect(verkkovirheet, 'odottamattomat HTTP-virheet').to.deep.equal([]);
    });
  });

  it('säilyttää oletuslomakkeen ja alkuperäisen lähteen vaihdettaessa EDN:stä JSONiin ja takaisin', () => {
      
    const syote = '[data-cy=ui-simulaattori-syote]';
    const lomake = '[data-cy=ui-simulaattori-lomake-perus]';
    
    cy.get(lomake).should('contain', 'Valitse urakkatyyppi');
    
    cy.get(syote).invoke('val').then((alkuperainenEdn) => {
      // Tarkista editorin sisältö, sillä pelkkä JSON-napin klikkaus ei takaa muunnosta
      cy.get('[data-cy=ui-simulaattori-formaatti-json]').click();
      cy.get('[data-cy=ui-simulaattori-formaatti-json]').should('have.attr', 'aria-pressed', 'true');
      
      cy.get(syote).invoke('val').should((json) => {
        expect(JSON.parse(json).puu[0].asetukset.otsikko).to.equal('Valitse urakkatyyppi');
      });
      cy.get('[data-cy=ui-simulaattori-validointi-tila]').should('be.visible');
      cy.get(lomake).should('contain', 'Valitse urakkatyyppi');
      
      painaJaTarkistaValinta('[data-cy=ui-simulaattori-lomake-tyyppi]', 'Päällyste', true);

      cy.get('[data-cy=ui-simulaattori-formaatti-edn]').click();
      cy.get('[data-cy=ui-simulaattori-formaatti-edn]').should('have.attr', 'aria-pressed', 'true');
      
      cy.get(syote).should('have.value', alkuperainenEdn);
      cy.get(lomake).should('contain', 'Valitse urakkatyyppi');
      
      // Paluu EDN-muotoon ei saa nollata valittua urakkatyyppiä
      cy.get('[data-cy=ui-simulaattori-lomake-tyyppi] button').should('contain', 'Päällyste');
    });
  });

  it('säilyttää EDN-lähteen, kun JSON ei tue kaikkia komponentteja', () => {
      
    valitseEsimerkkisivu('Pilotti: välikatselmus');
    const syote = '[data-cy=ui-simulaattori-syote]';
    
    cy.get(syote).invoke('val').then((edn) => {
      cy.get('[data-cy=ui-simulaattori-formaatti-json]').click();
      cy.get('[data-cy=ui-simulaattori-formaatti-edn]').should('have.attr', 'aria-pressed', 'true');
      cy.get(syote).should('have.value', edn);
      cy.contains('[role=alert]', 'Lähde säilyi ennallaan').should('be.visible');
    });
    
    // Tarkista myös, että kortin sisältö oikeasti katoaa näkyvistä
    cy.get('[data-cy=pilotti-valikatselmus-tavoitehinnan-muutokset-avauspainike]')
      .click().should('have.attr', 'aria-expanded', 'false')
      .invoke('attr', 'aria-controls').then((id) => cy.get(`#${id}`).should('not.be.visible'));
  });

  it('vaihtaa leveyttä ja käyttää listan suodattimia', () => {
    valitseEsimerkkisivu('Listaussivu: suodattimet ja taulukko');
    
    cy.get('[data-cy=ui-simulaattori-lahde]').should('be.visible');
    cy.get('[data-cy=ui-simulaattori-koko-levea]').click();
    cy.get('[data-cy=ui-komponenttien-tarkastelu-esimerkkiluettelo]').should('not.exist');
    cy.get('[data-cy=ui-simulaattori-lahde]').should('not.exist');
    cy.get('[data-cy=ui-simulaattori-koko-levea]').click();
    cy.get('[data-cy=ui-komponenttien-tarkastelu-esimerkkiluettelo]').should('be.visible');
    cy.get('[data-cy=ui-simulaattori-lahde]').should('be.visible');
    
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
    valitseEsimerkkisivu('Renderöijien kattavuus');
    tarkistaAnkkurit([
      'renderoijien-kattavuus-lomake',
      'renderoijien-kattavuus-nimi',
      'ui-simulaattori-suodatin',
      'ui-simulaattori-numerokentta',
      'ui-simulaattori-sahkopostikentta',
      'ui-simulaattori-puhelinkentta',
      'ui-simulaattori-raksiboksi',
      'ui-simulaattori-radiokentta',
      'ui-simulaattori-checkbox-ryhma',
      'ui-simulaattori-radio-group',
      'renderoijien-kattavuus-valinta',
      'ui-simulaattori-checkbox-pudotusvalikko',
      'ui-simulaattori-ajax-loader',
      'ui-simulaattori-vihje',
      'ui-simulaattori-tooltip',
      'ui-simulaattori-tila-indikaattori',
      'ui-simulaattori-tietoja',
      'ui-simulaattori-kaksi-palstaa-otsikkoja-ja-arvoja',
      'ui-simulaattori-taulukkotietonakyma',
      'ui-simulaattori-muokkausgrid',
      'ui-simulaattori-tabs',
      'ui-simulaattori-dropdown-panel',
      'ui-simulaattori-panel',
    ]);
    
    cy.get('[data-cy=renderoijien-kattavuus-nimi]').find('input').type('Harja');
    cy.get('[data-cy=ui-simulaattori-suodatin]').find('input').type('urakka');
    
    // Esimerkissä on kaksi numerokenttää, joten valitaan laskun määrän kenttä
    cy.get('[data-cy=renderoijien-kattavuus-maara]').find('input').type('12.5');
    cy.get('[data-cy=ui-simulaattori-sahkopostikentta]').find('input').type('user-1@example.invalid');
    cy.get('[data-cy=ui-simulaattori-puhelinkentta]').find('input').type('0401234567');
    cy.get('[data-cy=ui-simulaattori-raksiboksi]').find('input').check();
    cy.get('[data-cy=ui-simulaattori-radiokentta]').find('input').last().check();
    cy.get('[data-cy=ui-simulaattori-checkbox-ryhma]').find('input').last().check();
    cy.get('[data-cy=ui-simulaattori-radio-group]').contains('label', 'Raportti').click();
    
    painaJaTarkistaValinta('[data-cy=renderoijien-kattavuus-valinta]', 'Toinen');
    
    cy.get('[data-cy=ui-simulaattori-checkbox-pudotusvalikko]').within(() => {
      cy.get('button').click();
      cy.contains('label', 'Urakka B').click();
      cy.get('input').last().should('be.checked');
    });
    
    cy.get('[data-cy=ui-simulaattori-tooltip-kohde]').trigger('mouseover');
    cy.get('[data-cy=ui-simulaattori-muokkausgrid]')
      .find('input')
      .first()
      .should('have.value', 'Sorastus')
      .clear()
      .type('Hiekoitus');
    
    cy.get('[data-cy=ui-simulaattori-tabs]').contains('a', 'Historia').click();
    cy.get('[data-cy=ui-simulaattori-tabs]').should('contain', 'Historian sisältö');
    cy.get('[data-cy=ui-simulaattori-dropdown-panel]').find('h3').click();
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

    cy.get('[data-cy=ui-simulaattori-syote]')
      .clear()
      .type('[{:komponentti :tabs :asetukset {:valilehdet []}}]', {
        parseSpecialCharSequences: false,
      });
    
    cy.get('[data-cy=ui-simulaattori-tabs]').should('contain', 'Ei välilehtiä.');
    cy.get('[data-cy=ui-simulaattori-esikatselu]').find('[role=alert]').should('not.exist');
  });
});
