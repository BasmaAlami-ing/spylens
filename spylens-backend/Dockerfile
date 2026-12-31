# SpyLens — API Spring Boot (US31)
# 1) compilation avec Maven + JDK 21   2) exécution avec un JRE 21 léger

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
# Dépendances d'abord : cette couche reste en cache tant que pom.xml ne change pas
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre
LABEL org.opencontainers.image.source="https://github.com/BasmaAlami-ing/spylens"
WORKDIR /app
RUN useradd --system --create-home spylens
COPY --from=build /app/target/*.jar /app/app.jar
USER spylens
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
