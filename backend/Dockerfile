FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -B clean package
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd -r logicforge && useradd -r -g logicforge logicforge
COPY --from=build /app/target/logicforge-1.0.0.jar app.jar
USER logicforge
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
