# M2 · One bank

Goal: a supported transaction is imported once across repeat scans. An uncertain match leaves the ledger unchanged.

| Step | Acceptance |
| --- | --- |
| M2.1 · Field parsing (implemented) | Normalize Persian and Arabic digits and letters, retain leading zeros and line boundaries, read explicitly labeled debit or credit fields in rials or toman. |
| M2.2 · Mehr Iran body parsing (implemented) | Match complete anonymized messages from one bank. Reject failed, promotional and OTP messages. Return a candidate with direction, amount, account hint, time and optional reported balance. |
| M2.3 · Review logic (implemented) | Match the manual account, flag ambiguous identities or times and reject pre-opening transactions. Show balance discrepancies without changing the opening balance. |
| M2.4 · Import | Persist source identity with entry and audit event atomically. Test repeated and concurrent scans, deletion followed by rescan and two genuine equal purchases. |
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

[Review](../../app/src/main/java/ir/finosha/domain/sms/MehrReview.kt) receives confirmed Mehr account bindings. The [Android adapter](../../app/src/main/java/ir/finosha/data/sms/MehrSmsReviewer.kt) resolves the bank minute in Asia/Tehran. Source selection, persistence and review UI are pending. No database writes occur here.

Ignore unknown senders and unsupported bodies. A shared sender needs exactly one matching suffix. Missing or short account hints require review even if a different account matches. Never fall back to card digits. A minute entirely before opening is rejected. An opening within that minute or another active entry in it requires review.

Compare reported balance with opening plus active changes strictly before the SMS minute plus the candidate. Return both values on discrepancy. This is provisional until M2.4 checks duplicates, processes a batch chronologically and revalidates against the current ledger in a transaction.

Verify sender context before dispatch in Android intake. Match account suffixes only against account identifiers, never card digits. Require explicit review for collisions or missing hints. Validate Jalali dates including leap years in the bank time zone and handle minute precision at the opening boundary. Never post directly from a body match. Flag balance discrepancies without applying corrections.

[Dashboard plan](README.md)
