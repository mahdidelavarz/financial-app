# Product questions

We’re exploring a personal finance app for people in Iran. These questions will guide the product vision and the first release. Record each decision under its question and flag assumptions that still need testing. Use fictional examples for sensitive financial details.

## Round 1 · Product vision

### 1. Who are the first users?

Our first users are salaried employees in Iran who struggle to manage monthly expenses. We still need to identify people to interview.

### 2. When would someone open the app?

These six questions describe potential uses. Their order does not imply priority.

1. How much money do I have across all my accounts without signing in to each bank separately?
2. How much is in this particular account?
3. Can I find a past purchase and see which account I paid from?
4. How much did I spend this month or during a date range I choose?
5. How much can I spend through the end of the month without having to borrow?
6. When could I afford a large purchase, and how would I need to manage my money until then?

### 3. What would change after a month?

After a month, users should be able to explain where they stand financially and identify which expenses actually affect their choices. Someone who feels guilty about small purchases might discover that cutting them would barely change their monthly budget.

Over time, users should be better equipped to weigh a loan, understand how inflation affects their own purchasing power, and decide how to adjust their spending. We still need to test which outcomes users value most.

## Round 2 · MVP scope

### 4. What single task must work from start to finish?

**MVP decision — A. Unified financial dashboard**

A user imports bank transactions automatically, checks the combined balance and each account’s balance, then searches for a purchase to see which account paid for it. They can review spending for a month or a custom date range.

**Open questions about accuracy**

- How will users know when an account balance was last observed and whether the combined figure is incomplete?
- How will we keep transfers between the user’s own accounts from inflating spending totals?

**Later work**

B. A spending assistant will help users estimate what they can spend until payday, accounting for upcoming obligations.

C. A financial planner will help users plan large purchases and compare borrowing options.

Two ideas remain outside the dashboard MVP. Neither has an assigned release.

- **Personal basket inflation.** How can we tell whether the same goods cost more when quantities or purchases change?
- **Installment tracking.** Providers such as DigiPay and SnappPay may offer different terms across plans and over time. Provider and amount alone may leave both the next due date and payment status uncertain. A proposal to test is to let users confirm the actual schedule for each purchase and record payments separately. Decide whether provider-specific automation saves enough effort to justify maintaining it.

### 5. How much effort and access can we ask for?

Consider a user who declines SMS access or has to correct an unclear transaction. What should still work?

### 6. Which features earn a place in the first release?

For each candidate, explain what breaks if we leave it out. Apply the same test to AI insights, automatic categorization, installment comparisons, and personal inflation estimates.

### 7. What would convince us to keep building?

Choose one observable behavior, a target, and a time frame for an early trial.

## Decisions

Our working vision is to help salaried employees understand their finances across accounts and decide what they can afford. The dashboard comes first, followed by spending assistance and then financial planning. Access requirements, release criteria, and trial goals remain open. Once we agree on them, we’ll investigate the underlying problems with potential users.
