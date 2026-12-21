# DOIN account deletion operations

A trusted Node worker watches private requests and runs the Admin SDK processor automatically. This repository does not deploy it or publish a web page. Keep Admin code and credentials off Android and the website.

Android cannot [enumerate arbitrary child collections](https://firebase.google.com/docs/firestore/query-data/get-data#list_subcollections_of_a_document). The rules intentionally block account data access after acceptance. The worker can run on an existing trusted host within Spark quotas. [Production Cloud Functions require Blaze](https://firebase.google.com/docs/functions/get-started). Hosting and operating the worker are separate from Firebase.

## Release gates

1. Assign a primary and backup operator with a restricted workstation and short-lived Application Default Credentials for the intended Firebase project. Grant only the Firebase Auth user lookup/deletion and Firestore access needed. Keep credentials, UIDs, request dumps and command transcripts out of logs, tickets and source control. Use Node 24.12+ and run `npm ci --ignore-scripts` in this directory.
2. Run the isolated tests below. Review the rules against the actual deployed rules. After separate approval, deploy the reviewed rules **before** enabling either client. Confirm writes are denied to a pending account from an old app version. Restrict other privileged writers too, since Admin bypasses rules. Do not recycle Firebase UIDs.
3. Start and supervise one worker before accepting requests. Alert on worker exit, repeated retries and an overdue oldest request. Check pending and processing counts, oldest request age and quota headroom daily. Assign a backup for absences and escalate overdue work. Set and publish a realistic processing window, support contact, recovery policy, backup retention and any required exceptions before release. Track only aggregate backlog counts and ages outside the console.
4. Publish only [the browser page](../web/delete-account/index.html) at a verified public HTTPS address. Fill in the public Firebase Web API key, project ID, authorized Google Web client ID and monitored support email in `page.mjs`. Confirm the origin and API restrictions with the project owner. Serve modules as JavaScript, prohibit embedding with CSP frame-ancestors, and keep request bodies and credentials out of logs. The page stays disabled with empty config. Verify both providers on a separate test project, including popup cancellation and a second account. The page uses browser sign-in and requires no Android install. Provide verified recovery assistance without asking for passwords or accepting an email alone as authorization. Supply the working URL in Play Console and review [Google Play's requirements](https://support.google.com/googleplay/android-developer/answer/13327111). No URL is published here.

## Google Play web deletion page copy

Use this copy with the live page only after completing the release gates. Replace each bracketed item with verified operational information; do not submit a placeholder URL or an unmonitored contact address.

**Page title:** Request deletion of your DOIN account

**Web URL:** [verified public HTTPS URL; no URL is currently published]

> You can request deletion of your DOIN account in this browser without installing the app. Sign in with the same email/password or Google account you use for DOIN, review the account shown, type DELETE and select Delete Account.
>
> DOIN removes the account’s Firebase sign-in identity, profile, preferences, tasks, templates, focus history, synced records, and deletion markers. Connected devices lock that workspace on acceptance and erase its local records, unsynced changes, reminders, calendar selections and Screen Time opt-in after confirming removal. Devices that are offline, signed out, or uninstalled cannot be erased remotely.
>
> Your separate Continue offline workspace, other DOIN accounts, Google account, original calendar events, and phone usage records are not deleted. DOIN retains a minimal private account-ID deletion marker to prevent stale devices from restoring data.
>
> A request cannot be undone after acceptance. Sync is blocked when the request is accepted. DOIN automatically removes the cloud data and Firebase sign-in identity and verifies completion. Deletion is final only after those checks succeed. Processing usually takes [publish a realistic processing window before release]. For status or verified recovery assistance, contact [monitored support address and response hours].

**Still required before publication:** a verified HTTPS host and URL, DNS/domain ownership, hosting and deploy owner, correct JavaScript module MIME type, CSP `frame-ancestors` policy, public Firebase Web API key with API restrictions, Firebase project ID, authorized Google Web client ID/origin, monitored support address and staffing, published processing window, and agreed backup-retention/recovery policy. This repository’s browser config is intentionally empty, so the page is not live.

## Automated processing

Before starting the worker, confirm the project, review the existing queue privately and verify that only owner-authenticated, server-timestamped requests can enter it. Every eligible existing and future request will run. Use a restricted service identity with renewable credentials. Clear all emulator variables, `DOIN_TARGET_UID` and `DOIN_CONFIRM_UID` in the service environment.

After independent production approval, configure a service supervisor to run the following from this directory with the same verified project ID in both positions.

```text
node deletion.mjs --watch --project PROJECT_ID --apply --confirmProject PROJECT_ID
```

The process watches pending and processing documents, serializes work, and backs off failed requests from five seconds to five minutes. A terminal listener failure exits with an error. Configure restart with backoff. Send SIGTERM to stop after active work. A restarted worker picks up outstanding requests. Monitor aggregate health without recording request contents, credentials or UIDs. The listener, recursive reads and deletions consume quota. An outage or exhausted quota delays completion. Android shows a delay message after 12 seconds and reconnects without creating another request. The browser checks briefly and preserves an honest acknowledgement if it cannot read the receipt.

## Single-request recovery

Stop the worker before using the single-account tool. Resume it after recovery.

Use a private, non-recorded session. Confirm the project, request path, UID field, status, timestamp and corresponding Auth record in the trusted console. Never process a UID from an unverified email. Do not use emulator environment variables for live work. The client can only create its own server-timestamped pending request within five minutes of authentication. Rules deny client edits, deletion and listing. All user writes remain blocked from acceptance onward.

From this directory, put the verified UID into `DOIN_TARGET_UID` through a private environment prompt. Run `node deletion.mjs --project PROJECT_ID` with the reviewed project ID for a read-only eligibility check. The command never prints the UID or account contents. For an independently approved live run, re-enter that UID into `DOIN_CONFIRM_UID` and add both `--apply` and `--confirmProject PROJECT_ID`. The project must match the target. Do not automate confirmation. Clear both variables immediately afterwards.

The processor changes pending to processing, uses the Admin SDK's paginated recursive delete for `users/{uid}`, checks the parent and all child collections, deletes only that Auth UID, verifies absence again, then replaces the request with a private completion marker. Keep the UID document key, completion status and server time indefinitely to reject stale uploads. Never remove a request to retry. A failure can leave partial data or an already removed Auth identity. Inspect, resolve connectivity, permissions or Spark quota limits, and rerun the same target. Existing completion is a no-op. An identity created after the request is rejected. Never run simultaneous operators for the same UID. Confirm the marker in the console before communicating completion through a verified support channel.

## Data boundary

- Cloud data includes the optional user document, tasks, focusSessions, templates, settings/profile, settings/preferences, revision and deletion markers and arbitrary deeper descendants. [Deleting only a parent leaves children behind](https://firebase.google.com/docs/firestore/manage-data/delete-data).
- On acknowledgement, each connected client locks the workspace, closes the matching sync journal, listeners and ticker, and disarms alarms. Once removal is confirmed it removes the UID-specific account preferences, dirty and version sets, active timer, reminder opt-in, occurrence history and alarms, local planner records, Calendar choices and Screen Time preference. It keeps a local lock for restart safety. Guest and other UID records stay separate. It does not delete external events, usage data, Google accounts or global permissions.
- A signed-in client watches its private request even with sync off. A device returning after Auth removal can receive an explicit missing-user response. Generic sign-out, permission failure and connectivity loss never prove completion. Offline, permanently signed-out or uninstalled clients cannot be remotely scrubbed. Firestore now uses memory caching alongside UID journals. Old shared SDK caches and external backups cannot be selectively erased by the app. Review those limits before publication. An expired session may require verified support for final status.

## Synthetic checks only

Run from the repository root with no credential files or credential environment variables. Use the local Firebase CLI, Java and Node. Do not point tests at an external project.

```powershell
npm.cmd ci --prefix operator --ignore-scripts
firebase.cmd emulators:exec --only "auth,firestore" --project demo-doin "node tests/rules.mjs && node --test operator/deletion.test.mjs"
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Both loopback emulator hosts and the demo project ID must match. Tests create only synthetic identities and never run the live CLI. The Android instrumentation check uses a synthetic Profile and stops at Cancel. Avoid automatic instrumentation cleanup on a personal device.
