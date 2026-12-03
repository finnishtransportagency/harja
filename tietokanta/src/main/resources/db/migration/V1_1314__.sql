WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio'),
     profiilit (nimi, alkupvm, loppupvm) AS (VALUES ('vhu23', DATE '2023-10-01', DATE '2026-09-30'),
                                                    ('vhu27', DATE '2027-01-01', NULL))
INSERT
INTO sanktio_profiili
(nimi, urakkatyyppi, hoitovuosi_alku, hoitovuosi_loppu,
 alkupvm, loppupvm, aktiivinen,
 luoja, luotu, muokkaaja, muokattu)
SELECT profiilit.nimi,
       'vesivayla-hoito',
       1,
       20,
       profiilit.alkupvm,
       profiilit.loppupvm,
       TRUE,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
FROM profiilit
         CROSS JOIN integraatio;

ALTER TABLE sanktio_profiili_rivi_summamaaritys
    DROP CONSTRAINT sanktio_profiili_rivi_summamaaritys_laskentatapa_check,
    ADD CONSTRAINT sanktio_profiili_rivi_summamaaritys_laskentatapa_check
        CHECK (laskentatapa IS NULL
            OR laskentatapa IN ('tiekm_yksikkohinta',
                                'prosenttiosuus_syotteesta',
                                'prosentti_urakan_vuosittaisesta_tavoitehinnasta',
                                'prosentti_vuosittaisesta_tavoitehinnasta_alkavalta_aikajaksolta',
                                'portaittainen_kertakohtainen_summa',
                                'yksikkohinta_alkavalta_aikajaksolta'));

