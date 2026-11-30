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

