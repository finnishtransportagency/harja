-- name: hae-hoidon-urakat-kojelautaan
SELECT u.id,
       COALESCE(u.lyhyt_nimi, u.nimi)                           AS nimi,
       u.elinvoimakeskus_id                                     AS evk_id,
       EXTRACT (YEAR FROM u.alkupvm)                            AS urakan_alkuvuosi,
       :hoitokauden_alkuvuosi                                   AS hoitokauden_alkuvuosi,
       urakan_kustannussuunnitelman_tila(u.id::INTEGER,
                                         monesko_hoitokausi(u.alkupvm, u.loppupvm,
                                                            :hoitokauden_alkuvuosi::INTEGER))       AS ks_tila,
       (SELECT p.luvatut_pisteet
        FROM paatos_lupaus p
        WHERE p.urakkaid = u.id
          AND p.hoitokauden_alkuvuosi = :hoitokauden_alkuvuosi
          AND p.poistettu IS FALSE
          AND p.tyyppi IN ('bonus', 'sanktio', 'taytetty'))     AS luvatut_pisteet,
       (SELECT p.toteutuneet_pisteet
        FROM paatos_lupaus p
        WHERE p.urakkaid = u.id
          AND p.hoitokauden_alkuvuosi = :hoitokauden_alkuvuosi
          AND p.poistettu IS FALSE
          AND p.tyyppi IN ('bonus', 'sanktio', 'taytetty'))     AS toteutuneet_pisteet,
       (SELECT count(*) FROM laatupoikkeama lp WHERE lp.urakka = u.id AND lp.paatos IS NULL AND lp.poistettu IS FALSE AND
           lp.aika BETWEEN make_date(:hoitokauden_alkuvuosi::INTEGER, 10, 1) AND
               make_date(:hoitokauden_alkuvuosi::INTEGER + 1, 9, 30) + interval '23 hours 59 minutes 59 seconds') AS avoimet_laatupoikkeamat,
       (SELECT count(*) FROM turvallisuuspoikkeama tp WHERE tp.urakka = u.id AND
           tp.tila IN ('avoin', 'taydennetty') AND
           tp.tapahtunut BETWEEN make_date(:hoitokauden_alkuvuosi::INTEGER, 10, 1) AND
               make_date(:hoitokauden_alkuvuosi::INTEGER + 1, 9, 30) + interval '23 hours 59 minutes 59 seconds') AS avoimet_turvallisuuspoikkeamat,
       (SELECT count(*)
        FROM valitavoite v
        WHERE v.urakka = u.id
          AND v.valtakunnallinen_valitavoite IS NOT NULL
          AND v.poistettu IS FALSE
          AND v.takaraja >= make_date(:hoitokauden_alkuvuosi::INTEGER, 10, 1)
          AND v.takaraja < make_date(:hoitokauden_alkuvuosi::INTEGER + 1, 10, 1)
          AND v.takaraja <= CURRENT_DATE) AS valitavoitteet_eraantyneet,
       (SELECT count(*)
        FROM valitavoite v
        WHERE v.urakka = u.id
          AND v.valtakunnallinen_valitavoite IS NOT NULL
          AND v.poistettu IS FALSE
          AND v.takaraja >= make_date(:hoitokauden_alkuvuosi::INTEGER, 10, 1)
          AND v.takaraja < make_date(:hoitokauden_alkuvuosi::INTEGER + 1, 10, 1)
          AND v.takaraja <= CURRENT_DATE
          AND v.valmis_pvm <= v.takaraja) AS valitavoitteet_toteutuneet,
       (u.alkupvm >= DATE '2023-10-01')                         AS tieturvallisuuspeitto_vaatimus,
       peitto.vaadittu_pituus                                  AS tieturvallisuuspeitto_vaadittu_pituus,
       peitto.tarkka_pituus                                    AS tieturvallisuuspeitto_tarkka_pituus,
       peitto.toleroitu_pituus                                 AS tieturvallisuuspeitto_toleroitu_pituus,
       peitto.tila                                             AS tieturvallisuuspeitto_tila,
       peitto.tyhjia_jaksoja                                  AS tieturvallisuuspeitto_tyhjia_jaksoja,
       peitto.jaksoja                                          AS tieturvallisuuspeitto_jaksoja,
       up.laskutusraja_kaytossa,
       up.muutosten_hallinta,
       up.hoitovuoden_alun_tavoitehinta_kaytossa
  FROM urakka u
       JOIN urakka_parametrit up ON u.id = up.urakkaid
       LEFT JOIN LATERAL (
           SELECT
               SUM(uusin.vaadittu_pituus) AS vaadittu_pituus,
               SUM(uusin.tarkka_pituus) AS tarkka_pituus,
               SUM(uusin.toleroitu_pituus) AS toleroitu_pituus,
               CASE
               WHEN BOOL_OR(uusin.laskennan_tila = 'puutteellinen') THEN 'puutteellinen'
               WHEN BOOL_OR(uusin.laskennan_tila = 'ei-vaadittua-verkkoa') THEN 'ei-vaadittua-verkkoa'
               WHEN BOOL_AND(uusin.laskennan_tila = 'ei-tarkastuksia') THEN 'ei-tarkastuksia'
               ELSE 'valmis'
               END AS tila,
               COUNT(*) FILTER (WHERE uusin.laskennan_tila = 'ei-tarkastuksia')::INTEGER AS tyhjia_jaksoja,
               COUNT(*)::INTEGER AS jaksoja
           FROM (
                    SELECT DISTINCT ON (tp.jakso_alku)
                        tp.vaadittu_pituus,
                        tp.tarkka_pituus,
                        tp.toleroitu_pituus,
                        tp.laskennan_tila
                    FROM tieturvallisuuden_tarkastuspeitto tp
                    WHERE tp.urakka = u.id
                      AND tp.jakso_alku >= make_date(:hoitokauden_alkuvuosi::INTEGER, 10, 1)
                      AND tp.jakso_alku < make_date(:hoitokauden_alkuvuosi::INTEGER + 1, 10, 1)
                    ORDER BY tp.jakso_alku, tp.laskentaversio DESC
                ) uusin
       ) peitto ON peitto.jaksoja > 0
 WHERE
     u.tyyppi = 'teiden-hoito' AND
     u.urakkanro IS NOT NULL AND -- testiurakat pois
     (:hoitokauden_alkuvuosi BETWEEN
         EXTRACT (YEAR FROM u.alkupvm) AND
         EXTRACT (YEAR FROM u.loppupvm) - 1) AND
     (:urakat_annettu IS NOT TRUE OR u.id IN (:urakka_idt)) AND
     (:evkt_annettu IS NOT TRUE OR u.elinvoimakeskus_id IN (:evk_idt))
 ORDER BY COALESCE(u.lyhyt_nimi, u.nimi);


