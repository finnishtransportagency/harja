-- Tieturvallisuustarkastusten verkkopeiton laskentatulokset
CREATE TABLE tieturvallisuuden_tarkastuspeitto
(
    id                            SERIAL PRIMARY KEY,
    urakka                        INTEGER   NOT NULL REFERENCES urakka (id),
    jakso_alku                    TIMESTAMP NOT NULL,
    jakso_loppu                   TIMESTAMP NOT NULL,
    vaadittu_pituus               NUMERIC   NOT NULL,
    tarkka_pituus                 NUMERIC   NOT NULL,
    toleroitu_pituus              NUMERIC   NOT NULL,
    tarkka_pois_suljettu_pituus   NUMERIC   NOT NULL,
    toleroitu_pois_suljettu_pituus NUMERIC  NOT NULL,
    tarkastuksia                   INTEGER   NOT NULL,
    api_tarkastuksia               INTEGER   NOT NULL,
    ui_tarkastuksia                INTEGER   NOT NULL,
    puutteellisia_tarkastuksia     INTEGER   NOT NULL,
    laskennan_tila                 TEXT      NOT NULL,
    laskentaversio                 INTEGER   NOT NULL,
    verkko_luotu                   TIMESTAMP,
    tarkastusten_muutos            BIGINT,
    luotu                          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    luoja                          INTEGER   NOT NULL REFERENCES kayttaja (id),
    muokattu                       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    muokkaaja                      INTEGER   NOT NULL REFERENCES kayttaja (id),
    UNIQUE (urakka, jakso_alku, laskentaversio),
    CHECK (jakso_loppu > jakso_alku),
    CHECK (vaadittu_pituus >= 0),
    CHECK (tarkka_pituus >= 0),
    CHECK (toleroitu_pituus >= 0),
    CHECK (tarkka_pois_suljettu_pituus >= 0),
    CHECK (toleroitu_pois_suljettu_pituus >= 0),
    CHECK (tarkastuksia >= 0),
    CHECK (api_tarkastuksia >= 0),
    CHECK (ui_tarkastuksia >= 0),
    CHECK (puutteellisia_tarkastuksia >= 0),
    CHECK (api_tarkastuksia + ui_tarkastuksia <= tarkastuksia),
    CHECK (puutteellisia_tarkastuksia <= tarkastuksia),
    CHECK (tarkastusten_muutos IS NULL OR tarkastusten_muutos >= 0),
    CHECK (tarkka_pituus <= vaadittu_pituus),
    CHECK (toleroitu_pituus <= vaadittu_pituus),
    CHECK (tarkka_pituus <= toleroitu_pituus),
    CHECK (laskentaversio > 0),
    CHECK (laskennan_tila IN ('valmis', 'puutteellinen', 'ei-vaadittua-verkkoa', 'ei-tarkastuksia'))
);

CREATE INDEX tieturvallisuuden_tarkastuspeitto_urakka_jakso_idx
    ON tieturvallisuuden_tarkastuspeitto (urakka, jakso_alku);

CREATE INDEX IF NOT EXISTS tieturvallisuusverkko_geometria_idx
    ON tieturvallisuusverkko USING GIST (geometria);

COMMENT ON TABLE tieturvallisuuden_tarkastuspeitto IS
    'Versioitu, ajastetusti laskettu tieturvallisuustarkastusten verkkopeitto urakkaa ja 14 vuorokauden jaksoa kohti.';

COMMENT ON COLUMN tieturvallisuuden_tarkastuspeitto.tarkastusten_muutos IS
    'Jakson tarkastusdatan uusin luonti- tai muokkausaika aikakauden alusta laskettuina mikrosekunteina. Mahdollistaa JDBC-paluukulun säilyttävän vanhentumistarkistuksen.';

-- Ajastettavat tieturvallisuuspeiton tehtävät
ALTER TYPE ajastettu_tehtava
    ADD VALUE 'tieturvallisuuspeiton_paivitys';

ALTER TYPE ajastettu_tehtava
    ADD VALUE 'tieturvallisuuspeiton_historiataytto';

