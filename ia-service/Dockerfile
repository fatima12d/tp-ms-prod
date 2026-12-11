FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /app

COPY pom.xml .
COPY src ./src

RUN mvn -B clean package -DskipTests

FROM eclipse-temurin:21-jre AS runtime

WORKDIR /app

RUN useradd --system --uid 10001 --create-home appuser
COPY --from=build --chown=appuser:appuser /app/target/ia-service-*.jar /app/app.jar

EXPOSE 8084

USER appuser
ENTRYPOINT ["java", "-jar", "/app/app.jar"]