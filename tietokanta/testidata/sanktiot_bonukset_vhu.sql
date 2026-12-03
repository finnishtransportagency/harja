WITH tiedot AS (
    SELECT u.id AS urakka_id,
           u.alkupvm AS urakka_alkupvm,
           u.tyyppi AS urakkatyyppi,
           tpi.id AS toimenpideinstanssi_id,
           (SELECT id
              FROM kayttaja
             WHERE kayttajanimi = 'Integraatio') AS kayttaja_id
      FROM urakka u
           JOIN toimenpideinstanssi tpi
             ON tpi.urakka = u.id
            AND tpi.nimi = 'Kauppamerenkulun kustannukset TP'
     WHERE u.nimi = 'Rentoselän urakka'
),
uudet_laatupoikkeamat AS (
    INSERT INTO laatupoikkeama
                (lahde, kohde, tekija, kasittelytapa, muu_kasittelytapa,
                 paatos, perustelu, tarkastuspiste, luoja, luotu, aika,
                 kasittelyaika, selvitys_pyydetty, selvitys_annettu, urakka, kuvaus)
    SELECT 'harja-ui'::LAHDE,
           'VHU-sanktion testikohde',
           'tilaaja'::OSAPUOLI,
           'puhelin'::LAATUPOIKKEAMAN_KASITTELYTAPA,
           '',
           'sanktio'::LAATUPOIKKEAMAN_PAATOSTYYPPI,
           'VHU-profiilin pysyvä UI-testidata',
           1,
           kayttaja_id,
           CURRENT_TIMESTAMP,
           data.pvm,
           data.pvm,
           FALSE,
           FALSE,
           urakka_id,
           data.kuvaus
      FROM tiedot
           CROSS JOIN (VALUES
                   (DATE '2024-01-15', 'VHU sopimusrikkomussanktio'),
                   (DATE '2024-02-15', 'VHU kilpailuttamissanktio')
           ) AS data(pvm, kuvaus)
    RETURNING id, urakka, kuvaus
)
INSERT INTO sanktio
            (sakkoryhma, normaalimaara, maara, perintapvm, maarattypvm, indeksi,
             laatupoikkeama, toimenpideinstanssi, tyyppi, suorasanktio,
             sanktio_profiili_rivi, maaritystapa, laskennan_syote, luoja)
SELECT data.laji::SANKTIOLAJI,
       data.maara,
       data.maara,
       data.pvm,
       data.pvm,
       NULL,
       lp.id,
       tiedot.toimenpideinstanssi_id,
       (SELECT id FROM sanktiotyyppi WHERE koodi = 24),
       TRUE,
       spr.id,
       'laskettu',
       JSONB_BUILD_OBJECT(
           'syoteavain', NULL,
           'syote', 1,
           'yksikko', NULL,
           'laskentaversio', 1,
           'laskentatapa', 'portaittainen_kertakohtainen_summa',
           'laskentaparametrit', '{}'::JSONB,
           'summaportaat', data.summaportaat
       ),
       tiedot.kayttaja_id
  FROM tiedot
       JOIN (VALUES
           ('sopimuksen_vastainen_toiminta', 2000, DATE '2024-01-15', 'VHU sopimusrikkomussanktio',
            '[{"sanktionumero":1,"summa-euroina":2000.00},{"sanktionumero":2,"summa-euroina":4000.00},{"sanktionumero":3,"summa-euroina":5000.00}]'::JSONB),
           ('kilpailuttamisvelvoitteen_laiminlyonti', 50000, DATE '2024-02-15', 'VHU kilpailuttamissanktio',
            '[{"sanktionumero":1,"summa-euroina":50000.00},{"sanktionumero":2,"summa-euroina":50000.00},{"sanktionumero":3,"summa-euroina":50000.00}]'::JSONB)
       ) AS data(laji, maara, pvm, kuvaus, summaportaat)
         ON TRUE
       JOIN uudet_laatupoikkeamat lp
         ON lp.urakka = tiedot.urakka_id
        AND lp.kuvaus = data.kuvaus
       JOIN sanktio_profiili sp
         ON sp.urakkatyyppi = tiedot.urakkatyyppi::TEXT
        AND tiedot.urakka_alkupvm >= sp.alkupvm
        AND (sp.loppupvm IS NULL OR tiedot.urakka_alkupvm <= sp.loppupvm)
       JOIN sanktio_profiili_rivi spr
         ON spr.sanktio_profiili_id = sp.id
        AND spr.soveltuvuuskonteksti = 'urakka'
        AND spr.aktiivinen IS TRUE
       JOIN sanktio_laji sl
         ON sl.id = spr.sanktio_laji_id
        AND sl.koodi = data.laji
        AND sl.aktiivinen IS TRUE;

WITH tiedot AS (
    SELECT s.id AS sopimus_id,
           u.id AS urakka_id,
           tpi.id AS toimenpideinstanssi_id,
           (SELECT id
              FROM kayttaja
             WHERE kayttajanimi = 'Integraatio') AS kayttaja_id
      FROM urakka u
           JOIN sopimus s
             ON s.urakka = u.id
            AND s.paasopimus IS NULL
           JOIN toimenpideinstanssi tpi
             ON tpi.urakka = u.id
            AND tpi.nimi = 'Kauppamerenkulun kustannukset TP'
     WHERE u.nimi = 'Rentoselän urakka'
)
INSERT INTO erilliskustannus
            (tyyppi, sopimus, urakka, toimenpideinstanssi, pvm,
             laskutuskuukausi, rahasumma, indeksin_nimi, lisatieto,
             luotu, luoja)
SELECT 'biohajoavan_oljyn_kayttobonus',
       sopimus_id,
       urakka_id,
       toimenpideinstanssi_id,
       DATE '2024-03-15',
       DATE '2024-03-15',
       5000,
       NULL,
       'VHU-profiilin pysyvä bonus-testidata',
       CURRENT_TIMESTAMP,
       kayttaja_id
  FROM tiedot;
