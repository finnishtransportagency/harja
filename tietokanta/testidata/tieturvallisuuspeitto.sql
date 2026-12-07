-- Urakoiden tilanne -näkymän pysyvä tieturvallisuuspeiton CSV-testirivi
INSERT INTO tieturvallisuuden_tarkastuspeitto (
    urakka, jakso_alku, jakso_loppu,
    vaadittu_pituus, tarkka_pituus, toleroitu_pituus,
    tarkka_pois_suljettu_pituus, toleroitu_pois_suljettu_pituus,
    tarkastuksia, api_tarkastuksia, ui_tarkastuksia,
    puutteellisia_tarkastuksia, laskennan_tila,
    laskentaversio, verkko_luotu, luoja, muokkaaja
)
SELECT
    u.id, TIMESTAMP '2025-10-01', TIMESTAMP '2025-10-15',
    125000, 112500, 120000,
    6000, 9000,
    14, 11, 3,
    1, 'puutteellinen',
    1, TIMESTAMP '2025-09-30 02:05:00',
    k.id, k.id
FROM urakka u
CROSS JOIN kayttaja k
WHERE u.nimi = 'Kittilän MHU 2025-2030'
  AND k.kayttajanimi = 'Integraatio'
ON CONFLICT (urakka, jakso_alku, laskentaversio) DO UPDATE
SET vaadittu_pituus = EXCLUDED.vaadittu_pituus,
    tarkka_pituus = EXCLUDED.tarkka_pituus,
    toleroitu_pituus = EXCLUDED.toleroitu_pituus,
    tarkka_pois_suljettu_pituus = EXCLUDED.tarkka_pois_suljettu_pituus,
    toleroitu_pois_suljettu_pituus = EXCLUDED.toleroitu_pois_suljettu_pituus,
    tarkastuksia = EXCLUDED.tarkastuksia,
    api_tarkastuksia = EXCLUDED.api_tarkastuksia,
    ui_tarkastuksia = EXCLUDED.ui_tarkastuksia,
    puutteellisia_tarkastuksia = EXCLUDED.puutteellisia_tarkastuksia,
    laskennan_tila = EXCLUDED.laskennan_tila,
    verkko_luotu = EXCLUDED.verkko_luotu,
    muokkaaja = EXCLUDED.muokkaaja,
    muokattu = CURRENT_TIMESTAMP;

-- Urakoiden tilanne -näkymän pysyvä peittokarttafixtuuri.
-- Nykyinen geometrialaskenta käyttää saman jakson kahta tarkastusreittiä:
-- API-reitti on 50 m sivussa ja UI-reitti osuu verkkoon sekä 20 000-sarjan osuuteen.
-- Tallennettu kooste poikkeaa tarkoituksella nykyisestä ja osoittaa vanhentumistilan.
INSERT INTO tieturvallisuuden_tarkastuspeitto (
    urakka, jakso_alku, jakso_loppu,
    vaadittu_pituus, tarkka_pituus, toleroitu_pituus,
    tarkka_pois_suljettu_pituus, toleroitu_pois_suljettu_pituus,
    tarkastuksia, api_tarkastuksia, ui_tarkastuksia,
    puutteellisia_tarkastuksia, laskennan_tila,
    laskentaversio, verkko_luotu, luoja, muokkaaja
)
SELECT
    u.id, TIMESTAMP '2025-10-01', TIMESTAMP '2025-10-15',
    250000, 10000, 120000,
    5000, 15000,
    2, 1, 1,
    0, 'valmis',
    1, TIMESTAMP '2025-09-30 02:05:00',
    k.id, k.id
FROM urakka u
CROSS JOIN kayttaja k
WHERE u.nimi = 'POP MHU Kajaani 2025-2030'
  AND k.kayttajanimi = 'Integraatio'
