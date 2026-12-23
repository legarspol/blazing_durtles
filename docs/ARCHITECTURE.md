# Architecture

The decisions behind the Blazing Durtles migration, and why. `CLAUDE.md` has the short rules, `ROADMAP.md` the order of work, and `docs/AUDIT.md` maps the legacy code (god classes, risky files, test coverage).

## Goal

A Compose Multiplatform (CMP) app, migrated incrementally from the legacy Java Android app and releasable after every merge. Android is the only shipped target for now, but shared code is written so iOS or desktop can be added without rewriting it. Behaviour stays at parity, with two exceptions: observability (Crashlytics, Analytics) is added, and the dashboard will be redesigned. English only: the WaniKani API is English only, so there is no localization.

## Modules

```
:shared  Kotlin Multiplatform library
  src/commonMain   domain, data, ViewModels, CMP screens (no android.*, no java.*)
  src/androidMain  Android implementations of shared interfaces, platform code
  src/commonTest   tests for commonMain
:app     thin Android application: Application class, host Activity,
         manifest, flavors, signing, google-services, Play publishing
```

`androidMain` can use everything in `commonMain`; `commonMain` never sees `androidMain`. That one way rule keeps shared code platform free, enforced by the compiler. Shared code reaches platform features through interfaces declared in `commonMain` and implemented in `androidMain` (for example `CrashReporter` with `FirebaseCrashReporter`).

`:app` stays separate because the Android KMP library plugin (AGP 9) cannot build an application.

Current state: `:shared` does not exist yet. Today there is `:core`, a plain Kotlin/JVM module that is nearly empty, plus the legacy code in `:app`. Converting `:core` into `:shared` is an early roadmap step.

Packages (base `com.smouldering_durtles.wk`): `…/domain`, `…/data`, `…/ui`, `…/platform`, `…/di`. New work groups by feature inside each layer (`…/ui/onboarding/`, `…/data/onboarding/`). `…/domain` must not import `…/data`, `…/ui`, Room or Ktor; inside one module that is enforced by an architecture test, not the compiler. Migrated screens live in one host Activity with a CMP nav graph, not one Activity per screen.

## Stack

