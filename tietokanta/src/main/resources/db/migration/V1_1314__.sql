WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio')
INSERT
INTO sanktio_profiili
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

-- Uusia sanktiolajeja VHU urakoille
DO
$$
    DECLARE
        integraatioid INTEGER;
    BEGIN
        SELECT id INTO integraatioid FROM kayttaja WHERE kayttajanimi = 'Integraatio';

        ALTER TYPE sanktiolaji ADD VALUE 'sopimuksen_vastainen_toiminta';
        ALTER TYPE sanktiolaji ADD VALUE 'kilpailuttamisvelvoitteen_laiminlyonti';
        ALTER TYPE sanktiolaji ADD VALUE 'ymparistoasioiden_laiminlyonnit';
        ALTER TYPE sanktiolaji ADD VALUE 'pistokokeessa_havaittu_laadunalitus';
        ALTER TYPE sanktiolaji ADD VALUE 'raportin_tosiasioita_vastaamattomat_tiedot';
        ALTER TYPE sanktiolaji ADD VALUE 'koontiraportin_toimittamisen_viivastyminen';
        ALTER TYPE sanktiolaji ADD VALUE 'tyoturvallisuus_sanktio_6';
        ALTER TYPE sanktiolaji ADD VALUE 'tyoturvallisuus_sanktio_7';
        ALTER TYPE sanktiolaji ADD VALUE 'liikenteenhoitoon_liittyva_vakava_puute';
        ALTER TYPE sanktiolaji ADD VALUE 'laatuaineistojen_puutteet';
        ALTER TYPE sanktiolaji ADD VALUE 'toimenpiteiden_kirjausten_puutteet';
        ALTER TYPE sanktiolaji ADD VALUE 'kauppamerenkulun_turvalaitteen_vasteajan_ylitys';
        ALTER TYPE sanktiolaji ADD VALUE 'muun_vaylan_turvalaitteen_vasteajan_ylitys';
        ALTER TYPE sanktiolaji ADD VALUE 'vuositarkastuksen_viivastyminen';
        ALTER TYPE sanktiolaji ADD VALUE 'laskutuksen_virheellisyys';
        ALTER TYPE sanktiolaji ADD VALUE 'vastuuhenkilon_vaihto_tai_patevyys';

        INSERT INTO sanktio_laji
        (koodi, nimi, aktiivinen, jarjestys, luoja, luotu, muokkaaja, muokattu)
        VALUES ('sopimuksen_vastainen_toiminta',
                'Sopimuksen vastainen toiminta',
                TRUE, 100, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('kilpailuttamisvelvoitteen_laiminlyonti',
                'Kilpailuttamisvelvoitteen laiminlyönti',
                TRUE, 110, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('ymparistoasioiden_laiminlyonnit',
                'Ympäristöasioihin liittyvät laiminlyönnit',
                TRUE, 120, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('pistokokeessa_havaittu_laadunalitus',
                'Tilaajan pistokokeessa havaittu laadunalitus, jota urakoitsija ei ole osoittanut ennen koetta',
                TRUE, 130, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('raportin_tosiasioita_vastaamattomat_tiedot',
                'Raporteitta tosiasioita vastaamattomat tiedot',
                TRUE, 140, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('koontiraportin_toimittamisen_viivastyminen',
                'Koontiraportin (14 vrk:n aikana tehdyistä töistä) toimittamisen viivästyminen',
                TRUE, 150, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('tyoturvallisuus_sanktio_6',
                'Työturvallisuuteen liittyvä vakava puute, laiminlyönti tai riskinotto (Sanktio 6)',
                TRUE, 160, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('tyoturvallisuus_sanktio_7',
                'Työturvallisuuteen liittyvä vakava puute, laiminlyönti tai riskinotto (Sanktio 7)',
                TRUE, 170, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('liikenteenhoitoon_liittyva_vakava_puute',
                'Liikenteenhoitoon, liikennejärjestelyihin tai niistä tiedottamiseen liittyvät vakava puute tai laiminlyönti',
                TRUE, 180, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('laatuaineistojen_puutteet',
                'Laatuaineistojen puutteet: tilaaja joutuu tarkastamaan yli kaksi kertaa',
                TRUE, 190, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('toimenpiteiden_kirjausten_puutteet',
                'Toimenpiteiden ja komponenttien kirjauksissa on puutteita ja virheellisyyksiä, joista on tilaajan puolelta jouduttu huomauttamaan enemmän kuin kerran',
                TRUE, 200, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('kauppamerenkulun_turvalaitteen_vasteajan_ylitys',
                'Kauppamerenkulun turvalaitevian vasteajan ylitys',
                TRUE, 210, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('muun_vaylan_turvalaitteen_vasteajan_ylitys',
                'Muun väylän turvalaitevian vasteajan ylitys',
                TRUE, 220, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('vuositarkastuksen_viivastyminen',
                'Vuositarkastuksen viivästyminen',
                TRUE, 230, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('laskutuksen_virheellisyys',
                'Laskutuksen virheellisyys, jonka takia laskua ei ole voitu hyväksyä',
                TRUE, 240, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('vastuuhenkilon_vaihto_tai_patevyys',
                'Vastuuhenkilöön vaihtamiseen tai koulutus- ja kokemustasoon liittyvä sanktio',
                TRUE, 250, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP);

    END;
$$;

INSERT INTO sanktiotyyppi (nimi, koodi, toimenpidekoodi, poistettu)
VALUES ('Vesiväylän hoidon sanktio', 24, NULL, FALSE);

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio'),
     profiilirivit (laji_koodi, sanktiotyyppi_koodi, soveltuvuuskonteksti, jarjestys) AS (VALUES ('muistutus', 24,
                                                                                                  'urakka', 1),
                                                                                                 ('sopimuksen_vastainen_toiminta',
                                                                                                  24, 'urakka', 2),
                                                                                                 ('kilpailuttamisvelvoitteen_laiminlyonti',
                                                                                                  24, 'urakka', 3),
                                                                                                 ('ymparistoasioiden_laiminlyonnit',
                                                                                                  24, 'urakka', 4),
                                                                                                 ('pistokokeessa_havaittu_laadunalitus',
                                                                                                  24, 'urakka', 5),
                                                                                                 ('raportin_tosiasioita_vastaamattomat_tiedot',
                                                                                                  24, 'urakka', 6),
                                                                                                 ('koontiraportin_toimittamisen_viivastyminen',
                                                                                                  24, 'urakka', 7),
                                                                                                 ('tyoturvallisuus_sanktio_6',
                                                                                                  24, 'urakka', 8),
                                                                                                 ('tyoturvallisuus_sanktio_7',
                                                                                                  24, 'urakka', 9),
                                                                                                 ('liikenteenhoitoon_liittyva_vakava_puute',
                                                                                                  24, 'urakka', 10),
                                                                                                 ('laatuaineistojen_puutteet',
                                                                                                  24, 'urakka', 11),
                                                                                                 ('toimenpiteiden_kirjausten_puutteet',
                                                                                                  24, 'urakka', 12),
                                                                                                 ('kauppamerenkulun_turvalaitteen_vasteajan_ylitys',
                                                                                                  24, 'urakka', 13),
                                                                                                 ('muun_vaylan_turvalaitteen_vasteajan_ylitys',
                                                                                                  24, 'urakka', 14),
                                                                                                 ('vuositarkastuksen_viivastyminen',
                                                                                                  24, 'urakka', 15),
                                                                                                 ('laskutuksen_virheellisyys',
                                                                                                  24, 'urakka', 16),
                                                                                                 ('vastuuhenkilon_vaihto_tai_patevyys',
                                                                                                  24, 'urakka', 17))
INSERT
INTO sanktio_profiili_rivi
(sanktio_profiili_id, sanktio_laji_id, sanktiotyyppi_id,
 soveltuvuuskonteksti, jarjestys, aktiivinen, lisametatiedot,
 luoja, luotu, muokkaaja, muokattu)
SELECT sp.id,
       sl.id,
       st.id,
       pr.soveltuvuuskonteksti,
       pr.jarjestys,
       TRUE,
       NULL,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
FROM profiilirivit pr
         JOIN sanktio_profiili sp
              ON sp.nimi = 'vhu26'
         JOIN sanktio_laji sl
              ON sl.koodi = pr.laji_koodi
         JOIN sanktiotyyppi st
              ON st.koodi = pr.sanktiotyyppi_koodi
         CROSS JOIN integraatio;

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
                TRUE, 8, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP);

        INSERT INTO bonus_laji
        (koodi, nimi, kuvaus, kirjaustapa, aktiivinen, jarjestys, luoja, luotu, muokkaaja, muokattu)
        VALUES ('korjausaikabonus',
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
