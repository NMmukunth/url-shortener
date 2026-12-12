# ---------- build stage: has the JDK and Maven ----------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# copy only the files that define dependencies first, so Docker can cache this layer
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
RUN ./mvnw -B -q dependency:go-offline

# now copy the source and build (tests run in CI, not here)
COPY src ./src
RUN ./mvnw -B -q package -DskipTests

# ---------- run stage: only a Java runtime ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN useradd --system --no-create-home appuser
COPY --from=build /app/target/*.jar app.jar
USER appuser

EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]