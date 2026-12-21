'use strict';

const fs = require('node:fs');
const path = require('node:path');

// Rajat ovat vain täällä; dokumentit eivät toista lukuja.
const KOKORAJA = 20000;
const VAROITUSRAJA = 16000;
const NYKYTILAN_KOHTIA = 6;
const AJORIVIN_RAJA = 700;
const AVOIMEN_LOYDOKSEN_RAJA = 1200;
const RATKAISTUN_LOYDOKSEN_RAJA = 1000;
const LOKIN_OSIOT = ['Logging rules', 'Current state', 'Open findings', 'Run log', 'Resolved findings'];
// Väliaikaiset työsuunnitelmat saavat sisältää päivämääriä ja skills-polun; poista rivit, kun tiedostot poistetaan.
const TYOSUUNNITELMAT = [];
const SKILLS_POLKU = '.github/skills';
const PVM = /\b\d{4}-\d{2}-\d{2}\b/;

function etsiMarkdown(hakemisto, juuri = hakemisto) {
    const tiedostot = [];
    for (const kohta of fs.readdirSync(hakemisto, { withFileTypes: true })) {
        if (kohta.name === 'node_modules' || kohta.name.startsWith('.')) continue;
        const polku = path.join(hakemisto, kohta.name);
        if (kohta.isDirectory()) tiedostot.push(...etsiMarkdown(polku, juuri));
        else if (kohta.name.endsWith('.md')) tiedostot.push(path.relative(juuri, polku).split(path.sep).join('/'));
    }
    return tiedostot.sort();
}

