# PostClock

Android app (Kotlin + Jetpack Compose) that turns a creator's markets, topics and formats into a weekly posting plan and sends local phone reminders ("Time to post your Facebook quote image"). Publishing stays a manual action in the social app. Works offline; no social sign-in.

## Build

- Android Studio (Ladybug or newer, JDK 17): open the folder, let Gradle sync, Run.
- Windows command line: `gradlew.bat testDebugUnitTest assembleDebug`
- macOS/Linux: `./gradlew testDebugUnitTest assembleDebug`
- APK: `app/build/outputs/apk/debug/app-debug.apk`
- GitHub: push this folder to a repo; `.github/workflows/build-apk.yml` runs the unit tests and uploads the APK as the `PostClock-debug-apk` artifact.

Pinned: Gradle 8.11.1, AGP 8.7.3, Kotlin 2.0.21, KSP 2.0.21-1.0.28, Compose BOM 2024.12.01, Room 2.6.1, WorkManager 2.10.0, compile/target SDK 35, min SDK 26.

## Layout

- `app/src/main/assets/presets.json` – versioned research presets (v1, reviewed 2026-12-11). Source windows are stored exactly as published; the app-selected minute (appointment or midpoint) is computed in code.
- `com.postclock.core` – pure Kotlin engine, no Android imports: catalog, presets, planner (candidate instants every 15 min, weighted coverage, tie-breaks, quiet hours), reminders (stable alarm keys, reconcile, fire guards, merge).
- `com.postclock.data` – Room store + repository (plan → merge → persist → reconcile under one lock).
- `com.postclock.alarm` – AlarmManager gateway (exact with special access, inexact fallback), notifications, receivers (alarm, actions, boot/time/zone/exact-access), WorkManager refill every 12 h.
- `com.postclock.ui` – onboarding (home clock, audience, content, formats, schedule + 7-day preview), dashboard, post detail with "Why this time?", add reminder, settings.

## Tests

`app/src/test/java/com/postclock/core/` – acceptance cases from the brief plus DST gap/overlap, quarter- and half-hour zones, overnight quiet hours, reboot, denied notifications, unavailable exact alarms, snooze → mark posted, and no-duplicate checks after edits and restarts.
