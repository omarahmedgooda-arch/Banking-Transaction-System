# Runs the ready-made, tested jar (release/ershein.jar). The web app is already inside it.
FROM eclipse-temurin:21-jre

WORKDIR /app
COPY release/ershein.jar /app/ershein.jar

# Hosts set PORT. The database goes in /data: mount a persistent disk there to keep customers between restarts.
ENV ERSHEIN_DB=jdbc:sqlite:/data/ershein.db \
    ERSHEIN_DEMO_DATA=true \
    JAVA_TOOL_OPTIONS="-Xmx256m -Xss512k -XX:+UseSerialGC -XX:MaxMetaspaceSize=96m --enable-native-access=ALL-UNNAMED"
RUN mkdir -p /data
EXPOSE 7070

ENTRYPOINT ["java", "-jar", "/app/ershein.jar"]
