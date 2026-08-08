# LifeLog Frontend Contract

Everything the backend exposes to the dashboard frontend. Build against this file.
The backend is a **Spring Boot 3.5 REST API** (base path `/api`) backed by PostgreSQL.
There is **no auth/login** — you authenticate every request with a static API key header.

---

## 1. Auth & Connection

- **Base URL:** `http://localhost:8080/api` (dev) → your deployed URL in prod.
- **Every request** must include:
  ```
  X-API-Key: <DASHBOARD_API_KEY>
  ```
  (value lives in the backend's `.env` as `DASHBOARD_API_KEY`). Missing/wrong key → **401**.
- **CORS:** the backend currently allows `http://localhost:5173` and `http://localhost:3000`.
  When you deploy the frontend, its production origin must be added in `WebConfig.java`.
- **Dates:** `java.time` values serialize as ISO strings — dates as `YYYY-MM-DD`, instants as ISO-8601 UTC (`2026-08-08T12:00:00Z`).
- **IDs:** all primary keys are UUID strings.
- **Scale:** no pagination — endpoints return full lists (single-user app).

---

## 2. Data model primer

Every *entry* (a logged Telegram message) lives in `entries` and has exactly one
domain-specific detail row. The detail endpoints return the detail object with a
**nested `entry`** object — that's where `createdAt`, `importance`, `confirmed`,
and the raw message text live.

### The `entry` object (nested inside every detail)

```json
{
  "id": "3b1f8a2e-...",
  "domain": "JOB",
  "rawText": "Applied to Flutterwave for backend role",
  "confidence": 0.9,
  "telegramMessageId": 412,
  "createdAt": "2026-08-08T09:12:00Z",
  "confirmed": true,
  "importance": "NORMAL"
}
```

### Enums (string values)

| Enum | Values |
|---|---|
| `Domain` | `JOURNAL`, `JOB`, `NOTE`, `PRACTICE` (+ `EXPENSE` deprecated, historical rows only) |
| `Importance` | `HIGH`, `NORMAL`, `LOW` |
| `JobStatus` | `APPLIED`, `INTERVIEW`, `REJECTED`, `OFFER`, `GHOSTED` |
| `NoteSubtype` | `LIST`, `BOOKMARK`, `QUOTE`, `MISC` |
| `Difficulty` | `EASY`, `STRUGGLED` |

> The frontend is **read-mostly**: entries can only be *created* by sending
> messages to the Telegram bot. The only API **writes** are job-status updates
> and digest-schedule settings.

---

## 3. Endpoints

### 3.1 Overview / dashboard home
`GET /api/overview`
```json
{
  "spendThisMonth": 452.75,
  "incomeThisMonth": 1200.00,
  "netThisMonth": -747.25,
  "appsThisWeek": 3,
  "totalNotes": 42,
  "streak": 12,
  "graceDayUsed": false
}
```
- `spend/income/net` are BigDecimal (JSON numbers). Negative net = spent more.
- `streak` is the journal streak; `graceDayUsed` = today counts as the 1 allowed grace day.
- `appsThisWeek` = job applications in the last 7 days.

### 3.2 Expenses (deprecated domain — historical display only)
`GET /api/expenses?from=YYYY-MM-DD&to=YYYY-MM-DD&category=<name>`
(all params optional)
```json
[
  {
    "entryId": "3b1f8a2e-...",
    "entry": { "... see §2 ..." },
    "amount": -45.99,
    "category": "Food",
    "merchant": "Lidl",
    "date": "2026-08-01",
    "autoMatched": true
  }
]
```
- Positive `amount` = spend, negative = income.

`GET /api/expenses/summary?month=YYYY-MM` (defaults to current month)
```json
{ "Food": 245.10, "Transport": 80.00 }
```
Spend only (income excluded), grouped by category.

### 3.3 Journal
`GET /api/journal?search=<term>` (`search` optional, case-insensitive substring)
```json
[
  {
    "entryId": "...",
    "entry": { "... §2 ..." },
    "body": "Finally got the classifier working, feels good"
  }
]
```

### 3.4 Jobs (job board / kanban)
`GET /api/jobs`
```json
[
  {
    "entryId": "...",
    "entry": { "... §2 ..." },
    "company": "Flutterwave",
    "role": "Backend Engineer",
    "status": "INTERVIEW",
    "dateApplied": "2026-08-01",
    "notes": null,
    "lastUpdated": "2026-08-06T14:30:00Z"
  }
]
```

`PATCH /api/jobs/{entryId}/status` — body:
```json
{ "status": "INTERVIEW" }
```
- Valid statuses: `APPLIED | INTERVIEW | REJECTED | OFFER | GHOSTED`.
- Returns `200` on success, `400` if the status value is unknown.
- `lastUpdated` is bumped automatically (drives the 30-day auto-ghost rule).

### 3.5 Notes
`GET /api/notes?subtype=BOOKMARK` (`subtype` optional)
```json
[
  {
    "entryId": "...",
    "entry": { "... §2 ..." },
    "subtype": "BOOKMARK",
    "body": "Check out this article https://example.com",
    "attachmentUrl": "https://res.cloudinary.com/...",
    "snoozeUntil": null
  }
]
```

### 3.6 Practice (spaced-repetition problem tracker)
`GET /api/practice/tracks`
```json
[
  { "id": "...", "name": "Blind 75", "active": true, "createdAt": "2026-07-20T10:00:00Z" }
]
```
Exactly one track has `active: true` (new practice logs default to it).

`GET /api/practice/problems` (problems in the **active** track only)
```json
[
  {
    "id": "...",
    "track": { "id": "...", "name": "Blind 75", "active": true, "createdAt": "..." },
    "problemName": "Two Sum",
    "reviewStep": 2,
    "lastReviewedDate": "2026-08-06",
    "nextReviewDate": "2026-08-13",
    "timesReviewed": 4
  }
]
```
- `reviewStep` indexes the interval ladder `[1, 3, 7, 14, 30, 60]` days.
  `nextReviewDate = lastReviewedDate + ladder[reviewStep]`.
- `track` is the parent object (can be heavy); usually you only need `problemName`, `nextReviewDate`, `timesReviewed`.

`GET /api/practice/due` — problems with `nextReviewDate <= today` in the active track (same shape as above). Empty array = nothing due.

### 3.7 Settings — digest schedules
`GET /api/settings/digest-schedules`
```json
[
  {
    "importance": "HIGH",
    "enabled": false,
    "daysOfWeek": "MON,TUE,WED,THU,FRI,SAT,SUN",
    "timeOfDay": "08:00",
    "lastSentDate": null
  }
]
```
- Exactly 3 rows, one per `Importance`.
- ⚠️ `daysOfWeek` is a **comma-separated string** in responses. Split on `,` for UI toggles.

`PUT /api/settings/digest-schedules/{importance}` — body:
```json
{ "enabled": true, "daysOfWeek": ["MON", "WED", "FRI"], "timeOfDay": "08:00" }
```
- `{importance}` ∈ `HIGH | NORMAL | LOW`.
- Returns the updated schedule object.
- `lastSentDate` is intentionally **not** reset by this call.

---

## 4. Suggested TypeScript types

```ts
export type Importance = 'HIGH' | 'NORMAL' | 'LOW';
export type Domain = 'JOURNAL' | 'JOB' | 'NOTE' | 'PRACTICE' | 'EXPENSE';
export type JobStatus = 'APPLIED' | 'INTERVIEW' | 'REJECTED' | 'OFFER' | 'GHOSTED';
export type NoteSubtype = 'LIST' | 'BOOKMARK' | 'QUOTE' | 'MISC';

export interface Entry {
  id: string;
  domain: Domain;
  rawText: string;
  confidence: number;
  telegramMessageId: number | null;
  createdAt: string; // ISO instant
  confirmed: boolean;
  importance: Importance;
}

export interface OverviewResponse {
  spendThisMonth: number;
  incomeThisMonth: number;
  netThisMonth: number;
  appsThisWeek: number;
  totalNotes: number;
  streak: number;
  graceDayUsed: boolean;
}

export interface ExpenseDetail { entryId: string; entry: Entry; amount: number; category: string; merchant: string | null; date: string; autoMatched: boolean; }
export interface JournalDetail  { entryId: string; entry: Entry; body: string; }
export interface JobDetail      { entryId: string; entry: Entry; company: string; role: string; status: JobStatus; dateApplied: string; notes: string | null; lastUpdated: string | null; }
export interface NoteDetail     { entryId: string; entry: Entry; subtype: NoteSubtype; body: string; attachmentUrl: string | null; snoozeUntil: string | null; }

export interface PracticeTrack   { id: string; name: string; active: boolean; createdAt: string; }
export interface PracticeProblem {
  id: string;
  track: PracticeTrack;
  problemName: string;
  reviewStep: number;
  lastReviewedDate: string | null;
  nextReviewDate: string;
  timesReviewed: number;
}

export interface DigestSchedule { importance: Importance; enabled: boolean; daysOfWeek: string; timeOfDay: string; lastSentDate: string | null; }
```

## 5. Example request (fetch)

```ts
const API_KEY = import.meta.env.VITE_API_KEY; // put the key in the frontend .env

async function api<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(`http://localhost:8080/api${path}`, {
    ...init,
    headers: {
      'X-API-Key': API_KEY,
      'Content-Type': 'application/json',
      ...init?.headers,
    },
  });
  if (res.status === 401) throw new Error('Missing or invalid API key');
  if (!res.ok) throw new Error(`API ${res.status} on ${path}`);
  return res.json() as Promise<T>;
}

const overview = await api<OverviewResponse>('/overview');
await api('/jobs/' + jobId + '/status', { method: 'PATCH', body: JSON.stringify({ status: 'INTERVIEW' }) });
```

## 6. Notes & gotchas

- `GET /api/expenses*` still works but the domain is deprecated — treat it as historical data.
- Empty lists are returned as `[]`, never `null`.
- BigDecimals serialize as JSON numbers (may have trailing precision like `452.750`).
- There is no create/delete API for entries — that's the Telegram bot's job.
- The `/webhook/telegram` endpoint is **not** for the frontend (Telegram → bot traffic only).
