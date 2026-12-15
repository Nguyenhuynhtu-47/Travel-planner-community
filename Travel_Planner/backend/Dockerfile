# syntax=docker/dockerfile:1
FROM eclipse-temurin:22-jdk-jammy@sha256:d8e6ba486df17bf758888d2b1b608133d1eedca8daf69d3fc6bf78d8be81e07e AS build

WORKDIR /build
ENV MAVEN_OPTS="-Xmx1024m -XX:MaxMetaspaceSize=256m"
COPY pom.xml mvnw ./
COPY .mvn/ .mvn/
RUN sed -i 's/\r$//' mvnw && chmod 0755 mvnw
# Cache dependencies separately from source, including the Wrapper distribution.
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    ./mvnw -B -ntp org.apache.maven.plugins:maven-dependency-plugin:3.10.0:go-offline
COPY src/main/ src/main/
# CI owns test execution; do not compile or execute tests in the image build.
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    ./mvnw -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:22-jre-jammy@sha256:dbcae8b5dd4d63f81739a538ec2c09797735f04a21d814f9071b62f018326043 AS runtime

# CD supplies a unique value per attempt to refresh only the runtime APT layer.
ARG APT_REFRESH=manual
RUN test -n "$APT_REFRESH" \
    && apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get upgrade --yes --no-install-recommends \
    && apt-get install --yes --no-install-recommends ca-certificates curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 app \
    && useradd --uid 10001 --gid 10001 --no-create-home --home-dir /app --shell /usr/sbin/nologin app \
    && install -d -o 10001 -g 10001 -m 0750 /app /run/secrets
WORKDIR /app
COPY --from=build --chown=10001:10001 /build/target/Travel_Planner-*.jar /app/app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
# Spring resolves this pepper alias; no shell expands it or prints the secret.
# Command-line safeguards take precedence over the mounted configuration file.
CMD ["--server.port=8080", "--spring.jpa.hibernate.ddl-auto=validate", "--app.database.bootstrap-enabled=false", "--app.seed.enabled=false", "--app.auth.otp.pepper=${auth.otp.pepper}", "--spring.datasource.hikari.maximum-pool-size=5", "--spring.datasource.hikari.minimum-idle=1", "--server.tomcat.threads.max=50", "--server.tomcat.threads.min-spare=5", "--server.shutdown=graceful", "--spring.lifecycle.timeout-per-shutdown-phase=30s"]
