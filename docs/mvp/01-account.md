# M1 · Track one account offline

**Status** — Account decisions agreed. Transaction types and fields remain open. No implementation yet.

**User story** — I can check my balance after entering a purchase and fix a typo without losing track of the amount.

## Decisions

- Users create accounts manually because messages may lack identifying details.
- Purchases can be added and edited manually. The dashboard works offline.
- For this demo, start after any required sign-in. Defer SMS, category prompts, reports and multiple accounts.

## Agreed account rules

| Decision | M1 behavior |
| --- | --- |
| Account model | A financial account holds the balance. M1 supports bank accounts only. A card is not a separate balance. |
| Required fields | Account name, bank, opening balance and the date and time of the opening balance. |
| Optional fields | Last four card digits, account identifier suffix, color and description. |
| Money | Store integer rials. Default to displaying toman and let users switch to rials. Changing units preserves the stored amount. |
| Negative balance | If a purchase would leave a negative balance, show the projected balance and let the user cancel or continue. |

## Manual transaction decisions

- **Q7 · Corrections.** Allow edits, soft deletion and restoration. Preserve previous values in an internal audit history. Recalculate the affected account balance after each change.
- **Q8 · Opening balance.** Reject manual entries and edits dated before the opening balance timestamp. Explain the earliest permitted date and time. This prevents counting a purchase already reflected in the opening balance twice. Decide how to handle older SMS records separately in M2.
- **Q9 · Calendar.** Display Jalali dates by default.

## Acceptance example

Use fictional amounts in toman.

1. Create an account with an opening balance of 1,000,000.
2. Record a purchase of 120,000. The balance becomes 880,000.
3. Correct that purchase to 100,000. The balance becomes 900,000 and history shows one purchase.
4. Close and reopen offline. Verify the same balance and purchase.

## Additional account checks

- Save an account without optional fields. Verify that each required field is enforced and that zero is a valid opening balance.
- Enter 500,000 toman. Switch to rials and verify 5,000,000 rials. Switch back and verify 500,000 toman.
- From 500,000 toman, enter a purchase of 600,000. Cancel the warning and verify that no purchase was saved. Repeat and confirm. Verify one purchase and a balance of −100,000 toman.

## Transaction checks

- After step 4, delete the corrected purchase. Verify the balance returns to 1,000,000 toman. Restore it once and verify 900,000. Confirm the original amount, correction, deletion and restoration remain traceable.
- With an opening balance set at 15:00, reject a new purchase at 14:59 on the same day. Accept one at 15:00. Reject an edit moving it to 14:59 without changing the saved purchase or balance.
- Verify that the account and transaction screens show Jalali dates on first use.

## Open decisions

- **Q5** — Which transaction types belong in M1?
- **Q6** — Which fields are required, optional or deferred?

[Back to the dashboard plan](README.md)
