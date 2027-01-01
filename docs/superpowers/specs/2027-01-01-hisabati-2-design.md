# Hisabati 2.0 design

**Why:** the shop's ledger must not be lost, read by others, or replaced by a forged update, and should help collect credit. Approved by the owner on 2027-01-01.

**Goals**
- Lock with the phone's fingerprint or screen lock; hide the accounts from screenshots and the recents screen.
- Trash: deleted operations can be restored. Daily snapshots on the phone.
- Never write an empty or partial ledger over the Drive backup, in particular when a restore was interrupted.
- WhatsApp reminder (prepared text, the owner sends it), due date per credit, list of late customers, PDF statement.
- New private signing key, linked to the old one (APK signature v3 rotation) so 2.0 installs over 1.2. The key never enters GitHub. The old key file and password are removed from history.

**Non-goals:** automatic sending of messages, accounts on a server, removing any existing feature or data, the swim app's key.

**Constraints:** existing rows are kept unchanged by the database upgrade; old backup files still import; import keys of old operations do not change; installing over 1.2 needs Android 9+.

**Approaches considered**
- Signing: new key alone (forces uninstalling, loses data); keep the old key (forged updates stay possible); rotation from old to new (chosen).
- Backup protection: block only when the ledger is empty (misses partial restores); finish the restore before any push is allowed (chosen), plus a refusal to replace a backup with an empty ledger.
- Lock: own PIN (can be forgotten, needs storage); the phone's own lock through BiometricPrompt (chosen).

**Left to the builder:** layout details, wording, snapshot count.
