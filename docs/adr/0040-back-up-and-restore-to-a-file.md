# 0040. Back up and restore the user's data to a file

- **Status:** Proposed
- **Date:** 2026-12-28

## Context

Everything the user enters lives only in the app's database: sites, equipment setups, the Plan
with its setups and framings, saved lookups, photometry targets and preferences. Clearing the app's
storage, reinstalling or changing phones loses it. Android's own backup is off
(`allowBackup="false"`; #68 is on hold), and it restores only on a reinstall, not after clearing
storage. Accounts with server-side storage would change the Play Data safety answers, need account
deletion and Sign in with Apple, and add a backend holding users' locations.

ADR 0039 gave user records ids that are the same kind on every device and a last-changed time, so
two copies of the data can be merged.

## Decision

- **Back up and restore in Tools › Your data, on both platforms.** No account, no server: the file
  goes only where the user sends it.
- **One versioned JSON file** (`docs/backup-format.md`), with the database's ids and each record's
  `updatedAtEpochMillis`. Downloaded data is not included.
- **The system's own file dialogs:** the Storage Access Framework on Android (`CreateDocument`,
  `OpenDocument`), `fileExporter` and `fileImporter` on iOS. The app needs no storage permission,
  and the user picks the place (Files, Google Drive, iCloud Drive). The file can move between
  Android and iOS.
- **Two ways to restore, chosen after the file is read and summarised:**
  - **Replace** makes the device's data exactly the file's.
  - **Merge** adds what the device lacks and takes the file's copy where it changed later. It
    deletes nothing, because there are no deletion markers (ADR 0039).
- **Shared layers:**
  - `UserDataDao` reads all the user-data tables and writes a restore in one transaction.
  - `DefaultUserDataRepository` maps rows to the file, validates (format, version, unique ids) and
    picks the mode.
  - `BackupViewModel` holds the prepared export, the file waiting to be restored and the result.
  - The platforms only move text between the ViewModel and the file dialogs.
- **What's never included:** the device's last position, which belongs to the device.

## Consequences

- A user can survive clearing storage, a reinstall or a new phone without anything leaving their
  control. Because the app never sends the file anywhere, the Play Data safety answers should not
  change; to be confirmed when the privacy policy (#157) is written.
- The format is now a contract. A change an older app could misread needs a new `version`, and a
  later account backup can carry the same file.
- Merge cannot propagate deletions. An item deleted on one device comes back from an older backup
  merged into it. Replace is the way to make a device match a backup.
- Backups are manual. Nothing reminds the user to make one.
