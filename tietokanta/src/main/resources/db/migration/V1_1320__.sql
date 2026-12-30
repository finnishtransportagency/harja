-- Päivitetään tehtävien ja tehtäväryhmien nimet elinvoimakeskusaikaan
UPDATE tehtavaryhma SET nimi = 'E - Elinvoimakeskusrahoitus, liikenneympäristön hoito' WHERE nimi = 'E - ELY-rahoitteiset, liikenneympäristön hoito';
UPDATE tehtavaryhma SET nimi = 'E - Elinvoimakeskusrahoitus, ylläpito' WHERE nimi = 'E - ELY-rahoitteiset, ylläpito';
UPDATE tehtava
SET nimi           = 'KT-reikävaluasfalttipaikkaus (elinvoimakeskusrahoitus)',
    "mhu-tehtava?" = TRUE,
    jarjestys      = 1650,
    muokattu       = current_timestamp,
    muokkaaja      = (select id from kayttaja where kayttajanimi = 'Integraatio')
WHERE nimi = 'KT-reikävaluasfalttipaikkaus (ELY-rahoitus)';

-- Lisätään harvinaisempia tehtäviä Väyläviraston listan perusteella.
-- -- Mukaan on otettu tehtävät, jotka vaikuttavat tavoite- ja kattohintaan (boldatut).
-- -- Rajataan vain harvoissa urakoissa olevien tehtävien häiritsevyyttä muissa urakoissa:
-- -- -- Laitetaan tehtävät 8 Muut-osion loppuun.
-- -- -- Yhden urakan tehtävät ihan loppuun ellei se loogisesti kuulu toisen tehtävän viereen.
-- -- -- Typistetään tehtävän voimassaolo minimiin:
-- -- -- -- 2027 urakat on huomioitu vain, jos myös jokin 2026 urakka on vaatinut tehtävän lisäämistä tai jos tehtävä on relevantti vasta vuonna 2027.
-- -- -- -- Jos tehtävä on ollut tarpeen vain 2023 ja 2027, vuoden 2027 tarve on jätetty huomoitta.
-- -- Linkitykset tehtäväryhmään ja toimenpiteeseen tehtävä- ja määräluettelon mukaan, jos yksiselitteistä.
-- -- Jos kaksi tehtäväryhmävaihtoehtoa (esim. E), valittu tehtäväryhmä näillä perusteilla:
-- -- -- Ensisijaisesti Ylläpidon versio tehtäväryhmästä
-- -- -- Jos Liikenneympäristönhoidossa on samankaltaisia tehtäivä, valittu liikenneympäristönhoito, jotta samaan liittyvät tehtävät löytyvät saman toimenpiteen ja tehtäväryhmän alta.

-- HUOM: Kun 2027 urakkaa ei ole huomoitu tehtävän voimassaoloajassa, se on merkitty #lisätään-myöhemmin-tägillä.


-- Hiekkalaatikkojen poisto, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Puolanka
-- #lisätään-myöhemmin: Pyhäjärvi 27, Siikalatva 27
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Hiekkalaatikkojen poisto',
        2025, 2025, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 200010, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Hyypiön P-alueen voimistelutelineiden sekä tulisijan poisto, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Kemijärvi-Posio
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Hyypiön P-alueen voimistelutelineiden sekä tulisijan poisto',
        2025, 2025, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 200020, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Isojen rumpujen uusiminen, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Pello 27, Rovaniemi 27
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Isojen rumpujen uusiminen',
        2027, 2027, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 100030, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Kaiteiden kunnostaminen, E - Elinvoimakeskusrahoitus, liikenneympäristön hoito, LIIKENNEYMPÄRISTÖN HOITO
-- Ii, Kemi, Seinäjoki, Kokkola, Ivalo, Kemijärvi-Posio, Puolanka, Sodankylä
-- Tehtävä on jo olemassa ja voimassa nimellä Kaiteiden kunnostaminen.

-- Kaiteiden rakentaminen, E - Elinvoimakeskusrahoitus, liikenneympäristön hoito, LIIKENNEYMPÄRISTÖN HOITO
-- Ranua, Kemi, Ivalo, Sodankylä, Pello 27, Rovaniemi 27
-- Tehtävä on jo olemassa ja voimassa nimellä Kaiteiden rakentaminen.

