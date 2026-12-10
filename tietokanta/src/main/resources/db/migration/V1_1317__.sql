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
    ADD COLUMN virhe_tiedot          JSONB,
    ADD COLUMN mittaus                JSONB;

COMMENT ON COLUMN ajastetut_tehtavat.mittaus IS
    'Ajonaikainen, tehtävätyypin mukainen mittaustieto JSON-muodossa.';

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

-- Tieturvallisuuspeiton voimassa oleva tulos päivitetään ON CONFLICT DO UPDATE -lauseella.
-- DO UPDATE päivittää aina muokattu-ajan (laskennan aika, ks. hae-peittokartan-jakso.laskettu).
-- Ylikirjoitettava (OLD) rivi säilytetään historiataulussa vain, kun jokin tuloksen data-sarake
-- muuttuu. Pelkkä laskenta-ajan päivitys ei tuota historiariviä.
-- Nykyisessä UPDATE-polussa avainkentät (urakka, jakso_alku ja laskentaversio) pysyvät muuttumattomina.
-- Triggerin INSERT-lista ja WHEN-ehto on silti pidettävä synkassa tulevien sarakemuutosten kanssa.
-- Vain laskennan metatiedot (id, luotu, luoja, muokattu ja muokkaaja) jätetään vertailusta pois.
CREATE TABLE tieturvallisuuden_tarkastuspeitto_historia
(
    historia_id BIGSERIAL PRIMARY KEY,
    LIKE tieturvallisuuden_tarkastuspeitto
);

CREATE INDEX tieturvallisuuden_tarkastuspeitto_historia_jakso_idx
    ON tieturvallisuuden_tarkastuspeitto_historia (urakka, jakso_alku, laskentaversio, historia_id);

COMMENT ON TABLE tieturvallisuuden_tarkastuspeitto_historia IS
    'Tieturvallisuuspeiton ylikirjoitetut voimassa olleet tulokset. Uusin historiarivi on edellinen tulos. Id on voimassa olevan rivin id, joten järjestys tehdään historia_id:llä.';

CREATE FUNCTION tieturvallisuuden_tarkastuspeitto_historioi()
    RETURNS TRIGGER
    LANGUAGE plpgsql
AS
$$
BEGIN
    INSERT INTO tieturvallisuuden_tarkastuspeitto_historia (
        id, urakka, jakso_alku, jakso_loppu,
        vaadittu_pituus, tarkka_pituus, toleroitu_pituus,
        tarkka_pois_suljettu_pituus, toleroitu_pois_suljettu_pituus,
        tarkastuksia, api_tarkastuksia, ui_tarkastuksia,
        puutteellisia_tarkastuksia, laskennan_tila,
        laskentaversio, verkko_luotu, tarkastusten_muutos, tarkastusten_tiiviste,
        luotu, luoja, muokattu, muokkaaja
    )
    VALUES (
        OLD.id, OLD.urakka, OLD.jakso_alku, OLD.jakso_loppu,
        OLD.vaadittu_pituus, OLD.tarkka_pituus, OLD.toleroitu_pituus,
        OLD.tarkka_pois_suljettu_pituus, OLD.toleroitu_pois_suljettu_pituus,
        OLD.tarkastuksia, OLD.api_tarkastuksia, OLD.ui_tarkastuksia,
        OLD.puutteellisia_tarkastuksia, OLD.laskennan_tila,
        OLD.laskentaversio, OLD.verkko_luotu, OLD.tarkastusten_muutos, OLD.tarkastusten_tiiviste,
        OLD.luotu, OLD.luoja, OLD.muokattu, OLD.muokkaaja
    );
    RETURN NEW;
END;
$$;

CREATE TRIGGER tieturvallisuuden_tarkastuspeitto_historioi
    BEFORE UPDATE
    ON tieturvallisuuden_tarkastuspeitto
    FOR EACH ROW
    WHEN (OLD.jakso_loppu IS DISTINCT FROM NEW.jakso_loppu
       OR OLD.vaadittu_pituus IS DISTINCT FROM NEW.vaadittu_pituus
       OR OLD.tarkka_pituus IS DISTINCT FROM NEW.tarkka_pituus
       OR OLD.toleroitu_pituus IS DISTINCT FROM NEW.toleroitu_pituus
       OR OLD.tarkka_pois_suljettu_pituus IS DISTINCT FROM NEW.tarkka_pois_suljettu_pituus
       OR OLD.toleroitu_pois_suljettu_pituus IS DISTINCT FROM NEW.toleroitu_pois_suljettu_pituus
       OR OLD.tarkastuksia IS DISTINCT FROM NEW.tarkastuksia
       OR OLD.api_tarkastuksia IS DISTINCT FROM NEW.api_tarkastuksia
       OR OLD.ui_tarkastuksia IS DISTINCT FROM NEW.ui_tarkastuksia
       OR OLD.puutteellisia_tarkastuksia IS DISTINCT FROM NEW.puutteellisia_tarkastuksia
       OR OLD.laskennan_tila IS DISTINCT FROM NEW.laskennan_tila
       OR OLD.verkko_luotu IS DISTINCT FROM NEW.verkko_luotu
       OR OLD.tarkastusten_muutos IS DISTINCT FROM NEW.tarkastusten_muutos
       OR OLD.tarkastusten_tiiviste IS DISTINCT FROM NEW.tarkastusten_tiiviste)
EXECUTE PROCEDURE tieturvallisuuden_tarkastuspeitto_historioi();
