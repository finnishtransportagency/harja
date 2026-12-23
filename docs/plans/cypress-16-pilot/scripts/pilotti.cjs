const fs = require('node:fs');
const path = require('node:path');
const { spawn, spawnSync } = require('node:child_process');
const { kaynnistaSilta, tarkistaPostgresql } = require('./tcp-silta.cjs');
const chrome = require('./chrome-testiselain.cjs');
const yhteenveto = require('./ajoyhteenveto.cjs');

const juuri = path.resolve(__dirname, '../../../..');
const speksit = {
    navigointi: 'cypress/e2e/s3_nakymien_avaus.cy.js',
    kustannussuunnittelu: 'cypress/e2e/s1_mhu_kustannussuunnitelma.cy.js',
    sanktiot: 'cypress/e2e/s2_sanktiot.cy.js',
};
const LAHDE_CHECKPOINT = '91d169f7f353e5850a94b7f63af6592557a7cbd2';
const BASELINE_POLUT = ['package.json', 'package-lock.json', 'cypress.config.js', 'cypress/plugins', 'cypress/support', ...Object.values(speksit)];
const LOKIT = 'node_modules/.cache/cypress-pilot/lokit';
const SARJA = 'sarja';
const SARJAN_TYOKUORMAT = [...Object.keys(speksit), 'kaikki'];

// Baseline-ajon lähdepolkujen pitää vastata checkpointia; vain luku.
function tarkistaCheckpoint(git = argumentit => spawnSync('git', argumentit, { cwd: juuri, encoding: 'utf8' })) {
    const poikkeamat = new Set();
    for (const argumentit of [['diff', '--name-only', LAHDE_CHECKPOINT, '--'], ['status', '--porcelain', '--']]) {
        const tulos = git([...argumentit, ...BASELINE_POLUT]);
        if (tulos.error) throw tulos.error;
        if (tulos.status !== 0) throw new Error('git ' + argumentit[0] + ' epäonnistui: ' + (tulos.stderr || tulos.status).toString().trim());
        for (const rivi of tulos.stdout.split('\n').filter(Boolean)) poikkeamat.add(rivi.trim());
    }
    if (poikkeamat.size) {
        throw new Error('Baseline-polut poikkeavat checkpointista ' + LAHDE_CHECKPOINT.slice(0, 10) + ':\n' + [...poikkeamat].join('\n'));
    }
}

function valitseSpeksit(nimi) {
    if (nimi === 'kaikki') return Object.values(speksit).join(',');
    if (!Object.hasOwn(speksit, nimi)) throw new Error('Tuntematon pilottispeksi: ' + nimi);
    return speksit[nimi];
}

function tarkistaVaihe(vaihe, versio) {
    if (!/^\d+\.\d+\.\d+$/.test(versio)) throw new Error('Cypress-versio pitää kiinnittää tarkasti.');
    if (vaihe === 'baseline' && versio === '10.2.0') return;
    if (vaihe === 'target' && versio.startsWith('16.')) return;
    throw new Error('Asennettu Cypress-versio ei vastaa vaihetta ' + vaihe + ': ' + versio);
}

function tarkistaProjektipolku(kohde, projektijuuri) {
    let olemassa = kohde;
    while (true) {
        try {
            fs.lstatSync(olemassa);
            break;
        } catch (virhe) {
            if (virhe.code !== 'ENOENT') throw virhe;
            olemassa = path.dirname(olemassa);
        }
    }
    const todellinen = fs.realpathSync(olemassa);
    const raja = fs.realpathSync(projektijuuri);
    if (todellinen !== raja && !todellinen.startsWith(raja + path.sep)) {
        throw new Error('Runtime-polku poistuu projektin sisältä: ' + kohde);
    }
}

function onHakemisto(kohde) {
    return Boolean(kohde) && fs.statSync(kohde, { throwIfNoEntry: false })?.isDirectory() === true;
}

