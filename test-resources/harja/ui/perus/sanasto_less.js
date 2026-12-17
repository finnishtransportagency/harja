/** @file Lukee CSS-luokat ja niiden LESS-sijainnit Clojure-testeille */
const fs = require('node:fs');
const path = require('node:path');


/**
 * Lukee yhden CSS-escapen, esimerkiksi \2d muuttuu väliviivaksi
 *
 * @param {string} teksti - CSS tai sen osa
 * @param {number} escapeIndeksi - Escapen aloittavan kenoviivan indeksi
 * @returns {{merkki: string, seuraavaIndeksi: number}} Merkki ja ensimmäinen indeksi escapen jälkeen
 */
function lueCssEscape(teksti, escapeIndeksi) {
    const alku = escapeIndeksi + 1;
    let loppu = alku;

    while (loppu < teksti.length 
    && loppu < alku + 6 
    && /[0-9a-f]/i.test(teksti[loppu])) {
        loppu++;
    }

    if (loppu === alku) {
        return { 
            merkki: teksti[alku] || '', seuraavaIndeksi: alku + 1 
        };
    }

    const koodi = Number.parseInt(teksti.slice(alku, loppu), 16);

    // Hex-escapen perässä oleva välilyönti kuuluu escapeen, esim. .ui-vali\2d keski
    if (loppu < teksti.length && /\s/.test(teksti[loppu])) {
        loppu++;
    }

    const merkki = koodi > 0 && koodi <= 0x10ffff
        ? String.fromCodePoint(koodi)
        : '\ufffd';

    return { merkki, seuraavaIndeksi: loppu };
}


/**
 * Lukee luokan nimen pisteen jälkeen ja purkaa nimen CSS-escapet
 *
 * @param {string} selector - Selector tai pilkuilla erotettu selector-lista
 * @param {number} pisteenIndeksi - Luokkaa edeltävän pisteen indeksi
 * @returns {{nimi: string, seuraavaIndeksi: number}} Luokan nimi ja ensimmäinen indeksi nimen jälkeen
 */
function lueLuokanNimi(selector, pisteenIndeksi) {
    let nimi = '';
    let indeksi = pisteenIndeksi + 1;

    while (indeksi < selector.length) {
        const merkki = selector[indeksi];

        if (merkki === '\\') {
            const escape = lueCssEscape(selector, indeksi);
            nimi += escape.merkki;
            indeksi = escape.seuraavaIndeksi;
            continue;
        }

        if (!/[a-z0-9_-]/i.test(merkki) 
            && selector.charCodeAt(indeksi) < 128) {
            break;
        }

        nimi += merkki;
        indeksi++;
    }

    return { 
        nimi, seuraavaIndeksi: indeksi 
    };
}


/**
 * Tekee CSS:stä kaksi versiota niin, että indeksit täsmäävät source mapiin
 * Molemmista peitetään kommentit. Aaltosulut kuten [data-x="{"] peitetään vain sääntöjen haussa
 *
 * @param {string} css - Käännetty CSS
 * @returns {{ilmanKommentteja: string, saantojenHakuun: string}} Selectorien ja sääntöjen lukemiseen käytettävät tekstit
 */
function peitaKommentitJaTekstinSulut(css) {
    
    let lainausmerkki = '';
    const saantojenHakuun = css.split('');
    const ilmanKommentteja = css.split('');

    for (let indeksi = 0; indeksi < css.length; indeksi++) 
    {
        const merkki = css[indeksi];

        if (merkki === '\\') {
            indeksi++;
            continue;
        }

        if (lainausmerkki) {
            if (merkki === lainausmerkki) {
                lainausmerkki = '';
            } else if (merkki === '{' || merkki === '}') {
                saantojenHakuun[indeksi] = ' ';
            }
            continue;
        }

        if (merkki === '"' || merkki === "'") {
            lainausmerkki = merkki;
            continue;
        }

        if (!css.startsWith('/*', indeksi)) {
            continue;
        }

        const kommentinLoppu = css.indexOf('*/', indeksi + 2);

        if (kommentinLoppu === -1) {
            throw new Error('Sulkematon CSS-kommentti');
        }

        for (let kohta = indeksi; kohta < kommentinLoppu + 2; kohta++) {
            if (css[kohta] !== '\n' && css[kohta] !== '\r') {
                ilmanKommentteja[kohta] = ' ';
                saantojenHakuun[kohta] = ' ';
            }
        }

        indeksi = kommentinLoppu + 1;
    }

    return {
        ilmanKommentteja: ilmanKommentteja.join(''),
        saantojenHakuun: saantojenHakuun.join(''),
    };
}


