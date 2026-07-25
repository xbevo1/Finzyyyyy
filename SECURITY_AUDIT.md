# Finzy privacy and security review

## Original source findings

The original source included these privacy or security concerns:

- Firebase Analytics and Crashlytics telemetry
- Firebase Remote Config
- a Google Play in-app update check during app startup
- Android cloud backup enabled for the app database
- a FileProvider path covering the full shared external-storage tree
- a hardcoded database-backup password
- unused Firebase, Retrofit, OkHttp, Play update, and publishing entries in the dependency catalog
- an unnecessary Sonatype snapshots repository

Those items were removed or replaced in this privacy build.

## Current notification access

- The manifest does not request `READ_SMS` or `RECEIVE_SMS`.
- The notification listener accepts only the two official ADCB application package names plus Google Messages and Samsung Messages.
- Messages-app notifications are accepted only when the visible sender name contains `ADCB`.
- The listener reads only notification content already displayed by Android. It does not query the SMS inbox.
- OTP, verification, promotion, and balance-only messages are rejected.
- Matching notifications are reduced to type, amount, currency, merchant, date, and optional foreign fee.
- Raw notification text, available balances, account numbers, and card numbers are not stored.
- A malformed notification is isolated so it cannot terminate the listener's processing scope.

## Statement import

- ADCB CSV files are selected through Android's local document picker.
- The parser reads the file locally and does not upload it.
- Debit and credit columns are mapped independently. Available balance is not mistaken for a transaction amount.
- Stable local IDs prevent importing the same statement rows twice.

## Network behavior

The only automatic network code is `CurrencyRateClient`.

- AED transactions require no network request.
- USD to AED uses the fixed 3.6725 rate locally.
- Other currencies request a public historical currency table using only the source currency and calendar date.
- No amount, merchant, notification, statement, account, card, user, advertising ID, or device identifier is included.
- HTTPS is required and cleartext traffic is disabled.
- The response is cached locally.

The app still contains explicit buttons that can open the system browser, Play Store, email app, or Android share sheet. Those actions happen only after the user taps them and no financial database content is attached unless the user explicitly chooses a generated export file.

## Local security

- Firebase Analytics, Crashlytics, Remote Config, and automatic Play update checks are absent.
- Android cloud backup is disabled.
- Manual database backups require a user-supplied password of at least eight characters and are encrypted by the backup library.
- No password, API key, signing key, service-account file, or `google-services.json` is bundled.
- Shared file access is limited to the app's own external-files and cache directories.
- No native `.so` libraries were found.
- The included Gradle Wrapper JAR SHA-256 is `c5a643cf80162e665cc228f7b16f343fef868e47d3a4836f62e18b7e17ac018a`, an official published Gradle wrapper checksum.
- The Gradle 8.13 download has an explicit SHA-256 checksum in `gradle-wrapper.properties`.

## Remaining limits

This is a static source-code review, not a proof that no bug exists. A release APK still needs a successful Gradle build, lint/dependency resolution, an APK malware scan, and on-device network observation. The Room database is protected by Android's application sandbox but is not additionally encrypted at rest in this version.
