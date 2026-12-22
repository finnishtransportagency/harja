(ns harja.palvelin.integraatiot.api.tyokalut.json-skeemat
  (:require [harja.tyokalut.json-validointi :refer [tee-validaattori]]
            [harja.tyokalut.json-validointi-v2 :as json-v2]))

(def +onnistunut-kirjaus+ "api/schemas/kirjaus-response.schema.json")
(def onnistunut-kirjaus (tee-validaattori "api/schemas/kirjaus-response.schema.json"))
(def +virhevastaus+ "api/schemas/virhe-response.schema.json")
(def virhevastaus (tee-validaattori "api/schemas/virhe-response.schema.json"))
(def +kirjausvastaus+ "api/schemas/kirjaus-response.schema.json")
(def kirjausvastaus (tee-validaattori "api/schemas/kirjaus-response.schema.json"))

(def +liitteen-lahetys+ "api/schemas/liitteen-lahetys-request.schema.json")
(def liitteen-lahetys (tee-validaattori +liitteen-lahetys+))
(def +liitteen-poisto+ "api/schemas/liitteen-poisto-request.schema.json")
(def liitteen-poisto (tee-validaattori +liitteen-poisto+))

(def +urakan-haku-vastaus+ "api/schemas/urakan-haku-response.schema.json")
(def urakan-haku-vastaus (tee-validaattori "api/schemas/urakan-haku-response.schema.json"))
(def +urakoiden-haku-vastaus+ "api/schemas/urakoiden-haku-response.schema.json")
(def urakoiden-haku-vastaus (tee-validaattori "api/schemas/urakoiden-haku-response.schema.json"))

(def +laatupoikkeaman-kirjaus+ "api/schemas/laatupoikkeaman-kirjaus-request.schema.json")
(def laatupoikkeaman-kirjaus (tee-validaattori "api/schemas/laatupoikkeaman-kirjaus-request.schema.json"))

(def +ilmoitustoimenpiteen-kirjaaminen+ "api/schemas/ilmoitustoimenpiteen-kirjaaminen-request.schema.json")
(def ilmoitustoimenpiteen-kirjaaminen (tee-validaattori "api/schemas/ilmoitustoimenpiteen-kirjaaminen-request.schema.json"))
(def +ilmoitusten-haku+ "api/schemas/ilmoitusten-haku-response.schema.json")
(def ilmoitusten-haku (tee-validaattori "api/schemas/ilmoitusten-haku-response.schema.json"))
(def +tietyoilmoituksen-kirjaus+ "api/schemas/tietyoilmoituksen-kirjaus-request.schema.json")
(def tietyoilmoituksen-kirjaus (tee-validaattori "api/schemas/tietyoilmoituksen-kirjaus-request.schema.json"))

(def +pistetoteuman-kirjaus+ "api/schemas/pistetoteuman-kirjaus-request.schema.json")
(def pistetoteuman-kirjaus (tee-validaattori "api/schemas/pistetoteuman-kirjaus-request.schema.json"))
(def +pistetoteuman-poisto+ "api/schemas/toteuman-poisto-request.schema.json")
(def pistetoteuman-poisto (tee-validaattori "api/schemas/toteuman-poisto-request.schema.json"))
(def +reittitoteuman-kirjaus+ "api/schemas/reittitoteuman-kirjaus-request.schema.json")
(def reittitoteuman-kirjaus (tee-validaattori "api/schemas/reittitoteuman-kirjaus-request.schema.json"))
(def +reittitoteuman-poisto+ "api/schemas/toteuman-poisto-request.schema.json")
(def reittitoteuman-poisto (tee-validaattori "api/schemas/toteuman-poisto-request.schema.json"))

(def +turvallisuuspoikkeamien-kirjaus+ "api/schemas/turvallisuuspoikkeamien-kirjaus-request.schema.json")
(def turvallisuuspoikkeamien-kirjaus (tee-validaattori "api/schemas/turvallisuuspoikkeamien-kirjaus-request.schema.json"))
(def +turvallisuuspoikkeamien-vastaus+ "api/schemas/turvallisuuspoikkeama-vastaus.schema.json")

