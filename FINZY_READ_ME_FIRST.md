# Finzy privacy build

This source is the uploaded Expense Manager app adapted for:

- bank-app notification capture: ADCB has its own parser, and any other bank uses a basic one whose results are marked "Please check"
- bank text messages read only from the notifications your messaging app shows
- account balances taken from bank messages, never calculated
- merchant categories learned from your corrections
- no direct SMS permission
- correct credit, debit, salary, card-use, transfer, refund, and foreign-currency classification
- exact local import of the supplied ADCB CSV format
- offline storage, with internet used automatically only for foreign exchange rates (USD to AED works offline)

Read `SECURITY_AUDIT.md`, `VALIDATION_REPORT.md`, and `BUILD_AND_TEST.md` before building.

## Adding a bank

Add one file, `core/banking/src/main/kotlin/com/naveenapps/expensemanager/core/banking/banks/XyzParser.kt`, containing `object XyzParser : BankParser`. The file and the object must have the same name. The build registers it and it appears in the bank lists. Use `AdcbParser.kt` as the example, and add a test with real messages from the bank.
