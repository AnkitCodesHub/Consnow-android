# CONSNow Android — Architecture Audit

**Date:** 8 Dec 2026 · **Status:** B1–B4 approved and applied on branch `refactor/architecture`, committed as `ecfd9e7` (79/79 tests and both builds passed; device test passed, reported by Ankit). Login/logout fixes followed in `17f338f` (100/100 tests; phone check passed, reported by Ankit). B5–B7 not approved. Sections 1–3 and "Today" describe the layout **before** the change.
**Audited:** branch `qa/android-comprehensive`, commit `bc913b47a0c0058c5566d4587ed556d22a589113`.
**Pre-existing uncommitted change (preserved):** `app/src/test/java/com/Consnow/features/steps/data/sensor/StepCounterLogicTest.kt` (two blank lines).
**Method:** code reading and static import analysis. Nothing was built or run: no Android SDK is available to the auditing agent.

Short paths below are relative to `app/src/main/java/com/stepshare/`.

## Corrections to the brief
| Brief mentions | What the code has |
|---|---|
| Hilt | None. Manual DI in `AppContainer.kt`. Recommendation: keep it |
| Messaging / Stream Chat | **No chat code in this app.** `ConsnowMessagingService` is Firebase push for connection requests |
| Location tracking | None: no location permission or code. "Last moved" is the time of the last step |
| Settings / profile screens | None. Logout, delete account and privacy link live in `HomeScreen` |
| Instrumentation tests | None |
| Room migrations | None; destructive fallback |

## 1. Current architecture
One Gradle module (`:app`), Kotlin + Compose, MVVM with a partial Clean layering, manual DI. 74 Kotlin source files, 8 JVM test files (79 `@Test`).

```mermaid
flowchart TD
  UI[Compose screens] --> VM[ViewModels]
  NAV[NavHost] --> VM
  NAV -- "also calls directly" --> API
  VM --> UC[Use cases, thin]
  UC --> REPO[Repositories]
  VM -- "often skips layers" --> API[ApiService]
  REPO --> API
  REPO --> DB[(Room)]
  SVC[StepCounterService] --> REPO
  SVC --> API
  SVC --> SOCK[SocketManager]
  SOCK --> BUS[Event buses]
  BUS --> VM
```

| Concern | Where |
|---|---|
| UI state | `StateFlow` in 6 ViewModels; some state held in the NavHost (add-friend sheet, watchers) |
| Networking | One `ApiService` (all endpoints), OkHttp with server-time and auth interceptors |
| Local data | Room `Consnow.db` v2 (steps; unused lock queue), DataStore (session), 6 SharedPreferences files |
| Background | Foreground service (`health`), boot receiver, runtime unlock receiver, 15-min `SyncWorker`, FCM service, notification action receiver |
| Realtime | `SocketManager` (owned by the step service) → in-memory event buses |
| Permissions | `AppPermissions` (inside the priming screen file); also requested in `HomeScreen` and `MainActivity` |

## 2. Current folder structure
```
com/stepshare/            (declared package is com.Consnow)
├── AppContainer, ConsnowApp, MainActivity
├── core/{common, database, datastore, network, permissions (empty)}
├── features/
│   ├── auth/{data, domain, presentation}
│   ├── connections/{data, domain, presentation, push}
│   ├── onboarding/presentation
│   └── steps/{data/{sensor,cache,repository}, domain, presentation}
├── navigation/
└── ui/{components, theme}
```

