'use strict';

const fs = require('node:fs');
const path = require('node:path');
const { spawnSync } = require('node:child_process');

const SELAINVERSIO = '157.0.8103.78';
const LATAUSOSOITE = `https://storage.googleapis.com/chrome-for-testing-public/${SELAINVERSIO}/linux64/chrome-linux64.zip`;
const VAROITUS = 'Chrome for Testing on vanhentunut: vain testikäyttöön ja luotettavalle paikalliselle sisällölle. Pääselain säilyy erillisessä asennushakemistossaan.';

function selainpolku(juuri) {
    return path.resolve(juuri, `node_modules/.cache/chrome-${SELAINVERSIO}/chrome-linux64/chrome`);
}

function kaarepolku(juuri) {
    return path.join(path.dirname(path.dirname(selainpolku(juuri))), 'chrome-cypress');
}

const KAARESISALTO = `#!/bin/sh
set -eu
binaari="\${0%/*}/chrome-linux64/chrome"
if [ "$#" -eq 1 ] && [ "$1" = "--version" ]; then
    versio=$("$binaari" --version)
    while [ "$versio" != "\${versio% }" ]; do
        versio=\${versio% }
    done
    case "$versio" in
        "Google Chrome for Testing ${SELAINVERSIO}"|"Google Chrome ${SELAINVERSIO}")
            printf '%s\\n' 'Google Chrome ${SELAINVERSIO}' ;;
        *)
            printf '%s\\n' "Chrome-version on oltava ${SELAINVERSIO}; saatiin: $versio" >&2
            exit 1 ;;
    esac
else
    exec "$binaari" "$@"
fi
`;

function tarkistaKaare(juuri) {
    tarkistaChrome(juuri);
    return tarkistaKaarepolku(juuri);
}

function tarkistaKaarepolku(juuri) {
    const kaare = kaarepolku(juuri);
    tarkistaPolku(juuri, path.dirname(kaare));
    const tiedot = olemassa(kaare);
    if (!tiedot) throw new Error('Chrome-yhteensopivuuskääre puuttuu. Valmistele se komennolla chrome sovita.');
    if (!tiedot.isFile() || tiedot.isSymbolicLink() || fs.readFileSync(kaare, 'utf8') !== KAARESISALTO) {
        throw new Error(`Chrome-yhteensopivuuskääre on turvaton tai sen sisältö poikkeaa: ${kaare}`);
    }
    fs.accessSync(kaare, fs.constants.X_OK);
    return kaare;
}

function valmisteleKaare(juuri) {
    tarkistaChrome(juuri);
    const kaare = kaarepolku(juuri);
    if (!olemassa(kaare)) fs.writeFileSync(kaare, KAARESISALTO, { flag: 'wx', mode: 0o755 });
    return tarkistaKaarepolku(juuri);
}

function olemassa(kohde) {
    try {
        return fs.lstatSync(kohde);
    } catch (virhe) {
        if (virhe.code === 'ENOENT') return null;
        throw virhe;
    }
}

function tarkistaPolku(juuri, kohde, luo = false) {
    const alku = path.resolve(juuri);
    if (!fs.lstatSync(alku).isDirectory() || fs.realpathSync(alku) !== alku) {
        throw new Error('Projektijuuren on oltava todellinen hakemisto, ei symlinkki.');
    }
    const suhteellinen = path.relative(alku, kohde);
    if (suhteellinen.startsWith(`..${path.sep}`) || suhteellinen === '..' || path.isAbsolute(suhteellinen)) {
        throw new Error('Selainpolku ei saa poistua projektista.');
    }
    let nykyinen = alku;
    for (const osa of suhteellinen.split(path.sep).filter(Boolean)) {
        nykyinen = path.join(nykyinen, osa);
        let tiedot = olemassa(nykyinen);
        if (!tiedot && luo) {
            fs.mkdirSync(nykyinen);
            tiedot = fs.lstatSync(nykyinen);
        }
        if (!tiedot && !luo) return;
        if (!tiedot || tiedot.isSymbolicLink() || !tiedot.isDirectory()) {
            throw new Error(`Hakemisto puuttuu tai on turvaton: ${nykyinen}`);
        }
    }
}

