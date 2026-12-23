# Blazing Durtles

WaniKani client, migrating from legacy Java Android to a Compose Multiplatform app. Read `ROADMAP.md` for what to work on and `docs/ARCHITECTURE.md` for the decisions. `docs/AUDIT.md` maps the legacy code.

## Rules

1. **Small PRs.** Change only what the issue needs: no drive by fixes, renames or reformatting. If the work grows past a reviewable size, stop, open smaller issues, and list them on the original.
2. **Tests first.** Characterization tests lock current behaviour before code changes. Behaviour stays at parity unless the issue says otherwise.
3. **Stack and layers** follow `docs/ARCHITECTURE.md`. No new library without an issue that decides it.
4. **Shared code** goes in `commonMain` of `:shared` once it exists; Android only code goes in `androidMain` behind an interface. Nothing new goes in the legacy Java.
5. **Crash fast.** Never swallow exceptions; never port `ObjectSupport.safe()`.
6. **Coroutines** come from injected scopes and dispatchers, never `GlobalScope`, `runBlocking` or `Dispatchers.*`.
7. **Strings** live in typed Kotlin objects. **Versions** live only in `gradle/libs.versions.toml`.
8. **Risky paths:** answer grading (`FuzzyMatching`), scheduling (`SrsSystem`, `TimeLine`) and `Session` fail silently, so they need before and after parity tests whenever touched.
9. **Port by responsibility,** not 1:1: split a legacy class into its pieces, one issue each. Don't copy Java interop shims (`@JvmField`, `@get:JvmName`); delete them with their last Java caller.
10. **Hands off:** `.github/`, lint and Detekt config, `scripts/check.sh` (after the issue that creates it) and the milestone list in `ROADMAP.md`. If one of them blocks you, say so in the issue.
11. **Room schema** changes in `app/schemas/` must be deliberate and explained in the PR: a bump wipes users' local only data.

## Done means

1. CI is green (`./gradlew assembleDebug test` and the Room schema check).
2. Anything with runtime surface was run on an emulator, and the review and lesson flows still work.
3. The PR description is three lines: what changed, why, and how it was verified.
