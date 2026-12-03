# Infinity Finance – Personal Wealth Manager

Native Android app (Kotlin, Jetpack Compose, Material 3, Room, MVVM, Coroutines/Flow, WorkManager,
BiometricPrompt, Android Keystore). Works fully offline. No ads, trackers, analytics or internet permission.

Package: `com.infinitydesigners.finance` · Android 10 (API 29) to Android 16 · Version 1.0

## Install on your phone (no computer needed)

1. Open this repository on your phone → **Releases** → newest **Infinity Finance v1.0 (build N)**.
2. Download **Infinity_Finance_v1.0.apk** and open it.
3. If Android asks, allow your browser / Files app to **install unknown apps**, then tap **Install**.
4. On first launch, confirm the starting figures (budget, balances, fixed deposit, money market).

Every push to `main` runs the unit tests and builds a new APK automatically (GitHub Actions).
The build keeps the same signing key, so newer builds install over older ones without losing data.
Still, create a backup first (Settings › Backup) before updating.

## What is implemented

- **Home dashboard**: large colour-coded daily allowance ring, spent / remaining today, strict and adaptive
  allowances, monthly spend & remaining budget, compulsory and outstanding payments, emergencies, income,
  cash flow, liquid funds, investments, estimated returns, net worth, colour-coded month calendar with
  payment-due markers, upcoming payments, rule-based insights, quick-add shortcuts, privacy (hide amounts) button.
- **Budget**: editable LKR 100,000 budget per month (new month periods created automatically, history kept),
  Mode A strict and Mode B adaptive daily limits (dynamic month length, never negative, deficit shown separately),
  optional emergency reserve inside the budget, configurable alert thresholds (50/75/90/100%).
- **Alerts**: threshold-crossing notifications only (no spam), over-limit confirmation dialog
  (Cancel / Save anyway / Mark as emergency), red banner, vibration, 5 notification channels, in-app alert history.
- **Transactions**: expense, income (gross, platform & withdrawal fees, net), transfers, refunds linked to originals;
  categories (create, rename, archive), accounts, merchants and categories remembered, receipt photo,
  personal/business, essential/discretionary, emergency flag; edit, delete, duplicate, search, filter.
  Home-screen quick-add widget.
- **Ledger rules**: transfers, ATM withdrawals and FD / money-market deposits are never expenses;
  credit-card purchases count once; card bill payments are transfers; refunds reduce spending;
  every transaction freezes its exchange rate and LKR amount.
- **Monthly Commitments**: Internet, ChatGPT (USD 20), Claude AI (USD 20), Google Drive, Loan preloaded;
  monthly / weekly / quarterly / annual / custom schedules; reserved before the daily limit; mark paid creates
  exactly one linked expense; estimate vs actual; skip; reminders 7/3/1 days (configurable); overdue status;
  payment history; amount changes apply to future occurrences only.
- **Currencies**: LKR, USD and any other code; manual dated rates (offline), FX fee, card markup, actual-charged override.
- **Investments**: fixed deposits (Actual/365 simple interest on the contracted rate, never AER; WHT; monthly or
  maturity payout; optional compounding; day-count choice; bank-quoted maturity; renewal/withdraw/early close
  with penalty – tracking only; maturity countdown and reminders 30/14/7/3/1 days), Commercial Bank presets
  (editable reference values), money market accounts (daily eligible-balance interest, rate history with
  effective dates, minimum balance rule, deposits/withdrawals, credited interest & tax).
- **Planning**: investment comparison calculator (hypothetical only), financial runway (FDs excluded by default),
  net worth (assets, liabilities, liquid vs locked, history), goals (3M / 5M / 10M / custom), loan tracker,
  purchase affordability checker and 24-hour waiting list.
- **Reports**: daily line, weekly and monthly bars, category donut, income vs expenses, essential/discretionary,
  emergency, business/personal, fixed/variable splits, budget utilisation, largest purchases, frequent merchants,
  subscriptions, investment earnings, net-worth growth, custom ranges, comparison with previous period, filters
  (with/without emergencies, one-off purchases), statistics and month-end projection. CSV and PDF export.
- **Financial Discipline**: budget and no-spend streaks, compliance %, weekly challenge, discretionary reduction
  target, milestones, transparent 0–100 health score with every rule explained (emergencies not penalised).
- **Notifications**: morning allowance (07:00), evening summary (21:00), weekly and monthly summaries,
  payment and investment reminders – all individually configurable. WorkManager is used, so delivery survives
  restarts and respects battery limits; times are close to, not guaranteed exactly at, the configured time.
- **Security**: fingerprint (BiometricPrompt), optional PIN (salted hash encrypted with an Android Keystore key),
  auto-lock with timeout, hide amounts, optional screenshot blocking, Android cloud backup disabled.
- **Backup**: full database backup to any location the user picks (including Google Drive via the system picker),
  optional AES-256-GCM password encryption, restore with replace warning (no duplicates), CSV export.
- **CSV statement import**: column mapping (posting / effective date, description, debit, credit, reference),
  date formats, review screen, category suggestions, duplicate detection, ATM → cash transfer suggestion.

Not included in v1.0: automatic online exchange-rate updates (the app has no internet permission by design –
rates are entered manually) and PDF statement import.

## Money accuracy

All amounts are stored as `Long` minor units (cents); rates as `Long` scaled by 10,000; calculations use
`BigDecimal` – no floating point. Unit tests in `app/src/test` cover the acceptance criteria
(LKR 56,770 variable budget, LKR 1,831.29 / 1,892.33 daily limits, LKR 70,890.41 FD interest,
06 Mar 2027 maturity, transfers / ATM / FD / card payments not counted as expenses, commitment not double counted,
historical FX unchanged, threshold levels, edit/delete balances).

## Build on a computer (optional)

Requirements: Android Studio (Ladybug or newer) with JDK 17.

- Open the folder in Android Studio and press **Run**, or
- Command line (Windows): install Gradle 8.11 and run `gradle assembleDebug` in the project folder.
  The APK is written to `app\build\outputs\apk\debug\Infinity_Finance_v1.0.apk`.
- Tests: `gradle testDebugUnitTest`.

### Release signing

1. Create a key: `keytool -genkeypair -v -keystore infinity-release.jks -alias infinity -keyalg RSA -keysize 2048 -validity 10000`
2. Create `keystore.properties` in the project root (never commit it):
   ```
   storeFile=infinity-release.jks
   storePassword=...
   keyAlias=infinity
   keyPassword=...
   ```
3. Run `gradle assembleRelease` → `app/build/outputs/apk/release/Infinity_Finance_v1.0-release.apk`.
