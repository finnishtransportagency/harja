-- name: hae-laskettavat-tieturvallisuuspeiton-jaksot
SELECT
    u.id AS "urakka-id",
    hoitovuosi.vuosi AS "hoitokauden-alkuvuosi",
    make_timestamp(hoitovuosi.vuosi, 10, 1, 0, 0, 0)
    + jakso.numero * INTERVAL '14 days' AS "jakso-alku",
    make_timestamp(hoitovuosi.vuosi, 10, 1, 0, 0, 0)
    + (jakso.numero + 1) * INTERVAL '14 days' AS "jakso-loppu"
FROM urakka u
CROSS JOIN LATERAL generate_series(
    GREATEST(EXTRACT(YEAR FROM u.alkupvm)::INTEGER, :peittolaskennan_alkuvuosi::INTEGER),
    EXTRACT(YEAR FROM u.loppupvm)::INTEGER
) AS hoitovuosi(vuosi)
CROSS JOIN generate_series(0, 25) AS jakso(numero)
WHERE u.tyyppi = 'teiden-hoito'
  AND u.urakkanro IS NOT NULL
  AND u.alkupvm >= :peittolaskennan_kayttoonottopaiva::DATE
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
      (NOT EXISTS (
          SELECT 1
          FROM tieturvallisuuden_tarkastuspeitto tp
          WHERE tp.urakka = u.id
            AND tp.jakso_alku = make_timestamp(hoitovuosi.vuosi, 10, 1, 0, 0, 0)
                                    + jakso.numero * INTERVAL '14 days'
            AND tp.laskentaversio = :laskentaversio
      ) AND (:yoajon_alku::TIMESTAMP IS NULL
             OR make_date(hoitovuosi.vuosi, 10, 1)
                + (jakso.numero + 1) * INTERVAL '14 days' + INTERVAL '24 hours' >= :yoajon_alku::TIMESTAMP))
      OR EXISTS (
          SELECT 1
          FROM tieturvallisuuden_tarkastuspeitto tp
          -- Sama tarkastusjoukko kuin laske-urakan-tieturvallisuuspeitto (tarkastusjoukko-CTE).
          -- Aikarajat tulevat tallennetulta riviltä tp, jotta sormenjälki vastaa tallennettua jaksoa.
          CROSS JOIN LATERAL tieturvallisuuspeiton_tarkastussormenjalki(
              tp.urakka, tp.jakso_alku, tp.jakso_loppu) sormenjalki
          WHERE tp.urakka = u.id
            AND tp.jakso_alku = make_timestamp(hoitovuosi.vuosi, 10, 1, 0, 0, 0)
                                    + jakso.numero * INTERVAL '14 days'
            AND tp.laskentaversio = :laskentaversio
            AND (tp.tarkastuksia IS DISTINCT FROM sormenjalki.lukumaara
                 OR tp.tarkastusten_aikasumma IS DISTINCT FROM sormenjalki.aikasumma)
      )
  )
ORDER BY u.id, "jakso-alku";

-- name: hae-tieturvallisuuspeiton-kattavuus
-- Kattavuus urakoittain. Jaksokalenteri vastaa hae-laskettavat-tieturvallisuuspeiton-jaksot-kyselyä
-- (testi varmistaa, että odotettu - tallennettu + vanhentunut täsmää laskettavien määrään).
-- Sormenjälkitarkistus on raskas, joten kyselyä ei saa pollata.
WITH jaksot AS (
    SELECT
        u.id AS urakka_id,
        COALESCE(u.lyhyt_nimi, u.nimi) AS urakka_nimi,
        make_timestamp(hoitovuosi.vuosi, 10, 1, 0, 0, 0)
        + jakso.numero * INTERVAL '14 days' AS jakso_alku
    FROM urakka u
    CROSS JOIN LATERAL generate_series(
        GREATEST(EXTRACT(YEAR FROM u.alkupvm)::INTEGER, :peittolaskennan_alkuvuosi::INTEGER),
        EXTRACT(YEAR FROM u.loppupvm)::INTEGER
    ) AS hoitovuosi(vuosi)
    CROSS JOIN generate_series(0, 25) AS jakso(numero)
    WHERE u.tyyppi = 'teiden-hoito'
      AND u.urakkanro IS NOT NULL
      AND u.alkupvm >= :peittolaskennan_kayttoonottopaiva::DATE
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
)
SELECT
    j.urakka_id AS "ryhma-id",
    j.urakka_nimi AS "ryhma-nimi",
    COUNT(*)::INTEGER AS odotettu,
    COUNT(tp.id)::INTEGER AS tallennettu,
    (COUNT(*) FILTER (
         WHERE tp.id IS NOT NULL
           AND (tp.tarkastuksia IS DISTINCT FROM sormenjalki.lukumaara
                OR tp.tarkastusten_aikasumma IS DISTINCT FROM sormenjalki.aikasumma)
     ))::INTEGER AS vanhentunut