function suoritaKomento(komento, argumentit, { suorita = spawnSync } = {}, aikaraja = 120000) {
    const tulos = suorita(komento, argumentit, {
        encoding: 'utf8', timeout: aikaraja, maxBuffer: 16 * 1024 * 1024, shell: false,
    });
    if (tulos.error) throw tulos.error;
    if (tulos.status !== 0) {
        throw new Error(`${path.basename(komento)} epäonnistui (${tulos.status}): ${tulos.stderr || tulos.stdout || tulos.signal || 'ei virhetekstiä'}`);
    }
    return tulos.stdout || '';
}

function tarkistaBinaari(binaari, adapterit) {
    const tiedot = fs.lstatSync(binaari);
    if (!tiedot.isFile() || tiedot.isSymbolicLink()) {
        throw new Error(`Chrome-binääri ei ole tavallinen tiedosto: ${binaari}`);
    }
    fs.accessSync(binaari, fs.constants.X_OK);
    const versioteksti = suoritaKomento(binaari, ['--version'], adapterit).trim();
    if (!new RegExp(`^Google Chrome(?: for Testing)? ${SELAINVERSIO.replaceAll('.', '\\.')}\\s*$`).test(versioteksti)) {
        throw new Error(`Chrome-version on oltava ${SELAINVERSIO}; saatiin: ${versioteksti}`);
    }
    return binaari;
}

function tarkistaChrome(juuri, adapterit = {}) {
    const binaari = selainpolku(juuri);
    const versiohakemisto = path.dirname(path.dirname(binaari));
    tarkistaPolku(juuri, path.dirname(binaari));
    if (!olemassa(versiohakemisto)) {
        throw new Error(`Chrome for Testing ${SELAINVERSIO} puuttuu: ${versiohakemisto}. Valmistele se komennolla chrome asenna.`);
    }
    tarkistaPuretut(versiohakemisto);
    return tarkistaBinaari(binaari, adapterit);
}

function tarkistaArkistopolut(luettelo) {
    const polut = luettelo.split('\n');
    if (polut.at(-1) === '') polut.pop();
    if (polut.length === 0) throw new Error('Chrome-arkisto on tyhjä.');
    const nahdyt = new Set();
    for (const arkistopolku of polut) {
        const osat = arkistopolku.replace(/\/$/, '').split('/');
        if (/[\\\x00-\x1f\x7f]/.test(arkistopolku) || osat[0] !== 'chrome-linux64' ||
            osat.some(osa => !osa || osa === '.' || osa === '..') || nahdyt.has(arkistopolku)) {
            throw new Error(`Vaarallinen tai toistuva arkistopolku: ${JSON.stringify(arkistopolku)}`);
        }
        nahdyt.add(arkistopolku);
    }
}

function tarkistaPuretut(kansio) {
    for (const nimi of fs.readdirSync(kansio)) {
        const kohde = path.join(kansio, nimi);
        const tiedot = fs.lstatSync(kohde);
        if (tiedot.isSymbolicLink() || (!tiedot.isFile() && !tiedot.isDirectory())) {
            throw new Error(`Arkistossa on symlinkki tai erikoistiedosto: ${kohde}`);
        }
        if (tiedot.isDirectory()) tarkistaPuretut(kohde);
    }
}

