const test = require('node:test');
const assert = require('node:assert/strict');
const { EventEmitter } = require('node:events');
const { PassThrough } = require('node:stream');
const net = require('node:net');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawnSync } = require('node:child_process');
const { suoritaCypressVarmistukset, valitseSpeksit, paatoiminto, ajaCypress, tarkistaCheckpoint, ajaSarja } = require('./pilotti.cjs');
const { lueJunit, seuraavaAjotunniste, muodostaRivi, cypressKesto, ajoOnnistui } = require('./ajoyhteenveto.cjs');
const { kaynnistaSilta, tarkistaPostgresql } = require('./tcp-silta.cjs');

test('Phase-varmistus tarkistaa version ja smoke-testin vain kerran', () => {
    const kutsut = [];
    suoritaCypressVarmistukset('10.2.0', (nimi, argumentit) => {
        kutsut.push([nimi, ...argumentit]);
        return 'Cypress package version: 10.2.0\nCypress binary version: 10.2.0\n';
    });
    assert.deepEqual(kutsut, [['npx', 'cypress', 'version'], ['npx', 'cypress', 'verify']]);
});

test('väärä binääriversio pysäyttää ennen smoke-testiä', () => {
    const kutsut = [];
    assert.throws(() => suoritaCypressVarmistukset('10.2.0', (nimi, argumentit) => {
        kutsut.push(argumentit);
        return 'Cypress package version: 10.2.0\nCypress binary version: 16.3.0\n';
    }), /versiot eivät täsmää/);
    assert.equal(kutsut.length, 1);
});

test('vahvistamaton tai rajauksen ulkopuolinen ajo hylätään ennen valmistelua', async () => {
    await assert.rejects(paatoiminto(['aja', 'baseline', 'navigointi', 'silta']), /kirjoituslupaa/);
    assert.throws(() => valitseSpeksit('--spec muu.cy.js'), /Tuntematon/);
});

test('käynnistin löytää projektin myös scripts-hakemistosta eikä help valmistele mitään', () => {
    const tulos = spawnSync('bash', ['pilotti.sh', '--help'], { cwd: __dirname, encoding: 'utf8' });
    assert.equal(tulos.status, 0, tulos.stderr);
    assert.match(tulos.stdout, /varmista baseline\|target silta\|suora/);
});

test('puuttuva TMPDIR pysäyttää selkeällä viestillä ennen valmistelua', () => {
    const tulos = spawnSync('bash', ['pilotti.sh', 'aja', 'baseline', 'navigointi', 'silta', '--vahvistettu'], {
        cwd: __dirname, encoding: 'utf8', env: { ...process.env, TMPDIR: '/ei-olemassa-pilotti' },
    });
    assert.equal(tulos.status, 1);
    assert.match(tulos.stderr, /^Hyväksytty TMPDIR-hakemisto puuttuu\.\n$/);
});

function teeAjoprosessi() {
    const lapsi = new EventEmitter();
    lapsi.stdout = new PassThrough();
    lapsi.stderr = new PassThrough();
    lapsi.pid = 42;
    return lapsi;
}

test('ajokääre säilyttää Cypressin exit-koodin ja täsmällisen selainpolun', async () => {
    const lapsi = teeAjoprosessi();
    let kutsu;
    const tulos = ajaCypress(valitseSpeksit('navigointi'), '/erillinen/chrome', {
        kaynnista: (...argumentit) => {
            kutsu = argumentit;
            return lapsi;
        },
    });
    lapsi.emit('close', 2, null);
    assert.equal((await tulos).koodi, 2);
    assert.deepEqual(kutsu[1], ['cypress', 'run', '--browser', '/erillinen/chrome', '--spec', 'cypress/e2e/s3_nakymien_avaus.cy.js', '--config', 'video=false,videoCompression=false']);
});

test('havaintorajat tunnistavat pilkkoutuneen Running-rivin ja siivoavat vain oman prosessipuun', async t => {
    t.mock.timers.enable({ apis: ['setTimeout'] });
    const lapsi = teeAjoprosessi();
    const signaalit = [];
    const tulos = ajaCypress(valitseSpeksit('navigointi'), '/erillinen/chrome', {
        kaynnista: () => lapsi,
        haeProsessit: pid => {
            assert.equal(pid, 42);
            return [43, 42];
        },
        haeTunniste: pid => String(pid),
        signaali: (pidit, nimi) => signaalit.push([pidit, nimi]),
        kirjoita: () => {},
    });
    lapsi.stdout.write('  Run');
    lapsi.stdout.write('ning: s3_nakymien_avaus.cy.js\n');
    t.mock.timers.tick(300000);
    assert.deepEqual(signaalit, []);
    lapsi.stdout.write('(Run Finished)\n    All specs passed!\n');
    t.mock.timers.tick(180000);
    assert.deepEqual(signaalit, [[[43, 42], 'SIGTERM']]);
    lapsi.emit('close', null, 'SIGTERM');
    const ajo = await tulos;
    assert.equal(ajo.koodi, 124);
    assert.equal(ajo.rajapysaytys, true);
    t.mock.timers.tick(5000);
    assert.deepEqual(signaalit[1], [[43, 42], 'SIGKILL']);
});