## 3. Problems and severity
### High
| # | Problem | Evidence |
|---|---|---|
| H1 | Feature cycle `connections` ↔ `steps` | `ConnectionsRepositoryImpl`, `ConnectionsViewModel` use `PeerProfileCache`; `HomeScreen`, `PeerStepsScreen` use connections UI |
| H2 | `core` and `ui` depend on a feature | `SocketManager` → `PeerProfileCache`; `WhosWatching` → `formatTimeAgoFromMillis` |
| H3 | `steps` holds unrelated features: Home, friend profile, lock/online status, "Seen by" | `features/steps/presentation/` |
| H4 | `StepCounterService` (574 lines) does sensing, counter persistence, sync, login merge, lock reporting, heartbeat, token refresh, socket and notification | `features/steps/data/sensor/` |
| H5 | The NavHost does data work: fetches friends' steps, writes the cache, records profile views, fetches watchers | `navigation/StepShareNavHost.kt` |
| H6 | ViewModels bypass repositories; account deletion (network + DB wipe) sits in `StepsViewModel` | `StepsViewModel`, `PeerStepsViewModel`, `PeerStatusesViewModel` |
| H7 | Weak safety net: no tests for auth, connections logic, the service, the peer cache or navigation. `ActivityTimeoutTest` (12 of 79 tests) checks a **copy** of the rule, not production code | `app/src/test` |

### Medium
| # | Problem | Evidence |
|---|---|---|
| M1 | Source folder `com/stepshare` does not match package `com.Consnow` | all main files |
| M2 | Domain depends on data: `StepsRepository` returns `StepRecordEntity` and a type declared in the impl file; `HomeScreen` uses the Room `SyncStatus` enum | `features/steps/domain` |
| M3 | Friend lock/online fetching written three times | `PeerStepsViewModel` (twice), `PeerStatusesViewModel` |
| M4 | Four "time ago" formatters | `PeerStepsScreen` (2), `HomeScreen`, `PeerStepsViewModel` |
| M5 | "Walking" decided twice with different timeouts (15 s and 10 s) | `StepCounterService`, `StepsViewModel` |
| M6 | Large files: `HomeScreen` 702, NavHost 355, `WalkingIndicator` 331, `AddFriendSheet` 330, `ConnectionControls` 321 | |
| M7 | Preference file names and keys scattered; `connections_cache` is named in two repositories | `AuthRepositoryImpl`, `ConnectionsRepositoryImpl` |
| M8 | Global singletons (`PeerProfileCache`, `TrustedClock`, event buses) make isolation in tests hard | |
| M9 | Features reach the app object as a service locator | services, workers, `StepsViewModel` |

### Low
- Apparently unused: `ConnectScreen` and its route, `ActivityRipple`, `SyncStepsUseCase`, `peerLastUnlocked` flow, several DAO methods, `LockSyncWorker` (never enqueued).
- A stray `app/src/main/res/network_security_config.xml` duplicates the real one in `res/xml/`.
- Several parallel colour definitions (theme, palette, friends palette, connection colours).
- Comments say a 90 s offline timeout (server uses 180 s). README structure is outdated.

### Behaviour defects seen (NOT to be fixed inside the refactor)
Failed account deletion is silent (empty `onError` in the NavHost). Lock events are lost when offline. Others: S-01 to S-17 in the 6 Dec QA audit.

## 4. Recommended final structure
```
com/Consnow/
├── ConsnowApp, MainActivity, AppContainer        composition root (stay put)
├── navigation/                                   routes and wiring (stays outside core)
├── core/
│   ├── common/          Result, errors, TrustedClock, event buses, TimeAgo
│   ├── network/         ApiService, dto, interceptors, SocketManager, NetworkMonitor
│   ├── database/        ConsnowDatabase, entity, dao
│   ├── datastore/       TokenManager, FlagStore
│   ├── peer/            PeerProfileCache (shared by several features)
│   ├── permissions/     AppPermissions
│   └── designsystem/    theme, generic controls
└── features/
    ├── auth/            data, domain, presentation
    ├── onboarding/      presentation
    ├── connections/     data, domain, presentation, push
    ├── steps/           own steps: sensor, service, sync, repository, domain, ViewModel, components
    ├── devicestatus/    lock / unlock / online
    ├── friendstatus/    friend profile screen and live friend statuses
    ├── watchers/        "Seen by"
    └── home/            Home screen (composes the features above)
```