function valmisteleYmparisto(projektijuuri, luoHakemistot = false, reitti = 'silta') {
    for (const nimi of ['CYPRESS_tietokantaKontti', 'CYPRESS_RUN_BINARY', 'CYPRESS_SKIP_VERIFY', 'CYPRESS_BASE_URL', 'CYPRESS_baseUrl', 'PGPORT', 'PGSERVICE', 'PGOPTIONS']) {
        if (process.env[nimi]) throw new Error('Ristiriitainen ylikirjoitus: ' + nimi);
    }
    if (!onHakemisto(process.env.TMPDIR)) {
        throw new Error('Hyväksytty TMPDIR-hakemisto puuttuu.');
    }
    const polut = {
        CYPRESS_CACHE_FOLDER: 'node_modules/.cache/Cypress',
        npm_config_cache: 'node_modules/.cache/npm',
        HOME: 'node_modules/.cache/cypress-pilot/home',
        XDG_CACHE_HOME: 'node_modules/.cache/cypress-pilot/cache',
        XDG_CONFIG_HOME: 'node_modules/.cache/cypress-pilot/config',
        XDG_DATA_HOME: 'node_modules/.cache/cypress-pilot/data',
        XDG_STATE_HOME: 'node_modules/.cache/cypress-pilot/state',
        XDG_RUNTIME_DIR: 'node_modules/.cache/cypress-pilot/runtime',
    };
    for (const [nimi, suhteellinen] of Object.entries({ ...polut, LOKIT })) {
        const kohde = path.join(projektijuuri, suhteellinen);
        tarkistaProjektipolku(kohde, projektijuuri);
        if (luoHakemistot) fs.mkdirSync(kohde, { recursive: true });
        if (!onHakemisto(kohde)) throw new Error('Runtime-hakemisto puuttuu: ' + kohde + '. Aja ensin varmista.');
        if (nimi !== 'LOKIT') process.env[nimi] = kohde;
    }
    process.env.DISPLAY = '';
    if (reitti === 'silta') {
        const ohitukset = process.env.no_proxy || process.env.NO_PROXY || '';
        const osat = ohitukset.split(',');
        if (!osat.includes('<-loopback>')) osat.push('<-loopback>');
        process.env.NO_PROXY = process.env.no_proxy = osat.filter(Boolean).join(',');
    }
    try {
        fs.accessSync('/usr/local/bin/docker', fs.constants.X_OK);
    } catch (virhe) {
        if (virhe.code === 'ENOENT') return;
        throw virhe;
    }
    throw new Error('Legacy Docker -reitti on käytettävissä; varmista kohde ennen ajoa.');
}

function tarkistaCypress(projektijuuri, vaihe) {
    const lue = tiedosto => JSON.parse(fs.readFileSync(tiedosto, 'utf8'));
    const versio = lue(path.join(projektijuuri, 'package.json')).devDependencies.cypress;
    tarkistaVaihe(vaihe, versio);
    if (lue(path.join(projektijuuri, 'node_modules/cypress/package.json')).version !== versio) {
        throw new Error('Asennettu Cypress-paketti ei vastaa manifestia.');
    }
    fs.accessSync(path.join(projektijuuri, 'node_modules/.bin/cypress'), fs.constants.X_OK);
    fs.accessSync(path.join(projektijuuri, 'node_modules/.cache/Cypress', versio, 'Cypress/Cypress'), fs.constants.X_OK);
    return versio;
}

function komento(nimi, argumentit, nayta = true) {
    const tulos = spawnSync(nimi, argumentit, { cwd: juuri, encoding: 'utf8', stdio: nayta ? 'inherit' : 'pipe' });
    if (tulos.error) throw tulos.error;
    if (tulos.status !== 0) {
        if (!nayta) process.stderr.write((tulos.stdout || '') + (tulos.stderr || ''));
        throw new Error(nimi + ' päättyi virheeseen: ' + (tulos.status ?? tulos.signal));
    }
    return tulos.stdout || '';
}

function suoritaCypressVarmistukset(versio, suorita = komento) {
    const tiedot = suorita('npx', ['cypress', 'version'], false);
    const paketti = tiedot.match(/Cypress package version:\s*(\S+)/)?.[1];
    const binaari = tiedot.match(/Cypress binary version:\s*(\S+)/)?.[1];
    if (paketti !== versio || binaari !== versio) throw new Error('Cypress-paketin ja binäärin versiot eivät täsmää.');
    console.log(tiedot.trim());
    suorita('npx', ['cypress', 'verify']);
}

async function tarkistaBaseUrl(versio) {
    const entinen = process.env.CYPRESS_INTERNAL_ENV;
    process.env.CYPRESS_INTERNAL_ENV = 'production';
    try {
        const polku = path.join(juuri, 'node_modules/.cache/Cypress', versio, 'Cypress/resources/app/packages/server/lib/util');
        require(path.join(polku, 'proxy')).loadSystemProxySettings();
        await require(path.join(polku, 'ensure-url')).isListening('http://localhost:3000').timeout(10000);
        console.log('Asennetun Cypressin baseUrl-tarkistus: OK');
    } finally {
        if (entinen === undefined) delete process.env.CYPRESS_INTERNAL_ENV;
        else process.env.CYPRESS_INTERNAL_ENV = entinen;
    }
}