test('proxyn hylkäys ei lähetä PostgreSQL-pyyntöä tai vaihda suoraan reittiin', async t => {
    let lahetetty = '';
    const yhteydet = new Set();
    const proxy = net.createServer(yhteys => {
        yhteydet.add(yhteys);
        yhteys.once('close', () => yhteydet.delete(yhteys));
        yhteys.on('data', pala => {
            lahetetty += pala.toString();
            if (lahetetty.includes('\r\n\r\n')) yhteys.end('HTTP/1.1 403 Forbidden\r\n\r\n');
        });
    });
    await new Promise(resolve => proxy.listen(0, '127.0.0.1', resolve));
    t.after(async () => {
        for (const yhteys of yhteydet) yhteys.destroy();
        await new Promise(resolve => proxy.close(resolve));
    });
    const silta = await kaynnistaSilta({ proxyOsoite: 'http://127.0.0.1:' + proxy.address().port, portti: 0 });
    try {
        await assert.rejects(tarkistaPostgresql(silta.portti));
        assert.equal(lahetetty, 'CONNECT localhost:5432 HTTP/1.1\r\nHost: localhost:5432\r\n\r\n');
    } finally {
        await silta.sulje();
    }
});

test('TCP-silta välittää vain kiinteään kohteeseen ja sulkee kuuntelijan', async t => {
    const yhteydet = new Set();
    const pyynnot = [];
    const proxy = net.createServer(yhteys => {
        yhteydet.add(yhteys);
        yhteys.once('close', () => yhteydet.delete(yhteys));
        let otsakkeet = Buffer.alloc(0);
        let tunneli = false;
        yhteys.on('data', pala => {
            if (tunneli) {
                assert.equal(pala.readUInt32BE(4), 80877103);
                yhteys.write('N');
                return;
            }
            otsakkeet = Buffer.concat([otsakkeet, pala]);
            if (!otsakkeet.includes('\r\n\r\n')) return;
            pyynnot.push(otsakkeet.toString());
            tunneli = true;
            yhteys.write('HTTP/1.1 200');
            yhteys.write(' OK\r\n\r\n');
        });
    });
    await new Promise(resolve => proxy.listen(0, '127.0.0.1', resolve));
    t.after(async () => {
        for (const yhteys of yhteydet) yhteys.destroy();
        await new Promise(resolve => proxy.close(resolve));
    });
    const silta = await kaynnistaSilta({ proxyOsoite: 'http://127.0.0.1:' + proxy.address().port, portti: 0 });
    try {
        assert.equal(await tarkistaPostgresql(silta.portti), 'N');
        assert.match(pyynnot[0], /^CONNECT localhost:5432 HTTP\/1.1\r\nHost: localhost:5432/);
    } finally {
        await silta.sulje();
    }
    await assert.rejects(tarkistaPostgresql(silta.portti), { code: 'ECONNREFUSED' });
});

test('ajon tuloste menee kokonaan lokiin, mutta konsoliin ja yhteenvetoon ilman JUnit-XML:ää', async () => {
    const lapsi = teeAjoprosessi();
    const loki = new PassThrough();
    let lokiteksti = '';
    loki.on('data', pala => { lokiteksti += pala; });
    const konsoli = [];
    const tulos = ajaCypress(valitseSpeksit('kaikki'), '/erillinen/chrome', { kaynnista: () => lapsi, loki, kirjoita: rivi => konsoli.push(rivi) });
    lapsi.stdout.write('\x1b[90m  Running:  s3_nakymien_avaus.cy.js   (1 of 3)\x1b[0m\n');
    lapsi.stdout.write('<?xml version="1.0"?>\n<testsuites name="Mocha Tests">\n</testsuites>\n');
    lapsi.stdout.write('  Running:  s1_mhu_kustannussuunnitelma.cy.js   (2 of 3)\n');
    lapsi.stderr.write('* is not a valid URL');
    lapsi.stdout.end();
    lapsi.stderr.end();
    await new Promise(setImmediate);
    lapsi.emit('close', 1, null);
    const ajo = await tulos;
    assert.deepEqual(ajo.jarjestys, ['s3_nakymien_avaus.cy.js', 's1_mhu_kustannussuunnitelma.cy.js']);
    assert.deepEqual(konsoli, ['Running:  s3_nakymien_avaus.cy.js   (1 of 3)', 'Running:  s1_mhu_kustannussuunnitelma.cy.js   (2 of 3)']);
    assert.equal(ajo.hanta.at(-1), '* is not a valid URL');
    assert.ok(!ajo.hanta.some(rivi => rivi.includes('testsuites')));
    assert.match(lokiteksti, /<testsuites name="Mocha Tests">/);
});

