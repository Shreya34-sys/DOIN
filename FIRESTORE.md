# DOIN sync

Before using real data, verify the existing `doin-4e4e0` project and its `(default)` Standard Native database in Mumbai (`asia-south1`) on Spark. Compare the deployed rules with [firestore.rules](firestore.rules). Resolve overlapping grants and review the full diff before publishing Firestore rules. The local tests do not publish anything.

Run from the project directory with the Firebase CLI, Java and Node installed.

```powershell
firebase.cmd emulators:exec --only auth,firestore --project demo-doin "node tests/rules.mjs"
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Each UID opts in separately on each installation. The offline workspace stays intact. The optional one-time copy includes tasks, finished sessions and templates by ID. Device identity, active timer and notification settings stay local. Existing IDs and tombstones take precedence over copies. Switching off stops listeners and new submissions. A transaction already submitted can finish. Edits remain with the account until it enables sync again.

Each document has a JSON string `payload`, logical `revision`, `deleted` flag and server `updatedAt`. The app compares counters then UUIDs for concurrent edits to the same document. A delete retains the ID with a null payload and takes precedence over edits. Keep these markers. Manually removing a document in the console will not propagate a deletion.

A local sign-out and return checks account isolation and persistence. To check downloads independently, use another installation with the same test UID, enable **Sync account only**, and verify a uniquely named test task appears. Check completion and deletion in both directions, including an offline edit racing a delete. Never clear the original app's storage.

## Existing account locks

These rules deny new account deletion requests and keep existing locks in force. Older installations can still read their own status. Locked accounts cannot read or change synced records. Keep existing markers in place. This source change does not deploy rules, cancel pending requests or stop a separately hosted service. Review any outstanding requests before retiring an existing service.
