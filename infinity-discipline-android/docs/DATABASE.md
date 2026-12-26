# Database

Room, version 1, file `infinity.db`, encrypted with SQLCipher. The exported schema is in `app/schemas`.

## Conventions

- Local dates are ISO text (`2027-01-03`). A record keeps the calendar date it was made for, whatever the timezone later becomes.
- Instants are epoch milliseconds in UTC.
- Money is an integer in minor units. Goal values are integers in hundredths. Baselines are decimal text.

## Tables

| Table | Purpose | Key and links |
| --- | --- | --- |
| `user_profile` | One row of personal details | `id` = 1 |
| `habits` | Name, look, dates, reminder, archive state | `id` |
| `habit_rule_history` | Type, target, weight and weekdays from a date onwards | `habitId` + `effectiveFrom`, → habits |
| `habit_logs` | What was recorded for a habit on a date | `habitId` + `date`, → habits |
| `daily_scores` | Final score of each ended day | `date` |
| `recovery_trackers` | Tracker settings, savings baseline, reasons | `id`, `linkedHabitId` → habits |
| `recovery_events` | Setbacks | `id`, → recovery_trackers |
| `recovery_confirmed_days` | Days confirmed as successful | `trackerId` + `date`, → recovery_trackers |
| `urge_sessions` | Urges, countdown end, outcome | `id`, → recovery_trackers |
| `tasks` | Daily priorities | `id` |
| `goals`, `milestones` | Goals and their steps | `id`, milestones → goals |
| `achievements` | Earned badges, only ever added | `key` |
| `notification_preferences` | Daily prompts | `key` |

`habit_rule_history` covers both HabitSchedule and HabitWeightHistory from the brief. One versioned row holds everything that affects a score, so the schedule and the weight of a past day cannot disagree.

## History rules

- Editing a habit adds a rule version from today. Earlier versions stay.
- Archiving adds a suspended version. Restoring adds an active one.
- Deleting a habit deletes its logs and rules. Final scores stay.

## Migrations

1. Change the entities and raise `InfinityDatabase.VERSION`.
2. Add a `Migration` to `MIGRATIONS`. There is deliberately no destructive fallback, so a missing migration fails loudly instead of deleting data.
3. Add new tables to `TABLES`, parents before children, so backups include them.
4. Commit the new schema JSON and test the migration from every earlier version with `MigrationTestHelper`.

## Planned tables

Routine templates and activities, focus sessions, projects, workouts, exercises, sets, body measurements, sleep and wellbeing records (Phase 2). Accounts, transactions, budgets and the purchase waiting list (Phase 3). Weekly reviews (Phase 4).
