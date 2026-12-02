# MINDSPACE: A CALM, PRIVACY-FIRST MENTAL WELLNESS PLATFORM

*Daily Mood Tracking, Animated Guided Exercises, Supportive Community Care, and Verified Psychiatrist Appointments*

**A Project Report Submitted**
In Partial Fulfilment of the Requirements for the Degree of Bachelor of Technology
in **Computer Science and Engineering (Cyber Security)**

**Submitted by:**
- **Priyanshu Kumar** (`2301331720041`)
- **Shaswat Tiwari** (`2301331720051`)

**Under the Supervision of:**
**Mr. Harsh Chauhan**, Assistant Professor, Department of CSE (Cyber Security), NIET

**Department of CSE (Cyber Security)**
**School of Computer Science in Emerging Technologies**
**Noida Institute of Engineering and Technology, Greater Noida** *(An Autonomous Institute)*
Affiliated to **Dr. A.P.J. Abdul Kalam Technical University, Lucknow**
**December, 2026**

---

## Declaration

We hereby declare that the project work presented in this report entitled **"MindSpace: A Calm, Privacy-First Mental Wellness Platform"**, submitted to the Department of Computer Science and Engineering (Cyber Security), Noida Institute of Engineering and Technology, Greater Noida (affiliated to Dr. A.P.J. Abdul Kalam Technical University, Lucknow), in partial fulfilment of the requirements for the degree of Bachelor of Technology in Computer Science and Engineering (Cyber Security), is an authentic record of our own original work carried out under the supervision and guidance of **Mr. Harsh Chauhan**.

We confirm that this work has not been submitted previously, in part or in full, to any other university or institution for any degree or diploma. All open-source frameworks, references, and external materials used in building and documenting this platform have been properly acknowledged.

- **Priyanshu Kumar** (`2301331720041`)
- **Shaswat Tiwari** (`2301331720051`)

---

## Certificate

This is to certify that the project report entitled **"MindSpace: A Calm, Privacy-First Mental Wellness Platform"** submitted by **Priyanshu Kumar (`2301331720041`)** and **Shaswat Tiwari (`2301331720051`)** in partial fulfilment of the requirements for the award of the degree of Bachelor of Technology in Computer Science and Engineering (Cyber Security) from Dr. A.P.J. Abdul Kalam Technical University, Lucknow, is a bonafide record of work carried out by them at Noida Institute of Engineering and Technology, Greater Noida, during the academic session **2026–2027**.

| Project Supervisor | Head of Department |
| --- | --- |
| **Mr. Harsh Chauhan** | **Prof. (Dr.) Rashmi Sharma** |
| Assistant Professor, CSE (Cyber Security) | Head of Department, CSE (Cyber Security) |
| NIET, Greater Noida | NIET, Greater Noida |

---

## Acknowledgements

We are deeply grateful to our project supervisor, **Mr. Harsh Chauhan**, Assistant Professor, Department of Computer Science and Engineering (Cyber Security), Noida Institute of Engineering and Technology, Greater Noida. His thoughtful feedback, patience, and practical suggestions helped us shape MindSpace from an early concept into a complete, working, and publicly deployed web platform.

We also express our sincere thanks to **Prof. (Dr.) Rashmi Sharma**, Head of the Department of Computer Science and Engineering (Cyber Security), along with the Deputy Head of Department and faculty coordinators, for providing a supportive academic environment and guiding our milestones throughout the semester.

We thank the leadership of **NIET, Greater Noida** and **Dr. A.P.J. Abdul Kalam Technical University, Lucknow** for encouraging hands-on software engineering projects that solve meaningful everyday problems. We also acknowledge the open-source communities behind Spring Boot, React, TypeScript, Vite, PostgreSQL, Redis, Ollama, Qwen3, and Playwright. Finally, we dedicate our gratitude to our parents and families for their constant encouragement and belief in us.

---

## Abstract

Looking after mental health often feels harder than it should be. People who want a simple space to check in with their feelings, calm down during an anxious moment, talk openly with peers, or book a verified psychiatrist are usually forced to juggle four or five disconnected apps—many of which feel clinical, noisy, expensive, or careless with personal data.

