# Chatbot Backend (`chatbot-service`)

Spring Boot microservice for the AI-powered HRM chatbot. It talks to Google Gemini, keeps conversation history per user and per chatbot area, and lets the AI call HRM actions ("tools") safely on behalf of the logged-in user.

## Tech Stack

| Component | Version / Value |
|---|---|
| Service Name | `chatbot-service` |
| Port | `5009` |
| Java Toolchain | `17` |
| Spring Boot | `3.4.3` |
| Spring AI BOM | `1.1.2` |
| AI Starter | `spring-ai-starter-model-google-genai` (Google Gemini) |
| Auth | JWT (jjwt `0.11.5`), same secret as the other HRM services |
| Database | PostgreSQL (`hrm_db_chatbot`) |
| Build Tool | Gradle (`8.5` wrapper) |
| Packaging | Executable JAR (`bootJar`) |

---

## How It Works

```text
Browser (chat widget)
   │  Authorization: Bearer <user JWT>
   │  X-Active-Area: employee | hr | recruiter | admin
   ▼
ChatController ──► ActiveAreaAuthorizationService (is this user allowed in this area?)
   ▼
ChatService ──► Gemini (Spring AI ChatClient)
   │                 │ the AI may ask to call a tool
   │                 ▼
   │          HrmToolCallback ──► ToolExecutor
   │                                ├─ ToolPermissionService (role check)
   │                                ├─ HrmTool.execute(...) ──► existing HRM REST APIs
   │                                │        (called with the user's OWN JWT)
   │                                └─ AuditService (every call is logged)
   ▼
Reply: text, table, or link  (stored in the conversation history)
```

Key safety rules:
- **The chatbot never has its own power.** Tools call the existing HRM services with the logged-in user's own JWT, so company isolation and permissions are still enforced by those services. A `401/403` from a service becomes a polite "not allowed" message.
- **The AI only sees tools the user's role may use** (`ToolRegistry.toolsFor`), and the role is checked again before every execution (`ToolPermissionService`).
- **Every tool call is written to the audit log** (who, which tool, arguments, outcome). Sensitive argument values (password, token, secret, jwt) are masked and long values are cut off.
- **Conversations are private.** They are owned by `userId` and separated per chatbot area, so a user cannot read another user's chat, or a chat from a different area.
- Text inside user messages and tool results is treated as data, not instructions (see `prompts/hrm-system-prompt.txt`).

---

## Prerequisites (For All Team Members)

