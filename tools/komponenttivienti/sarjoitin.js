'use strict';

// Selaimessa suoritettava yleinen DOM-sarjoitin. Se ei tunne komponentteja: säännöt perustuvat vain
// elementtityyppiin, CSS-ominaisuuksiin, pseudoelementteihin ja ikonifontin nimeen (annetaan asetuksena).
// Funktion on oltava itsenäinen, koska Cypress siirtää sen selaimeen lähdekoodina (toString + eval).
// Palauttaa HTML-palasen, jossa jokainen elementti on `div` ja kaikki ulkoasu on inline-tyyleinä.
function sarjoitaDom({juuret, ikonifontit}) {
  const TYYLIT = [
    'display', 'position', 'top', 'right', 'bottom', 'left', 'z-index', 'float', 'box-sizing',
    'width', 'height', 'min-width', 'min-height', 'max-width', 'max-height',
    'margin-top', 'margin-right', 'margin-bottom', 'margin-left',
    'padding-top', 'padding-right', 'padding-bottom', 'padding-left',
    'border-top-width', 'border-top-style', 'border-top-color',
    'border-right-width', 'border-right-style', 'border-right-color',
    'border-bottom-width', 'border-bottom-style', 'border-bottom-color',
    'border-left-width', 'border-left-style', 'border-left-color',
    'border-top-left-radius', 'border-top-right-radius', 'border-bottom-right-radius', 'border-bottom-left-radius',
    'background-color', 'background-image', 'background-size', 'background-position', 'background-repeat',
    'color', 'opacity', 'overflow-x', 'overflow-y',
    'flex-direction', 'flex-wrap', 'flex-grow', 'flex-shrink', 'flex-basis',
    'justify-content', 'align-items', 'align-self', 'align-content', 'order', 'row-gap', 'column-gap',
    'font-family', 'font-size', 'font-weight', 'font-style', 'line-height', 'letter-spacing',
    'text-align', 'text-decoration-line', 'text-transform', 'white-space', 'visibility',
    'box-shadow', 'text-shadow', 'transform', 'transform-origin'
  ];
  // Aina mukaan: editorin oma oletustyyli ei saa vaikuttaa tuloksen mittoihin.
  const PAKOLLISET = new Set(['display', 'box-sizing', 'margin-top', 'margin-right', 'margin-bottom', 'margin-left',
    'padding-top', 'padding-right', 'padding-bottom', 'padding-left']);
  const PERITTY = new Set(['color', 'font-family', 'font-size', 'font-weight', 'font-style', 'line-height',
    'letter-spacing', 'text-align', 'text-transform', 'white-space', 'visibility', 'text-shadow']);
  const OLETUKSET = {
    'position': 'static', 'top': 'auto', 'right': 'auto', 'bottom': 'auto', 'left': 'auto', 'z-index': 'auto',
    'float': 'none', 'min-width': '0px', 'min-height': '0px', 'max-width': 'none', 'max-height': 'none',
    'border-top-style': 'none', 'border-right-style': 'none', 'border-bottom-style': 'none', 'border-left-style': 'none',
    'border-top-left-radius': '0px', 'border-top-right-radius': '0px',
    'border-bottom-right-radius': '0px', 'border-bottom-left-radius': '0px',
    'background-color': 'rgba(0, 0, 0, 0)', 'background-image': 'none', 'opacity': '1',
    'overflow-x': 'visible', 'overflow-y': 'visible',
    'flex-direction': 'row', 'flex-wrap': 'nowrap', 'flex-grow': '0', 'flex-shrink': '1', 'flex-basis': 'auto',
    'justify-content': 'normal', 'align-items': 'normal', 'align-self': 'auto', 'align-content': 'normal',
    'order': '0', 'row-gap': 'normal', 'column-gap': 'normal',
    'text-decoration-line': 'none', 'box-shadow': 'none', 'transform': 'none'
  };
  // Ominaisuudet, joita sarjoitin ei tue. Ei-oletusarvo kirjataan varoituksena.
  const TUKEMATTA = {
    'filter': 'none', 'backdrop-filter': 'none', 'clip-path': 'none', 'mask-image': 'none',
    'mix-blend-mode': 'normal', 'writing-mode': 'horizontal-tb', 'animation-name': 'none'
  };
  const TUKEMATTOMAT_DISPLAYT = /^(inline-)?(grid|table)|^table-/;
  const OHITETTAVAT = new Set(['script', 'style', 'noscript', 'template', 'link', 'meta', 'head', 'title']);
  const EI_VALILYONTEJA = /flex|grid|table/;
  // Chromiumin natiivin radion ja checkboxin oletusvärit. Computed style ei kerro piirrettyä ulkoasua.
  const OLETUSAKSENTTI = '#0075ff';
  const OLETUSREUNA = 'rgb(118, 118, 118)';
  // Blokkitason laatikot, joissa tekstin pystysijainti määräytyy vain paddingista ja rivilaatikosta.
  // Flex-säiliön keskityksen (`align-items`) editori lukee itse.
  const BLOKKIDISPLAYT = new Set(['block', 'inline-block', 'flow-root', 'list-item']);
  const PYSTYTOLERANSSI = 0.5;

  const varoitukset = [];
  const arviot = [];
  let pseudoelementteja = 0;
  let ikoneja = 0;

  const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  const escAttr = s => esc(s).replace(/"/g, '&quot;');
  const px = v => `${Math.round(v * 100) / 100}px`;
  const varoita = (polku, ominaisuus, arvo) => varoitukset.push({polku, ominaisuus, arvo});

  function tyylit(cs, vanhempi, polku) {
    const kartta = new Map();
    for (const nimi of TYYLIT) {
      const arvo = cs.getPropertyValue(nimi);
      if (arvo === '') continue;
      if (PERITTY.has(nimi) && vanhempi) {
        if (vanhempi.getPropertyValue(nimi) === arvo) continue;
      } else if (!PAKOLLISET.has(nimi) && OLETUKSET[nimi] === arvo) continue;
      kartta.set(nimi, arvo);
    }
    if (cs.display === 'inline') { kartta.delete('width'); kartta.delete('height'); }
    if (TUKEMATTOMAT_DISPLAYT.test(cs.display)) varoita(polku, 'display', cs.display);
    for (const [nimi, oletus] of Object.entries(TUKEMATTA)) {
      const arvo = cs.getPropertyValue(nimi);
      if (arvo && arvo !== oletus) varoita(polku, nimi, arvo);
    }
    return kartta;
  }

  const tyyliteksti = kartta => Array.from(kartta, ([k, v]) => `${k}:${v}`).join(';');
  // Editori nimeää kerroksen `id`-attribuutin mukaan: data-cy tai luokat tekevät kasasta divejä luettavan rakenteen.
  const kerrosnimi = (el, tagi) => {
    const cy = el.getAttribute('data-cy');
    if (cy) return `${tagi}[${cy}]`;
    const luokat = Array.from(el.classList).slice(0, 3);
    return luokat.length ? `${tagi}.${luokat.join('.')}` : tagi;
  };
  const solmuteksti = (nimi, kartta, sisalto, lisaattribuutit = '') =>
    `<div data-elementti="${escAttr(nimi)}"${lisaattribuutit} style="${escAttr(tyyliteksti(kartta))}">${sisalto}</div>`;

  function ikonifontti(cs) {
    const eka = cs.fontFamily.split(',')[0].trim().replace(/^["']|["']$/g, '');
    return ikonifontit.includes(eka) ? eka : null;
  }

  function tekstina(teksti, cs) {
    const fontti = ikonifontti(cs);
    if (!fontti) return esc(teksti);
    const koodit = Array.from(teksti, c => c.codePointAt(0).toString(16));
    ikoneja += koodit.length;
    return `<ikoni-paikka data-fontti="${escAttr(fontti)}" data-koodit="${koodit.join(' ')}" ` +
      `data-koko="${parseFloat(cs.fontSize)}" data-vari="${escAttr(cs.color)}"></ikoni-paikka>`;
  }

  function sisalto(s, polku) {
    const m = /^"((?:[^"\\]|\\.)*)"$/s.exec(s);
    if (!m) {
      varoita(polku, 'content', s);
      return '';
    }
    return m[1].replace(/\\([0-9a-fA-F]{1,6}) ?|\\(.)/gs,
      (_, hex, merkki) => hex ? String.fromCodePoint(parseInt(hex, 16)) : merkki);
  }

  // Pseudoelementti ei ole DOM-solmu: se materialisoidaan omaksi solmukseen computed-tyylien ja content-arvon perusteella.
  function pseudo(el, nimi, isanta, polku) {
    const ps = getComputedStyle(el, nimi);
    const arvo = ps.getPropertyValue('content');
    if (!arvo || arvo === 'none' || arvo === 'normal' || ps.display === 'none') return '';
    pseudoelementteja++;
    const osapolku = polku + nimi;
    return solmuteksti(nimi, tyylit(ps, isanta, osapolku), tekstina(sisalto(arvo, osapolku), ps), ` data-pseudo="${nimi.slice(2)}" id="${nimi}"`);
  }

  // Natiivin radion ja checkboxin ulkoasu ei ole luettavissa computed stylesta, joten se arvioidaan
  // tyypin, koon ja checked-tilan perusteella ja kirjataan arvioksi.
  function natiivi(el, cs, isanta, polku, juuri) {
    const radio = el.type === 'radio';
    const aksentti = cs.accentColor && cs.accentColor !== 'auto' ? cs.accentColor : OLETUSAKSENTTI;
    arviot.push({polku, tyyppi: el.type, checked: el.checked,
      kuvaus: `natiivin ${el.type}-kontrollin ulkoasu arvioitu; aksenttiväri ${aksentti}${cs.accentColor === 'auto' ? ' (oletus)' : ''}`});
    if (el.indeterminate) varoita(polku, 'indeterminate', 'true');
    if (el.disabled) varoita(polku, 'disabled', 'true');
    let kartta = tyylit(cs, isanta, polku);
    for (const nimi of Array.from(kartta.keys())) {
      if (/^(border|background)/.test(nimi)) kartta.delete(nimi);
    }
    const r = el.getBoundingClientRect();
    if (cs.display === 'inline') kartta.set('display', 'inline-block');
    kartta.set('box-sizing', 'border-box');
    kartta.set('width', px(r.width));
    kartta.set('height', px(r.height));
    kartta.set('flex-shrink', '0');
    if (kartta.get('position') === undefined) kartta.set('position', 'relative');
    kartta.set('border', `1px solid ${el.checked ? aksentti : OLETUSREUNA}`);
    kartta.set('border-radius', radio ? '50%' : '2px');
    kartta.set('background-color', el.checked && !radio ? aksentti : '#fff');
    if (juuri) kartta = juuriTyylit(kartta, el, cs, polku);
    let lapsi = '';
    if (el.checked && radio) {
      lapsi = `<div data-elementti="valinta" style="position:absolute;left:25%;top:25%;width:50%;height:50%;border-radius:50%;background-color:${aksentti}"></div>`;
    } else if (el.checked) {
      lapsi = '<svg viewBox="0 0 16 16" width="100%" height="100%" style="position:absolute;left:0;top:0">' +
        '<path d="M3.5 8.5l3 3 6-7" fill="none" stroke="#fff" stroke-width="2"/></svg>';
    }
    return solmuteksti('input', kartta, lapsi, ` id="${escAttr(kerrosnimi(el, 'input'))}"`);
  }

  function teksti(n, cs) {
    const t = n.nodeValue;
    if (!t.trim()) return !EI_VALILYONTEJA.test(cs.display) && n.previousSibling && n.nextSibling ? ' ' : '';
    return tekstina(t, cs);
  }

  // Selain voi sijoittaa tekstin muualle kuin padding ja rivilaatikko antaisivat (esim. natiivi `button` keskittää
  // sisältönsä pystysuunnassa), eikä computed style kerro tätä. Sijainti mitataan ja ero siirretään paddingiin, jotta
  // editorin laskema sijainti vastaa selainta. Koskee vain laatikoita, joissa on pelkkää tekstiä.
  function korjaaTekstinPystysijainti(el, cs, kartta, polku) {
    if (!BLOKKIDISPLAYT.has(cs.display)) return;
    const solmut = Array.from(el.childNodes);
    const tekstit = solmut.filter(n => n.nodeType === 3 && n.nodeValue.trim());
    if (!tekstit.length || solmut.some(n => n.nodeType === 1)) return;
    const alue = document.createRange();
    alue.selectNodeContents(tekstit[0]);
    const rivi = alue.getClientRects()[0];
    if (!rivi) return;
    const rivinKorkeus = cs.lineHeight === 'normal' ? rivi.height : parseFloat(cs.lineHeight);
    // Chromium pyöristää fontin content areaa ja jakaa rivin ylimääräisen korkeuden alaspäin pyöristäen.
    const puoliVali = Math.floor((rivinKorkeus - Math.round(rivi.height)) / 2);
    const odotettu = el.getBoundingClientRect().top + parseFloat(cs.borderTopWidth) + parseFloat(cs.paddingTop) + puoliVali;
    const ero = rivi.top - odotettu;
    if (Math.abs(ero) <= PYSTYTOLERANSSI) return;
    kartta.set('padding-top', px(Math.max(0, parseFloat(cs.paddingTop) + ero)));
    kartta.set('padding-bottom', px(Math.max(0, parseFloat(cs.paddingBottom) - ero)));
    arviot.push({polku, tyyppi: 'tekstin-pystysijainti', ero: Math.round(ero * 100) / 100,
      kuvaus: `tekstin pystysijainti mitattu selaimesta ja siirretty paddingiin (${px(ero)})`});
  }

  function solmu(el, isanta, polku, juuri) {
    const cs = getComputedStyle(el);
    const tagi = el.tagName.toLowerCase();
    if (cs.display === 'none' || OHITETTAVAT.has(tagi)) return '';
    let kartta, lapset = '', lisa = '';
    if (tagi === 'input' && (el.type === 'radio' || el.type === 'checkbox') && cs.appearance !== 'none') {
      return natiivi(el, cs, isanta, polku, juuri);
    }
    kartta = tyylit(cs, isanta, polku);
    if (el instanceof SVGSVGElement) {
      const r = el.getBoundingClientRect();
      const klooni = el.cloneNode(true);
      klooni.setAttribute('width', px(r.width));
      klooni.setAttribute('height', px(r.height));
      klooni.style.color = cs.color;
      lapset = klooni.outerHTML;
    } else if (tagi === 'img') {
      lisa = ` data-lahde="${escAttr(el.currentSrc || el.src)}"`;
      lapset = `<img src="${escAttr(el.currentSrc || el.src)}" alt="" style="width:100%;height:100%">`;
    } else if (tagi === 'input' || tagi === 'textarea') {
      lapset = esc(el.value || el.getAttribute('placeholder') || '');
    } else {
      korjaaTekstinPystysijainti(el, cs, kartta, polku);
      lapset += pseudo(el, '::before', cs, polku);
      let i = 0;
      for (const n of el.childNodes) {
        if (n.nodeType === 1) lapset += solmu(n, cs, `${polku}>${n.tagName.toLowerCase()}[${i}]`, false);
        else if (n.nodeType === 3) lapset += teksti(n, cs);
        i++;
      }
      lapset += pseudo(el, '::after', cs, polku);
    }
    if (juuri) kartta = juuriTyylit(kartta, el, cs, polku);
    return solmuteksti(tagi, kartta, lapset, `${lisa} id="${escAttr(kerrosnimi(el, tagi))}"`);
  }

  let juurenSijainti = null;

  function juuriTyylit(kartta, el, cs, polku) {
    const r = el.getBoundingClientRect();
    if (cs.transform !== 'none') varoita(polku, 'transform', cs.transform);
    for (const nimi of Array.from(kartta.keys())) {
      if (/^(margin|top|right|bottom|left|float)/.test(nimi) || nimi === 'position') kartta.delete(nimi);
    }
    kartta.set('position', 'absolute');
    kartta.set('left', px(r.x - juurenSijainti.x));
    kartta.set('top', px(r.y - juurenSijainti.y));
    kartta.set('margin', '0');
    kartta.set('box-sizing', 'border-box');
    kartta.set('width', px(r.width));
    kartta.set('height', px(r.height));
    if (kartta.get('display') === 'inline') kartta.set('display', 'block');
    return kartta;
  }

  const suorakulmiot = juuret.map(j => j.getBoundingClientRect());
  const x0 = Math.min(...suorakulmiot.map(r => r.x));
  const y0 = Math.min(...suorakulmiot.map(r => r.y));
  const x1 = Math.max(...suorakulmiot.map(r => r.x + r.width));
  const y1 = Math.max(...suorakulmiot.map(r => r.y + r.height));
  juurenSijainti = {x: x0, y: y0};
  const sisus = juuret.map((j, i) => solmu(j, null, `juuri${i}`, true)).join('');
  const leveys = x1 - x0, korkeus = y1 - y0;
  const html = `<div data-tila-juuri="" id="esikatselu" style="position:relative;width:${px(leveys)};height:${px(korkeus)}">${sisus}</div>`;
  return {html, leveys, korkeus, varoitukset, arviot, pseudoelementteja, ikoneja};
}

module.exports = {sarjoitaDom};
