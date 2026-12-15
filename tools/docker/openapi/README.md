# Harjan OpenAPI-dokumentaatio

Hakemisto sisältää Harjan OpenAPI-dokumentaation paikallista Swagger UI -näkymää varten.

## Paikallinen käyttö

Muodosta ensin bundlattu OpenAPI-tiedosto repositoryn juuresta:

```bash
npx --yes --package @redocly/cli@1.34.0 \\
  redocly bundle resources/api-v2/openapi.yaml \\
  --output target/openapi-bundled.yaml
```

Käynnistä sen jälkeen Swagger UI:

```bash
docker compose -f tools/docker/docker-compose.openapi.yml up --build
```

Avaa selainosoite:

```text
http://localhost:8080/
```

Swagger UI lataa bundlen osoitteesta:

```text
http://localhost:8080/api-v2/openapi-bundled.yaml
```

Pysäytä palvelu:

```bash
docker compose -f tools/docker/docker-compose.openapi.yml down
```

## Kehitys

Compose mounttaa `target/openapi-bundled.yaml`-tiedoston read-only-tilassa kontin polkuun `/usr/share/nginx/html/api-v2/openapi-bundled.yaml`. Muodosta bundle uudelleen OpenAPI-muutosten jälkeen. Docker-imagea ei tarvitse rakentaa uudelleen, mutta kontti pitää käynnistää uudelleen, jotta uusi tiedosto tulee mountatuksi.

## HTTP-polut

Swagger UI lataa bundlatun entry-dokumentin osoitteesta:

```text
/api-v2/openapi-bundled.yaml
```

Bundle sisältää kaikki skeemat Swagger UI:n käyttöä varten. Lisäksi `schemas/`-hakemisto mountataan erikseen, jotta dokumentaation mahdolliset linkit yksittäisiin skeematiedostoihin toimivat.
