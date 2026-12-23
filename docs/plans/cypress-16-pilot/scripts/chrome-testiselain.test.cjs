'use strict';

const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { spawnSync } = require('node:child_process');
const { SELAINVERSIO, selainpolku, tarkistaChrome, asennaChrome, tarkistaArkistopolut, valmisteleKaare, tarkistaKaare } = require('./chrome-testiselain.cjs');

function testijuuri(t) {
  // Scratch pysyy projektissa eikä käytä koneen jaettua väliaikaishakemistoa.
  const juuri = fs.mkdtempSync(path.resolve(__dirname, '../../../../.chrome-test-'));
  t.after(() => fs.rmSync(juuri, { recursive: true, force: true }));
  return juuri;
}

function luoBinaari(binaari) {
  fs.mkdirSync(path.dirname(binaari), { recursive: true });
  fs.writeFileSync(binaari, 'testin fake-binääri', { mode: 0o755 });
}

function adapteri({ versio = SELAINVERSIO, luettelo = 'chrome-linux64/\nchrome-linux64/chrome\n', virhePurussa = false, symlinkki = false, arkistosymlinkki = false } = {}) {
  const kutsut = [];
  return {
    kutsut,
    suorita(komento, argumentit, asetukset) {
      kutsut.push({ komento, argumentit });
      assert.equal(asetukset.shell, false);
      if (komento === 'curl') {
        assert.deepEqual(argumentit.slice(0, 5), ['--fail', '--show-error', '--silent', '--proto', '=https']);
        assert.equal(argumentit.at(-1), `https://storage.googleapis.com/chrome-for-testing-public/${SELAINVERSIO}/linux64/chrome-linux64.zip`);
        fs.writeFileSync(argumentit[6], 'fake-arkisto');
      } else if (komento === 'unzip') {
        if (argumentit[0] === '-Z1') return { status: 0, stdout: luettelo };
        if (argumentit[0] === '-Z') return { status: 0, stdout: arkistosymlinkki ? 'lrwxrwxrwx chrome-linux64/ulkopuoli\n' : '-rwxr-xr-x chrome-linux64/chrome\n' };
        if (argumentit[0] === '-nq') {
          if (virhePurussa) return { status: 1, stderr: 'Permission denied' };
          const kansio = path.join(argumentit[3], 'chrome-linux64');
          luoBinaari(path.join(kansio, 'chrome'));
          if (symlinkki) fs.symlinkSync('/usr', path.join(kansio, 'ulkopuoli'));
        } else {
          assert.equal(argumentit[0], '-tq');
        }
      } else {
        assert.equal(path.basename(komento), 'chrome');
        assert.deepEqual(argumentit, ['--version']);
        return { status: 0, stdout: `Google Chrome for Testing ${versio}\n` };
      }
      return { status: 0, stdout: '' };
    },
  };
}

function valimuisti(juuri) {
  return path.join(juuri, 'node_modules', '.cache');
}

test('väärää tai keskeneräistä olemassa olevaa asennusta ei ylikirjoiteta', t => {
  for (const keskenerainen of [false, true]) {
    const juuri = testijuuri(t);
    const binaari = selainpolku(juuri);
    const versiohakemisto = path.dirname(path.dirname(binaari));
    fs.mkdirSync(versiohakemisto, { recursive: true });
    if (!keskenerainen) luoBinaari(binaari);
    const fake = adapteri({ versio: '159.0.8154.112' });
    assert.throws(() => asennaChrome(juuri, fake), /ei ylikirjoiteta/);
    assert.equal(fake.kutsut.some(kutsu => ['curl', 'unzip'].includes(kutsu.komento)), false);
    if (!keskenerainen) assert.equal(fs.readFileSync(binaari, 'utf8'), 'testin fake-binääri');
    assert.deepEqual(fs.readdirSync(valimuisti(juuri)), [`chrome-${SELAINVERSIO}`]);
  }
});

test('oikea asennus käytetään uudelleen ilman latausta', t => {
  const juuri = testijuuri(t);
  const binaari = selainpolku(juuri);
  luoBinaari(binaari);
  const fake = adapteri();
  assert.equal(asennaChrome(juuri, fake), binaari);
  assert.deepEqual(fake.kutsut.map(kutsu => kutsu.komento), [binaari]);
  assert.equal(tarkistaChrome(juuri, fake), binaari);
});