ON CONFLICT (urakka, jakso_alku, laskentaversio) DO UPDATE
SET vaadittu_pituus = EXCLUDED.vaadittu_pituus,
    tarkka_pituus = EXCLUDED.tarkka_pituus,
    toleroitu_pituus = EXCLUDED.toleroitu_pituus,
    tarkka_pois_suljettu_pituus = EXCLUDED.tarkka_pois_suljettu_pituus,
    toleroitu_pois_suljettu_pituus = EXCLUDED.toleroitu_pois_suljettu_pituus,
    tarkastuksia = EXCLUDED.tarkastuksia,
    api_tarkastuksia = EXCLUDED.api_tarkastuksia,
    ui_tarkastuksia = EXCLUDED.ui_tarkastuksia,
    puutteellisia_tarkastuksia = EXCLUDED.puutteellisia_tarkastuksia,
    laskennan_tila = EXCLUDED.laskennan_tila,
    verkko_luotu = EXCLUDED.verkko_luotu,
    muokkaaja = EXCLUDED.muokkaaja,
    muokattu = CURRENT_TIMESTAMP;

-- Urakoiden tilanne -näkymän pysyvä valmis mittaririvi.
INSERT INTO tieturvallisuuden_tarkastuspeitto (
    urakka, jakso_alku, jakso_loppu,
    vaadittu_pituus, tarkka_pituus, toleroitu_pituus,
    tarkka_pois_suljettu_pituus, toleroitu_pois_suljettu_pituus,
    tarkastuksia, api_tarkastuksia, ui_tarkastuksia,
    puutteellisia_tarkastuksia, laskennan_tila,
    laskentaversio, verkko_luotu, luoja, muokkaaja
)
SELECT
    u.id, TIMESTAMP '2025-10-15', TIMESTAMP '2025-10-29',
    100000, 90000, 96000,
    5000, 8000,
    4, 2, 2,
    0, 'valmis',
    1, TIMESTAMP '2025-09-30 02:05:00',
    k.id, k.id
FROM urakka u
CROSS JOIN kayttaja k
WHERE u.nimi = 'POP MHU Kajaani 2025-2030'
  AND k.kayttajanimi = 'Integraatio'
ON CONFLICT (urakka, jakso_alku, laskentaversio) DO UPDATE
SET vaadittu_pituus = EXCLUDED.vaadittu_pituus,
    tarkka_pituus = EXCLUDED.tarkka_pituus,
    toleroitu_pituus = EXCLUDED.toleroitu_pituus,
    tarkka_pois_suljettu_pituus = EXCLUDED.tarkka_pois_suljettu_pituus,
    toleroitu_pois_suljettu_pituus = EXCLUDED.toleroitu_pois_suljettu_pituus,
    tarkastuksia = EXCLUDED.tarkastuksia,
    api_tarkastuksia = EXCLUDED.api_tarkastuksia,
    ui_tarkastuksia = EXCLUDED.ui_tarkastuksia,
    puutteellisia_tarkastuksia = EXCLUDED.puutteellisia_tarkastuksia,
    laskennan_tila = EXCLUDED.laskennan_tila,
    verkko_luotu = EXCLUDED.verkko_luotu,
    muokkaaja = EXCLUDED.muokkaaja,
    muokattu = CURRENT_TIMESTAMP;

-- Tarkastusten API:n testijärjestelmä saa oikeuden vain tähän testiurakkaan.
INSERT INTO kayttajan_lisaoikeudet_urakkaan (kayttaja, urakka, luoja, luotu, muokkaaja, muokattu)
SELECT k.id, u.id, i.id, CURRENT_TIMESTAMP, i.id, CURRENT_TIMESTAMP
FROM kayttaja k
CROSS JOIN urakka u
CROSS JOIN kayttaja i
WHERE k.kayttajanimi = 'yit-rakennus'
  AND u.nimi = 'POP MHU Kajaani 2025-2030'
  AND i.kayttajanimi = 'Integraatio'
ON CONFLICT (urakka, kayttaja) DO NOTHING;

