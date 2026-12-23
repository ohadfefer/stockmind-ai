# syntax=docker/dockerfile:1

# ---- build: compile the jar and split it into layers -------------------------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app

# Dependencies first, so a source change doesn't download them again.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B -q dependency:go-offline

COPY src src
# Tests run before the image is built (locally and in CI), not inside it.
RUN ./mvnw -B -q package -DskipTests \
 && java -Djarmode=tools -jar target/auth-service.jar extract --layers --destination extracted

# ---- runtime: JRE only -------------------------------------------------------
FROM eclipse-temurin:25-jre
WORKDIR /app

RUN groupadd --system --gid 1001 app \
 && useradd --system --uid 1001 --gid app app

# Least to most often changed, so a deploy usually uploads only the last layer.
COPY --from=build /app/extracted/dependencies/ ./
COPY --from=build /app/extracted/spring-boot-loader/ ./
COPY --from=build /app/extracted/snapshot-dependencies/ ./
COPY --from=build /app/extracted/application/ ./

USER app
EXPOSE 8081

# Sized for a 512 MB machine: half for the heap, the rest for metaspace, threads and
# buffers. On running out of memory, exit and let the host restart the process.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50 -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError"

CMD ["java", "-jar", "auth-service.jar"]