-- Kaiteiden uusiminen, E - Elinvoimakeskusrahoitus, liikenneympäristön hoito, LIIKENNEYMPÄRISTÖN HOITO
-- Pietarsaari, Ii, Raahe, Ranua, Kemi, Seinäjoki, Kokkola, Ivalo, Lapua, Kemijärvi-Posio, Puolanka, Sodankylä, Ylivieska, Pyhäjärvi 27, Siikalatva 27, Pello 27, Rovaniemi 27
-- Tehtävä on jo olemassa ja voimassa nimellä Kaiteiden poisto ja uusiminen

-- Kaiteiden uusiminen (kävely- ja pyöräilyväylät), E - Elinvoimakeskusrahoitus, liikenneympäristön hoito, LIIKENNEYMPÄRISTÖN HOITO
-- Kemijärvi-Posio
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '23116' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c24c6fdd-1653-4d72-9c90-958811c50152'), 'Kaiteiden uusiminen (kävely- ja pyöräilyväylät)',
        2025, 2025, 'jm', 'jm', false, null, null,
        true, false, true, true, 200070, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Kallioleikkausten hoito, F - Muut, MHU ylläpito
-- Kajaani
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = '4e3cf237-fdf5-4f58-b2ec-319787127b3e'), 'Kallioleikkausten hoito',
        2023, 2023, 'm3', 'm3', false, null, null,
        true, false, true, true, 200080, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Kelirikkomerkkien uusiminen ja lisääminen, E - Elinvoimakeskusrahoitus, liikenneympäristön hoito, LIIKENNEYMPÄRISTÖN HOITO
-- Kemijärvi-Posio
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '23116' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c24c6fdd-1653-4d72-9c90-958811c50152'), 'Kelirikkomerkkien uusiminen ja lisääminen',
        2025, 2025, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 200090, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Kevätpölynsidonta, P - Puhtaanapito, LIIKENNEYMPÄRISTÖN HOITO
-- Kuopio, Jyväskylä
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '23116' ), (select id from tehtavaryhma where yksiloiva_tunniste = '430b0c7e-64c1-42e3-99d2-35d17f9fceba'), 'Kevätpölynsidonta',
        2022, 2026, 'tiekm', 'tiekm', false, null, null,
        true, false, true, true, 100100, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Liikennemerkkipylvään tehostamismerkki  E - Elinvoimakeskusrahoitus, liikenneympäristön hoito, LIIKENNEYMPÄRISTÖN HOITO
-- Mäntsälä, Porvoo
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '23116' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c24c6fdd-1653-4d72-9c90-958811c50152'), 'Liikennemerkkipylvään tehostamismerkki',
        2025, 2025,  'kpl', 'kpl', false, null, null,
        true, false, true, true, 100110, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Lumiaidan rakentaminen vt 21/237/9350-11300, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Kittilä
-- Käytössä vain yhdessä urakassa
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Lumiaidan rakentaminen vt 21/237/9350-11300',
        2023, 2023, 'jm', 'jm', false, null, null,
        true, false, true, true, 200120, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Lumiaitojen uusiminen ja rakentaminen, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Kittilä
-- Käytössä vain yhdessä urakassa
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Lumiaitojen uusiminen ja rakentaminen',
        2023, 2023, 'jm', 'jm', false, null, null,
        true, false, true, true, 200130, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Maakivien (>1m3) poisto päällystetyltä tieverkolta  E - Elinvoimakeskusrahoitus, liikenneympäristön hoito, LIIKENNEYMPÄRISTÖN HOITO
-- Pietarsaari, Veteli
-- Alavus 27, Kristiinankaupunki 27, Oulu 27, Pello 27, Rovaniemi 27
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '23116' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c24c6fdd-1653-4d72-9c90-958811c50152'), 'Maakivien (>1m3) poisto päällystetyltä tieltä',
        2026, 2027, 'm3', 'm3', false, null, null,
        true, false, true, true, 100140, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Meluaitojen maalaus, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Seinäjoki
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Meluaitojen maalaus',
        2024, 2024, 'm2', 'm2', false, null, null,
        true, false, true, true, 200150, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Meluesteiden huoltomaalaus, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Pietarsaari, Lapua
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Meluaitojen huoltomaalaus',
        2025, 2026, 'm2', 'm2', false, null, null,
        true, false, true, true, 100160, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Meluaitojen kunnostaminen, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Oulu 27
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Meluaitojen kunnostaminen',
        2027, 2027, 'jm', 'jm', false, null, null,
        true, false, true, true, 200170, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Nopeusnäyttötaulun hankinta, E - Elinvoimakeskusrahoitus, liikenneympäristön hoito, LIIKENNEYMPÄRISTÖN HOITO
