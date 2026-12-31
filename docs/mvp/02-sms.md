# M2 · One bank

Goal: a supported transaction is imported once across repeat scans. An uncertain match leaves the ledger unchanged.

| Step | Acceptance |
| --- | --- |
| M2.1 · Field parsing (implemented) | Normalize Persian and Arabic digits and letters, retain leading zeros and line boundaries, read explicitly labeled debit or credit fields in rials or toman. |
| M2.2 · Mehr Iran body parsing (implemented) | Match complete anonymized messages from one bank. Reject failed, promotional and OTP messages. Return a candidate with direction, amount, account hint, time and optional reported balance. |
| M2.3 · Review logic (implemented) | Match the manual account, flag ambiguous identities or times and reject pre-opening transactions. Show balance discrepancies without changing the opening balance. |
| M2.4 · Import service (implemented) | Persist source identity with entry and audit event atomically. Test repeated and concurrent scans, deletion followed by rescan and two genuine equal purchases. |
| M2.5 · Android intake | Verify distribution policies before requesting permissions. Test refusal and offline manual use. Demonstrate repeat scans on a device. |

## M2.1 boundaries

[SmsFields](../../app/src/main/java/ir/finosha/domain/sms/SmsFields.kt) reads one isolated field. A full-message parser must validate the entire template and sender context before using a field. Never select the first number or independently import matching lines. A credit may be a transfer or refund. Direction alone does not establish income. No inbox access, message storage, upload or ledger write in this step.

[Tests](../../app/src/test/java/ir/finosha/domain/sms/SmsFieldsTest.kt) use synthetic examples only.

## M2.2 · Mehr Iran

[Parser](../../app/src/main/java/ir/finosha/domain/sms/MehrIran.kt) · [Synthetic tests](../../app/src/test/java/ir/finosha/domain/sms/MehrIranTest.kt)

Two layouts were transcribed from screenshots with fictional data. The four-line format has an account, trailing signed amount, Jalali date and time, then balance. The five-line group format labels the account, amount, balance and time. Treat group payments as credits without assigning salary. Infer rials only in these layouts based on paired purchase examples. Ordinary and online debits look alike. Ignore authentication prompts entirely, including merchant hints.

Output contains only the last four account digits, movement, reported balance, padded date and minute, and group flag. No raw message is retained by this parser. Unrecognized bodies return null. Screenshots do not verify raw Unicode order, sender identity or other bank variants.

## User-selected SMS source · decision for M2.3 and M2.5

1. From a manually created account, enable SMS import. Explain local processing and request access. On denial or cancellation leave manual entry available and do not associate a new sender.
2. After permission, open an in-app picker of SMS conversations. Let the user select one transaction message. Use its underlying sender address, never a contact display name or a hardcoded bank number. Do not retain the body or log inbox content.
3. Preview the sender, bank, masked account hint and movement. An OTP or unsupported message cannot confirm a transaction source. Ask for explicit confirmation before saving the association locally. Selection alone never imports the sample or previous messages.
4. Allow changing or disconnecting the source in account settings. Disconnecting stops future intake for this account and preserves ledger history. Stop reading on permission revocation.
5. A sender can serve several accounts. Filter by configured sender first, then validate the bank template and account hint. A sender match cannot authenticate a message. Never route a mismatch to the only configured account.

Acceptance tests include two accounts sharing a sender, identical contact names with different addresses, an unselected sender with a valid body, cancelled setup, permission revocation and a selected sample encountered again in a later scan.

## M2.3 · Review gates

[Review](../../app/src/main/java/ir/finosha/domain/sms/MehrReview.kt) receives confirmed Mehr account bindings. The [Android adapter](../../app/src/main/java/ir/finosha/data/sms/MehrSmsReviewer.kt) resolves the bank minute in Asia/Tehran. Source selection and persistence are in M2.5.1. Review is available for linked inboxes. No database writes occur here.

Ignore unknown senders and unsupported bodies. A shared sender needs exactly one matching suffix. Without a confirmed sample, missing or short account hints require review even if a different account matches. Never fall back to card digits. A minute entirely before opening is rejected. An opening within that minute or another active entry in it requires review.

Compare reported balance with opening plus active changes strictly before the SMS minute plus the candidate. Return both values on discrepancy. This is provisional until M2.4 checks duplicates, processes a batch chronologically and revalidates against the current ledger in a transaction.

Verify sender context before dispatch in Android intake. Match account suffixes only against account identifiers, never card digits. Require explicit review for collisions or missing hints. Validate Jalali dates including leap years in the bank time zone and handle minute precision at the opening boundary. Never post directly from a body match. Flag balance discrepancies without applying corrections.

## M2.4 · Import service

[MehrImporter](../../app/src/main/java/ir/finosha/data/sms/MehrImporter.kt) accepts persisted inbox rows and a provider of current user-confirmed Mehr bindings. Both live and historical intake must use the same inbox row ID and stored receipt timestamp in milliseconds. Never substitute a broadcast timestamp or the scan clock. If the row is not available yet, defer intake.

