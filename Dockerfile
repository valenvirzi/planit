# syntax=docker/dockerfile:1

# Production image: compiles the styles, builds the WAR and serves it from a standalone Jetty.
# Everything that changes between environments comes in as a variable at run time
# (docs/deployment.md). Development keeps using DockerfileDev.

FROM node:24-slim AS styles
WORKDIR /workspace
COPY scripts/compile-styles.sh scripts/
COPY src/main src/main
RUN sh scripts/compile-styles.sh /workspace/tailwind.css

FROM maven:3-eclipse-temurin-25 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src/main src/main
COPY --from=styles /workspace/tailwind.css src/main/webapp/resources/css/
# -Pdev turns off Checkstyle, PMD and Prettier: CI already ran them on this commit.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp package -Pdev -Dmaven.test.skip=true \
    && mkdir /war && cd /war && jar -xf /workspace/target/*.war

FROM jetty:12.0-jdk25
RUN java -jar "$JETTY_HOME/start.jar" --add-modules=http,ee10-deploy,ee10-annotations \
    && echo "jetty.httpConfig.sendServerVersion=false" >> "$JETTY_BASE/start.d/server.ini"
# Unpacked on purpose: Jetty would otherwise unzip the WAR on every start.
COPY --from=build --chown=jetty:jetty /war "$JETTY_BASE/app"
COPY --chown=jetty:jetty docker/ROOT.xml "$JETTY_BASE/webapps/ROOT.xml"
# For a small server that sleeps: the quick compiler and the simple collector start sooner and use
# less memory (about 280 MB instead of 450) than the defaults.
ENV JAVA_OPTIONS="-XX:TieredStopAtLevel=1 -XX:+UseSerialGC -XX:MaxRAMPercentage=50"
