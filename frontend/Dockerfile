# =============================================================================
# MindSpace frontend container image
#
# The frontend is a static site: `vite build` produces plain HTML, CSS and JS
# with no server-side rendering. So the runtime stage contains nginx and those
# files, and no Node at all.
#
# That matters for more than size. Node in a production image means a
# JavaScript runtime, npm, and the whole dependency tree sitting there to be
# exploited. None of it is needed to serve static files.
# =============================================================================


# -----------------------------------------------------------------------------
# Stage 1: build the static site.
# -----------------------------------------------------------------------------
FROM node:22.12-alpine AS build

WORKDIR /build

# Same dependency-caching trick as the backend: manifests first, install, then
# source. An ordinary component change then reuses the cached npm install.
#
# `npm ci` rather than `npm install`, because ci installs exactly what
# package-lock.json pins and fails if the lock file disagrees with
# package.json. `npm install` would happily resolve a newer minor version,
# which means the image differs from what was tested.
COPY package.json package-lock.json ./
RUN npm ci

COPY . .

# There is deliberately no VITE_API_BASE_URL build argument here.
#
# The client calls the API with relative paths only ("/api/mood/today", never
# "https://api.example.com/api/mood/today"), so the API is always whatever
# host served the page. nginx below forwards /api to the backend.
#
# That is a design choice worth stating, because the alternative is tempting:
# a VITE_API_BASE_URL that points the browser straight at the API's own
# hostname. It would work, and it would also make every single API call
# cross-origin - preflight requests, a CORS allowlist to keep in step with
# every new environment, and cookies that behave differently in production
# than in development. Relative paths remove that entire category of problem
# instead of configuring it.
#
# Worth knowing in general: Vite bakes VITE_* variables into the bundle at
# BUILD time, so they are readable by anyone who opens the JavaScript. Never
# put a secret in one.

# `npm run build` runs `tsc --noEmit && vite build`, so a type error fails the
# image build. Unlike the backend's tests, this check is fast and cannot be
# flaky, so there is no reason to skip it here.
RUN npm run build


# -----------------------------------------------------------------------------
# Stage 2: serve the static site.
# -----------------------------------------------------------------------------
FROM nginx:1.27-alpine AS runtime

# Our config replaces the default one, which serves nginx's welcome page and
# knows nothing about single-page-app routing.
COPY nginx.conf /etc/nginx/conf.d/default.conf

COPY --from=build /build/dist /usr/share/nginx/html

# nginx's own images already run the worker processes as the unprivileged
# `nginx` user; the master process needs root to bind port 80. Rather than
# rebuild that, we leave nginx's arrangement alone - it is the vendor's
# supported configuration and changing it tends to produce a container that
# cannot write its own pid file.

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=3s --start-period=5s --retries=3 \
  CMD wget --quiet --tries=1 --spider http://127.0.0.1/ || exit 1

# "daemon off" keeps nginx in the foreground. A container whose main process
# daemonises exits immediately, because Docker thinks the work is done.
CMD ["nginx", "-g", "daemon off;"]