-- Ajastettujen tehtävien laskenta- ja suoritustiedot
ALTER TABLE ajastetut_tehtavat
    ADD COLUMN kaynnistetty          TIMESTAMP,
    ADD COLUMN valmistunut           TIMESTAMP,
    ADD COLUMN kasitelty_maara       INTEGER,
    ADD COLUMN urakka                INTEGER REFERENCES urakka (id),
    ADD COLUMN hoitokauden_alkuvuosi INTEGER,
    ADD COLUMN elinvoimakeskus       INTEGER REFERENCES organisaatio (id),
    ADD COLUMN tila                  TEXT,
    ADD COLUMN suoritustapa          TEXT,
    ADD COLUMN maksimikesto_sekunteina INTEGER,
    ADD COLUMN rajaus                JSONB,
    ADD COLUMN pysaytys_pyydetty     BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN virhe_tiedot          JSONB;

ALTER TABLE ajastetut_tehtavat
    ADD CONSTRAINT ajastetut_tehtavat_kasitelty_maara_check
        CHECK (kasitelty_maara IS NULL OR kasitelty_maara >= 0),
    ADD CONSTRAINT ajastetut_tehtavat_valmistuminen_check
        CHECK (valmistunut IS NULL OR kaynnistetty IS NOT NULL),
    ADD CONSTRAINT ajastetut_tehtavat_hoitokauden_alkuvuosi_check
        CHECK (hoitokauden_alkuvuosi IS NULL OR hoitokauden_alkuvuosi >= 2023),
    ADD CONSTRAINT ajastetut_tehtavat_tila_check
        CHECK (tila IS NULL OR tila IN
               ('aloitettu', 'kaynnissa', 'budjetti-taynna',
                'pysaytetty', 'valmis', 'virhe')),
    ADD CONSTRAINT ajastetut_tehtavat_suoritustapa_check
        CHECK (suoritustapa IS NULL OR
               suoritustapa IN ('yoajo', 'historiataytto')),
    ADD CONSTRAINT ajastetut_tehtavat_maksimikesto_check
        CHECK (maksimikesto_sekunteina IS NULL OR
               maksimikesto_sekunteina BETWEEN 60 AND 86400);

CREATE INDEX ajastetut_tehtavat_jatkuva_ajo_idx
    ON ajastetut_tehtavat (tyyppi, luotu DESC)
    WHERE tila IS NOT NULL;


ALTER TABLE jarjestelman_asetukset
    ADD COLUMN tieturvallisuuspeiton_yoajon_alku TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;

COMMENT ON COLUMN jarjestelman_asetukset.tieturvallisuuspeiton_yoajon_alku IS
    'Yöajo käsittelee jaksot, jotka tulevat laskentakelpoisiksi aikaisintaan tästä ajankohdasta.';

ALTER TABLE tieturvallisuuden_tarkastuspeitto
    ADD COLUMN tarkastusten_tiiviste TEXT
        CHECK (tarkastusten_tiiviste IS NULL OR tarkastusten_tiiviste ~ '^[0-9a-f]{64}$');

COMMENT ON COLUMN tieturvallisuuden_tarkastuspeitto.tarkastusten_tiiviste IS
    'Laskennassa käytetyn aktiivisen tarkastusjoukon SHA-256-tiiviste. NULL tarkoittaa ennen käyttöönottoa laskettua tulosta.';

CREATE FUNCTION tieturvallisuuspeiton_tarkastustiiviste(
    urakka_id INTEGER, jakso_alku TIMESTAMP, jakso_loppu TIMESTAMP
) RETURNS TEXT
LANGUAGE SQL STABLE AS $$
    SELECT encode(sha256(convert_to(COALESCE(string_agg(
        r.tiiviste, '' ORDER BY r.id, r.tiiviste), ''), 'UTF8')), 'hex')
    FROM (
        SELECT t.id, encode(sha256(convert_to(jsonb_build_array(
            t.id, t.aika, t.luotu, t.muokattu, t.lahde,
            encode(ST_AsEWKB(t.sijainti), 'hex'),
            encode(ST_AsEWKB(t.alkuperainen_sijainti), 'hex')
        )::TEXT, 'UTF8')), 'hex') AS tiiviste
        FROM tarkastus t
        WHERE t.urakka = urakka_id
          AND t.tyyppi = 'tieturvallisuus'::tarkastustyyppi
          AND t.poistettu IS NOT TRUE
          AND t.lahde IN ('harja-api', 'harja-ui')
          AND t.aika >= CASE
              WHEN jakso_alku = make_timestamp(EXTRACT(YEAR FROM jakso_alku)::INTEGER, 10, 1, 0, 0, 0)
                  THEN jakso_alku
              ELSE jakso_alku + INTERVAL '24 hours'
          END
          AND t.aika < jakso_loppu + INTERVAL '24 hours'
    ) r
