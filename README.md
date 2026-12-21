<div align="center">

# ⚡ AutoFlow AI

### Intelligent Workflow Automation Platform

*Describe a workflow in plain English. AI builds it. You approve it. It runs.*

![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3.5-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-18-61DAFB?style=for-the-badge&logo=react&logoColor=black)
![MongoDB](https://img.shields.io/badge/MongoDB-7-47A248?style=for-the-badge&logo=mongodb&logoColor=white)
![Kafka](https://img.shields.io/badge/Apache_Kafka-3.8-231F20?style=for-the-badge&logo=apachekafka&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-7-DC382D?style=for-the-badge&logo=redis&logoColor=white)
![Ollama](https://img.shields.io/badge/Ollama-Local_AI-7C3AED?style=for-the-badge)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)

</div>

---

## ✨ What is AutoFlow AI?

AutoFlow AI is a lightweight, **n8n-style automation platform** with **AI-powered workflow generation**. Instead of wiring nodes by hand, you type what you want:

> *"Summarize incoming customer feedback and generate a reply."*

and get a validated, ready-to-edit workflow:

```
Trigger  →  Fetch Feedback  →  AI Summary  →  Generate Reply  →  👤 User Approval  →  Send Reply
```

Everything runs on **free, open-source tech** and a **local LLM (Ollama)**, so no paid API key is needed.

---

## 🚀 Features

| | Feature | Details |
|---|---|---|
| 🤖 | **AI workflow generator** | Natural language → structured JSON → validated against a strict node schema (auto-retries on invalid output) |
| 🧩 | **Visual builder** | Drag-and-drop editor built on React Flow, with a live config panel |
| ⚡ | **Async execution** | Kafka-backed job queue with a dedicated workflow engine |
| 🔁 | **Retries** | Per-node retries with exponential backoff |
| 🙋 | **Human approval** | Workflows pause for approval before sensitive actions, then resume from saved state |
| 📡 | **Live logs** | Real-time execution logs over authenticated WebSocket (STOMP) |
| 🗂️ | **Execution history** | Full run history with node outputs and a snapshot of the workflow that ran |
| 🔐 | **Secure by design** | JWT auth, per-user ownership, SSRF protection, no arbitrary code execution |
| 🧠 | **Controlled AI agent** | Tool calling limited to four whitelisted, user-scoped tools |
| 🧱 | **Redis** | Distributed locks, AI response caching, schedule de-duplication |

---

## 🏗️ Architecture

```mermaid
flowchart LR
    UI["React + React Flow"] -->|"REST + JWT"| API["Spring Boot API"]
    API --> DB[("MongoDB")]
    API -->|"queue execution"| K[["Kafka"]]
    K --> ENG["Workflow Engine"]
    ENG <--> R[("Redis")]
    ENG --> AI["Ollama (Spring AI)"]
    ENG --> DB
    ENG -->|"logs and status"| WS["WebSocket / STOMP"]
    WS --> UI
```

**Execution flow:** run / webhook / schedule → execution is stored with a workflow snapshot → job published to Kafka → engine consumes it → nodes run breadth-first, state saved after every node → approval pauses the run until a human decides.

**Design:** modular monolith with clean layers (`controller → service → repository → model`) plus `dto`, `security`, `ai`, `engine`, `exception`, `config`.

---

## 🧩 Node Types

| Type | Purpose |
|---|---|
| `MANUAL_TRIGGER` | Start on demand |
| `WEBHOOK_TRIGGER` | Start when an HTTP POST hits a secret URL |
| `SCHEDULE_TRIGGER` | Start on a cron schedule (6 fields, e.g. `0 0 9 * * *`) |
| `HTTP_REQUEST` | Call any public API (GET / POST / PUT / PATCH / DELETE) |
| `EMAIL_DRAFT` | Produce an email draft (nothing is ever sent) |
| `AI_TEXT` | Generate text with the local LLM |
| `AI_SUMMARIZE` | Summarize text (paragraph or bullets) |
| `TRANSFORM` | Build new data from templates |
| `CONDITION` | If / else with `true` and `false` branches |
| `APPROVAL` | Pause and wait for human approval |

**Templates:** `{{trigger.field}}`, `{{nodes.<nodeId>.field}}` and filters `json | upper | lower | trim`.
Only upstream nodes can be referenced. Templates are read-only lookups, never executed as code.

---

## 🛡️ Security

- **JWT** authentication with BCrypt password hashing
- **Ownership checks** on every workflow and execution query
- **Validated workflows only:** one trigger, supported nodes only, tree-shaped graph, valid configs
- **Mandatory approval:** any non-GET HTTP request must come after an `APPROVAL` node
- **SSRF guard:** HTTP nodes cannot reach loopback, private or link-local addresses
- **AI is sandboxed:** the model only returns JSON; its output is validated and never executed. Agent tools are whitelisted and cannot approve, edit or delete anything
- **WebSocket auth:** STOMP connections need a JWT, and users can only subscribe to their own executions
- **Secrets via environment variables**, never committed

---

## 🧰 Tech Stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 3.3.5, Spring Security, Spring Data MongoDB, Spring Kafka, Spring WebSocket |
| AI | Spring AI + Ollama (`llama3.2`) |
| Data | MongoDB, Redis |
| Messaging | Apache Kafka (KRaft) |
| Frontend | React 18, Vite, Tailwind CSS, React Flow, Axios, STOMP.js |
| DevOps | Docker, Docker Compose, Maven |

---

## ⚙️ Getting Started

### Prerequisites
Docker Desktop, Java 21, Node 20+ (Node 22 recommended), Maven.

### Option 1: Everything in Docker

```powershell
Copy-Item .env.example .env        # then set JWT_SECRET (min 32 characters)
docker compose up -d --build
```

Open **http://localhost:5173**

### Option 2: Local development

```powershell
# 1. Infrastructure
docker compose up -d redis kafka ollama

# 2. Pull the AI model (one time, ~2 GB)
docker compose exec ollama ollama pull llama3.2

# 3. Backend (http://localhost:8080)
$env:JWT_SECRET = "a-long-random-secret-of-at-least-32-characters"
cd backend
mvn spring-boot:run

# 4. Frontend (http://localhost:5173)
cd ..\frontend
npm install
npm run dev
```

MongoDB is expected at `localhost:27017` (database `autoflow_db`). Use `docker compose up -d mongo` if you do not have it installed.

### Configuration

| Variable | Default | Description |
|---|---|---|
| `JWT_SECRET` | *(required)* | Signing key, min 32 characters |
| `MONGODB_URI` | `mongodb://localhost:27017/autoflow_db` | MongoDB connection |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` | Kafka brokers |
| `REDIS_HOST` | `localhost` | Redis host |
| `OLLAMA_BASE_URL` | `http://localhost:11434` | Ollama server |
| `OLLAMA_MODEL` | `llama3.2` | Model used for generation |
| `CORS_ORIGINS` | `http://localhost:5173` | Allowed frontend origins |
| `ALLOW_PRIVATE_HOSTS` | `false` | Allow HTTP nodes to call private addresses (dev only) |

---

## 🧪 Try It

1. Register an account and sign in.
2. **Workflows** → type *"Summarize incoming customer feedback and generate a reply."* → **Generate with AI**.
3. Review the generated workflow, then **Validate** and **Save**.
4. **Run** and watch the live logs.
5. When the run pauses at **User Approval**, review the AI reply and click **Approve**.
6. Check **Executions** for the full history and every node's output.

**Trigger a webhook** (workflow must be *Active*):
```powershell
Invoke-RestMethod -Method Post -Uri "<webhook url>" -ContentType application/json -Body '{"message":"Hello"}'
```

<!-- Add screenshots after saving them in docs/screenshots, then remove this comment:

## 📸 Screenshots

| Dashboard | AI Generation |
|---|---|
| ![Dashboard](docs/screenshots/02-dashboard.png) | ![AI Generate](docs/screenshots/03-ai-generate.png) |

| Visual Editor | Human Approval |
|---|---|
| ![Editor](docs/screenshots/04-ai-workflow-editor.png) | ![Approval](docs/screenshots/06-approval.png) |

| Live Execution Logs | Execution History |
|---|---|
| ![Success](docs/screenshots/07-execution-success.png) | ![History](docs/screenshots/08-execution-history.png) |

-->

---

## 🔌 API Overview

All endpoints are under `/api` and need a `Bearer` token, except auth and webhooks.

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/auth/register`, `/auth/login` | Create account / sign in |
| `GET` | `/auth/me` | Current user |
| `GET` `POST` | `/workflows` | List / create workflows |
| `GET` `PUT` `DELETE` | `/workflows/{id}` | Read / update / delete |
| `POST` | `/workflows/validate` | Validate without saving |
| `POST` | `/workflows/{id}/execute` | Queue a run |
| `POST` | `/webhooks/{token}` | Public webhook trigger |
| `GET` | `/executions`, `/executions/stats` | History and dashboard stats |
| `GET` | `/executions/{id}`, `/executions/{id}/logs` | Execution details and logs |
| `POST` | `/executions/{id}/approve`, `/reject` | Human approval |
| `POST` | `/ai/generate-workflow` | Natural language → workflow |
| `POST` | `/ai/agent` | Chat with the tool-limited agent |
| `WS` | `/ws` → `/topic/executions/{id}` | Live logs (STOMP) |

---

## 📁 Project Structure

```
autoflow-ai/
├── backend/
│   └── src/main/java/com/autoflow/
│       ├── ai/            # Ollama gateway, workflow generator, agent tools
│       ├── config/        # Security, Kafka, WebSocket, properties
│       ├── controller/    # REST controllers
│       ├── dto/           # Request / response objects
│       ├── engine/        # Engine, validator, executors, scheduler, locks
│       ├── exception/     # Global exception handling
│       ├── model/         # MongoDB documents
│       ├── repository/    # Spring Data repositories
│       ├── security/      # JWT filter, STOMP auth
│       └── service/       # Business logic
├── frontend/
│   └── src/               # React app: pages, components, API client
├── docker-compose.yml
└── .env.example
```

---

## 🩺 Troubleshooting

| Problem | Fix |
|---|---|
| `JWT_SECRET must be set` | Set `JWT_SECRET` (min 32 chars) in your run configuration or `.env` |
| Run button does nothing | Kafka or Redis is not running: `docker compose up -d redis kafka` |
| `Connection to node -1 ... 29092` | Kafka is not reachable on port 29092, start the project's Kafka container |
| AI generation fails | Make sure Ollama runs and the model is pulled: `docker compose exec ollama ollama list` |
| AI is slow | Expected on CPU; the first request loads the model into memory |
| Validation says "unknown node" | Template references must use real node ids, shown in the editor's config panel |

---

## 🗺️ Roadmap

- [ ] Real email sending through a provider API
- [ ] Parallel branches and merge nodes
- [ ] Workflow templates and sharing
- [ ] Per-node execution timeline view

---

## 👤 Author

**Garvit Malik**
B.Tech CSE, Maharishi Markandeshwar University
GitHub: [@garvitmalik-123](https://github.com/garvitmalik-123)

---

<div align="center">

If you like this project, give it a ⭐

</div>
