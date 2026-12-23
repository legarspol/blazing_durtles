# Architecture

Decisions and their reasons. Rules are in `CLAUDE.md`, order of work in `ROADMAP.md`, the legacy code map in `docs/AUDIT.md`.

## Goal

A Compose Multiplatform (CMP) app, migrated incrementally from the legacy Java and releasable after every merge. Android is the only target for now. Behaviour stays at parity, except added observability and a redesigned dashboard. English only.

## Modules

```
:shared  KMP library
  commonMain   domain, data, ViewModels, CMP screens
  androidMain  Android implementations of shared interfaces, platform code
  commonTest
:app     Android app shell: Application, host Activity, manifest,
         flavors, signing, Firebase setup, Play publishing
```

`commonMain` cannot see Android or `androidMain`, so shared code stays platform free by construction. Platform features sit behind `commonMain` interfaces (`CrashReporter` → `FirebaseCrashReporter`). `:app` is separate because the AGP 9 KMP library plugin cannot build an app.

Today `:shared` does not exist: there is a near empty JVM module `:core`, and everything else is in `:app`.

Packages: `…/domain`, `…/data`, `…/ui`, `…/platform`, `…/di`, grouped by feature inside each (`…/ui/onboarding/`). `…/domain` never imports `data`, `ui`, Room or Ktor (to be enforced by an architecture test). Screens share one host Activity and nav graph.

## Stack

| Concern | Choice | Replaces |
|---|---|---|
| UI | CMP, multiplatform Navigation and ViewModel | Views, Fragments, Android only Compose |
| DI | Metro | Hilt, static singletons |
| Database | Room KMP (builder in `androidMain`) | Room on Android |
| Network | Ktor (OkHttp engine), kotlinx.serialization | `HttpsURLConnection`, Jackson, Gson |
| Preferences | DataStore | SharedPreferences |
| Secrets | `EncryptedSharedPreferences` behind an interface (#62) | |
| State, async | StateFlow, coroutines, WorkManager | LiveData, AsyncTask, JobIntentService |
| Dates | kotlinx-datetime | java.time |
| Strings | Typed Kotlin objects | `strings.xml` |
| Fonts | CMP resources | `res/font` |
| Telemetry | Firebase Crashlytics and Analytics in `androidMain` (#109) | |

Not used: Koin, SQLDelight, Retrofit, Moshi, RxJava, image libraries. Metro is a compiler plugin, so Kotlin upgrades may wait for a Metro release.

## Layer roles

| Role | Package | Is |
|---|---|---|
| DAO | `data` | One table's SQL, nothing else |
| Repository | `data` | Hides Room, Ktor and DataStore; one per aggregate |
| `*Settings` | `data` | One feature's slice of `GlobalSettings`, over DataStore |
| Domain class | `domain` | Pure logic and models, no I/O; the default home for logic |
| Coordinator | `data` | Orchestration across repositories or the API |
| ViewModel | `ui` | `StateFlow` screen state; no SQL, HTTP or mapping |

No `*Service` names (that means `android.app.Service` here). No use case layer unless an operation really orchestrates. Domain interfaces only when domain reads them, shaped by the caller.

## Conventions

1. Port by responsibility, not 1:1: split god classes into pieces, each its own ticket.
2. Crash fast: `ObjectSupport.safe()` is not ported. Catch only at process boundaries, and report when you do.
3. Inject the app scope and IO dispatcher (`di/CoroutinesModule`). The app scope's `SupervisorJob` stays; no blanket exception handler.
4. While Hilt remains, its annotations go on Kotlin classes only (KSP cannot see Java).
5. Interop shims (`@JvmField`, `@get:JvmName`, `getX()` functions) exist for Java callers only: don't copy them, delete them with their last caller.
6. DAOs get suspend and Flow variants beside the blocking ones, which go once callers are Kotlin.

## Data

1. Room schema: one exported file in `app/schemas/`, checked by CI. `fallbackToDestructiveMigration()` means a bump wipes local only data (stars, search presets), so bumps must be deliberate and bundled.
2. REST leaves `HttpsURLConnection` in `ApiTask`, `PitchInfoUtil` and `DbLogger`. Keep `RateLimiter` (429s) and the `HTTP_UNAUTHORIZED` token expiry path.
3. DTO round trip tests before Jackson is removed.

## Background work

1. Initial sync: foreground WorkManager worker with progress notification.
2. `BackgroundSyncWorker` (hourly), notifications, alarms and the widget stay Android code in `androidMain`.
3. `JobRunnerService` and `ApiTaskService` become coroutines and WorkManager.

## Risky paths

`FuzzyMatching` (answer grading), `SrsSystem` and `TimeLine` (scheduling) and `Session` fail silently. Parity tests whenever touched.

## Deferred

1. Burn and resurrect (the only users of `WebClient`, jsoup and the website password): stay legacy, decided later from analytics.
2. R8: parked in #38.