test('arkistopolut eivät saa poistua kiinnitetystä juurikansiosta', () => {
  for (const polku of ['/etc/passwd', '../chrome-linux64/chrome', 'chrome-linux64/../ulkopuoli', 'muu/chrome', 'chrome-linux64\\chrome', 'chrome-linux64//chrome', 'chrome-linux64/chrome\nchrome-linux64/chrome']) {
    assert.throws(() => tarkistaArkistopolut(`${polku}\n`), /arkistopolku/);
  }
  assert.throws(() => tarkistaArkistopolut(''), /tyhjä/);
  assert.doesNotThrow(() => tarkistaArkistopolut('chrome-linux64/\nchrome-linux64/chrome\n'));
});

test('vaarallinen arkisto hylätään ennen purkua ja staging siivotaan', t => {
  const juuri = testijuuri(t);
  const fake = adapteri({ luettelo: 'chrome-linux64/../../ulkopuoli\n' });
  assert.throws(() => asennaChrome(juuri, fake), /arkistopolku/);
  assert.equal(fake.kutsut.some(kutsu => kutsu.argumentit[0] === '-nq'), false);
  assert.deepEqual(fs.readdirSync(valimuisti(juuri)), []);
});

test('arkiston symlinkki hylätään ennen purkua', t => {
  const juuri = testijuuri(t);
  const fake = adapteri({ arkistosymlinkki: true });
  assert.throws(() => asennaChrome(juuri, fake), /symlinkki/);
  assert.equal(fake.kutsut.some(kutsu => kutsu.argumentit[0] === '-nq'), false);
  assert.deepEqual(fs.readdirSync(valimuisti(juuri)), []);
});

test('valmistelu julkaisee vain tarkistetun binäärin ja siivoaa stagingin', t => {
  const juuri = testijuuri(t);
  const fake = adapteri();
  assert.equal(asennaChrome(juuri, fake), selainpolku(juuri));
  assert.equal(fs.readFileSync(selainpolku(juuri), 'utf8'), 'testin fake-binääri');
  assert.deepEqual(fs.readdirSync(valimuisti(juuri)), [`chrome-${SELAINVERSIO}`]);
  assert.deepEqual(fake.kutsut.slice(0, 4).map(kutsu => kutsu.komento), ['curl', 'unzip', 'unzip', 'unzip']);
});

test('purkuvirhe, väärä versio ja symlinkki eivät julkaise asennusta tai toista mutaatioita', t => {
  for (const asetukset of [{ virhePurussa: true }, { versio: '157.0.8103.79' }, { symlinkki: true }]) {
    const juuri = testijuuri(t);
    const fake = adapteri(asetukset);
    assert.throws(() => asennaChrome(juuri, fake), /Permission denied|Chrome-version|symlinkki/);
    assert.deepEqual(fs.readdirSync(valimuisti(juuri)), []);
    assert.equal(fake.kutsut.filter(kutsu => kutsu.komento === 'curl').length, 1);
  }
});

test('välimuistin ja binäärin symlinkkejä ei seurata', t => {
  const juuri = testijuuri(t);
  const ulkopuoli = testijuuri(t);
  fs.symlinkSync(ulkopuoli, path.join(juuri, 'node_modules'));
  const fake = adapteri();
  assert.throws(() => asennaChrome(juuri, fake), /turvaton/);
  assert.deepEqual(fs.readdirSync(ulkopuoli), []);
  assert.equal(fake.kutsut.length, 0);

  const toinenJuuri = testijuuri(t);
  const binaari = selainpolku(toinenJuuri);
  fs.mkdirSync(path.dirname(binaari), { recursive: true });
  fs.symlinkSync(path.join(ulkopuoli, 'puuttuva-chrome'), binaari);
  assert.throws(() => tarkistaChrome(toinenJuuri, fake), /symlinkki/);
  assert.equal(fake.kutsut.length, 0);
});

test('puuttuva asennus ohjaa valmisteluun ilman komentoja', t => {
  const juuri = testijuuri(t);
  const fake = adapteri();
  assert.throws(() => tarkistaChrome(juuri, fake), /puuttuu: .*chrome asenna/);
  assert.equal(fake.kutsut.length, 0);
});

