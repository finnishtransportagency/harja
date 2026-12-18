DO $$
BEGIN
  IF (SELECT hyvaksytty_pituus FROM yllapitokohde WHERE id = 1) IS DISTINCT FROM 1100 THEN
    RAISE EXCEPTION 'Hyväksytyn pääkohteen pituutta ei täydennetty';
  END IF;
  IF (SELECT hyvaksytty_pituus FROM yllapitokohdeosa WHERE id = 1) IS DISTINCT FROM 900 THEN
    RAISE EXCEPTION 'Alikohteen omaa tieosoitetta ei käytetty';
  END IF;
  IF (SELECT hyvaksytty_pituus FROM yllapitokohdeosa WHERE id = 2) IS DISTINCT FROM 0 THEN
    RAISE EXCEPTION 'Nollapituus ei säilynyt';
  END IF;
  IF EXISTS (SELECT 1 FROM yllapitokohde WHERE id IN (2, 3, 4) AND hyvaksytty_pituus IS NOT NULL) THEN
    RAISE EXCEPTION 'Avoin, poistettu tai puutteellinen kohde sai pituuden';
  END IF;
  IF (SELECT muokkaaja FROM yllapitokohde WHERE id = 1) IS DISTINCT FROM 10 THEN
    RAISE EXCEPTION 'Täydennyksen muokkaaja puuttuu';
  END IF;
  IF paallystyskohteen_tieosoitteen_pituus(20, 2, 200, 1, 100) IS DISTINCT FROM 1100 THEN
    RAISE EXCEPTION 'Käänteisen osoitteen pituus on virheellinen';
  END IF;
  IF paallystyskohteen_tieosoitteen_pituus(999, 1, 100, 1, 200) IS DISTINCT FROM 100 THEN
    RAISE EXCEPTION 'Yksiosaisen osoitteen pituus on virheellinen';
  END IF;
  IF paallystyskohteen_tieosoitteen_pituus(20, 1, 1100, 2, 200) IS NOT NULL THEN
    RAISE EXCEPTION 'Virheellinen osoite sai pituuden';
  END IF;
  IF paallystyskohteen_tieosoitteen_pituus(30, 1, 100, 1, 200) IS DISTINCT FROM 100 THEN
    RAISE EXCEPTION 'Puuttuvan yksiosaisen osoitteen pituus ei vastaa Clojure-laskentaa';
  END IF;
  IF paallystyskohteen_tieosoitteen_pituus(20, 3, 100, 3, 200) IS DISTINCT FROM 100 THEN
    RAISE EXCEPTION 'Osoitteen ulkopuoliset tieosat vaikuttavat pituuteen';
  END IF;
END;
$$;
UPDATE tr_osien_pituudet SET pituus = 1300 WHERE tie = 20 AND osa = 1;
DO $$
BEGIN
  IF (SELECT hyvaksytty_pituus FROM yllapitokohde WHERE id = 1) IS DISTINCT FROM 1100 THEN
    RAISE EXCEPTION 'Tieverkon muutos muutti hyväksytyn pituuden';
  END IF;
  IF paallystyskohteen_tieosoitteen_pituus(20, 1, 100, 2, 200) IS DISTINCT FROM 1400 THEN
    RAISE EXCEPTION 'Avoimen osoitteen pituus ei muuttunut';
  END IF;
END;
$$;