The reserved entry ID format is `sms:v1:<row ID>:<received millis>`. It survives edits and soft deletion. Each message has its own Room transaction covering the cross-account source lookup, current account and ledger review, entry and audit event. No schema change or raw body storage is needed. The identity is local to a stable inbox. A restored inbox with reassigned IDs or a second SMS delivery is a separate source. Revisit this before server restore.

Process each batch by bank minute, then receipt time and row ID. Return a result per source. Only a matching projection proceeds to ledger validation. Credits and debits currently map to income and expense pending transfer support. A different source in the same minute needs review. Discrepancies and unresolved cases remain unposted and retryable. M2.5 must surface these results and supply bindings. Background intake is opt-in.

[Room test scenarios](../../app/src/test/java/ir/finosha/data/sms/MehrImporterTest.kt)

## M2.5 · Android intake

1. **M2.5.1 · Source picker** (revised after device feedback). Show searchable inbox addresses without parsing or fetching message bodies. Load only the chosen conversation in pages of 50. Select a message manually, then parse and validate the date. Display the sender and account hint for confirmation. Save the address and four digits together per account. Disconnect removes both. Manual digits remain optional and conflicts block confirmation. Older bindings without a hint can be refreshed by reselecting a message. The picker never posts entries.
2. **M2.5.2 · Historical scan (implemented).** The user confirms a one-time import for the current account and its exact saved address. Use the confirmed suffix or four manually supplied digits for legacy bindings. Query inbox receipts from the opening instant, then validate bank minutes independently against the live ledger. Recheck permission and binding for each write. Unrelated or unsupported rows count as ignored. A stopped scan can be repeated because committed rows retain their source ID.
3. **M2.5.3 · Live intake (implemented, pending device checks).** Opt in under پیامک بانکی after confirming a sender. Changing the source or disconnecting clears consent. Enabling starts a new receipt window. The historical scan remains separate.
4. **M2.5.4 · Review screen (implemented).** Open پیامک‌های ثبت‌نشده from پیامک بانکی after connecting a source.
5. **[M2.5.5 · Device checks](02-device-check.md)** Test denial, revoked access, settings return, cancellation, older pages, replacement, disconnect, rotation and offline restart. Check distribution policy and installer restrictions before release.

Disconnecting clears the binding. It does not revoke the OS permission. Access can be disabled in Android settings. The picker does not store messages or mark them read.

### Automatic intake

[SmsJobs](../../app/src/main/java/ir/finosha/data/sms/SmsJobs.kt) watches changes to the SMS provider. A persisted 15-minute job checks for missed changes and restores the one-shot watch after reboot. Android controls delivery time. READ_SMS is still required. RECEIVE_BOOT_COMPLETED allows scheduling a persisted job. There is no SMS broadcast receiver or network transfer.

Only the confirmed address is queried. The window starts no earlier than both the account opening and the latest opt-in. Success advances a checkpoint to the start of the pass with two minutes of overlap. A failed pass does not advance it. Existing source IDs deduplicate manual and automatic scans. Permission revocation suspends access. Restoring permission can catch up from the previous checkpoint. Switch off to discard the previous window. Delayed inserts older than the overlap, ambiguous results and balance discrepancies may require a manual scan. Review unresolved messages on demand.

Device acceptance: verify opt-in excludes an earlier message, a new matching message posts once with the screen off, repeat scan reports a duplicate, and disconnect prevents writes. Repeat after a reboot, permission removal and regrant. M3.1 shares the scheduler across opted-in accounts with separate receipt windows.

### Review and diagnosis

Selection and import use the same parser. Normalize direction marks, zero-width formatting, alternate line breaks, punctuation and whitespace around separators. Accept either sign position and alternate balance label order. Reject malformed grouping and missing signs. Selection reports which field failed without logging the body. Test against actual device text before claiming support for all variants.

The [review screen](../../app/src/main/java/ir/finosha/ui/sms/ReviewDialog.kt) reads current messages for the linked address from the opening time. Exclude already imported IDs, including deleted entries. Show likely bank-template failures without body text. Filter authentication prompts and unrelated messages. Show the account hint, signed direction, amount and bank time when parsed. Compare the expected historical balance with the reported balance in rials. Resolve the earliest gap first because later discrepancies may depend on it.

Opening or refreshing this screen never writes. The retry button opens the existing confirmation for a full historical scan. Only valid records can be posted. No force posting or automatic balance correction. Messages removed from the device are unavailable for review. This is not a persisted queue.

### Historical scan test

Use the debug build with `-PisolatedScan=true` for a separate Finosha Scan installation. Set up the account in rials without typing account digits and with a known opening balance immediately before the first test transaction. Use Tehran local time. In پیامک بانکی select a Mehr transaction, verify its sender, then choose بررسی پیامک‌های قبلی and confirm. A report separates saves, duplicates, balance discrepancies, review, pre-opening and ignored messages. Confirm the balance against the SMS and repeat the scan. Previously imported rows should now count as duplicates. Try a revoked permission and a mismatched sample too.

The report lasts only while the sheet is open. Keep it open during import. Interrupted scans can leave partial progress. The review list is rebuilt separately from the current inbox and ledger. Automatic intake is configured separately.

[Dashboard plan](README.md)
