-- name: varaa-istuntolukko
SELECT pg_try_advisory_lock(hashtext(:nimiavaruus), hashtext(:tunniste)) AS saatu;

-- name: vapauta-istuntolukko
SELECT pg_advisory_unlock(hashtext(:nimiavaruus), hashtext(:tunniste)) AS vapautettu;

-- name: aseta-lukko
SELECT aseta_lukko(:tunniste, :lukko, :aikaraja);

-- name: avaa-lukko
SELECT avaa_lukko(:tunniste);

-- name: uudista-lukko
UPDATE lukko
   SET lukittu = CURRENT_TIMESTAMP
 WHERE tunniste = :tunniste
   AND lukko = :omistaja
RETURNING TRUE AS uudistettu;

-- name: pakkovapauta-lukko
UPDATE lukko
   SET lukko = NULL
 WHERE tunniste = :tunniste
RETURNING TRUE AS vapautettu;

-- name: vapauta-lukko
UPDATE lukko
   SET lukko = NULL
 WHERE tunniste = :tunniste
   AND lukko = :omistaja
RETURNING TRUE AS vapautettu;