**MindSpace** brings these core tools together in one calm, easy-to-use web platform. Instead of flashing bright streak warnings or hiding behind vague privacy promises, MindSpace is designed to feel gentle and honest from the first screen. A person can log how they feel in a few seconds, see an honest Monday-to-Sunday mood chart (where skipped days stay visible rather than being glossed over), follow **12 animated guided exercises** like Box Breathing and 4-7-8 breathing, share reflections or photos in a moderated community feed, browse a calming audio and video library, talk with an AI support companion, and book sessions with verified psychiatrists.

Privacy is treated as an engineering rule rather than just a policy page. Sensitive clinical notes and practitioner licence numbers are encrypted before reaching the database, and even the top platform administrator does not have permission to read private mood journals, therapy notes, or personal assistant chats. If someone writes a message suggesting they may be in crisis, MindSpace immediately displays real helpline numbers in the same response and alerts a human safety moderator. The entire platform is live on Render at **<https://mindspace-web-qz4e.onrender.com>** alongside an automated suite of contract, contrast, accessibility, API, and browser checks.

**Keywords:** Mental Wellness Platform, Daily Mood Tracking, Guided Breathing Animations, Privacy by Design, Role-Based Access Control, Encrypted Clinical Notes, Crisis Safety Detection, Spring Boot, React, Render Deployment.

---

## Table of Contents

