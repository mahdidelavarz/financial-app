# Backup and restore · deferred to M7

The current plan is automatic server backup after sign-in with offline local use. No backup or upload runs today. Decide consent, key recovery, retention, scheduling and restore tests before launch. Manual export is optional future work. Backup does not imply multi-device sync.

B1 remains a candidate snapshot format. Revisit it after M2–M6 to include import identities, multiple accounts and categories.

<details>
<summary>Previous manual export proposal (superseded)</summary>

B1 defines the format. Export and restore are not available yet. Complete the [offline phone check](../01-account.md#m17-review) before relying on the ledger.

| Step | Acceptance check |
| --- | --- |
| B1 · Format | Validate the synthetic [example](v1.example.json) against the [payload schema](v1.schema.json). A deleted expense stays visible in history and contributes zero to the balance. |
| B2 · Manual export | Choose a passphrase and a new destination, save an encrypted file and verify it can be decrypted independently of the installation. Cancel and storage failures must leave prior backups intact. |
| B3 · Restore | Reinstall, select a file, enter the passphrase, preview the account and counts, confirm, then restore offline into an empty ledger. Compare amounts and history. |
| B4 · Failure tests | Exercise wrong passphrase, truncation, tampering, newer versions, invalid references, interrupted writes and insufficient space. Verify no partial import or loss of existing data. |

## Storage policy for the first release

Export only on request. Use the Android document picker to create a new Finosha-YYYYMMDD-HHmmss.finosha file. The user chooses local Documents, removable storage or an available cloud provider. No fixed path, silent upload or automatic deletion. A local copy alone cannot cover device loss. Explain that changes since the last export are absent and a forgotten passphrase cannot be recovered.

Keep Android cloud backup disabled. A possible later opt-in schedule is once daily when ledger data changed. Before enabling it, resolve persistent folder access, key recovery on another device, retention and failure notifications.

</details>

## B1 · File contract

A .finosha file contains an encrypted envelope. Its public header identifies Finosha, envelope version 1 and the parameters required for decryption. Authenticate the header with the ciphertext. A future implementation must specify the exact bytes, algorithm suite, resource limits and compatibility test vectors before shipping. Never write the plaintext example format to user storage.

The encrypted content is one UTF-8 JSON object. Payload version, envelope version and Room schema version evolve independently. Reject unsupported versions without writing. Preserve the v1 fixture for future migration tests. A changed field meaning or shape requires a new payload version and a tested reader or migration.

Read the primary account, entries in insertion order (including deleted rows) and full audit history in ascending sequence in one Room transaction. Preserve IDs, nulls and timestamp precision. Exclude theme preferences, credentials, device paths and calculated balances. No account means there is nothing to export.

## Validation beyond JSON Schema

- Reject duplicate keys, invalid timestamps and malformed UTF-8. Use UTC Instant text with Z. Parse canonical decimal strings for signed 64-bit integer rials and positive audit sequence values, never floating point.
- Preserve beforeJson and afterJson as the original audit strings. Their embedded amounts are integer JSON tokens. Parse losslessly, validate the snapshot against its operation and check the before/after chain against the final rows.
- Require unique entry IDs, strictly increasing sequences, matching references and one initial CREATE_ACCOUNT. Validate signs, opening time and totals with the ledger rules. Recalculate from active entries. Restore all rows together without generating duplicate events.
- The example opens with 100,000 rials. Adding the expense leaves 90,000. Deleting it returns the balance to 100,000. After import expect one deleted entry and three events. Restoring that entry should yield 90,000 and four events.

[Dashboard plan](../README.md)
