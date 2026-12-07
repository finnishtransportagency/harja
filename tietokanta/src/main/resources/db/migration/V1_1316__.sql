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