-- Kajaanin MHU:n pysyvä yöajotesti:
-- API-reitti on 50 m sivussa 22-tien osuudesta, ja UI-reitti osuu sekä
-- vaadittuun tieverkkoon että 20000-sarjan verkkoon. Molemmat alkavat
-- ensimmäisellä jaksolla; API-reitin voi siirtää toiselle jaksolle ja poistaa
-- sieltä viimeisenä tarkastuksena tunnisteella 2637009. Yllä olevat tulokset
-- kattavat molemmat jaksot.
WITH testiurakka AS (
    SELECT id, alue
    FROM urakka
    WHERE nimi = 'POP MHU Kajaani 2025-2030'
),
api_reitti AS (
    SELECT ST_Intersection(tv.geometria, u.alue) AS reitti
    FROM tieturvallisuusverkko tv
    CROSS JOIN testiurakka u
    WHERE tv.tie = 22
      AND tv.aosa = 25
    LIMIT 1
),
integraatio AS (
    SELECT id
    FROM kayttaja
    WHERE kayttajanimi = 'Integraatio'
)
INSERT INTO tarkastus (
    urakka,
    aika,
    tyyppi,
    lahde,
    ulkoinen_id,
    sijainti,
    alkuperainen_sijainti,
    havainnot,
    poistettu,
    laadunalitus,
    nayta_urakoitsijalle,
    luoja,
    luotu
)
SELECT
    u.id,
    TIMESTAMP '2025-10-14 12:00:00',
    'tieturvallisuus'::tarkastustyyppi,
    'harja-api'::lahde,
    2637009,
    r.reitti,
    ST_Translate(r.reitti, 0, 50),
    'HARJA-2637: Kajaanin pysyvä API-tieturvallisuusreitti',
    FALSE,
    FALSE,
    FALSE,
    i.id,
    CURRENT_TIMESTAMP
FROM testiurakka u
CROSS JOIN api_reitti r
CROSS JOIN integraatio i
WHERE NOT EXISTS (
    SELECT 1
    FROM tarkastus t
    WHERE t.havainnot = 'HARJA-2637: Kajaanin pysyvä API-tieturvallisuusreitti'
      AND t.urakka = u.id
);

WITH testiurakka AS (
    SELECT id, alue
    FROM urakka
    WHERE nimi = 'POP MHU Kajaani 2025-2030'
),
vaadittu_reitti AS (
    SELECT ST_Intersection(tv.geometria, u.alue) AS reitti
    FROM tieturvallisuusverkko tv
    CROSS JOIN testiurakka u
    WHERE tv.tie = 5
      AND tv.aosa = 232
    LIMIT 1
),
pois_suljettu_reitti AS (
    SELECT ST_Intersection(tv.geometria, u.alue) AS reitti
    FROM tieturvallisuusverkko tv
    CROSS JOIN testiurakka u
    WHERE tv.tie = 29404
      AND tv.aosa = 12
    LIMIT 1
),
integraatio AS (
    SELECT id
    FROM kayttaja
    WHERE kayttajanimi = 'Integraatio'
)
INSERT INTO tarkastus (
    urakka,
    aika,
    tyyppi,
    lahde,
    sijainti,
    havainnot,
    poistettu,
    laadunalitus,
    nayta_urakoitsijalle,
    luoja,
    luotu
)
SELECT
    u.id,
    TIMESTAMP '2025-10-15 12:00:00',
    'tieturvallisuus'::tarkastustyyppi,
    'harja-ui'::lahde,
    ST_Union(v.reitti, p.reitti),
    'HARJA-2637: Kajaanin pysyvä UI- ja 20000-sarjan reitti',
    FALSE,
    FALSE,
    FALSE,
    i.id,
    CURRENT_TIMESTAMP
FROM testiurakka u
CROSS JOIN vaadittu_reitti v
CROSS JOIN pois_suljettu_reitti p
CROSS JOIN integraatio i
WHERE NOT EXISTS (
    SELECT 1
    FROM tarkastus t
    WHERE t.havainnot = 'HARJA-2637: Kajaanin pysyvä UI- ja 20000-sarjan reitti'
      AND t.urakka = u.id
);
