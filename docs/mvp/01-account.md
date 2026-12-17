# M1 · Track one account offline

**Status** — Proposed scope. No implementation yet.

**User story** — I can check my balance after entering a purchase and fix a typo without losing track of the amount.

## Decisions

- Users create accounts manually because messages may lack identifying details.
- Purchases can be added and edited manually. The dashboard works offline.
- For this demo, start after any required sign-in. Defer SMS, category prompts, reports and multiple accounts.

## Acceptance example

Use fictional amounts in toman.

1. Create an account with an opening balance of 1,000,000.
2. Record a purchase of 120,000. The balance becomes 880,000.
3. Correct that purchase to 100,000. The balance becomes 900,000 and history shows one purchase.
4. Close and reopen offline. Verify the same balance and purchase.

## Next decision

What minimum details should account creation require? A proposed starting point is a display name, opening balance and balance date. The date gives later SMS imports a boundary so older purchases do not reduce the opening balance twice.

[Back to the dashboard plan](README.md)