/**
 * Lukee selectorit ja niiden luokat
 * Esim. :is(.a, .b) on yksi selector, jossa on kaksi luokkaa, ja [href=".pdf"] ei sisällä luokkaa
 *
 * @param {string} selectorLista - Yhden CSS-säännön selectorit ennen avaavaa aaltosulkua
 * @yields {{teksti: string, alku: number, luokat: Array<{nimi: string, indeksiSelectorListassa: number}>}}
 *   Selector ja sen luokat. Indeksit lasketaan koko selector-listan alusta
 */
function* lueSelectorit(selectorLista) {

    let luokat = [];
    let lainausmerkki = '';
    
    let selectorAlku = 0;
    let sulkujenSyvyys = 0;
    let attribuutinSyvyys = 0;
    
    for (let indeksi = 0; indeksi < selectorLista.length; indeksi++) 
    {
        const merkki = selectorLista[indeksi];

        if (merkki === '\\') {
            const { seuraavaIndeksi } = lueCssEscape(selectorLista, indeksi);
            indeksi = seuraavaIndeksi - 1;
            continue;
        }

        if (lainausmerkki) {
            if (merkki === lainausmerkki) {
                lainausmerkki = '';
            }
            continue;
        }

        if (merkki === '"' || merkki === "'") {
            lainausmerkki = merkki;
            continue;
        }

        if (merkki === '[') {
            attribuutinSyvyys++;
        } else if (merkki === ']') {
            attribuutinSyvyys--;
        } else if (attribuutinSyvyys) {
            continue;
        } else if (merkki === '(') {
            sulkujenSyvyys++;
        } else if (merkki === ')') {
            sulkujenSyvyys--;
        } else if (merkki === ',' && !sulkujenSyvyys) {
            yield {
                teksti: selectorLista.slice(selectorAlku, indeksi),
                alku: selectorAlku,
                luokat,
            };

            selectorAlku = indeksi + 1;
            luokat = [];
        } else if (merkki === '.') {
            const { nimi, seuraavaIndeksi } = lueLuokanNimi(selectorLista, indeksi);

            if (nimi) {
                luokat.push({ nimi, indeksiSelectorListassa: indeksi });
            }
            indeksi = seuraavaIndeksi - 1;
        }
    }

    yield {
        teksti: selectorLista.slice(selectorAlku),
        alku: selectorAlku,
        luokat,
    };
}


/**
 * Käy CSS-säännöt läpi ja laskee jokaisen luokan sijainnin koko CSS:ssä
 *
 * @param {string} css - Käännetty CSS
 * @yields {{nimi: string, selector: string, saantoStack: string[], saannonAlku: number,
 *   selectorAlku: number, cssIndeksi: number}} Luokka, sen selector ja sijainti
 */
function* lueLuokat(css) {
    const { ilmanKommentteja, saantojenHakuun } = peitaKommentitJaTekstinSulut(css);
    const saantoStack = [];

    for (const osuma of saantojenHakuun.matchAll(/([^{}]*)\{|\}/g)) {
        if (osuma[0] === '}') {
            saantoStack.pop();
            continue;
        }

        const header = osuma[1].trim();

        if (header.startsWith('@')) {
            saantoStack.push(header.replace(/\s+/g, ' '));
            continue;
        }

        const saannonAlku = osuma.index;
        const headerinLoppu = saannonAlku + osuma[1].length;
        const selectorLista = ilmanKommentteja.slice(saannonAlku, headerinLoppu);

        for (const { teksti, alku, luokat } of lueSelectorit(selectorLista)) 
        {
            const selector = teksti.trim().replace(/\s+/g, ' ');

            for (const { nimi, indeksiSelectorListassa } of luokat) {
                yield {
                    nimi,
                    selector,
                    saantoStack,
                    saannonAlku,
                    selectorAlku: alku,
                    cssIndeksi: saannonAlku + indeksiSelectorListassa,
                };
            }
        }
        saantoStack.push('');
    }
}


