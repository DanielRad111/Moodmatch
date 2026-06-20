# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

MoodMatch is a four-container microservices app (Bachelor's thesis). A CNN detects a user's emotion from a webcam frame; the backend then scores pools of Spotify/TMDB media against that emotion to produce personalized recommendations. The core insight: external APIs are treated as **dumb data pipes** — all emotion-to-content matching happens in-house in `EmotionContentMatrix`, not via API-side filtering.

Services: `frontend` (Next.js), `backend` (Spring Boot, orchestration + scoring), `ai-service` (FastAPI, CNN inference + face embeddings), and PostgreSQL (pgvector-enabled, for ArcFace face embeddings).

## Commands

### Full stack (Docker)
```bash
docker compose up --build -d   # boots postgres, backend, ai-service, frontend, pgadmin
```
Docker ports: frontend `3000`, backend `8080`, ai-service `8000`, postgres `5432`, pgadmin `5050`.

### Backend (Spring Boot, Java 21)
```bash
cd backend
./mvnw spring-boot:run        # local dev — runs on port 8081 (NOT 8080)
./mvnw test                   # all tests
./mvnw test -Dtest=ClassName#methodName   # single test
./mvnw clean package          # build jar
```
**Port gotcha:** local `spring-boot:run` uses **8081** (`application.yml`), Docker uses **8080**. Frontend env must point at whichever is running.

### AI service (FastAPI, Python 3.11)
```bash
cd ai-service
uvicorn app.main:app --reload --port 8000
```
`app/main.py` is the real entrypoint (loads emotion CNN + mounts the InsightFace embedding router). `api.py` is a legacy standalone variant — do not use it. The `.h5` model files are loaded from `app/` at startup; if absent, `/predict` is disabled but the service still boots.

### Frontend (Next.js 15)
```bash
cd frontend
npm run dev      # next dev on :3000
npm run build
npm run lint     # eslint
```

## Architecture

### Recommendation pipeline (the heart of the system)
1. Frontend captures a webcam frame → POSTs to backend.
2. Backend (`AiServiceClient`) forwards the image to ai-service `/predict`, which returns 7-emotion confidences (Angry, Disgust, Fear, Happy, Neutral, Sad, Surprise) from a custom FER-2013 CNN.
3. `RecommendationService` fetches broad media pools via `SpotifyService` / `TmdbService` (under `service/external/`).
4. `EmotionContentMatrix` (`service/EmotionContentMatrix.java`) scores each item. Key formula:
   `effectiveWeight = confidence × emotionWeight + (1 − confidence) × neutralWeight`
   High CNN confidence → emotion-targeted content; low confidence → blended toward neutral/safe. Matrices map each `Emotion` → genre ID → weight (TMDB genres, Spotify genres).
5. **Strategy modes:** "Matching" validates the current emotion; "Regulation" intercepts negative emotions (e.g. SAD) and up-shifts toward HAPPY content.
6. **Guardrails:** temporal filtering windows + greedy diversity (e.g. max one track per artist) to avoid echo chambers.
7. **Feedback loop:** Like/Dislike dynamically shifts matrix weights, personalizing future scores.

When changing matching behavior, edit `EmotionContentMatrix` — not the external API clients.

### Backend layout (`com.moodmatch`)
Standard layered Spring: `controller` → `service` → `repository` (JPA) → `entity`. `service/external/` holds the Spotify/TMDB/AI HTTP clients. Security is stateless JWT (`security/`, `config/`); secret + AI service URL + API keys are injected via env (`application.yml`, defaults are dev-only placeholders). `ddl-auto: update` — Hibernate manages schema, Flyway is disabled.

### Face authentication (in progress on `feat/FaceRecognition`)
A second AI capability beyond emotion: `ai-service/app/face_embedding.py` exposes an InsightFace/ArcFace (`buffalo_l`) router producing face embeddings, stored in pgvector. Backend side: `FaceAuthController` / `FaceAuthService` / `FaceAuthRequest` / `FaceEmbeddingResponse`. `init-pgvector.sql` enables the extension on DB init. Frontend `CameraModal.tsx` drives capture.

### Frontend
Next.js App Router with route groups: `app/(auth)/` (login) and `app/(app)/` (home, recommendations, profile, history). UI is shadcn + Tailwind + lucide. `lib/api.ts` centralizes calls and talks to **two** backends: the Spring backend (`NEXT_PUBLIC_BACKEND_URL`) and the AI service (`NEXT_PUBLIC_API_URL`). Auth state lives in `context/AuthContext.tsx`.

## Configuration
Credentials come from a root `.env` (gitignored): `POSTGRES_*`, `JWT_SECRET`, `SPOTIFY_CLIENT_ID/SECRET`, `TMDB_API_KEY`. Swagger UI: `http://localhost:8080/swagger-ui.html`. AI docs: `http://localhost:8000/docs`.
