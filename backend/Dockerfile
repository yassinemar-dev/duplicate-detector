# Build context must be the repository root:
#   docker build -f backend/Dockerfile -t smartdup-backend .
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY backend/pom.xml backend/mvnw ./backend/
COPY backend/.mvn ./backend/.mvn
COPY database/migrations ./database/migrations

WORKDIR /workspace/backend
RUN chmod +x mvnw && ./mvnw -B -DskipTests dependency:go-offline

COPY backend/src ./src
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --home /app --shell /usr/sbin/nologin appuser \
    && chown -R appuser:appuser /app
COPY --from=build /workspace/backend/target/smartdup-backend-*.jar /app/app.jar
USER appuser
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