;; Analytiikka
(def +analytiikka-paallystyskohteiden-haku-vastaus+ "api/schemas/analytiikka-paallystyskohteiden-haku-response.schema.json")
(def analytiikka-paallystyskohteiden-haku-vastaus (tee-validaattori +analytiikka-paallystyskohteiden-haku-vastaus+))
(def +analytiikka-paallystyskohteiden-aikataulujen-haku-vastaus+ "api/schemas/analytiikka-paallystyskohteiden-aikataulujen-haku-response.schema.json")
(def +analytiikka-paallystysurakoiden-haku-vastaus+ "api/schemas/analytiikka-paallystysurakoiden-haku-response.schema.json")
(def +analytiikka-paallystysilmoitusten-haku-vastaus+ "api/schemas/analytiikka-paallystysilmoitusten-haku-response.schema.json")

(def +analytiikka-hoidon-paikkaukset-haku-vastaus+ "api/schemas/analytiikka-hoitourakoiden-paikkausten-haku-response.schema.json")
(def +analytiikka-paikkauskohteiden-haku-vastaus+ "api/schemas/analytiikka-paikkauskohteiden-haku-response.schema.json")
(def +analytiikka-paikkausten-haku-vastaus+ "api/schemas/analytiikka-paikkausten-haku-response.schema.json")

(def +analytiikka-toimenpiteet-vastaus+ "api/schemas/analytiikka-toimenpiteet-haku-response.schema.json")
(def analytiikka-toimenpiteet-vastaus (tee-validaattori +analytiikka-toimenpiteet-vastaus+))
(def +analytiikka-tehtavat-ja-tehtavaryhmat-vastaus+ "api/schemas/analytiikka-tehtavat-ja-tehtavaryhmat-haku-response.schema.json")
(def analytiikka-tehtavat-ja-tehtavaryhmat-vastaus (tee-validaattori +analytiikka-tehtavat-ja-tehtavaryhmat-vastaus+))
(def +analytiikka-rahavaraukset-vastaus+ "api/schemas/analytiikka-rahavaraukset-haku-response.schema.json")
(def analytiikka-rahavaraukset-vastaus (tee-validaattori +analytiikka-rahavaraukset-vastaus+))

(def +analytiikka-mhu-suunnitellut-kustannukset-vastaus+ "api/schemas/analytiikka-mhu-suunnitellut-kustannukset-haku-response.schema.json")
(def analytiikka-mhu-suunnitellut-kustannukset-vastaus (tee-validaattori +analytiikka-mhu-suunnitellut-kustannukset-vastaus+))
(def +analytiikka-mhu-toteutuneet-kustannukset-vastaus+ "api/schemas/analytiikka-mhu-toteutuneet-kustannukset-haku-response.schema.json")
(def analytiikka-mhu-toteutuneet-kustannukset-vastaus (tee-validaattori +analytiikka-mhu-toteutuneet-kustannukset-vastaus+))

(def +analytiikka-mhu-toteumat-vastaus+ "api/schemas/analytiikka-reittitoteumat-response.schema.json")
(def analytiikka-mhu-toteumat-vastaus (tee-validaattori +analytiikka-mhu-toteumat-vastaus+))


;; Taitorakennerekisteri
(def +taitorakennerekisteri-siltatarkastukset-haku-vastaus+ "api/schemas/trex-siltatarkastukset-haku-response.schema.json")
(def taitorakennerekisteri-siltatarkastukset-haku-vastaus (tee-validaattori +taitorakennerekisteri-siltatarkastukset-haku-vastaus+))

(def +tielupien-haku+ "api/schemas/tielupien-haku-request.schema.json")
(def tielupien-haku (tee-validaattori "api/schemas/tielupien-haku-request.schema.json"))
(def +tielupien-haku-vastaus+ "api/schemas/tielupien-haku-response.schema.json")
(def tielupien-haku-vastaus (tee-validaattori "api/schemas/tielupien-haku-response.schema.json"))

(def +siltatarkastuksen-kirjaus+ "api/schemas/siltatarkastuksen-kirjaus-request.schema.json")
(def siltatarkastuksen-kirjaus (tee-validaattori "api/schemas/siltatarkastuksen-kirjaus-request.schema.json"))
(def +siltatarkastuksen-poisto+ "api/schemas/tarkastuksen-poisto-request.schema.json")
(def siltatarkastuksen-poisto (tee-validaattori "api/schemas/tarkastuksen-poisto-request.schema.json"))


