# Chatbot Backend (`chatbot-service`)

Common Spring Boot foundation for the AI-Powered HRM Chatbot microservice.

## Tech Stack

| Component | Version / Value |
|---|---|
| Service Name | `chatbot-service` |
| Port | `5009` |
| Java Toolchain | `17` |
| Spring Boot | `3.4.3` |
| Spring AI BOM | `1.1.2` |
| AI Starter | `spring-ai-starter-model-google-genai` (Google Gemini) |
| Database | PostgreSQL (`hrm_db_chatbot`) |
| Build Tool | Gradle (`8.5` wrapper) |
| Packaging | Executable JAR (`bootJar`) |

---

## Prerequisites (For All Team Members)

1. **Java 17+** (JDK 17 or newer; Gradle toolchain compiles targeting Java 17)
2. **PostgreSQL 14+** running locally (default port `5432`)
3. **Google Gemini API Key** from [Google AI Studio](https://aistudio.google.com/apikey)

---

## Local Setup Instructions

### 1. Create the Database

Create a dedicated database for the chatbot service (do not reuse existing HRM service databases):

```sql
CREATE DATABASE hrm_db_chatbot;
```

> **Note on PGVector:** PGVector is **not** enabled yet because the `pgvector` PostgreSQL extension is not installed in the current local environment. Once the team installs `pgvector` (or runs a `pgvector/pgvector` container) and agrees on the vector schema setup, `org.springframework.ai:spring-ai-starter-vector-store-pgvector` can be added to `build.gradle`.

### 2. Configure Environment Variables

Like all existing HRM backend services (`Admin_Backend`, `Employee_Backend`, `HR_Backend`, `Recruitment_Backend`, `User_Backend`), `Chatbot_Backend` loads environment variables from the shared **`hrm_backend/.env`** file (configured in `src/main/resources/.env.properties` with `directory=../`).

If you have not already created `hrm_backend/.env`, copy the shared template:

```bash
cd hrm_backend
cp .env.example .env
```

Ensure the following variables are set in `hrm_backend/.env`:

```env
DB_HOST=localhost
DB_PORT=5432

CHATBOT_DB_NAME=hrm_db_chatbot
CHATBOT_DB_USERNAME=postgres
CHATBOT_DB_PASSWORD=your-postgres-password
CHATBOT_SERVICE_PORT=5009

GEMINI_API_KEY=your-google-ai-studio-api-key
GEMINI_MODEL=gemini-3.5-flash
```

> Never commit `hrm_backend/.env`. Only `.env.example` templates are tracked in Git.

### 3. Build & Run

From `hrm_backend/Chatbot_Backend/`:

```bash
# Run unit/context tests (uses H2 in-memory DB)
./gradlew test

# Build executable JAR
./gradlew bootJar

# Start the microservice on port 5009 (requires PostgreSQL running with hrm_db_chatbot)
./gradlew bootRun
```

On Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`.

### 4. Verify Startup

Once running with PostgreSQL connected, check the Actuator health endpoint:

```bash
curl http://localhost:5009/actuator/health
```

Expected response: `{"status":"UP"}`.

---

## Project Structure

```text
hrm_backend/Chatbot_Backend/
├── .dockerignore
├── .env.example
├── .gitignore
├── Dockerfile
├── README.md
├── build.gradle
├── settings.gradle
├── gradlew / gradlew.bat
├── gradle/wrapper/
└── src/
    ├── main/
    │   ├── java/com/airella/hrm/
    │   │   ├── ChatbotApplication.java
    │   │   └── config/
    │   │       └── SecurityConfig.java
    │   └── resources/
    │       └── application.yml
    └── test/
        ├── java/com/airella/hrm/
        │   └── ChatbotApplicationTests.java
        └── resources/
            └── application.properties
```

---

## Current Scope

This branch (`feature/ai-chatbot`) initializes **only the shared foundation**:
- Spring Boot + Spring AI (Google Gemini) + PostgreSQL + Security baseline
- Environment configuration template and setup documentation

Conversation endpoints, RAG/PGVector pipelines, JWT forwarding, and HRM workflow integrations will be built on top of this foundation in subsequent milestones.
