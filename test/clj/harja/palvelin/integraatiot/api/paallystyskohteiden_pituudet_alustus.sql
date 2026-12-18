CREATE TABLE kayttaja (id INTEGER PRIMARY KEY, kayttajanimi TEXT);
CREATE TABLE tr_osien_pituudet (tie INTEGER, osa INTEGER, pituus INTEGER, PRIMARY KEY (tie, osa));
CREATE TABLE yllapitokohde (
  id INTEGER PRIMARY KEY, tr_numero INTEGER, tr_alkuosa INTEGER, tr_alkuetaisyys INTEGER,
  tr_loppuosa INTEGER, tr_loppuetaisyys INTEGER, muokkaaja INTEGER, muokattu TIMESTAMP
);
CREATE TABLE yllapitokohdeosa (
  id INTEGER PRIMARY KEY, yllapitokohde INTEGER, tr_numero INTEGER, tr_alkuosa INTEGER,
  tr_alkuetaisyys INTEGER, tr_loppuosa INTEGER, tr_loppuetaisyys INTEGER, muokattu TIMESTAMP
);
ALTER TABLE yllapitokohde
  ADD COLUMN yhaid INTEGER, ADD COLUMN poistettu BOOLEAN DEFAULT FALSE, ADD COLUMN urakka INTEGER,
  ADD COLUMN yha_kohdenumero INTEGER, ADD COLUMN yllapitokohdetyotyyppi TEXT,
  ADD COLUMN nimi TEXT, ADD COLUMN tunnus TEXT, ADD COLUMN yotyo BOOLEAN,
  ADD COLUMN karttapaivamaara TIMESTAMP, ADD COLUMN luotu TIMESTAMP DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE yllapitokohdeosa
  ADD COLUMN yhaid INTEGER, ADD COLUMN poistettu BOOLEAN DEFAULT FALSE, ADD COLUMN sijainti TEXT,
  ADD COLUMN tr_kaista INTEGER, ADD COLUMN tr_ajorata INTEGER, ADD COLUMN karttapaivamaara TIMESTAMP,
  ADD COLUMN paallystetyyppi INTEGER, ADD COLUMN raekoko INTEGER, ADD COLUMN massamenekki NUMERIC,
  ADD COLUMN massamaara NUMERIC, ADD COLUMN tyomenetelma INTEGER, ADD COLUMN nimi TEXT,
  ADD COLUMN yllapitoluokka INTEGER, ADD COLUMN toimenpide TEXT, ADD COLUMN keskimaarainen_vuorokausiliikenne INTEGER,
  ADD COLUMN luotu TIMESTAMP DEFAULT CURRENT_TIMESTAMP;
CREATE TABLE yllapitokohteen_kustannukset (
  yllapitokohde INTEGER, sopimuksen_mukaiset_tyot NUMERIC, maaramuutokset NUMERIC,
  bitumi_indeksi NUMERIC, kaasuindeksi NUMERIC, maku_paallysteet NUMERIC, muokattu TIMESTAMP
);
CREATE FUNCTION st_simplify(geom TEXT, toleranssi INTEGER) RETURNS TEXT LANGUAGE SQL IMMUTABLE AS $$ SELECT geom $$;
CREATE FUNCTION st_astext(geom TEXT) RETURNS TEXT LANGUAGE SQL IMMUTABLE AS $$ SELECT geom $$;
CREATE TYPE paallystystila AS ENUM ('aloitettu', 'valmis', 'lukittu');
CREATE TABLE paallystysilmoitus (
  id INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY, paallystyskohde INTEGER,
  tila paallystystila, paatos_tekninen_osa TEXT, poistettu BOOLEAN, versio INTEGER,
  ilmoitustiedot JSONB, perustelu_tekninen_osa TEXT, kasittelyaika_tekninen_osa DATE,
  asiatarkastus_pvm DATE, asiatarkastus_tarkastaja TEXT, asiatarkastus_hyvaksytty BOOLEAN,
  asiatarkastus_lisatiedot TEXT
);
INSERT INTO kayttaja VALUES (10, 'Integraatio');
INSERT INTO tr_osien_pituudet VALUES (20, 1, 1000), (20, 2, 1000), (21, 1, 800), (21, 2, 1000), (30, 5, 1000);
INSERT INTO yllapitokohde (id, tr_numero, tr_alkuosa, tr_alkuetaisyys, tr_loppuosa, tr_loppuetaisyys, muokkaaja, muokattu) VALUES
  (1, 20, 1, 100, 2, 200, NULL, NULL),
  (2, 20, 1, 100, 2, 200, NULL, NULL),
  (3, 20, 1, NULL, 2, 200, NULL, NULL),
  (4, 20, 1, 100, 2, 200, NULL, NULL);
INSERT INTO yllapitokohdeosa (id, yllapitokohde, tr_numero, tr_alkuosa, tr_alkuetaisyys, tr_loppuosa, tr_loppuetaisyys, muokattu) VALUES
  (1, 1, 21, 1, 100, 2, 200, NULL),
  (2, 1, 20, 1, 100, 1, 100, NULL),
  (3, 2, 20, 1, 100, 2, 200, NULL);
UPDATE yllapitokohdeosa SET poistettu = TRUE WHERE id = 2;
INSERT INTO paallystysilmoitus (paallystyskohde, tila, paatos_tekninen_osa, poistettu, versio) VALUES
  (1, 'lukittu', 'hyvaksytty', FALSE, 1),
  (2, 'valmis', NULL, FALSE, 2),
  (3, 'lukittu', 'hyvaksytty', FALSE, 1),
  (4, 'lukittu', 'hyvaksytty', TRUE, 2);
