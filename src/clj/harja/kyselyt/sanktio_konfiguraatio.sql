-- name: hae-urakan-sanktio-profiilit
-- row-fn: muunna-sanktio-profiili
SELECT sp.id,
       sp.nimi,
       sp.urakkatyyppi,
       sp.hoitovuosi_alku,
       sp.hoitovuosi_loppu
  FROM sanktio_profiili sp
       JOIN urakka u
         ON u.id = :urakka_id
 WHERE sp.urakkatyyppi = u.tyyppi::TEXT
   AND sp.aktiivinen IS TRUE
   AND u.alkupvm >= sp.alkupvm
   AND (sp.loppupvm IS NULL OR u.alkupvm <= sp.loppupvm)
   AND :hoitovuosi BETWEEN sp.hoitovuosi_alku AND sp.hoitovuosi_loppu
 ORDER BY sp.alkupvm DESC,
          sp.id DESC;

-- name: hae-sanktio-profiilit-admin
-- row-fn: muunna-sanktio-profiili-admin-listarivi
SELECT sp.id,
       sp.nimi,
       sp.urakkatyyppi,
       sp.hoitovuosi_alku,
       sp.hoitovuosi_loppu,
       sp.alkupvm,
       sp.loppupvm,
       sp.aktiivinen,
       COUNT(DISTINCT spr.id)                                        AS rivimaara,
       COUNT(DISTINCT sl.id)                                         AS lajimaara,
       COALESCE(ARRAY_AGG(DISTINCT spr.soveltuvuuskonteksti)
                  FILTER (WHERE spr.soveltuvuuskonteksti IS NOT NULL),
                ARRAY[]::TEXT[])                                     AS soveltuvuuskontekstit
  FROM sanktio_profiili sp
       LEFT JOIN sanktio_profiili_rivi spr
         ON spr.sanktio_profiili_id = sp.id
        AND spr.aktiivinen IS TRUE
       LEFT JOIN sanktio_laji sl
         ON sl.id = spr.sanktio_laji_id
        AND sl.aktiivinen IS TRUE
 GROUP BY sp.id,
          sp.nimi,
          sp.urakkatyyppi,
          sp.hoitovuosi_alku,
          sp.hoitovuosi_loppu,
          sp.alkupvm,
          sp.loppupvm,
          sp.aktiivinen
 ORDER BY sp.aktiivinen DESC,
          sp.urakkatyyppi,
          sp.nimi;

-- name: hae-sanktio-profiili-admin
-- row-fn: muunna-sanktio-profiili-admin-listarivi
SELECT sp.id,
       sp.nimi,
       sp.urakkatyyppi,
       sp.hoitovuosi_alku,
       sp.hoitovuosi_loppu,
       sp.alkupvm,
       sp.loppupvm,
       sp.aktiivinen,
       COUNT(DISTINCT spr.id)                                        AS rivimaara,
       COUNT(DISTINCT sl.id)                                         AS lajimaara,
       COALESCE(ARRAY_AGG(DISTINCT spr.soveltuvuuskonteksti)
                  FILTER (WHERE spr.soveltuvuuskonteksti IS NOT NULL),
                ARRAY[]::TEXT[])                                     AS soveltuvuuskontekstit
  FROM sanktio_profiili sp
       LEFT JOIN sanktio_profiili_rivi spr
         ON spr.sanktio_profiili_id = sp.id
        AND spr.aktiivinen IS TRUE
       LEFT JOIN sanktio_laji sl
         ON sl.id = spr.sanktio_laji_id
        AND sl.aktiivinen IS TRUE
 WHERE sp.id = :sanktio_profiili_id
 GROUP BY sp.id,
          sp.nimi,
          sp.urakkatyyppi,
          sp.hoitovuosi_alku,
          sp.hoitovuosi_loppu,
          sp.alkupvm,
          sp.loppupvm,
          sp.aktiivinen;