async function kaytaReittia(reitti, suorita) {
    const silta = reitti === 'silta' ? await kaynnistaSilta() : null;
    try {
        const vastaus = await tarkistaPostgresql();
        console.log('Tietokantareitti ' + reitti + ': SSLRequest ' + vastaus + '; ei kirjautumista tai SQL:ää.');
        return await suorita();
    } finally {
        if (silta) {
            await silta.sulje();
            console.log('TCP-silta ja sen yhteydet suljettu.');
        }
    }
}

function prosessipuu(pid) {
    const tiedot = komento('ps', ['-eo', 'pid=,ppid='], false).trim().split('\n').map(rivi => rivi.trim().split(/\s+/).map(Number));
    const jaljessa = [pid];
    for (let i = 0; i < jaljessa.length; i++) {
        for (const [lapsi, vanhempi] of tiedot) if (vanhempi === jaljessa[i]) jaljessa.push(lapsi);
    }
    return jaljessa.reverse();
}

function lahetaSignaali(pidit, signaali) {
    for (const pid of pidit) {
        try {
            process.kill(pid, signaali);
        } catch (virhe) {
            if (virhe.code !== 'ESRCH') throw virhe;
        }
    }
}

function prosessitunniste(pid) {
    try {
        const tiedot = fs.readFileSync('/proc/' + pid + '/stat', 'utf8');
        return tiedot.slice(tiedot.lastIndexOf(')') + 2).split(/\s+/)[19];
    } catch (virhe) {
        if (virhe.code === 'ENOENT' || virhe.code === 'ESRCH') return null;
        throw virhe;
    }
}