/**
 * Laskee source mapin rivin ja sarakkeen tekstin indeksistä
 *
 * @param {string} teksti - CSS- tai LESS-teksti
 * @param {number} indeksi - Merkin indeksi tekstissä
 * @returns {[number, number]} Rivi alkaa yhdestä, sarake nollasta
 */
function riviJaSarake(teksti, indeksi) {
    const rivit = teksti.slice(0, indeksi).split('\n');
    
    return [
        rivit.length, 
        rivit[rivit.length - 1].length
    ];
}


/**
 * Poimii LESS-säännöstä pelkät luokkaselectorit kuten .ui-vali-keski
 *
 * @param {Array<{elements: Array<{value: unknown}>, _index: number}>} selectors - LESS-parserin selectorit
 * @param {string} lessTeksti - Säännön sisältävän LESS-tiedoston teksti
 * @returns {Map<string, [number, number]>} Luokan nimi ja selectorin rivi sekä sarake
 */
function lueSaannonLuokat(selectors, lessTeksti) {
    const luokat = new Map();

    for (const { elements, _index } of selectors) 
    {
        const selector = elements[0]?.value;
        const yksiLuokka = elements.length === 1
            && typeof selector === 'string'
            && /^\.[a-zA-Z_][\w-]*$/.test(selector);

        if (yksiLuokka) {
            luokat.set(selector.slice(1), riviJaSarake(lessTeksti, _index));
        }
    }
    return luokat;
}


/**
 * Yhdistää sisäkkäisen @media-säännön tuottamat luokat alkuperäiseen LESS-sääntöön
 * Näin testi ei ilmoita samasta säännöstä turhaan duplikaattia
 *
 * @param {Map<string, [number, number]>} alkuperat - Map, johon löytyneet sijainnit lisätään
 * @param {Object} solmu - LESS-parserin palauttama solmu
 * @param {string} tiedosto - LESS-tiedoston polku suhteessa projektin juureen
 * @param {string} lessTeksti - Tiedoston LESS-teksti
 * @param {Map<string, [number, number]>} [parentLuokat] - Ylemmän säännön luokat ja niiden sijainnit
 */
function lisaaMediaAlkuperat(
    alkuperat, 
    solmu, 
    tiedosto, 
    lessTeksti, 
    parentLuokat = new Map()) 
{
    let luokat = parentLuokat;

    if (solmu.type === 'Ruleset' && solmu.selectors) 
    {
        const pelkatParentSelectorit = solmu.selectors.every(({ elements }) => {
            return elements.length === 1 && elements[0].value === '&';
        });

        // Pelkkä & käyttää parentin selectoria, joten sen luokat pysyvät samoina
        if (!pelkatParentSelectorit) {
            luokat = lueSaannonLuokat(solmu.selectors, lessTeksti);
        }
    }

    if (solmu.type === 'Media') {
        const mediaSijainti = riviJaSarake(lessTeksti, solmu._index);

        for (const [luokka, saannonSijainti] of luokat) {
            const avain = JSON.stringify([tiedosto, luokka, ...mediaSijainti]);
            alkuperat.set(avain, saannonSijainti);
        }
    }

    for (const lapsi of solmu.rules || []) {
        lisaaMediaAlkuperat(alkuperat, lapsi, tiedosto, lessTeksti, luokat);
    }
}


/**
 * Lukee sanaston LESS-tiedostot source mapista ja etsii niiden sisäkkäiset @media-säännöt
 *
 * @param {Object} less - LESS-moduuli
 * @param {{sources: string[], sourcesContent: string[]}} sourceMapData - Lähdepolut ja tiedostojen sisältö
 * @param {Set<string>} sanastonTiedostot - Käsiteltävät LESS-polut suhteessa projektin juureen
 * @returns {Promise<Map<string, [number, number]>>} Alkuperäinen rivi ja sarake kullekin @media-toistolle
 */
