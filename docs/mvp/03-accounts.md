# M3 · Multiple accounts

| Step | Acceptance |
| --- | --- |
| M3.1 · Accounts and balances | Create a second account, switch, record an expense, and see the selected balance and combined total change. |
| M3.2 · Transfers | Move money between two accounts in one transaction. The combined balance and income/expense totals must not change except for a separately recorded fee. |
| M3.3 · SMS reconciliation | Reconcile the two bank messages with an existing transfer, including delayed or missing sides, without double counting. |
| M3.4 · Device checks | Reopen offline, verify balances and history, and check two accounts at the same bank with a shared sender. |

## M3.1 · Decisions

- Open همه حساب‌ها on the dashboard to switch or add. Keep the original primary ID, generate a UUID for each additional draft, and select the new account only after Room emits the committed row. Cancel returns to the previous account. A cold start defaults to the original account.
- Use distinct account names at the same bank so that the selector and entry form identify the target. Keep account IDs independent of names, card digits and bank names.
- Read all accounts and entries in a single Room snapshot. Keep soft-deleted entries for restoration. Derive each balance with the existing ledger rules. The exact total includes negative balances and excludes deleted entries. If the final total cannot be represented in signed 64-bit rials, display an out-of-range message. No schema change.
- The time beside each account is its latest active transaction, falling back to the opening time. It does not certify the bank's current balance. The overview combines local records, including accounts with no SMS connection. The visibility toggle also masks the combined figure and picker balances.
- Each opted-in account keeps its own sender, confirmed suffix, start time and checkpoint. A shared Android scheduler checks active accounts separately. Disconnecting one must leave the others running. Reject a second binding with the same sender and suffix. A legacy binding with no hint needs reconnection before sharing a sender.

## M3.2 · Manual transfers

- With two or more accounts, tap انتقال on the source dashboard. Select the destination explicitly. Enter the principal and optional source fee in the dashboard unit. The Jalali timestamp must be at or after both openings.
- Use a shared transfer UUID for the two signed TRANSFER entries and a separate :fee expense when positive. The composite account and entry key keeps the legs distinct. Only the fee affects spending. No schema change.
- Preview both ledgers before writing in one Room transaction. Confirm the exact worsened negative balance including fees. Check the balance again on retry. Persist history for every changed row.
- Tap either side or its fee to delete or restore the entire group. To correct an amount, delete and recreate. Never edit one side independently.
- If SMS import already recorded the movement, do not add it manually.

## M3.3 · Reconcile SMS with an existing transfer

- Match each side independently. Always use bank time in Tehran, ignoring delivery latency. Require the configured sender and account suffix, signed amount and reported balance. A missing side never causes a new posting. The transfer sheet shows the link state per side.
- Allow five bank minutes either way. Require a unique candidate and no intervening unrelated activity. Allow the debit before or after a separate fee, or a debit including the fee. Conflicts stay in review. Outside the window normal import rules apply. Check bank time when entering a transfer.
- Room v2 adds transfer_sms by automatic migration. Store only the inbox source key and composite ledger key. Link and duplicate check share one transaction. Links survive deletion, restoration and restart. No raw SMS, bank number or OTP is copied to this table.
- This does not convert a pair of previously posted movements into a transfer. Do not post a second manual transfer for them.

## M3.4 · Integration and device checks

Automated coverage uses Robolectric, a simulated inbox, DataStore and on-disk Room. See InboxFlowTest.sharedSenderAndLateCreditSurviveOfflineReopen and LedgerDaoTest.upgradeFromV1PreservesExistingAccountAndMovement.

Physical device checklist (pending):

1. Upgrade with existing data. Check previous balances and history. Select two distinct account suffixes from one bank sender.
2. With two test accounts starting at 9,000,000 rials each, record a 2,500,000 rial transfer plus 100 rials fee. Expect 6,499,900 and 11,500,000, total 17,999,900. Only 100 rials count as spending.
3. Scan the debit alone. Force-stop, enable airplane mode and reopen. Check both balances, the three history rows and only the source marked linked.
4. Receive the delayed credit and rescan both accounts twice. Expect two linked sides, unchanged totals and no extra entries. Delete and restore the transfer, rescan and verify the links remain.
5. Verify OS permission revocation and background delivery on the actual phone. Do not include real message contents in reports.

## Limits and follow-up

The initial repository loads all local entries on ledger invalidation. Measure on-device after large imports before choosing paging or cached summaries. Two SMS entries imported before manual transfer creation still appear as ordinary movements. Do not infer transfers solely from equal amounts.

[Dashboard plan](README.md)
