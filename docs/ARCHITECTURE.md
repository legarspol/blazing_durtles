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

Code is sliced by feature first, then by layer:

```
com/smouldering_durtles/wk/
  review/        domain/  data/  ui/
  onboarding/    domain/  data/  ui/
  common/        database, API client, theme, shared UI pieces
  platform/      widget, notifications, WorkManager
  di/            Metro graph
```

1. A feature's `domain` never imports `data`, `ui`, Room or Ktor, so business logic is testable without a database, network or emulator.
2. Features use each other only through their `domain` types.
3. One host Activity holds a nav graph; screens are destinations, not Activities.

## Stack

| Concern | Choice |
|---|---|
| UI | CMP, multiplatform Navigation and ViewModel |
| DI | Metro |
| Database | Room KMP (builder in `androidMain`) |
| Network | Ktor (OkHttp engine), kotlinx.serialization |
| Preferences | DataStore |
| Secrets | `EncryptedSharedPreferences` behind an interface (decided in #62) |
| State, async | StateFlow, coroutines, WorkManager |
| Dates | kotlinx-datetime |
| Strings | Typed Kotlin objects |
| Fonts | CMP resources |
| Telemetry | Firebase Crashlytics and Analytics in `androidMain` |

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

## Room schema

`AppDatabase` uses `fallbackToDestructiveMigration()`, so a schema bump wipes local only data (stars, search presets). That is why bumps must be deliberate and bundled.

## Background work

1. Initial sync: foreground WorkManager worker with progress notification.
2. `BackgroundSyncWorker` (hourly), notifications, alarms and the widget stay Android code in `androidMain`.
3. `JobRunnerService` and `ApiTaskService` become coroutines and WorkManager.

## Deferred

Burn and resurrect (the only users of `WebClient`, jsoup and the website password) stay legacy until analytics show whether to rebuild or drop them.
