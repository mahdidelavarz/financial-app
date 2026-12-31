# Dashboard MVP

**Resume here → [M3.4 · Physical phone verification pending](03-accounts.md) · [M2.5.5 · Phone verification pending](02-device-check.md) · [M1 phone check pending](01-account.md#m17-review)**

These are proposed build steps within phase A. Each ends with a demonstration on a phone. Only expand the next step when work on it begins. Keep its decisions, examples and open question together. After a demo, record the result and move the link above.

| Step | Demo |
| --- | --- |
| M1 · One account | Create an account, record a purchase, correct it and reopen offline. |
| [M2 · One bank](02-sms.md) | Import a supported SMS once, even if scanned twice. Flag an ambiguous account for review. |
| [M3 · Multiple accounts](03-accounts.md) | Show dated balances and a combined total. Move money between accounts without counting it as spending. |
| Installment comparison | Enter a cash price, down payment, installments and an assumed inflation rate. Compare the real cost of both options. Independent of SMS, so it may move ahead of M3. |
| M4 · History | Find a purchase and its account. Reconcile a balance and inspect the adjustment history. |
| M5 · Categories | Create a category, label a purchase from a notification and review skipped purchases at home. |
| M6 · Reports | Compare a month with a custom period. Include uncategorized purchases and exclude internal transfers. |

| [M7 · Sign-in and automatic server backup](backup/README.md) | Restore after reinstall. Required before public release or reliance on real records. |

## SMS feasibility · alongside M1

- Collect redacted messages from three or four banks. Change account numbers and amounts before they enter the repository.
- Check whether every transaction produces a message and whether messages contain a balance. Use a reported balance to detect missing transactions.
- Check the SMS permission rules of Google Play, Cafe Bazaar and Myket.

## After the dashboard

None of these has an assigned release.

- **Assets.** Track gold and dollar holdings after M3. The price source is open.
- **AI.** Keep calculations in deterministic code. Let AI explain results and suggest categories. Decide early what data may leave the phone and which providers are reachable from Iran.
- **Personal inflation.** SMS contains totals, not items or quantities. Estimate from the user's category shares and official category inflation, and show an error range.
- **Planning.** Show optimistic, likely and pessimistic scenarios once several months of data exist.
- **Education.** Offer short explanations at the moment of a decision, such as beside an installment comparison.

## M5 decisions to preserve

- **At first**, offer category choices directly on each new uncategorized purchase notification. A tap saves the category without opening the app.
- **As labels accumulate**, rank suggestions using confirmed choices and corrections.
- **Once patterns are reliable**, notify only for unresolved purchases. Keep skipped items on the home screen even when notifications are disabled.
- **Proposed safeguards** — offer up to three quick choices, avoid notifying for historical imports, and test two pending notifications to ensure each updates only its own purchase. A dismissal supplies no training label.

[Android notification actions](https://developer.android.com/develop/ui/compose/notifications/create-notification) · [Product questions](../../questions.md)

Migration, SMS refusal and history range remain open. Test SMS feasibility early with synthetic examples. Keep advanced learning and provider-specific planning outside the first build step.
