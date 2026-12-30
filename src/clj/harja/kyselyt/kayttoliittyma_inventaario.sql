-- name: hae-tarkistetut-kohteet
SELECT id
  FROM kayttoliittyma_inventaarion_tarkistus
 WHERE tarkistettu
ORDER BY id;


-- name: tallenna-tarkistus!
INSERT INTO kayttoliittyma_inventaarion_tarkistus (id, tarkistettu)
     VALUES (:id, :tarkistettu?)
         ON CONFLICT (id) DO UPDATE SET tarkistettu = EXCLUDED.tarkistettu;
