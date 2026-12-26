# Development

## Structure

| Package | Contents |
| --- | --- |
| `core` | Scoring, streaks, savings, reminders and goal calculations. Pure Kotlin, unit tested. |
| `data` | Room database, repository, DataStore settings, backup, setup import. `Snapshot` is the live read model that every screen uses. |
| `security` | Keystore key wrapping, PIN hashing, backup encryption, app lock. |
| `notify` | Notification channels, alarms, receivers, daily worker. |
| `ui` | View models, navigation, theme, shared components, screens. |

`AppContainer` in `InfinityApp.kt` wires these together by hand.

## Text

All text is in `res/values/strings.xml`, ready for a Sinhala `values-si`. To add text, write `tr("New text")` in a composable or `ctx.tr("New text")` elsewhere, then run `python3 tools/extract_strings.py`.

## Scoring rules

- Daily score = 100 × completed weight ÷ applicable weight. No applicable habits means no score.
- Duration, quantity and minimum habits earn `value ÷ target`, capped at 1.
- Maximum limits earn full weight up to the limit, then fall in a straight line to zero at twice the limit.
- Yes/no, scheduled and avoidance habits need confirmation. Unconfirmed days count as missed once the day ends, and can be corrected by going back to that day.
- Excused (reason required) and unscheduled habits leave the calculation.
- Planned recovery days earn full weight when the recovery is confirmed.
- A day is final after midnight. Editing an earlier day rescores only that day, with the rules in force then.
- The consistency streak counts scored days at 70 or above.
- Recovery streaks count full 24-hour days since the last recorded occurrence. The success rate counts only confirmed days.

## Security

- The database is encrypted with SQLCipher. Its random 256-bit key is wrapped by an AES key in the Android Keystore.
- PINs are stored as a salted PBKDF2-HMAC-SHA256 hash, itself wrapped by the Keystore key. Every fifth wrong attempt adds a wait, from 30 seconds up to 15 minutes.
- Backups use AES-256-GCM with a key derived from the password. A forgotten password cannot be recovered.
- Android cloud backup and device transfer are switched off for all app data.
- Private screens set `FLAG_SECURE`. On Android 13 and later the recent-apps preview is hidden everywhere.
- The biometric unlock is a convenience over the PIN. It opens the interface and is not bound to the database key.

## Reminders

Reminders use inexact alarms (`setAndAllowWhileIdle`), which need no special permission. Android may deliver them late, and some manufacturers' battery settings can stop them. Alarms are planned again after a restart, an app update and a clock or timezone change.

## Signing

Android installs an update over an older version only when both have the same signature.

**Debug builds** use the key in the `INFINITY_DEBUG_KEYSTORE` secret (a base64 keystore with store and key password `android` and alias `androiddebugkey`). Without the secret, CI creates a key and keeps it in the Actions cache, which GitHub removes after 7 days without use. The next build then has a new signature, and installing it means removing the old app first. Restore a backup afterwards.

**Release builds** run from the *Infinity Discipline - signed release* workflow and need these secrets:

- `INFINITY_RELEASE_KEYSTORE` (base64)
- `INFINITY_RELEASE_KEYSTORE_PASSWORD`
- `INFINITY_RELEASE_KEY_ALIAS`
- `INFINITY_RELEASE_KEY_PASSWORD`

GitHub shows the Run button for a manual workflow only when its file is on the default branch. Never commit a keystore.

## Tests

- `./gradlew testDebugUnitTest`: calculations, crypto, setup import.
- `tools/device_tests.sh`: storage, first launch and a tour of every screen on an emulator. CI runs it on API 34.

CI pushes the APK, test logs, screenshots with test data and the Room schema to the `infinity-discipline-ci-output` branch. Each run overwrites it.
