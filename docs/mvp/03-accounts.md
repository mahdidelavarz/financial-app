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
- If SMS import already recorded the movement, do not add it manually. Matching those records is M3.3.

## Limits and follow-up

The initial repository loads all local entries on ledger invalidation. Measure on-device after large imports before choosing paging or cached summaries. Until M3.3, two imported transfer sides still appear as ordinary movements. Do not infer transfers solely from equal amounts.

[Dashboard plan](README.md)