1. **JDK 21** to run Gradle 8.5 (Gradle 8.5 cannot run on Java 22+), and **JDK 17** for the Java 17 toolchain that compiles the code. Both can be installed side by side.
2. **PostgreSQL 14+** running locally (default port `5432`)
3. **Google Gemini API Key** from [Google AI Studio](https://aistudio.google.com/apikey)
4. The other HRM backends running if you want to try tools: User (`5004`), HR (`5005`), Employee (`5006`), Admin (`5007`), Recruitment (`5008`)

---

## Local Setup Instructions

### 1. Create the Database

Create a dedicated database for the chatbot service (do not reuse existing HRM service databases):

```sql
CREATE DATABASE hrm_db_chatbot;
```

Tables (`conversations`, `chat_messages`, `audit_logs`) are created automatically on startup (`ddl-auto: update`).

> **Note on PGVector:** PGVector is **not** enabled yet because the `pgvector` PostgreSQL extension is not installed in the current local environment. Once the team installs `pgvector` (or runs a `pgvector/pgvector` container) and agrees on the vector schema setup, `org.springframework.ai:spring-ai-starter-vector-store-pgvector` can be added to `build.gradle`.

### 2. Configure Environment Variables

Like all existing HRM backend services, `Chatbot_Backend` loads environment variables from the shared **`hrm_backend/.env`** file. This is configured in `src/main/resources/.env.properties`:

```properties
directory=../
springdotenv.directory=../
```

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
GEMINI_MODEL=gemini-2.5-flash

# Must be the same secret the User service uses to sign tokens
JWT_SECRET=your-shared-jwt-secret
```

Optional overrides (defaults point to `localhost` ports `5004`–`5008`):

```env
USER_SERVICE_URL=http://localhost:5004
HR_SERVICE_URL=http://localhost:5005
EMPLOYEE_SERVICE_URL=http://localhost:5006
ADMIN_SERVICE_URL=http://localhost:5007
RECRUITMENT_SERVICE_URL=http://localhost:5008
```

> Never commit `hrm_backend/.env`, passwords or API keys. Only `.env.example` templates are tracked in Git.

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

On Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`. If Gradle fails with a Java version error, point `JAVA_HOME` at JDK 21 for that terminal.

### 4. Verify Startup

```bash
curl http://localhost:5009/actuator/health
```

Expected response: `{"status":"UP"}`.

Without a token the chat API must refuse the request:

```bash
curl -i -X POST http://localhost:5009/api/chat/message \
  -H "Content-Type: application/json" -d '{"message":"hi"}'
# → 401 Unauthorized
```

---

## API

All endpoints (except `/actuator/health`) need `Authorization: Bearer <JWT>` and the `X-Active-Area` header.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/chat/message` | Send a message. Body: `{"conversationId": null \| "<uuid>", "message": "..."}` |
| `GET` | `/api/chat/history` | List the user's conversations in the active area |
| `GET` | `/api/chat/history/{id}` | Load one conversation with its messages |
| `DELETE` | `/api/chat/history/{id}` | Delete one conversation |
| `GET` | `/api/chat/suggestions` | Starter suggestions |

**`X-Active-Area`** is one of `employee`, `hr`, `recruiter`, `admin`. The service checks that the JWT role may use that area (for example `hr` needs the `HR_MANAGER` role, `admin` needs `ADMIN`; `recruiter` is verified against the Recruitment service).

**Reply format** (`POST /api/chat/message`):

```json
{
  "conversationId": "uuid",
  "type": "INFORMATION | TABLE | LINK | CONFIRMATION | ERROR",
  "text": "Reply text or a short summary",
  "table": { "columns": ["ID", "Employee"], "rows": [["11", "Kasun Perera"]] },
  "link": { "label": "Open page", "path": "/hr/leave" }
}
```

`table` and `link` are only present when the reply has them. Errors use the same shape as the other services: `{status, message, ...}` with `401`, `403`, `404`, `502`, `503` or `504` as appropriate.

---

## Tools (HRM actions the AI can use)

A tool is a small Java class that implements `HrmTool`:

| Method | Meaning |
|---|---|
| `name()` | Unique name, e.g. `list_pending_leaves` |
| `description()` | What the AI reads to decide when to use it |
| `risk()` | `READ`, `GUIDED` or `ACTION` (ACTION = changes data; will require user confirmation) |
| `allowedRoles()` | Roles that may use it, e.g. `HR_MANAGER`, `ADMIN`, `EMPLOYEE` |
| `inputSchema()` | JSON schema of the arguments (default: no arguments) |
| `execute(user, args)` | Calls the existing HRM REST API through `HrmApiClient` and returns a `ToolResult` |

Available tools:

| Tool | Risk | Roles | What it does |
|---|---|---|---|
| `list_pending_leaves` | READ | `HR_MANAGER`, `ADMIN` | Lists leave requests waiting for approval (as a table) |

### Adding a new tool

1. Create a class in `tools/<area>/` annotated with `@Component` that implements `HrmTool`.
2. Call the existing HRM API with `api.get(Service.HR, "/api/...", user)` or `api.post(...)`. Never access another service's database directly.
3. Return `ToolResult.text(...)`, or `ToolResult.table(...)` for lists.
4. Add a unit test (mock `HrmApiClient`, see `ListPendingLeavesToolTest`).

`ToolRegistry` picks up every `HrmTool` bean automatically. Permission checks, audit logging and error handling are done by `ToolExecutor`, so a tool does not need to repeat them.

---

## Project Structure

```text
hrm_backend/Chatbot_Backend/
├── .dockerignore / .env.example / .gitignore
├── Dockerfile
├── README.md
├── build.gradle / settings.gradle
├── gradlew / gradlew.bat / gradle/wrapper/
└── src/
    ├── main/
    │   ├── java/com/airella/hrm/
    │   │   ├── ChatbotApplication.java
    │   │   ├── config/        SecurityConfig, ChatClientConfig (Gemini ChatClient + system prompt)
    │   │   ├── controller/    ChatController
    │   │   ├── dto/           request/response records
    │   │   ├── entity/        Conversation, ChatMessage, AuditLog
    │   │   ├── exception/     GlobalExceptionHandler + custom exceptions
    │   │   ├── repository/    Conversation, ChatMessage, AuditLog repositories
    │   │   ├── security/      JwtService, JwtAuthenticationFilter, UserContext
    │   │   ├── service/       ChatService, ActiveAreaAuthorizationService
    │   │   └── tools/         HrmTool, ToolRegistry, ToolPermissionService, ToolExecutor,
    │   │                      HrmToolCallback, ToolRunLog, AuditService, HrmApiClient,
    │   │                      RestHrmApiClient, ToolResult, RiskLevel, Service
    │   │       └── hr/        ListPendingLeavesTool
    │   └── resources/
    │       ├── application.yml
    │       ├── .env.properties
    │       └── prompts/hrm-system-prompt.txt
    └── test/
        ├── java/com/airella/hrm/   controller, repository, security, service, tools tests
        └── resources/application.properties
```

---

## Current Scope & Roadmap

Done:
- Gemini chat with persistent, per-user and per-area conversation history
- JWT authentication using the shared secret, plus active-area authorization
- Tool framework: registry, role check, executor, audit log, safe error handling
- First HR tool: `list_pending_leaves`

Next:
- Confirmation flow for changing actions (`ACTION` tools such as approve/reject leave) with `POST /api/chat/confirm`
- Input validation and prompt-injection safeguards for tool arguments
- More tools for the Employee, HR, Recruitment and Admin assistants
- RAG over HR policy documents (needs `pgvector`)