test('JUnit-yhteenveto käyttää vain tämän ajon valittuja speksejä ja merkitsee puuttuvan', t => {
    const hakemisto = fs.mkdtempSync(path.join(os.tmpdir(), 'pilotti-junit-'));
    t.after(() => fs.rmSync(hakemisto, { recursive: true, force: true }));
    const kirjoitaXml = (nimi, speksi, sisalto, mtime) => {
        const tiedosto = path.join(hakemisto, nimi);
        fs.writeFileSync(tiedosto, '<?xml version="1.0"?>\n<testsuites name="Mocha Tests" time="62.4" tests="3" failures="1">\n' +
            '<testsuite name="Root Suite" file="' + speksi + '"></testsuite>\n' + sisalto + '\n</testsuites>');
        fs.utimesSync(tiedosto, mtime / 1000, mtime / 1000);
    };
    const alku = Date.now();
    const navigointi = 'cypress/e2e/s3_nakymien_avaus.cy.js';
    const kustannukset = 'cypress/e2e/s1_mhu_kustannussuunnitelma.cy.js';
    kirjoitaXml('vanha.xml', navigointi, '', alku - 60000);
    kirjoitaXml('muu.xml', 'cypress/e2e/s1_arvonvahennykset.cy.js', '', alku + 1000);
    kirjoitaXml('uusi.xml', navigointi,
        '<testcase name="ok" time="1"></testcase>\n<testcase name="avaa &quot;raportit&quot;" time="2"><failure message="AssertionError: &lt;div&gt; puuttui\nlisää" type="AssertionError"></failure></testcase>\n<testcase name="ohi" time="0"><skipped/></testcase>',
        alku + 1000);
    const tulokset = lueJunit(hakemisto, alku, [navigointi, kustannukset]);
    assert.deepEqual([...tulokset.keys()], [navigointi]);
    const tulos = tulokset.get(navigointi);
    assert.deepEqual([tulos.testit, tulos.onnistuneet, tulos.epaonnistuneet, tulos.ohitetut], [3, 1, 1, 1]);
    assert.deepEqual(tulos.virheet, [{ testi: 'avaa "raportit"', viesti: 'AssertionError: <div> puuttui' }]);

    const rivi = muodostaRivi({
        tunniste: seuraavaAjotunniste('| R-006 | x |\n| R-007 | y |\n'),
        pvm: '2026-12-23', vaihe: 'baseline', versio: '10.2.0', tyokuorma: 'kaikki',
        speksit: [navigointi, kustannukset], tulokset,
        ajo: { koodi: 1, rajapysaytys: false, jarjestys: ['s3_nakymien_avaus.cy.js'] }, loki: 'loki.log',
    });
    assert.equal(rivi, '| R-008 | 2026-12-23 | Phase 1 baseline | 10.2.0 | All three pilot specs | ' +
        'Incomplete; no JUnit result for s1_mhu_kustannussuunnitelma.cy.js. Completed: 3 tests: 1 passed, 1 failed, 1 pending/skipped | — | ' +
        'Exit 1; no hang stop; actual `Running:` order: s3_nakymien_avaus.cy.js; log `loki.log`. |');
});

test('baseline-vartija pysähtyy checkpointista poikkeaviin tai seuraamattomiin polkuihin', () => {
    const kutsut = [];
    const puhdas = argumentit => {
        kutsut.push(argumentit);
        return { status: 0, stdout: '' };
    };
    tarkistaCheckpoint(puhdas);
    assert.deepEqual(kutsut.map(argumentit => argumentit.slice(0, 2)), [['diff', '--name-only'], ['status', '--porcelain']]);
    assert.ok(kutsut.every(argumentit => argumentit.includes('cypress/support') && argumentit.includes('package-lock.json')));
    const poikkeava = argumentit => ({ status: 0, stdout: argumentit[0] === 'diff' ? 'cypress.config.js\n' : '?? cypress/support/uusi.js\n' });
    assert.throws(() => tarkistaCheckpoint(poikkeava), /cypress\.config\.js\n\?\? cypress\/support\/uusi\.js$/);
    assert.throws(() => tarkistaCheckpoint(() => ({ status: 128, stdout: '', stderr: 'bad revision' })), /git diff epäonnistui: bad revision/);
});