(def +tiestotarkastuksen-kirjaus+ "api/schemas/tiestotarkastuksen-kirjaus-request.schema.json")
(def tiestotarkastuksen-kirjaus (tee-validaattori "api/schemas/tiestotarkastuksen-kirjaus-request.schema.json"))
(def +tiestotarkastuksen-poisto+ "api/schemas/tarkastuksen-poisto-request.schema.json")
(def tiestotarkastuksen-poisto (tee-validaattori "api/schemas/tarkastuksen-poisto-request.schema.json"))
(def +soratietarkastuksen-kirjaus+ "api/schemas/soratietarkastuksen-kirjaus-request.schema.json")
(def soratietarkastuksen-kirjaus (tee-validaattori "api/schemas/soratietarkastuksen-kirjaus-request.schema.json"))
(def +soratietarkastuksen-poisto+ "api/schemas/tarkastuksen-poisto-request.schema.json")
(def soratietarkastuksen-poisto (tee-validaattori "api/schemas/tarkastuksen-poisto-request.schema.json"))
(def +talvihoitotarkastuksen-kirjaus+ "api/schemas/talvihoitotarkastuksen-kirjaus-request.schema.json")
(def talvihoitotarkastuksen-kirjaus (tee-validaattori "api/schemas/talvihoitotarkastuksen-kirjaus-request.schema.json"))
(def +talvihoitotarkastuksen-poisto+ "api/schemas/tarkastuksen-poisto-request.schema.json")
(def talvihoitotarkastuksen-poisto (tee-validaattori "api/schemas/tarkastuksen-poisto-request.schema.json"))
(def +tieturvallisuustarkastuksen-kirjaus+ "api/schemas/tiestotarkastuksen-kirjaus-request.schema.json")
(def tieturvallisuustarkastuksen-kirjaus (tee-validaattori "api/schemas/tiestotarkastuksen-kirjaus-request.schema.json"))
(def +tieturvallisuustarkastuksen-poisto+ "api/schemas/tarkastuksen-poisto-request.schema.json")
(def tieturvallisuustarkastuksen-poisto (tee-validaattori "api/schemas/tarkastuksen-poisto-request.schema.json"))

(def +paivystajatietojen-kirjaus+ "api/schemas/paivystajatietojen-kirjaus-request.schema.json")
(def paivystajatietojen-kirjaus (tee-validaattori "api/schemas/paivystajatietojen-kirjaus-request.schema.json"))
(def +paivystajatietojen-haku-vastaus+ "api/schemas/paivystajatietojen-haku-response.schema.json")
(def paivystajatietojen-haku-vastaus (tee-validaattori "api/schemas/paivystajatietojen-haku-response.schema.json"))
(def +paivystajatietojen-poisto+ "api/schemas/paivystajatietojen-poisto-request.schema.json")
(def paivystyksen-poisto (tee-validaattori "api/schemas/paivystyksen-poisto-request.schema.json"))

(def +tyokoneenseuranta-kirjaus+ "api/schemas/tyokoneenseurannan-kirjaus-request.schema.json")
(def tyokoneenseuranta-kirjaus (tee-validaattori "api/schemas/tyokoneenseurannan-kirjaus-request.schema.json"))
(def +tyokoneenseuranta-kirjaus-viivageometrialla+ "api/schemas/tyokoneenseurannan-kirjaus-viivageometrialla-request.schema.json")
(def tyokoneenseuranta-kirjaus-viivageometrialla (tee-validaattori "api/schemas/tyokoneenseurannan-kirjaus-viivageometrialla-request.schema.json"))

(def +urakan-yllapitokohteiden-haku-vastaus+ "api/schemas/urakan-yllapitokohteet-response.schema.json")
(def urakan-yllapitokohteiden-haku-vastaus (tee-validaattori +urakan-yllapitokohteiden-haku-vastaus+))


