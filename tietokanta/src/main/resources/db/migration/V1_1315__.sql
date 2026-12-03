WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio')
INSERT
INTO bonus_profiili
(nimi, urakkatyyppi, hoitovuosi_alku, hoitovuosi_loppu,
 alkupvm, loppupvm, aktiivinen,
 luoja, luotu, muokkaaja, muokattu)
SELECT 'vhu26',
       'vesivayla-hoito',
       1,
       20,
       DATE '2023-10-01',
       NULL,
       TRUE,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
FROM integraatio;

DO
$$
    DECLARE
        integraatioid INTEGER;
    BEGIN
        SELECT id INTO integraatioid FROM kayttaja WHERE kayttajanimi = 'Integraatio';

        ALTER TYPE erilliskustannustyyppi ADD VALUE 'biohajoavan_oljyn_kayttobonus';
        ALTER TYPE erilliskustannustyyppi ADD VALUE 'korjausaikabonus';

        INSERT INTO bonus_laji
        (koodi, nimi, kuvaus, kirjaustapa, aktiivinen, jarjestys, luoja, luotu, muokkaaja, muokattu)
        VALUES ('biohajoavan_oljyn_kayttobonus',
                'Bonus biohajoavan hydrauliöljyn käytöstä viittatöiden nostokalustossa',
                'Bonus biohajoavan hydrauliöljyn käytöstä viittatöiden nostokalustossa',
                'sanktiot-ja-bonukset',
                TRUE, 8, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('korjausaikabonus',
                'Bonus turvalaitevikojen korjausajasta',
                'Bonus turvalaitevikojen korjausajasta',
                'sanktiot-ja-bonukset',
                TRUE, 9, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP);
    END;
$$;

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio'),
     profiilirivit (bonus_koodi, jarjestys, kirjausten_maksimimaara_hoitovuodessa, kirjausten_maksimimaara_hoitovuodessa_virhe) AS
         (VALUES ('biohajoavan_oljyn_kayttobonus', 1, 2, 'Bonuksia on lisätty yhteensä jo 2 kpl valitulle urakkavuodelle. Bonusta voi saada urakkavuoden aikana enintään kahdesta ehdot täyttävästä aluksesta. '),
                 ('korjausaikabonus', 2, 1, 'Bonuksia on lisätty yhteensä jo 1 kpl valitulle urakkavuodelle. Bonusta voi saada urakkavuoden aikana enintään yhden kerran.'))
INSERT
INTO bonus_profiili_rivi
(bonus_profiili_id, bonus_laji_id, toimenpiderajauksen_tyyppi,
 toimenpide_t2_koodi, jarjestys, aktiivinen,
 kirjausten_maksimimaara_hoitovuodessa, kirjausten_maksimimaara_hoitovuodessa_virhe,
 luoja, luotu, muokkaaja, muokattu)
SELECT bp.id,
       bl.id,
       'kaikki',
       NULL,
       pr.jarjestys,
       TRUE,
       pr.kirjausten_maksimimaara_hoitovuodessa,
       pr.kirjausten_maksimimaara_hoitovuodessa_virhe,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
FROM profiilirivit pr
         JOIN bonus_profiili bp
              ON bp.nimi = 'vhu26'
         JOIN bonus_laji bl
              ON bl.koodi = pr.bonus_koodi
         CROSS JOIN integraatio;

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio')
INSERT
INTO bonus_profiili_rivi_summamaaritys
(bonus_profiili_rivi_id, maaritystapa, summa_euroina, ohjeteksti,
 jarjestys, luoja, luotu, muokkaaja, muokattu)
SELECT bpr.id,
       'automaattinen',
       5000.00,
       NULL,
       1,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
FROM bonus_profiili bp
         JOIN bonus_profiili_rivi bpr
              ON bpr.bonus_profiili_id = bp.id
         JOIN bonus_laji bl
              ON bl.id = bpr.bonus_laji_id
         CROSS JOIN integraatio
WHERE bp.nimi = 'vhu26'
  AND bl.koodi = 'biohajoavan_oljyn_kayttobonus';
