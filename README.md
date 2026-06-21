# 🧠 MoodMatch

![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)
![Java: 21](https://img.shields.io/badge/Java-21-orange.svg)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.4.3-brightgreen.svg)
![Next.js](https://img.shields.io/badge/Next.js-15.0.0-black.svg)
![FastAPI](https://img.shields.io/badge/FastAPI-0.100+-009688.svg)
![TensorFlow](https://img.shields.io/badge/TensorFlow-2.13+-FF6F00.svg)

**MoodMatch** is a robust, full-stack microservices application developed as a Bachelor's thesis project. Its primary function is to detect a user's current emotional state in real-time using a custom-trained Convolutional Neural Network (CNN) on facial images, and then provide highly personalized music and movie recommendations based on the detected psychometric state.

The recommendation engine leverages a sophisticated **Emotion Content Matrix**, calculating mathematical affinities between real-time psychological data, explicit user preferences, and media metadata retrieved via the Spotify and TMDB APIs.

---

## 🏗️ Architecture Overview

The application utilizes a modern microservices architecture orchestrated via Docker. It consists of four isolated containers communicating across a custom bridge network (`moodmatch-network`):

1.  **AI Service (`/ai-service`)**: Deep Learning inference and facial detection API (Python/FastAPI, TensorFlow, OpenCV).
2.  **Backend (`/backend`)**: Core business logic, secure integrations, and algorithmic scoring pipeline (Java/Spring Boot 3).
3.  **Frontend (`/frontend`)**: A premium, "Stripe-inspired" desktop-first web interface featuring glassmorphism and modern aesthetics (Next.js/React/TailwindCSS).
4.  **Database**: Persistent relational storage for user profiles, histories, and algorithmic feedback data (PostgreSQL 16).

---

## ✨ Key Technical Features

- **Real-Time Facial Emotion Recognition (FER):** Captures webcam frames and detects 7 distinct human emotions (Angry, Disgust, Fear, Happy, Neutral, Sad, Surprise) using a custom TensorFlow/Keras CNN trained on the FER-2013 dataset.
- **Emotion Content Matrix:** Instead of relying on external APIs for filtering, MoodMatch fetches broad pools of media and scores them internally. A complex weight matrix computes compatibility scores (0.0 to 1.0) by blending the CNN's emotion confidence with specific music/movie genres.
- **Adaptive Feedback Loop:** The system learns from user interactions. Clicking "Like" or "Dislike" on a recommendation dynamically shifts the mathematical weights in the Emotion Matrix in real-time, personalizing the algorithm to individual tastes.
- **Cognitive Regulation Strategy:** Users can opt for "Matching" (validating their current emotion) or "Regulation" (intercepting negative emotions like SAD and actively up-shifting the user to HAPPY content).
- **Anti-Fatigue Guardrails:** Enforces strict temporal filtering windows and greedy diversity constraints (e.g., maximum one track per artist) to prevent recommendation echo chambers.
- **Stateless Security:** Fully secured via Spring Security and JSON Web Tokens (JWT).

---

## 🚀 Installation & Running Locally

### Prerequisites
- [Docker](https://www.docker.com/products/docker-desktop) and Docker Compose
- Spotify Developer API Credentials
- TMDB Developer API Key

### 1. Clone the repository
```bash
git clone https://github.com/your-username/MoodMatch.git
cd MoodMatch
```

### 2. Environment Configuration
Create a `.env` file in the root directory and populate it with your secure credentials:

```env
# Database
POSTGRES_USER=your_db_user
POSTGRES_PASSWORD=your_db_password
POSTGRES_DB=moodmatch

# Backend Security
JWT_SECRET=generate_a_very_long_secure_random_string_here

# Third-Party APIs
SPOTIFY_CLIENT_ID=your_spotify_client_id
SPOTIFY_CLIENT_SECRET=your_spotify_client_secret
TMDB_API_KEY=your_tmdb_read_access_token
```

### 3. Build and Deploy
The entire microservices ecosystem can be booted with a single command:

```bash
docker compose up --build -d
```

**Access Points (Docker):**
- **Frontend App:** `http://localhost:3000`
- **Backend API & Swagger Docs:** `http://localhost:8080/swagger-ui.html`
- **AI Inference API:** `http://localhost:8000/docs`

> **Local dev note:** When running the backend with `./mvnw spring-boot:run` outside Docker, it starts on port **8081** (configured in `application.yml`). The `frontend/.env.local` is set to `http://localhost:8081` for this case. Docker Compose uses port **8080**.
>
> **`JWT_SECRET` for local runs:** `application.yml` reads the signing key from the `JWT_SECRET` environment variable with **no fallback** — the app fails fast at startup if it is missing (Docker loads it automatically from `.env`). When running outside Docker, export it into your shell first, e.g.:
> ```bash
> export JWT_SECRET=$(grep '^JWT_SECRET=' .env | cut -d= -f2-)
> cd backend && ./mvnw spring-boot:run
> ```

---

## 📂 Repository Structure

```text
MoodMatch/
├── ai-service/           # Python/FastAPI microservice for CNN inference
│   ├── app/              # Model loaders and OpenCV extraction
│   └── api.py            # Uvicorn entry point
├── backend/              # Java/Spring Boot orchestration microservice
│   ├── src/main/java     # Core architecture (Controllers, Services, JWT)
│   └── src/main/resources# Application YAML properties
├── frontend/             # Next.js 15 Web Application
│   ├── app/              # App Router pages and layouts
│   └── components/       # Premium React components (Glassmorphism UI)
├── docker-compose.yml    # Root deployment orchestrator
└── .env                  # (Ignored) Secure credentials
```

---

## 📄 License
This project was developed for academic thesis purposes. See the [LICENSE](LICENSE) file for details.
