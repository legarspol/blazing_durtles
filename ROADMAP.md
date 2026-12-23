# Roadmap

Rules for agents:

1. Work only on the first milestone that is not done.
2. Plan at most 3 issues ahead. Never plan a whole milestone.
3. A milestone is done only when its check script passes, not when it feels finished.
4. Only Pol edits this file's milestone list.

## 1. Safety net (in progress)

Goal: prove how the app behaves today, before changing anything.

Done when `scripts/check.sh safety` passes, which means:

1. Recording tool: a debug build option logs every API request and response to a file, plus a database export at the end. The API token is removed automatically.
2. Replay test: recorded sessions (first install, first sync, first review) replay against a mocked server, and the resulting database matches the recorded export.
3. Screenshot tests exist for every current screen except the dashboard.
4. CI runs all of the above on every PR.

Needs from Pol: one recording session, requested through a `needs-input` issue once the recording tool exists.

First issue: create `scripts/check.sh` with the `safety` check, failing for now.

## Later (not planned yet)

2. `:shared` KMP module with the Ktor API client (DTOs on kotlinx.serialization first)
3. Room moved to KMP in `:shared` (Room is already Kotlin with KSP, schema v70)
4. Screens to Compose with ViewModels, one at a time (dashboard excluded)
5. Dashboard data logic into `:shared`, ready for the redesign
6. Delete the old API and database code