Where this differs from the proposed baseline, and why:
| Baseline | Recommendation |
|---|---|
| `friends` | Keep `connections`: matches the API, database and docs |
| `core/navigation` | Keep top-level `navigation`: it depends on features, so it cannot be in `core` |
| `core/{services,workers,notifications}` | Keep each in its owning feature |
| `data/shared`, `core/utils` | Not needed; named `core` packages avoid dumping grounds |
| `location`, `settings`, `profile`, `messaging` | Do not create until there is code. Chat would be `features/chat` (as in the messaging plan) |
| Per-feature `di/`, Hilt, new Gradle modules | No. One `AppContainer` is still readable at this size |
| `data/remote`, `local`, `mapper` everywhere | Only where a feature has more than a couple of files of that kind |
| `device_status` | `devicestatus` (Kotlin package naming) |

## 5. Current-to-proposed file mapping
| Current (`com/stepshare/`) | Proposed (`com/Consnow/`) | Batch | Note |
|---|---|---|---|
| `core/database/PendingLockEvent.kt` | `core/database/entity/PendingLockEvent.kt` | B2 | schema unchanged |
| `core/database/PendingLockEventDao.kt` | `core/database/dao/PendingLockEventDao.kt` | B2 |  |
| `features/connections/presentation/ViewsNotice.kt` | `features/watchers/presentation/ViewsNotice.kt` | B4 | FlagStore extracted in B2 |
| `features/steps/data/cache/PeerProfileCache.kt` | `core/peer/PeerProfileCache.kt` | B2 | fixes core→feature and connections↔steps |
| `features/steps/data/sensor/PhoneUnlockReceiver.kt` | `features/devicestatus/data/PhoneUnlockReceiver.kt` | B4 | registered at runtime only, safe to move |
| `features/steps/presentation/HomeScreen.kt` | `features/home/presentation/HomeScreen.kt` | B4 | split in B6 |
| `features/steps/presentation/PeerStatusesViewModel.kt` | `features/friendstatus/presentation/PeerStatusesViewModel.kt` | B4 |  |
| `features/steps/presentation/PeerStepsScreen.kt` | `features/friendstatus/presentation/PeerStepsScreen.kt` | B4 | time formatting extracted in B2 |
| `features/steps/presentation/PeerStepsViewModel.kt` | `features/friendstatus/presentation/PeerStepsViewModel.kt` | B4 |  |
| `features/steps/presentation/WatchersMapper.kt` | `features/watchers/data/WatchersMapper.kt` | B4 |  |
| `navigation/StepShareNavHost.kt` | `navigation/ConsnowNavHost.kt` | B3 | file rename only |
| `ui/components/ActivityRipple.kt` | `core/designsystem/components/ActivityRipple.kt` | B3 | unused; removal decided in B7 |
| `ui/components/ConsnowControls.kt` | `core/designsystem/components/ConsnowControls.kt` | B3 |  |
| `ui/components/LockStatusWidget.kt` | `features/devicestatus/presentation/LockStatusWidget.kt` | B4 |  |
| `ui/components/Stepcard.kt` | `features/steps/presentation/components/StepCard.kt` | B3 |  |
| `ui/components/WalkingIndicator.kt` | `features/steps/presentation/components/WalkingIndicator.kt` | B3 |  |
| `ui/components/WhosWatching.kt` | `features/watchers/presentation/WhosWatching.kt` | B4 |  |
| `ui/theme/ConsnowPalette.kt` | `core/designsystem/theme/ConsnowPalette.kt` | B3 |  |
| `ui/theme/Theme.kt` | `core/designsystem/theme/Theme.kt` | B3 |  |

**Package unchanged (55 files; only the B1 folder rename `com/stepshare` → `com/Consnow`).** `F` marks classes that must never move or be renamed.

