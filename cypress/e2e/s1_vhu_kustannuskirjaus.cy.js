import * as ks from '../support/kustannussuunnitelmaFns.js';
import {valitseVesivaylaurakka} from '../support/apurit.js';

const urakka = 'Rentoselän urakka';
const kirjattavaTehtava = 'Poijujen ja suurviittojen ankkuroinnin tarkastus';
const tehtavaryhma = 'Kelluvien turvalaitteiden huoltotyöt ajomatkoineen';
const yksikkohinnanPuuttumisviesti = 'Ei saatavilla';

// Yksikköhinnat syötetään samalle tehtäväryhmälle, jota kulut kohdistetaan.
// Eri hinnat varmistavat, että kulu-lomake poimii oikean tehtävän hinnan.
const yksikkohinnat = [
    {tehtava: kirjattavaTehtava, hinta: 125.50},
    {tehtava: 'Esijännitettyjen suurviittojen ankkuroinnin tarkastus', hinta: 98.00},
    {tehtava: 'Poijujen ja suurviittojen vaihtotyöt', hinta: 250.00}
];
const tehtavanYksikkohinta = yksikkohinnat[0].hinta;

function valitseAlasvedosta(otsikko, valinta) {
    cy.contains('span.alasvedon-otsikko', otsikko)
        .parent()
        .find('button')
        .click();
    cy.get('ul.livi-alasvetolista:visible')
        .contains('a', valinta)
        .click({force: true});
}

function valitseEnsimmainenAlasvedosta(otsikko) {
    cy.contains('span.alasvedon-otsikko', otsikko)
        .parent()
        .find('button')
        .click();
    cy.get('ul.livi-alasvetolista:visible')
        .find('a')
        .first()
        .click({force: true});
}

function valitseKulunTyyppi(tyyppi) {
    valitseAlasvedosta('Kulun tyyppi *', tyyppi);
}

function valitseTehtava() {
    valitseAlasvedosta('Tehtäväryhmä *', tehtavaryhma);
    cy.get('[data-cy="tehtava-dropdown"]', {timeout: 20000})
        .should('be.visible')
        .within(() => {
            cy.get('button').click();
            cy.get('ul.livi-alasvetolista:visible')
                .contains('a', kirjattavaTehtava)
                .click({force: true});
        });
}

function aloitaKulunKirjaus(laskunNumero) {
    cy.contains('button', 'Uusi kulu').click();
    cy.contains('h2', 'Uusi kulu').should('be.visible');
    cy.get('#koontilaskun-numero-input').type(laskunNumero);
}

function tallennaKulu(laskunNumero) {
    cy.contains('button', 'Tallenna')
        .should('be.enabled')
        .click();
    cy.wait('@tallennaKulu')
        .its('response.statusCode')
        .should('eq', 200);

    // Varmistetaan, että ollaan kulujen listaussivulla
    cy.contains('h1', 'Kulujen kohdistus').should('be.visible');
    cy.contains('label', 'Urakkavuosi').should('be.visible');
    cy.get('table.grid')
        .contains(`Koontilasku nro ${laskunNumero}`)
        .should('be.visible');
}

function euroksiTekstina(hinta) {
    return hinta.toFixed(2).replace('.', ',');
}

function tehtavarivi(tehtavanNimi) {
    return cy.contains('[data-cy^="yksikkohinta-tehtava-"]', tehtavanNimi)
        .closest('tr');
}

function asetaYksikkohinta({tehtava: tehtavanNimi, hinta, indeksikorjaus = false}) {
    // Ilman indeksikorjausta yksikköhinta näkyy kulu-lomakkeella sellaisenaan.
    tehtavarivi(tehtavanNimi)
        .find('td')
        .eq(2)
        .find('button')
        .click();
    tehtavarivi(tehtavanNimi)
        .find('td')
        .eq(2)
        .find('li a')
        .filter((_, el) => el.textContent.includes('Ei indeksikorjausta') !== indeksikorjaus)
        .first()
        .click({force: true});

    tehtavarivi(tehtavanNimi)
        .find('td')
        .eq(3)
        .find('input')
        .clear()
        .type(euroksiTekstina(hinta))
        .blur();
}

