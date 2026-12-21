FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
# Security fixes published after the base image was built. pebble is a service manager in the
# Ubuntu base image that the application does not use, and its vulnerabilities would stay in the image.
RUN apt-get update \
    && apt-get upgrade -y --no-install-recommends \
    && rm -rf /var/lib/apt/lists/* /usr/bin/pebble \
    && useradd --system --uid 10001 --no-create-home --shell /usr/sbin/nologin app
WORKDIR /app
COPY --from=build /workspace/target/*.jar app.jar
# A process that is not root cannot change the image or the host if it is broken into
USER 10001
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]