-- Tehtävä on jo olemassa nimellä Nopeusnäyttötaulun hankinta

-- Nopeusnäyttötaulun huolto ja ylläpito, siirto kohteiden välillä, akkujen lataaminen ja näyttötaulujen varastointi, käyttö ja siirto E - ELY-rahoitteiset, liikenneympäristön hoito
-- Tehtävä on jo olemassa nimellä Nopeusnäyttötaulujen ylläpito, käyttö ja siirto

-- Päällystettyjen teiden maakivien poisto huomioitu tehtävässä Maakivien (>1m3) poisto päällystetyltä tieverkolta.

-- Pientareiden pesu, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Kuopio
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Pientareiden pesu',
        2026, 2026, 'tiekm', 'tiekm', false, null, null,
        true, false, true, true, 200200, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Puurakenteisten pysäkkikatosten maalaus, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Savonlinna
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Puurakenteisten pysäkkikatosten maalaus',
        2022, 2022, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 200210, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Pysäkkikatosten korjaaminen, E - Elinvoimakeskusrahoitus, liikenneympäristön hoito, LIIKENNEYMPÄRISTÖN HOITO
-- Raasepori, Nummi, Heinola, Lahti, Hyvinkää, Hämeenlinna, Mäntsälä, Porvoo
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '23116' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c24c6fdd-1653-4d72-9c90-958811c50152'), 'Pysäkkikatosten korjaaminen',
        2022, 2026, 'euroa', 'euroa', false, null, null,
        true, false, true, true, 100220, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Pysäkkikatoksen poisto ja Pysäkkikatosten poisto, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Tehtävä on jo olemassa ja voimassa nimellä Pysäkkikatoksen poistaminen

-- Pysäkkikatosten uusiminen, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Tehtävä on jo olemassa ja voimassa nimellä Pysäkkikatoksen uusiminen

-- Pysäkkikatosten uusiminen (maaseutumalli), E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Jyväskylä, Keuruu
-- #lisätään-myöhemmin: Jyväskylä 27, Keuruu 27
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Pysäkkikatoksen uusiminen, maaseutumalli',
        2022, 2022, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 100250, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Pysäkkikatosten uusiminen (taajamamalli), E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Jyväskylä
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Pysäkkikatoksen uusiminen, taajamamalli',
        2022, 2022, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 100260, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Pysäkkikatosten uusiminen, taajamamalli, lasia, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Jyväskylä 27
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Pysäkkikatoksen uusiminen, taajamamalli (lasia)',
        2027, 2027, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 100270, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Pysäkkikatosten uusiminen, taajamamalli, vaneerinen, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Jyväskylä 27
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Pysäkkikatoksen uusiminen, taajamamalli (vanerinen)',
        2027, 2027, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 100280, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Reunapaalujen poisto (jkm), E - Elinvoimakeskusrahoitus, liikenneympäristön hoito, LIIKENNEYMPÄRISTÖN HOITO
-- Seinäjoki
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '23116' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c24c6fdd-1653-4d72-9c90-958811c50152'), 'Reunapaalujen poisto (jkm)',
        2024, 2024, 'jkm', 'jkm', false, null, null,
        true, false, true, true, 100290, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Reunapaalujen uusiminen (tiekm), E - Elinvoimakeskusrahoitus, liikenneympäristön hoito, LIIKENNEYMPÄRISTÖN HOITO
-- Pietarsaari, Veteli, Raahe, Oulu 27, Rovaniemi 27
-- Tehtävä on jo olemassa ja voimassa nimellä Reunapaalujen uusiminen. Yksikkö: tiekm.

-- Reunapaalujen uusiminen (jkm), E - Elinvoimakeskusrahoitus, liikenneympäristön hoito, LIIKENNEYMPÄRISTÖN HOITO
-- Ii, Pyhäjärvi, Siikalatva, Lapua, Ylivieska, Pyhäjärvi 27, Siikalatva 27
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '23116' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c24c6fdd-1653-4d72-9c90-958811c50152'), 'Reunapaalujen uusiminen (jkm)',
        2022, 2027, 'jkm', 'jkm', false, null, null,
        true, false, true, true, 100310, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Siirrettävien ulkokäymälöiden hankinta ja toimitus, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Savonlinna
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Siirrettävien ulkokäymälöiden hankinta ja toimitus',
        2022, 2022, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 200320, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Suoja-alueraivaukset, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Ivalo
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = '1855032a-2bb3-46d4-b9b4-c6d4e4c25d05'), 'Suoja-alueraivaukset',
        2024, 2024, 'jm', 'jm', false, null, null,
        true, false, true, true, 200330, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Syväkeräysastian uusiminen, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Ivalo
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Syväkeräysastian uusiminen',
        2024, 2024, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 200340, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Tilaajan rahavaraus kannustinjärjestelmään