function tallennaYksikkohinnat() {
    // Muina kuin viimeisenä urakkavuotena tallennustapa kysytään modaalissa. Saman
    // ehdon tunnistaa kopiointipainikkeesta, joka näkyy vain noina urakkavuosina.
    cy.get('body').then(($body) => {
        const tallennusvalintaKysytaan = $body
            .find('button:contains("Kopioi tuleville urakkavuosille")')
            .length > 0;

        cy.get('[data-cy="yksikkohinnat-tallenna"]')
            .should('be.visible')
            .click();

        if (tallennusvalintaKysytaan) {
            cy.get('.yksikkohinnat-tallennus-modal')
                .should('be.visible')
                .contains('button', 'Tallenna tiedot vain valitulle vuodelle')
                .click();
        }
    });

    cy.wait('@tallennaYksikkohinnat')
        .its('response.statusCode')
        .should('be.oneOf', [200, 201]);
}

/**
 * Syöttää yksikköhinnat Kulut > Yksikköhinnat -näkymässä. Hinnat tallennetaan
 * globaalisti valitulle hoitokaudelle, jota myös kulu-lomake käyttää.
 */
function asetaTehtavienYksikkohinnat() {
    cy.get('[data-cy="tabs-taso2-Yksikkohinnat"]')
        .should('be.visible')
        .click();

    cy.wait('@haeYksikkohinnat');
    cy.wait('@haeYksikkohintaisetTehtavat');

    cy.get('[data-cy="tehtavat-ja-maarat-grid"]', {timeout: 30000})
        .should('be.visible')
        .contains('tr', tehtavaryhma)
        .find('img[alt="Avaa tai sulje tehtävät"]')
        .click();

    cy.get('[data-cy="btn-muokkaa-oletushintoja"]').click();

    yksikkohinnat.forEach(asetaYksikkohinta);

    tallennaYksikkohinnat();

    cy.get('[data-cy="tabs-taso2-Kulujen kohdistus"]')
        .should('be.visible')
        .click();

    cy.get('img[src="images/ajax-loader.gif"]', {timeout: 30000})
        .should('not.exist');
}

function euroNumeroksi(arvo) {
    return Number(arvo
        .replace(/\s/g, '')
        .replace(/€/g, '')
        .replace(/\./g, '')
        .replace(',', '.'));
}

let valitseKulunPvm = () => {
    const tanaan = new Date();
    const kuukaudenNimi = new Intl.DateTimeFormat('fi-FI', {month: 'long'}).format(tanaan);
    const kuukausiHoitovuosi = (teksti) => teksti.trim().replace(/\s+/g, ' ').toLocaleLowerCase('fi-FI');
    const valittuPaivamaara = [
        String(tanaan.getDate()).padStart(2, '0'),
        String(tanaan.getMonth() + 1).padStart(2, '0'),
        tanaan.getFullYear()
    ].join('.');

    // Lomake alustaa koontilaskun kuukauden asynkronisesti, joten odotetaan että arvo on valittu
    // ennen kuin sitä luetaan. Muuten teksti on "Ei valittu" eikä hoitovuotta löydy.
    cy.get('[data-cy="koontilaskun-kk-dropdown"] .valittu')
        .should(($valittu) => expect($valittu.text()).to.match(/\d+\.\s*urakkavuosi/i))
        .invoke('text')
        .then((valittuKuukausi) => {
            const hoitovuosi = valittuKuukausi.match(/(\d+)\.\s*urakkavuosi/i)?.[1];
            expect(hoitovuosi, 'valitun koontilaskun kuukauden hoitovuosi').to.exist;
            const oikeaKuukausi = `${kuukaudenNimi} - ${hoitovuosi}. urakkavuosi`;

            if (kuukausiHoitovuosi(valittuKuukausi) !== kuukausiHoitovuosi(oikeaKuukausi)) {
                cy.get('[data-cy="koontilaskun-kk-dropdown"]')
                    .find('button')
                    .click({force: true});
                cy.get('ul.livi-alasvetolista:visible')
                    .find('.koontilaskun-kuukaudet-komp')
                    .then(($kuukaudet) => {
                        const kuukausi = [...$kuukaudet].find((vaihtoehto) =>
                            kuukausiHoitovuosi(vaihtoehto.textContent) === kuukausiHoitovuosi(oikeaKuukausi));
                        expect(kuukausi, `koontilaskun kuukausi ${oikeaKuukausi}`).to.exist;
                        cy.wrap(kuukausi).click({force: true});
                    });
            }
        });

    cy.contains('h2', 'Uusi kulu').click();
    cy.get('.kalenteri-kontti input').focus().click();
    cy.get('#tanaan').should('be.visible').click();
    cy.get('.kalenteri-kontti input').should('have.value', valittuPaivamaara);
}

