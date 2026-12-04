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

-- name: vapauta-lukko
UPDATE lukko
   SET lukko = NULL
 WHERE tunniste = :tunniste
   AND lukko = :omistaja
RETURNING TRUE AS vapautettu;
