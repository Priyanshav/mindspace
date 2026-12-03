# MindSpace

A full-stack mental health platform combining daily mood tracking, a moderated supportive community feed, animated guided exercises, a media library, verified psychiatrist discovery & appointment booking, and an AI support assistant.

Built with **Java 21 / Spring Boot 3.4** on the backend, **React 18 / TypeScript / Vite** on the frontend, **PostgreSQL 16** with Flyway migrations for persistence, and **Redis / Valkey** for rate limiting and caching.

**Status: live 24/7 always-on Azure deployment + secondary Render free-tier showcase + complete local stack.** Everything documented below runs always-on in Docker with automatic HTTPS on Azure (`Standard_B1ms`), on Render (`$0` free tier), and locally. See [Not built yet](#not-built-yet) and [LAUNCH_CHECKLIST.md](docs/LAUNCH_CHECKLIST.md) for what remains before opening signups to real patients.

---

## Live Deployment & Links

| Resource | URL | Notes |
| --- | --- | --- |
| **Live Web App (Primary — Always-On)** | https://172.128.34.197.sslip.io | Azure VM (`Standard_B1ms`), Caddy auto-HTTPS + Nginx + Spring Boot + Postgres + Redis — **24/7, zero cold start** |
| **Live Web App (Secondary — Render)** | https://mindspace-web-qz4e.onrender.com | Static React SPA on Render CDN with `/api/*` rewrite & strict CSP |
| **Render Backend API & Swagger** | https://mindspace-api-h1y8.onrender.com/swagger-ui/index.html | Spring Boot 3.4 Docker service (`staging` profile); [health check](https://mindspace-api-h1y8.onrender.com/actuator/health) |
| **GitHub Repository** | https://github.com/Priyanshav/mindspace | Blueprint-synced from `main` via [render.yaml](render.yaml) & [deploy/azure](deploy/azure/docker-compose.azure.yml) |

> **Hosting note:** The primary deployment at **https://172.128.34.197.sslip.io** runs 24/7 with instant response. The secondary Render free-tier services (`plan: free`) spin down after 15 minutes of inactivity and auto-wake on first visit (~2–3 minutes).

### Demo Accounts (Live Showcase & Local Dev)

Seeded automatically by `dev` and `staging` profiles (`classpath:db/demo`). Full details in [TEST_USERS.md](docs/TEST_USERS.md).

| Role | Email | Password | Highlights |
| --- | --- | --- | --- |
| **Member (`USER`)** | `patient@mindspace.local` | `PatientDemo!2026` | Pre-logged mood week, streaks, upcoming confirmed booking |
| **Psychiatrist (`PSYCHIATRIST_VERIFIED`)** | `doctor@mindspace.local` | `DoctorDemo!2026` | Practitioner diary, availability rules, clinical notes |
| **Moderator (`MODERATOR`)** | `moderator@mindspace.local` | `ModeratorDemo!2026` | Content moderation & safety keyword queues |
| **Admin (`SUPER_ADMIN`)** | `admin@mindspace.local` | `AdminDemo!2026` | Practitioner application approval & platform controls |

---

## Screenshots & Frontend Walkthrough

The React + TypeScript frontend (`frontend/`, **26 routes** across public, member, practitioner, and staff views) ships with **6 WCAG AA themes** (`Light`, `Dark`, `Teal calm`, `Lavender dusk`, `Warm sand`, `High contrast`) and reduced-motion-aware Framer Motion transitions (`respectMotion()`).

### 1. Landing Page & Authentication

Public entry at `/` and `/login` with instant access to pricing, privacy disclosures, crisis support helplines (always reachable without signing in), and theme switching before login.

![MindSpace Landing Page](docs/screenshots/landing.png)

![MindSpace Sign-In Screen](docs/screenshots/login.png)

### 2. Dashboard & Weekly Mood Graph

The member home (`/app`) and `/app/mood` track daily 1–5 mood check-ins, active streaks, and a Monday–Sunday weekly chart rendered in the **user's own timezone** (`Asia/Kolkata`, `Europe/Berlin`, etc.). Missed days stay visibly hatched instead of connecting over gaps.

![MindSpace Dashboard and Weekly Mood Graph](docs/screenshots/dashboard.png)

### 3. Community Feed, HD Artwork, Lightbox & Comments

The community feed (`/app/feed`) supports public and follower-scoped posts, anonymous posting, image uploads, likes, nested comments, reporting with instant crisis resource intervention, and a full **photo lightbox modal** combining high-resolution imagery with an inline comment thread.

![MindSpace Community Feed](docs/screenshots/feed.png)

![MindSpace Photo Lightbox and Comments Modal](docs/screenshots/feed-lightbox.png)

### 4. Animated Guided Exercises (12 Practices across 5 Categories)

The exercises library (`/app/exercises`) includes **12 official exercises** spanning `Breathing`, `Grounding`, `Thought work`, `Writing`, and `Meditation` with micro-animated card emblems and an interactive `ExerciseAnimator` inside each modal:
- **Breathing Pacers (`BREATHING`):** `Box breathing` (4-4-4-4 square tracer + orb), `4-7-8 breathing` (4-7-8 concentric breath rings), `Physiological sigh` (double-inhale + long exhale), and `Coherent breathing` (5-5 animated SVG breath wave), all with countdown timers, round counters, and pause/restart controls.
- **Interactive Guided Steps:** `5-4-3-2-1` grounding, `3-3-3 anchor`, timed `Progressive muscle relaxation`, timed `Two-minute body scan`, `Naming the thought`, `Cognitive defusion` (live drifting-thought visualizer), `Three lines before bed`, and `One-minute gratitude note` with optional private completion reflections.

![MindSpace Guided Exercises Library](docs/screenshots/exercises.png)

![MindSpace Interactive Box Breathing Pacer](docs/screenshots/exercise-pacer.png)

### 5. Verified Psychiatrists & Appointment Booking

Members can browse verified practitioners (`/app/psychiatrists`), inspect registration authority details and multi-currency session fees (`INR ₹`, `USD $`), view live open slots on `/app/psychiatrists/:profileId`, and book video appointments backed by exclusion constraints in PostgreSQL (`V11`).

![MindSpace Verified Psychiatrists Directory](docs/screenshots/psychiatrists.png)

### 6. AI Support Assistant

The assistant screen (`/app/assistant`) connects through `AiChatProvider` to either any OpenAI-compatible model endpoint (such as local **Ollama** `qwen3:4b` or **Groq** `llama-3.3-70b-versatile`) or the transparent `MockAiChatProvider` when no API key is configured. Messages are scanned server-side for crisis signals before replying.

![MindSpace AI Support Assistant](docs/screenshots/assistant.png)

### 7. Settings: Profile Avatar Upload, 6 Themes & Self-Service Account Deletion

Members and practitioners can upload or remove profile photos (`/api/users/me/avatar`), switch across all six persistent colour themes, and permanently delete their account with password confirmation (`DELETE /api/users/me`) on `/app/settings`.

![MindSpace Settings Screen](docs/screenshots/settings.png)

---

## Frontend Routes

| Area | Routes | Highlights |
| --- | --- | --- |
| **Public** | `/`, `/pricing`, `/support`, `/terms`, `/privacy`, `/login`, `/signup`, `/forgot-password` | Landing overview, plan tiers, crisis lines, password-reset flow |
| **Member App** | `/app`, `/app/mood`, `/app/feed`, `/app/exercises`, `/app/library`, `/app/assistant`, `/app/psychiatrists`, `/app/psychiatrists/:profileId`, `/app/appointments`, `/app/notifications`, `/app/settings`, `/app/billing` | Mood graph, social feed + lightbox, 12 animated exercises, video/audio library player, AI chat, booking, avatars, themes, account deletion |
| **Practitioner** | `/practice/diary`, `/practice/availability`, `/practice/profile` | Upcoming bookings, AES-256-GCM encrypted clinical notes, weekly schedule rules, avatar & fee profile |
| **Staff** | `/staff/moderation`, `/staff/safety`, `/staff/content`, `/staff/applications` | Flag/report triage, crisis-keyword safety alerts, user media approval, practitioner licence review |

---

## Run Locally

### With Docker Compose

```bash
git clone https://github.com/Priyanshav/mindspace.git && cd mindspace
docker compose up
```

Then open <http://localhost:3000> and sign in as any account in [TEST_USERS.md](docs/TEST_USERS.md). Postgres, Redis, MinIO, the API, and nginx start pre-wired.

### Without Docker (Spring Boot + Vite + Local Postgres/Ollama)

```bash
# 1. Postgres 16 (and optional Redis / Ollama) running locally
createdb mindspace

# 2. Configure .env at repo root (copy .env.example and set local DB/AI values)
#    DotenvLoader automatically loads .env before Spring Boot initializes.

# 3. Backend, on :8080
cd backend
SPRING_PROFILES_ACTIVE=dev mvn spring-boot:run

# 4. Frontend, on :5173
cd frontend
npm install && npm run dev
```

Either `http://localhost:5173` or `http://127.0.0.1:5173` works — the dev CORS allowlist covers both loopback spellings (`:5173` and `:3000`).

---

## Repository Layout

```
mindspace/
├── backend/                Spring Boot 3.4 API (Java 21)
│   ├── src/main/java/com/mindspace/
│   │   ├── DotenvLoader.java   auto-loads .env, normalizes Render postgres:// & host URLs
│   │   ├── common/             errors, AES-GCM crypto, audit log, mail, AI (Ollama/Groq/Mock), video, safety
│   │   ├── security/           JWT, RBAC, 47 granular permission constants
│   │   ├── auth/               signup, sign-in, rotating refresh tokens, password reset
│   │   ├── users/              avatar upload/removal, profile settings, self-service account deletion
│   │   ├── mood/               daily check-ins, timezone-aware weekly graph, sharing
│   │   ├── social/             posts, comments, likes, follows, reports, demo HD media seeder
│   │   ├── moderation/         moderation queue and audit actions
│   │   ├── psychiatrists/      applications, licence verification, profiles & avatars
│   │   ├── appointments/       availability rules, overlap-proof booking, encrypted clinical notes
│   │   ├── exercises/          12 guided exercises, completions, streaks
│   │   ├── content/            video & audio library, playlists, signed URL playback
│   │   ├── chat/               AI support assistant & synchronous crisis detection
│   │   ├── billing/            plans, subscriptions, Stripe + webhook verification + mock mode
│   │   ├── media/              S3/R2, PostgreSQL blob store (staging), and local disk storage with signed URLs
│   │   └── notifications/      unread bell and notification feed
│   ├── src/main/resources/db/
│   │   ├── migration/          25 Flyway migrations (V1–V25) + repeatable permission grants
│   │   └── demo/               demo accounts, HD post artwork, and showcase data (dev/staging only)
│   └── src/test/java/          JUnit 5 tests (DotenvLoaderTest, SignedUrlStorageTest)
├── frontend/               React 18 + TypeScript + Vite client (26 routes)
│   ├── public/boot.js          CSP-safe pre-mount theme loader & service-worker cleanup
│   ├── src/components/exercises/  ExerciseAnimator (breathing pacers + interactive step guides)
│   ├── src/components/ui/         AvatarUpload, Modal, Toast, ThemeSwitcher, Skeleton
│   └── src/pages/                 26 pages across public, member, practitioner, and staff views
├── scripts/
│   ├── api-tests/              end-to-end HTTP API test suite
│   ├── browser/                Playwright checks across 26 screens x 5 roles & all 6 themes
│   ├── check-*.py              CI static checks (contracts, nullability, CSS vars, contrast, env, links)
│   ├── parse-java-dtos.py      validates DTO schemas against OpenAPI
│   └── emit-types.py           generates frontend/src/lib/types.ts from Java records
├── deploy/azure/           Always-on Ubuntu VM compose stack + Caddy auto-HTTPS setup
├── docker-compose.yml      local Docker Compose stack
├── render.yaml             Render Blueprint ($0 free-tier web + API + Postgres + Key-Value)
└── docs/
    ├── screenshots/        10 live frontend screenshots
    ├── SECURITY.md         threat model, crypto, what admins cannot do
    ├── DEPLOYMENT.md       deploying to Render, key generation, webhook setup, rollback
    ├── PRICING.md          plans and feature limit enforcement
    ├── TEST_USERS.md       demo accounts
    └── LAUNCH_CHECKLIST.md blockers before opening real signups
```

---

## Architecture Highlights

### Roles, Permissions & Privacy Boundaries
Five roles (`USER`, `PSYCHIATRIST_PENDING`, `PSYCHIATRIST_VERIFIED`, `MODERATOR`, `SUPER_ADMIN`) bundle **47 fine-grained permissions** checked at every endpoint. By design, `SUPER_ADMIN` holds **zero permissions** to read encrypted clinical notes, mood diaries, or private assistant transcripts. See [SECURITY.md](docs/SECURITY.md).

### Media Storage Across Environments
Behind `MediaStorageProvider`:
- **Production (`prod` with S3/R2):** `S3CompatibleStorageProvider` generates pre-signed object store URLs (`MediaStorageConfiguration` enforces bucket config on boot in `prod`).
- **Always-On VM (`staging` with Caddy HTTPS)** & **Free Render Showcase (`staging` without S3):** `DatabaseStorageProvider` persists uploads and seeded artwork in PostgreSQL (`media_blobs`, `V25`) and serves HMAC-SHA256 signed links via `/api/media/local/...`, keeping deployments simple with zero external object-store cost.
- **Local Dev (`dev` without S3):** `LocalFilesystemStorageProvider` stores files under `./local-uploads` with identical expiring HMAC links.

### Crisis Handling
Posts, comments, and assistant messages are scanned synchronously for crisis language. Any match flags the safety queue and immediately returns verified crisis resources in the same response.

---

## Verification

All static checks, build checks, and runtime suites run in [.github/workflows/ci.yml](.github/workflows/ci.yml):

```bash
# Static checks (no database required)
python3 scripts/check-contract-drift.py
python3 scripts/check-nullable-docs.py
python3 scripts/check-css-variables.py
python3 scripts/check-colour-contrast.py
python3 scripts/check-test-assertions.py
python3 scripts/check-env-documented.py
python3 scripts/check-doc-links.py
python3 scripts/parse-java-dtos.py

# Backend unit tests & Frontend build
cd backend && mvn test
cd ../frontend && npm run build

# Full-stack runtime checks
./scripts/api-tests/run-all.sh
cd frontend && npm run check:screens
cd frontend && npm run check:themes
```

**DTO / TypeScript sync:** `scripts/parse-java-dtos.py && scripts/emit-types.py` regenerates `frontend/src/lib/types.ts` directly from Java records and javadoc nullability comments.

---

## Things Worth Knowing

- **`localhost` vs `127.0.0.1`:** Browsers attach `Origin` headers to same-origin POSTs through Vite's proxy, treating `localhost` and `127.0.0.1` as distinct origins. Local dev allowlists both; production strictly enforces `ALLOWED_ORIGINS`.
- **`FIELD_ENCRYPTION_KEY` is non-rotatable:** Encrypts clinical notes and licence numbers using AES-256-GCM. Losing or changing it makes encrypted clinical text unreadable. See [SECURITY.md](docs/SECURITY.md#key-management).
- **Notifications are polled:** `AppShell.tsx` polls unread counts once per minute rather than keeping persistent WebSockets open.
- **Forward-only schema:** Hibernate runs with `ddl-auto: validate`; Flyway owns every table (`V1`–`V25` + `R__role_permission_grants.sql`).

---

## Not Built Yet

Honest list of gaps before real-patient launch (also tracked in [LAUNCH_CHECKLIST.md](docs/LAUNCH_CHECKLIST.md)):

- **Real SMTP/transactional email:** `LoggingMailProvider` writes verification/reset links to logs rather than sending emails.
- **Automated licence verification & media safety classification:** Practitioner licences and uploaded images rely on human review in `/staff`.
- **Virus scanning & FFmpeg video transcoding:** `virusScanStatus` defaults to `SKIPPED` and `transcodeStatus` stays `PENDING`; uploaded videos stream as uploaded.
- **Direct messaging UI & automated payouts:** Schema tables exist (`V19`, payouts table), while live 1:1 messaging UI and Stripe Connect transfers are unimplemented.
- **Legal review & private Jitsi:** Terms/Privacy pages display draft notices, and video rooms use public `meet.jit.si` rather than self-hosted JWT-authenticated Jitsi.

---

## Documentation

| Document | What is in it |
| --- | --- |
| [SECURITY.md](docs/SECURITY.md) | Threat model, password & token handling, AES-GCM encryption, admin boundaries |
| [DEPLOYMENT.md](docs/DEPLOYMENT.md) | Render Blueprint deployment, key generation, payment webhooks, rollback |
| [PRICING.md](docs/PRICING.md) | Subscription plans, feature limits, and enforcement points |
| [TEST_USERS.md](docs/TEST_USERS.md) | Demo accounts and seeded sample scenarios |
| [LAUNCH_CHECKLIST.md](docs/LAUNCH_CHECKLIST.md) | Production readiness blockers before opening real signups |
| [BUGS_FOUND.md](docs/BUGS_FOUND.md) | Historical bugs caught during development and the checks preventing regressions |

---

## Licence

Not yet chosen. Add one before publishing.
