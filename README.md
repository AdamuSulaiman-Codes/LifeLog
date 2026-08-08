# LifeLog

A personal life-logging system. You text your life to a Telegram bot; LifeLog
classifies each message into a domain, stores it, and helps you act on it —
tracking job applications (auto-updated from your email), journal streaks,
notes, and a spaced-repetition coding-problem tracker. A small REST API backs a
web dashboard.

Built for a **single user**. No auth accounts — security is a static API key and
a Telegram webhook secret.

---

## Features

- **Telegram bot ingestion** — send any message; an LLM (Groq) classifies it into
  one of four domains and asks you to confirm via inline buttons:
  - `JOURNAL` — personal reflection (drives your writing streak)
  - `JOB` — job applications (company / role / status board)
  - `NOTE` — bookmarks, quotes, misc reminders (photos/documents supported)
  - `PRACTICE` — coding problems with spaced repetition (Blind 75-style tracks)
- **Trust keyword** — a message containing `Achlys` is logged instantly, no
  confirm dialog.
- **Journal streak** — consecutive-day tracking with a single grace day.
- **Spaced repetition** — problems schedule reviews on `[1, 3, 7, 14, 30, 60]`
  day intervals; Easy advances, Struggled resets.
- **Email job monitor** — polls your Gmail every 2 hours and auto-updates job
  statuses (rejected / interview / offer / applied) from matching emails, with
  an Undo button on every change.
- **Auto-ghosting** — jobs still `APPLIED` with no activity for 30 days become
  `GHOSTED`, automatically.
- **Daily digests** — scheduled Telegram digests of entries by importance
  (HIGH / NORMAL / LOW), configured via the API.
- **REST API** — read/write endpoints for a dashboard frontend (see
  [`frontend.md`](frontend.md) for the full contract).

## Tech stack

| Layer | Technology |
|---|---|
| Runtime | Java 21, Spring Boot 3.5 |
| Data | PostgreSQL, Spring Data JPA |
| AI | Groq LLM (`llama-3.1-8b-instant`) via LangChain4j-style REST calls |
| Messaging | Telegram Bot API (webhooks) |
| Mail | Gmail IMAP (Jakarta Mail) |
| Media | Cloudinary (attachments) |
| Build | Maven, Lombok |

---

## Getting started

### Prerequisites

- Java 21
- Maven (wrapper included: `./mvnw`)
- PostgreSQL running locally (`lifelog` database)
- A Gmail account with **IMAP enabled** and an app password
- Telegram bot token (from @BotFather)
- Groq API key
- (optional) Cloudinary cloud for photo/document attachments

### 1. Environment

Copy the required values into a `.env` file at the project root
(see `.gitignore` — it is not committed). The app reads it via `spring-dotenv`:

| Variable | Purpose |
|---|---|
| `TELEGRAM_BOT_TOKEN` | Telegram bot token |
| `TELEGRAM_BOT_USERNAME` | Bot username |
| `TELEGRAM_ALLOWED_CHAT_ID` | Your chat id — only this chat is accepted |
| `TELEGRAM_WEBHOOK_SECRET` | Secret Telegram echoes back on webhook calls |
| `DASHBOARD_API_KEY` | Required as `X-API-Key` on every `/api/**` request |
| `DB_URL` | JDBC URL, e.g. `jdbc:postgresql://localhost:5432/lifelog` |
| `DB_USERNAME` / `DB_PASSWORD` | Database credentials |
| `SMTP_HOST` / `SMTP_PORT` / `SMTP_USER` / `SMTP_PASSWORD` | Gmail SMTP + reused for IMAP |
| `GROQ_API_KEY` | LLM classifier key |
| `CLOUDINARY_CLOUD_NAME` / `CLOUDINARY_API_KEY` / `CLOUDINARY_API_SECRET` | Attachment storage |

### 2. Run

```bash
./mvnw spring-boot:run
```

`ddl-auto=update` creates/migrates the schema on first boot.

### 3. Register the Telegram webhook

Telegram must know where to send messages — and the secret token it must send back:

```bash
curl "https://api.telegram.org/bot$TELEGRAM_BOT_TOKEN/setWebhook?url=<PUBLIC_URL>/webhook/telegram&secret_token=$TELEGRAM_WEBHOOK_SECRET"
```

Verify with:

```bash
curl "https://api.telegram.org/bot$TELEGRAM_BOT_TOKEN/getWebhookInfo"
```

The webhook URL **must be HTTPS** with a valid certificate.

---

## Usage (chat commands)

| Command | What it does |
|---|---|
| *(any message)* | Log an entry — classified by the LLM, confirm with buttons |
| `Achlys <message>` | Log immediately as a trusted entry (no confirm) |
| `/list <domain> [count]` | Recent entries for a domain |
| `/delete <search>` | Search entries and delete via buttons |
| `/edit <search> :: field=value,...` | Edit an entry's fields |
| `/status <search> <STATUS>` | Change a job's status |
| `/track start <name>` / `/track list` | Manage practice tracks |
| `/due` | Practice problems due for review |

Inline buttons handle confirm/switch/cancel, importance, practice difficulty,
and undo (for email auto-updates).

---

## REST API

Base path `/api`. Every request requires:

```
X-API-Key: <DASHBOARD_API_KEY>
```

Endpoints: overview, expenses, journal, jobs (with status PATCH), notes,
practice (tracks/problems/due), and digest-schedule settings.

**The complete API contract — every endpoint, response shape, enum, and
TypeScript types — is documented in [`frontend.md`](frontend.md).**

---

## Email job monitor

- Polls Gmail via IMAP every **2 hours** (`job.email.poll-interval-ms`).
- Two-stage scan: reads **only subject + sender** first; only emails whose
  title looks job-related are opened and classified by the LLM. Everything else
  is left unread and untouched.
- Matches the detected company to your logged jobs, moves the status (never
  downgrades an `OFFER`), notifies you with an **Undo** button, and marks only
  processed emails as read.
- Unknown companies trigger an "Add it?" prompt in Telegram.
- Daily 8:30 AM (`job.ghost-scan-cron`): `APPLIED` jobs with no activity for
  `job.ghost-after-days` (default 30) become `GHOSTED`.

---

## Security

- **`/api/**`** — protected by `ApiKeyFilter`; any request without a matching
  `X-API-Key` header gets `401`. When `DASHBOARD_API_KEY` is blank, requests are
  allowed but a warning is logged (local dev convenience — set it before
  deploying).
- **`/webhook/telegram`** — verifies Telegram's `X-Telegram-Bot-Api-Secret-Token`
  header; rejects anything that doesn't match. Additionally only the configured
  `TELEGRAM_ALLOWED_CHAT_ID` is processed.
- CORS is limited to configured origins (`WebConfig.java`).

---

## Deployment

Designed to run as a single always-on service (schedulers and the email monitor
require it to never sleep). See the suggestions in the project history for a
free Oracle Cloud VM + Vercel frontend setup, or run it on any box with
Java 21 + Postgres behind HTTPS.

## Project layout

```
src/main/java/com/achlys20/LifeLog/
  controller/    REST + Telegram webhook endpoints
  service/       domain logic, email ingest, LLM classification
  scheduler/     digest + email monitor + ghost scan
  entity/        JPA entities (entries + domain details)
  repository/    Spring Data repositories
  dto/           API records
  config/        beans, CORS, API key filter
  aspect/        service-layer logging
frontend.md      full REST contract for the dashboard
```

---

## License

Copyright (C) 2026 Adamu Sulaiman Muhammed

This project is licensed under the **GNU General Public License v3.0**.
See [`LICENSE`](LICENSE) for the full text.
