# syntax=docker/dockerfile:1

# --- Build stage: compile and package with system Maven ---
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /workspace

# Copy the POM first so dependency resolution is cached independently of source
# changes.
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline

# Now copy sources and build the jar (tests run in CI, skipped here). Rename the
# artifact to a stable name so a POM <version> bump doesn't break the copy below.
COPY src/ src/
RUN mvn -B -q clean package -DskipTests && cp target/*.jar app.jar

# --- Runtime stage: minimal JRE, non-root user ---
FROM eclipse-temurin:17-jre-jammy AS runtime
WORKDIR /app

# Create an unprivileged user to run the service.
RUN groupadd --system app && useradd --system --gid app --home /app app

COPY --from=build /workspace/app.jar app.jar

USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]