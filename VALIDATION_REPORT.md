# Validation report

## ADCB notification parser

The parser was compiled with Kotlin/JVM and executed against the five supplied notification formats plus additional debit, deducted, foreign-currency, OTP, and balance-only cases.

Validated behavior:

- `Cr.` transaction -> income
- `Dr.` transaction -> expense
- `credited` and salary -> income
- `deducted` or `debited` -> expense
- outgoing Mobile App / Internet Banking transfer -> outgoing transfer category
- debit card used -> expense with merchant extraction
- amount-first foreign transaction such as `3.65 USD` -> foreign expense
- foreign fee percentage -> parsed separately
- refund notice saying credit will arrive later -> pending refund, not added to the balance yet
- later matching credit -> completed refund income
- available balance -> stored as the account balance; a message without one keeps the last balance and marks it out of date
- balance-only alerts update the balance and create no transaction
- one-time codes rejected

## ADCB CSV parser

The supplied statement was parsed locally using the same Kotlin parser included in the app.

- 276 transaction rows parsed
- 222 ordinary expense rows
- 21 outgoing transfer rows
- 24 income rows
- 9 refund rows
- zero dated transaction rows rejected
- opening balance + credits - debits reconciled exactly with the statement closing balance

Outgoing transfers are imported as expenses in the `Transfers` category so the bank-account balance and total assets do not gain a fake external account. The note tells the user to edit the row into an internal transfer when it was actually between their own accounts.

## Static privacy checks

- only three manifest permissions: internet, network state, and app notifications
- no `READ_SMS` or `RECEIVE_SMS`
- no Firebase runtime or build dependency
- no Retrofit or OkHttp runtime dependency
- no automatic Play update network check
- Android cloud backup disabled
- no key material or service configuration file
- no bundled native `.so` file
- only `CurrencyRateClient` opens a background network connection
- all 223 XML files parsed successfully
- source archive and supplied CSV are not copied into the final project

## Automated tests

Run `./gradlew :core:banking:test testDebugUnitTest` with JDK 21. The tests cover the parsers, duplicate detection, account matching, balances, learned categories, the upgrade of an existing database to version 6, and alerts passing through the full capture pipeline.

They do not cover how the screens look, or real notifications on a phone. Check those with the steps in `BUILD_AND_TEST.md`.
