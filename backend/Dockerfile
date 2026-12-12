FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /build

# POM first so the dependency layer is cached and only re-resolves when it changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src src
# Tests need PostgreSQL and Redis, which are not available during an image build; CI runs them.
RUN mvn -B -DskipTests package

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

RUN addgroup -S souqly && adduser -S souqly -G souqly \
    && mkdir -p /app/data/images && chown -R souqly:souqly /app

COPY --from=build --chown=souqly:souqly /build/target/souqly-api-*.jar app.jar
USER souqly

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
EXPOSE 8080
VOLUME ["/app/data/images"]

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
