# AI Fashion Studio server image (Linux home server, docs/SERVER-SETUP.md).
# Everything the pipeline shells out to lives here: Java, Chromium (Playwright), FFmpeg, libheif, Codex CLI.

FROM node:22-bookworm AS web
WORKDIR /src/web
COPY web/package.json web/package-lock.json ./
RUN npm ci
COPY web/ ./
COPY backend/src/main/resources/ /src/backend/src/main/resources/
RUN npm run build

FROM eclipse-temurin:25-jdk-noble AS backend
WORKDIR /src/backend
COPY backend/ ./
COPY --from=web /src/backend/src/main/resources/static/ src/main/resources/static/
RUN ./gradlew --no-daemon bootJar -x test && cp build/libs/*.jar /app.jar

FROM eclipse-temurin:25-jre-noble
RUN apt-get update \
 && apt-get install -y --no-install-recommends ffmpeg libheif-examples curl ca-certificates gnupg \
 && curl -fsSL https://deb.nodesource.com/setup_22.x | bash - \
 && apt-get install -y --no-install-recommends nodejs \
 && npm install -g @openai/codex \
 && rm -rf /var/lib/apt/lists/*
COPY --from=backend /app.jar /app/app.jar
# Chromium and its system libraries, installed once at build time instead of on first render
RUN java -cp /app/app.jar -Dloader.main=com.microsoft.playwright.CLI org.springframework.boot.loader.launch.PropertiesLauncher install --with-deps chromium \
 && rm -rf /var/lib/apt/lists/*
ENV HOME=/home/app \
    SERVER_ADDRESS=0.0.0.0 \
    APP_STORAGE_ROOT=/data/storage \
    APP_WORK_DIR=/data/work \
    APP_WORKDIR=/data/work
WORKDIR /app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