| Folder | Files |
|---|---|
| `(root)` | AppContainer, ConsnowApp `F`, MainActivity `F` |
| `core/common` | ActivityEventBus, ConnectionEventBus, NetworkErrors, Result, TrustedClock |
| `core/database` | ConsnowDatabase |
| `core/database/dao` | StepRecordDao |
| `core/database/entity` | StepRecordEntity |
| `core/datastore` | TokenManager |
| `core/network` | NetworkMonitor, SocketManager |
| `core/network/api` | ApiService |
| `core/network/dto` | ActivityDtos, AuthDtos, ConnectionDtos, ProfileViewDtos, StepsDtos |
| `core/network/interceptor` | AuthInterceptor, ServerTimeInterceptor |
| `features/auth/data/repository` | AuthRepositoryImpl |
| `features/auth/domain` | AuthRepository |
| `features/auth/domain/model` | AuthState |
| `features/auth/domain/usecase` | LoginUseCase, RegisterUseCase |
| `features/auth/presentation` | AuthScreen, AuthViewModel |
| `features/connections/data/repository` | ConnectionsRepositoryImpl |
| `features/connections/domain` | ConnectionsRepository |
| `features/connections/domain/model` | ConnectionState |
| `features/connections/domain/usecase` | ConnectUseCase, GetConnectionsUseCase |
| `features/connections/presentation` | AddFriendSheet, ConnectScreen, ConnectionControls, ConnectionsViewModel |
| `features/connections/push` | ConnectionActionReceiver `F`, ConnectionNotifications, ConsnowMessagingService `F` |
| `features/onboarding/presentation` | PermissionPrimingScreen, WelcomeScreen |
| `features/steps/data` | LockSyncWorker `F`, SyncWorker `F` |
| `features/steps/data/repository` | StepsRepositoryImpl |
| `features/steps/data/sensor` | BootReceiver `F`, StepCounterLogic, StepCounterService `F` |
| `features/steps/domain` | StepsRepository |
| `features/steps/domain/model` | StepsState |
| `features/steps/domain/usecase` | GetPeerStepsUseCase, ObserveTodayStepsUseCase, SyncStepsUseCase |
| `features/steps/presentation` | StepsViewModel |

**New files created by extraction in B2** (code moved out of an existing file, not rewritten):

| New file | Taken from |
|---|---|
| `core/permissions/AppPermissions.kt` | `PermissionPrimingScreen.kt` |
| `core/datastore/FlagStore.kt` (FlagStore, PrefsFlagStore) | `ViewsNotice.kt` |
| `core/common/TimeAgo.kt` (formatTimeAgo, formatTimeAgoFromMillis) | `PeerStepsScreen.kt` |

**Tests** (`app/src/test/java/com/Consnow/`; each moves in the same batch as its subject):

| Current | Proposed |
|---|---|
| `features/connections/presentation/ViewsNoticeGateTest.kt` | `features/watchers/presentation/ViewsNoticeGateTest.kt` |
| `features/steps/data/repository/StopWalkingSyncTest.kt` | `unchanged` |
| `features/steps/data/sensor/ActivityTimeoutTest.kt` | `unchanged` |
| `features/steps/data/sensor/StepCounterLogicTest.kt` | `unchanged` |
| `features/steps/presentation/FormatTimeAgoTest.kt` | `core/common/FormatTimeAgoTest.kt` |
| `features/steps/presentation/PeerStatusesViewModelTest.kt` | `features/friendstatus/presentation/PeerStatusesViewModelTest.kt` |
| `features/steps/presentation/WatchersMapperTest.kt` | `features/watchers/data/WatchersMapperTest.kt` |
| `ui/components/WhosWatchingTest.kt` | `features/watchers/presentation/WhosWatchingTest.kt` |