function tarkistaMaara(maara, dataCy = 'vhu-muukulu-maara') {
    cy.get(`[data-cy="${dataCy}"]`)
        .invoke('val')
        .then((arvo) => expect(euroNumeroksi(arvo)).to.equal(maara));
}

function tarkistaYhteensa(maara, yksikkohinnanOdotus, dataCy = 'vhu-muukulu-maara-yhteensa') {
    cy.contains('span.kentan-otsikko', 'Yksikköhinta')
        .parent()
        .find('.lukutila-arvo')
        .invoke('text')
        .then((teksti) => {
            const yksikkohinta = euroNumeroksi(teksti);
            if (yksikkohinnanOdotus !== undefined) {
                expect(yksikkohinta).to.equal(yksikkohinnanOdotus);
            }
            cy.get(`[data-cy="${dataCy}"]`)
                .find('.lukutila-arvo')
                .invoke('text')
                .then((yhteensa) => {
                    expect(euroNumeroksi(yhteensa)).to.be.closeTo(
                        Math.round(maara * yksikkohinta * 100) / 100,
                        0.001
                    );
                });
        });
}
function avaaTehtavaryhmaJosSuljettu() {
    cy.get('[data-cy="tehtavat-ja-maarat-grid"]', {timeout: 30000})
        .should('be.visible');
    cy.get('body').then(($body) => {
        const tehtavaNakyvissa = $body
            .find('[data-cy^="yksikkohinta-tehtava-"]')
            .filter((_, el) => el.textContent.includes(kirjattavaTehtava))
            .length > 0;
        if (!tehtavaNakyvissa) {
            cy.get('[data-cy="tehtavat-ja-maarat-grid"]')
                .contains('tr', tehtavaryhma)
                .find('img[alt="Avaa tai sulje tehtävät"]')
                .click();
        }
    });
}

function asetaYksikkohintaVuodelle(vuosi, hinta, indeksikorjaus = false) {
    cy.contains('label.alasvedon-otsikko', 'Urakkavuosi')
        .parent()
        .find('button')
        .click();
    cy.contains('ul li a', `${vuosi}. urakkavuosi`).click();
    cy.wait('@haeYksikkohinnat');

    avaaTehtavaryhmaJosSuljettu();

    cy.get('[data-cy="btn-muokkaa-oletushintoja"]').click();
    asetaYksikkohinta({tehtava: kirjattavaTehtava, hinta, indeksikorjaus});
    tallennaYksikkohinnat();
}

function valitseKoontilaskunVuosi(vuosi) {
    cy.get('[data-cy="koontilaskun-kk-dropdown"]').find('button').click({force: true});
    cy.get('ul.livi-alasvetolista:visible')
        .find('.koontilaskun-kuukaudet-komp')
        .contains(`${vuosi}. urakkavuosi`)
        .click({force: true});
}

function rekisteroiYksikkohintaIntercepts() {
    cy.intercept('POST', '**/_/yksikkohintaiset-tyot').as('haeYksikkohinnat');
    cy.intercept('POST', '**/_/urakan-yksikkohintaiset-toimenpiteet-ja-tehtavat')
        .as('haeYksikkohintaisetTehtavat');
    cy.intercept('POST', '**/_/tallenna-urakan-yksikkohintaiset-tyot')
        .as('tallennaYksikkohinnat');
}