FROM jaksot j
LEFT JOIN tieturvallisuuden_tarkastuspeitto tp
       ON tp.urakka = j.urakka_id
      AND tp.jakso_alku = j.jakso_alku
      AND tp.laskentaversio = :laskentaversio
LEFT JOIN LATERAL (
    SELECT s.lukumaara, s.aikasumma
    FROM tieturvallisuuspeiton_tarkastussormenjalki(tp.urakka, tp.jakso_alku, tp.jakso_loppu) s
    WHERE tp.id IS NOT NULL
) sormenjalki ON TRUE
GROUP BY j.urakka_id, j.urakka_nimi
ORDER BY j.urakka_nimi, j.urakka_id;

-- name: hae-yoajon-alku
SELECT tieturvallisuuspeiton_yoajon_alku AS yoajon_alku
FROM jarjestelman_asetukset;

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
    GREATEST(EXTRACT(YEAR FROM u.alkupvm)::INTEGER, :peittolaskennan_alkuvuosi::INTEGER),
    EXTRACT(YEAR FROM u.loppupvm)::INTEGER
) AS hoitovuosi(vuosi)
WHERE u.tyyppi = 'teiden-hoito'
  AND u.urakkanro IS NOT NULL
  AND u.alkupvm >= :peittolaskennan_kayttoonottopaiva::DATE
  AND u.alkupvm <= make_date(hoitovuosi.vuosi, 10, 1)
  AND make_date(hoitovuosi.vuosi, 10, 1) + INTERVAL '14 days'
      <= u.loppupvm::TIMESTAMP + INTERVAL '1 day'
  AND u.poistettu IS NOT TRUE
ORDER BY "evk-nimi", "urakka-nimi", "hoitokauden-alkuvuosi";

