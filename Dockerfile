# The multisport app: the web dashboard and the API in one image, one origin (ADR 0012).

# --- 1. The web dashboard ---------------------------------------------------------
FROM node:22-bookworm-slim AS web
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ ./
RUN npm run build

# --- 2. The backend, with the dashboard inside it ---------------------------------
FROM eclipse-temurin:21-jdk-noble AS backend
RUN apt-get update \
 && apt-get install -y --no-install-recommends postgresql-16 \
 && rm -rf /var/lib/apt/lists/*
WORKDIR /backend
# Gradle and its dependencies first, so a code change does not download them again.
COPY backend/gradlew backend/settings.gradle.kts backend/build.gradle.kts backend/gradle.properties ./
COPY backend/gradle/ gradle/
RUN ./gradlew --no-daemon --quiet dependencies > /dev/null
COPY backend/src/ src/
COPY backend/docker/ docker/
# Quarkus serves everything in META-INF/resources at /.
COPY --from=web /web/dist/ src/main/resources/META-INF/resources/
RUN bash docker/build.sh

# --- 3. Run ----------------------------------------------------------------------
FROM eclipse-temurin:21-jre-noble
WORKDIR /app
COPY --from=backend /backend/build/quarkus-app/ ./
RUN useradd --system app
USER app
EXPOSE 8080
CMD ["java", "-XX:MaxRAMPercentage=75", "-jar", "quarkus-run.jar"]
