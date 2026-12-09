# HRM — Human Resource Management System

A microservices-based HRM application built with **Spring Boot 3.4** (Java 17) and **React 19** (Vite).

---

## Architecture

```mermaid
graph TB
    subgraph Frontend
        FE[React 19 + Vite<br/>Port 5173]
    end

    subgraph Backend Microservices
        AS[Admin Service<br/>Port 5007]
        ES[Employee Service<br/>Port 5006]
        HS[HR Service<br/>Port 5005]
        US[User Service<br/>Port 5004]
        RS[Recruitment Service<br/>Port 5008]
        CS[Chatbot Service<br/>Port 5009]
    end

    subgraph Database
        DB0[(hrm_db_admin<br/>PostgreSQL)]
        DB1[(hrm_db_employee<br/>PostgreSQL)]
        DB2[(hrm_db_hr<br/>PostgreSQL)]
        DB3[(hrm_db_user<br/>PostgreSQL)]
        DB4[(hrm_db_recruitment<br/>PostgreSQL)]
        DB5[(hrm_db_chatbot<br/>PostgreSQL)]
    end

    FE -->|Admin API| AS
    FE -->|Auth API| US
    FE -->|Employee API| ES
    FE -->|HR API| HS
    US -->|Sync Employee| ES
    FE -->|Recruitment API| RS
    FE -->|Chatbot API| CS
    CS -->|User's JWT| ES
    RS --- DB4
    CS --- DB5

    AS --- DB0
    ES --- DB1
    HS --- DB2
    US --- DB3
```

## Tech Stack

| Layer      | Technology                                    |
|------------|-----------------------------------------------|
| Frontend   | React 19, Vite, Tailwind CSS, React Router 7  |
| Backend    | Spring Boot 3.4, Spring Security, Spring Data JPA |
| Database   | PostgreSQL                                    |
| Auth       | JWT (jjwt 0.11.5)                            |
| Build      | Gradle (Backend), npm (Frontend)              |
| Java       | 17                                            |

## Features

- **Employee Self-Service**: Profile management, attendance (manual + GPS), leave applications
- **HR Management**: Employee CRUD, attendance oversight, leave approvals, department management
- **Admin Panel**: Company management, system users, dashboard statistics
- **Authentication**: JWT-based stateless auth with role-based access control (ADMIN, HR_MANAGER, EMPLOYEE)
- **Audit Logging**: All actions are logged for compliance
- **Notifications**: System notifications for leave approvals/rejections
- **Recruitment**: Job vacancies, candidate applications, CV screening, interview scheduling and emails, interview evaluations, job offers, a public careers page, recruitment roles and permissions, and a recruitment audit log
- **AI Chatbot**: Gemini-powered assistant per role (employee, HR, recruiter, admin) that reads HRM data and runs actions only after user confirmation, with a full audit log (see [Chatbot README](hrm_backend/Chatbot_Backend/README.md))

## Prerequisites

- **Java 17+** (JDK)
- **PostgreSQL 14+**
- **Node.js 18+** and npm
- **Git**

## Quick Start

### 1. Clone & Configure

```bash
git clone <repository-url>
cd HRM

# Copy environment template and fill in your values
cp hrm_backend/.env.example hrm_backend/.env
cp hrm_frontend/.env.example hrm_frontend/.env
```

## Services and Ports

| Service              | Port | Database            | Purpose                                          |
|----------------------|------|---------------------|--------------------------------------------------|
| Frontend (Vite)      | 5173 | —                   | React app                                        |
| User Service         | 5004 | `hrm_db_user`       | Login, users, employee creation                  |
| HR Service           | 5005 | `hrm_db_hr`         | HR management                                    |
| Employee Service     | 5006 | `hrm_db_employee`   | Self-service, attendance, leave                  |
| Admin Service        | 5007 | `hrm_db_admin`      | Company and system administration                |
| Recruitment Service  | 5008 | `hrm_db_recruitment`| Vacancies, applications, interviews, offers      |
| Chatbot Service      | 5009 | `hrm_db_chatbot`    | AI assistant (Gemini) with permission-checked tools |

### 2. Setup Database

```sql
-- Create databases in PostgreSQL
CREATE DATABASE hrm_db_admin;
CREATE DATABASE hrm_db_employee;
CREATE DATABASE hrm_db_hr;
CREATE DATABASE hrm_db_user;
CREATE DATABASE hrm_db_recruitment;
CREATE DATABASE hrm_db_chatbot;
```