test('Cypressin loppuyhteenvedon kesto luetaan kaikissa Cypressin kestomuodoissa', () => {
    assert.equal(cypressKesto(['  (Run Finished)', '    ✔  All specs passed!                        02:31       15       15        -        -        -']), '02:31');
    assert.equal(cypressKesto(['    ✖  1 of 3 failed (33%)                    1:02:03       56       50        6        -        -']), '1:02:03');
    assert.equal(cypressKesto(['    ✔  All specs passed!                        523ms        1        1        -        -        -']), '523ms');
    assert.equal(cypressKesto(['    -  The run was canceled                     00:12        3        1        -        -        -']), '00:12');
    assert.equal(cypressKesto(['  (Run Finished)', '  │ ✔  s3_nakymien_avaus.cy.js   02:31   15   15 │']), null);
    assert.equal(cypressKesto(undefined), null);
});

test('ajorivin kesto on Cypressin raportoima, ja JUnit-varakesto merkitään', () => {
    const speksi = 'cypress/e2e/s2_sanktiot.cy.js';
    const tulokset = new Map([[speksi, { testit: 19, onnistuneet: 19, epaonnistuneet: 0, ohitetut: 0, sekunnit: 62.4 }]]);
    const rivi = loppuosa => muodostaRivi({
        tunniste: 'R-010', pvm: '2026-12-23', vaihe: 'target', versio: '16.3.0', tyokuorma: 'sanktiot',
        speksit: [speksi], tulokset, ajo: { koodi: 0, rajapysaytys: false, jarjestys: ['s2_sanktiot.cy.js'], loppuosa }, loki: 'l.log',
    }).split(' | ')[6];
    assert.equal(rivi(['    ✔  All specs passed!     01:15       19       19        -        -        -']), '01:15');
    assert.equal(rivi([]), '1:02 (JUnit)');
});

test('seuraava ajotunniste voi edetä sarjan sisällä ilman progress-login muutosta', () => {
    assert.equal(seuraavaAjotunniste('| R-007 | y |\n', 2), 'R-010');
});

test('ajo onnistuu vain, jos exit on 0, hang-rajaa ei ylitetty ja jokaisella speksillä on virheetön JUnit-tulos', () => {
    const speksit = ['a.cy.js', 'b.cy.js'];
    const ok = { epaonnistuneet: 0 };
    const kaikki = new Map([['a.cy.js', ok], ['b.cy.js', ok]]);
    assert.equal(ajoOnnistui({ koodi: 0, rajapysaytys: false }, kaikki, speksit), true);
    assert.equal(ajoOnnistui({ koodi: 0, rajapysaytys: false }, new Map([['a.cy.js', ok]]), speksit), false);
    assert.equal(ajoOnnistui({ koodi: 0, rajapysaytys: false }, new Map([['a.cy.js', ok], ['b.cy.js', { epaonnistuneet: 1 }]]), speksit), false);
    assert.equal(ajoOnnistui({ koodi: 1, rajapysaytys: false }, kaikki, speksit), false);
    assert.equal(ajoOnnistui({ koodi: 0, rajapysaytys: true }, kaikki, speksit), false);
});

test('sarja ajaa erilliset speksit ennen yhdistettyä ajoa ja pysähtyy ensimmäiseen epäonnistumiseen', async () => {
    const ajetut = [];
    const tulosteet = [];
    const lapi = await ajaSarja(async (tyokuorma, indeksi) => {
        ajetut.push([tyokuorma, indeksi]);
        return { onnistui: true, koodi: 0 };
    }, rivi => tulosteet.push(rivi));
    assert.deepEqual(ajetut, [['navigointi', 0], ['kustannussuunnittelu', 1], ['sanktiot', 2], ['kaikki', 3]]);
    assert.equal(lapi, 0);

    ajetut.length = 0;
    tulosteet.length = 0;
    const kaatui = await ajaSarja(async tyokuorma => {
        ajetut.push(tyokuorma);
        return tyokuorma === 'kustannussuunnittelu' ? { onnistui: false, koodi: 124 } : { onnistui: true, koodi: 0 };
    }, rivi => tulosteet.push(rivi));
    assert.deepEqual(ajetut, ['navigointi', 'kustannussuunnittelu']);
    assert.equal(kaatui, 124);
    assert.match(tulosteet.at(-1), /kustannussuunnittelu.*ajamatta: sanktiot, kaikki.*reset/);
});
