# M2 · One bank

Goal: a supported transaction is imported once across repeat scans. An uncertain match leaves the ledger unchanged.

| Step | Acceptance |
| --- | --- |
| M2.1 · Field parsing (implemented) | Normalize Persian and Arabic digits and letters, retain leading zeros and line boundaries, read explicitly labeled debit or credit fields in rials or toman. |
| M2.2 · Mehr Iran body parsing (implemented) | Match complete anonymized messages from one bank. Reject failed, promotional and OTP messages. Return a candidate with direction, amount, account hint, time and optional reported balance. |
| M2.3 · Review | Match the manual account, flag ambiguous identities or times and reject pre-opening transactions. Show balance discrepancies without changing the opening balance. |
| M2.4 · Import | Persist source identity with entry and audit event atomically. Test repeated and concurrent scans, deletion followed by rescan and two genuine equal purchases. |
| M2.5 · Android intake | Verify distribution policies before requesting permissions. Test refusal and offline manual use. Demonstrate repeat scans on a device. |

## M2.1 boundaries

[SmsFields](../../app/src/main/java/ir/finosha/domain/sms/SmsFields.kt) reads one isolated field. A full-message parser must validate the entire template and sender context before using a field. Never select the first number or independently import matching lines. A credit may be a transfer or refund. Direction alone does not establish income. No inbox access, message storage, upload or ledger write in this step.

[Tests](../../app/src/test/java/ir/finosha/domain/sms/SmsFieldsTest.kt) use synthetic examples only.

## M2.2 · Mehr Iran

[Parser](../../app/src/main/java/ir/finosha/domain/sms/MehrIran.kt) · [Synthetic tests](../../app/src/test/java/ir/finosha/domain/sms/MehrIranTest.kt)

Two layouts were transcribed from screenshots with fictional data. The four-line format has an account, trailing signed amount, Jalali date and time, then balance. The five-line group format labels the account, amount, balance and time. Treat group payments as credits without assigning salary. Infer rials only in these layouts based on paired purchase examples. Ordinary and online debits look alike. Ignore authentication prompts entirely, including merchant hints.

Output contains only the last four account digits, movement, reported balance, padded date and minute, and group flag. No raw message is retained by this parser. Unrecognized bodies return null. Screenshots do not verify raw Unicode order, sender identity or other bank variants.

## M2.3 · Review gates

Verify sender context before dispatch in Android intake. Match account suffixes only against account identifiers, never card digits. Require explicit review for collisions or missing hints. Validate Jalali dates including leap years in the bank time zone and handle minute precision at the opening boundary. Never post directly from a body match. Flag balance discrepancies without applying corrections.

[Dashboard plan](README.md)
