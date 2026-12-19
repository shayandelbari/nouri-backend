# Recipe for the backend's container image: the app plus the exact Java it needs, so the host only has to run it.
# Two stages: the first one compiles, the second one runs. Only the second becomes the final image,
# so it carries no source code, Maven or compiler.

# ---------- 1. Build: source code -> one runnable jar ----------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /build

# Dependencies first, in their own layer. Docker can reuse it while pom.xml is unchanged,
# so a normal code change doesn't download every library again.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B -q dependency:go-offline

# Tests are skipped here: run them before pushing (./mvnw test).
COPY src src
RUN ./mvnw -B -q package -DskipTests

# ---------- 2. Run: only Java (no compiler) and the jar ----------
FROM eclipse-temurin:25-jre
WORKDIR /app

# Don't run as root: if someone breaks into the app, they get an account with few rights.
RUN useradd --system --no-create-home nouri
COPY --from=build /build/target/*.jar app.jar
USER nouri

# Memory settings for a small server (512 MB). Java reads this variable by itself,
# and the host can override it with its own JAVA_TOOL_OPTIONS.
#   MaxRAMPercentage=50     the heap (our objects) gets at most half; Java itself needs the rest
#   UseSerialGC             the garbage collector that uses the least memory
#   TieredStopAtLevel=1     lighter compilation: faster start and less memory, lower top speed
#   ExitOnOutOfMemoryError  stop when out of memory, so the host restarts the app instead of it hanging
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:+ExitOnOutOfMemoryError"

# The port Spring Boot listens on (its default).
EXPOSE 8080

# No secrets in the image. The host provides them when the app starts:
#   /app/secrets/firebase-service-account.json  (a file)
#   GOOGLE_MAPS_API_KEY, STRIPE_SECRET_KEY, STRIPE_WEBHOOK_SECRET  (environment variables)
ENTRYPOINT ["java", "-jar", "app.jar"]