(def +paallystyksen-aikataulun-kirjaus+ "api/schemas/paallystyksen-aikataulun-kirjaus-request.schema.json")
(def paallystyksen-aikataulun-kirjaus (tee-validaattori +paallystyksen-aikataulun-kirjaus+))
(def +tiemerkinnan-aikataulun-kirjaus+ "api/schemas/tiemerkinnan-aikataulun-kirjaus-request.schema.json")
(def tiemerkinnan-aikataulun-kirjaus (tee-validaattori +tiemerkinnan-aikataulun-kirjaus+))

(def +tietyomaan-kirjaus+ "api/schemas/tietyomaan-kirjaus-request.schema.json")
(def tietyomaan-kirjaus (tee-validaattori +tietyomaan-kirjaus+))
(def +tietyomaan-poisto+ "api/schemas/tietyomaan-poisto-request.schema.json")
(def tietyomaan-poisto (tee-validaattori +tietyomaan-poisto+))

(def +urakan-yhteystietojen-haku-vastaus+ "api/schemas/urakan-yhteystietojen-haku-response.schema.json")
(def urakan-yhteystietojen-haku-vastaus (tee-validaattori +urakan-yhteystietojen-haku-vastaus+))

(def +urakan-yllapitokohteen-paivitys-request+ "api/schemas/urakan-yllapitokohteen-paivitys-request.schema.json")
(def urakan-yllapitokohteen-paivitys-request (tee-validaattori +urakan-yllapitokohteen-paivitys-request+))

(def +urakan-yllapitokohteen-maaramuutosten-kirjaus-request+ "api/schemas/urakan-yllapitokohteen-maaramuutosten-kirjaus-request.schema.json")
(def urakan-yllapitokohteen-maaramuutosten-kirjaus-request (tee-validaattori +urakan-yllapitokohteen-maaramuutosten-kirjaus-request+))

(def +urakan-yllapitokohteen-tarkastuksen-kirjaus-request+ "api/schemas/yllapitokohteen-tarkastuksen-kirjaus-request.schema.json")
(def urakan-yllapitokohteen-tarkastuksen-kirjaus-request (tee-validaattori +urakan-yllapitokohteen-tarkastuksen-kirjaus-request+))

(def +urakan-yllapitokohteen-tarkastuksen-poisto-request+ "api/schemas/tarkastuksen-poisto-request.schema.json")
(def urakan-yllapitokohteen-tarkastuksen-poisto-request (tee-validaattori +urakan-yllapitokohteen-tarkastuksen-poisto-request+))

(def +urakan-tiemerkintatoteuman-kirjaus-request+ "api/schemas/urakan-tiemerkintatoteuman-kirjaus-request.schema.json")
(def urakan-tiemerkintatoteuman-kirjaus-request (tee-validaattori "api/schemas/urakan-tiemerkintatoteuman-kirjaus-request.schema.json"))

(def +urakan-yllapitokohteen-tiemerkintatoteuman-kirjaus-request+ "api/schemas/urakan-yllapitokohteen-tiemerkintatoteuman-kirjaus-request.schema.json")
(def urakan-yllapitokohteen-tiemerkintatoteuman-kirjaus-request (tee-validaattori "api/schemas/urakan-yllapitokohteen-tiemerkintatoteuman-kirjaus-request.schema.json"))

(def +urakan-tyotuntien-kirjaus-request+ "api/schemas/urakan-tyotuntien-kirjaus-request.schema.json")
(def urakan-tyotuntien-kirjaus-request (tee-validaattori "api/schemas/urakan-tyotuntien-kirjaus-request.schema.json"))

(def +tieluvan-kirjaus-request+ "api/schemas/tieluvan-kirjaus-request.schema.json")
(def tieluvan-kirjaus-request (tee-validaattori "api/schemas/tieluvan-kirjaus-request.schema.json"))

(def +paikkausten-kirjaus-request+ "api/schemas/paikkausten-kirjaus-request.schema.json")
(def paikkausten-kirjaus-request (tee-validaattori +paikkausten-kirjaus-request+))

(def +reikapaikkausten-kirjaus-request+ "api/schemas/reikapaikkausten-kirjaus-request.schema.json")
(def reikapaikkausten-kirjaus-request (tee-validaattori +reikapaikkausten-kirjaus-request+))

