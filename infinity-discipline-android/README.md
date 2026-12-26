# Infinity — Discipline OS

*Master your habits. Master your life.*

A native Android app by Infinity Group for daily habits, weighted discipline scoring and private recovery tracking. Kotlin, Jetpack Compose, Room, WorkManager. Android 8.0 (API 26) and later.

It works fully offline. The app has no internet permission, accounts, advertising or analytics.

This directory is self-contained. It shares nothing with the other apps in this repository.

## Install

1. Open **Actions**, then **Infinity Discipline - debug APK**, then the newest successful run.
2. Download the **Infinity-Discipline-v1.0.0-debug** artifact and unzip it. You need to be signed in to GitHub.
3. Open `Infinity-Discipline-v1.0.0-debug.apk` on the phone and allow installs from that app when Android asks.

Save an encrypted backup (Profile, Backup and restore) before installing an update. See *Signing* in [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).

## Personal setup file

On first launch, **Import a setup file** fills in the setup pages from a JSON file on the phone. [docs/example-setup.json](docs/example-setup.json) shows the format. Files with `preset` in the name are ignored by Git. Keep real details out of this repository.

## Build

```
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Needs JDK 17 and Android SDK 36.

## More

- [DEVELOPMENT_STATUS.md](DEVELOPMENT_STATUS.md): what is done and what comes next
- [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md): structure, scoring rules, security, signing, tests
- [docs/DATABASE.md](docs/DATABASE.md): tables, history rules, migrations