-- name: hae-sanktio-profiilin-rivit
-- row-fn: muunna-sanktio-konfiguraatiorivi
SELECT sp.id                    AS profiili_id,
       sp.nimi                  AS profiili_nimi,
       sp.urakkatyyppi          AS profiili_urakkatyyppi,
       sp.hoitovuosi_alku       AS profiili_hoitovuosi_alku,
       sp.hoitovuosi_loppu      AS profiili_hoitovuosi_loppu,
       spr.soveltuvuuskonteksti AS soveltuvuuskonteksti,
       sl.id                    AS laji_id,
       sl.koodi                 AS laji_koodi,
       sl.nimi                  AS laji_nimi,
       splet.nimi               AS laji_esitystiedot_nimi,
       splet.kuvaus             AS laji_esitystiedot_kuvaus,
       sl.jarjestys             AS laji_jarjestys,
       spr.id                   AS profiilirivi_id,
       spr.jarjestys            AS profiilirivi_jarjestys,
       spr.voi_puolittaa_omailmoituksella AS profiilirivi_voi_puolittaa_omailmoituksella,
       spr.kirjausten_maksimimaara_hoitovuodessa AS profiilirivi_kirjausten_maksimimaara_hoitovuodessa,
       spr.kirjausten_maksimimaara_hoitovuodessa_virhe AS profiilirivi_kirjausten_maksimimaara_hoitovuodessa_virhe,
       spr.laskenta_aika_akseli AS profiilirivi_laskenta_aika_akseli,
       COALESCE((SELECT JSONB_AGG(JSONB_BUILD_OBJECT('maaritystapa', sprsm.maaritystapa,
                                                     'summa_euroina', sprsm.summa_euroina,
                                                     'ohjeteksti', sprsm.ohjeteksti,
                                                     'laskentatapa', sprsm.laskentatapa,
                                                     'laskentaversio', sprsm.laskentaversio,
                                                     'laskentaparametrit', sprsm.laskentaparametrit,
                                                     'summaportaat', COALESCE(
                                                       (SELECT JSONB_AGG(JSONB_BUILD_OBJECT(
                                                           'sanktionumero', sporr.sanktionumero,
                                                           'summa_euroina', sporr.summa_euroina
                                                       ) ORDER BY sporr.sanktionumero)
                                                          FROM sanktio_profiili_rivi_summaporras sporr
                                                         WHERE sporr.sanktio_profiili_rivi_summamaaritys_id = sprsm.id),
                                                       '[]'::JSONB),
                                                     'jarjestys', sprsm.jarjestys)
                                 ORDER BY sprsm.jarjestys)
                   FROM sanktio_profiili_rivi_summamaaritys sprsm
                  WHERE sprsm.sanktio_profiili_rivi_id = spr.id),
                '[]'::JSONB) AS profiilirivi_summamaaritykset,
       COALESCE((SELECT ARRAY_AGG(sprsm.summa_euroina ORDER BY sprsm.jarjestys)
                   FROM sanktio_profiili_rivi_summamaaritys sprsm
                  WHERE sprsm.sanktio_profiili_rivi_id = spr.id
                    AND sprsm.maaritystapa = 'automaattinen'
                    AND sprsm.summa_euroina IS NOT NULL),
                ARRAY[]::NUMERIC[]) AS profiilirivi_lukitut_summat,
       st.id                    AS sanktiotyyppi_id,
       st.koodi                 AS sanktiotyyppi_koodi,
       st.nimi                  AS sanktiotyyppi_nimi,
       st.toimenpidekoodi       AS sanktiotyyppi_toimenpidekoodi
  FROM sanktio_profiili sp
       JOIN sanktio_profiili_rivi spr
         ON spr.sanktio_profiili_id = sp.id
        AND spr.aktiivinen IS TRUE
       JOIN sanktio_laji sl
         ON sl.id = spr.sanktio_laji_id
        AND sl.aktiivinen IS TRUE
       LEFT JOIN sanktio_profiili_laji_esitystiedot splet
         ON splet.sanktio_profiili_id = sp.id
        AND splet.sanktio_laji_id = sl.id
       JOIN sanktiotyyppi st
         ON st.id = spr.sanktiotyyppi_id
 WHERE sp.id = :sanktio_profiili_id
   AND spr.soveltuvuuskonteksti = :soveltuvuuskonteksti
 ORDER BY sl.jarjestys,
          spr.jarjestys,
          st.koodi;

