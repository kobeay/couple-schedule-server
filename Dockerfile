FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY . .
RUN sh ./gradlew --no-daemon bootJar

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
EXPOSE 8080

ENTRYPOINT ["sh", "-c", "if [ -f /etc/secrets/truststore.p12.b64 ]; then base64 -d /etc/secrets/truststore.p12.b64 > /app/truststore.p12 || exit 1; fi; exec java -Xms128m -Xmx256m -jar /app/app.jar"]