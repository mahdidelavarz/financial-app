# M2 · One bank

Goal: a supported transaction is imported once across repeat scans. An uncertain match leaves the ledger unchanged.

| Step | Acceptance |
| --- | --- |
| M2.1 · Field parsing (implemented) | Normalize Persian and Arabic digits and letters, retain leading zeros and line boundaries, read explicitly labeled debit or credit fields in rials or toman. |
| M2.2 · One bank | Match complete anonymized messages from one bank. Reject failed, promotional and OTP messages. Return a candidate with direction, amount, account hint, time and optional reported balance. |
| M2.3 · Review | Match the manual account, flag ambiguous identities or times and reject pre-opening transactions. Show balance discrepancies without changing the opening balance. |
| M2.4 · Import | Persist source identity with entry and audit event atomically. Test repeated and concurrent scans, deletion followed by rescan and two genuine equal purchases. |
| M2.5 · Android intake | Verify distribution policies before requesting permissions. Test refusal and offline manual use. Demonstrate repeat scans on a device. |

## M2.1 boundaries

[SmsFields](../../app/src/main/java/ir/finosha/domain/sms/SmsFields.kt) reads one isolated field. A full-message parser must validate the entire template and sender context before using a field. Never select the first number or independently import matching lines. A credit may be a transfer or refund. Direction alone does not establish income. No inbox access, message storage, upload or ledger write in this step.

[Tests](../../app/src/test/java/ir/finosha/domain/sms/SmsFieldsTest.kt) use synthetic examples only. No bank has been verified.

## M2.2 input

Choose one bank. Obtain a purchase or withdrawal and a deposit, plus a transfer or failed transaction if available. Replace identifiers, amounts and dates with fictitious values of the same shape. Preserve line breaks, masking, signs, separators, labels and units. Never include real OTPs or private identifiers. Use the same fictional suffix across examples from the same account.

[Dashboard plan](README.md)