-- name: hae-paallystysurakat-kojelautaan
SELECT u.id,
       u.nimi,
       u.elinvoimakeskus_id AS evk_id,
       :vuosi AS hoitokauden_alkuvuosi, -- Käytetään UIn vuoksi tässä samaa termiä kuin hoidossa vaikka kyseessä on vuosi
       COUNT(*) FILTER (WHERE y.id IS NOT NULL) AS yllapitokohteiden_lkm,
       COUNT(*) FILTER (WHERE pot2.tila IN ('valmis', 'lukittu')) AS valmis_hyvaksytty,
       COUNT(*) FILTER (WHERE y.lahetetty IS NOT NULL AND pot2.tila IN ('valmis', 'lukittu')
           AND y.lahetys_onnistunut IS TRUE) AS lahetetty_onnistuneesti,
       COUNT(*) FILTER (WHERE y.lahetetty IS NOT NULL AND pot2.tila IN ('valmis', 'lukittu')
           AND y.lahetysvirhe IS NOT NULL
           AND y.lahetys_onnistunut IS FALSE) AS epaonnistuneet_lahetetyt,
       COUNT(*) FILTER (WHERE pot2.tila IN ('valmis', 'lukittu') AND y.lahetetty IS NULL) AS valmiit_ei_lahetetty,
       COUNT(*) FILTER (WHERE y.id IS NOT NULL AND NOT exists (select id from paallystysilmoitus WHERE paallystyskohde = y.id)) AS aloittamatta,
       (SELECT array_agg(ROW(y.id::TEXT, y.kohdenumero::TEXT, y.tunnus::TEXT, y.nimi::TEXT, REPLACE(REPLACE(y.lahetysvirhe, ',', ';'), '"', '')::TEXT)) FROM yllapitokohde y
        WHERE y.lahetetty IS NOT NULL
          AND y.lahetysvirhe IS NOT NULL
          AND y.lahetys_onnistunut IS FALSE
          AND y.vuodet @> ARRAY[:vuosi]::INTEGER[] AND y.poistettu IS FALSE AND y.urakka = u.id) AS virheelliset_kohteet,
       up.laskutusraja_kaytossa,
       up.muutosten_hallinta,
       up.hoitovuoden_alun_tavoitehinta_kaytossa
FROM urakka u
         LEFT JOIN urakka_parametrit up ON u.id = up.urakkaid
         JOIN organisaatio o ON u.elinvoimakeskus_id = o.id
         JOIN yllapitokohde y ON y.urakka = u.id
         LEFT JOIN paallystysilmoitus pot2 ON y.id = pot2.paallystyskohde AND pot2.poistettu IS NOT TRUE
WHERE
    u.tyyppi = 'paallystys' AND
    u.urakkanro IS NOT NULL AND -- testiurakat pois
  -- oltava vähintään yksi ylläpitokohde jolle tehdään pot-lomake
    y.urakka = u.id AND y.poistettu IS FALSE AND y.vuodet @> ARRAY[:vuosi]::INTEGER[] AND
    (y.yhaid IS NOT NULL OR
     (y.yhaid IS NULL AND EXISTS (SELECT id FROM paikkauskohde where "pot?" = true and "yllapitokohde-id" = y.id))) AND
    (:vuosi BETWEEN
        EXTRACT (YEAR FROM u.alkupvm) AND
        EXTRACT (YEAR FROM u.loppupvm)) AND
    (:urakat_annettu IS NOT TRUE OR u.id IN (:urakka_idt)) AND
    (:evkt_annettu IS NOT TRUE OR u.elinvoimakeskus_id IN (:evk_idt))
GROUP BY u.id, u.nimi, u.elinvoimakeskus_id, hoitokauden_alkuvuosi, up.laskutusraja_kaytossa, up.muutosten_hallinta, up.hoitovuoden_alun_tavoitehinta_kaytossa
ORDER BY u.nimi;
