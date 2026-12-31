# Blockers

Open items only. History is in git.

## Integration (31 Dec 2026)

### Pushing, CI and the release (step 11)
**State.** The `integration` branch is complete locally and `main` fast-forwards to it, but the integration session had
no write access to `github.com/c1ay1on/NoteRep`, so nothing is pushed and the GitHub Actions build has not run.
**To clear.** Push `integration` and `main` (or apply the bundle), then check the Android workflow: jobs `build`,
`instrumented`, `backend`, then `release` attaches `noterep-debug.apk` to the `latest` release.

### Render deploy (step 8)
**State.** Not deployed: needs the Render account. `backend/render.yaml` is ready.
**To clear.** Follow [backend/README.md](../backend/README.md#deploy-on-render): New > Blueprint, path
`backend/render.yaml`; open `/health`; run `DATABASE_URL='<external url>' python -m app.seed`; open `/teacher` and log
in with the printed class code and PIN 1234. Then set the repository variable `BACKEND_URL` to the service URL
(with a trailing slash) and re-run the workflow.

### Not run on a real device
**State.** Everything builds with Gradle (AGP 9.5.3, Kotlin 2.4.21) and all JVM tests pass. The instrumented tests
(`app` EndToEndTest, `pdf` InkPdfInstrumentedTest) compile but were not run locally: the build machine is ARM Linux
with no Android emulator. CI runs them on an x86_64 emulator.
**Not yet measured.** ML Kit recognition time on a mid-range phone, and the full 3-second budget on one.
The JVM pipeline (engine + layout + 3 PDF compositions, 45 words) has a median of about 110 ms.

### Real handwriting
Nothing has been tested with real children's writing or real ML Kit output on a phone. The engine's unseen-set
accuracy (31/40 sentences) is the honest estimate.