// Palauttaa rivit ja tiedon siitä, onko rivi aidattu koodilohko (aitarivit mukaan lukien).
function jasennaRivit(teksti) {
    let aita = null;
    return teksti.split('\n').map((rivi, indeksi) => {
        const osuma = rivi.match(/^\s*(`{3,}|~{3,})/);
        if (aita) {
            if (osuma && osuma[1][0] === aita[0] && osuma[1].length >= aita.length) aita = null;
            return { rivi, numero: indeksi + 1, koodia: true };
        }
        if (osuma) {
            aita = osuma[1];
            return { rivi, numero: indeksi + 1, koodia: true };
        }
        return { rivi, numero: indeksi + 1, koodia: false };
    });
}

function poistaInlineKoodi(rivi) {
    return rivi.replace(/(`+)[\s\S]*?\1/g, osuma => ' '.repeat(osuma.length));
}

function slug(otsikko) {
    return otsikko
        .toLowerCase()
        .replace(/[^\p{L}\p{N} \-_]/gu, '')
        .replace(/ /g, '-');
}

function otsikot(rivit) {
    const tulos = [];
    for (const { rivi, numero, koodia } of rivit) {
        if (koodia) continue;
        const osuma = rivi.match(/^(#{1,6})\s+(.*?)\s*#*\s*$/);
        if (osuma) tulos.push({ taso: osuma[1].length, teksti: osuma[2], numero });
    }
    return tulos;
}

function ankkurit(rivit) {
    const kaytetyt = new Map();
    const tulos = new Set();
    for (const { teksti } of otsikot(rivit)) {
        const perus = slug(teksti);
        const maara = kaytetyt.get(perus) ?? 0;
        kaytetyt.set(perus, maara + 1);
        tulos.add(maara === 0 ? perus : perus + '-' + maara);
    }
    return tulos;
}

function linkit(rivi) {
    const puhdas = poistaInlineKoodi(rivi);
    return [...puhdas.matchAll(/]\(([^)\s]+)(?:\s+"[^"]*")?\)/g)].map(osuma => osuma[1]);
}

function osiot(rivit, taso) {
    const tulos = [];
    for (const otsikko of otsikot(rivit)) {
        if (otsikko.taso <= taso && tulos.length) tulos.at(-1).loppu = otsikko.numero - 1;
        if (otsikko.taso === taso) tulos.push({ nimi: otsikko.teksti, alku: otsikko.numero, loppu: rivit.length });
    }
    return tulos;
}

function tarkistaProgressLog(tiedosto, rivit, virhe) {
    const osuudet = osiot(rivit, 2);
    const nimet = osuudet.map(osio => osio.nimi);
    if (JSON.stringify(nimet) !== JSON.stringify(LOKIN_OSIOT)) {
        virhe(tiedosto, osuudet[0]?.alku ?? 1, 'H2-osioiden pitää olla järjestyksessä: ' + LOKIN_OSIOT.join(', ') + '; nyt: ' + nimet.join(', '));
        return;
    }
    const osio = nimi => osuudet.find(o => o.nimi === nimi);
    const sisalla = (nimi, numero) => numero >= osio(nimi).alku && numero <= osio(nimi).loppu;
    const nykytila = rivit.filter(r => !r.koodia && sisalla('Current state', r.numero) && /^[-*] /.test(r.rivi));
    if (nykytila.length > NYKYTILAN_KOHTIA) {
        virhe(tiedosto, nykytila[NYKYTILAN_KOHTIA].numero, 'Current state: enintään ' + NYKYTILAN_KOHTIA + ' kohtaa, nyt ' + nykytila.length);
    }
    let edellinen = 0;
    const loydokset = new Set();
    for (const { rivi, numero, koodia } of rivit) {
        if (koodia) continue;
        const koko = Buffer.byteLength(rivi);
        const ajo = rivi.match(/^\| R-(\d{3}) \|/);
        if (ajo) {
            const nro = Number(ajo[1]);
            if (!sisalla('Run log', numero)) virhe(tiedosto, numero, 'R-' + ajo[1] + ' on Run log -osion ulkopuolella');
            if (nro <= edellinen) virhe(tiedosto, numero, 'R-' + ajo[1] + ': ajotunnisteiden pitää olla nousevia ja yksilöllisiä');
            if (koko > AJORIVIN_RAJA) virhe(tiedosto, numero, 'R-' + ajo[1] + ': rivi ' + koko + ' tavua, raja ' + AJORIVIN_RAJA);
            edellinen = Math.max(edellinen, nro);
        }
        const loydos = rivi.match(/^\| F-(\d{3}) \|/);
        if (loydos) {
            const tunniste = 'F-' + loydos[1];
            if (loydokset.has(tunniste)) virhe(tiedosto, numero, tunniste + ' esiintyy useammin kuin kerran');
            loydokset.add(tunniste);
            const tila = (rivi.split('|')[2] ?? '').trim();
            const ratkaistu = tila.startsWith('resolved');
            const odotettu = ratkaistu ? 'Resolved findings' : 'Open findings';
            if (!sisalla(odotettu, numero)) virhe(tiedosto, numero, tunniste + ' kuuluu osioon ' + odotettu);
            const raja = ratkaistu ? RATKAISTUN_LOYDOKSEN_RAJA : AVOIMEN_LOYDOKSEN_RAJA;
            if (koko > raja) virhe(tiedosto, numero, tunniste + ': rivi ' + koko + ' tavua, raja ' + raja);
        }
    }
}

function tarkistaPaatokset(tiedosto, rivit, virhe) {
    let aiheenAlla = false;
    for (const { rivi, numero, koodia } of rivit) {
        if (koodia) continue;
        const otsikko = rivi.match(/^(#{1,6})\s/);
        if (otsikko) aiheenAlla = otsikko[1].length === 3;
        if (aiheenAlla && /^- /.test(rivi) && !/^- (\d{4}-\d{2}-\d{2}|Standing) — /.test(rivi)) {
            virhe(tiedosto, numero, 'Päätöksen pitää alkaa "- YYYY-MM-DD — " tai "- Standing — "');
        }
    }
}

function pvmSallittu(tiedosto, rivi, tyosuunnitelmat) {
    if (['progress-log.md', 'decisions.md', ...tyosuunnitelmat].includes(tiedosto)) return true;
    if (/^(Snapshot|Provenance):/.test(rivi)) return true;
    return tiedosto === 'references/README.md' && rivi.startsWith('| S');
}

function tarkista(juuri, tyosuunnitelmat = TYOSUUNNITELMAT) {
    const virheet = [];
    const varoitukset = [];
    const koot = [];
    const virhe = (tiedosto, rivi, viesti) => virheet.push(tiedosto + ':' + rivi + ': ' + viesti);
    const tiedostot = etsiMarkdown(juuri);
    const sisallot = new Map(tiedostot.map(t => [t, jasennaRivit(fs.readFileSync(path.join(juuri, t), 'utf8'))]));
    const ankkurivarasto = new Map();
    const ankkuritTiedostolle = absoluuttinen => {
        if (!ankkurivarasto.has(absoluuttinen)) {
            ankkurivarasto.set(absoluuttinen, ankkurit(jasennaRivit(fs.readFileSync(absoluuttinen, 'utf8'))));
        }
        return ankkurivarasto.get(absoluuttinen);
    };

    for (const tiedosto of tiedostot) {
        const absoluuttinen = path.join(juuri, tiedosto);
        const rivit = sisallot.get(tiedosto);
        const tavut = fs.statSync(absoluuttinen).size;
        koot.push({ tiedosto, tavut });
        if (tavut > KOKORAJA) virhe(tiedosto, 1, 'koko ' + tavut + ' tavua ylittää rajan ' + KOKORAJA);
        else if (tavut > VAROITUSRAJA) varoitukset.push(tiedosto + ': koko ' + tavut + ' tavua ylittää varoitusrajan ' + VAROITUSRAJA);

        const tyosuunnitelma = tyosuunnitelmat.includes(tiedosto);
        for (const { rivi, numero, koodia } of rivit) {
            if (!tyosuunnitelma && rivi.includes(SKILLS_POLKU)) virhe(tiedosto, numero, 'viittaus polkuun ' + SKILLS_POLKU);
            if (koodia) continue;
            if (PVM.test(poistaInlineKoodi(rivi)) && !pvmSallittu(tiedosto, rivi, tyosuunnitelmat)) virhe(tiedosto, numero, 'päivämäärä vain lokitiedostoissa tai Snapshot:/Provenance:-rivillä');
            for (const kohde of linkit(rivi)) {
                if (/^(https?:|mailto:)/.test(kohde)) continue;
                const [polku, ankkuri] = kohde.split('#');
                const kohdetiedosto = polku ? path.resolve(path.dirname(absoluuttinen), decodeURIComponent(polku)) : absoluuttinen;
                if (!fs.existsSync(kohdetiedosto)) {
                    virhe(tiedosto, numero, 'linkin kohde puuttuu: ' + kohde);
                    continue;
                }
                if (ankkuri !== undefined && kohdetiedosto.endsWith('.md') && !ankkuritTiedostolle(kohdetiedosto).has(ankkuri)) {
                    virhe(tiedosto, numero, 'ankkuri puuttuu: ' + kohde);
                }
            }
        }
        if (tiedosto === 'progress-log.md') tarkistaProgressLog(tiedosto, rivit, virhe);
        if (tiedosto === 'decisions.md') tarkistaPaatokset(tiedosto, rivit, virhe);
    }
    return { virheet, varoitukset, koot };
}

function kokotaulukko(koot) {
    const rivit = ['| Tiedosto | Tavua | % rajasta |', '| --- | ---: | ---: |'];
    for (const { tiedosto, tavut } of koot) {
        const merkki = tavut > KOKORAJA ? ' ✖' : tavut > VAROITUSRAJA ? ' ⚠' : '';
        rivit.push('| ' + tiedosto + ' | ' + tavut + ' | ' + Math.round((tavut / KOKORAJA) * 100) + ' %' + merkki + ' |');
    }
    return rivit.join('\n');
}

function aja(juuri = path.resolve(__dirname, '..'), kirjoita = console.log) {
    const { virheet, varoitukset, koot } = tarkista(juuri);
    kirjoita(kokotaulukko(koot));
    for (const varoitus of varoitukset) kirjoita('VAROITUS ' + varoitus);
    for (const viesti of virheet) kirjoita(viesti);
    kirjoita(virheet.length ? virheet.length + ' virhettä.' : 'Dokumenttitarkistus OK.');
    return virheet.length ? 1 : 0;
}

module.exports = { tarkista, aja, slug, ankkurit, jasennaRivit, KOKORAJA, VAROITUSRAJA, TYOSUUNNITELMAT };

if (require.main === module) process.exitCode = aja();