-- Tehtävä on jo olemassa ja voimassa nimellä Tilaajan rahavaraus lupaukseen 1 / kannustinjärjestelmään

-- Tilaajan rahavaraus varalaskupaikan harjoituskäyttöön liittyviin järjestelyihin, F - Muut, MHU ylläpito
-- Nummi, Heinola, Huittinen
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = '4e3cf237-fdf5-4f58-b2ec-319787127b3e'), 'Tilaajan rahavaraus varalaskupaikan harjoituskäyttöön liittyviin järjestelyihin',
        2022, 2026, 'euroa', 'euroa', false, null, null,
        true, false, false, false, 100360, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Tilaajan rahavaus KT-reikävaluasfalttipaikkaus
-- Mäntsälä, Porvoo
-- Tehtävä on jo olemassa nimellä KT-reikävaluasfalttipaikkaus (elinvoimakeskusrahoitus)

-- Vanhojen kivisten kilometripylväiden hoito ja maalaus, N - Nurmetukset ja muut vihertyöt, LIIKENNEYMPÄRISTÖN HOITO
-- Merikarvia, Pori
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '23116' ), (select id from tehtavaryhma where yksiloiva_tunniste = '1855032a-2bb3-46d4-b9b4-c6d4e4c25d05'), 'Vanhojen kivisten kilometripylväiden hoito ja maalaus',
        2022, 2024, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 100380, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Varalaskupaikan harjoituskäytön liikennejärjestelyt, T4
-- Heinola 27
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '23116' ), (select id from tehtavaryhma where yksiloiva_tunniste = '9dd75da4-0fde-4db1-81dd-c5f5c6fd4d6f'), 'Varalaskupaikan harjoituskäytön liikennejärjestelyt',
        2027, 2027, 'euroa', 'euroa', false, null, null,
        true, false, true, true, 100390, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Varalaskupaikkojen hoito
-- Juva
-- Tehtävä on jo olemassa ja voimassa nimellä Varalaskupaikkojen hoito. Tehtävään ei ole tehty kirjauksia. Päivitetään puuttuva järjestysnumero ja tieto siitä, että tehtävä on MH-urakoissa käytössä.
UPDATE tehtava
SET jarjestys = 100400,
    "mhu-tehtava?" = TRUE,
    "maaramitattava?" = TRUE, -- vaikuttaa tavoitehintaan
    hinnoittelu = '{kokonaishintainen}',
    muokattu  = current_timestamp,
    muokkaaja = (select id from kayttaja where kayttajanimi = 'Integraatio')
WHERE nimi = 'Varalaskupaikkojen hoito'
  AND tehtavaryhma = (select id from tehtavaryhma where yksiloiva_tunniste = '4e3cf237-fdf5-4f58-b2ec-319787127b3e')
  AND poistettu IS NOT TRUE;


-- Vesistöpenkereiden hoito, N - Nurmetukset ja muut vihertyöt, LIIKENNEYMPÄRISTÖN HOITO
-- Tehtävä on jo olemassa ja voimassa nimellä Vesistöpenkereiden hoito. Tehtävälle ei ole koskaan kirjattu, joten sen muokkaaminen on ok.

-- Yksikkö jm: Kuopio, Mikkeli, Äänekoski, Ilomantsi, Juva, Nurmes, Kemijärvi-Posio, Tampere 27, Jyväskylä 27, Savonlinna 27, Viinijärvi 27, Pyhäjärvi 27, Siikalatva 27
UPDATE tehtava
SET jarjestys = 100410,
    "mhu-tehtava?" = TRUE,
    yksikko = 'jm',
    suunnitteluyksikko = 'jm',
    kasin_lisattava_maara = TRUE,
    "raportoi-tehtava?" = TRUE,
    "maaramitattava?" = TRUE,
    voimassaolo_alkuvuosi = 2023,
    muokattu  = current_timestamp,
    muokkaaja = (select id from kayttaja where kayttajanimi = 'Integraatio')
