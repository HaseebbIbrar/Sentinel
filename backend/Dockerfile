# Build and run the Sentinel backend in a container (used by Render or any Docker host).
# Stage 1: compile the jar with Gradle.
FROM gradle:8.14.3-jdk21 AS build
WORKDIR /src
COPY settings.gradle build.gradle ./
RUN gradle --no-daemon dependencies > /dev/null 2>&1 || true
COPY src ./src
RUN gradle --no-daemon bootJar -x test && cp build/libs/*.jar /src/app.jar

# Stage 2: a small Java 21 runtime image with just the jar.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/app.jar app.jar
# Free hosting plans give about 512 MB of memory: keep the heap inside it.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC"
EXPOSE 8081
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
