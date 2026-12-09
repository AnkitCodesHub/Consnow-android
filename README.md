# Consnow Android

Kotlin + Jetpack Compose step-sharing app.

## Architecture

Single Gradle module, organised by feature. Sources are in `app/src/main/java/com/Consnow/`.

```
core/
  common/         Result wrapper, time helpers
  network/        Retrofit API service, DTOs, interceptors, socket
  database/       Room database, DAOs, entities
  datastore/      Session token and flags
  peer/           Cached friend profiles
  permissions/    Permission checks
  designsystem/   Theme and shared components
features/
  auth/           Sign up, sign in, sign out
  onboarding/     Welcome and permission screens
  connections/    Connect by code, requests, disconnect
  steps/          Step counting, local storage, sync
  devicestatus/   Lock, unlock and online status
  friendstatus/   Friend profile and live friend statuses
  watchers/       "Seen by"
  home/           Home screen
navigation/       Compose NavHost
```

Details and dependency rules: `ARCHITECTURE_AUDIT.md`. Tests mirror these packages under `app/src/test/`.

## Data Flow

```
TYPE_STEP_COUNTER sensor
  → StepCounterService (foreground)
  → Room (StepRecordEntity, upsert on user_id+date)
  → UI observes Flow from Room
  → SyncWorker (periodic 15min via WorkManager)
  → Backend PUT /steps/sync (total count, idempotent)
```

## Idempotency Guarantees

- Room uses `ON CONFLICT REPLACE` on the (user_id, date) unique index
- Step count is monotonic per day — only increases are stored
- Sync sends TOTAL step count, not deltas — safe to retry
- SyncWorker is enqueued with `ExistingPeriodicWorkPolicy.KEEP` — no duplicates

## Setup

1. Open in Android Studio
2. Set `API_BASE_URL` in `app/build.gradle.kts` to your backend
3. Build and run on a device with a step counter sensor

## Permissions

- `ACTIVITY_RECOGNITION` — required for TYPE_STEP_COUNTER
- `INTERNET` / `ACCESS_NETWORK_STATE` — API communication
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_HEALTH` — background step counting
- `RECEIVE_BOOT_COMPLETED` — restart tracking after device reboot
