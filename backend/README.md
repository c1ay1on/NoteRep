# NoteRep backend

FastAPI service and teacher dashboard. The API follows `CONTRACT.md` at the repo root.

## Run locally

Needs Python 3.11.

```sh
cd backend
python3.11 -m venv .venv && . .venv/bin/activate
pip install -r requirements-dev.txt
python -m app.seed          # optional demo data; prints the class code (PIN 1234)
uvicorn app.main:app --reload
```

Dashboard: <http://localhost:8000/teacher>. API docs: <http://localhost:8000/docs>.

| Variable | Default | Purpose |
|---|---|---|
| `DATABASE_URL` | `sqlite:///./noterep.db` | `postgres://` and `postgresql://` both work; SSL is required for external hosts |
| `SECRET_KEY` | random per start | Signs the dashboard cookie. Set it, or restarts log teachers out |
| `GROQ_API_KEY` | unset | Turns on LLM refinement. Server only, never in the app or git |
| `GROQ_MODEL` | `openai/gpt-oss-20b` | See "Groq model" below |
| `COOKIE_SECURE` | set on Render | Send the cookie over HTTPS only |

## Test

```sh
pytest
# The same suite against Postgres. This DROPS every NoteRep table in that database.
TEST_DATABASE_URL=postgresql://user:pass@localhost:5432/noterep_test pytest
```

Groq is mocked; no test uses the network.

## Deploy on Render

1. Push this branch to GitHub.
2. Render dashboard: **New > Blueprint**, pick the repo and branch, and set **Blueprint Path** to `backend/render.yaml`.
3. Enter `GROQ_API_KEY` when asked (or leave it empty), then apply.
4. Check `https://<your-service>.onrender.com/health`.
5. Seed the demo. Free services have no shell, so run it from your machine with the
   database's **External Database URL** (on the database page):
   `DATABASE_URL='<external url>' python -m app.seed`
6. Put the service URL in the app's `BACKEND_URL`.

Free tier limits to plan around:

- **The free Postgres database expires 30 days after it is created.** After a further
  14 days it is deleted. Upgrade it before then to keep any data.
- The web service sleeps after 15 idle minutes and takes about a minute to wake.
  Open `/health` shortly before a demo.
- The database holds 1 GB, PDFs included.

The demo login uses a well-known PIN. Do not seed a deployment that holds real children's work.

## API notes

Everything in the contract, plus these details it did not fix:

- IDs are strings. Authenticate with `Authorization: Bearer <token>`.
- `POST /api/works`: parts `clean_pdf`, `transcript_child_pdf`, `transcript_adult_pdf`
  (real PDFs, at most 10 MB each), and `meta` and `summary` (text fields or JSON files).
  `meta.title` names the work and `meta.date_iso` dates it. Any `meta.child_name` is replaced
  by the stored first name.
- `GET /api/works?child_id=` returns, newest first:
  `[{work_id, child_id, title, created_at, meta, summary, comments: [{comment_id, teacher_name, text, created_at}]}]`.
  `child_id` may be left out with a child or parent token.
- `GET /api/works/{id}/comments` returns the same comment objects.
- `DELETE /api/children/{id}` (child or parent token) removes the child, works, comments and parent links.
- Work you may not see answers `404`, the same as work that does not exist.
- `POST /api/intent/refine`: body `{engine_input, rule_correction}`. Keys may be snake_case
  or the Kotlin names (`editTypes`); the reply uses the style of `rule_correction`
  (`originalText` present means camelCase).

## Refinement and privacy

The server sends Groq only the recognised line candidates, the rule correction, age and
language: no names or IDs. Note that the child's writing itself does leave the server, and
may contain names. A reply is discarded, and the rule correction returned with
`"source": "rules"`, if Groq fails or takes over 8 s, the key is missing, the JSON does not
match the schema, or the model dropped, invented or swapped out words. The child's text is
never logged.

### Groq model

Groq shut down `llama-3.1-8b-instant` and `llama-3.3-70b-versatile` for free and developer
accounts on 16 August 2026 ([deprecations](https://console.groq.com/docs/deprecations)), so
the default is their listed replacement `openai/gpt-oss-20b`. If your account still has a
Llama model, set `GROQ_MODEL`. If every reply says `"source": "rules"`, look for
`refine fallback:` in the logs.

## Security limits

- Rate limits are in memory: they reset on restart and assume one server process.
- Per-address limits rely on the proxy's `X-Forwarded-For`, which a client can fake. Join
  endpoints also have an overall cap, and PIN tries are capped per class code. That cap
  means someone who knows a class code can lock its login for 15 minutes.
- API tokens do not expire and are stored as issued.
