# Finzy

Finzy is a privacy-focused Android expense manager based on the Apache-2.0 Expense Manager project by Naveen Kumar Kuppan.

This build adds local bank notification tracking (a dedicated ADCB parser plus basic support for other banks), balances taken from bank messages, learned merchant categories, and exact ADCB CSV statement import while removing telemetry, remote configuration, automatic update checks, direct SMS access, and cloud database backup.

## Privacy defaults

- no `READ_SMS` or `RECEIVE_SMS`
- no bank login or account connection
- no Firebase analytics or crash reporting
- no transaction or statement upload
- AED and USD/AED conversion work offline
- other historical currency conversions use a public exchange-rate table without sending transaction details

## Start here

- `FINZY_READ_ME_FIRST.md`
- `SECURITY_AUDIT.md`
- `VALIDATION_REPORT.md`
- `BUILD_AND_TEST.md`

The original project documentation is preserved in `UPSTREAM_README.md`, and its Apache 2.0 license remains in `LICENSE`.