(def +reikapaikkausten-paivitys-request+ "api/schemas/reikapaikkausten-paivitys-request.schema.json")
(def reikapaikkausten-paivitys-request (tee-validaattori +reikapaikkausten-paivitys-request+))

(def +reikapaikkausten-poisto-request+ "api/schemas/reikapaikkausten-poisto-request.schema.json")
(def reikapaikkausten-poisto-request (tee-validaattori +reikapaikkausten-poisto-request+))

(def +paikkauskustannusten-kirjaus-request+ "api/schemas/paikkauskustannusten-kirjaus-request.schema.json")
(def paikkauskustannusten-kirjaus-request (tee-validaattori +paikkauskustannusten-kirjaus-request+))

(def +paikkausten-poisto-request+ "api/schemas/paikkausten-poisto-request.schema.json")
(def paikkausten-poisto-request (tee-validaattori +paikkausten-poisto-request+))

(def +raportti-materiaaliraportti-response+ "api/schemas/raportti.schema.json")
(def raportti-materiaaliraportti-response (tee-validaattori +raportti-materiaaliraportti-response+))

;; Työmaapäiväkirja
(def +tyomaapaivakirja-kirjaus-request+ "api/schemas/tyomaapaivakirja-kirjaus-request.schema.json")
(def tyomaapaivakirja-kirjaus-request (tee-validaattori +tyomaapaivakirja-kirjaus-request+))
(def +tyomaapaivakirja-kirjaus-v2-request+ "api/schemas/tyomaapaivakirja-kirjaus-v2-request.schema.json")
(def tyomaapaivakirja-kirjaus-v2-request (tee-validaattori +tyomaapaivakirja-kirjaus-v2-request+))

(def +tyomaapaivakirja-paivitys-request+ "api/schemas/tyomaapaivakirja-paivitys-request.schema.json")
(def tyomaapaivakirja-paivitys-request (tee-validaattori +tyomaapaivakirja-paivitys-request+))
(def +tyomaapaivakirja-paivitys-v2-request+ "api/schemas/tyomaapaivakirja-paivitys-v2-request.schema.json")
(def tyomaapaivakirja-paivitys-v2-request (tee-validaattori +tyomaapaivakirja-paivitys-v2-request+))

(def +tyomaapaivakirja-kirjaus-response+ "api/schemas/tyomaapaivakirja-kirjaus-response.schema.json")
(def tyomaapaivakirja-kirjaus-response (tee-validaattori +tyomaapaivakirja-kirjaus-response+))

;; Talvihoitoreitit
(def +talvihoitoreitti-kirjaus-request+ "api/schemas/talvihoitoreitti-kirjaus-request.schema.json")
(def talvihoitoreitti-kirjaus-request (tee-validaattori +talvihoitoreitti-kirjaus-request+))
(def +talvihoitoreitti-paivitys-request+ "api/schemas/talvihoitoreitti-paivitys-request.schema.json")
(def talvihoitoreitti-paivitys-request (tee-validaattori +talvihoitoreitti-paivitys-request+))
(def +talvihoitoreitti-poisto-request+ "api/schemas/talvihoitoreitti-poisto-request.schema.json")
(def talvihoitoreitti-poisto-request (tee-validaattori +talvihoitoreitti-poisto-request+))

;; Rajoitusalueet
(def +rajoitusalue-haku-response+ "api/schemas/rajoitusalue-haku-response.schema.json")
(def rajoitusalue-haku-response (tee-validaattori +rajoitusalue-haku-response+))

