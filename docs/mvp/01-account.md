# M1 · Track one account offline

**Status** — Requirements agreed (Q1–Q13). Money and balance rules implemented in plain Kotlin with tests. Room storage and the repository are in place. M1.5 connects the first account to the live dashboard. M1.6 adds manual transaction controls. M1.7 covers integration checks. A phone demo remains pending.

**User story** — I can check my balance after entering a purchase and fix a typo without losing track of the amount.

## Decisions

- Users create accounts manually because messages may lack identifying details.
- Purchases can be added and edited manually. The dashboard works offline.
- No sign-in. Defer SMS, category prompts, reports and multiple accounts.

## Agreed account rules

| Decision | M1 behavior |
| --- | --- |
| Account model | A financial account groups its ledger entries. M1 supports bank accounts only. A card is not a separate balance. |
| Required fields | Account name, bank, opening balance and the date and time of the opening balance. |
| Optional fields | Last four card digits, account identifier suffix, color and description. |
| Money | Store integer rials. Default to displaying toman and let users switch to rials. Changing units preserves the stored amount. Never round: show 1,234,567 rials as 123,456.7 toman and accept at most one decimal digit in toman input. |
| Current balance | Read-only. Calculate it as the opening balance plus the signed changes of all active entries. Users can correct a transaction or record an audited adjustment to reconcile a difference. |
| Opening balance | Editable after creation. Record the previous and new values in the audit history and recalculate the balance. |
| Negative balance | If any change would lower the balance to a negative amount, show the projected balance and let the user cancel or continue. |

## Manual transaction decisions

- **Q5 · Types.** Income increases the balance. Expense decreases it. Adjustment corrects the balance in either direction and stays separate from income and expenses.
- **Q6 · Fields.** Require account, amount, type, date and time. Title and description are optional. Defer categories and attachments.
- **Q7 · Corrections.** Allow edits, soft deletion and restoration. Preserve previous values in an internal audit history. Recalculate the affected account balance after each change.
- **Q8 · Opening balance.** Reject manual entries and edits dated before the opening balance timestamp. Explain the earliest permitted date and time. This prevents counting a purchase already reflected in the opening balance twice. Decide how to handle older SMS records separately in M2.
- **Q9 · Calendar.** Display Jalali dates by default.
- **Q10 · Opening balance typos.** Let users correct the opening balance itself, with an audit event. An adjustment would leave a misleading history. Proposed: the opening timestamp is editable too, but reject a time later than the earliest active entry.
- **Q11 · Negative results.** Apply the same warning to new entries, edits, deletions, restorations, downward adjustments and opening balance corrections. Proposed: skip it when the change raises an already negative balance.
- **Q12 · Uneven rials.** Display and edit amounts that are not multiples of 10 rials exactly.
- **Q13 · Sign-in.** Do not require sign-in until sync exists. Provide a backup export before anyone relies on the app for real data, because uninstalling deletes local records.

## Acceptance example

Use fictional amounts in toman.

1. Create an account with an opening balance of 1,000,000.
2. Record a purchase of 120,000. The balance becomes 880,000.
3. Correct that purchase to 100,000. The balance becomes 900,000 and history shows one purchase.
4. Close and reopen offline. Verify the same balance and purchase.

## Additional account checks

- Verify that neither the dashboard nor account settings allow direct edits to the current balance. With a balance of 900,000 toman, record a downward adjustment of 20,000. Verify a balance of 880,000, an unchanged opening balance, one new audit event and unchanged expense totals.
- Save an account without optional fields. Verify that each required field is enforced and that zero is a valid opening balance.
- Enter 500,000 toman. Switch to rials and verify 5,000,000 rials. Switch back and verify 500,000 toman.
- From 500,000 toman, enter a purchase of 600,000. Cancel the warning and verify that no purchase was saved. Repeat and confirm. Verify one purchase and a balance of −100,000 toman.

