# Harjan OpenAPI-dokumentaatio

Hakemisto sisältää Harjan OpenAPI-dokumentaation paikallista Swagger UI -näkymää varten.

## Paikallinen käyttö

Rakenna ja käynnistä dokumentaatio repositoryn juuresta:

```bash
docker compose -f tools/docker/docker-compose.openapi.yml up --build
```

Avaa selainosoite:

```text
http://localhost:8080/
```

Pysäytä palvelu:

```bash
docker compose -f tools/docker/docker-compose.openapi.yml down
```

## Kehitys

Compose mounttaa `resources/api-v2/`-hakemiston read-only-tilassa polkuun `/usr/share/nginx/html/api-v2`. OpenAPI-muutokset eivät siksi vaadi image rebuildia; selain pitää ladata uudelleen.

## HTTP-polut

Swagger UI lataa entry-dokumentin osoitteesta:

```text
/api-v2/openapi.yaml
```

Skeemat ladataan niiden suhteellisilla poluilla esimerkiksi:

```text
/api-v2/schemas/virhe-response.schema.json
```
