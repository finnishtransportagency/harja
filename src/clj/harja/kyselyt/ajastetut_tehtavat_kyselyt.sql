-- name: lisaa_ajastettu_tehtava!
INSERT INTO ajastetut_tehtavat (tyyppi, alkuaika_valilta, loppuaika_valilta, onnistunut, virhe, luotu)
VALUES (:tyyppi::ajastettu_tehtava, :alkuaika_valilta, :loppuaika_valilta, :onnistunut, :virhe, NOW());

-- name: hae-viimeisin-onnistunut-ajokerta
SELECT alkuaika_valilta, loppuaika_valilta, onnistunut, virhe, luotu
  FROM ajastetut_tehtavat
 WHERE tyyppi = :tyyppi::ajastettu_tehtava
   AND onnistunut = TRUE
 ORDER BY loppuaika_valilta DESC
 LIMIT 1;

-- name: aloita-jatkuva-ajo<!
INSERT INTO ajastetut_tehtavat (
    tyyppi, onnistunut, luotu, kaynnistetty, tila, suoritustapa,
    maksimikesto_sekunteina, rajaus, urakka,
    hoitokauden_alkuvuosi, elinvoimakeskus
)
VALUES (
    :tyyppi::ajastettu_tehtava,
    NULL,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    'aloitettu',
    :suoritustapa,
    :maksimikesto_sekunteina,
    :rajaus::jsonb,
    :urakka_id,
    :hoitokauden_alkuvuosi,
    :evk_id
)
RETURNING id;

-- name: paivita-jatkuvan-ajon-tila!
UPDATE ajastetut_tehtavat
   SET tila = :tila,
       onnistunut = :onnistunut,
       kasitelty_maara = :kasitelty_maara,
       virhe = :virhe,
       virhe_tiedot = :virhe_tiedot::jsonb,
       mittaus = COALESCE(:mittaus::jsonb, mittaus),
       valmistunut = CASE
           WHEN :valmistunut THEN CURRENT_TIMESTAMP
           ELSE valmistunut
       END
 WHERE id = :id;

-- name: pyyda-jatkuvan-ajon-pysaytysta!
UPDATE ajastetut_tehtavat
   SET pysaytys_pyydetty = TRUE
 WHERE id = :id
   AND onnistunut IS NULL
   AND tila IN ('aloitettu', 'kaynnissa');

-- name: paata-keskeytyneet-tieturvallisuuspeiton-ajot!
UPDATE ajastetut_tehtavat
   SET onnistunut = FALSE,
       tila = CASE WHEN tila IN ('aloitettu', 'kaynnissa') THEN 'virhe' ELSE tila END,
       virhe = :virhe,
       valmistunut = CURRENT_TIMESTAMP
 WHERE tyyppi IN ('tieturvallisuuspeiton_paivitys', 'tieturvallisuuspeiton_historiataytto')
   AND onnistunut IS NULL
   AND valmistunut IS NULL;

-- name: jatkuvan-ajon-pysaytys-pyydetty
SELECT pysaytys_pyydetty
  FROM ajastetut_tehtavat
 WHERE id = :id;

-- name: hae-viimeisin-jatkuva-ajo
WITH lukon_tila AS (
    SELECT EXISTS (
        SELECT 1
        FROM lukko l
        WHERE l.tunniste = :lukon_tunniste
          AND l.lukko IS NOT NULL
          AND l.lukittu >
              CURRENT_TIMESTAMP
              - (:lukon_vanhenemisaika * INTERVAL '1 second')
    ) AS kaynnissa
)
SELECT
    id,
    CASE
    WHEN tila IN ('aloitettu', 'kaynnissa') AND NOT l.kaynnissa
    THEN 'virhe'
    ELSE tila
    END AS tila,
    kaynnistetty,
    valmistunut,
    kasitelty_maara AS "kasitelty-maara",
    maksimikesto_sekunteina AS "maksimikesto-sekunteina",
    onnistunut,
    rajaus,
    virhe_tiedot AS "virhe-tiedot",
    mittaus
FROM ajastetut_tehtavat
CROSS JOIN lukon_tila l
WHERE tyyppi = :tyyppi::ajastettu_tehtava
ORDER BY id DESC
LIMIT 1;

