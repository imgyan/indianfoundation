# Build the existing Spring Boot application with Java 17.
FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests clean package

# Run the packaged application in a smaller Java 17 runtime image.
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN mkdir -p /app/uploads/expenses && chown -R 10001:10001 /app
COPY --from=build /app/target/*.jar /app/app.jar
USER 10001:10001
EXPOSE 8888
VOLUME ["/app/uploads"]
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