describe('Sisävesiväylän urakan kulujen kirjaus', function () {
    function avaaKulut() {
        cy.intercept('POST', '**/_/hae-urakan-hintapaatokset').as('hae-hintapaatokset');

        valitseVesivaylaurakka(urakka);

        cy.get('[data-cy="tabs-taso1-Kulut"]', {timeout: 20000})
            .should('be.visible')
            .click();

        cy.wait('@hae-hintapaatokset', {timeout: 30000})
            .its('response.statusCode')
            .should('eq', 200);

        cy.get('img[src="images/ajax-loader.gif"]', {timeout: 30000})
            .should('not.exist');
    }

    // Yksikköhinnat syötetään kerran ennen testejä. Testien kohteena on kulu-lomake,
    // joten yksikköhintanäkymää ei ole tarpeen käydä läpi jokaisessa testissä.
    before(function () {
        cy.intercept('POST', '**/_/yksikkohintaiset-tyot').as('haeYksikkohinnat');
        cy.intercept('POST', '**/_/urakan-yksikkohintaiset-toimenpiteet-ja-tehtavat')
            .as('haeYksikkohintaisetTehtavat');
        cy.intercept('POST', '**/_/tallenna-urakan-yksikkohintaiset-tyot')
            .as('tallennaYksikkohinnat');

        ks.alustaKanta(urakka);
        avaaKulut();
        asetaTehtavienYksikkohinnat();
    });

    beforeEach(function () {
        cy.intercept('POST', '**/_/tallenna-kulu').as('tallennaKulu');

        // Kulut nollataan testien välillä, mutta yksikköhinnat säilytetään.
        ks.alustaKanta(urakka, {sailytaYksikkohinnat: true});
        avaaKulut();
    });

    it('Lisää Muu kulu', function () {

        aloitaKulunKirjaus('E2E-VHU-MUU');
        valitseKulunPvm();
        valitseKulunTyyppi('Muu kulu');
        cy.contains('label', 'Kuuluu tavoitehintaan').click();
        valitseTehtava();
        cy.contains('button', 'Tallenna').should('be.disabled');

        cy.contains('label', /^Lisätieto \*$/)
            .parent()
            .find('textarea')
            .type('Cypressin tekemä muun kulun lisätieto')
            .blur();

        cy.get('[data-cy="vhu-muukulu-maara"]').type('1').blur();
        tarkistaYhteensa(1, tehtavanYksikkohinta);

        tallennaKulu('E2E-VHU-MUU');

        cy.get('table.grid tr.klikattava').contains(tehtavaryhma).click();
        cy.contains('h2', 'Muokkaa kulua').should('be.visible');
        tarkistaMaara(1);
        tarkistaYhteensa(1, tehtavanYksikkohinta);
        cy.get('[data-cy="vhu-muukulu-maara"]').clear().type('2').blur();
        tarkistaYhteensa(2, tehtavanYksikkohinta);
        tallennaKulu('E2E-VHU-MUU');

        cy.get('table.grid tr.klikattava').contains(tehtavaryhma).click();
        cy.contains('h2', 'Muokkaa kulua').should('be.visible');
        tarkistaMaara(2);
        tarkistaYhteensa(2, tehtavanYksikkohinta);
    });

    it('Lisää ei-tavoitehintaisen Muu kulun hinnalla', function () {
        aloitaKulunKirjaus('E2E-VHU-MUU-EI-TAVOITE');
        valitseKulunPvm();
        valitseKulunTyyppi('Muu kulu');
        cy.contains('label', 'Ei kuulu tavoitehintaan').click();
        cy.contains('button', 'Tallenna').should('be.disabled');

        cy.contains('label', /^Lisätieto \*$/)
            .parent()
            .find('textarea')
            .type('Cypressin tekemä muun kulun lisätieto')
            .blur();

        cy.contains(yksikkohinnanPuuttumisviesti).should('not.exist');
        cy.contains('span.kentan-otsikko', 'Hinta').should('be.visible');
        cy.get('#kohdistuksen-summa-0').type('100').blur();

        tallennaKulu('E2E-VHU-MUU-EI-TAVOITE');
    });

    it('Lisää Lisätyö -kulu', function () {
        aloitaKulunKirjaus('E2E-VHU-LISATYO');
        valitseKulunPvm();
        valitseKulunTyyppi('Lisätyö');
        cy.contains('label', /^Lisätieto \*$/)
            .parent()
            .find('input')
            .type('Cypressin tekemä lisätyö');
        cy.get('#kohdistuksen-summa-0')
            .type('{selectall}100')
            .blur();

        tallennaKulu('E2E-VHU-LISATYO');
    });

    it('Hankintakulu - Tarkista liitteen pakollisuus', function () {
        aloitaKulunKirjaus('E2E-VHU-HANKINTA-EI-LIITETTA');
        valitseKulunTyyppi('Hankintakulu');
        valitseTehtava();
        cy.get('[data-cy="vhu-hankintakulu-maara"]').type('1').blur();

        cy.contains('.info-laatikko.varoitus', 'Lisää toimenpiteen lisätiedot liitteenä.')
            .should('be.visible');
        cy.contains('button', 'Tallenna').should('be.disabled');
    });

    it('Nollaa määrä ja yhteissumma tehtäväryhmää vaihdettaessa', function () {
        aloitaKulunKirjaus('E2E-VHU-NOLLAUS');
        valitseKulunTyyppi('Muu kulu');
        cy.contains('label', 'Kuuluu tavoitehintaan').click();
        valitseTehtava();
        cy.get('[data-cy="vhu-muukulu-maara"]')
            .type('1')
            .blur();
        cy.get('[data-cy="vhu-muukulu-maara-yhteensa"]')
            .find('.lukutila-arvo')
            .invoke('text')
            .then((summa) => {
                cy.contains('span.alasvedon-otsikko', 'Tehtäväryhmä *')
                    .parent()
                    .find('button')
                    .click();
                cy.get('ul.livi-alasvetolista:visible a')
                    .then(($vaihtoehdot) => {
                        const toinenTehtavaryhma = [...$vaihtoehdot]
                            .find((vaihtoehto) => !vaihtoehto.textContent.includes(tehtavaryhma));
                        expect(toinenTehtavaryhma).to.exist;
                        cy.wrap(toinenTehtavaryhma).click({force: true});
                    });
                cy.get('[data-cy="vhu-muukulu-maara"]')
                    .should('have.value', '');
                cy.get('[data-cy="vhu-muukulu-maara-yhteensa"]')
                    .find('.lukutila-arvo')
                    .should(($yhteensa) => {
                        expect($yhteensa.text().trim()).not.to.equal(summa.trim());
                    });
            });
    });

    it('Lisää liitteellinen Hankintakulu', function () {
        aloitaKulunKirjaus('E2E-VHU-HANKINTA');
        valitseKulunPvm();
        valitseKulunTyyppi('Hankintakulu');
        valitseTehtava();

        cy.get('[data-cy="vhu-hankintakulu-maara"]')
            .type('1')
            .blur();

        const tiedostonNimi = 'rentoselan-e2e-liite.txt';
        cy.intercept('POST', '**/_/tallenna-liite').as('tallennaLiite');
        cy.get('input[type="file"]').selectFile({
            // Keksitään lennosta jotain sisältöä liitteeseen. Sen lisääminen hankintakululle on vhu-urakoilla pakollista.
            contents: Cypress.Buffer.from('Rentoselän urakan Cypress-testin liite.'),
            fileName: tiedostonNimi,
            mimeType: 'text/plain'
        }, {force: true});
        cy.wait('@tallennaLiite')
            .its('response.statusCode')
            .should('eq', 200);
        cy.contains('.liiterivi', tiedostonNimi)
            .should('be.visible');

        tallennaKulu('E2E-VHU-HANKINTA');

        cy.get('table.grid tr.klikattava').contains(tehtavaryhma).click();
        cy.contains('h2', 'Muokkaa kulua').should('be.visible');
        cy.get('#koontilaskun-numero-input')
            .should('have.value', 'E2E-VHU-HANKINTA');
        tarkistaMaara(1, 'vhu-hankintakulu-maara');
        tarkistaYhteensa(1, tehtavanYksikkohinta, 'vhu-hankintakulu-maara-yhteensa');
        cy.contains('.liiterivi', tiedostonNimi)
            .should('be.visible');
    });

    it('hakee yksikköhinnan koontilaskun vuoden mukaan', function () {
        rekisteroiYksikkohintaIntercepts();

        cy.get('[data-cy="tabs-taso2-Yksikkohinnat"]').should('be.visible').click();
        asetaYksikkohintaVuodelle(2, 125.50, true);
        asetaYksikkohintaVuodelle(3, 125.50, true);
        // Avaa Kulut-välilehti uudelleen ennen kululomaketta
        cy.get('[data-cy="tabs-taso2-Kulujen kohdistus"]').click();

        aloitaKulunKirjaus('E2E-VHU-VUOSI');
        valitseKoontilaskunVuosi(2);
        valitseKulunTyyppi('Hankintakulu');
        valitseTehtava();
        cy.contains('span.kentan-otsikko', 'Yksikköhinta')
            .parent()
            .find('.lukutila-arvo')
            .should('contain', '128,76');

        valitseKoontilaskunVuosi(3);
        cy.contains('span.kentan-otsikko', 'Yksikköhinta')
            .parent()
            .find('.lukutila-arvo')
            .should('contain', '125,50');
    });
});
