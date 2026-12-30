# ---- build stage ----
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app

ARG GIT_BRANCH=unknown
ARG GIT_COMMIT=unknown
ARG GIT_COMMIT_TIME=unknown

# Better caching
COPY pom.xml .
COPY src ./src

# If your CI already runs verify, consider `clean package -DskipTests` instead.
RUN mvn -B -ntp clean verify \
    "-Dgit.branch=${GIT_BRANCH:-unknown}" \
    "-Dgit.commit.id.abbrev=${GIT_COMMIT:-unknown}" \
    "-Dgit.commit.time=${GIT_COMMIT_TIME:-unknown}"

# ---- runtime stage ----
FROM eclipse-temurin:21-jre
WORKDIR /app

COPY --from=build /app/target/*.jar app.jar

# Run as non-root
RUN useradd -r -u 1001 appuser
USER 1001

EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=20s --retries=3 \
CMD curl -fsS ``http://localhost:8080/actuator/``health | grep -q '"status":"UP"' || exit 1

ENTRYPOINT ["java","-jar","/app/app.jar"]