$$;

-- Tieturvallisuuspeiton tulosversiointi: jokainen muuttunut laskentatulos tallennetaan uutena versiona
ALTER TABLE tieturvallisuuden_tarkastuspeitto
    ADD COLUMN tulosversio INTEGER NOT NULL DEFAULT 1,
    ADD CONSTRAINT tieturvallisuuden_tarkastuspeitto_tulosversio_check CHECK (tulosversio > 0);

DO $$
DECLARE
    vanha_rajoitus TEXT;
BEGIN
    SELECT conname INTO vanha_rajoitus
    FROM pg_constraint
    WHERE conrelid = 'tieturvallisuuden_tarkastuspeitto'::REGCLASS
      AND contype = 'u'
      AND conkey = (
          SELECT ARRAY_AGG(a.attnum ORDER BY a.attnum)
          FROM pg_attribute a
          WHERE a.attrelid = 'tieturvallisuuden_tarkastuspeitto'::REGCLASS
            AND a.attname IN ('urakka', 'jakso_alku', 'laskentaversio')
      );

    IF vanha_rajoitus IS NOT NULL THEN
        EXECUTE format('ALTER TABLE tieturvallisuuden_tarkastuspeitto DROP CONSTRAINT %I', vanha_rajoitus);
    END IF;
END $$;

ALTER TABLE tieturvallisuuden_tarkastuspeitto
    ADD CONSTRAINT tieturvallisuuden_tarkastuspeitto_versio_uniikki
        UNIQUE (urakka, jakso_alku, laskentaversio, tulosversio);

COMMENT ON COLUMN tieturvallisuuden_tarkastuspeitto.tulosversio IS
    'Saman urakan, jakson ja laskentaversion tuloksen versionumero. Uusin versio on voimassa oleva tulos, vanhat säilyvät.';
-- Tieturvallisuuspeiton tulosversion numerointi atomiseksi: versionumero lasketaan samassa
-- transaktiossa, jossa rivi lisätään, ja samanaikaiset lisäykset saman urakan, jakson ja
-- laskentaversion sisällä serialisoidaan transaktiolukolla. Näin ilman ulompaa lukkoa
-- kaksi samanaikaista tallennusta ei saa samaa versionumeroa.
CREATE OR REPLACE FUNCTION tieturvallisuuden_tarkastuspeitto_seuraava_tulosversio()
    RETURNS TRIGGER
    LANGUAGE plpgsql
AS
$$
DECLARE
    seuraava_versio INTEGER;
BEGIN
    -- Lukkoavain ei saa riippua DateStyle-asetuksesta: jakso_alku muunnetaan epoch-mikrosekunneiksi
    -- kokonaislukuna, jonka tekstiesitys on sama kaikilla istunnon asetuksilla.
    PERFORM pg_advisory_xact_lock(
        hashtextextended(
            'tieturvallisuuden_tarkastuspeitto:' || NEW.urakka || ':'
                || (EXTRACT(EPOCH FROM NEW.jakso_alku) * 1000000)::BIGINT::TEXT
                || ':' || NEW.laskentaversio,
            0));

    SELECT COALESCE(MAX(v.tulosversio), 0) + 1
      INTO seuraava_versio
      FROM tieturvallisuuden_tarkastuspeitto v
     WHERE v.urakka = NEW.urakka
       AND v.jakso_alku = NEW.jakso_alku
       AND v.laskentaversio = NEW.laskentaversio;

    NEW.tulosversio := seuraava_versio;
    RETURN NEW;
END;
$$;

CREATE TRIGGER tieturvallisuuden_tarkastuspeitto_tulosversio
    BEFORE INSERT
    ON tieturvallisuuden_tarkastuspeitto
    FOR EACH ROW
EXECUTE PROCEDURE tieturvallisuuden_tarkastuspeitto_seuraava_tulosversio();