-- name: laske-urakan-tieturvallisuuspeitto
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
-- Kanoninen tarkastusjoukko: tyyppi, lähde, poistettu-suodatus ja 24 h tarkastusikkuna.
-- Kaikki tarkastusjoukon käyttäjät (tarkastukset ja aikasumma) lukevat tästä CTE:stä.
-- Jakson valmistumisen 24 h viive (hae-laskettavat-tieturvallisuuspeiton-jaksot) on eri sääntö eikä kuulu tähän.
tarkastusjoukko AS MATERIALIZED (
    SELECT
        t.id,
        t.aika,
        t.luotu,
        t.muokattu,
        t.lahde,
        t.sijainti,
        t.alkuperainen_sijainti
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
tarkastukset AS (
    SELECT
        CASE
        WHEN t.lahde = 'harja-api' THEN COALESCE(t.alkuperainen_sijainti, t.sijainti)
        WHEN t.lahde = 'harja-ui' THEN t.sijainti
        END AS geometria,
        t.lahde,
        t.alkuperainen_sijainti IS NULL AS alkuperainen_puuttuu
    FROM tarkastusjoukko t
),
-- Sama sormenjälki kuin tieturvallisuuspeiton_tarkastussormenjalki-funktiossa:
-- lukumäärä on tarkastuksia-sarake ja aikasumma tallennetaan vanhentumistarkistusta varten.
tarkastusten_aikasumma AS (
    SELECT COALESCE(SUM((EXTRACT(EPOCH FROM COALESCE(t.muokattu, t.luotu))
                         * 1000000)::BIGINT), 0) AS aikasumma
    FROM tarkastusjoukko t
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
-- Puskurointi tehdään yhdistetyistä viivoista (ST_LineMerge) ja erillisistä pisteistä.
-- ST_Union pilkkoo reitin risteyksissä tuhansiin osiin, mikä hidastaa ST_Bufferia moninkertaisesti.
-- Puskurin hinta riippuu lähdegeometrian pisteiden määrästä, ei säteestä. GPS-reitin lähes suorat
-- pistejonot yksinkertaistetaan ennen puskurointia: 1 m puskurille 0,05 m ja 100 m puskurille 1 m
-- (1 % säteestä). quad_segs=16 pitää puskurin reunan virheen alle 0,1 m:n tarkkuudessa.
-- Yksinkertaistus tehdään vain viivoille: uudemmilla GEOS-versioilla yksinkertaistetun
-- GeometryCollectionin puskuri jättää osan viivoista pois.
puskurit AS MATERIALIZED (
    SELECT
        r.geometria AS reitti,
        ST_Buffer(y.tarkka, 1, 'quad_segs=16') AS tarkka_puskuri,
        ST_Buffer(y.toleranssi, 100, 'quad_segs=16') AS toleranssipuskuri,
        r.tarkastuksia,
        r.api_tarkastuksia,
        r.ui_tarkastuksia,
        r.puutteellisia_tarkastuksia
    FROM tarkastusreitit r
    CROSS JOIN LATERAL (
        SELECT ST_LineMerge(ST_CollectionExtract(r.geometria, 2)) AS viivat,
               ST_CollectionExtract(r.geometria, 1) AS pisteet
    ) p
    CROSS JOIN LATERAL (
        SELECT ST_Collect(ST_Simplify(p.viivat, 0.05, TRUE), p.pisteet) AS tarkka,
               ST_Collect(ST_Simplify(p.viivat, 1, TRUE), p.pisteet) AS toleranssi
    ) y
),
geometriat AS (
    SELECT
        v.geometria AS vaadittu_verkko,
        CASE
        WHEN :karttageometriat IS NOT TRUE OR
        p.geometria IS NULL OR r.toleranssipuskuri IS NULL THEN NULL
        WHEN ST_CoveredBy(p.geometria, r.toleranssipuskuri) THEN p.geometria
        WHEN ST_Disjoint(p.geometria, r.toleranssipuskuri) THEN
        ST_GeomFromText('LINESTRING EMPTY', 3067)
        ELSE ST_Intersection(p.geometria, r.toleranssipuskuri)
        END AS pois_suljettu_verkko,
        r.reitti AS tarkastusreitit,
        CASE
        WHEN v.geometria IS NULL OR r.tarkka_puskuri IS NULL THEN NULL
        WHEN ST_CoveredBy(v.geometria, r.tarkka_puskuri) THEN v.geometria
        WHEN ST_Disjoint(v.geometria, r.tarkka_puskuri) THEN
        ST_GeomFromText('LINESTRING EMPTY', 3067)
        ELSE ST_Intersection(v.geometria, r.tarkka_puskuri)
        END AS tarkka_peitto,
        CASE
        WHEN v.geometria IS NULL OR r.toleranssipuskuri IS NULL THEN NULL
        WHEN ST_CoveredBy(v.geometria, r.toleranssipuskuri) THEN v.geometria
        WHEN ST_Disjoint(v.geometria, r.toleranssipuskuri) THEN
        ST_GeomFromText('LINESTRING EMPTY', 3067)
        ELSE ST_Intersection(v.geometria, r.toleranssipuskuri)
        END AS toleroitu_peitto,
        CASE
        WHEN :karttageometriat IS NOT TRUE OR v.geometria IS NULL OR r.toleranssipuskuri IS NULL THEN NULL
        WHEN ST_CoveredBy(v.geometria, r.tarkka_puskuri) THEN
        ST_GeomFromText('LINESTRING EMPTY', 3067)
        WHEN ST_Disjoint(v.geometria, r.tarkka_puskuri) THEN
        CASE
        WHEN ST_CoveredBy(v.geometria, r.toleranssipuskuri) THEN v.geometria
        WHEN ST_Disjoint(v.geometria, r.toleranssipuskuri) THEN
        ST_GeomFromText('LINESTRING EMPTY', 3067)
        ELSE ST_Intersection(v.geometria, r.toleranssipuskuri)
        END
        ELSE ST_Difference(
        CASE
        WHEN ST_CoveredBy(v.geometria, r.toleranssipuskuri) THEN v.geometria
        WHEN ST_Disjoint(v.geometria, r.toleranssipuskuri) THEN
        ST_GeomFromText('LINESTRING EMPTY', 3067)
        ELSE ST_Intersection(v.geometria, r.toleranssipuskuri)
        END,
        r.tarkka_puskuri)
        END AS vain_toleranssipeitto,
        CASE
        WHEN :karttageometriat IS NOT TRUE OR v.geometria IS NULL THEN NULL
        WHEN r.toleranssipuskuri IS NULL THEN v.geometria
        ELSE ST_Difference(v.geometria, r.toleranssipuskuri)
        END AS kattamaton_verkko
    FROM urakka_verkko v
    CROSS JOIN pois_suljettu_verkko p
    CROSS JOIN puskurit r
),
laskenta AS (
    SELECT
        COALESCE(ST_Length(v.geometria), 0) AS vaadittu_pituus,
        COALESCE(ST_Length(g.tarkka_peitto), 0) AS tarkka_pituus,
        COALESCE(ST_Length(g.toleroitu_peitto), 0) AS toleroitu_pituus,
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
        COALESCE(ST_Length(g.tarkastusreitit), 0) AS tarkastusreitit_pituus,
        COALESCE(ST_Length(g.vain_toleranssipeitto), 0) AS vain_toleranssipeitto_pituus,
        COALESCE(ST_Length(g.kattamaton_verkko), 0) AS kattamaton_verkko_pituus,
        COALESCE(ST_Length(g.pois_suljettu_verkko), 0) AS pois_suljettu_verkko_pituus,
        CASE
        WHEN :karttageometriat IS TRUE THEN
        ST_SetSRID(ST_SimplifyPreserveTopology(g.vaadittu_verkko, 1), 3067)
        END AS vaadittu_verkko_geometria,
        CASE
        WHEN :karttageometriat IS TRUE THEN
        ST_SetSRID(ST_SimplifyPreserveTopology(g.tarkastusreitit, 1), 3067)
        END AS tarkastusreitit_geometria,
        CASE
        WHEN :karttageometriat IS TRUE THEN
        ST_SetSRID(ST_SimplifyPreserveTopology(g.tarkka_peitto, 1), 3067)
        END AS tarkka_peitto_geometria,
        CASE
        WHEN :karttageometriat IS TRUE THEN
        ST_SetSRID(ST_SimplifyPreserveTopology(g.toleroitu_peitto, 1), 3067)
        END AS toleroitu_peitto_geometria,
        CASE
        WHEN :karttageometriat IS TRUE THEN
        ST_SetSRID(ST_SimplifyPreserveTopology(g.vain_toleranssipeitto, 1), 3067)
        END AS vain_toleranssipeitto_geometria,
        CASE
        WHEN :karttageometriat IS TRUE THEN
        ST_SetSRID(ST_SimplifyPreserveTopology(g.kattamaton_verkko, 1), 3067)
        END AS kattamaton_verkko_geometria,
        CASE
        WHEN :karttageometriat IS TRUE THEN
        ST_SetSRID(ST_SimplifyPreserveTopology(g.pois_suljettu_verkko, 1), 3067)
        END AS pois_suljettu_verkko_geometria,
        3067 AS geometrioiden_srid,
        tas.aikasumma AS tarkastusten_aikasumma,
        v.luotu AS verkko_luotu
    FROM urakka_verkko v
    CROSS JOIN pois_suljettu_verkko p
    CROSS JOIN puskurit r
    CROSS JOIN tarkastusten_aikasumma tas
    CROSS JOIN geometriat g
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
    tarkastusreitit_pituus,
    vain_toleranssipeitto_pituus,
    kattamaton_verkko_pituus,
    pois_suljettu_verkko_pituus,
    vaadittu_verkko_geometria,
    tarkastusreitit_geometria,
    tarkka_peitto_geometria,
    toleroitu_peitto_geometria,
    vain_toleranssipeitto_geometria,
    kattamaton_verkko_geometria,
    pois_suljettu_verkko_geometria,
    geometrioiden_srid,
    tarkastusten_aikasumma,
    verkko_luotu,
    CASE
    WHEN vaadittu_pituus = 0 THEN 'ei-vaadittua-verkkoa'
    WHEN tarkastuksia = 0 THEN 'ei-tarkastuksia'
    WHEN puutteellisia_tarkastuksia > 0 THEN 'puutteellinen'
    ELSE 'valmis'
    END AS laskennan_tila
FROM laskenta;

-- name: hae-peittokartan-jakso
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
    tp.tarkka_pois_suljettu_pituus AS "tarkka-pois-suljettu-pituus",
    tp.toleroitu_pois_suljettu_pituus AS "toleroitu-pois-suljettu-pituus",
    tp.tarkastuksia,
    tp.api_tarkastuksia AS "api-tarkastuksia",
    tp.ui_tarkastuksia AS "ui-tarkastuksia",
    tp.puutteellisia_tarkastuksia AS "puutteellisia-tarkastuksia",
    tp.laskennan_tila AS "laskennan-tila",
    tp.laskentaversio,
    tp.verkko_luotu AS "verkko-luotu",
    COALESCE(tp.muokattu, tp.luotu) AS "laskettu"
FROM tieturvallisuuden_tarkastuspeitto tp
JOIN urakka u ON u.id = tp.urakka
JOIN organisaatio o ON o.id = u.elinvoimakeskus_id
WHERE tp.urakka = :urakka_id
  AND tp.jakso_alku::DATE = :jakso_alku::DATE
ORDER BY tp.laskentaversio DESC
LIMIT 1;

-- name: hae-tieturvallisuuspeiton-erittely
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
    edellinen.verkko_luotu AS "edellinen-verkko-luotu",
    COALESCE(tp.muokattu, tp.luotu) AS "laskettu"
FROM tieturvallisuuden_tarkastuspeitto tp
JOIN urakka u ON u.id = tp.urakka
JOIN organisaatio o ON o.id = u.elinvoimakeskus_id
LEFT JOIN LATERAL (
    -- Saman laskentaversion ylikirjoitus voittaa aktiivisen vanhemman version.
    SELECT h.verkko_luotu, 1 AS lahdejarjestys, h.laskentaversio, h.historia_id
    FROM tieturvallisuuden_tarkastuspeitto_historia h
    WHERE h.urakka = tp.urakka
      AND h.jakso_alku = tp.jakso_alku
      AND h.laskentaversio = tp.laskentaversio
    UNION ALL
    SELECT vanha.verkko_luotu, 2 AS lahdejarjestys, vanha.laskentaversio, NULL::BIGINT
    FROM tieturvallisuuden_tarkastuspeitto vanha
    WHERE vanha.urakka = tp.urakka
      AND vanha.jakso_alku = tp.jakso_alku
      AND vanha.laskentaversio < tp.laskentaversio
    ORDER BY lahdejarjestys, laskentaversio DESC NULLS LAST, historia_id DESC NULLS LAST
    LIMIT 1
) edellinen ON TRUE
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
    laskentaversio, verkko_luotu, tarkastusten_aikasumma, luoja, muokkaaja
)
VALUES (
    :urakka_id, :jakso_alku, :jakso_loppu,
    :vaadittu_pituus, :tarkka_pituus, :toleroitu_pituus,
    :tarkka_pois_suljettu_pituus, :toleroitu_pois_suljettu_pituus,
    :tarkastuksia, :api_tarkastuksia, :ui_tarkastuksia,
    :puutteellisia_tarkastuksia, :laskennan_tila,
    :laskentaversio, :verkko_luotu, :tarkastusten_aikasumma, :luoja, :luoja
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
    tarkastusten_aikasumma = EXCLUDED.tarkastusten_aikasumma,
    muokattu = CURRENT_TIMESTAMP,
    muokkaaja = EXCLUDED.muokkaaja;
