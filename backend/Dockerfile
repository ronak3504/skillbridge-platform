FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -ntp dependency:go-offline
COPY src/main src/main
RUN mvn -B -ntp package -Dmaven.test.skip=true

FROM eclipse-temurin:17-jre-alpine
RUN adduser -D -H app
USER app
COPY --from=build /src/target/skillbridge.jar /app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app.jar"]