## 6. Feature ownership
| Feature | Owns | Backend routes / events |
|---|---|---|
| auth | register, login, logout, token refresh (account deletion moves here in B5) | `/auth/*` |
| onboarding | welcome, permission priming | none |
| connections | friend list, code entry, disconnect, requests, request push | `/connections*`, `/notifications/token`, `connection_changed`, FCM |
| steps | counting, local storage, sync, boot restart, step UI | `/steps/sync`, `/steps/me` |
| devicestatus | lock/unlock reporting, heartbeat, lock widget | `/activity/unlock,lock,heartbeat,me` |
| friendstatus | a friend's steps and lock state, friends' live statuses | `/steps/user/:id`, `/activity/peer/:id`, `peer_unlocked`, `peer_locked` |
| watchers | recording and showing profile views | `/profile-views*` |
| home | screen composition only, no business rules | none of its own |

Until B6, lock reporting and heartbeat remain inside `StepCounterService` (steps), and the profile-view recording call remains in the NavHost.

## 7. Dependency rules
`connections` → `watchers` exists because the add-friend sheet shows the "friends can see your views" notice.

```mermaid
flowchart TD
  APP[app + navigation] --> HOME[home]
  APP --> FS[friendstatus]
  APP --> AUTH[auth]
  APP --> ONB[onboarding]
  HOME --> FS
  HOME --> ST[steps]
  HOME --> CON[connections]
  HOME --> DS[devicestatus]
  HOME --> W[watchers]
  FS --> ST
  FS --> CON
  FS --> DS
  ST --> DS
  AUTH --> ST
  ONB --> CORE[core]
  CON --> CORE
  CON --> W
  DS --> CORE
  W --> CORE
  ST --> CORE
  AUTH --> CORE
```
1. `core` never imports `features`, `navigation` or UI of a feature.
2. Feature dependencies follow the arrows only; no cycles. A new arrow needs review.
3. Screens never touch Room, Retrofit or SharedPreferences.
4. ViewModels depend on repositories or use cases, not `ApiService` or `Context` (target of B5).
5. `domain` imports no Android UI, Room or Retrofit types.
6. A use case is added only when it holds a rule or combines sources.
7. Only Android entry points (service, receivers, workers, notification builders) may reference `ConsnowApp` or `MainActivity` (to read `AppContainer` or open the app). `StepsViewModel` breaks this today (B5).
8. Tests mirror the package of the code they test.
9. `auth` → `steps` (login merge flag, service) is accepted for now; revisit with an app-level session hook.

## 8. Testing strategy
| Stage | Check |
|---|---|
| Baseline before any change | `./gradlew testDebugUnitTest assembleDebug assembleRelease` on `bc913b4`: expect 79/79, Room hash `ed1e5ab68db12caa913ad3e81e877c40` |
| After every move batch | Same commands; same test count; same Room hash; merged manifest component names identical; `git diff -M --stat` shows renames plus import/package lines only |
| Before B5/B6 | Write characterization tests first for the code being changed: auth and logout, connections ViewModel, peer cache, service sync/lock behaviour. Needs the already-approved test dependencies (Robolectric, AndroidX Test, MockWebServer, Compose UI test) |
| Device smoke test (Ankit) | **Install over the existing app, never uninstall.** Steps keep today's count; walking indicator; lock/unlock seen by a friend; reboot restarts tracking; request notification Accept/Decline; Seen by; logout and login |

Replace `ActivityTimeoutTest`'s copied rule with a test of real code when the rule is extracted (B6).

The auditing agent cannot build Android. Each batch is verified by a script you run on the Mac; the agent reads the log. A batch is not reported as passed until that log exists.

## 9. Refactoring batches
Each batch is one reviewable step, then stop. No commits or pushes without approval.