async function lueMediaAlkuperat(
    less, 
    sourceMapData, 
    sanastonTiedostot) 
{
    const alkuperat = new Map();

    for (const [indeksi, lahdepolku] of sourceMapData.sources.entries()) 
    {
        const tiedosto = path.relative(process.cwd(), lahdepolku);

        if (!sanastonTiedostot.has(tiedosto)) {
            continue;
        }

        const lessTeksti = sourceMapData.sourcesContent[indeksi];

        if (typeof lessTeksti !== 'string') {
            throw new Error('LESS-lähde puuttuu: ' + tiedosto);
        }

        const lessPuu = await less.parse(lessTeksti, {
            filename: path.resolve(lahdepolku),
            processImports: false,
        });

        lisaaMediaAlkuperat(alkuperat, lessPuu, tiedosto, lessTeksti);
    }
    return alkuperat;
}


/**
 * Kääntää LESSin ja tulostaa haettujen luokkien sijainnit tab-eroteltuina riveinä
 *
 * @param {string} lessTeksti - Käännettävä LESS
 * @param {string} tiedostopolku - LESS-tiedoston polku, johon suhteelliset importit perustuvat
 * @param {string} luokkalista - Haettavat CSS-luokat, yksi per rivi
 * @param {string} tiedostolista - Sanaston LESS-tiedostot, yksi polku per rivi
 * @returns {Promise<void>} Valmistuu, kun tulos on kirjoitettu stdoutiin
 */
async function tulostaAlkuperat(
    lessTeksti, 
    tiedostopolku, 
    luokkalista, 
    tiedostolista) 
{
    const less = require('less');
    const { SourceMapConsumer } = require('source-map');
    
    const haettavatLuokat = new Set(luokkalista.split('\n'));
    const sanastonTiedostot = new Set(tiedostolista.split('\n'));

    const tulos = await less.render(lessTeksti, {
        filename: path.resolve(tiedostopolku),
        sourceMap: { outputSourceFiles: true },
    });

    const sourceMapData = JSON.parse(tulos.map);
    const sourceMap = new SourceMapConsumer(sourceMapData);
    
    const mediaAlkuperat = await lueMediaAlkuperat(less, sourceMapData, sanastonTiedostot);

    for (const luokka of lueLuokat(tulos.css)) 
    {
        const { 
            nimi,
            selector, 
            saantoStack,
            saannonAlku, 
            selectorAlku,
            cssIndeksi 
        } = luokka;

        if (!haettavatLuokat.has(nimi)) {
            continue;
        }

        const [line, column] = riviJaSarake(tulos.css, cssIndeksi);
        const osuma = sourceMap.originalPositionFor({ line, column });

        if (!osuma.source) {
            throw new Error('Luokan ' + nimi + ' lähde puuttuu');
        }

        const tiedosto = path.relative(process.cwd(), osuma.source);
        const lahteenSijainti = [osuma.line, osuma.column];
        const avain = JSON.stringify([tiedosto, nimi, ...lahteenSijainti]);
        const saannonSijainti = mediaAlkuperat.get(avain) || lahteenSijainti;

        // Clojure-testi käyttää sekä LESS-säännön kohtaa että source mapin antamaa kohtaa
        // CSS:n offset erottaa esim. eri mixin-kutsut, jotka osoittavat samaan LESS-riviin
        console.log([
            tiedosto,
            nimi,
            selector,
            JSON.stringify(saantoStack),
            ...saannonSijainti,
            ...lahteenSijainti,
            saannonAlku,
            selectorAlku,
        ].join('\t'));
    }
}


/** Lukee stdinistä CSS:n tai LESSin ja ajaa komentorivillä valitun tarkistuksen */
function main() {
    const [komento, ...parametrit] = process.argv.slice(2);
    const syote = fs.readFileSync(0, 'utf8');

    switch (komento) {
        case 'luokat':
            for (const { nimi, selector } of lueLuokat(syote)) {
                console.log(nimi + '\t' + selector);
            }

            break;

        case 'alkuperat':
            tulostaAlkuperat(syote, ...parametrit).catch(virhe => {
                console.error(virhe);
                process.exitCode = 1;
            });
            break;

        default:
            throw new Error('Tuntematon sanastotestin komento ' + komento);
    }
}


main();
