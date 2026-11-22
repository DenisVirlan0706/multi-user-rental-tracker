FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
COPY sample-data.sql app.db ./
RUN mvn -B clean verify

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=build /build/target/rental-tracker.jar ./rental-tracker.jar
RUN mkdir /data && chown 10001:10001 /data
COPY --chown=10001:10001 app.db /data/app.db
USER 10001:10001
VOLUME ["/data"]
ENTRYPOINT ["java", "-jar", "/app/rental-tracker.jar"]
CMD ["/data/app.db"]
