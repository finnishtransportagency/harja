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
        WHERE l.tunniste = 'tieturvallisuuspeiton_laskenta'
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
