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
});
