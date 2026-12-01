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
    ADD COLUMN kirjausten_maksimimaara_hoitovuodessa_virhe TEXT;

ALTER TABLE sanktio_profiili_rivi
    ADD CONSTRAINT sanktio_profiili_rivi_kirjausten_maksimimaara_check
        CHECK (kirjausten_maksimimaara_hoitovuodessa IS NULL
            OR kirjausten_maksimimaara_hoitovuodessa > 0);

COMMENT ON COLUMN sanktio_profiili_rivi.kirjausten_maksimimaara_hoitovuodessa
    IS 'Sallittujen aktiivisten sanktiokirjausten enimmäismäärä urakan hoitovuodessa. NULL tarkoittaa rajoittamatonta.';
COMMENT ON COLUMN sanktio_profiili_rivi.kirjausten_maksimimaara_hoitovuodessa_virhe
    IS 'Virheviesti, joka näytetään, jos kirjausten_maksimimaara_hoitovuodessa ylittyy.';