### 3. Start Backend Services

```bash
# Admin Service (Port 5007)
cd hrm_backend/Admin_Backend
./gradlew bootRun

# Employee Service (Port 5006) — in another terminal
cd hrm_backend/Employee_Backend
./gradlew bootRun

# HR Service (Port 5005) — in another terminal
cd hrm_backend/HR_Backend
./gradlew bootRun

# User Service (Port 5004) — in another terminal
cd hrm_backend/User_Backend
./gradlew bootRun

# Recruitment Service (Port 5008) — in another terminal
cd hrm_backend/Recruitment_Backend
./gradlew bootRun

# Chatbot Service (Port 5009) — needs GEMINI_API_KEY in hrm_backend/.env
cd hrm_backend/Chatbot_Backend
./gradlew bootRun
```

### 4. Start Frontend

```bash
cd hrm_frontend
npm install
npm run dev
# App runs at http://localhost:5173
```

## Project Structure

```
HRM/
├── hrm_backend/
│   ├── .env                    # Environment variables (git-ignored)
│   ├── .env.example            # Template for env vars
│   ├── Admin_Backend/          # Admin management service
│   │   └── src/main/java/com/airella/hrm/
│   │       ├── config/         # Security, JWT, ModelMapper config
│   │       ├── controller/     # REST API controllers
│   │       ├── dto/            # Data Transfer Objects
│   │       ├── exception/      # Custom exceptions + global handler
│   │       ├── model/          # JPA entities
│   │       ├── repository/     # Spring Data JPA repositories
│   │       └── service/        # Business logic services
│   ├── Employee_Backend/       # Employee self-service
│   │   └── src/main/java/com/airella/hrm/
│   │       ├── config/         # Security, JWT, ModelMapper config
│   │       ├── controller/     # REST API controllers
│   │       ├── dto/            # Data Transfer Objects
│   │       ├── exception/      # Custom exceptions + global handler
│   │       ├── model/          # JPA entities
│   │       ├── repository/     # Spring Data JPA repositories
│   │       └── service/        # Business logic services
│   ├── HR_Backend/             # HR management service
│   └── User_Backend/           # Legacy auth service
│   ├── Recruitment_Backend/    # Recruitment service (vacancies, applications, interviews, offers)
│   │   └── src/main/java/com/airella/hrm/
│   │       ├── config/         # Security, JWT, recruitment permission checks
│   │       ├── controller/     # REST API controllers
│   │       ├── dto/            # Data Transfer Objects
│   │       ├── model/          # JPA entities
│   │       ├── repository/     # Spring Data JPA repositories
│   │       └── service/        # Business logic services
│   └── Chatbot_Backend/        # AI chatbot service (Gemini + HRM tools), see its README
├── hrm_frontend/
│   ├── .env                    # Frontend env vars
│   └── src/
│       ├── Pages/              # Route pages (employee/, hr/, admin/)
│       ├── components/         # Shared components
│       └── services/api.js     # Centralized API client
├── scripts/
│   ├── sql/                    # Database scripts
│   └── powershell/             # Utility scripts
└── docs/                       # Documentation
```

## Environment Variables

See [`.env.example`](hrm_backend/.env.example) for a full list. Key variables:

| Variable                 | Description                    | Default           |
|--------------------------|--------------------------------|--------------------|
| `DB_HOST`                | PostgreSQL host                | `localhost`        |
| `DB_PORT`                | PostgreSQL port                | `5432`             |
| `EMPLOYEE_DB_PASSWORD`   | Employee DB password           | —                  |
| `JWT_SECRET`             | JWT signing secret (min 256b)  | —                  |
| `CORS_ALLOWED_ORIGINS`   | Allowed CORS origins           | `http://localhost:5173` |
| `RECRUITMENT_DB_NAME`    | Recruitment database           | `hrm_db_recruitment` |
| `RECRUITMENT_SERVICE_PORT` | Recruitment service port     | `5008`             |
| `CHATBOT_DB_NAME`        | Chatbot database               | `hrm_db_chatbot`   |
| `GEMINI_API_KEY`         | Google Gemini key (chatbot)    | —                  |

## API Documentation

See [docs/API.md](docs/API.md) for the complete API reference.

## License

Proprietary — Affin HRM