test('suoritusoikeus tarkistetaan ennen version kysymistä', t => {
  const juuri = testijuuri(t);
  const binaari = selainpolku(juuri);
  fs.mkdirSync(path.dirname(binaari), { recursive: true });
  fs.writeFileSync(binaari, 'ei suoritusoikeutta', { mode: 0o600 });
  const fake = adapteri();
  assert.throws(() => tarkistaChrome(juuri, fake), { code: 'EACCES' });
  assert.equal(fake.kutsut.length, 0);
});

function luoTestiselain(juuri, versio = '157.0.8103.78') {
  const binaari = selainpolku(juuri);
  fs.mkdirSync(path.dirname(binaari), { recursive: true });
  fs.writeFileSync(binaari, `#!${process.execPath}\n` +
    `const argumentit = process.argv.slice(2);\n` +
    `if (argumentit.length === 1 && argumentit[0] === '--version') {\n` +
    `  console.log('Google Chrome for Testing ${versio}');\n` +
    `} else {\n` +
    `  console.log(JSON.stringify({ argumentit, tyohakemisto: process.cwd() }));\n` +
    `  console.error('selaimen virhetuloste');\n` +
    `  process.exitCode = 7;\n` +
    `}\n`, { mode: 0o755 });
  return binaari;
}

test('yhteensopivuuskääre antaa Cypressille numeerisen version myös CfT:n loppuvälilyönneillä', t => {
  for (const loppu of ['', ' ', '   ']) {
    const juuri = testijuuri(t);
    const binaari = luoTestiselain(juuri, '157.0.8103.78' + loppu);
    const alkuperainen = fs.readFileSync(binaari, 'utf8');
    let kaare;
    assert.doesNotThrow(() => { kaare = valmisteleKaare(juuri); });
    const tulos = spawnSync(kaare, ['--version'], { encoding: 'utf8' });
    assert.equal(tulos.status, 0, tulos.stderr);
    assert.equal(tulos.stdout, 'Google Chrome 157.0.8103.78\n');
    assert.equal(fs.readFileSync(binaari, 'utf8'), alkuperainen);
    assert.equal(tarkistaKaare(juuri), kaare);
    assert.equal(valmisteleKaare(juuri), kaare);
  }
});

test('yhteensopivuuskääre välittää käynnistysargumentit, työhakemiston ja exit-koodin', t => {
  const juuri = testijuuri(t);
  luoTestiselain(juuri);
  let kaare;
  assert.doesNotThrow(() => { kaare = valmisteleKaare(juuri); });
  for (const argumentit of [
    ['about:blank', '--user-data-dir=polku jossa välilyönti', '--proxy-server=http://localhost:12345'],
    ['--version', '--muu-argumentti'],
  ]) {
    const tulos = spawnSync(kaare, argumentit, { cwd: juuri, encoding: 'utf8' });
    assert.equal(tulos.status, 7);
    assert.deepEqual(JSON.parse(tulos.stdout), { argumentit, tyohakemisto: juuri });
    assert.equal(tulos.stderr, 'selaimen virhetuloste\n');
  }
});

test('yhteensopivuuskääre ei peitä binäärin myöhemmin vaihtunutta versiota', t => {
  const juuri = testijuuri(t);
  luoTestiselain(juuri);
  let kaare;
  assert.doesNotThrow(() => { kaare = valmisteleKaare(juuri); });
  luoTestiselain(juuri, '159.0.8154.112');
  const tulos = spawnSync(kaare, ['--version'], { encoding: 'utf8' });
  assert.equal(tulos.status, 1);
  assert.equal(tulos.stdout, '');
  assert.match(tulos.stderr, /Chrome-version/);
  assert.throws(() => tarkistaKaare(juuri), /Chrome-version/);
});

test('oletus ja --help tulostavat vain ohjeen', t => {
  const juuri = testijuuri(t);
  for (const argumentit of [[], ['--help']]) {
    const tulos = spawnSync(process.execPath, [path.join(__dirname, 'chrome-testiselain.cjs'), ...argumentit], {
      cwd: juuri, encoding: 'utf8', timeout: 10000,
    });
    assert.equal(tulos.status, 0, tulos.stderr);
    assert.match(tulos.stdout, /Käyttö:/);
    assert.match(tulos.stdout, /vanhentunut/);
    assert.deepEqual(fs.readdirSync(juuri), []);
  }
});