1. [Chapter 1: Introduction](#chapter-1-introduction)
2. [Chapter 2: Background and Related Work](#chapter-2-background-and-related-work)
3. [Chapter 3: Requirements and Feasibility Study](#chapter-3-requirements-and-feasibility-study)
4. [Chapter 4: System Design and How MindSpace Works](#chapter-4-system-design-and-how-mindspace-works)
5. [Chapter 5: Implementation, Visual Tour, and Testing](#chapter-5-implementation-visual-tour-and-testing)
6. [Chapter 6: Conclusion and Future Scope](#chapter-6-conclusion-and-future-scope)
7. [References](#references)
8. [Appendices](#appendices)

---

## List of Abbreviations

| Short Form | Meaning |
| --- | --- |
| AI | Artificial Intelligence |
| API | Application Programming Interface |
| CBT | Cognitive Behavioral Therapy |
| CORS | Cross-Origin Resource Sharing |
| CSP | Content Security Policy |
| DPDPA | Digital Personal Data Protection Act (India, 2023) |
| DTO | Data Transfer Object |
| GDPR | General Data Protection Regulation |
| HIPAA | Health Insurance Portability and Accountability Act |
| JWT | JSON Web Token |
| LLM | Large Language Model |
| RBAC | Role-Based Access Control |
| REST | Representational State Transfer |
| SPA | Single-Page Application |
| WCAG | Web Content Accessibility Guidelines |

---

## Chapter 1: Introduction

Mental well-being affects how people study, work, sleep, and stay connected with the people around them. Yet finding reliable, everyday support online is surprisingly frustrating. When someone is having a difficult evening, they rarely want a complicated medical portal full of forms, nor do they want a noisy social media feed chasing clicks and likes.

Most people end up jumping between separate apps: one app for writing a journal, another timer for breathing exercises, a third website to read experiences from others, and a clinic directory to find a qualified doctor. Each app asks for another account, introduces a different layout, and stores sensitive personal information on someone else's servers.

**MindSpace** was built to bring these essentials into one quiet, respectful place where everything works together naturally.

### 1.1 Everyday Problems MindSpace Addresses

- **Fragmented Support Tools:** Users normally have to install multiple apps for mood journaling, breathing timers, peer communities, and therapist booking.
- **Guilt-Inducing Gamification:** Many wellness apps punish users when they miss a day by resetting a streak or sending nagging notifications. On a bad day, that pressure makes people quit.
- **Fear About Privacy:** People naturally hesitate to write down anxious thoughts or therapy notes if they suspect administrators, advertisers, or third-party AI services can read them.
- **Delayed Help in Crisis:** Standard community forums often rely on slow user reports before anything happens, leaving someone in real distress without immediate helpline information.
- **Heavy Cost & Complex Hosting:** Many modern full-stack projects depend on paid cloud storage or costly servers, making them difficult for students and small teams to keep live.

### 1.2 Objectives of the Project

1. Build a welcoming, uncluttered web application with calm colours, readable typography, and six accessible themes (including Dark and High Contrast).
2. Let members log daily moods in seconds and view an honest weekly chart adjusted to their own local timezone.
3. Provide interactive, **animated guided exercises** across breathing, grounding, thought work, journaling, and meditation so users do not just read plain instructions—they can follow a moving visual guide right on screen.
4. Create a respectful community feed supporting public or anonymous posts, high-definition artwork, photo lightboxes, and supportive comments.
5. Make finding verified psychiatrists simple, showing clear session fees, spoken languages, licence verification status, and overlap-free booking slots.
6. Integrate a privacy-aware AI support companion that works seamlessly with either a local language model (such as Qwen3 on Ollama), a cloud OpenAI-compatible provider, or an honest offline fallback—always paired with instant crisis helpline detection.
7. Protect sensitive health records with field-level encryption, strict role permissions, self-service account deletion, and zero-cost cloud deployment.

### 1.3 Live Links

- **Live Web Application:** <https://mindspace-web-qz4e.onrender.com>
- **Live Backend API:** <https://mindspace-api-h1y8.onrender.com>
- **Interactive API Docs (Swagger UI):** <https://mindspace-api-h1y8.onrender.com/swagger-ui/index.html>
- **Live Health Endpoint:** <https://mindspace-api-h1y8.onrender.com/actuator/health>
- **Source Code:** <https://github.com/Priyanshav/mindspace>

---

## Chapter 2: Background and Related Work

Before writing code, we looked closely at how existing digital mental health apps, social platforms, and telehealth services work—and where they commonly fail users.

### 2.1 Mood Tracking and Honest Visual Feedback

Many mood apps turn daily emotions into streaks and badges. While streaks work well for language-learning games, they often backfire in mental health: someone struggling through a tough week skips two days, opens the app to see a broken streak, feels worse, and closes it. MindSpace keeps tracking gentle: missed days appear clearly as open dashed slots on the weekly graph so users and clinicians can notice real patterns without guilt.

### 2.2 Guided Relaxation and Interactive Pacing

Reading "breathe in for 4 seconds, hold for 4, breathe out for 4" from plain text is hard when your heart is already racing. Visual pacers—an expanding circle, a moving square dot, or a gentle rising wave—give the eyes something steady to follow so the user does not have to count in their head.

### 2.3 Privacy Laws and Sensitive Health Data

Regulations such as India's Digital Personal Data Protection Act (DPDPA 2023), the European GDPR, and healthcare standards like HIPAA emphasize **data minimization** and **strict access control**. Collecting less data, encrypting sensitive clinical notes at rest, and letting users delete their own account directly are essential habits for any software handling personal wellness records.

### 2.4 Gaps in Typical Wellness Apps

| Common Limitation | Existing Apps | How MindSpace Handles It |
| --- | --- | --- |
| Disconnected tools | Separate apps for mood, chat, and doctors | Unified web platform in one calm layout |
| Admin over-reach | Support/admins can often view user records | `SUPER_ADMIN` has zero access to notes, moods, or chats |
| Static exercise text | Plain paragraphs to read while stressed | 12 exercises with live animated pacers and step guides |
| Slow crisis response | Waits for moderator review | Instant helpline display on crisis phrases + safety queue |
| Paid cloud storage needed | Fails to start without S3/R2 bills | PostgreSQL blob storage option runs live at `$0/month` |

---

## Chapter 3: Requirements and Feasibility Study

### 3.1 Who Uses MindSpace (User Roles)

Instead of hardcoding everything around fixed labels, MindSpace groups users into five clear roles backed by **47 specific permissions**:

1. **Member (`USER`):** Tracks daily mood, opens animated exercises, listens to or watches library items, posts and comments in the community feed, chats with the AI assistant, manages profile avatars/themes, books psychiatrist appointments, and can delete their own account.
2. **Psychiatrist Applicant (`PSYCHIATRIST_PENDING`):** Applies to join the platform by submitting registration/licence details and waits for verification; cannot appear in search or accept bookings until approved.
3. **Verified Psychiatrist (`PSYCHIATRIST_VERIFIED`):** Manages weekly availability, sets session fees, keeps a diary of upcoming appointments, writes encrypted clinical notes, and can share wellness posts with verified badges.
4. **Moderator (`MODERATOR`):** Reviews flagged community posts, safety alerts from crisis-keyword matches, and user media uploads for the library.
5. **Platform Owner (`SUPER_ADMIN`):** Reviews practitioner licence applications and manages platform administration—while deliberately blocked by code and database permissions from ever reading private mood diaries, assistant chats, or clinical notes.

### 3.2 Core Functional Features

- **Account & Profile Security:** Sign up, login, rotating refresh tokens, avatar photo upload/removal, 6 persistent colour themes, and self-service account deletion with password confirmation.
- **Mood & Streaks:** One-tap daily check-in (`1` to `5`), optional private reflection note, timezone-aware Monday–Sunday weekly graph, and controlled mood-sharing grants for a booked psychiatrist.
- **Community Feed:** Public and follower-only posts, anonymous posting option, image uploads, likes, nested comments, photo lightbox viewer with inline comments, and post reporting.
- **Guided Exercises:** 12 exercises across 5 categories (`Breathing`, `Grounding`, `Thought work`, `Writing`, `Meditation`) with interactive animations and completion tracking.
- **Media Library:** Tag/type filtering (`Audio` and `Video`) with native accessible players and safe ready-state handling.
- **Psychiatrist Booking:** Verified directory, availability slots, double-booking prevention in Postgres, video session links, and encrypted clinical notes.
- **AI Support Assistant:** Conversational assistant supporting local Ollama (`qwen3:4b`), Groq/OpenAI APIs, or transparent offline fallback, with synchronous crisis detection.

### 3.3 Technology Stack

| Layer | Technology | Role |
| --- | --- | --- |
| Frontend | React 18, TypeScript, Vite, Framer Motion | Clean 26-screen web interface & smooth animations |
| Backend | Java 21, Spring Boot 3.4, Spring Security | REST API, business rules, encryption, RBAC |
| Database | PostgreSQL 16 + Flyway (25 migrations) | Structured records, exclusion constraints, blob storage |
| Cache / Rate Limit | Redis / Valkey | Rate limiting and short-lived caching |
| AI Companion | Ollama (`qwen3:4b`) / OpenAI-compatible / Mock | Supportive chat without locking into one vendor |
| Cloud Hosting | Render Blueprint (Web + API + Postgres + KV) | Zero-cost (`$0`) public hosting with HTTPS & CSP |

### 3.4 Feasibility Summary

- **Technical:** Uses widely proven open-source software (`Java 21`, `React`, `PostgreSQL`) with automated static checks preventing type or theme drift.
- **Economic:** Runs completely on free local development tools (Docker or local Postgres + Ollama) and deploys live on Render's free tier (`$0/month`) using PostgreSQL-backed image persistence instead of paid object buckets.
- **Operational:** Runs cleanly in any modern desktop or mobile browser without requiring users to install mobile apps.

---

## Chapter 4: System Design and How MindSpace Works

MindSpace is structured into four straightforward layers so each part stays easy to understand, test, and maintain:

1. **Web Interface (React + TypeScript):** Displays pages, applies the chosen colour theme immediately before render via `/boot.js`, wraps the app in a protective `ErrorBoundary`, and talks to the backend exclusively through same-origin `/api/*` requests.
2. **Application Server (Spring Boot API):** Checks JWT tokens and user permissions on every request, runs input validation, encrypts private fields, checks messages for crisis keywords, and handles uploads.
3. **Storage & Caching (PostgreSQL + Redis/Valkey):** PostgreSQL holds all permanent records across 25 versioned Flyway migrations, including `media_blobs` (`V25`) so uploaded avatars and demo artwork survive cloud container restarts at zero cost.
4. **AI Companion (`AiChatProvider`):** Reads local `.env` automatically during local runs (`DotenvLoader`) to connect with local Ollama (`qwen3:4b`), uses Groq/OpenAI when a cloud API key is configured, or falls back cleanly to an honest mock assistant when offline.

### Key Architectural Protections

- **Why the Admin Cannot Read Your Diary:** Permissions are assigned explicitly at the database level. No permission exists in the system for `SUPER_ADMIN` to fetch `mood_entries`, `chat_messages`, or `appointment_notes`.
- **Preventing Double Bookings at the Database Level:** PostgreSQL exclusion constraints (`V11`) make overlapping appointments for the same psychiatrist physically impossible—even if two people click "Book" in the exact same millisecond.
- **Encrypted Clinical Notes:** Practitioner notes and licence numbers are encrypted with **AES-256-GCM** using `FIELD_ENCRYPTION_KEY` before saving to Postgres, using a fresh random nonce every time.
- **Same-Origin Images & Strict CSP:** Signed image URLs resolve through `/api/media/local/...` behind an expiring HMAC signature so browsers never hit mixed-content or cross-origin blocks while keeping strict `Content-Security-Policy` headers intact.

---

## Chapter 5: Implementation, Visual Tour, and Testing

Every screen shown below was captured directly from the live deployed platform at **<https://mindspace-web-qz4e.onrender.com>**.

### 5.1 Welcome & Sign-In Experience

The landing page introduces MindSpace calmly without marketing clutter and keeps crisis help lines reachable in one click from the top bar—even before signing in.

![Figure 5.1: MindSpace Public Landing Page](screenshots/landing.png)

![Figure 5.2: MindSpace Sign-In Screen](screenshots/login.png)

### 5.2 Today Dashboard & Honest Weekly Mood Graph

After signing in, members see their greeting, one-tap mood buttons (`Very low` through `Great`), streak summary, upcoming confirmed bookings, and their Monday–Sunday mood graph. Notice how unlogged days stay clearly visible rather than drawing a misleading line across gaps.

![Figure 5.3: Member Dashboard and Weekly Mood Graph](screenshots/dashboard.png)

### 5.3 Community Feed, Photo Lightbox & Interactive Comments

Members and verified psychiatrists share reflections and uplifting artwork. Clicking any post photo opens a full **lightbox modal** displaying the full high-resolution picture alongside its live comments section where users can read and post replies immediately.

![Figure 5.4: Community Feed with Seeded Wellness Artwork](screenshots/feed.png)

![Figure 5.5: Photo Lightbox Modal with Inline Comments](screenshots/feed-lightbox.png)

### 5.4 Animated Guided Exercises (12 Practices)

The **Exercises** screen houses **12 curated practices** spanning Breathing, Thought Work, Grounding, Meditation, and Writing. Every card displays a subtle animated emblem, and clicking an exercise launches an interactive player—such as the **4-4-4-4 Box Pacer** shown below—complete with moving visual cues, countdown timer, round counter, pause/restart buttons, and completion tracking.

![Figure 5.6: Animated Guided Exercises Library](screenshots/exercises.png)

![Figure 5.7: Interactive Box Breathing Pacer Modal](screenshots/exercise-pacer.png)

### 5.5 Verified Psychiatrists & Appointment Directory

Members can inspect each practitioner's background, spoken languages, medical council registration details, and transparent per-session fees before checking open booking slots.

![Figure 5.8: Verified Psychiatrists Directory](screenshots/psychiatrists.png)

### 5.6 AI Support Assistant

The assistant clearly discloses whether it is connected to a live language model or running in offline fallback mode, enforces daily message limits fairly, and provides instant links to human crisis lines right below the input box.

![Figure 5.9: AI Support Assistant Interface](screenshots/assistant.png)

### 5.7 Settings: Profile Photo Upload, Themes & Account Deletion

Users can upload or remove their avatar image (which appears consistently in the top bar, community posts, comments, and psychiatrist listings), switch between six accessible themes, or permanently delete their account cleanly from Settings.

![Figure 5.10: Account Settings, Avatar Upload, and Theme Picker](screenshots/settings.png)

### 5.8 Testing & Verification Results

Rather than relying on manual clicking alone, MindSpace passes automated checks before and after deployment:

| Check | What It Verifies | Observed Result |
| --- | --- | --- |
| Contract Drift (`check-contract-drift.py`) | Permissions, 6 themes, roles, and DTOs agree across Java, SQL, CSS, and TypeScript | **PASS** (47 permissions, 6 themes synced) |
| CSS & Contrast (`check-css-variables.py`, `check-colour-contrast.py`) | No undefined CSS tokens; every colour pair meets WCAG AA across all 6 themes | **PASS** (63 CSS tokens, 162 pairs checked) |
| Documentation & Env (`check-doc-links.py`, `check-env-documented.py`) | Every doc/screenshot link resolves; `.env.example` matches code | **PASS** (39 links, 30 env vars verified) |
| Backend JUnit Tests (`mvn test`) | Render `DATABASE_URL`/hostname normalization & signed PostgreSQL media URL round-trips | **PASS** (4/4 tests passing) |
| Frontend Build (`tsc --noEmit && vite build`) | Strict TypeScript typechecking and production bundle compilation | **PASS** (470 modules, 0 errors) |
| Live Browser E2E Verification (`https://mindspace-web-qz4e.onrender.com`) | Sign-in, feed + lightbox + comments, all 12 animated exercises, psychiatrists, images | **PASS** (0 console, CSP, or 4xx/5xx errors) |

---

## Chapter 6: Conclusion and Future Scope

### 6.1 Summary of What Was Achieved

MindSpace demonstrates that a mental wellness platform can feel warm, calm, and thoughtful while maintaining strong technical engineering underneath. Within one codebase, we integrated daily timezone-aware mood tracking, 12 interactive animated exercises, a moderated social community with HD artwork and comments, verified psychiatrist appointment booking, a privacy-conscious AI companion, and zero-cost cloud deployment on Render.

### 6.2 Practical Lessons Learned

- **Free Cloud Deployments Require Careful Storage & Region Alignment:** Aligning the web service, PostgreSQL database, and Redis cache in the same cloud region (`oregon`) avoids private DNS failures, and persisting uploads inside PostgreSQL (`media_blobs`) keeps photos safe across container restarts without paid cloud buckets.
- **Automated Drift Checks Save Hours:** Small mismatches—like an extra theme name, an undefined CSS variable, or a slightly renamed Java field—are caught in seconds by Python CI checks before they ever reach users.
- **Respecting User Comfort Matters in UI Engineering:** Never autoplaying audio/video, keeping missed mood days free of guilt, and pairing AI chat with immediate crisis helplines make software genuinely supportive rather than stressful.

### 6.3 Future Scope

1. **Audio & Video Library Uploads:** Populate the existing Media Library (`content_items` + playlists) with user-contributed or curated calm music tracks and guided meditation videos.
2. **Real Email Notifications:** Replace `LoggingMailProvider` with an SMTP or transactional email service for real verification and appointment reminders.
3. **Direct Messaging UI:** Build frontend screens on top of the existing direct-messaging schema (`V19`) for member-to-practitioner follow-ups.
4. **Automated Media Moderation & Video Transcoding:** Connect the background worker profile to virus scanning and FFmpeg streaming optimization for large uploads.
5. **Private Clinical Video Rooms:** Replace public `meet.jit.si` rooms with self-hosted, JWT-authenticated video sessions before real clinical launch.

---

## References

1. Spring Boot 3.4 Reference Documentation — <https://docs.spring.io/spring-boot/>
2. React 18 & Framer Motion Documentation — <https://react.dev/>
3. PostgreSQL 16 Official Documentation (Exclusion Constraints & JSONB) — <https://www.postgresql.org/docs/16/>
4. Flyway Database Migrations Documentation — <https://documentation.red-gate.com/fd>
5. Web Content Accessibility Guidelines (WCAG) 2.1, W3C — <https://www.w3.org/TR/WCAG21/>
6. National Institute of Standards and Technology (NIST), AES-GCM Specification (SP 800-38D).
7. Digital Personal Data Protection Act (DPDPA), Government of India, 2023.
8. Render Blueprint Infrastructure-as-Code Documentation — <https://render.com/docs/infrastructure-as-code>

---

## Appendices

### Appendix A: Live URLs & Deployment Commands

- **Live Frontend:** <https://mindspace-web-qz4e.onrender.com>
- **Live Backend:** <https://mindspace-api-h1y8.onrender.com>
- **Local Docker Startup:** `docker compose up` (serves web app at <http://localhost:3000>)
- **Render Blueprint:** Deployed via [render.yaml](../render.yaml) on free-tier PostgreSQL, Valkey, Docker Web Service, and Static Site.

### Appendix B: Related Project Documentation

- [SECURITY.md](SECURITY.md) — Encryption, RBAC permissions, and safety guarantees
- [DEPLOYMENT.md](DEPLOYMENT.md) — Step-by-step cloud deployment & webhook guide
- [TEST_USERS.md](TEST_USERS.md) — Demo login accounts for every user role
- [LAUNCH_CHECKLIST.md](LAUNCH_CHECKLIST.md) — Production clinical & legal readiness checklist
- [PRICING.md](PRICING.md) — Subscription plans and usage limit rules
- [BUGS_FOUND.md](BUGS_FOUND.md) — Historical bugs resolved and regression checks added
