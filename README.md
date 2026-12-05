# MODE — Personal Transformation System

Android app (Kotlin, Jetpack Compose, Room) that helps you develop habits, mindset, emotional regulation and discipline towards a chosen lifestyle mode.

**Understand yourself. Choose your direction. Develop sustainably. Become your desired self.**

## Install
Every push to `main` builds the app on GitHub Actions. Open **Releases**, download `MODE_v1.0.apk` on your phone and install it (allow "install unknown apps" for your browser once). Updates install over the old version and keep your data.

## Features
- **Assessment** – 30 questions with conditional follow-ups → descriptive development profile (11 areas, radar chart). Not a diagnosis.
- **Modes** – Monk, Beast, Sigma, Alpha, Stoic, Flow, Strategist, Ghost, Warrior, Recovery and Hybrid (up to 3, weighted). Switching pauses the old programme and keeps history.
- **Transformation engine** – personal routines from profile gaps, tags (sleep, screen time, smoking…), priorities, schedule, available time, stage (Foundation → Transformation → Maintenance), intensity and recent check-ins. 7/14/30/60/90-day programmes.
- **Today** – morning / afternoon / evening / before-sleep routine; every task explains what, why, how, duration and trait; complete, skip, reschedule, replace, edit, add your own.
- **Adaptive engine** – daily check-ins and weekly reviews ease the routine when you're struggling and step it up when you're thriving. Runs fully offline behind a `RecommendationEngine` interface so an AI engine can be plugged in later.
- **Reset** – multi-layer interactive emotion wheel + 6-step reflection, breathing (4 techniques), 5-4-3-2-1 grounding, muscle relaxation, mindfulness, attention training, sleep preparation, screen-free breaks, restorative time, focus timer, brain dump, journalling (1/3/5/10-minute sessions).
- **Thinking patterns** – 9 patterns with reframing questions and full thought records.
- **Habits** – build/reduce habits, flexible daily & weekly targets, urges/triggers/slips, substitution ideas, reminders, consistency history. No shame-based streaks.
- **Progress** – radar (initial vs latest), mood/energy/sleep/stress/focus trends, sleep hours, focus minutes, completion, milestones, goals, weekly reflections.
- **Notifications** – routines, habits, check-ins, focus sessions, breaks, sleep prep, weekly review; frequency levels, per-type toggles, quiet hours.
- **Privacy** – SQLCipher-encrypted database (key in Android Keystore), PIN (PBKDF2) / fingerprint lock, no cloud backup, password-encrypted export/import, delete everything, optional support prompts.

## Build locally
JDK 17 + Android SDK 35: `gradle assembleDebug` (Gradle 8.11). Tests: `gradle testDebugUnitTest` and `connectedDebugAndroidTest`.

MODE is not a medical device and not a substitute for professional care.
