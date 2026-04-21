# 🧠 MoodMatch

![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)
![Java: 21](https://img.shields.io/badge/Java-21-orange.svg)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.4.3-brightgreen.svg)
![Next.js](https://img.shields.io/badge/Next.js-16.1.1-black.svg)
![FastAPI](https://img.shields.io/badge/FastAPI-0.100+-009688.svg)
![TensorFlow](https://img.shields.io/badge/TensorFlow-2.13+-FF6F00.svg)

**MoodMatch** is a robust, full-stack microservices application developed as a Bachelor's thesis project. Its primary function is to detect a user's current emotional state in real-time using a custom-trained Convolutional Neural Network (CNN) on facial images, and then provide highly personalized music and movie recommendations based on the detected psychometric state.

The recommendation engine leverages a sophisticated **Crossover Blending Pipeline**, intersecting real-time psychological data with explicit user preferences via the Spotify and TMDB APIs.

---

## 🏗️ Architecture overview

The application leverages a modern microservices architecture orchestrated via Docker. It consists of four isolated containers communicating across a custom bridge network (`moodmatch-network`):

1.  **AI Service (`/ai-service`)**: Deep Learning inference and facial detection API (Python/FastAPI).
2.  **Backend (`/backend`)**: Core business logic, secure integrations, and algorithmic blending (Java/Spring Boot 3).
3.  **Frontend (`/frontend`)**: Responsive, dynamic web interface (Next.js/React/TailwindCSS).
4.  **Database**: Persistent relational storage (PostgreSQL 16).

---

## ✨ Key Features

- **Real-Time Facial Emotion Recognition (FER):** Captures webcam frames and detects 7 distinct human emotions (Angry, Disgust, Fear, Happy, Neutral, Sad, Surprise) using a custom TensorFlow/Keras CNN trained on the FER-2013 dataset.
- **Cognitive Regulation Strategy:** Users can opt for "Matching" (validating their current emotion) or "Regulation" (intercepting negative emotions like SAD and actively up-shifting the user to HAPPY content).
- **Parallel Semantic Blending:** Bypasses API limitations by executing independent, randomized queries to Spotify, seamlessly shuffling explicit user taste with psychometric context.
- **Crossover Blending:** Executes aggressive Boolean AND intersections on TMDB to find highly specific niche content (e.g., Action-Comedies) with automatic fallback redundancy.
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

**Access Points:**
- **Frontend App:** `http://localhost:3000`
- **Backend API & Swagger Docs:** `http://localhost:8080/swagger-ui.html`
- **AI Inference API:** `http://localhost:8000/docs`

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
├── frontend/             # Next.js 16 Web Application
│   ├── app/              # App Router pages and layouts
│   └── components/       # React components (WebcamCapture, MediaCarousels)
├── docker-compose.yml    # Root deployment orchestrator
└── .env                  # (Ignored) Secure credentials
```

---

## 📄 License
This project was developed for academic thesis purposes. See the [LICENSE](LICENSE) file for details.
