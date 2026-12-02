-- name: hae-laskettavat-jaksot
SELECT
    u.id AS "urakka-id",
    hoitovuosi.vuosi AS "hoitokauden-alkuvuosi",
    make_timestamp(hoitovuosi.vuosi, 10, 1, 0, 0, 0)
        + jakso.numero * INTERVAL '14 days' AS "jakso-alku",
    make_timestamp(hoitovuosi.vuosi, 10, 1, 0, 0, 0)
        + (jakso.numero + 1) * INTERVAL '14 days' AS "jakso-loppu"
FROM urakka u
CROSS JOIN LATERAL generate_series(
    GREATEST(EXTRACT(YEAR FROM u.alkupvm)::INTEGER, 2023),
    EXTRACT(YEAR FROM u.loppupvm)::INTEGER
) AS hoitovuosi(vuosi)
CROSS JOIN generate_series(0, 25) AS jakso(numero)
WHERE u.tyyppi = 'teiden-hoito'
  AND u.urakkanro IS NOT NULL
  AND u.alkupvm >= DATE '2023-10-01'
  AND u.alkupvm <= make_date(hoitovuosi.vuosi, 10, 1)
                    + jakso.numero * INTERVAL '14 days'
  AND make_date(hoitovuosi.vuosi + 1, 10, 1) >=
      make_date(hoitovuosi.vuosi, 10, 1)
      + (jakso.numero + 1) * INTERVAL '14 days'
  AND make_date(hoitovuosi.vuosi, 10, 1)
      + (jakso.numero + 1) * INTERVAL '14 days' + INTERVAL '24 hours' <= :laskenta_aika
  AND make_date(hoitovuosi.vuosi, 10, 1)
      + (jakso.numero + 1) * INTERVAL '14 days' <= u.loppupvm::TIMESTAMP + INTERVAL '1 day'
  AND (:urakka_annettu IS NOT TRUE OR u.id = :urakka_id)
  AND (:evk_annettu IS NOT TRUE OR u.elinvoimakeskus_id = :evk_id)
  AND (:hoitovuosi_annettu IS NOT TRUE
       OR hoitovuosi.vuosi = :hoitokauden_alkuvuosi)
  AND (
      NOT EXISTS (
          SELECT 1
          FROM tieturvallisuuden_tarkastuspeitto tp
          WHERE tp.urakka = u.id
            AND tp.jakso_alku = make_timestamp(hoitovuosi.vuosi, 10, 1, 0, 0, 0)
                                    + jakso.numero * INTERVAL '14 days'
            AND tp.laskentaversio = :laskentaversio
      )
      OR EXISTS (
          SELECT 1
          FROM tieturvallisuuden_tarkastuspeitto tp
          WHERE tp.urakka = u.id
            AND tp.jakso_alku = make_timestamp(hoitovuosi.vuosi, 10, 1, 0, 0, 0)
                                    + jakso.numero * INTERVAL '14 days'
            AND tp.laskentaversio = :laskentaversio
            AND EXISTS (
                SELECT 1
                FROM tarkastus t
                WHERE t.urakka = u.id
                  AND t.tyyppi = 'tieturvallisuus'::tarkastustyyppi
                  AND t.lahde IN ('harja-api', 'harja-ui')
                  AND t.aika >= CASE
                      WHEN tp.jakso_alku =
                           make_timestamp(EXTRACT(YEAR FROM tp.jakso_alku)::INTEGER, 10, 1, 0, 0, 0)
                          THEN tp.jakso_alku
                      ELSE tp.jakso_alku + INTERVAL '24 hours'
                  END
                  AND t.aika < tp.jakso_loppu + INTERVAL '24 hours'
                  AND (
                      tp.tarkastusten_muutos IS NULL
                      OR (EXTRACT(EPOCH FROM COALESCE(t.muokattu, t.luotu)) * 1000000)::BIGINT
                          > tp.tarkastusten_muutos
                  )
            )
      )
  )
ORDER BY u.id, "jakso-alku";

-- name: hae-ajon-rajaukset
SELECT DISTINCT
    u.id AS "urakka-id",
    COALESCE(u.lyhyt_nimi, u.nimi) AS "urakka-nimi",
    o.id AS "evk-id",
    o.nimi AS "evk-nimi",
    hoitovuosi.vuosi AS "hoitokauden-alkuvuosi"