-- name: hae-jatkuvan-ajon-historia
WITH lukon_tila AS (
    SELECT EXISTS (
        SELECT 1
        FROM lukko l
        WHERE l.tunniste = :lukon_tunniste
          AND l.lukko IS NOT NULL
          AND l.lukittu >
              CURRENT_TIMESTAMP
              - (:lukon_vanhenemisaika * INTERVAL '1 second')
    ) AS kaynnissa
)
SELECT
    a.id,
    CASE
    WHEN a.tila IN ('aloitettu', 'kaynnissa') AND NOT l.kaynnissa
    THEN 'virhe'
    ELSE a.tila
    END AS tila,
    a.kaynnistetty,
    a.valmistunut,
    a.kasitelty_maara AS "kasitelty-maara",
    a.maksimikesto_sekunteina AS "maksimikesto-sekunteina",
    a.onnistunut,
    a.rajaus,
    a.mittaus,
    COALESCE(u.lyhyt_nimi, u.nimi) AS "urakka-nimi",
    o.nimi AS "evk-nimi",
    a.hoitokauden_alkuvuosi AS "hoitokauden-alkuvuosi"
FROM ajastetut_tehtavat a
CROSS JOIN lukon_tila l
LEFT JOIN urakka u ON u.id = a.urakka
LEFT JOIN organisaatio o ON o.id = a.elinvoimakeskus
WHERE a.tyyppi = :tyyppi::ajastettu_tehtava
ORDER BY a.id DESC
LIMIT :maara;

-- name: aloita-tieturvallisuuspeiton-paivitys<!
INSERT INTO ajastetut_tehtavat (
    tyyppi, onnistunut, luotu, kaynnistetty, urakka,
    hoitokauden_alkuvuosi, elinvoimakeskus
)
VALUES (
    'tieturvallisuuspeiton_paivitys',
    NULL,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    :urakka_id,
    :hoitokauden_alkuvuosi,
    :evk_id
)
RETURNING id;

-- name: paata-tieturvallisuuspeiton-paivitys!
UPDATE ajastetut_tehtavat
   SET onnistunut = :onnistunut,
       virhe = :virhe,
       kasitelty_maara = :kasitelty_maara,
       valmistunut = CURRENT_TIMESTAMP
 WHERE id = :id
   AND tyyppi = 'tieturvallisuuspeiton_paivitys';

-- name: paivita-tieturvallisuuspeiton-paivityksen-edistyminen!
UPDATE ajastetut_tehtavat
   SET kasitelty_maara = :kasitelty_maara
 WHERE id = :id
   AND tyyppi = 'tieturvallisuuspeiton_paivitys';

-- name: hae-viimeisin-tieturvallisuuspeiton-yritys
WITH lukon_tila AS (
    SELECT EXISTS (
        SELECT 1
        FROM lukko l
        WHERE l.tunniste = :lukon_tunniste
          AND l.lukko IS NOT NULL
          AND l.lukittu >
              CURRENT_TIMESTAMP
              - (:lukon_vanhenemisaika * INTERVAL '1 second')
    ) AS kaynnissa
)
SELECT
    CASE
    WHEN a.onnistunut IS NULL AND NOT l.kaynnissa
    THEN FALSE
    ELSE a.onnistunut
    END AS onnistunut,
    a.kaynnistetty,
    a.valmistunut,
    a.kasitelty_maara AS "kasitelty-maara",
    a.urakka AS "urakka-id",
    a.hoitokauden_alkuvuosi AS "hoitokauden-alkuvuosi",
    a.elinvoimakeskus AS "evk-id",
    CASE
    WHEN a.onnistunut IS FALSE
    OR (a.onnistunut IS NULL AND NOT l.kaynnissa)
    THEN 'Tieturvallisuuspeiton päivitys epäonnistui. Tarkista palvelinloki.'
    ELSE NULL
    END AS "virheviesti"
FROM ajastetut_tehtavat a
CROSS JOIN lukon_tila l
WHERE a.tyyppi = 'tieturvallisuuspeiton_paivitys'
ORDER BY a.id DESC
LIMIT 1;

-- name: hae-viimeisin-onnistunut-tieturvallisuuspeiton-paivitys
SELECT
    kaynnistetty,
    valmistunut,
    kasitelty_maara AS "kasitelty-maara",
    urakka AS "urakka-id",
    hoitokauden_alkuvuosi AS "hoitokauden-alkuvuosi",
    elinvoimakeskus AS "evk-id"
FROM ajastetut_tehtavat
WHERE tyyppi = 'tieturvallisuuspeiton_paivitys'
  AND onnistunut IS TRUE
ORDER BY id DESC
LIMIT 1;
