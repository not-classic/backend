# syntax=docker/dockerfile:1
# NOT CLASSIC API — image de production
# L'image embarque le .jar DÉJÀ construit et testé (./mvnw verify) : un seul artefact, de la CI jusqu'à la production.
#   ./mvnw -DskipTests package && docker build -t notclassic-api .

FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /build

# JRE minimal : uniquement les modules Java utilisés (≈ 4 fois plus léger qu'un JDK)
RUN jlink --output /jre --strip-debug --no-header-files --no-man-pages --compress=zip-6 \
    --include-locales=en,fr --generate-cds-archive \
    --add-modules java.base,java.compiler,java.desktop,java.instrument,java.management,java.naming,java.net.http,java.prefs,java.rmi,java.scripting,java.security.jgss,java.security.sasl,java.sql,java.sql.rowset,java.transaction.xa,java.xml,java.xml.crypto,jdk.charsets,jdk.crypto.ec,jdk.jfr,jdk.localedata,jdk.management,jdk.naming.dns,jdk.net,jdk.unsupported,jdk.zipfs

# Dépendances et code séparés : une mise à jour du code ne renvoie que quelques Mo au registre
COPY target/notclassic-api-*.jar app.jar
RUN java -Djarmode=tools -jar app.jar extract --destination app

FROM alpine:3.22
# Paquets système non figés : chaque construction reprend les derniers correctifs de sécurité d'Alpine
# hadolint ignore=DL3018
RUN apk upgrade --no-cache && apk add --no-cache ca-certificates tzdata \
    && addgroup -S -g 10001 app && adduser -S -u 10001 -G app app

ENV JAVA_HOME=/opt/java PATH="/opt/java/bin:${PATH}" SPRING_PROFILES_ACTIVE=prod
COPY --from=build /jre /opt/java
WORKDIR /app
COPY --from=build /build/app/lib lib
COPY --from=build /build/app/app.jar app.jar

# Archive CDS : classes préchargées pendant la construction, démarrage nettement plus rapide.
# Le contexte Spring est créé sans base de données ni secret réel, puis s'arrête.
RUN DB_URL=jdbc:postgresql://localhost:1/none DB_USERNAME=none DB_PASSWORD=none FRONTEND_URL=http://localhost \
    MAIL_FROM=build@localhost TICKET_SIGNING_SECRET=build-only-value-never-used-at-runtime \
    JWT_SECRET=YnVpbGQtb25seS12YWx1ZS1uZXZlci11c2VkLWF0LXJ1bnRpbWU= \
    java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh -Dspring.flyway.enabled=false \
      -Dspring.jpa.hibernate.ddl-auto=none -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
      -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
      -Dspring.datasource.hikari.initialization-fail-timeout=-1 -jar app.jar \
    && chmod 444 app.jsa

ARG APP_VERSION=local
ENV APP_VERSION=${APP_VERSION}
# Réglages pour 512 Mo : tas borné, ramasse-miettes et compilateur économes, arrêt net si mémoire épuisée
ENV JDK_JAVA_OPTIONS="-XX:SharedArchiveFile=/app/app.jsa -XX:MaxRAMPercentage=50 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:ReservedCodeCacheSize=64m -Xss512k -XX:+ExitOnOutOfMemoryError -Djava.awt.headless=true"

USER 10001
EXPOSE 8080
# hadolint ignore=DL3025
HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD wget -qO- "http://127.0.0.1:${PORT:-8080}/actuator/health/liveness" || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