| Concern | Choice | Replaces |
|---|---|---|
| Language | Kotlin; Java interop keeps building until the legacy code is gone | Java |
| UI | Compose Multiplatform, androidx Navigation (multiplatform) | Activities, Fragments, Views, Android only Compose |
| DI | Metro (compile time, multiplatform), migrated incrementally from Hilt through its Dagger interop | Hilt, static singletons |
| Persistence | Room KMP: entities and DAOs in `commonMain`, database builder in `androidMain` | Room on Android only |
| Networking | Ktor client with kotlinx.serialization; OkHttp engine in `androidMain` | `HttpsURLConnection`, Jackson, Gson |
| Preferences | DataStore (Preferences), KMP | SharedPreferences, androidx.preference |
| Secrets | API token and website password stay in `EncryptedSharedPreferences` (decided in #62), behind a `commonMain` interface with an `androidMain` implementation | |
| State | StateFlow and Flow, androidx ViewModel (multiplatform) | LiveData |
| Async | Coroutines; WorkManager in `androidMain` for deferrable work | AsyncTask, Handler/Looper, JobIntentService |
| Dates | kotlinx-datetime | java.time |
| Strings | Typed Kotlin objects | `strings.xml` |
| Fonts, images | CMP resources (`composeResources`) for bundled fonts; no image library | Glide (removed) |
| Crashes, telemetry | Firebase Crashlytics and Analytics in `androidMain`, behind `CrashReporter` and `AnalyticsReporter` (#109) | |

Not in the stack: Hilt (being removed), Koin, SQLDelight, Retrofit, Moshi, Gson, RxJava.

Metro is a Kotlin compiler plugin, so a Kotlin version bump may have to wait for a matching Metro release.

## Layer roles

| Role | Lives in | Is |
|---|---|---|
| DAO | `…/data` | One table's SQL. No mapping, rules, JSON or platform code. |
| Repository | `…/data` | The persistence seam, hiding Room, Ktor and DataStore. One per aggregate, not per table. |
| Settings object | `…/data` | A per feature slice of the old `GlobalSettings`, typed accessors over DataStore. Named `*Settings`. |
| Domain class | `…/domain` | Entities, value objects and pure logic with no I/O. The default home for anything interesting, testable without mocks or an emulator. |
| Coordinator | `…/data` | Orchestration that genuinely spans repositories or the API, like `SubjectSynchronizer`. |
| ViewModel | `…/ui` | Screen state as `StateFlow`. No SQL, HTTP or mapping. |

Rules that keep this honest:

1. No class named `*Service`. Here that already means `android.app.Service`, and it is the suffix god objects grow under.
2. Pure logic never lives in a coordinator. No I/O means it belongs in `…/domain`.
3. No blanket use case layer. Add one only when an operation has real orchestration.
4. A domain side interface only when domain actually reads it, shaped by the consumer, not the storage layout. Every settings read in the domain heart is in `Session` or `Question`, so one `SessionPreferences` interface, not one per settings group.

## Conventions

1. **Decompose when porting.** Split a Java class by responsibility (persistence, mapping, domain, presentation, I/O) instead of translating it 1:1. Each extracted piece is a natural small ticket. Split by responsibility, not line count: small cohesive classes stay whole.
2. **Crash fast.** `ObjectSupport.safe()` is not ported. Exceptions reach Crashlytics. Catch only at genuine process boundaries (a worker that must not kill the app), and there report and log, never silently continue.
3. **Injected coroutines.** Never build a `CoroutineScope` or use `Dispatchers.*` directly: inject an application scope and an IO dispatcher, or use `viewModelScope`. The app scope uses a `SupervisorJob`; do not add a blanket `CoroutineExceptionHandler`, because crash fast wants uncaught exceptions to crash.
4. **Hilt while it remains.** KSP is the only annotation processor and cannot see Java, so Hilt annotations go on Kotlin classes (`WkHiltApplication : WkApplication()` wraps the Java entry point). `android.disallowKotlinSourceSets=false` lets KSP register sources under AGP 9. New code uses Metro once it is set up.
5. **Versions** only in `gradle/libs.versions.toml`.
6. **Interop shims are debt.** `@JvmField`, `@get:JvmName` and `get` prefixed functions in ported Kotlin exist only for remaining Java callers. Don't copy that shape; delete each shim when its last Java caller converts.
7. **DAOs go suspend gradually.** Java can't call `suspend`, so suspend and Flow variants are added beside the blocking ones, which are deleted once their callers are Kotlin.

## Data

1. **Room schema** is exported to `app/schemas/` (one file; a bump renames it). CI fails on drift. `AppDatabase` uses `fallbackToDestructiveMigration()`, so a bump wipes the database and resyncs, destroying local only data (star ratings, search presets). Bundle deliberate bumps; treat unexplained ones as release blockers. KSP needs its own `room.schemaLocation` argument.
2. **REST** moves off `HttpsURLConnection` (`tasks/ApiTask`, `util/PitchInfoUtil`, `util/DbLogger`). Keep `api/RateLimiter` (the API returns 429) and the `HTTP_UNAUTHORIZED` expired token path.
3. **JSON swap** is the riskiest data change: DTO round trip tests come before Jackson is deleted.

## Background work

| Today | Target |
|---|---|
| Initial full sync (about a minute, user waiting) | Long running foreground WorkManager worker with a progress notification |
| `BackgroundSyncWorker` (hourly) | Stays on WorkManager |
| `NotificationWorker`, `BackgroundAlarmReceiver`, `SessionWidgetProvider` | Stay Android platform code in `androidMain`, Kotlin with coroutines |
| `JobRunnerService`, `ApiTaskService` | Coroutines for in session work, WorkManager for deferrable work |

## Risky paths

Answer grading (`FuzzyMatching`, `OptimalStringAlignmentDistance`), SRS scheduling (`SrsSystem`, `TimeLine`) and the `Session` state machine break silently, with no visible sign in the UI. They need before and after parity tests whenever they are touched.

## Deferred

1. **Burn and resurrect** are the only reason for the `wanikani.com` scraping (`WebClient`, jsoup) and the stored website password. They stay as legacy Java, instrumented with analytics; rebuild or drop is decided from real usage data.
2. **R8** is parked in #38 until its keep list is settled.

Build config: `compileSdk 37`, `minSdk 24` (Firebase needs 23), `targetSdk 37`, namespace `com.smouldering_durtles.wk`.
