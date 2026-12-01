import * as ks from '../support/kustannussuunnitelmaFns.js';
import {
    avaaHarjaTimeoutilla,
    ladataanHarjaaTimeout
} from '../support/apurit.js';

function valitseRentoselanUrakka() {
    ks.alustaKanta('Rentoselän urakka');
    avaaHarjaTimeoutilla();

    cy.get('[data-cy="murupolku-urakkatyyppi"] button').click();
    cy.get('[data-cy="murupolku-urakkatyyppi"]')
        .contains('ul li a', 'Vesiväylät ja kanavat')
        .click({force: true});

    cy.get('#alasveto-hallintayksikko button').click();
    cy.get('#alasveto-hallintayksikko')
        .contains('ul li a', 'Sisävesiväylät')
        .click({force: true});

    cy.contains('Näytä päättyneet').click();

    cy.contains(
        '[data-cy="urakat-valitse-urakka"] li',
        'Rentoselän urakka',
        {timeout: ladataanHarjaaTimeout}
    ).click();
}

function avaaYksikkohinnat() {
    cy.get('[data-cy="tabs-taso1-Kulut"]')
        .should('be.visible')
        .click();

    cy.get('[data-cy="tabs-taso2-Yksikkohinnat"]')
        .should('be.visible')
        .click();

    cy.wait('@haeYksikkohinnat');
    cy.wait('@haeTehtavat');

    cy.get('[data-cy="tehtavat-ja-maarat-grid"]', {
        timeout: ladataanHarjaaTimeout
    }).should('be.visible')
        .find('img[alt="Avaa tai sulje tehtävät"]')
        .first()
        .click();
}

function ensimmainenTehtavarivi() {
    return cy
        .get('[data-cy^="yksikkohinta-tehtava-"]')
        .first()
        .closest('tr');
}

function valitseToinenUrakkavuosi() {
    cy.contains('label.alasvedon-otsikko', 'Urakkavuosi')
        .parent()
        .find('button')
        .click();

    cy.contains('ul li a', '2. urakkavuosi')
        .should('be.visible')
        .click({force: true});

    cy.wait('@haeYksikkohinnat');
}

