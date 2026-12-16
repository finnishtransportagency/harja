const verkkovirheet = [];
const oamHeaderit = {
  OAM_REMOTE_USER: 'jvh',
  OAM_GROUPS: 'Jarjestelmavastaava',
  OAM_ORGANIZATION: 'Liikennevirasto',
  OAM_GIVEN_NAME: 'Järjestelmä',
  OAM_FAMILY_NAME: 'Vastaava',
  OAM_EMAIL: 'jvh@example.invalid',
  OAM_USER_PHONE: '0400000000',
};

const kelvollinenEdn = '{:formaattiversio "1.0.0" :puu [{:komponentti :pino :lapset [{:komponentti :nappi :asetukset {:teksti "Tallenna"}}]}]}';
const virheellinenEdn = '{:formaattiversio "1.0.0" :puu [{:komponentti :pino :lapset [{:komponentti :ei-tuettu}]}]}';

function kirjoitaEdn(edn) {
  cy.get('[data-cy=ui-simulaattori-syote]')
    .clear()
    .type(edn, { parseSpecialCharSequences: false });
}

function tarkistaKelvollinenEsikatselu() {
  cy.get('[data-cy=ui-simulaattori-validointi-tila]')
    .should('contain', 'Lähde on kelvollinen ja voidaan renderöidä');
  cy.get('[data-cy=ui-simulaattori-esikatselu-virhe]').should('not.exist');
  cy.get('[data-cy=ui-simulaattori-esikatselu]')
    .contains('button', 'Tallenna').should('be.visible');
}

function valitseEsimerkkisivu(nimi) {
  cy.get('[data-cy=ui-komponenttien-tarkastelu-esimerkkiluettelo]')
    .contains('button', nimi).click();
}

describe('UI-komponenttien sivusimulaattorin EDN', () => {
  beforeEach(() => {
    verkkovirheet.length = 0;
    cy.intercept('**/*', (request) => {
      if (request.url.startsWith(Cypress.config('baseUrl'))) {
        Object.assign(request.headers, oamHeaderit);
      }
      request.on('response', (response) => {
        if (response.statusCode >= 400) {
          verkkovirheet.push(`${response.statusCode} ${request.url}`);
        }
      });
    });
    cy.visit('/', {
      headers: oamHeaderit,
      onBeforeLoad(win) {
        cy.stub(win.console, 'error').as('konsolivirhe');
      },
    });
    cy.get('.ladataan-harjaa', { timeout: 120000 }).should('not.exist');
    cy.contains('a', 'Hallinta').click();
    cy.get('[data-cy="tabs-taso1-Tyokalut"]').click();
    cy.get('[data-cy="tabs-taso2-UI-komponenttien tarkastelu"]').click();
    cy.get('[data-cy=ui-komponenttien-tarkastelu-sivu]', { timeout: 120000 }).should('be.visible');
    cy.get('[data-cy=ui-komponenttien-tarkastelu-simulaattori-valinta]').click();
  });

  afterEach(() => {
    cy.get('@konsolivirhe').should('not.have.been.called');
    cy.then(() => {
      expect(verkkovirheet, 'odottamattomat HTTP-virheet').to.deep.equal([]);
    });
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

  it('hylkää design-tuetonta komponenttia sisältävän esimerkin ja palauttaa sen lähteen', () => {
    valitseEsimerkkisivu('Listaussivu: suodattimet ja taulukko');
    cy.get('[data-cy=ui-simulaattori-syote]')
      .should('have.value').and('contain', ':formaattiversio').and('contain', ':hoitokausi');
    cy.get('[data-cy=ui-simulaattori-validointi]')
      .should('contain', 'tuntematon-komponentti /puu/0/lapset/0/lapset/0/komponentti')
      .and('contain', ':hoitokausi');
    cy.get('[data-cy=ui-simulaattori-esikatselu-virhe]')
      .should('contain', 'Esikatselua ei renderöidä');
    cy.get('[data-cy=ui-simulaattori-hoitokausi]').should('not.exist');

    kirjoitaEdn(kelvollinenEdn);
    tarkistaKelvollinenEsikatselu();
    cy.get('[data-cy=ui-simulaattori-palauta]').click();
    cy.get('[data-cy=ui-simulaattori-syote]').should('have.value').and('contain', ':hoitokausi');
    cy.get('[data-cy=ui-simulaattori-validointi]')
      .should('contain', 'tuntematon-komponentti /puu/0/lapset/0/lapset/0/komponentti');
    cy.get('[data-cy=ui-simulaattori-esikatselu-virhe]').should('be.visible');
  });

  it('säilyttää esikatselun koko leveässä tilassa ja palatessa', () => {
    kirjoitaEdn(kelvollinenEdn);
    tarkistaKelvollinenEsikatselu();
    cy.get('[data-cy=ui-simulaattori-koko-levea]').click().should('have.attr', 'aria-pressed', 'true');
    cy.get('[data-cy=ui-komponenttien-tarkastelu-esimerkkiluettelo]').should('not.be.visible');
    cy.get('[data-cy=ui-simulaattori-lahde]').should('not.exist');
    tarkistaKelvollinenEsikatselu();
    cy.get('[data-cy=ui-simulaattori-koko-levea]').click().should('have.attr', 'aria-pressed', 'false');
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
});
