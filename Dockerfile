FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /app

COPY pom.xml checkstyle.xml ./
COPY src ./src

RUN mvn -B -ntp verify

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app

COPY --from=build /app/target/urlcut.jar ./
COPY urlcut.properties ./

ENTRYPOINT ["java", "-jar", "urlcut.jar"]