FROM urakka u
JOIN organisaatio o ON o.id = u.elinvoimakeskus_id
CROSS JOIN LATERAL generate_series(
    GREATEST(EXTRACT(YEAR FROM u.alkupvm)::INTEGER, 2023),
    EXTRACT(YEAR FROM u.loppupvm)::INTEGER
) AS hoitovuosi(vuosi)
WHERE u.tyyppi = 'teiden-hoito'
  AND u.urakkanro IS NOT NULL
  AND u.alkupvm >= DATE '2023-10-01'
  AND u.alkupvm <= make_date(hoitovuosi.vuosi, 10, 1)
  AND make_date(hoitovuosi.vuosi, 10, 1) + INTERVAL '14 days'
      <= u.loppupvm::TIMESTAMP + INTERVAL '1 day'
  AND u.poistettu IS NOT TRUE
ORDER BY "evk-nimi", "urakka-nimi", "hoitokauden-alkuvuosi";

-- name: laske-urakan-jakso
WITH urakka_verkko AS (
    SELECT
        ST_Union(
            CASE
                WHEN ST_CoveredBy(tv.geometria, u.alue) THEN tv.geometria
                WHEN ST_Disjoint(tv.geometria, u.alue) THEN ST_GeomFromText('LINESTRING EMPTY')
                ELSE ST_Intersection(tv.geometria, u.alue)
            END
        ) AS geometria,
        MAX(tv.luotu) AS luotu
    FROM tieturvallisuusverkko tv
    JOIN urakka u ON u.id = :urakka_id
    WHERE tv.tie BETWEEN 1 AND 19999
      AND ST_Intersects(tv.geometria, u.alue)
),
pois_suljettu_verkko AS (
    SELECT ST_Union(
               CASE
                   WHEN ST_CoveredBy(tv.geometria, u.alue) THEN tv.geometria
                   WHEN ST_Disjoint(tv.geometria, u.alue) THEN ST_GeomFromText('LINESTRING EMPTY')
                   ELSE ST_Intersection(tv.geometria, u.alue)
               END
           ) AS geometria
    FROM tieturvallisuusverkko tv
    JOIN urakka u ON u.id = :urakka_id
    WHERE tv.tie BETWEEN 20001 AND 29999
      AND ST_Intersects(tv.geometria, u.alue)
),
tarkastukset AS (
    SELECT
        CASE
            WHEN t.lahde = 'harja-api' THEN COALESCE(t.alkuperainen_sijainti, t.sijainti)
            WHEN t.lahde = 'harja-ui' THEN t.sijainti
        END AS geometria,
        t.lahde,
        t.alkuperainen_sijainti IS NULL AS alkuperainen_puuttuu
    FROM tarkastus t
    WHERE t.urakka = :urakka_id
      AND t.tyyppi = 'tieturvallisuus'::tarkastustyyppi
      AND t.poistettu IS NOT TRUE
      AND t.lahde IN ('harja-api', 'harja-ui')
      AND t.aika >= CASE
          WHEN :jakso_alku::TIMESTAMP =
               make_timestamp(EXTRACT(YEAR FROM :jakso_alku::TIMESTAMP)::INTEGER, 10, 1, 0, 0, 0)
              THEN :jakso_alku::TIMESTAMP
          ELSE :jakso_alku::TIMESTAMP + INTERVAL '24 hours'
      END
      AND t.aika < :jakso_loppu::TIMESTAMP + INTERVAL '24 hours'
),
tarkastusten_uusin_muutos AS (
    SELECT (EXTRACT(EPOCH FROM MAX(COALESCE(t.muokattu, t.luotu)))
            * 1000000)::BIGINT AS tarkastusten_muutos
    FROM tarkastus t
    WHERE t.urakka = :urakka_id
      AND t.tyyppi = 'tieturvallisuus'::tarkastustyyppi
      AND t.lahde IN ('harja-api', 'harja-ui')
      AND t.aika >= CASE
          WHEN :jakso_alku::TIMESTAMP =
               make_timestamp(EXTRACT(YEAR FROM :jakso_alku::TIMESTAMP)::INTEGER, 10, 1, 0, 0, 0)
              THEN :jakso_alku::TIMESTAMP
          ELSE :jakso_alku::TIMESTAMP + INTERVAL '24 hours'
      END
      AND t.aika < :jakso_loppu::TIMESTAMP + INTERVAL '24 hours'
),
tarkastusreitit AS (
    SELECT
        ST_Union(geometria) AS geometria,
        COUNT(*) AS tarkastuksia,
        COUNT(*) FILTER (WHERE lahde = 'harja-api') AS api_tarkastuksia,
        COUNT(*) FILTER (WHERE lahde = 'harja-ui') AS ui_tarkastuksia,
        COUNT(*) FILTER (WHERE lahde = 'harja-api' AND alkuperainen_puuttuu) AS puutteellisia_tarkastuksia
    FROM tarkastukset
),
puskurit AS MATERIALIZED (
    SELECT
        r.geometria AS reitti,
        ST_Buffer(r.geometria, 1, 'quad_segs=64') AS tarkka_puskuri,
        ST_Buffer(r.geometria, 100, 'quad_segs=64') AS toleranssipuskuri,
        r.tarkastuksia,
        r.api_tarkastuksia,
        r.ui_tarkastuksia,
        r.puutteellisia_tarkastuksia
    FROM tarkastusreitit r
),
laskenta AS (
    SELECT
        COALESCE(ST_Length(v.geometria), 0) AS vaadittu_pituus,
        CASE
            WHEN v.geometria IS NULL OR r.reitti IS NULL THEN 0
            WHEN ST_CoveredBy(v.geometria, r.tarkka_puskuri) THEN ST_Length(v.geometria)
            WHEN ST_Disjoint(v.geometria, r.tarkka_puskuri) THEN 0
            ELSE ST_Length(ST_Intersection(v.geometria, r.tarkka_puskuri))
        END AS tarkka_pituus,
        CASE
            WHEN v.geometria IS NULL OR r.reitti IS NULL THEN 0
            WHEN ST_CoveredBy(v.geometria, r.toleranssipuskuri) THEN ST_Length(v.geometria)
            WHEN ST_Disjoint(v.geometria, r.toleranssipuskuri) THEN 0
            ELSE ST_Length(ST_Intersection(v.geometria, r.toleranssipuskuri))
        END AS toleroitu_pituus,
        CASE
            WHEN p.geometria IS NULL OR r.reitti IS NULL THEN 0
            WHEN ST_CoveredBy(p.geometria, r.tarkka_puskuri) THEN ST_Length(p.geometria)
            WHEN ST_Disjoint(p.geometria, r.tarkka_puskuri) THEN 0
            ELSE ST_Length(ST_Intersection(p.geometria, r.tarkka_puskuri))
        END AS tarkka_pois_suljettu_pituus,
        CASE
            WHEN p.geometria IS NULL OR r.reitti IS NULL THEN 0
            WHEN ST_CoveredBy(p.geometria, r.toleranssipuskuri) THEN ST_Length(p.geometria)
            WHEN ST_Disjoint(p.geometria, r.toleranssipuskuri) THEN 0
            ELSE ST_Length(ST_Intersection(p.geometria, r.toleranssipuskuri))
        END AS toleroitu_pois_suljettu_pituus,
        COALESCE(r.tarkastuksia, 0) AS tarkastuksia,
        COALESCE(r.api_tarkastuksia, 0) AS api_tarkastuksia,
        COALESCE(r.ui_tarkastuksia, 0) AS ui_tarkastuksia,
        COALESCE(r.puutteellisia_tarkastuksia, 0) AS puutteellisia_tarkastuksia,
        tm.tarkastusten_muutos,
        v.luotu AS verkko_luotu
    FROM urakka_verkko v
    CROSS JOIN pois_suljettu_verkko p
    CROSS JOIN puskurit r
    CROSS JOIN tarkastusten_uusin_muutos tm
)
SELECT
    vaadittu_pituus,
    tarkka_pituus,
    toleroitu_pituus,
    tarkka_pois_suljettu_pituus,
    toleroitu_pois_suljettu_pituus,
    tarkastuksia,
    api_tarkastuksia,
    ui_tarkastuksia,
    puutteellisia_tarkastuksia,
    tarkastusten_muutos,
    verkko_luotu,
    CASE
        WHEN vaadittu_pituus = 0 THEN 'ei-vaadittua-verkkoa'
        WHEN tarkastuksia = 0 THEN 'ei-tarkastuksia'
        WHEN puutteellisia_tarkastuksia > 0 THEN 'puutteellinen'
        ELSE 'valmis'
    END AS laskennan_tila
