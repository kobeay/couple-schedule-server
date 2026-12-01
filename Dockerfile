# 1. Build Stage
FROM eclipse-temurin:21-jdk AS build

WORKDIR /app

COPY . .

RUN sh ./gradlew --no-daemon bootJar

# 2. Runtime Stage
FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=build /app/build/libs/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-Xms128m", "-Xmx256m", "-jar", "app.jar"]