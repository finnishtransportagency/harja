const oamHeaderit = {
  OAM_REMOTE_USER: 'jvh',
  OAM_GROUPS: 'Jarjestelmavastaava',
  OAM_ORGANIZATION: 'Liikennevirasto',
  OAM_GIVEN_NAME: 'Järjestelmä',
  OAM_FAMILY_NAME: 'Vastaava',
  OAM_EMAIL: 'jvh@example.invalid',
  OAM_USER_PHONE: '0400000000',
};

describe('UI-komponenttien sanastot', () => {
  it('näyttää kortin ja laatikon, kun sivusisennyksiä ei ole asetettu', () => {
    cy.intercept('**/*', (pyynto) => {
      if (pyynto.url.startsWith(Cypress.config('baseUrl'))) {
        Object.assign(pyynto.headers, oamHeaderit);
      }
    });
    cy.visit('/', { headers: oamHeaderit });
    cy.get('.ladataan-harjaa', { timeout: 120000 }).should('not.exist');
    cy.contains('a', 'Hallinta').click();
    cy.get('[data-cy="tabs-taso1-Tyokalut"]').click();
    cy.get('[data-cy="tabs-taso2-UI-komponenttien tarkastelu"]').click();

    cy.get('[data-cy=ui-komponenttien-tarkastelu-kortti-valinta]').click();
    cy.get('[data-cy=ui-komponenttien-tarkastelu-kortti-variaatio]')
      .should('contain', 'Valitse sävy')
      .find('header').should('have.css', 'padding-bottom', '0px');
    cy.get('[data-cy=ui-variaatio-kortti-alasisennys]').contains('label', /^suuri$/).click();
    cy.get('[data-cy=ui-komponenttien-tarkastelu-kortti-variaatio]')
      .find('header').should('have.css', 'padding-bottom', '24px');
    cy.get('[data-cy=ui-variaatio-kortti-alasisennys]').contains('label', /^ei asetettu$/).click();
    cy.get('[data-cy=ui-komponenttien-tarkastelu-kortti-variaatio]')
      .find('header').should('have.css', 'padding-bottom', '0px');
    cy.get('[data-cy=ui-komponenttien-tarkastelu-laatikko-valinta]').click();
    cy.get('[data-cy=ui-komponenttien-tarkastelu-laatikko-variaatio]')
      .should('be.visible');
  });

  it('ryhmittelee sanastot omistajan ja käyttötarkoituksen mukaan myös haussa', () => {
    cy.intercept('**/*', (pyynto) => {
      if (pyynto.url.startsWith(Cypress.config('baseUrl'))) {
        Object.assign(pyynto.headers, oamHeaderit);
      }
    });
    cy.visit('/', { headers: oamHeaderit });
    cy.get('.ladataan-harjaa', { timeout: 120000 }).should('not.exist');
    cy.contains('a', 'Hallinta').click();
    cy.get('[data-cy="tabs-taso1-Tyokalut"]').click();
    cy.get('[data-cy="tabs-taso2-UI-komponenttien tarkastelu"]').click();
    cy.get('[data-cy=ui-komponenttien-tarkastelu-sanastot-valinta]').click();

    cy.get('[data-cy=ui-sanastot-osio-yleiset-asettelu]')
      .should('contain', 'Asettelu ja välistys')
      .find('[data-cy=ui-sanasto-vali]').should('exist');
    cy.get('[data-cy=ui-sanastot-osio-komponentin-omat]')
      .contains('h3', 'Komponentin omat').should('have.text', 'Komponentin omat');
    cy.get('[data-cy=ui-sanastot-osio-komponentin-omat-asettelu]')
      .find('[data-cy=ui-sanasto-ruudukko-jako]').should('exist');
    cy.get('[data-cy=ui-sanastot-osio-legacy-muoto]')
      .find('[data-cy=ui-sanasto-nappivariantti]').should('exist');

    cy.get('[data-cy=ui-sanastot-haku]').find('input').type('ruudukko-jako');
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


  it('renderöi simulaattorin kortin sivukohtaisella alasisennyksellä', () => {
    cy.intercept('**/*', (pyynto) => {
      if (pyynto.url.startsWith(Cypress.config('baseUrl'))) {
        Object.assign(pyynto.headers, oamHeaderit);
      }
    });
    cy.visit('/', { headers: oamHeaderit });
    cy.get('.ladataan-harjaa', { timeout: 120000 }).should('not.exist');
    cy.contains('a', 'Hallinta').click();
    cy.get('[data-cy="tabs-taso1-Tyokalut"]').click();
    cy.get('[data-cy="tabs-taso2-UI-komponenttien tarkastelu"]').click();
    cy.get('[data-cy=ui-komponenttien-tarkastelu-sivu]', { timeout: 120000 })
      .should('be.visible');
    cy.get('[data-cy=ui-komponenttien-tarkastelu-simulaattori-valinta]').click();
    cy.get('[data-cy=ui-simulaattori-syote]').clear().type(
      '{:formaattiversio "1.0.0" :puu [{:komponentti :pino :asetukset {:data-cy "test-pino"} :lapset [{:komponentti :kortti :asetukset {:data-cy "test-kortti" :otsikko "Testikortti" :alasisennys :suuri}}]}]}',
      { parseSpecialCharSequences: false },
    );
    cy.get('[data-cy=ui-simulaattori-validointi-tila]')
      .should('contain', 'Lähde on rakenteellisesti kelvollinen');
    cy.get('[data-cy="test-kortti"]')
      .find('header')
      .should('have.css', 'padding-bottom', '24px');
  });

});
