// Tallentaa kaikkien UI-komponenttien tarkastelun komponenttien raakasnapshotit (tools/komponenttivienti/README.md).
// Komponenttilista kirjoitetaan rekisteristä (`lein design komponenttilista <out>`); kokoaminen: `lein design vie-komponentit <out>`.
// Ajetaan vain erikseen: CYPRESS_KOMPONENTTIVIENTI_OUT=/tmp/harja-vienti-uusi
const oamHeaderit = {
  OAM_REMOTE_USER: 'jvh',
  OAM_GROUPS: 'Jarjestelmavastaava',
  OAM_ORGANIZATION: 'Liikennevirasto',
  OAM_GIVEN_NAME: 'Järjestelmä',
  OAM_FAMILY_NAME: 'Vastaava',
  OAM_EMAIL: 'jvh@example.invalid',
  OAM_USER_PHONE: '0400000000',
};

const out = Cypress.env('KOMPONENTTIVIENTI_OUT');
// Sama nimilista kuin harja.tyokalut.design.komponenttivienti/ikonifontit.
const ikonifontit = ['harja-icons'];
const etuliite = 'ui-komponenttien-tarkastelu-';

(out ? describe : describe.skip)('UI-komponenttien vienti', () => {
  it('vie kaikki komponentit oletustilassa yhteen tiedostoon', () => {
    cy.viewport(1440, 900);
    cy.intercept('**/*', (pyynto) => {
      if (pyynto.url.startsWith(Cypress.config('baseUrl'))) {
        Object.assign(pyynto.headers, oamHeaderit);
      }
    });
    expect(out.startsWith('/'), 'Tuloshakemiston on oltava absoluuttinen').to.be.true;
    expect(out.startsWith(Cypress.config('projectRoot')), 'Tuloshakemiston on oltava repositorion ulkopuolella').to.be.false;
    // Edellisen ajon raakadata poistetaan, jotta vanhoja komponentteja ei jää mukaan.
    cy.exec(`rm -rf "${out}/raaka"`);
    cy.visit('/', { headers: oamHeaderit });
    cy.get('.ladataan-harjaa', { timeout: 120000 }).should('not.exist');
    cy.contains('a', 'Hallinta').click();
    cy.get('[data-cy="tabs-taso1-Tyokalut"]').click();
    cy.get('[data-cy="tabs-taso2-UI-komponenttien tarkastelu"]').click();

    cy.readFile('tools/komponenttivienti/sarjoitin.js').then(sarjoitinLahde => {
      // Vietävät komponentit tulevat rekisteristä: `lein design komponenttilista <out>`.
      cy.readFile(`${out}/komponenttilista.json`).then(komponentit => {
        cy.log(`Komponentteja: ${komponentit.length}`);

        komponentit.forEach(({ id, nimi, ankkuri, valinta }, i) => {
          cy.get(`[data-cy="${valinta}"]`).click();
          cy.get(`[data-cy="${etuliite}valittu-komponentti"]`).should('contain.text', nimi);
          cy.window().then(win => win.document.fonts.ready.then(() => win)).then(win => {
            const kortti = Cypress.$(`[data-cy="${ankkuri}"]`, win.document)[0]
              || Cypress.$(`[data-cy="${etuliite}valittu-komponentti"]`, win.document)[0];
            let tulos = null, virhe = null;
            try {
              const moduuli = { exports: {} };
              new win.Function('module', 'exports', sarjoitinLahde)(moduuli, moduuli.exports);
              tulos = moduuli.exports.sarjoitaDom({ juuret: [kortti], ikonifontit });
            } catch (e) {
              virhe = e.message;
            }
            cy.writeFile(`${out}/raaka/${String(i).padStart(3, '0')}-${id}.json`, { id, nimi, tulos, virhe });
          });
        });
      });
    });
  });
});