WHERE nimi = 'Vesistöpenkereiden hoito'
  AND tehtavaryhma IS NOT NULL
  AND poistettu IS NOT TRUE;

-- Yksikkö tiem: Vaasa, Pihtipudas, Suomussalmi, Joensuu, Iisalmi
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '23116' ), (select id from tehtavaryhma where yksiloiva_tunniste = '1855032a-2bb3-46d4-b9b4-c6d4e4c25d05'), 'Vesistöpenkereiden hoito (tiem)',
        2023, 2024, 'tiem', 'tiem', false, null, null,
        true, false, true, true, 100420, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));


-- Vieremän varalaskupaikan hoito ja kiertoteiden viitoitukset, T3 - Tilaajan rahavaraus
-- Iisalmi
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = '0e78b556-74ee-437f-ac67-7a03381c64f6'), 'Vieremän varalaskupaikan hoito ja kiertoteiden viitoitukset',
        2024, 2024, 'euroa', 'euroa', false, null, null,
        true, false, true, true, 100430, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Virtausputkien tarkastukset ja puhdistukset, E - Elinvoimakeskusrahoitus, ylläpito, MHU YLLÄPITO
-- Pori
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '20191' ), (select id from tehtavaryhma where yksiloiva_tunniste = 'c8c65700-7178-4de0-b298-a715d6552840'), 'Virtausputkien tarkastukset ja puhdistukset',
        2024, 2024, 'kpl', 'kpl', false, null, null,
        true, false, true, true, 100440, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Vuonislahti - Koli jäätien hoito (sisältää aloitus- ja lopetustyöt), T4
-- Nurmes
INSERT INTO tehtava (emo, tehtavaryhma, nimi, voimassaolo_alkuvuosi, voimassaolo_loppuvuosi, yksikko, suunnitteluyksikko,
                     api_seuranta, api_tunnus, suoritettavatehtava, "mhu-tehtava?", aluetieto, kasin_lisattava_maara, "raportoi-tehtava?", jarjestys, hinnoittelu, "maaramitattava?", luotu, luoja)
VALUES ((select id from toimenpide where koodi = '23116' ), (select id from tehtavaryhma where yksiloiva_tunniste = '9dd75da4-0fde-4db1-81dd-c5f5c6fd4d6f'), 'Vuonislahti - Koli jäätien hoito (sisältää aloitus- ja lopetustyöt)',
        2025, 2025, 'euroa', 'euroa', false, null, null,
        true, false, true, true, 100450, '{kokonaishintainen}', true,
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

-- Lisätään puuttuvat linkit tehtävien ja rahavarausten välillä
INSERT INTO rahavaraus_tehtava (rahavaraus_id, tehtava_id, luotu, luoja)
VALUES ((select id from rahavaraus where nimi = 'Varalaskupaikat'),
        (select id
         from tehtava
         where nimi = 'Tilaajan rahavaraus varalaskupaikan harjoituskäyttöön liittyviin järjestelyihin'),
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

INSERT INTO rahavaraus_tehtava (rahavaraus_id, tehtava_id, luotu, luoja)
VALUES ((select id from rahavaraus where nimi = 'Varalaskupaikat'),
        (select id
         from tehtava
         where nimi = 'Varalaskupaikan harjoituskäytön liikennejärjestelyt'),
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

INSERT INTO rahavaraus_tehtava (rahavaraus_id, tehtava_id, luotu, luoja)
VALUES ((select id from rahavaraus where nimi = 'Varalaskupaikat'),
        (select id
         from tehtava
         where nimi = 'Vieremän varalaskupaikan hoito ja kiertoteiden viitoitukset'),
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

INSERT INTO rahavaraus_tehtava (rahavaraus_id, tehtava_id, luotu, luoja)
VALUES ((select id from rahavaraus where nimi = 'Jäätien hoito'),
        (select id
         from tehtava
         where nimi = 'Vuonislahti - Koli jäätien hoito (sisältää aloitus- ja lopetustyöt)'),
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

INSERT INTO rahavaraus_tehtava (rahavaraus_id, tehtava_id, luotu, luoja)
VALUES ((select id from rahavaraus where nimi = 'Pysäkkikatosten korjaaminen'),
        (select id
         from tehtava
         where nimi = 'Pysäkkikatosten korjaaminen'),
        current_timestamp, (select id from kayttaja where kayttajanimi = 'Integraatio'));