function asennaChrome(juuri, adapterit = {}) {
    if (process.platform !== 'linux' || process.arch !== 'x64') {
        throw new Error('Chrome-valmistelu tukee vain Linux x64 -ympäristöä.');
    }
    const binaari = selainpolku(juuri);
    const versiohakemisto = path.dirname(path.dirname(binaari));
    const valimuisti = path.dirname(versiohakemisto);
    tarkistaPolku(juuri, valimuisti);
    // Myös rikkinäinen symlinkki on olemassa oleva asennus, jota ei korvata.
    if (olemassa(versiohakemisto)) {
        try {
            return tarkistaChrome(juuri, adapterit);
        } catch (virhe) {
            throw new Error(`Olemassa olevaa asennusta ei ylikirjoiteta: ${versiohakemisto}. Tarkista ja poista se itse tarvittaessa. ${virhe.message}`, { cause: virhe });
        }
    }
    tarkistaPolku(juuri, valimuisti, true);
    const staging = fs.mkdtempSync(path.join(valimuisti, `.chrome-${SELAINVERSIO}-`));
    let omaVersiohakemisto = false;
    try {
        const arkisto = path.join(staging, 'chrome.zip');
        const purkukansio = path.join(staging, 'purku');
        fs.mkdirSync(purkukansio);
        // Noin 200 Mt:n arkisto ei ehdi latautua hitaalla yhteydellä oletusajassa.
        suoritaKomento('curl', ['--fail', '--show-error', '--silent', '--proto', '=https', '--output', arkisto, LATAUSOSOITE], adapterit, 1800000);
        suoritaKomento('unzip', ['-tq', arkisto], adapterit);
        tarkistaArkistopolut(suoritaKomento('unzip', ['-Z1', arkisto], adapterit));
        const tiedostotyypit = suoritaKomento('unzip', ['-Z', '-l', arkisto], adapterit);
        if (/^[lbcps]/m.test(tiedostotyypit)) {
            throw new Error('Arkistossa on symlinkki tai erikoistiedosto; purku estettiin.');
        }
        suoritaKomento('unzip', ['-nq', arkisto, '-d', purkukansio], adapterit);
        tarkistaPuretut(purkukansio);
        tarkistaBinaari(path.join(purkukansio, 'chrome-linux64', 'chrome'), adapterit);
        tarkistaPolku(juuri, valimuisti);
        // Eksklusiivinen mkdir estää myös rinnakkaisen asennuksen ylikirjoittamisen.
        fs.mkdirSync(versiohakemisto);
        omaVersiohakemisto = true;
        fs.renameSync(path.join(purkukansio, 'chrome-linux64'), path.dirname(binaari));
        omaVersiohakemisto = false;
        return binaari;
    } finally {
        if (omaVersiohakemisto) fs.rmdirSync(versiohakemisto);
        fs.rmSync(staging, { recursive: true, force: true });
    }
}

function ohje() {
    return `Käyttö: node chrome-testiselain.cjs tarkista | asenna | sovita\n\n` +
        `tarkista: varmista projektin CfT-binäärin suoritusoikeus ja täysi versio.\n` +
        `asenna: valmistele erillinen Chrome ${SELAINVERSIO} (Linux x64) projektin välimuistiin.\n` +
        `sovita: luo versiontulosteen yhteensopivuuskääre jo tarkistetulle binäärille; ei latausta.\n` +
        `Oletus ja --help eivät lataa tai luo tiedostoja.\n` +
        `ZIP-eheystesti ei ole kryptografinen allekirjoituksen tarkistus.\n${VAROITUS}\n`;
}

if (require.main === module) {
    const argumentit = process.argv.slice(2);
    try {
        if (argumentit.length === 0 || (argumentit.length === 1 && argumentit[0] === '--help')) {
            process.stdout.write(ohje());
        } else if (argumentit.length === 1 && ['tarkista', 'asenna', 'sovita'].includes(argumentit[0])) {
            const juuri = path.resolve(__dirname, '../../../..');
            const toiminnot = { tarkista: tarkistaChrome, asenna: asennaChrome, sovita: valmisteleKaare };
            const binaari = toiminnot[argumentit[0]](juuri);
            process.stdout.write(`${binaari}\n${VAROITUS}\n`);
        } else {
            throw new Error(ohje());
        }
    } catch (virhe) {
        process.stderr.write(`${virhe.message}\n`);
        process.exitCode = 1;
    }
}

module.exports = { SELAINVERSIO, selainpolku, tarkistaChrome, asennaChrome, tarkistaArkistopolut, valmisteleKaare, tarkistaKaare, tarkistaKaarepolku };