- Create an account with 100,000 toman by mistake and record a purchase of 20,000. Correct the opening balance to 1,000,000. Verify a balance of 980,000, one audit event with both values, no adjustment entry and expenses of 20,000.
- Store 1,234,567 rials. Verify 123,456.7 toman. Save it unchanged from the toman form and verify 1,234,567 rials. Reject 123,456.75 toman.
- From an opening balance of 0, record 500,000 income and 400,000 expense. Delete the income. Verify a warning showing −400,000 toman. Cancel and verify the balance is still 100,000.

## Transaction checks

- After step 4, delete the corrected purchase. Verify the balance returns to 1,000,000 toman. Restore it once and verify 900,000. Confirm the original amount, correction, deletion and restoration remain traceable.
- With an opening balance set at 15:00, reject a new purchase at 14:59 on the same day. Accept one at 15:00. Reject an edit moving it to 14:59 without changing the saved purchase or balance.
- Verify that the account and transaction screens show Jalali dates on first use.
- Save an expense without a title or description. Verify that a missing required value prevents saving.
- Starting at 1,000,000 toman, record 200,000 income, 50,000 expense, a downward adjustment of 30,000 and an upward adjustment of 10,000. Verify a balance of 1,130,000, income of 200,000 and expenses of 50,000.

## M1.2 · Local persistence

[FinanceDatabase](../../app/src/main/java/ir/finosha/data/local/FinanceDatabase.kt) owns schema v1. [LedgerDao](../../app/src/main/java/ir/finosha/data/local/LedgerDao.kt) writes one account or ledger change per transaction. Keep a single database instance at application scope when wiring M1.3.

- An account owns an opening amount and instant. Entries use signed integer rials and a key scoped to the account. Deleted rows remain available for restoration.
- Read the ledger to derive balances and totals. The initial implementation loads one account's history into memory on each write. Revisit this before bulk SMS imports.
- A write replays the change through the domain preview. A rejection or confirmation request leaves all tables untouched. On confirmation, resubmit the same change with the displayed projected balance in rials. A different negative projection requires fresh confirmation.
- The append-only DAO records before and after JSON in audit_log in the same transaction. Creation has no previous snapshot. Account events have no entry ID. History is local and is not a backup.
- Run `./gradlew :app:testDebugUnitTest --tests 'ir.finosha.data.local.LedgerDaoTest'` with JDK 21 for Robolectric API 36. Commit the generated Room schema with each schema change and supply a migration before increasing the version.

## M1.3 · Repository and dependency injection

- [LedgerRepository](../../app/src/main/java/ir/finosha/domain/LedgerRepository.kt) exposes accounts, an observable ledger, account creation and confirmed writes. Callers use integer-backed Rial values and domain models.
- [RoomLedgerRepository](../../app/src/main/java/ir/finosha/data/RoomLedgerRepository.kt) reads account and entry rows together. An unknown account emits null. A new subscription immediately reads the current state. Each invalidation re-reads one account and suppresses identical snapshots.
- [AppModule](../../app/src/main/java/ir/finosha/di/AppModule.kt) binds a single repository, database and theme store per application. The activity already uses the injected theme store. Keep database access out of composables.
- [Repository tests](../../app/src/test/java/ir/finosha/data/RoomLedgerRepositoryTest.kt) exercise Hilt bindings against Room with Robolectric. The account setup ViewModel consumes the interface.

## M1.4 · First account setup

[AccountSetupViewModel](../../app/src/main/java/ir/finosha/ui/account/AccountSetupViewModel.kt) observes the first account and its ledger. If it finds none, the [setup screen](../../app/src/main/java/ir/finosha/ui/account/AccountSetupScreen.kt) offers manual creation. A read failure shows a retry action. The first account uses a stable primary key to prevent duplicate creation.

