FROM maven:3.9.11-eclipse-temurin-21 AS build

WORKDIR /app

# Cache Maven dependencies separately from application source changes.
COPY pom.xml ./
RUN mvn -B -ntp dependency:go-offline

COPY src ./src
RUN mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre

WORKDIR /app
COPY --from=build /app/target/customer-service-1.0.0.jar ./app.jar

# The application does not need root privileges.
USER 10001:10001

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
