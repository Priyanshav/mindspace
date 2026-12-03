# =============================================================================
# MindSpace backend container image
#
# Two stages, for one reason: the tools needed to BUILD a Java application are
# much larger than the ones needed to RUN it. Maven plus the full JDK plus the
# downloaded dependency cache is roughly 700 MB. A JRE and one jar is roughly
# 200 MB. Keeping them separate means we ship the small one.
#
# Nothing clever happens here. Read it top to bottom.
# =============================================================================


# -----------------------------------------------------------------------------
# Stage 1: build the jar.
# -----------------------------------------------------------------------------
# Pinned to a specific Maven and JDK version on purpose. "maven:latest" would
# mean the image we build in six months is not the image we tested today, and
# a Java version bump would arrive as a surprise build failure.
FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /build

# Copy ONLY the pom first, then download dependencies, then copy the source.
#
# This looks like a pointless extra step but it is the single biggest build
# speed win available. Docker caches each layer and reuses it when the files
# that produced it have not changed. Source files change on every commit;
# pom.xml changes rarely. Doing it in this order means an ordinary code change
# reuses the cached dependency download instead of re-fetching ~200 MB from
# Maven Central every time.
COPY pom.xml .
RUN mvn -B dependency:go-offline

# Now the source, which is the part that actually changes.
COPY src ./src

# -DskipTests here is deliberate and is NOT "skipping the tests".
#
# Tests run in CI (see .github/workflows/ci.yml), where a failure blocks the
# merge and the output is readable. Running them again inside the image build
# would double the deploy time and, worse, would make a flaky test into a
# failed production deploy. The image is built from a commit that has already
# passed its tests.
RUN mvn -B clean package -DskipTests

# The jar name comes from pom.xml (artifactId + version). Renaming it to a
# fixed name here means the next stage and the entrypoint do not have to know
# the version number, so a version bump does not need a Dockerfile edit.
RUN cp target/mindspace-backend-*.jar /build/app.jar


# -----------------------------------------------------------------------------
# Stage 2: the image we actually ship.
# -----------------------------------------------------------------------------
# A JRE image, not a JDK: the compiler, javadoc tool and debugger are not
# needed at runtime and are just extra attack surface.
FROM eclipse-temurin:21.0.5_11-jre-alpine AS runtime

# Install curl, used only by the health check below. Alpine does not ship it.
RUN apk add --no-cache curl

# Run as a non-root user.
#
# By default a container process is root, and a root process that escapes the
# container is root on the host. This application never needs to write outside
# its own directory or bind a privileged port, so it has no reason to be root.
RUN addgroup -S mindspace && adduser -S mindspace -G mindspace

WORKDIR /app

# --chown so the copied file is owned by the user that will run it, rather
# than being root-owned and merely readable.
COPY --from=build --chown=mindspace:mindspace /build/app.jar /app/app.jar

# The local-filesystem storage provider writes here when object storage is not
# configured. Created and owned up front so the app does not need permission
# to create directories at runtime.
#
# IMPORTANT: this directory is inside the container, so it is DELETED on every
# deploy. That is fine for local development and is exactly why the production
# profile refuses to start without S3 credentials - see
# MediaStorageConfiguration.
RUN mkdir -p /app/local-uploads && chown mindspace:mindspace /app/local-uploads

USER mindspace

# Documentation only. EXPOSE does not publish anything; it records the port
# for humans and for tools that read image metadata.
EXPOSE 8080

# Health check.
#
# Uses the actuator health endpoint, which reports the database and Redis
# connections rather than just "the process is alive". A container that is
# running but cannot reach its database should not receive traffic.
#
# start-period is 40s because Flyway migrations run at startup and a first
# deploy against an empty database is not instant. Without it, the container
# would be killed as unhealthy while it was still doing correct work.
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD curl --fail --silent http://localhost:8080/actuator/health || exit 1

# JVM flags, one line each with the reason:
#
#   MaxRAMPercentage=75
#     Without this the JVM sizes its heap from the HOST's memory, not the
#     container's limit, then gets OOM-killed by the kernel when it grows into
#     a limit it does not know about. 75% leaves room for thread stacks,
#     metaspace and native buffers, which live outside the heap.
#
#   ExitOnOutOfMemoryError
#     The default on heap exhaustion is to throw and stagger on, half-broken,
#     failing requests unpredictably. We would rather die and be restarted by
#     the orchestrator, which is a state the platform already handles.
#
#   -Djava.security.egd=file:/dev/./urandom
#     The JVM's default entropy source can block on a container with little
#     entropy, which shows up as a startup that hangs for a minute with no
#     error. urandom is appropriate here; the actual cryptographic keys come
#     from configuration, not from this.
#   -XX:+UseSerialGC & -XX:TieredStopAtLevel=1
#     Render free instances run on fractional vCPU (0.1 CPU) and 512 MB RAM.
#     Serial GC avoids multi-thread GC contention and C1-only compilation keeps
#     Spring Boot + Flyway cold starts under gateway proxy timeouts.
ENTRYPOINT ["java", \
  "-XX:MaxRAMPercentage=65", \
  "-XX:+UseSerialGC", \
  "-XX:TieredStopAtLevel=1", \
  "-XX:+ExitOnOutOfMemoryError", \
  "-Djava.security.egd=file:/dev/./urandom", \
  "-jar", "/app/app.jar"]
