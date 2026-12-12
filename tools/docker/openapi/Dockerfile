FROM swaggerapi/swagger-ui:v5.36.0 AS swagger-ui

FROM nginx:alpine

LABEL org.opencontainers.image.source="https://github.com/finnishtransportagency/harja"
LABEL org.opencontainers.image.description="Harjan OpenAPI-dokumentaation Swagger UI"

COPY --from=swagger-ui /usr/share/nginx/html /usr/share/nginx/html
COPY tools/docker/openapi/swagger-initializer.js /usr/share/nginx/html/swagger-initializer.js
COPY resources/api-v2 /usr/share/nginx/html/api-v2
COPY tools/docker/openapi/nginx.conf /etc/nginx/nginx.conf
RUN printf '\n.swagger-ui .topbar .download-url-wrapper { display: none; }\n' >> /usr/share/nginx/html/index.css

EXPOSE 8080
