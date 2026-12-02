# Intelligent Core Banking Transformation Copilot (ICBTC)

An AI-assisted platform that helps a bank move from its legacy core banking system to a new one.
It helps teams understand the old system, assess the impact of each change, move and check the
data, generate tests, and approve every important decision, with a full audit trail.

All data is synthetic (fictional "ABC Bank"). This is a prototype, not a production system.

## What it does

- **AI Copilot:** type one business requirement (for example "SMS when a payment fails") and get,
  in a few seconds, the evidence, impacted systems, regulations, data-quality checks, risk and
  generated tests, ending at a human approval step.
- **Approvals:** people approve or reject what the AI proposes. High-risk systems need two
  different approvers.
- **Notifications:** a bell in the app, driven by Kafka events.
- **Data health check:** profile legacy data, run a migration dry-run that reconciles counts and
  control totals, and run old and new interest logic side by side.
- **Ask AI:** questions answered only from the bank's own documents, with citations and a
  grounding check.
- **Activity log:** a tamper-evident audit trail (hash chain; the database refuses edits).

Every result is labelled as AI-generated or rule-generated. Personal data is redacted before
anything is sent to the AI model, and if the model is unavailable, rule engines take over.

## Architecture

```
Browser / phone ──> API gateway :8080 ──> core-banking-service  :8081  (banking, AI copilot, approvals, audit)
                                     ├──> data-quality-service  :8084  (profiling, dry-run, dual-run)
                                     └──> notification-service  :8083  (the bell)
Services publish events to Kafka; the notification service consumes them.
Each service has its own PostgreSQL database.
```

| Layer | Technology |
|---|---|
| Frontend | React 19, TypeScript, Material UI, Vite |
| Services | Java 21, Spring Boot 3.5, Spring Cloud Gateway |
| Events | Apache Kafka |
| Data | PostgreSQL (one database per service), Flyway |
| AI | Google Gemini with a rule-engine fallback |

## Run it (Windows)

```powershell
powershell -ExecutionPolicy Bypass -File .\start-icbtc.ps1
```

The script builds and starts everything, then runs health checks. Open http://localhost:5173.
Useful options: `-NoLlm` (rule engines only, no AI calls), `-H2` (no PostgreSQL needed),
`-CheckOnly` (health checks only).

Required settings: `ICBTC_JWT_SECRET` (Base64, at least 256 bits) and `ICBTC_DEMO_PASSWORD`; the
AI provider is `ICBTC_LLM_PROVIDER` (`mock` or `gemini`, with `ICBTC_LLM_API_KEY`). Secrets are never
stored in the repository. Docker Compose (`docker-compose.yml`) and Kubernetes manifests (`k8s/`)
are included for other environments.

## Demo users

All users are `@abcbank.demo` and use the password `testing`: `admin`, `analyst`, `architect`,
`developer`, `data`, `qa`, `pm`, `compliance`. Each role sees and can do different things.

## Tests

```bash
mvn verify                 # backend and services
cd frontend && npm test    # frontend unit tests
npm run e2e                # end-to-end tests (with the platform running)
```

## Documentation

| Document | What it covers |
|---|---|
| [Technical guide](docs/ICBTC-Technical-Guide.docx) | The whole system in one place, with diagrams (Word) |
| [Executive deck](docs/executive/ICBTC-Executive-Deck.pptx) | The presentation |
| [Recorded walkthroughs](docs/walkthroughs/) | Videos and screenshots of the main flows |