| Batch | Content | Code changes | Risk |
|---|---|---|---|
| B0 | Prerequisites: decide the pending auth patch, finish the upgrade-over-install test, create a local branch, capture the baseline | none | — |
| B1 | Rename folder `com/stepshare` → `com/Consnow` | none | very low |
| B2 | Break wrong-direction dependencies: peer cache, FlagStore, AppPermissions, time formatting, Room file placement | package/import lines, extraction | low |
| B3 | `ui/` → `core/designsystem` and step components; NavHost file rename | package/import lines | low |
| B4 | Create `home`, `friendstatus`, `devicestatus`, `watchers`; move tests | package/import lines | low |
| B5 | Layering: domain models, repositories for activity and profile views, account deletion into auth, NavHost logic into ViewModels | **logic moves** | medium |
| B6 | Split `HomeScreen`, then `StepCounterService` (class stays; helpers extracted) | **logic moves** | medium / high |
| B7 | Remove confirmed dead code; README and comments; update `../docs` paths | deletions | low |

**Recommendation:** approve B0–B4 first. They give the predictable structure with no behaviour change. Decide B5–B7 after reviewing that diff.

## 10. Risks and precautions
| Risk | Why it matters | Precaution |
|---|---|---|
| **Moving `SyncWorker`** | WorkManager stores the class name; scheduled background sync on installed phones would fail until rescheduled | Freeze all `F` classes: names and packages |
| Moving manifest components or `ConnectionActionReceiver` | Notifications already on screen target the old class | same |
| **Touching Room entities or DB version** | Destructive fallback wipes unsynced steps | No schema edits. Keep the unused `PendingLockEvent` entity; removing it changes the schema |
| Renaming preference files, keys, DataStore name, DB name, channel IDs, work names, intent actions, routes | Logs users out or loses state | Strings stay byte-identical |
| Extracting from the service | Midnight reset, login merge and sensor reboot handling are timing-sensitive | B6 only, after characterization tests, one extraction at a time |
| Pending auth patch outside the repo (`~/ankit-builds/consnow-qa/`) | File moves make it stop applying cleanly | Apply or regenerate it around B0 |
| Kotlin upgrade not yet verified on a real install | A later bug could be blamed on the wrong change | Do the install-over test in B0 |
| R8 enabled later | `proguard-rules.pro` keeps `com.Consnow.**`, so moves stay covered | Re-test release when R8 is turned on |
| Uncommitted user edit | Must survive | Never stash, revert or stage it; leave that file where it is |
| Git rename review | Moves show as delete + add until staged | Staging (not committing) is used for review only if you agree. The agent's shell also needs delete permission in this folder for Git operations |

## Where to go
| Task | Today | After B0–B4 |
|---|---|---|
| Add a screen | composable in `features/<x>/presentation`, route in `navigation/StepShareNavHost.kt`, wiring in `AppContainer.kt` | same, route in `navigation/ConsnowNavHost.kt` |
| Modify a ViewModel | `features/<x>/presentation/` (friend ones are under `steps`) | `features/<x>/presentation/` of the owning feature |
| Change an API | `core/network/api/ApiService.kt` + `core/network/dto/`, then the repository or ViewModel that calls it; check `docs/04_API_CONTRACTS.md` | same |
| Change database logic | `core/database/` + `StepsRepositoryImpl`. Any schema change needs approval and a real migration | same |
| Fix step synchronization | `StepsRepositoryImpl`, `StepCounterService` (scheduling, merge), `SyncWorker`, `StepCounterLogic` (counting) | same, in `features/steps/` |
| Fix lock/unlock tracking | Sending: `StepCounterService` + `PhoneUnlockReceiver`. Showing: `PeerStepsViewModel`, `PeerStatusesViewModel`, `LockStatusWidget`, `SocketManager` | `features/devicestatus/`, `features/friendstatus/`, plus the service for sending |
| Fix messaging (chat) | does not exist | `features/chat/` when built |
| Fix push or add notifications | `features/connections/push/`; ongoing step notification in `StepCounterService`; permissions in `AppPermissions` | same; `AppPermissions` in `core/permissions/`. A new feature's notifications go in that feature |
| Write feature tests | `app/src/test/java/com/Consnow/<same package>` | same rule; folders now match |
