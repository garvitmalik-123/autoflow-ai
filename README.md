# AutoFlow AI – Intelligent Workflow Automation Platform

A lightweight, n8n-style automation platform with AI workflow generation (local Ollama, no paid API).

**Stack:** Java 21, Spring Boot 3.3.5, Spring AI (Ollama), MongoDB, Spring Security + JWT, Kafka, Redis, STOMP WebSocket, React + Vite + Tailwind, React Flow, Docker Compose.

## Run everything (Docker, Windows 11 PowerShell)

```powershell
Copy-Item .env.example .env        # then edit JWT_SECRET (min 32 chars)
docker compose up -d --build
```

First start downloads the Ollama model (`ollama-init`, a few GB). Then open http://localhost:5173.

## Run for development

```powershell
docker compose up -d mongo redis kafka ollama ollama-init
$env:JWT_SECRET = "a-long-random-secret-of-at-least-32-characters"
cd backend; mvn spring-boot:run          # http://localhost:8080
cd ..\frontend; npm install; npm run dev   # http://localhost:5173
```

## Architecture

Modular monolith, layered: `controller → service → repository → model`, plus `dto`, `security`, `ai`, `engine`, `exception`, `config`.

- **Execution flow:** run/webhook/schedule → `ExecutionService` stores an execution (workflow snapshot) → Kafka topic `autoflow.executions` → `ExecutionConsumer` → `WorkflowEngine`.
- **Engine:** BFS over the graph; state saved after each node; per-node retries with exponential backoff (`maxRetries`, `retryDelayMs`); a Redis lock prevents duplicate processing; Redis also caches AI completions and de-duplicates scheduled runs.
- **Human approval:** `APPROVAL` node pauses the run (`WAITING_APPROVAL`); approve/reject in the UI resumes or stops it. The validator requires an APPROVAL before any non-GET HTTP request.
- **AI generation:** Ollama returns JSON → parsed → `WorkflowValidator` (supported nodes only) → invalid answers are sent back for up to 3 retries. Drafts are never saved or run automatically.
- **AI agent:** only four whitelisted tools (list workflows, recent executions, get execution, run workflow), scoped to the signed-in user. It cannot approve anything. Endpoint: `POST /api/ai/agent`.
- **Security:** JWT, BCrypt, per-user ownership on every query, bean validation, global exception handler, secrets from env, SSRF guard on HTTP nodes (private/loopback blocked; `ALLOW_PRIVATE_HOSTS=true` for local testing), no code execution (templates are read-only `{{ }}` lookups), STOMP subscriptions authorised per execution.

## Node types

`MANUAL_TRIGGER`, `WEBHOOK_TRIGGER`, `SCHEDULE_TRIGGER` (6-field cron), `HTTP_REQUEST`, `EMAIL_DRAFT` (draft only, nothing is sent), `AI_TEXT`, `AI_SUMMARIZE`, `TRANSFORM`, `CONDITION` (true/false outputs), `APPROVAL`.

Templates: `{{trigger.field}}`, `{{nodes.<id>.field}}`, filters `json | upper | lower | trim`.
Workflows are trees (one incoming edge per node, no merges).

## API (all under /api, JWT bearer except auth and webhooks)

| Method | Path |
|---|---|
| POST | /auth/register, /auth/login; GET /auth/me |
| GET/POST | /workflows; GET/PUT/DELETE /workflows/{id} |
| POST | /workflows/validate, /workflows/{id}/execute |
| POST | /webhooks/{token} (public, workflow must be active) |
| GET | /executions, /executions/stats, /executions/{id}, /executions/{id}/logs |
| POST | /executions/{id}/approve, /executions/{id}/reject |
| POST | /ai/generate-workflow, /ai/agent |
| WS | ws://localhost:8080/ws → subscribe `/topic/executions/{id}` (send `Authorization: Bearer <jwt>` in CONNECT) |

## Testing checklist

1. Register, sign in.
2. Workflows → "Generate with AI": *Summarize incoming customer feedback and generate a reply.* → review in editor → Save.
3. Drag nodes from the palette, connect them, Validate, Save.
4. Run → live logs stream; at the Approval node click Approve; execution ends SUCCESS.
5. Use a failing URL to see retries in the logs.
6. Webhook: set the workflow Active, then `Invoke-RestMethod -Method Post -Uri <webhook url> -ContentType application/json -Body '{"message":"hi"}'`.
7. `cd backend; mvn test`.

## Notes

- Execution logs are stored in `execution_logs`; history in `executions` (with the workflow snapshot).
- Use a tool-calling Ollama model (e.g. `llama3.2`) for the agent; small models may need several tries for workflow generation.