function ajaCypress(valitut, selain, {
    kaynnista = spawn,
    haeProsessit = prosessipuu,
    haeTunniste = prosessitunniste,
    signaali = lahetaSignaali,
    loki = null,
    kirjoita = console.log,
} = {}) {
    return new Promise((resolve, reject) => {
        const lapsi = kaynnista('npx', ['cypress', 'run', '--browser', selain, '--spec', valitut, '--config', 'video=false,videoCompression=false'], {
            cwd: juuri,
            stdio: ['ignore', 'pipe', 'pipe'],
        });
        let ajastin;
        let lopetusajastin;
        let pakotettuKoodi;
        let valmistui = false;

        function pysayta(koodi, syy) {
            if (pakotettuKoodi !== undefined) return;
            pakotettuKoodi = koodi;
            console.error(syy + ' Pyydä resetin tarpeen arviointi ennen seuraavaa ajoa.');
            try {
                const pidit = haeProsessit(lapsi.pid);
                const tunnisteet = new Map(pidit.map(pid => [pid, haeTunniste(pid)]));
                signaali(pidit, 'SIGTERM');
                lopetusajastin = setTimeout(() => {
                    try {
                        const jaljella = pidit.filter(pid => tunnisteet.get(pid) && haeTunniste(pid) === tunnisteet.get(pid));
                        signaali(jaljella, 'SIGKILL');
                    } catch (virhe) {
                        console.error('Prosessipuun lopetus epäonnistui: ' + virhe.message);
                    }
                }, 5000);
            } catch (virhe) {
                console.error('Prosessipuun siivous epäonnistui: ' + virhe.message);
                lapsi.kill('SIGTERM');
            }
        }

        function asetaRaja(ms, syy) {
            clearTimeout(ajastin);
            ajastin = setTimeout(() => pysayta(124, syy), ms);
        }

        asetaRaja(300000, 'Running:-riviä ei tullut viidessä minuutissa.');

        // Koko tuloste menee lokiin; konsoliin ja yhteenvetoon vain ei-XML-rivit.
        const jarjestys = [];
        const loppuosa = [];
        const hanta = [];
        let xmlLohkossa = false;

        function kasitteleRivi(rivi) {
            const teksti = rivi.replace(/\x1b\[[0-9;?]*[A-Za-z]/g, '');
            if (xmlLohkossa || teksti.includes('<?xml')) {
                xmlLohkossa = !teksti.includes('</testsuites>');
                return;
            }
            const speksi = teksti.match(/^\s*Running:\s+(\S+)/)?.[1];
            if (speksi) {
                jarjestys.push(speksi);
                kirjoita(teksti.trim());
                asetaRaja(1200000, 'Speksin 20 minuutin havaintoraja ylittyi.');
            }
            if (teksti.includes('(Run Finished)')) valmistui = true;
            if (valmistui && /All specs passed!|\d+ of \d+ failed/.test(teksti)) asetaRaja(180000, 'Kolmen minuutin purkuraja ylittyi.');
            if (!teksti.trim()) return;
            if (valmistui && loppuosa.length < 40) loppuosa.push(teksti.trimEnd());
            hanta.push(teksti.trimEnd());
            if (hanta.length > 20) hanta.shift();
        }

        function valvo(virta) {
            let puskuri = '';
            virta.on('data', pala => {
                loki?.write(pala);
                const rivit = (puskuri + pala.toString()).split(/\r?\n/);
                puskuri = rivit.pop();
                rivit.forEach(kasitteleRivi);
            });
            virta.on('end', () => {
                if (puskuri) kasitteleRivi(puskuri);
            });
        }

        valvo(lapsi.stdout);
        valvo(lapsi.stderr);
        const keskeyta = () => pysayta(130, 'Pilottiajo keskeytettiin.');
        const lopeta = () => pysayta(143, 'Pilottiajo pysäytettiin.');
        process.once('SIGINT', keskeyta);
        process.once('SIGTERM', lopeta);

        function siivoa() {
            clearTimeout(ajastin);
            if (pakotettuKoodi === undefined) clearTimeout(lopetusajastin);
            process.removeListener('SIGINT', keskeyta);
            process.removeListener('SIGTERM', lopeta);
        }

        lapsi.once('error', virhe => {
            siivoa();
            reject(virhe);
        });
        lapsi.once('close', (koodi, signaali) => {
            siivoa();
            resolve({
                koodi: pakotettuKoodi ?? koodi ?? (signaali ? 1 : 0),
                rajapysaytys: pakotettuKoodi === 124,
                jarjestys, loppuosa, hanta,
            });
        });
    });
}

function ohje() {
    console.log('Käyttö: bash docs/plans/cypress-16-pilot/scripts/pilotti.sh');
    console.log('  chrome tarkista|asenna');
    console.log('  varmista baseline|target silta|suora');
    console.log('  aja baseline|target navigointi|kustannussuunnittelu|sanktiot|kaikki|sarja silta|suora --vahvistettu');
    console.log('Varmista kerran per Phase; sarja ajaa neljä työkuormaa ja pysähtyy ensimmäiseen epäonnistumiseen.');
    console.log('Aja tulostaa tiiviin yhteenvedon ja progress-log-rivin luonnoksen; koko tuloste on ' + LOKIT + '/.');
    console.log('Baseline pysähtyy, jos lähdepolut poikkeavat checkpointista ' + LAHDE_CHECKPOINT.slice(0, 10) + '.');
}

async function paatoiminto(argumentit) {
    const [toiminto, vaihe, kolmas, neljas, vahvistus] = argumentit;
    if (!toiminto || toiminto === '--help') return ohje();
    if (toiminto === 'chrome') {
        if (argumentit.length !== 2 || !['tarkista', 'asenna'].includes(vaihe)) throw new Error('Valitse chrome tarkista tai chrome asenna.');
        // Aliprosessi tulostaa oman virheensä; välitetään vain exit-koodi.
        const tulos = spawnSync(process.execPath, [path.join(__dirname, 'chrome-testiselain.cjs'), vaihe], { cwd: juuri, stdio: 'inherit' });
        if (tulos.error) throw tulos.error;
        process.exitCode = tulos.status ?? 1;
        return;
    }

    if (!['varmista', 'aja'].includes(toiminto) || !['baseline', 'target'].includes(vaihe)) throw new Error('Tuntematon toiminto tai vaihe.');
    const reitti = toiminto === 'varmista' ? kolmas : neljas;
    if (!['silta', 'suora'].includes(reitti)) throw new Error('Valitse tietokantareitti silta tai suora.');
    if (toiminto === 'aja' && (argumentit.length !== 5 || vahvistus !== '--vahvistettu')) throw new Error('Ajo edellyttää tuoretta valmiutta ja kirjoituslupaa: --vahvistettu.');
    if (toiminto === 'varmista' && argumentit.length !== 3) throw new Error('Varmista tarvitsee vain vaiheen ja reitin.');

    if (toiminto === 'aja' && kolmas !== SARJA) valitseSpeksit(kolmas);
    if (vaihe === 'baseline') tarkistaCheckpoint();
    valmisteleYmparisto(juuri, toiminto === 'varmista', reitti);
    const versio = tarkistaCypress(juuri, vaihe);

    if (toiminto === 'varmista') {
        for (const nimi of ['Xvfb', 'psql', 'ps']) {
            if (komento('bash', ['-c', `which ${nimi} > /dev/null 2>&1; echo $?`], false).trim() !== '0') throw new Error('Puuttuva työkalu: ' + nimi);
        }
        console.log('Node ' + process.version + '; npm ' + komento('npm', ['--version'], false).trim());
        const selain = chrome.tarkistaChrome(juuri);
        console.log('Chrome for Testing ' + chrome.SELAINVERSIO + '; ' + selain);
        suoritaCypressVarmistukset(versio);
        await tarkistaBaseUrl(versio);
        await kaytaReittia(reitti, async () => console.log('Phase-varmistus valmis. Vahvista tietokannan identiteetti/rooli ja fixturet erikseen; speksejä ei ajettu.'));
        return;
    }

    const selain = chrome.selainpolku(juuri);
    fs.accessSync(selain, fs.constants.X_OK);
    const progressLog = fs.readFileSync(path.join(__dirname, '../progress-log.md'), 'utf8');
    const ajaYksi = (tyokuorma, askel) => ajaTyokuorma({ vaihe, tyokuorma, reitti, selain, versio, tunniste: yhteenveto.seuraavaAjotunniste(progressLog, askel) });
    process.exitCode = kolmas === SARJA ? await ajaSarja(ajaYksi) : (await ajaYksi(kolmas, 0)).koodi;
}

async function ajaTyokuorma({ vaihe, tyokuorma, reitti, selain, versio, tunniste }) {
    const valitut = valitseSpeksit(tyokuorma);
    const alku = new Date();
    const aikaleima = alku.toISOString().replace(/[:.]/g, '-');
    const lokipolku = path.join(LOKIT, aikaleima + '-' + vaihe + '-' + tyokuorma + '.log');
    const loki = fs.createWriteStream(path.join(juuri, lokipolku), { flags: 'wx' });
    let ajo;
    try {
        ajo = await kaytaReittia(reitti, () => ajaCypress(valitut, selain, { loki }));
    } finally {
        await new Promise(valmis => loki.end(valmis));
    }
    const valitutSpeksit = valitut.split(',');
    const tulokset = yhteenveto.lueJunit(path.join(juuri, 'cypress/test-results'), alku.getTime(), valitutSpeksit);
    const pvm = [alku.getFullYear(), alku.getMonth() + 1, alku.getDate()].map(osa => String(osa).padStart(2, '0')).join('-');
    const rivi = yhteenveto.muodostaRivi({ tunniste, pvm, vaihe, versio, tyokuorma, speksit: valitutSpeksit, tulokset, ajo, loki: lokipolku });
    yhteenveto.tulostaYhteenveto({ speksit: valitutSpeksit, tulokset, ajo, loki: lokipolku, rivi });
    return { onnistui: yhteenveto.ajoOnnistui(ajo, tulokset, valitutSpeksit), koodi: ajo.koodi };
}

// Erilliset speksit ensin, yhdistetty ajo viimeisenä; pysähtyy ensimmäiseen epäonnistumiseen resetin arviointia varten.
async function ajaSarja(ajaYksi, kirjoita = console.log) {
    for (const [indeksi, tyokuorma] of SARJAN_TYOKUORMAT.entries()) {
        const { onnistui, koodi } = await ajaYksi(tyokuorma, indeksi);
        if (!onnistui) {
            const jaljella = SARJAN_TYOKUORMAT.slice(indeksi + 1);
            kirjoita('--- Sarja pysähtyi: ' + tyokuorma + ' ei mennyt läpi (exit ' + koodi + '); ajamatta: ' +
                (jaljella.join(', ') || '-') + '. Arvioi resetin tarve ennen jatkoa.');
            return koodi || 1;
        }
    }
    kirjoita('--- Sarja valmis: ' + SARJAN_TYOKUORMAT.length + '/' + SARJAN_TYOKUORMAT.length + ' työkuormaa läpi.');
    return 0;
}

module.exports = { paatoiminto, valitseSpeksit, suoritaCypressVarmistukset, ajaCypress, tarkistaCheckpoint, ajaSarja };

if (require.main === module) paatoiminto(process.argv.slice(2)).catch(virhe => {
    console.error(virhe.message);
    process.exitCode = 1;
});