- Enter a bank, account name, amount and local Jalali opening date and time. Switch units to convert the entered amount exactly. Confirm a negative opening before saving.
- Optional details include the last four card digits, account suffix, palette ID and notes. Save only fictional data until backup is available.
- Close and reopen offline. Verify that the dashboard loads the saved account directly.
- Run the [account tests](../../app/src/test/java/ir/finosha/ui/account/AccountSetupTest.kt) with the app test suite. Account editing, live transaction history and entry creation remain outside this step.

## M1.5 · Live dashboard

The initial screen observes the primary account key used in M1.4. A missing account opens setup. A failed read shows a retry action. After creation, the committed Room snapshot switches the screen to [HomeScreen](../../app/src/main/java/ir/finosha/ui/home/HomeScreen.kt).

- Show the saved account name, bank, Jalali opening time and current calculated balance. Switching units changes only presentation. Hiding the balance must survive a ledger update.
- Show active transactions newest first. If none exist, show an empty state. Fictional data is confined to previews and tests. Tap an active row to edit it or open the deleted list to restore a row.
- [LiveDashboardTest](../../app/src/test/java/ir/finosha/ui/LiveDashboardTest.kt) drives Room through the repository while the activity stays open. The setup tests cover creation and activity recreation.
- This release uses schema v1 unchanged. A first-account dashboard does not yet support account selection or backup.

## M1.6 · Manual transactions

- From the dashboard, use ثبت تراکنش to add an expense, income or adjustment. The account and current display unit come from the dashboard. Enter a positive magnitude and choose the direction for an adjustment. A title and notes are optional.
- Tap a row to edit or soft-delete it. Confirm deletion separately. Open حذف‌شده‌ها to restore an item. Deleted entries do not count toward the current balance.
- Use اصلاح موجودی اولیه for an incorrect starting amount or timestamp. This operation does not add a transaction. A starting amount of zero is valid.
- [EntryViewModel](../../app/src/main/java/ir/finosha/ui/entry/EntryViewModel.kt) keeps the draft and the exact change awaiting confirmation. If a write would worsen a negative balance, the [editor](../../app/src/main/java/ir/finosha/ui/entry/EntrySheet.kt) presents the projected amount. Cancellation leaves the ledger untouched. Room validates the projection again when confirmed.
- Account setup and transaction entry use the same local Jalali parser. A new entry defaults to the current minute. Edits retain the original timestamp precision when the displayed date and time are unchanged.

## M1.7 review

- A repeated save cannot accept a warning. Confirmation belongs to the displayed draft. Editing or cancelling invalidates it. Room checks the projected balance again before writing.
- Validate income and expenses independently even when the net balance fits. When an intermediate sum overflows, compute the exact final balance before deciding whether to reject the change.
- The Room tests reopen a file-backed database across changes, verify balances and history, and simulate audit failures to check rollback. The UI tests include cancelling a deletion that would leave the account negative.
- Totals scan entries without allocating filtered lists. The 10,000-entry test checks correctness only. Reads still load the ledger and the dashboard sorts rows. Measure on a phone before scaling to bulk imports.

**Phone check pending.** Complete the acceptance demo offline, force-stop the app, reopen it and verify the balance, deleted list and restored entries. Reopening a database in Robolectric does not exercise Android process recovery. Export and restore are required before using real records.

## Technical design

1. **Account** stores the opening amount in integer rials, its timestamp and the account details above.
2. **Ledger entry** stores an ID, account ID, type, signed change in rials, transaction timestamp, optional text and deletion timestamp. Users enter a positive magnitude. Derive the sign from the type, with an explicit increase or decrease choice for adjustments.
3. **Balance** is a derived query. Expose no current balance setter or writable current balance column. The account editor can correct the opening amount, which writes an audit event.
4. **Audit history** stores each change with the account ID, the entry ID when one applies, operation, time and previous and new values. Write the change and its audit event in one Room transaction. Verify that a failed audit write rolls back the change.
5. **UI** shows the selected account and balance, opens the entry form and previews a negative result before saving. A cancelled warning leaves both the ledger and history unchanged.

[Back to the dashboard plan](README.md)
