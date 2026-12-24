# Build and first test

## Build

1. Extract the ZIP.
2. Open the extracted `Finzy` project root in the latest stable Android Studio.
3. Allow Android Studio to use its embedded JDK and install the requested Android SDK components.
4. Wait for Gradle sync to finish.
5. Run `app` on the connected Galaxy S25 Ultra, or use `Build > Build APK(s)`.
6. The debug APK is normally created at `app/build/outputs/apk/debug/app-debug.apk`.

The wrapper is pinned to Gradle 8.13 and includes the official distribution checksum. Do not remove the checksum merely because Gradle enjoys turning every simple task into a trust exercise.

## First setup

1. Complete onboarding and select your bank. If you are updating, select it under `Settings > Your bank`.
2. Open `Settings > Automatic transaction tracking`.
3. Enable capture and open Android notification-access settings.
4. Grant notification access to Finzy.
5. Keep transaction notifications enabled for your bank's app and message previews enabled for Samsung Messages or Google Messages.
6. Allow Finzy to post its own confirmation notifications.

## Before updating an existing install

Create a backup first with `Settings > Backup`. This version upgrades the database, and the previous version cannot open it afterwards. Balances from the old version were calculated, so they show "Not confirmed by your bank" until the next bank message states one.

## Test order

1. Add a manual test transaction and confirm the base app database works.
2. Make a small ADCB card purchase and confirm it appears as an expense, and that the account shows the balance from the message.
3. Verify a `Cr.` alert appears as income and a salary alert uses the Salary category.
4. Verify an outgoing transfer appears under Transfers.
5. Confirm a pending refund does not change the account balance.
6. Import a copy of an ADCB CSV through `Settings > Import ADCB statement`.
7. Review the preview before importing.
8. Import the same file again and confirm the rows are reported as duplicates rather than added twice.
9. Change the category of a captured transaction. Confirm the row stays in the list and Finzy offers to update past transactions from the same merchant.
10. Open `Settings > Automatic transaction tracking > Review messages Finzy could not read`.

Android permissions must not show SMS access. If `Read SMS` or `Receive SMS` appears, stop using that APK because it was not built from this privacy version.
