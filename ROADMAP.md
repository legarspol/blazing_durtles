# Roadmap

Rules for agents:

1. Work only on the first milestone that is not done.
2. Plan at most 3 issues ahead. Never plan a whole milestone.
3. A milestone is done only when its check script passes, not when it feels finished.
4. Only Pol edits this file's milestone list.

Already done before this roadmap: Kotlin, KSP, Hilt, Compose, Ktor, DataStore, coroutines, Crashlytics and Analytics are set up; dead code, Room migrations and Glide are gone; Room is ported to Kotlin with KSP (schema v70); onboarding is rebuilt in Android Compose.

## 1. Safety net (in progress)

Goal: prove how the app behaves today, before changing more.

Done when `scripts/check.sh safety` passes, which means:

1. Characterization tests for answer grading (`FuzzyMatching`, `OptimalStringAlignmentDistance`), SRS (`SrsSystem`, `TimeLine`) and the `Session` state machine.
2. DTO round trip tests for `api/model`, the safety net for the Jackson removal.
3. Recording tool: a debug build option logs every API request and response to a file, plus a database export at the end. The API token is removed automatically.
4. Replay test: recorded sessions (first install, first sync, first review) replay against a mocked server, and the resulting database matches the recorded export.
5. Screenshot tests for every current screen except the dashboard.
6. CI runs all of the above on every PR.

Needs from Pol: one recording session, requested through a `needs-input` issue once the recording tool exists.

First issue: create `scripts/check.sh` with the `safety` check, failing for now.

## Later (not planned yet)

2. `:shared` KMP module: convert `:core`, set up Metro beside Hilt, architecture test for the `domain` package
3. Data layer into `:shared`: DTOs (#58), Jackson out (#59), Ktor (#60), Room KMP, suspend DAOs (#56), `SubjectSyncDao` split (#57), DataStore (#61), reporters (#109), bugs #80 and #102
4. Domain into `:shared`: decompose `Subject`, `Session`, `GlobalSettings`; dissolve `ObjectSupport`; coroutines replace the schedulers; ViewModels
5. Screens to CMP one at a time, onboarding first, dashboard excluded; Hilt removed when unused
6. Dashboard data logic in `:shared`, ready for the redesign
7. Cleanup: legacy Java and interop shims deleted; burn and resurrect decision
