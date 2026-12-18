ALTER TABLE yllapitokohde ADD COLUMN hyvaksytty_pituus INTEGER;
ALTER TABLE yllapitokohdeosa ADD COLUMN hyvaksytty_pituus INTEGER,
                             ADD COLUMN muokkaaja INTEGER REFERENCES kayttaja(id);

-- Vastaa tieosoitteen pituuslaskentaa: puutteellisesta osoitteesta ei saada pituutta.
CREATE FUNCTION paallystyskohteen_tieosoitteen_pituus(tienumero INTEGER, alkuosa INTEGER, alkuetaisyys INTEGER,
                                                      loppuosa INTEGER, loppuetaisyys INTEGER)
RETURNS INTEGER LANGUAGE SQL STABLE AS $$
  WITH osoite AS (
    SELECT CASE WHEN (alkuosa, alkuetaisyys) > (loppuosa, loppuetaisyys) THEN loppuosa ELSE alkuosa END AS aosa,
           CASE WHEN (alkuosa, alkuetaisyys) > (loppuosa, loppuetaisyys) THEN loppuetaisyys ELSE alkuetaisyys END AS aet,
           CASE WHEN (alkuosa, alkuetaisyys) > (loppuosa, loppuetaisyys) THEN alkuosa ELSE loppuosa END AS losa,
           CASE WHEN (alkuosa, alkuetaisyys) > (loppuosa, loppuetaisyys) THEN alkuetaisyys ELSE loppuetaisyys END AS let
  ), osat AS (
    SELECT osa, pituus
      FROM tr_osien_pituudet, osoite
     WHERE tie = tienumero
       AND osa BETWEEN aosa AND losa
  )
  SELECT CASE
           WHEN alkuosa IS NULL OR alkuetaisyys IS NULL OR loppuosa IS NULL OR loppuetaisyys IS NULL THEN NULL
           WHEN NOT EXISTS (SELECT 1 FROM osat) THEN CASE WHEN aosa = losa THEN let - aet END
           WHEN NOT EXISTS (SELECT 1 FROM osat WHERE osa = aosa AND pituus >= aet)
             OR NOT EXISTS (SELECT 1 FROM osat WHERE osa = losa AND pituus >= let) THEN NULL
           WHEN aosa = losa THEN let - aet
           ELSE (SELECT SUM(CASE WHEN osa = aosa THEN pituus - aet
                                 WHEN osa = losa THEN let
                                 ELSE pituus END)
                   FROM osat WHERE osa BETWEEN aosa AND losa)::INTEGER
         END
    FROM osoite;
$$;

-- Historiallista tieverkkoa ei ole käytettävissä: vanhat hyväksynnät täydennetään nykyverkolla.
-- Pää- ja alikohteiden täydennyksen on käytettävä samaa tieverkon versiota.
LOCK TABLE tr_osien_pituudet IN SHARE MODE;

UPDATE yllapitokohde kohde
   SET hyvaksytty_pituus = paallystyskohteen_tieosoitteen_pituus(kohde.tr_numero, kohde.tr_alkuosa,
                                                                  kohde.tr_alkuetaisyys, kohde.tr_loppuosa,
                                                                  kohde.tr_loppuetaisyys),
       muokkaaja = (SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'),
       muokattu = CURRENT_TIMESTAMP
 WHERE EXISTS (SELECT 1 FROM paallystysilmoitus ilmoitus
                WHERE ilmoitus.paallystyskohde = kohde.id
                  AND ilmoitus.poistettu IS NOT TRUE
                  AND ilmoitus.paatos_tekninen_osa = 'hyvaksytty');

UPDATE yllapitokohdeosa osa
   SET hyvaksytty_pituus = paallystyskohteen_tieosoitteen_pituus(osa.tr_numero, osa.tr_alkuosa,
                                                                  osa.tr_alkuetaisyys, osa.tr_loppuosa,
                                                                  osa.tr_loppuetaisyys),
       muokkaaja = (SELECT id FROM kayttaja WHERE kayttajanimi = 'Integraatio'),
       muokattu = CURRENT_TIMESTAMP
 WHERE EXISTS (SELECT 1 FROM paallystysilmoitus ilmoitus
                WHERE ilmoitus.paallystyskohde = osa.yllapitokohde
                  AND ilmoitus.poistettu IS NOT TRUE
                  AND ilmoitus.paatos_tekninen_osa = 'hyvaksytty');
