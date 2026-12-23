const fs = require('node:fs');
const path = require('node:path');

const ENTITEETIT = { '&lt;': '<', '&gt;': '>', '&quot;': '"', '&apos;': "'", '&amp;': '&' };

function puraXml(teksti) {
    return teksti.replace(/&(?:lt|gt|quot|apos|amp);/g, osa => ENTITEETIT[osa]);
}

function attribuutti(tagi, nimi) {
    return tagi.match(new RegExp('\\s' + nimi + '="([^"]*)"'))?.[1];
}

// Lukee vain ajon aikana kirjoitetut JUnit-tiedostot, jotka koskevat valittuja speksejä.
function lueJunit(hakemisto, alkuMs, speksit) {
    const tulokset = new Map();
    if (!fs.existsSync(hakemisto)) return tulokset;
    for (const nimi of fs.readdirSync(hakemisto).filter(nimi => nimi.endsWith('.xml'))) {
        const tiedosto = path.join(hakemisto, nimi);
        const muokattu = fs.statSync(tiedosto).mtimeMs;
        if (muokattu < alkuMs) continue;
        const xml = fs.readFileSync(tiedosto, 'utf8');
        const speksi = xml.match(/<testsuite\s[^>]*\sfile="([^"]+)"/)?.[1];
        if (!speksit.includes(speksi)) continue;
        const juuri = xml.match(/<testsuites\s[^>]*>/)?.[0] ?? '';
        const testit = Number(attribuutti(juuri, 'tests') ?? 0);
        const epaonnistuneet = Number(attribuutti(juuri, 'failures') ?? 0);
        const ohitetut = (xml.match(/<skipped\b/g) ?? []).length;
        const virheet = [...xml.matchAll(/<testcase\s[^>]*name="([^"]*)"[^>]*>\s*<failure\s[^>]*message="([^"]*)"/g)]
            .map(([, testi, viesti]) => ({ testi: puraXml(testi), viesti: puraXml(viesti).split('\n')[0].slice(0, 300) }));
        const aiempi = tulokset.get(speksi);
        if (aiempi && aiempi.muokattu > muokattu) continue;
        tulokset.set(speksi, {
            testit, epaonnistuneet, ohitetut,
            onnistuneet: testit - epaonnistuneet - ohitetut,
            sekunnit: Number(attribuutti(juuri, 'time') ?? 0),
            virheet, muokattu,
        });
    }
    return tulokset;
}

function kesto(sekunnit) {
    const kokonaiset = Math.round(sekunnit);
    return Math.floor(kokonaiset / 60) + ':' + String(kokonaiset % 60).padStart(2, '0');
}

// Askel siirtää tunnistetta sarjan sisällä, koska progress-logiin ei kirjoiteta kesken sarjan.
function seuraavaAjotunniste(progressLog, askel = 0) {
    const numerot = [...progressLog.matchAll(/^\| R-(\d{3}) \|/gm)].map(osuma => Number(osuma[1]));
    return 'R-' + String(Math.max(0, ...numerot) + 1 + askel).padStart(3, '0');
}

// Cypressin (Run Finished) -alatunnisteen kokonaiskesto, esim. 02:31, 1:02:03 tai 523ms.
function cypressKesto(loppuosa = []) {
    for (const rivi of loppuosa ?? []) {
        const osuma = rivi.match(/(?:All specs passed!|\d+ of \d+ failed \(\d+%\)|The run was canceled)\s+(\d+ms|(?:\d+:)?\d{2}:\d{2})(?:\s|$)/);
        if (osuma) return osuma[1];
    }
    return null;
}

function ajoOnnistui(ajo, tulokset, speksit) {
    return ajo.koodi === 0 && !ajo.rajapysaytys &&
        speksit.every(speksi => tulokset.has(speksi) && tulokset.get(speksi).epaonnistuneet === 0);
}

// Progress-logiin sopiva rivi; Notes jää englanniksi lokin kielisäännön mukaisesti.
function muodostaRivi({ tunniste, pvm, vaihe, versio, tyokuorma, speksit, tulokset, ajo, loki }) {
    const puuttuvat = speksit.filter(speksi => !tulokset.has(speksi));
    const valmiit = speksit.filter(speksi => tulokset.has(speksi)).map(speksi => tulokset.get(speksi));
    const summa = kentta => valmiit.reduce((yhteensa, tulos) => yhteensa + tulos[kentta], 0);
    const lyhyt = speksi => path.basename(speksi);
    const tulos = (puuttuvat.length ? 'Incomplete; no JUnit result for ' + puuttuvat.map(lyhyt).join(', ') + '. Completed: ' : '') +
        summa('testit') + ' tests: ' + summa('onnistuneet') + ' passed, ' + summa('epaonnistuneet') + ' failed, ' +
        summa('ohitetut') + ' pending/skipped';
    const huomiot = [
        'Exit ' + ajo.koodi,
        ajo.rajapysaytys ? 'stopped at hang bound' : 'no hang stop',
        'actual `Running:` order: ' + (ajo.jarjestys.length ? ajo.jarjestys.join(', ') : 'none'),
        'log `' + loki + '`',
    ].join('; ') + '.';
    return '| ' + [
        tunniste,
        pvm,
        vaihe === 'baseline' ? 'Phase 1 baseline' : 'Target 16.x',
        versio,
        tyokuorma === 'kaikki' ? 'All three pilot specs' : '`' + lyhyt(speksit[0]) + '`',
        tulos,
        cypressKesto(ajo.loppuosa) ?? (puuttuvat.length || valmiit.length === 0 ? '—' : kesto(summa('sekunnit')) + ' (JUnit)'),
        huomiot,
    ].join(' | ') + ' |';
}

function tulostaYhteenveto({ speksit, tulokset, ajo, loki, rivi }, kirjoita = console.log) {
    kirjoita('--- Ajon yhteenveto (koko tuloste: ' + loki + ')');
    for (const speksi of speksit) {
        const tulos = tulokset.get(speksi);
        if (!tulos) {
            kirjoita(path.basename(speksi) + ': ei JUnit-tulosta');
            continue;
        }
        kirjoita(path.basename(speksi) + ': ' + tulos.onnistuneet + '/' + tulos.testit + ' passed, ' +
            tulos.epaonnistuneet + ' failed, ' + tulos.ohitetut + ' pending/skipped, ' + kesto(tulos.sekunnit));
        for (const virhe of tulos.virheet.slice(0, 5)) kirjoita('  ✖ ' + virhe.testi + ': ' + virhe.viesti);
        if (tulos.virheet.length > 5) kirjoita('  … ' + (tulos.virheet.length - 5) + ' muuta virhettä lokissa');
    }
    if (ajo.loppuosa.length) {
        kirjoita('--- Cypressin loppuyhteenveto');
        for (const tekstirivi of ajo.loppuosa) kirjoita(tekstirivi);
    }
    if (ajo.koodi !== 0) {
        kirjoita('--- Lokin viimeiset rivit (ilman JUnit-XML:ää)');
        for (const tekstirivi of ajo.hanta) kirjoita(tekstirivi);
    }
    kirjoita('--- Progress-log-rivin luonnos (tarkista ja lisää löydökset ennen kirjausta)');
    kirjoita(rivi);
}

module.exports = { lueJunit, seuraavaAjotunniste, cypressKesto, ajoOnnistui, muodostaRivi, tulostaYhteenveto, kesto };
