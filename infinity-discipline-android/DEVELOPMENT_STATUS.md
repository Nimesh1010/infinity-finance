# Development status

Version 1.0.0. Last updated 27 December 2026.

## Phase 1, functional MVP: complete

- Isolated project, CI build, manual release workflow
- Design system, dark and light themes, bundled fonts, icon, splash screen
- Onboarding with skippable steps and setup file import
- Today: score ring, averages, streak, three priorities, next reminder, checklist, recovery, savings and sleep summaries, earlier days
- Habits: seven measurement types, schedules, planned recovery days, reminders, reorder, archive, restore, delete, weights
- Scoring with versioned rules and final daily scores
- Recovery trackers, setbacks, triggers, milestones, savings estimates
- Urge flow with a countdown that survives leaving the app, and weekly patterns
- Encrypted database, PIN and biometric lock, private screens, full erase
- Local prompts and habit reminders with snooze and quiet hours

Brought forward from later phases: goals and milestones, score chart, 365-day heatmap, period filters, badges, encrypted backup and restore.

## Not built yet

**Phase 2:** daily routine and schedule modes, focus timer and projects, idea parking list, overnight sleep records and wind-down checklist, fitness and workouts, private wellbeing module. Until then sleep and focus are entered by hand as habit values.

**Phase 3:** transactions, budgets, savings and net worth, "Should I buy this?". The financial targets entered now are stored but do not drive a budget yet.

**Phase 4:** weekly review and its Sunday prompt, wider analytics, experience points, widgets, Health Connect.

**Any time:** Sinhala text. Strings are ready in `values/strings.xml`.

## Test coverage

Automated in CI: scoring, partial completion, streaks, savings and money, quiet hours, leap years, setup import, PIN and backup crypto; on an API 34 emulator, encrypted storage and reopening, history rules, setbacks, backup round trip, PIN throttling, reminder privacy, first launch, activity recreation, private screens and a tour of every screen.

Not covered yet:

- Behaviour on a physical phone, including fingerprint unlock and the manufacturer's battery limits
- Alarm delivery after a real device restart or timezone change
- The system file picker during backup and restore (the encryption and data round trip are tested)
- Migrations between versions, because version 1 is the first schema
- Overnight sleep and duplicate transactions, which belong to Phases 2 and 3
- Android versions other than API 34
