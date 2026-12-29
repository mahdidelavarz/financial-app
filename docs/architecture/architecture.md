# One account offline

[Requirements](../mvp/01-account.md) · [Stack](tech-stack.md) · [UI](../design/design-system.md)

## First implementation step

Write a failing Kotlin test for an opening balance of 10,000,000 rials and an expense of 1,200,000. Expect 8,800,000. Correct the expense to 1,000,000 and expect 9,000,000. Delete it and expect 10,000,000. Restore it and expect 9,000,000.

## Boundaries

Keep one Gradle module. Group account setup and ledger screens by feature. Share money rules and design components across those features.

- **Presentation** renders immutable state from a ViewModel. Compose sends actions such as Save, Confirm and Cancel. Keep the form draft separate from saved entries.
- **Domain** owns integer rial arithmetic, opening timestamp validation and balance projection in plain Kotlin. Repository interfaces expose account and entry operations. Keep Android imports out of this layer.
- **Data** implements the interfaces with Room. Store account ID, opening amount and timestamp alongside account details. Each entry has a stable ID, account ID, signed amount, type, occurrence time, optional text and deletion timestamp. Audit events retain the operation, time, account ID, entry ID when one applies and before/after values.

## Saving an entry

1. Parse the selected unit exactly. Convert toman to rials with checked integer arithmetic, accepting at most one decimal digit in toman. Reject invalid input and overflow. Never use floating point.
2. Validate the timestamp and derive the sign from the entry type or adjustment direction. For edits, replace the old contribution in the projection.
3. Preview the result before saving any change that would lower the balance to a negative amount. This includes deletions, restorations and opening balance corrections. Cancelling makes no writes.
4. Recheck the projection against current data inside a Room transaction. If the confirmed negative amount changed, request confirmation again. Save the entry and its audit event together.
5. Observe the opening balance plus all active signed entries. Never expose a balance setter. Audit snapshots never participate in the sum.

## Verification

Test the exact opening instant and one minute earlier. Exercise both adjustment directions. On Android, force an audit failure and check rollback. Verify offline reopening, deletion and restoration. In Compose, test a cancelled warning and unit switching without changing stored amounts.
