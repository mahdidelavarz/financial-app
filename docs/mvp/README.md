# Dashboard MVP

**Resume here → [M1 · Track one account offline](01-account.md)**

These are proposed build steps within phase A. Each ends with a demonstration on a phone. Only expand the next step when work on it begins. Keep its decisions, examples and open question together. After a demo, record the result and move the link above.

| Step | Demo |
| --- | --- |
| M1 · One account | Create an account, record a purchase, correct it and reopen offline. |
| M2 · One bank | Import a supported SMS once, even if scanned twice. Flag an ambiguous account for review. |
| M3 · Multiple accounts | Show dated balances and a combined total. Move money between accounts without counting it as spending. |
| M4 · History | Find a purchase and its account. Reconcile a balance and inspect the adjustment history. |
| M5 · Categories | Create a category, label a purchase from a notification and review skipped purchases at home. |
| M6 · Reports | Compare a month with a custom period. Include uncategorized purchases and exclude internal transfers. |

## M5 decisions to preserve

- **At first**, offer category choices directly on each new uncategorized purchase notification. A tap saves the category without opening the app.
- **As labels accumulate**, rank suggestions using confirmed choices and corrections.
- **Once patterns are reliable**, notify only for unresolved purchases. Keep skipped items on the home screen even when notifications are disabled.
- **Proposed safeguards** — offer up to three quick choices, avoid notifying for historical imports, and test two pending notifications to ensure each updates only its own purchase. A dismissal supplies no training label.

[Android notification actions](https://developer.android.com/develop/ui/compose/notifications/create-notification) · [Product questions](../../questions.md)

Migration, sign-in timing, SMS refusal and history range remain open. Test SMS feasibility early with synthetic examples. Keep advanced learning and provider-specific planning outside the first build step.
