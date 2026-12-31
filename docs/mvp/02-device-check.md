# M2.5.5 · Mehr Iran acceptance checks

[SMS plan](02-sms.md) · [Automated inbox scenario](../../app/src/test/java/ir/finosha/data/sms/InboxFlowTest.kt)

## Automated coverage

Run `./gradlew :app:testDebugUnitTest`. The inbox scenario uses a synthetic SMS provider, Android calendar conversion, local preferences and in-memory Room. No real messages are needed.

| Action | Expected |
| --- | --- |
| Choose a signed debit without manually entering account digits | Extract 1234, save the binding and leave the ledger empty |
| Scan an inbox with one valid debit, an OTP and a second debit with an inconsistent balance | One save, one ignored, one discrepancy |
| Open review | Show expected 4,000,000 vs reported 6,500,000 rials. Do not add an entry |
| Scan again | One duplicate. History still contains only account creation and the first debit |
| Enable automatic intake | The scheduler contains the inbox watch |
| Revoke access and disconnect | Block reads, cancel the watch and retain the saved debit |

## Physical phone · pending

Use a test installation containing M2.5.4 or later. The previous Picker 0.2.52.1 predates the parsing fixes. Keep existing installations and real data intact.

1. Deny SMS access. Confirm manual entry still works. Grant access from the app if the device allows it.
2. Create a test account in rials without card or account digits. Choose a known opening balance and minute before the first test movement. If using an earlier message's ending balance, set opening after that earlier minute.
3. Select a Mehr sender and a debit with the sign before the amount. Check the masked account, direction, amount and bank time. Cancel once, then confirm. No entry should appear until scan.
4. Scan, compare balances, then repeat. Check a discrepancy in review. Refresh must not change the balance. Remove a test entry and scan again. It must remain deleted.
5. Enable automatic intake. Test while locked and after a reboot. Note actual delay and whether manual scan duplicates anything. Do not confuse scheduling a watch with verified delivery.
6. Revoke access and disconnect. Verify later messages cannot change the ledger. Reopen offline and check existing history.

Record phone model, Android version, app version, step, counts, and any field-specific error. Keep real message text, numbers, credentials and balances out of issue reports.
