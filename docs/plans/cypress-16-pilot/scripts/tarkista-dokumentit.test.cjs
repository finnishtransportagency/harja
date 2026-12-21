'use strict';

const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { tarkista, aja, slug, ankkurit, jasennaRivit } = require('./tarkista-dokumentit.cjs');

const PROGRESS_LOG = [
    '# Loki',
    '',
    '## Logging rules',
    '',
    '- Säännöt.',
    '',
    '## Current state',
    '',
    '- Next card: P1',
    '',
    '## Open findings',
    '',
    '| ID | Status / tags | Finding and action |',
    '| --- | --- | --- |',
    '| F-001 | open · cypress | Avoin. |',
    '',
    '## Run log',
    '',
    '| ID | Date | Notes |',
    '| --- | --- | --- |',
    '| R-001 | 2026-12-21 | Ensimmäinen. |',
    '| R-002 | 2026-12-22 | Toinen. |',
    '',
    '## Resolved findings',
    '',
    '| ID | Status / tags | Finding and action |',
    '| --- | --- | --- |',
    '| F-002 | resolved · process | Ratkaistu. |',
    '',
].join('\n');

const PAATOKSET = '# Decisions\n\n### Scope\n\n- Standing — Sopimus.\n- 2026-11-20 — Päätös.\n';

function testipuu(t, tiedostot = {}) {
    // Scratch pysyy projektissa eikä käytä koneen jaettua väliaikaishakemistoa.
    const juuri = fs.mkdtempSync(path.resolve(__dirname, '../../../../.dokumentit-test-'));
    t.after(() => fs.rmSync(juuri, { recursive: true, force: true }));
    const sisalto = {
        'progress-log.md': PROGRESS_LOG,
        'decisions.md': PAATOKSET,
        'guide.md': '# Opas\n\n## Kohta\n\nKatso [loki](progress-log.md#current-state) ja [kohta](#kohta).\n',
        'references/a.md': '# A\n\nTakaisin [oppaaseen](../guide.md#kohta).\n',
        ...tiedostot,
    };
    for (const [nimi, teksti] of Object.entries(sisalto)) {
        if (teksti === null) continue;
        fs.mkdirSync(path.dirname(path.join(juuri, nimi)), { recursive: true });
        fs.writeFileSync(path.join(juuri, nimi), teksti);
    }
    return juuri;
}

function virheet(t, tiedostot) {
    return tarkista(testipuu(t, tiedostot)).virheet;
}

function sisaltaa(lista, osa) {
    assert.ok(lista.some(rivi => rivi.includes(osa)), 'odotettiin "' + osa + '": ' + JSON.stringify(lista));
}

test('kelvollinen puu läpäisee ja tulostaa kokotaulukon', t => {
    const tuloste = [];
    assert.equal(aja(testipuu(t), rivi => tuloste.push(rivi)), 0);
    assert.match(tuloste[0], /^\| Tiedosto \| Tavua \| % rajasta \|/);
    sisaltaa(tuloste, '| guide.md |');
    sisaltaa(tuloste, 'Dokumenttitarkistus OK.');
});

test('puuttuva tiedosto ja puuttuva ankkuri ovat virheitä', t => {
    const tulos = virheet(t, { 'guide.md': '# Opas\n\n[x](puuttuu.md) ja [y](progress-log.md#ei-ole).\n' });
    sisaltaa(tulos, 'guide.md:3: linkin kohde puuttuu: puuttuu.md');
    sisaltaa(tulos, 'guide.md:3: ankkuri puuttuu: progress-log.md#ei-ole');
});

test('slugit noudattavat GitHubin sääntöjä', () => {
    assert.equal(slug('A — B'), 'a--b');
    assert.equal(slug('`cy.exec()`'), 'cyexec');
    assert.equal(slug('Local go/no-go'), 'local-gono-go');
    assert.equal(slug('Ääni'), 'ääni');
    assert.deepEqual([...ankkurit(jasennaRivit('## Sama\n\n## Sama\n\n## Sama\n'))], ['sama', 'sama-1', 'sama-2']);
});

test('aidatun koodilohkon linkki ohitetaan', t => {
    assert.deepEqual(virheet(t, { 'guide.md': '# Opas\n\n## Kohta\n\n```md\n[x](puuttuu.md)\n```\n' }), []);
});

test('varoitusrajan ylitys varoittaa, kokorajan ylitys epäonnistuu', t => {
    const varoitus = tarkista(testipuu(t, { 'iso.md': 'a'.repeat(17000) }));
    assert.deepEqual(varoitus.virheet, []);
    sisaltaa(varoitus.varoitukset, 'iso.md: koko 17000');
    assert.equal(aja(testipuu(t, { 'iso.md': 'a'.repeat(17000) }), () => {}), 0);
    sisaltaa(virheet(t, { 'iso.md': 'a'.repeat(21000) }), 'iso.md:1: koko 21000');
});

test('skills-polku hylätään viitteessä mutta sallitaan työsuunnitelmassa', t => {
    sisaltaa(virheet(t, { 'references/b.md': '# B\n\n```sh\nnode .github/skills/x.mjs\n```\n' }), 'references/b.md:4: viittaus polkuun');
    const juuri = testipuu(t, { 'plan-x.md': '# Plan\n\nSkill: .github/skills/x 2026-12-23.\n' });
    assert.deepEqual(tarkista(juuri, ['plan-x.md']).virheet, []);
});

test('päivämäärä viitteessä hylätään, Snapshot-rivillä sallitaan', t => {
    sisaltaa(virheet(t, { 'references/b.md': '# B\n\nTarkistettu 2026-12-17.\n' }), 'references/b.md:3: päivämäärä');
    assert.deepEqual(virheet(t, { 'references/b.md': '# B\n\nSnapshot: 2026-12-17 at `91d169f7f3`.\n' }), []);
});

test('progress-login rakennevirheet havaitaan', t => {
    const vaihda = (mista, mihin) => ({ 'progress-log.md': PROGRESS_LOG.replace(mista, mihin) });
    sisaltaa(virheet(t, vaihda('## Open findings', '## Findings')), 'H2-osioiden pitää olla järjestyksessä');
    sisaltaa(virheet(t, vaihda('- Next card: P1', Array.from({ length: 7 }, (_, i) => '- Kohta ' + i).join('\n'))), 'Current state: enintään');
    sisaltaa(virheet(t, vaihda('| R-002 |', '| R-000 |')), 'R-000: ajotunnisteiden pitää olla nousevia');
    sisaltaa(virheet(t, vaihda('Toinen.', 'x'.repeat(700))), 'R-002: rivi');
    sisaltaa(virheet(t, vaihda('| F-001 | open', '| F-001 | resolved')), 'F-001 kuuluu osioon Resolved findings');
});

test('päätös ilman päivämääräetuliitettä hylätään', t => {
    sisaltaa(virheet(t, { 'decisions.md': PAATOKSET + '- Ilman päivää.\n' }), 'decisions.md:7: Päätöksen pitää alkaa');
});
