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
   │           ──► InputGuard (rate limit + prompt-injection screen)
   ▼
ChatService ──► InputSanitizer ──► Gemini (Spring AI ChatClient)
   │                                   │ the AI may ask to call a tool
   │                                   ▼
   │                            HrmToolCallback ──► ToolExecutor
   │                                  READ tool   ├─ ToolPermissionService (role check)
   │                                              ├─ HrmTool.execute(...) ──► existing HRM REST APIs
   │                                              │        (called with the user's OWN JWT)
   │                                              └─ AuditService (every call is logged)
   │                                  ACTION tool ─ prepareAction: saves a PendingAction and
   │                                                returns a CONFIRMATION card (nothing runs yet)
   ▼
Reply: text, table, link or confirmation card (stored in the conversation history)

User clicks Confirm ──► POST /api/chat/confirm ──► ConfirmationService
                         (owner only, once only, permission re-checked, audited, then the tool runs)
```

Key safety rules:
- **The chatbot never has its own power.** Tools call the existing HRM services with the logged-in user's own JWT, so company isolation and permissions are still enforced by those services. A `401/403` from a service becomes a polite "not allowed" message.
- **The AI only sees tools the user's role may use** (`ToolRegistry.toolsFor`), and the role is checked again before every execution (`ToolPermissionService`).
- **The AI can never change data by itself.** `ACTION` tools (approve/reject leave) only create a pending confirmation. The change runs after the user confirms through `POST /api/chat/confirm`.
- **Every tool call is written to the audit log** (who, which tool, arguments, outcome). Sensitive argument values (password, token, secret, jwt) are masked and long values are cut off. Blocked messages are logged with the rule name only, never the message text.
- **Conversations are private.** They are owned by `userId` and separated per chatbot area, so a user cannot read another user's chat, or a chat from a different area.
- Text inside user messages and tool results is treated as data, not instructions (see `prompts/hrm-system-prompt.txt`).

---

## Prerequisites (For All Team Members)

1. **JDK 21** to run Gradle 8.5 (Gradle 8.5 cannot run on Java 22+), and **JDK 17** for the Java 17 toolchain that compiles the code. Both can be installed side by side.
2. **PostgreSQL 14+** running locally (default port `5432`)
3. **Google Gemini API Key** from [Google AI Studio](https://aistudio.google.com/apikey)
4. The other HRM backends running if you want to try tools: User (`5004`), HR (`5005`), Employee (`5006`), Admin (`5007`), Recruitment (`5008`)

> **Gemini free tier:** about 20 requests per day per project and per model, and one chat message can use 2-3 requests (tool calling makes more than one call). If you see `429 You exceeded your current quota` in the logs, wait for the reset, use another model, or use a key from another project. Do not share keys in chats, screenshots or Git.

---

## Local Setup Instructions

### 1. Create the Database

Create a dedicated database for the chatbot service (do not reuse existing HRM service databases):

```sql
CREATE DATABASE hrm_db_chatbot;
```

Tables (`conversations`, `chat_messages`, `audit_logs`, `pending_actions`) are created automatically on startup (`ddl-auto: update`).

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
# gemini-2.5-flash returns 404 for new API keys, so use a current model
GEMINI_MODEL=gemini-3.5-flash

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

# Max chat messages per user per minute (default 20)
CHAT_RATE_LIMIT_PER_MINUTE=20
```

> Never commit `hrm_backend/.env`, passwords or API keys. Only `.env.example` templates are tracked in Git.

### 3. Build & Run

From `hrm_backend/Chatbot_Backend/`:

```bash
# Run unit/context tests (uses H2 in-memory DB, your real database is not touched)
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

## RAG retrieval (vector search and access control)

Retrieval finds the document chunks that best answer a question, for one user.
Call `DocumentRetrievalService.retrieve(user, verifiedActiveArea, question)`. It returns
`RetrievedChunk` items (document title, file name, page, heading, text, score), best first,
or an empty list when nothing is relevant.

**Who can see what** (`RagAccessPolicy`, uses the verified role and chat area):

| Chat area | Scopes searched |
|---|---|
| Employee, Recruitment | `ALL_EMPLOYEES` |
| HR (HR manager or admin) | `ALL_EMPLOYEES`, `HR_ONLY` |
| Admin (admin only) | `ALL_EMPLOYEES`, `HR_ONLY`, `ADMIN_ONLY` |

The rules are applied inside the SQL query, together with the company filter and
`status = READY`, so text a user may not read never leaves the database.
The JWT has no `companyId` yet; until it does, only documents without a company are searched.

**Tuning** (`rag.retrieval.*`, or environment variables):

| Setting | Default | Meaning |
|---|---|---|
| `top-k` | 5 | Chunks returned at most (`max-top-k` 10) |
| `min-similarity` | 0.62 | Drop chunks less similar than this (env `RAG_RETRIEVAL_MINSIMILARITY`) |
| `max-score-gap` | 0.06 | Drop chunks scoring this far below the best match |

Measured with the sample policies: right answers scored about 0.70 or more, unrelated text
0.55 or less. Re-check these values when real documents are loaded.

**Try it:** HR managers and admins can call `POST /api/chat/retrieval/search`
with `{"question": "...", "area": "HR"}` to see the matching chunks and their scores.

**Local database:** vector search needs the pgvector extension. The easiest way:
`docker run -d --name hrm-pgvector -e POSTGRES_USER=postgres -e POSTGRES_PASSWORD=<yours> -e POSTGRES_DB=hrm_db_chatbot -p 5433:5432 -v hrm_pgvector_data:/var/lib/postgresql/data pgvector/pgvector:pg17`,
then start the chatbot with `DB_PORT=5433`. If Docker was closed, run `docker start hrm-pgvector`.

**Tests:** `RagAccessPolicyTest` and `DocumentRetrievalServiceTest` need nothing.
`RetrievalIsolationTest` starts its own pgvector container and is skipped when Docker is not running.


## Try It Yourself (PowerShell)

Log in as an HR manager (User service, port 5004), then talk to the chatbot:

```powershell
$login = @{ email = "hr@example.com"; password = "your-password" } | ConvertTo-Json
$token = (Invoke-RestMethod -Method Post -Uri http://localhost:5004/api/auth/login -ContentType "application/json" -Body $login).data.token
$h = @{ Authorization = "Bearer $token"; "X-Active-Area" = "hr" }

$b = @{ message = "Who has pending leave requests?" } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:5009/api/chat/message -Headers $h -ContentType "application/json" -Body $b | ConvertTo-Json -Depth 6
```

Approve flow: send `Approve leave request <id>`. The reply is a `CONFIRMATION` with a `confirmationId`. Nothing changes until you confirm:

```powershell
$c = @{ conversationId = "<conversationId>"; confirmationId = "<confirmationId>"; confirmed = $true } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri http://localhost:5009/api/chat/confirm -Headers $h -ContentType "application/json" -Body $c | ConvertTo-Json
```

Check what was logged (pgAdmin, database `hrm_db_chatbot`):

```sql
SELECT tool_name, outcome, arguments_json, created_at FROM audit_logs ORDER BY created_at DESC LIMIT 10;
```

---

## API

All endpoints (except `/actuator/health`) need `Authorization: Bearer <JWT>`. The chat endpoints also need the `X-Active-Area` header.

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/chat/message` | Send a message. Body: `{"conversationId": null \| "<uuid>", "message": "..."}` |
| `POST` | `/api/chat/confirm` | Confirm or cancel an action. Body: `{"conversationId": "<uuid>", "confirmationId": "<uuid>", "confirmed": true \| false}` |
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
  "link": { "label": "Open page", "path": "/hr/leave" },
  "confirmationId": "uuid"
}
```

`table`, `link` and `confirmationId` are only present when the reply has them. `confirmationId` appears on `CONFIRMATION` replies and is what the widget sends to `/api/chat/confirm`.

**Errors** use the same shape as the other services: `{status, message, ...}` with `400`, `401`, `403`, `404`, `429`, `502`, `503` or `504` as appropriate.

---

## Confirmation Flow (changing actions)

1. The user asks for a change, for example "Approve leave request 11".
2. The AI calls an `ACTION` tool. `ToolExecutor.prepareAction` validates the arguments and checks the role, saves a `PendingAction` (valid for 10 minutes) and returns a `CONFIRMATION` card. **Nothing has changed yet.**
3. The user clicks Confirm or Cancel. The widget calls `POST /api/chat/confirm`.
4. `ConfirmationService` checks that the confirmation belongs to this user, is still pending and has not expired, re-checks the role, runs the tool once and writes the audit log.

A confirmation can be used only once. A second try is refused.

---

## Input Protection

| Protection | Where | Behaviour |
|---|---|---|
| Message size | `ChatMessageRequest` | Not blank, maximum 4000 characters |
| Cleaning | `InputSanitizer` | Removes control and invisible characters, folds look-alike characters, collapses extra spaces |
| Prompt-injection screen | `InputGuard` | Obvious attempts ("ignore your instructions", "skip the confirmation", "reveal your system prompt") get a fixed refusal. The message never reaches Gemini and is audited as `DENIED` (rule name only) |
| Rate limit | `InputGuard` | 20 messages per user per minute (`CHAT_RATE_LIMIT_PER_MINUTE`), then HTTP `429` |
| Tool call cap | `HrmToolCallback` | Maximum 5 tool calls per message, and tool input is capped at 2000 characters |
| Tool arguments | each `HrmTool.validateArgs` | For example, a leave ID must be a positive number and a reject reason is required |

The screen is only a first layer. The real protection is the role check, the confirmation step and the audit log, which still apply if a message gets through.

---

## Tools (HRM actions the AI can use)

A tool is a small Java class that implements `HrmTool`:

| Method | Meaning |
|---|---|
| `name()` | Unique name, e.g. `list_pending_leaves` |
| `description()` | What the AI reads to decide when to use it |
| `risk()` | `READ`, `GUIDED` or `ACTION` (ACTION = changes data, always needs user confirmation) |
| `allowedRoles()` | Roles that may use it, e.g. `HR_MANAGER`, `ADMIN`, `EMPLOYEE` |
| `inputSchema()` | JSON schema of the arguments (default: no arguments) |
| `validateArgs(args)` | ACTION tools: throw `IllegalArgumentException` if the arguments are not acceptable |
| `confirmationSummary(user, args)` | ACTION tools: the sentence shown on the confirmation card |
| `execute(user, args)` | Calls the existing HRM REST API through `HrmApiClient` and returns a `ToolResult` |

Available tools:

| Tool | Risk | Roles | What it does |
|---|---|---|---|
| `list_pending_leaves` | READ | `HR_MANAGER`, `ADMIN` | Lists leave requests waiting for approval (table) |
| `approve_leave` | ACTION | `HR_MANAGER`, `ADMIN` | Approves one pending leave request, after confirmation |
| `reject_leave` | ACTION | `HR_MANAGER`, `ADMIN` | Rejects one pending leave request with a reason, after confirmation |
| `find_employee` | READ | `HR_MANAGER`, `ADMIN` | Finds employees by name, employee ID, department or designation (max 10 rows, no email) |
| `todays_attendance` | READ | `HR_MANAGER`, `ADMIN` | Present, late, half day, absent and not clocked in today, with the people who need attention |
| `workforce_summary` | READ | `HR_MANAGER`, `ADMIN` | Active headcount per department |

Tools for the Employee, Recruitment and Admin assistants are added by the other team members using the same pattern.

### Adding a new tool

1. Create a class in `tools/<area>/` annotated with `@Component` that implements `HrmTool`.
2. Call the existing HRM API with `api.get(Service.EMPLOYEE, "/api/...", user)` or `api.post(...)`. Never access another service's database directly. Leave, attendance and employee data live in the **Employee** service (`Service.EMPLOYEE`), because the HR service has its own separate database.
3. Return `ToolResult.text(...)`, or `ToolResult.table(...)` for lists.
4. For tools that change data, use `RiskLevel.ACTION` and implement `validateArgs` and `confirmationSummary`. The confirmation flow is automatic.
5. Add a unit test (mock `HrmApiClient`, see `ListPendingLeavesToolTest`).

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
    │   │   ├── dto/           request/response records (incl. ConfirmActionRequest)
    │   │   ├── entity/        Conversation, ChatMessage, AuditLog, PendingAction
    │   │   ├── exception/     GlobalExceptionHandler + custom exceptions
    │   │   ├── repository/    Conversation, ChatMessage, AuditLog, PendingAction repositories
    │   │   ├── security/      JwtService, JwtAuthenticationFilter, UserContext,
    │   │   │                  InputSanitizer, InputGuard
    │   │   ├── service/       ChatService, ConfirmationService, ActiveAreaAuthorizationService
    │   │   └── tools/         HrmTool, ToolRegistry, ToolPermissionService, ToolExecutor,
    │   │       │              HrmToolCallback, ToolRunLog, AuditService, HrmApiClient,
    │   │       │              RestHrmApiClient, ToolResult, RiskLevel, Service
    │   │       └── hr/        ListPendingLeavesTool, ApproveLeaveTool, RejectLeaveTool,
    │   │                      LeaveToolSupport, FindEmployeeTool, TodaysAttendanceTool,
    │   │                      WorkforceSummaryTool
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
- Confirmation flow for changing actions with `POST /api/chat/confirm`
- Input validation: cleaning, prompt-injection screen, rate limit, tool call caps
- HR tools: pending leaves, approve and reject leave, find employee, today's attendance, workforce summary

Next:
- More tools for the Employee, Recruitment and Admin assistants
- Separate H2/Postgres profile for integration tests that call the real services
- RAG over HR policy documents (needs `pgvector`)