-- Uusia sanktiolajeja VHU urakoille
DO
$$
    DECLARE
        integraatioid INTEGER;
    BEGIN
        SELECT id INTO integraatioid FROM kayttaja WHERE kayttajanimi = 'Integraatio';

        ALTER TYPE sanktiolaji ADD VALUE 'kirjallinen_muistutus';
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
        ALTER TYPE sanktiolaji ADD VALUE 'nouto_ylittaa_vasteajan';
        ALTER TYPE sanktiolaji ADD VALUE 'laskutuksen_virheellisyys';
        ALTER TYPE sanktiolaji ADD VALUE 'vastuuhenkilon_vaihto_tai_patevyys';

        INSERT INTO sanktio_laji
        (koodi, nimi, aktiivinen, jarjestys, luoja, luotu, muokkaaja, muokattu)
        VALUES ('kirjallinen_muistutus',
                'Kirjallinen muistutus',
                TRUE, 100, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('sopimuksen_vastainen_toiminta',
                'Sopimuksen vastainen toiminta',
                TRUE, 110, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('kilpailuttamisvelvoitteen_laiminlyonti',
                'Kilpailuttamisvelvoitteen laiminlyönti',
                TRUE, 120, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('ymparistoasioiden_laiminlyonnit',
                'Ympäristöasioihin liittyvät laiminlyönnit',
                TRUE, 130, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('pistokokeessa_havaittu_laadunalitus',
                'Tilaajan pistokokeessa havaittu laadunalitus, jota urakoitsija ei ole osoittanut ennen koetta',
                TRUE, 140, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('raportin_tosiasioita_vastaamattomat_tiedot',
                'Raporteissa tosiasioita vastaamattomat tiedot',
                TRUE, 150, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('koontiraportin_toimittamisen_viivastyminen',
                'Koontiraportin (14 vrk:n aikana tehdyistä töistä) toimittamisen viivästyminen',
                TRUE, 160, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('tyoturvallisuus_sanktio_6',
                'Työturvallisuuteen liittyvät vakavat puutteet, laiminlyönnit tai riskinotot (Sanktio 6)',
                TRUE, 170, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('tyoturvallisuus_sanktio_7',
                'Työturvallisuuteen liittyvät muut puutteet, laiminlyönnit tai riskinotot (Sanktio 7)',
                TRUE, 180, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('liikenteenhoitoon_liittyva_vakava_puute',
                'Liikenteenhoitoon, liikennejärjestelyihin tai niistä tiedottamiseen liittyvä vakava puute tai laiminlyönti',
                TRUE, 190, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('laatuaineistojen_puutteet',
                'Laatuaineistojen puutteet: tilaaja joutuu tarkastamaan yli kaksi kertaa',
                TRUE, 200, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('toimenpiteiden_kirjausten_puutteet',
                'Toimenpiteiden ja komponenttien kirjauksissa on puutteita ja virheellisyyksiä, joista on tilaajan puolelta jouduttu huomauttamaan enemmän kuin kerran',
                TRUE, 210, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('kauppamerenkulun_turvalaitteen_vasteajan_ylitys',
                'Kauppamerenkulun turvalaitevian vasteajan ylitys',
                TRUE, 220, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('muun_vaylan_turvalaitteen_vasteajan_ylitys',
                'Muun väylän turvalaitevian vasteajan ylitys',
                TRUE, 230, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('vuositarkastuksen_viivastyminen',
                'Vuositarkastusten viivästyminen',
                TRUE, 240, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('nouto_ylittaa_vasteajan',
                'Irronneen viitan nouto ylittää vasteajan',
                TRUE, 250, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('laskutuksen_virheellisyys',
                'Laskutuksen virheellisyys, jonka takia laskua ei ole voitu hyväksyä',
                TRUE, 260, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP),
               ('vastuuhenkilon_vaihto_tai_patevyys',
                'Vastuuhenkilöön vaihtamiseen tai koulutus- ja kokemustasoon liittyvä sanktio',
                TRUE, 270, integraatioid, CURRENT_TIMESTAMP, integraatioid, CURRENT_TIMESTAMP);

    END;
$$;

INSERT INTO sanktiotyyppi (nimi, koodi, toimenpidekoodi, poistettu)
VALUES ('Vesiväylän hoidon sanktio', 24, NULL, FALSE);

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio'),
     profiilirivit (laji_koodi, sanktiotyyppi_koodi, soveltuvuuskonteksti, jarjestys) AS (VALUES ('kirjallinen_muistutus', 24,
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
                                                                                                 ('nouto_ylittaa_vasteajan',
                                                                                                  24, 'urakka', 16),
                                                                                                 ('laskutuksen_virheellisyys',
                                                                                                  24, 'urakka', 17),
                                                                                                 ('vastuuhenkilon_vaihto_tai_patevyys',
                                                                                                  24, 'urakka', 18))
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
              ON sp.nimi IN ('vhu23', 'vhu27')
                  AND (pr.laji_koodi <> 'nouto_ylittaa_vasteajan' OR sp.nimi = 'vhu27')
         JOIN sanktio_laji sl
              ON sl.koodi = pr.laji_koodi
         JOIN sanktiotyyppi st
              ON st.koodi = pr.sanktiotyyppi_koodi
         CROSS JOIN integraatio;

UPDATE sanktio_profiili_rivi spr
   SET laskenta_aika_akseli = 'urakka',
       muokkaaja = integraatio.id,
       muokattu = CURRENT_TIMESTAMP
  FROM sanktio_profiili sp,
       sanktio_laji sl,
       (SELECT id
          FROM kayttaja
         WHERE kayttajanimi = 'Integraatio') integraatio
 WHERE spr.sanktio_profiili_id = sp.id
   AND spr.sanktio_laji_id = sl.id
   AND sp.nimi IN ('vhu23', 'vhu27')
   AND sl.koodi = 'sopimuksen_vastainen_toiminta';

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio'),
     summamaaritykset AS (
         INSERT
         INTO sanktio_profiili_rivi_summamaaritys
         (sanktio_profiili_rivi_id, maaritystapa, summa_euroina, ohjeteksti,
          jarjestys, laskentatapa, laskentaparametrit, laskentaversio,
          luoja, luotu, muokkaaja, muokattu)
         SELECT spr.id,
                'laskettu',
                NULL,
                'Samaan kategoriaan kohdistuvat laiminlyönnit: 1. kerta 2 000 €, 2. kerta 4 000 €, seuraavat kerrat 5 000 €.',
                1,
                'portaittainen_kertakohtainen_summa',
                '{}'::JSONB,
                1,
                integraatio.id,
                CURRENT_TIMESTAMP,
                integraatio.id,
                CURRENT_TIMESTAMP
         FROM sanktio_profiili_rivi spr
                  JOIN sanktio_profiili sp
                       ON sp.id = spr.sanktio_profiili_id
                  JOIN sanktio_laji sl
                       ON sl.id = spr.sanktio_laji_id
                  CROSS JOIN integraatio
         WHERE sp.nimi IN ('vhu23', 'vhu27')
           AND sl.koodi = 'sopimuksen_vastainen_toiminta'
         RETURNING id),
     portaat (sanktionumero, summa_euroina) AS (
         VALUES (1, 2000.00),
                (2, 4000.00),
                (3, 5000.00)
     )
INSERT
INTO sanktio_profiili_rivi_summaporras
(sanktio_profiili_rivi_summamaaritys_id, sanktionumero, summa_euroina,
 luoja, luotu, muokkaaja, muokattu)
SELECT sm.id,
       p.sanktionumero,
       p.summa_euroina,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
  FROM summamaaritykset sm
           CROSS JOIN portaat p
           CROSS JOIN integraatio;

UPDATE sanktio_profiili_rivi spr
   SET laskenta_aika_akseli = 'urakka',
       muokkaaja = integraatio.id,
       muokattu = CURRENT_TIMESTAMP
  FROM sanktio_profiili sp,
       sanktio_laji sl,
       (SELECT id
          FROM kayttaja
         WHERE kayttajanimi = 'Integraatio') integraatio
 WHERE spr.sanktio_profiili_id = sp.id
   AND spr.sanktio_laji_id = sl.id
   AND sp.nimi IN ('vhu23', 'vhu27')
   AND sl.koodi = 'ymparistoasioiden_laiminlyonnit';

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio'),
     summamaaritykset AS (
         INSERT
         INTO sanktio_profiili_rivi_summamaaritys
         (sanktio_profiili_rivi_id, maaritystapa, summa_euroina, ohjeteksti,
          jarjestys, laskentatapa, laskentaparametrit, laskentaversio,
          luoja, luotu, muokkaaja, muokattu)
         SELECT spr.id,
                'laskettu',
                NULL,
                'Samaan kategoriaan kohdistuvat laiminlyönnit: 1. kerta 200 €, 2. kerta 500 €, seuraavat kerrat 500 €.',
                1,
                'portaittainen_kertakohtainen_summa',
                '{}'::JSONB,
                1,
                integraatio.id,
                CURRENT_TIMESTAMP,
                integraatio.id,
                CURRENT_TIMESTAMP
         FROM sanktio_profiili_rivi spr
                  JOIN sanktio_profiili sp
                       ON sp.id = spr.sanktio_profiili_id
                  JOIN sanktio_laji sl
                       ON sl.id = spr.sanktio_laji_id
                  CROSS JOIN integraatio
         WHERE sp.nimi IN ('vhu23', 'vhu27')
           AND sl.koodi = 'ymparistoasioiden_laiminlyonnit'
         RETURNING id),
     portaat (sanktionumero, summa_euroina) AS (
         VALUES (1, 200.00),
                (2, 500.00),
                (3, 500.00)
     )
INSERT
INTO sanktio_profiili_rivi_summaporras
(sanktio_profiili_rivi_summamaaritys_id, sanktionumero, summa_euroina,
 luoja, luotu, muokkaaja, muokattu)
SELECT sm.id,
       p.sanktionumero,
       p.summa_euroina,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
  FROM summamaaritykset sm
           CROSS JOIN portaat p
           CROSS JOIN integraatio;

UPDATE sanktio_profiili_rivi spr
   SET laskenta_aika_akseli = 'urakka',
       muokkaaja = integraatio.id,
       muokattu = CURRENT_TIMESTAMP
  FROM sanktio_profiili sp,
       sanktio_laji sl,
       (SELECT id
          FROM kayttaja
         WHERE kayttajanimi = 'Integraatio') integraatio
 WHERE spr.sanktio_profiili_id = sp.id
   AND spr.sanktio_laji_id = sl.id
   AND sp.nimi IN ('vhu23', 'vhu27')
   AND sl.koodi = 'pistokokeessa_havaittu_laadunalitus';

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio'),
     summamaaritykset AS (
         INSERT
         INTO sanktio_profiili_rivi_summamaaritys
         (sanktio_profiili_rivi_id, maaritystapa, summa_euroina, ohjeteksti,
          jarjestys, laskentatapa, laskentaparametrit, laskentaversio,
          luoja, luotu, muokkaaja, muokattu)
         SELECT spr.id,
                'laskettu',
                NULL,
                'Samaan kategoriaan kohdistuvat laiminlyönnit: 1. kerta 200 €, 2. kerta 500 €, seuraavat kerrat 500 €.',
                1,
                'portaittainen_kertakohtainen_summa',
                '{}'::JSONB,
                1,
                integraatio.id,
                CURRENT_TIMESTAMP,
                integraatio.id,
                CURRENT_TIMESTAMP
         FROM sanktio_profiili_rivi spr
                  JOIN sanktio_profiili sp
                       ON sp.id = spr.sanktio_profiili_id
                  JOIN sanktio_laji sl
                       ON sl.id = spr.sanktio_laji_id
                  CROSS JOIN integraatio
         WHERE sp.nimi IN ('vhu23', 'vhu27')
           AND sl.koodi = 'pistokokeessa_havaittu_laadunalitus'
         RETURNING id),
     portaat (sanktionumero, summa_euroina) AS (
         VALUES (1, 200.00),
                (2, 500.00),
                (3, 500.00)
     )
INSERT
INTO sanktio_profiili_rivi_summaporras
(sanktio_profiili_rivi_summamaaritys_id, sanktionumero, summa_euroina,
 luoja, luotu, muokkaaja, muokattu)
SELECT sm.id,
       p.sanktionumero,
       p.summa_euroina,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
  FROM summamaaritykset sm
           CROSS JOIN portaat p
           CROSS JOIN integraatio;

UPDATE sanktio_profiili_rivi spr
   SET laskenta_aika_akseli = 'urakka',
       muokkaaja = integraatio.id,
       muokattu = CURRENT_TIMESTAMP
  FROM sanktio_profiili sp,
       sanktio_laji sl,
       (SELECT id
          FROM kayttaja
         WHERE kayttajanimi = 'Integraatio') integraatio
 WHERE spr.sanktio_profiili_id = sp.id
   AND spr.sanktio_laji_id = sl.id
   AND sp.nimi IN ('vhu23', 'vhu27')
   AND sl.koodi IN ('tyoturvallisuus_sanktio_6',
                    'tyoturvallisuus_sanktio_7',
                    'liikenteenhoitoon_liittyva_vakava_puute',
                    'laatuaineistojen_puutteet',
                    'toimenpiteiden_kirjausten_puutteet',
                    'laskutuksen_virheellisyys');

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio'),
     maaritykset (laji_koodi, ohjeteksti) AS (
         VALUES ('tyoturvallisuus_sanktio_6',
                 'Samaan kategoriaan kohdistuvasta laiminlyönnistä määrättävät sakot: 1. kerta: 500 €, 2. kerta: 1 000 €, seuraavat kerrat: 2 000 €.'),
                ('tyoturvallisuus_sanktio_7',
                 'Samaan kategoriaan kohdistuvasta laiminlyönnistä määrättävät sakot: 1. kerta: 200 €, 2. kerta: 500 €, seuraavat kerrat: 1 000 €.'),
                ('liikenteenhoitoon_liittyva_vakava_puute',
                 'Samaan kategoriaan kohdistuvasta laiminlyönnistä määrättävät sakot: 1. kerta: 200 €, 2. kerta: 300 €, seuraavat kerrat: 500 €.'),
                ('laatuaineistojen_puutteet',
                 'Samaan kategoriaan kohdistuvasta laiminlyönnistä määrättävät sakot: 1. kerta: - €, 2. kerta: - €, seuraavat kerrat: 1 000 €.'),
                ('toimenpiteiden_kirjausten_puutteet',
                 'Samaan kategoriaan kohdistuvasta laiminlyönnistä määrättävät sakot: 1. kerta: - €, 2. kerta: 200 €, seuraavat kerrat: 500 €.'),
                ('laskutuksen_virheellisyys',
                 'Samaan kategoriaan kohdistuvasta laiminlyönnistä määrättävät sakot: 1. kerta: - €, 2. kerta: 200 €, seuraavat kerrat: 500 €.'))
INSERT
INTO sanktio_profiili_rivi_summamaaritys
(sanktio_profiili_rivi_id, maaritystapa, summa_euroina, ohjeteksti,
 jarjestys, laskentatapa, laskentaparametrit, laskentaversio,
 luoja, luotu, muokkaaja, muokattu)
SELECT spr.id,
       'laskettu',
       NULL,
       m.ohjeteksti,
       1,
       'portaittainen_kertakohtainen_summa',
       '{}'::JSONB,
       1,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
  FROM sanktio_profiili_rivi spr
           JOIN sanktio_profiili sp
                ON sp.id = spr.sanktio_profiili_id
           JOIN sanktio_laji sl
                ON sl.id = spr.sanktio_laji_id
           JOIN maaritykset m
                ON m.laji_koodi = sl.koodi
           CROSS JOIN integraatio
 WHERE sp.nimi IN ('vhu23', 'vhu27');

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio'),
     portaat (laji_koodi, sanktionumero, summa_euroina) AS (
         VALUES ('tyoturvallisuus_sanktio_6', 1, 500.00),
                ('tyoturvallisuus_sanktio_6', 2, 1000.00),
                ('tyoturvallisuus_sanktio_6', 3, 2000.00),
                ('tyoturvallisuus_sanktio_7', 1, 200.00),
                ('tyoturvallisuus_sanktio_7', 2, 500.00),
                ('tyoturvallisuus_sanktio_7', 3, 1000.00),
                ('liikenteenhoitoon_liittyva_vakava_puute', 1, 200.00),
                ('liikenteenhoitoon_liittyva_vakava_puute', 2, 300.00),
                ('liikenteenhoitoon_liittyva_vakava_puute', 3, 500.00),
                ('laatuaineistojen_puutteet', 1, 0.00),
                ('laatuaineistojen_puutteet', 2, 0.00),
                ('laatuaineistojen_puutteet', 3, 1000.00),
                ('toimenpiteiden_kirjausten_puutteet', 1, 0.00),
                ('toimenpiteiden_kirjausten_puutteet', 2, 200.00),
                ('toimenpiteiden_kirjausten_puutteet', 3, 500.00),
                ('laskutuksen_virheellisyys', 1, 0.00),
                ('laskutuksen_virheellisyys', 2, 200.00),
                ('laskutuksen_virheellisyys', 3, 500.00)
     )
INSERT
INTO sanktio_profiili_rivi_summaporras
(sanktio_profiili_rivi_summamaaritys_id, sanktionumero, summa_euroina,
 luoja, luotu, muokkaaja, muokattu)
SELECT sm.id,
       p.sanktionumero,
       p.summa_euroina,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
  FROM sanktio_profiili_rivi_summamaaritys sm
           JOIN sanktio_profiili_rivi spr
                ON spr.id = sm.sanktio_profiili_rivi_id
           JOIN sanktio_profiili sp
                ON sp.id = spr.sanktio_profiili_id
           JOIN sanktio_laji sl
                ON sl.id = spr.sanktio_laji_id
           JOIN portaat p
                ON p.laji_koodi = sl.koodi
           CROSS JOIN integraatio
 WHERE sp.nimi IN ('vhu23', 'vhu27')
   AND sm.maaritystapa = 'laskettu'
   AND sm.laskentatapa = 'portaittainen_kertakohtainen_summa';

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio')
INSERT
INTO sanktio_profiili_rivi_summamaaritys
(sanktio_profiili_rivi_id, maaritystapa, summa_euroina, ohjeteksti,
 jarjestys, laskentatapa, laskentaparametrit, laskentaversio,
 luoja, luotu, muokkaaja, muokattu)
SELECT spr.id,
       'laskettu',
       NULL,
       '0,2 % vuosittaisesta tarjouksen mukaisesta tavoitehinnasta kultakin alkavalta vuorokaudelta.',
       1,
       'prosentti_vuosittaisesta_tavoitehinnasta_alkavalta_aikajaksolta',
       '{"syoteavain": "viive_vuorokausina", "yksikko": "vrk", "desimaalit": 0, "prosentti": 0.2, "jakson_pituus": 1}'::JSONB,
       1,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
  FROM sanktio_profiili_rivi spr
           JOIN sanktio_profiili sp
                ON sp.id = spr.sanktio_profiili_id
           JOIN sanktio_laji sl
                ON sl.id = spr.sanktio_laji_id
           CROSS JOIN integraatio
 WHERE sp.nimi IN ('vhu23', 'vhu27')
   AND sl.koodi = 'vuositarkastuksen_viivastyminen';

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio')
INSERT
INTO sanktio_profiili_rivi_summamaaritys
(sanktio_profiili_rivi_id, maaritystapa, summa_euroina, ohjeteksti,
 jarjestys, laskentatapa, laskentaparametrit, laskentaversio,
 luoja, luotu, muokkaaja, muokattu)
SELECT spr.id,
       'laskettu',
       NULL,
       '2 % urakan vuosittaisesta tarjouksen mukaisesta tavoitehinnasta, enintään 5 000 €.',
       1,
       'prosentti_urakan_vuosittaisesta_tavoitehinnasta',
       '{"prosentti": 2, "maksimi": 5000}'::JSONB,
       1,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
  FROM sanktio_profiili_rivi spr
           JOIN sanktio_profiili sp
                ON sp.id = spr.sanktio_profiili_id
           JOIN sanktio_laji sl
                ON sl.id = spr.sanktio_laji_id
           CROSS JOIN integraatio
 WHERE sp.nimi IN ('vhu23', 'vhu27')
   AND sl.koodi = 'raportin_tosiasioita_vastaamattomat_tiedot';

UPDATE sanktio_profiili_rivi spr
   SET laskenta_aika_akseli = 'urakka',
       muokkaaja = integraatio.id,
       muokattu = CURRENT_TIMESTAMP
  FROM sanktio_profiili sp,
       sanktio_laji sl,
       (SELECT id
          FROM kayttaja
         WHERE kayttajanimi = 'Integraatio') integraatio
 WHERE spr.sanktio_profiili_id = sp.id
   AND spr.sanktio_laji_id = sl.id
   AND sp.nimi IN ('vhu23', 'vhu27')
   AND sl.koodi = 'koontiraportin_toimittamisen_viivastyminen';

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio'),
     summamaaritykset AS (
         INSERT
         INTO sanktio_profiili_rivi_summamaaritys
         (sanktio_profiili_rivi_id, maaritystapa, summa_euroina, ohjeteksti,
          jarjestys, laskentatapa, laskentaparametrit, laskentaversio,
          luoja, luotu, muokkaaja, muokattu)
         SELECT spr.id,
                'laskettu',
                NULL,
                'Samaan kategoriaan kohdistuvasta laiminlyönnistä määrättävät sakot: 1. kerta: - €, 2. kerta: 200 €, seuraavat kerrat: 200 €.',
                1,
                'portaittainen_kertakohtainen_summa',
                '{}'::JSONB,
                1,
                integraatio.id,
                CURRENT_TIMESTAMP,
                integraatio.id,
                CURRENT_TIMESTAMP
         FROM sanktio_profiili_rivi spr
                  JOIN sanktio_profiili sp
                       ON sp.id = spr.sanktio_profiili_id
                  JOIN sanktio_laji sl
                       ON sl.id = spr.sanktio_laji_id
                  CROSS JOIN integraatio
         WHERE sp.nimi IN ('vhu23', 'vhu27')
           AND sl.koodi = 'koontiraportin_toimittamisen_viivastyminen'
         RETURNING id),
     portaat (sanktionumero, summa_euroina) AS (
         VALUES (1, 0.00),
                (2, 200.00),
                (3, 200.00)
     )
INSERT
INTO sanktio_profiili_rivi_summaporras
(sanktio_profiili_rivi_summamaaritys_id, sanktionumero, summa_euroina,
 luoja, luotu, muokkaaja, muokattu)
SELECT sm.id,
       p.sanktionumero,
       p.summa_euroina,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
  FROM summamaaritykset sm
           CROSS JOIN portaat p
           CROSS JOIN integraatio;

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio')
INSERT
INTO sanktio_profiili_rivi_summamaaritys
(sanktio_profiili_rivi_id, maaritystapa, summa_euroina, ohjeteksti,
 jarjestys, laskentatapa, laskentaparametrit, laskentaversio,
 luoja, luotu, muokkaaja, muokattu)
SELECT spr.id,
       'laskettu',
       NULL,
       '€/viitta/alkava vko: 100 €.',
       1,
       'yksikkohinta_alkavalta_aikajaksolta',
       '{"syoteavain": "viive_vuorokausina", "yksikko": "vrk", "desimaalit": 0, "yksikkohinta": 100, "jakson_pituus": 7}'::JSONB,
       1,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
  FROM sanktio_profiili_rivi spr
           JOIN sanktio_profiili sp
                ON sp.id = spr.sanktio_profiili_id
           JOIN sanktio_laji sl
                ON sl.id = spr.sanktio_laji_id
           CROSS JOIN integraatio
 WHERE sp.nimi = 'vhu27'
   AND sl.koodi = 'nouto_ylittaa_vasteajan';

UPDATE sanktio_profiili_rivi spr
   SET laskenta_aika_akseli = 'urakka',
       muokkaaja = integraatio.id,
       muokattu = CURRENT_TIMESTAMP
  FROM sanktio_profiili sp,
       sanktio_laji sl,
       (SELECT id
          FROM kayttaja
         WHERE kayttajanimi = 'Integraatio') integraatio
 WHERE spr.sanktio_profiili_id = sp.id
   AND spr.sanktio_laji_id = sl.id
   AND sp.nimi IN ('vhu23', 'vhu27')
   AND sl.koodi = 'kilpailuttamisvelvoitteen_laiminlyonti';

WITH integraatio AS (SELECT id
                     FROM kayttaja
                     WHERE kayttajanimi = 'Integraatio'),
     summamaaritykset AS (
         INSERT
         INTO sanktio_profiili_rivi_summamaaritys
         (sanktio_profiili_rivi_id, maaritystapa, summa_euroina, ohjeteksti,
          jarjestys, laskentatapa, laskentaparametrit, laskentaversio,
          luoja, luotu, muokkaaja, muokattu)
         SELECT spr.id,
                'laskettu',
                NULL,
                'Samaan kategoriaan kohdistuvasta laiminlyönnistä määrätään sakko 50 000 € jokaisella kerralla.',
                1,
                'portaittainen_kertakohtainen_summa',
                '{}'::JSONB,
                1,
                integraatio.id,
                CURRENT_TIMESTAMP,
                integraatio.id,
                CURRENT_TIMESTAMP
         FROM sanktio_profiili_rivi spr
                  JOIN sanktio_profiili sp
                       ON sp.id = spr.sanktio_profiili_id
                  JOIN sanktio_laji sl
                       ON sl.id = spr.sanktio_laji_id
                  CROSS JOIN integraatio
         WHERE sp.nimi IN ('vhu23', 'vhu27')
           AND sl.koodi = 'kilpailuttamisvelvoitteen_laiminlyonti'
         RETURNING id),
     portaat (sanktionumero, summa_euroina) AS (
         VALUES (1, 50000.00),
                (2, 50000.00),
                (3, 50000.00)
     )
INSERT
INTO sanktio_profiili_rivi_summaporras
(sanktio_profiili_rivi_summamaaritys_id, sanktionumero, summa_euroina,
 luoja, luotu, muokkaaja, muokattu)
SELECT sm.id,
       p.sanktionumero,
       p.summa_euroina,
       integraatio.id,
       CURRENT_TIMESTAMP,
       integraatio.id,
       CURRENT_TIMESTAMP
  FROM summamaaritykset sm
           CROSS JOIN portaat p
           CROSS JOIN integraatio;
