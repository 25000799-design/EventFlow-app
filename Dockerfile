# ---------- Build stage ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app

# Cache dependencies: copy the POM first and resolve before copying sources
COPY pom.xml .
RUN mvn -q dependency:go-offline -B

COPY src ./src
RUN mvn -q clean package -DskipTests -B

# ---------- Runtime stage ----------
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# Non-root user
RUN addgroup -S appgroup && adduser -S appuser -G appgroup
USER appuser

# Persistent storage for the H2 database and uploaded files
RUN mkdir -p /app/data /app/uploads && chown -R appuser:appgroup /app/data /app/uploads
ENV APP_FILE_STORAGE_DIR=/app/uploads

COPY --from=build /app/target/event-manager-1.0.0.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