-- name: hae-sanktio-profiilin-rivit-admin
-- row-fn: muunna-sanktio-konfiguraatiorivi
SELECT sp.id                    AS profiili_id,
       sp.nimi                  AS profiili_nimi,
       sp.urakkatyyppi          AS profiili_urakkatyyppi,
       sp.hoitovuosi_alku       AS profiili_hoitovuosi_alku,
       sp.hoitovuosi_loppu      AS profiili_hoitovuosi_loppu,
       sp.alkupvm               AS profiili_alkupvm,
       sp.loppupvm              AS profiili_loppupvm,
       sp.aktiivinen            AS profiili_aktiivinen,
       spr.soveltuvuuskonteksti AS soveltuvuuskonteksti,
       sl.id                    AS laji_id,
       sl.koodi                 AS laji_koodi,
       sl.nimi                  AS laji_nimi,
       splet.nimi               AS laji_esitystiedot_nimi,
       splet.kuvaus             AS laji_esitystiedot_kuvaus,
       sl.jarjestys             AS laji_jarjestys,
       spr.id                   AS profiilirivi_id,
       spr.jarjestys            AS profiilirivi_jarjestys,
       spr.voi_puolittaa_omailmoituksella AS profiilirivi_voi_puolittaa_omailmoituksella,
       spr.kirjausten_maksimimaara_hoitovuodessa AS profiilirivi_kirjausten_maksimimaara_hoitovuodessa,
       spr.kirjausten_maksimimaara_hoitovuodessa_virhe AS profiilirivi_kirjausten_maksimimaara_hoitovuodessa_virhe,
       spr.laskenta_aika_akseli AS profiilirivi_laskenta_aika_akseli,
       COALESCE((SELECT JSONB_AGG(JSONB_BUILD_OBJECT('maaritystapa', sprsm.maaritystapa,
                                                     'summa_euroina', sprsm.summa_euroina,
                                                     'ohjeteksti', sprsm.ohjeteksti,
                                                     'laskentatapa', sprsm.laskentatapa,
                                                     'laskentaversio', sprsm.laskentaversio,
                                                     'laskentaparametrit', sprsm.laskentaparametrit,
                                                     'summaportaat', COALESCE(
                                                       (SELECT JSONB_AGG(JSONB_BUILD_OBJECT(
                                                           'sanktionumero', sporr.sanktionumero,
                                                           'summa_euroina', sporr.summa_euroina
                                                       ) ORDER BY sporr.sanktionumero)
                                                          FROM sanktio_profiili_rivi_summaporras sporr
                                                         WHERE sporr.sanktio_profiili_rivi_summamaaritys_id = sprsm.id),
                                                       '[]'::JSONB),
                                                     'jarjestys', sprsm.jarjestys)
                                 ORDER BY sprsm.jarjestys)
                   FROM sanktio_profiili_rivi_summamaaritys sprsm
                  WHERE sprsm.sanktio_profiili_rivi_id = spr.id),
                '[]'::JSONB) AS profiilirivi_summamaaritykset,
       COALESCE((SELECT ARRAY_AGG(sprsm.summa_euroina ORDER BY sprsm.jarjestys)
                   FROM sanktio_profiili_rivi_summamaaritys sprsm
                  WHERE sprsm.sanktio_profiili_rivi_id = spr.id
                    AND sprsm.maaritystapa = 'automaattinen'
                    AND sprsm.summa_euroina IS NOT NULL),
                ARRAY[]::NUMERIC[]) AS profiilirivi_lukitut_summat,
       st.id                    AS sanktiotyyppi_id,
       st.koodi                 AS sanktiotyyppi_koodi,
       st.nimi                  AS sanktiotyyppi_nimi,
       st.toimenpidekoodi       AS sanktiotyyppi_toimenpidekoodi
  FROM sanktio_profiili sp
       JOIN sanktio_profiili_rivi spr
         ON spr.sanktio_profiili_id = sp.id
        AND spr.aktiivinen IS TRUE
       JOIN sanktio_laji sl
         ON sl.id = spr.sanktio_laji_id
        AND sl.aktiivinen IS TRUE
       LEFT JOIN sanktio_profiili_laji_esitystiedot splet
         ON splet.sanktio_profiili_id = sp.id
        AND splet.sanktio_laji_id = sl.id
       JOIN sanktiotyyppi st
         ON st.id = spr.sanktiotyyppi_id
 WHERE sp.id = :sanktio_profiili_id
 ORDER BY spr.soveltuvuuskonteksti,
          sl.jarjestys,
          spr.jarjestys,
          st.koodi;

-- name: laske-sanktio-kirjaukset-hoitovuodessa
SELECT COUNT(*) AS maara
  FROM sanktio s
       JOIN laatupoikkeama lp ON lp.id = s.laatupoikkeama
 WHERE lp.urakka = :urakka_id
   AND s.sanktio_profiili_rivi = :sanktio_profiili_rivi_id
   AND s.perintapvm BETWEEN :hoitokauden-alkupvm::DATE AND :hoitokauden-loppupvm::DATE
   AND s.poistettu IS NOT TRUE
   AND (:sanktio_id::INTEGER IS NULL OR s.id <> :sanktio_id::INTEGER);

-- name: laske-sanktio-kirjaukset-urakassa
SELECT COUNT(*) AS maara
  FROM sanktio s
       JOIN laatupoikkeama lp ON lp.id = s.laatupoikkeama
 WHERE lp.urakka = :urakka_id
   AND s.sanktio_profiili_rivi = :sanktio_profiili_rivi_id
   AND s.poistettu IS NOT TRUE
   AND (:sanktio_id::INTEGER IS NULL OR s.id <> :sanktio_id::INTEGER);
