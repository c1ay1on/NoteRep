# Contract changes

Changes to [CONTRACT.md](../CONTRACT.md), recorded during integration (31 Dec 2026).

## core-model

**No changes.** `feat/app`, `feat/engine` and `feat/layout-pdf` each created `Model.kt` with the same classes, fields,
defaults and `@Serializable` annotations; they differed only in line breaks and comment alignment. The integration
branch keeps one copy, identical to the contract.

## Location of the contract

The contract says `docs/CONTRACT.md`; it lives at the repository root as `CONTRACT.md`. Left there so existing links work.

## Backend API (additions, all backward compatible)

| Endpoint | Change |
| --- | --- |
| `GET /api/works` | Returns, newest first, `[{work_id, child_id, title, created_at, meta, summary, comments: [{comment_id, teacher_name, text, created_at}]}]`. `child_id` may be left out with a child or parent token. |
| `GET /api/works/{id}/comments` | New. The same comment objects for one work. |
| `DELETE /api/children/{id}` | New. Child or parent token. Removes the child, their works, comments and parent links. Used by the app's delete button. |
| `POST /api/works` | Part names `meta`, `clean_pdf`, `transcript_child_pdf`, `transcript_adult_pdf`, `summary`. `meta` is `WorkMeta`, `summary` is `PatternSummary`, both snake_case. The server replaces `child_name` with the stored first name. |
| `POST /api/intent/refine` | Accepts snake_case or Kotlin camelCase keys; replies in the style of `rule_correction`. Replies `"source": "rules"` with the rule correction unchanged when its LLM step failed or was rejected. |

## Conventions the app relies on

- A `Correction` with `source == "rules+llm"` means Smart help was used; the confirm screen shows a badge.
- Engine token conventions (unchanged word `original = null`, inserted word `original = ""`, split word repeats
  `original` on each part) are documented in [android/engine/README.md](../android/engine/README.md).