FROM laskenta;

-- name: hae-erittely
SELECT
    tp.urakka AS "urakka-id",
    COALESCE(u.lyhyt_nimi, u.nimi) AS "urakka-nimi",
    o.id AS "evk-id",
    o.nimi AS "evk-nimi",
    tp.jakso_alku AS "jakso-alku",
    tp.jakso_loppu AS "jakso-loppu",
    tp.vaadittu_pituus AS "vaadittu-pituus",
    tp.tarkka_pituus AS "tarkka-pituus",
    tp.toleroitu_pituus AS "toleroitu-pituus",
    CASE
        WHEN tp.vaadittu_pituus = 0 THEN NULL
        ELSE ROUND(tp.tarkka_pituus / tp.vaadittu_pituus * 100, 1)
    END AS "tarkka-prosentti",
    CASE
        WHEN tp.vaadittu_pituus = 0 THEN NULL
        ELSE ROUND(tp.toleroitu_pituus / tp.vaadittu_pituus * 100, 1)
    END AS "toleroitu-prosentti",
    tp.tarkka_pois_suljettu_pituus AS "pois-suljettu-tarkka-pituus",
    tp.toleroitu_pois_suljettu_pituus AS "pois-suljettu-toleroitu-pituus",
    tp.tarkastuksia,
    tp.api_tarkastuksia AS "api-tarkastuksia",
    tp.ui_tarkastuksia AS "ui-tarkastuksia",
    tp.puutteellisia_tarkastuksia AS "puutteellisia-tarkastuksia",
    tp.laskennan_tila AS "laskennan-tila",
    tp.laskentaversio,
    tp.verkko_luotu AS "verkko-luotu",
    tp.luotu AS "laskettu"