describe('Vesiväyläurakan yksikköhinnat', () => {
    beforeEach(() => {
        cy.intercept('POST', '**/_/yksikkohintaiset-tyot')
            .as('haeYksikkohinnat');

        cy.intercept(
            'POST',
            '**/_/urakan-yksikkohintaiset-toimenpiteet-ja-tehtavat'
        ).as('haeTehtavat');

        cy.intercept(
            'POST',
            '**/_/tallenna-urakan-yksikkohintaiset-tyot'
        ).as('tallennaYksikkohinnat');

        valitseRentoselanUrakka();
        avaaYksikkohinnat();
        valitseToinenUrakkavuosi();
    });

    it('avaa yksikköhintojen näkymän', () => {
        cy.contains('h1', 'Yksikköhinnat')
            .should('be.visible');

        cy.get('[data-cy="tehtavat-ja-maarat-grid"]')
            .should('be.visible')
            .contains('th', 'Tehtävä')
            .should('be.visible');
    });

    it('näyttää tehtävän data-cy-tunnisteella', () => {
        cy.get('[data-cy^="yksikkohinta-tehtava-"]')
            .should('exist')
            .first()
            .should('be.visible');
    });

    it('mahdollistaa yksikköhinnan muokkaamisen', () => {
        cy.get('[data-cy="btn-muokkaa-oletushintoja"]')
            .click();

        ensimmainenTehtavarivi()
            .find('input')
            .first()
            .should('be.visible')
            .clear()
            .type('123,45')
            .blur();

        cy.get('[data-cy="yksikkohinnat-tallenna"]')
            .should('be.visible')
            .click();
    });

    it('pitää indeksikorjatun hinnan samana, kun indeksikorjaus ei ole käytössä', () => {
        cy.get('[data-cy="btn-muokkaa-oletushintoja"]')
            .click();

        ensimmainenTehtavarivi().as('tehtavarivi');

        cy.get('@tehtavarivi')
            .find('td')
            .eq(2)
            .find('button')
            .click();

        cy.get('@tehtavarivi')
            .find('td')
            .eq(2)
            .find('li a')
            .contains('Ei indeksikorjausta')
            .should('be.visible')
            .click();

        ensimmainenTehtavarivi()
            .find('td')
            .eq(2)
            .should('contain.text', 'Ei indeksikorjausta');

        cy.get('@tehtavarivi')
            .find('input')
            .first()
            .clear()
            .type('123,45')
            .blur();

        cy.get('@tehtavarivi')
            .find('td')
            .eq(3)
            .find('input')
            .should('have.value', '123,45');

        cy.get('@tehtavarivi')
            .find('td')
            .eq(4)
            .should('contain.text', '123,45');
    });

    it('laskee indeksikorjatun hinnan indeksin ollessa käytössä', () => {
        cy.get('[data-cy="btn-muokkaa-oletushintoja"]')
            .click();

        ensimmainenTehtavarivi().as('tehtavarivi');

        cy.get('@tehtavarivi')
            .find('td')
            .eq(2)
            .find('button')
            .click();

        cy.get('@tehtavarivi')
            .find('td')
            .eq(2)
            .find('li')
            .first()
            .should('be.visible')
            .click();

        ensimmainenTehtavarivi()
            .find('td')
            .eq(2)
            .should('have.class', 'indeksi-valittu');

        cy.get('@tehtavarivi')
            .find('input')
            .first()
            .clear()
            .type('123,45')
            .blur();

        cy.get('@tehtavarivi')
            .find('td')
            .eq(3)
            .find('input')
            .invoke('val')
            .then((yksikkohinta) => {
                cy.get('@tehtavarivi')
                    .find('td')
                    .eq(4)
                    .invoke('text')
                    .then((indeksikorjattuHinta) => {
                        expect(indeksikorjattuHinta.trim())
                            .not.to.equal(yksikkohinta.trim());
                    });
            });
    });

    it('kopioi ensimmäisen tehtävän yksikköhinnan tuleville vuosille', () => {
        cy.get('[data-cy="btn-muokkaa-oletushintoja"]')
            .click();

        ensimmainenTehtavarivi().as('tehtavarivi');

        cy.get('@tehtavarivi')
            .find('input')
            .first()
            .clear()
            .type('123,45')
            .blur();

        cy.contains(
            'button',
            'Kopioi tuleville urakkavuosille'
        )
            .should('be.visible')
            .click();

        // Rentoselän urakalla tulevilla vuosilla on todennäköisesti jo tietoja.
        //cy.contains('button', 'Ylikirjoita')
            //.should('be.visible')
            //.click();

        cy.wait('@tallennaYksikkohinnat')
            .its('response.statusCode')
            .should('be.oneOf', [200, 201]);

        // Tarkistetaan, että hinta kopioitui kolmanteen urakkavuoteen.
        cy.contains('label.alasvedon-otsikko', 'Urakkavuosi')
            .parent()
            .find('button')
            .click();

        cy.contains('ul li a', '3. urakkavuosi')
            .should('be.visible')
            .click({force: true});

        cy.wait('@haeYksikkohinnat');

        ensimmainenTehtavarivi()
            .find('td')
            .eq(3)
            .should('contain.text', '123,45');
    });

    it('asettaa ja tallentaa kaikille tehtäville oletusindeksin', () => {
        cy.get('[data-cy="btn-muokkaa-oletushintoja"]')
            .click();

        cy.contains(
            'button',
            'Aseta kaikki tehtävät käyttämään oletusindeksiä'
        )
            .should('be.visible')
            .click();

        cy.get('[data-cy="yksikkohinnat-tallenna"]')
            .should('be.visible')
            .click();

        cy.contains(
            'button',
            'Tallenna tiedot vain valitulle vuodelle'
        )
            .should('be.visible')
            .click();

        cy.wait('@tallennaYksikkohinnat')
            .its('response.statusCode')
            .should('be.oneOf', [200, 201]);

        cy.get('[data-cy^="yksikkohinta-tehtava-"]')
            .closest('tr')
            .should('have.length.greaterThan', 0)
            .each(($rivi) => {
                cy.wrap($rivi)
                    .find('td')
                    .eq(2)
                    .should('not.contain.text', '-');
            });
    });
});
