-- VHU urakoiden sanktiot ja bonukset tullaan rajoittamaan vuositasolla johonkin maksimimäärään. Esin joitakin bonuksia voi olla vain 1 tai 2 vuodessa.
ALTER TABLE bonus_profiili_rivi
    ADD COLUMN kirjausten_maksimimaara_hoitovuodessa INTEGER,
    ADD COLUMN kirjausten_maksimimaara_hoitovuodessa_virhe TEXT;

ALTER TABLE bonus_profiili_rivi
    ADD CONSTRAINT bonus_profiili_rivi_kirjausten_maksimimaara_check
        CHECK (kirjausten_maksimimaara_hoitovuodessa IS NULL
            OR kirjausten_maksimimaara_hoitovuodessa > 0);

COMMENT ON COLUMN bonus_profiili_rivi.kirjausten_maksimimaara_hoitovuodessa
    IS 'Sallittujen aktiivisten bonuskirjausten enimmäismäärä urakan hoitovuodessa. NULL tarkoittaa rajoittamatonta.';
COMMENT ON COLUMN bonus_profiili_rivi.kirjausten_maksimimaara_hoitovuodessa_virhe
    IS 'Virheviesti, joka näytetään, jos kirjausten_maksimimaara_hoitovuodessa ylittyy.';

ALTER TABLE sanktio_profiili_rivi
    ADD COLUMN kirjausten_maksimimaara_hoitovuodessa INTEGER,
    ADD COLUMN kirjausten_maksimimaara_hoitovuodessa_virhe TEXT,
    ADD COLUMN laskenta_aika_akseli TEXT NOT NULL DEFAULT 'hoitovuosi', -- Voilla hoitovuosi tai urakka. Tällä hetkellä vain hoitovuosi on tarpeen.
    ADD COLUMN laskentaryhma TEXT;

ALTER TABLE sanktio_profiili_rivi
    ADD CONSTRAINT sanktio_profiili_rivi_kirjausten_maksimimaara_check
        CHECK (kirjausten_maksimimaara_hoitovuodessa IS NULL
            OR kirjausten_maksimimaara_hoitovuodessa > 0),
    ADD CONSTRAINT sanktio_profiili_rivi_laskenta_aika_akseli_check
        CHECK (laskenta_aika_akseli IN ('hoitovuosi', 'urakka')),
    ADD CONSTRAINT sanktio_profiili_rivi_laskentaryhma_check
        CHECK (laskentaryhma IS NULL OR btrim(laskentaryhma) <> '');

COMMENT ON COLUMN sanktio_profiili_rivi.kirjausten_maksimimaara_hoitovuodessa
    IS 'Sallittujen aktiivisten sanktiokirjausten enimmäismäärä urakan hoitovuodessa. NULL tarkoittaa rajoittamatonta.';
COMMENT ON COLUMN sanktio_profiili_rivi.kirjausten_maksimimaara_hoitovuodessa_virhe
    IS 'Virheviesti, joka näytetään, jos kirjausten_maksimimaara_hoitovuodessa ylittyy.';
COMMENT ON COLUMN sanktio_profiili_rivi.laskenta_aika_akseli
    IS 'Käytetäänkö profiloidun sanktion kertamäärien ja muiden aikajaksoriippuvaisten arvojen laskennassa hoitovuotta vai koko urakka-aikaa.';
COMMENT ON COLUMN sanktio_profiili_rivi.laskentaryhma
    IS 'Valinnainen yhteinen ryhmä, johon kuuluvien sanktioiden kertamäärä lasketaan yhdessä. NULL tarkoittaa, että rivi muodostaa oman ryhmänsä.';

ALTER TABLE sanktio_profiili_rivi_summamaaritys
    DROP CONSTRAINT sanktio_profiili_rivi_summamaaritys_laskentatapa_check,
    ADD CONSTRAINT sanktio_profiili_rivi_summamaaritys_laskentatapa_check
        CHECK (laskentatapa IS NULL
            OR laskentatapa IN ('tiekm_yksikkohinta',
                                'prosenttiosuus_syotteesta',
                                'prosentti_urakan_vuosittaisesta_tavoitehinnasta',
                                'portaittainen_kertakohtainen_summa',
                                'yksikkohinta_alkavalta_aikajaksolta'));

CREATE TABLE sanktio_profiili_rivi_summaporras
(
    id                                    SERIAL PRIMARY KEY,
    sanktio_profiili_rivi_summamaaritys_id INTEGER NOT NULL
        REFERENCES sanktio_profiili_rivi_summamaaritys (id),
    sanktionumero                         INTEGER NOT NULL,
    summa_euroina                         NUMERIC(12, 2),
    luoja                                 INTEGER NOT NULL REFERENCES kayttaja (id),
    luotu                                 TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    muokkaaja                             INTEGER NOT NULL REFERENCES kayttaja (id),
    muokattu                              TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (sanktio_profiili_rivi_summamaaritys_id, sanktionumero),
    CHECK (sanktionumero > 0),
    CHECK (summa_euroina IS NULL OR summa_euroina >= 0)
);

CREATE INDEX sanktio_profiili_rivi_summaporras_summamaaritys_idx
    ON sanktio_profiili_rivi_summaporras (sanktio_profiili_rivi_summamaaritys_id, sanktionumero);

COMMENT ON TABLE sanktio_profiili_rivi_summaporras
    IS 'Portaittaisen sanktion summaportaiden sanktionumerot. Valitaan suurin sanktionumero, joka ei ylitä nykyistä sanktioiden määrää. NULL-summa tarkoittaa, ettei kyseiselle portaalle määrätä automaattista summaa.';