FROM tieturvallisuuden_tarkastuspeitto tp
JOIN urakka u ON u.id = tp.urakka
JOIN organisaatio o ON o.id = u.elinvoimakeskus_id
WHERE tp.jakso_alku >= make_date(:hoitokauden_alkuvuosi::INTEGER, 10, 1)
  AND tp.jakso_alku < make_date((:hoitokauden_alkuvuosi + 1)::INTEGER, 10, 1)
  AND (:urakat_annettu IS NOT TRUE OR tp.urakka IN (:urakka_idt))
  AND (:evkt_annettu IS NOT TRUE OR u.elinvoimakeskus_id IN (:evk_idt))
  AND tp.laskentaversio = (
      SELECT MAX(uusin.laskentaversio)
      FROM tieturvallisuuden_tarkastuspeitto uusin
      WHERE uusin.urakka = tp.urakka
        AND uusin.jakso_alku = tp.jakso_alku
  )
ORDER BY o.elinvoimakeskusnumero, u.nimi, tp.jakso_alku;

-- name: tallenna-urakan-jakso!
INSERT INTO tieturvallisuuden_tarkastuspeitto (
    urakka, jakso_alku, jakso_loppu,
    vaadittu_pituus, tarkka_pituus, toleroitu_pituus,
    tarkka_pois_suljettu_pituus, toleroitu_pois_suljettu_pituus,
    tarkastuksia, api_tarkastuksia, ui_tarkastuksia,
    puutteellisia_tarkastuksia, laskennan_tila,
    laskentaversio, verkko_luotu, tarkastusten_muutos, luoja, muokkaaja
)
VALUES (
    :urakka_id, :jakso_alku, :jakso_loppu,
    :vaadittu_pituus, :tarkka_pituus, :toleroitu_pituus,
    :tarkka_pois_suljettu_pituus, :toleroitu_pois_suljettu_pituus,
    :tarkastuksia, :api_tarkastuksia, :ui_tarkastuksia,
    :puutteellisia_tarkastuksia, :laskennan_tila,
    :laskentaversio, :verkko_luotu, :tarkastusten_muutos, :luoja, :luoja
)
ON CONFLICT (urakka, jakso_alku, laskentaversio) DO UPDATE
SET jakso_loppu = EXCLUDED.jakso_loppu,
    vaadittu_pituus = EXCLUDED.vaadittu_pituus,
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
    tarkastusten_muutos = EXCLUDED.tarkastusten_muutos,
    muokattu = CURRENT_TIMESTAMP,
    muokkaaja = EXCLUDED.muokkaaja;
