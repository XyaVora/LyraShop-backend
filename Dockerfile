FROM eclipse-temurin:21-jdk-alpine@sha256:c07bb82e004a166b5d3d63b84ad70e2e822f228505e2e0c0b8dfdc2890d22f13 AS build

WORKDIR /workspace

COPY gradle/ gradle/
COPY gradlew gradlew.bat settings.gradle build.gradle gradle.properties ./
RUN chmod +x gradlew

COPY src/ src/
RUN ./gradlew --no-daemon bootJar -x test \
    && test -f build/libs/app.jar \
    && cp build/libs/app.jar /workspace/app.jar

FROM eclipse-temurin:21-jre-alpine@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70 AS runtime

RUN addgroup -S -g 10001 lyrashop \
    && adduser -S -D -H -u 10001 -G lyrashop lyrashop

WORKDIR /app

COPY --from=build --chown=10001:10001 /workspace/app.jar /app/app.jar
RUN mkdir -p /app/uploads && chown 10001:10001 /app/uploads

USER 10001:10001

EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/app.jar"]