(def kirjausvastaus-v2 (json-v2/tee-validaattori "api-v2/schemas/kirjaus-response.schema.json"))
(def virhevastaus-v2 (json-v2/tee-validaattori "api-v2/schemas/virhe-response.schema.json"))
(def onnistunut-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/kirjaus-response.schema.json"))
(def liitteen-lahetys-v2 (json-v2/tee-validaattori "api-v2/schemas/liitteen-lahetys-request.schema.json"))
(def liitteen-poisto-v2 (json-v2/tee-validaattori "api-v2/schemas/liitteen-poisto-request.schema.json"))
(def urakan-haku-vastaus-v2 (json-v2/tee-validaattori "api-v2/schemas/urakan-haku-response.schema.json"))
(def urakoiden-haku-vastaus-v2 (json-v2/tee-validaattori "api-v2/schemas/urakoiden-haku-response.schema.json"))
(def laatupoikkeaman-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/laatupoikkeaman-kirjaus-request.schema.json"))
(def ilmoitustoimenpiteen-kirjaaminen-v2 (json-v2/tee-validaattori "api-v2/schemas/ilmoitustoimenpiteen-kirjaaminen-request.schema.json"))
(def ilmoitusten-haku-v2 (json-v2/tee-validaattori "api-v2/schemas/ilmoitusten-haku-response.schema.json"))
(def pistetoteuman-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/pistetoteuman-kirjaus-request.schema.json"))
(def pistetoteuman-poisto-v2 (json-v2/tee-validaattori "api-v2/schemas/pistetoteuman-poisto-request.schema.json"))
(def reittitoteuman-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/reittitoteuman-kirjaus-request.schema.json"))
(def turvallisuuspoikkeamien-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/turvallisuuspoikkeamien-kirjaus-request.schema.json"))
(def taitorakennerekisteri-siltatarkastukset-haku-vastaus-v2 (json-v2/tee-validaattori "api-v2/schemas/trex-siltatarkastukset-haku-response.schema.json"))
(def tiestotarkastuksen-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/tiestotarkastuksen-kirjaus-request.schema.json"))
(def tiestotarkastuksen-poisto-v2 (json-v2/tee-validaattori "api-v2/schemas/tarkastuksen-poisto-request.schema.json"))
(def soratietarkastuksen-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/soratietarkastuksen-kirjaus-request.schema.json"))
(def soratietarkastuksen-poisto-v2 (json-v2/tee-validaattori "api-v2/schemas/tarkastuksen-poisto-request.schema.json"))
(def talvihoitotarkastuksen-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/talvihoitotarkastuksen-kirjaus-request.schema.json"))
(def talvihoitotarkastuksen-poisto-v2 (json-v2/tee-validaattori "api-v2/schemas/tarkastuksen-poisto-request.schema.json"))
(def tieturvallisuustarkastuksen-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/tiestotarkastuksen-kirjaus-request.schema.json"))
(def tieturvallisuustarkastuksen-poisto-v2 (json-v2/tee-validaattori "api-v2/schemas/tarkastuksen-poisto-request.schema.json"))
(def paivystajatietojen-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/paivystajatietojen-kirjaus-request.schema.json"))
(def paivystajatietojen-haku-vastaus-v2 (json-v2/tee-validaattori "api-v2/schemas/paivystajatietojen-haku-response.schema.json"))
(def paivystyksen-poisto-v2 (json-v2/tee-validaattori "api-v2/schemas/paivystyksen-poisto-request.schema.json"))
(def tyokoneenseuranta-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/tyokoneenseurannan-kirjaus-request.schema.json"))
(def tyokoneenseuranta-kirjaus-viivageometrialla-v2 (json-v2/tee-validaattori "api-v2/schemas/tyokoneenseurannan-kirjaus-viivageometrialla-request.schema.json"))
(def urakan-yllapitokohteiden-haku-vastaus-v2 (json-v2/tee-validaattori "api-v2/schemas/urakan-yllapitokohteet-response.schema.json"))
(def paallystyksen-aikataulun-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/paallystyksen-aikataulun-kirjaus-request.schema.json"))
(def tiemerkinnan-aikataulun-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/tiemerkinnan-aikataulun-kirjaus-request.schema.json"))
(def tietyomaan-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/tietyomaan-kirjaus-request.schema.json"))
(def tietyomaan-poisto-v2 (json-v2/tee-validaattori "api-v2/schemas/tietyomaan-poisto-request.schema.json"))
(def urakan-yhteystietojen-haku-vastaus-v2 (json-v2/tee-validaattori "api-v2/schemas/urakan-yhteystietojen-haku-response.schema.json"))
(def urakan-yllapitokohteen-maaramuutosten-kirjaus-request-v2 (json-v2/tee-validaattori "api-v2/schemas/urakan-yllapitokohteen-maaramuutosten-kirjaus-request.schema.json"))
(def urakan-yllapitokohteen-tarkastuksen-kirjaus-request-v2 (json-v2/tee-validaattori "api-v2/schemas/yllapitokohteen-tarkastuksen-kirjaus-request.schema.json"))
(def urakan-yllapitokohteen-tarkastuksen-poisto-request-v2 (json-v2/tee-validaattori "api-v2/schemas/tarkastuksen-poisto-request.schema.json"))
(def urakan-tiemerkintatoteuman-kirjaus-request-v2 (json-v2/tee-validaattori "api-v2/schemas/urakan-tiemerkintatoteuman-kirjaus-request.schema.json"))
(def urakan-yllapitokohteen-tiemerkintatoteuman-kirjaus-request-v2 (json-v2/tee-validaattori "api-v2/schemas/urakan-yllapitokohteen-tiemerkintatoteuman-kirjaus-request.schema.json"))
(def urakan-tyotuntien-kirjaus-request-v2 (json-v2/tee-validaattori "api-v2/schemas/urakan-tyotuntien-kirjaus-request.schema.json"))
(def tieluvan-kirjaus-request-v2 (json-v2/tee-validaattori "api-v2/schemas/tieluvan-kirjaus-request.schema.json"))
(def paikkausten-kirjaus-request-v2 (json-v2/tee-validaattori "api-v2/schemas/paikkausten-kirjaus-request.schema.json"))
(def reikapaikkausten-kirjaus-request-v2 (json-v2/tee-validaattori "api-v2/schemas/reikapaikkausten-kirjaus-request.schema.json"))
(def reikapaikkausten-paivitys-request-v2 (json-v2/tee-validaattori "api-v2/schemas/reikapaikkausten-paivitys-request.schema.json"))
(def reikapaikkausten-poisto-request-v2 (json-v2/tee-validaattori "api-v2/schemas/reikapaikkausten-poisto-request.schema.json"))
(def paikkauskustannusten-kirjaus-request-v2 (json-v2/tee-validaattori "api-v2/schemas/paikkauskustannusten-kirjaus-request.schema.json"))
(def paikkausten-poisto-request-v2 (json-v2/tee-validaattori "api-v2/schemas/paikkausten-poisto-request.schema.json"))
(def raportti-materiaaliraportti-response-v2 (json-v2/tee-validaattori "api-v2/schemas/raportti-materiaaliraportti-response.schema.json"))
(def tyomaapaivakirja-kirjaus-request-v2 (json-v2/tee-validaattori "api-v2/schemas/tyomaapaivakirja-kirjaus-request.schema.json"))
(def tyomaapaivakirja-kirjaus-v2-request-v2 (json-v2/tee-validaattori "api-v2/schemas/tyomaapaivakirja-kirjaus-v2-request.schema.json"))
(def tyomaapaivakirja-paivitys-request-v2 (json-v2/tee-validaattori "api-v2/schemas/tyomaapaivakirja-paivitys-request.schema.json"))
(def tyomaapaivakirja-paivitys-v2-request-v2 (json-v2/tee-validaattori "api-v2/schemas/tyomaapaivakirja-paivitys-v2-request.schema.json"))
(def tyomaapaivakirja-kirjaus-response-v2 (json-v2/tee-validaattori "api-v2/schemas/tyomaapaivakirja-kirjaus-response.schema.json"))
(def talvihoitoreitti-kirjaus-request-v2 (json-v2/tee-validaattori "api-v2/schemas/talvihoitoreitin-kirjaus-request.schema.json"))
(def talvihoitoreitti-paivitys-request-v2 (json-v2/tee-validaattori "api-v2/schemas/talvihoitoreitin-paivitys-request.schema.json"))
(def talvihoitoreitti-poisto-request-v2 (json-v2/tee-validaattori "api-v2/schemas/talvihoitoreitin-poisto-request.schema.json"))
(def siltatarkastuksen-kirjaus-v2 (json-v2/tee-validaattori "api-v2/schemas/siltatarkastuksen-kirjaus-request.schema.json"))
(def siltatarkastuksen-poisto-v2 (json-v2/tee-validaattori "api-v2/schemas/tarkastuksen-poisto-request.schema.json"))

