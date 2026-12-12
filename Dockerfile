# 1) Build the React app
FROM node:24-alpine AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# 2) Build the Spring Boot jar (bundles frontend/dist as static files)
FROM eclipse-temurin:25-jdk AS backend
WORKDIR /app/backend
COPY backend/ ./
COPY --from=frontend /app/frontend/dist /app/frontend/dist
RUN chmod +x gradlew && ./gradlew bootJar --no-daemon

# 3) Run
FROM eclipse-temurin:25-jre
RUN useradd --system --uid 1001 app \
    && mkdir -p /app/data/photos && chown -R app /app/data
USER app
WORKDIR /app
COPY --from=backend /app/backend/build/libs/my-oxylog-*-SNAPSHOT.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
