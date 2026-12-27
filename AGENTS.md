# Blazing Durtles

WaniKani client, migrating from legacy Java Android to a Compose Multiplatform app. Read `ROADMAP.md` for what to work on and `docs/ARCHITECTURE.md` for the decisions.

## Where to fix a problem

Prefer the highest level that works (Lauren Tan's inverse pyramid):

1. **Code:** types and boundaries that make the mistake impossible.
2. **Automated checks:** compiler, lint, tests, CI.
3. **Prose:** rules here, only for what needs judgment.
4. **Human review:** last resort, for design and risky paths.

When an agent repeats a mistake, propose a fix at level 1 or 2 before adding a rule.

## Rules

1. **Small PRs.** Change only what the issue needs: no drive by fixes, renames or reformatting. If the work grows past a reviewable size, stop and say on the issue what a smaller first piece could be.
2. **Tests first.** Characterization tests lock current behaviour before code changes. Behaviour stays at parity unless the issue says otherwise.
3. **Stack and layers** follow `docs/ARCHITECTURE.md`. No new library without an issue that decides it.
4. **Shared code** goes in `commonMain` of `:shared` once it exists; Android only code goes in `androidMain` behind an interface. Nothing new goes in the legacy Java.
5. **Crash fast.** Never swallow exceptions; never port `ObjectSupport.safe()`.
6. **Coroutines** come from injected scopes and dispatchers, never `GlobalScope`, `runBlocking` or `Dispatchers.*`.
7. **Strings** live in typed Kotlin objects. **Versions** live only in `gradle/libs.versions.toml`.
8. **Risky paths:** answer grading (`FuzzyMatching`), scheduling (`SrsSystem`, `TimeLine`) and `Session` fail silently, so they need before and after parity tests whenever touched.
9. **Port by responsibility,** not 1:1. For a large legacy class, the first issue analyses it and proposes the split; the split issues come after. Don't copy Java interop shims (`@JvmField`, `@get:JvmName`); delete them with their last Java caller.
10. **Hands off:** `.github/`, lint and Detekt config, `scripts/check.sh` (after the issue that creates it) and the milestone list in `ROADMAP.md`. If one of them blocks you, say so in the issue.
11. **Room schema** changes in `app/schemas/` are explained in the PR.
12. **Comments:** when porting, carry over comments that explain why or document WaniKani API behaviour. Don't add comments that restate the code.
13. **Weird behaviour:** when you find some while writing tests on legacy code or migrating code as is, don't fix it. Add it to `docs/weird_behaviour.md`: where it is, what you would expect the code to do, and what it actually does.

## Done means

1. CI is green (`./gradlew assembleDebug test` and the Room schema check).
2. Anything with runtime surface was run on an emulator, and the review and lesson flows still work.
3. The PR description is three lines: what changed, why, and how it was verified.
