# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
COPY src src
RUN --mount=type=secret,id=GITHUB_ACTOR,env=GITHUB_ACTOR,required=true \
    --mount=type=secret,id=GITHUB_TOKEN,env=GITHUB_TOKEN,required=true \
    ./gradlew --no-daemon bootJar -x test

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 1001 app
USER app
WORKDIR /app
COPY --from=build /workspace/build/libs/app.jar app.jar
EXPOSE TEMPLATE_PORT
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
