<div align="center">

<a href="https://github.com/Shreya34-sys/DOIN"><img src="DOIN-logo.png" width="92" height="92" alt="DOIN logo"></a>

# DOIN

**Plan it. Focus on it. Get it DOIN.**

<p>
  <img alt="Android API 24 and above" src="https://img.shields.io/badge/Android-API%2024%2B-C7F431?style=flat-square&amp;logo=android&amp;logoColor=C7F431&amp;labelColor=171717">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-241F35?style=flat-square&amp;logo=kotlin&amp;logoColor=B5A2FF">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-122D42?style=flat-square&amp;logo=jetpackcompose&amp;logoColor=83C9FF">
  <img alt="Firebase" src="https://img.shields.io/badge/Firebase-392817?style=flat-square&amp;logo=firebase&amp;logoColor=FFAC69">
  <img alt="Gradle" src="https://img.shields.io/badge/Gradle-12332C?style=flat-square&amp;logo=gradle&amp;logoColor=83E8BC">
</p>

[Features](#key-features) · [Screens](#application-screenshots) · [Architecture](#application-architecture) · [Setup](#installation-and-setup) · [Tests](#testing) · [Privacy](#privacy-and-data-storage)

</div>

## About DOIN

A task list tells you what’s left. A calendar tells you when you planned to work. **DOIN connects both to the time you actually spent focusing.**

Block out a study session in Planner, start a timer from the task, then compare the plan with your recorded work in Insights. If the day changes, move the block or find a free slot. Save a schedule that worked as a routine to use again.

Start with **Continue offline** or sign in to a separate account workspace. Cloud sync is optional.

## Key features

| Plan the day | What you can do |
| :--- | :--- |
| **Smart task management** | Create timed blocks, assign color-coded categories, reschedule tasks and mark them complete. |
| **Daily planner** | Switch between day, week and month views. Spot overlaps and free time, copy a day or apply a routine template. |
| **Task reminders** | Get an optional alert at the start of an incomplete task. Tap it to open the matching block in Planner. |
| **User profile** | Set a daily focus goal, wake and sleep times, personal goals and a light or dark theme. |

| Focus and review | From a single session to monthly trends |
| :--- | :--- |
| **Focus timer** | Choose a 25-minute Pomodoro, a custom countdown, a stopwatch or a five-minute break. Pause and resume a session linked to a task. |
| **Notification management** | Control alerts in Profile. Focus completion and task reminders use separate notification channels on Android 8.0 and later. |
| **Progress tracking** | Check completed tasks, remaining tasks and tracked time on Home. Follow streaks and consistency in Insights. |
| **Productivity insights** | Compare planned and actual minutes across days, weeks and months. Explore category breakdowns, peak hours and the productivity score. |

| Choose a workspace | How it works |
| :--- | :--- |
| **Google authentication** | Sign in with Google through Android Credential Manager and Firebase Authentication. |
| **Email and password authentication** | Create an account, sign in or request a password reset. |
| **Offline support** | Plan and focus without an account. Signed-in workspaces also retain pending edits while disconnected. |
| **Cloud synchronization** | Opt in per account and device. Sync tasks, finished sessions, templates, profile goals, categories and theme preferences. |

> **How DOIN counts time**  
> Finish a 60-minute task after recording 35 minutes of focus and Insights credits **35 minutes**. Complete the same block without any recorded focus and it credits **60 minutes** toward actual work. The focus total counts recorded work sessions only. Breaks stay out of both calculations. [See the calculation](app/src/main/java/com/doin/app/domain/DoinCalculators.kt).

## Application screenshots

<!--
Gallery template. Add six 9:20 PNG captures with sample data to docs/screenshots/.
Uncomment each image line when the corresponding file is tracked.
The two rows share the same image dimensions and column widths.
-->

<table>
  <tr>
    <td align="center" width="33%" valign="top">
      <strong>Authentication</strong><br>
      <!-- <img src="docs/screenshots/authentication.png" width="216" height="480" alt="DOIN sign-in and offline entry"><br> -->
      <sub>Sign in or continue offline</sub>
    </td>
    <td align="center" width="34%" valign="top">
      <strong>Home</strong><br>
      <!-- <img src="docs/screenshots/home.png" width="216" height="480" alt="Daily progress and upcoming tasks"><br> -->
      <sub>Today’s progress and tasks</sub>
    </td>
    <td align="center" width="33%" valign="top">
      <strong>Planner</strong><br>
      <!-- <img src="docs/screenshots/planner.png" width="216" height="480" alt="Day timeline with scheduled blocks and free time"><br> -->
      <sub>Time blocks and free slots</sub>
    </td>
  </tr>
  <tr>
    <td align="center" valign="top">
      <strong>Focus</strong><br>
      <!-- <img src="docs/screenshots/focus.png" width="216" height="480" alt="Focus timer linked to a scheduled task"><br> -->
      <sub>One task and its timer</sub>
    </td>
    <td align="center" valign="top">
      <strong>Insights</strong><br>
      <!-- <img src="docs/screenshots/insights.png" width="216" height="480" alt="Planned and actual time in Insights"><br> -->
      <sub>Planned and actual work</sub>
    </td>
    <td align="center" valign="top">
      <strong>Profile</strong><br>
      <!-- <img src="docs/screenshots/profile.png" width="216" height="480" alt="Profile goals, reminders and cloud sync settings"><br> -->
      <sub>Goals, alerts and sync</sub>
    </td>
  </tr>
</table>

## Technology stack

| Area | Implementation |
| :--- | :--- |
| Android | Kotlin · Minimum API 24 · Compile and target API 37 |
| Interface | Jetpack Compose · Material Design 3 · Custom colors, icons and typography |
| State | AndroidX ViewModel · Kotlin coroutines · StateFlow |
| Local persistence | SharedPreferences · JSON serialization |
| Identity | Firebase Authentication · Android Credential Manager · Google ID |
| Synchronization | Cloud Firestore · Snapshot listeners · Transactions |
| Scheduling | AlarmManager · BroadcastReceiver · Immutable PendingIntents · NotificationCompat |
| Build | Android Studio · Gradle 9.6.0 · Kotlin DSL · Android Gradle Plugin 9.5.3 |
| Verification | JUnit 4 · Robolectric · Compose UI testing · AndroidX Test · Firebase Emulator Suite |

[App build configuration](app/build.gradle.kts) · [Dependency versions](gradle/libs.versions.toml)

## Application architecture

DOIN uses a single Android activity and an MVVM-style design. `MainActivity` observes the authentication route and the active workspace. Compose screens render state and send user actions back to the ViewModels.

```mermaid
flowchart TD
    UI["MainActivity · Compose screens"]
    Auth["AuthViewModel · AuthController"]
    Identity["Firebase Authentication"]
    VM["DoinViewModel · StateFlow"]
    Logic["TimerEngine · DoinCalculators"]
    Guest["Offline store"]
    Account["AccountStore · UID and pending edits"]
    Local[("SharedPreferences · JSON")]
    Sync["FirestoreSync"]
    Cloud[("Cloud Firestore")]
    Alerts["Focus alarms · Task reminders"]

    UI <-->|Sign-in and session| Auth
    Auth <--> Identity
    Auth -->|Select workspace| VM
    UI <-->|Actions and UI state| VM
    VM --> Logic
    VM <-->|Offline| Guest
    VM <-->|Signed in| Account
    Guest <--> Local
    Account <--> Local
    Account <-->|Opt-in| Sync
    Sync <--> Cloud
    VM -->|Focus deadline| Alerts
    Auth -->|Observe task changes| Alerts
    Alerts -->|Notification tap| UI
```

- **Workspace lifecycle.** [AuthViewModel](app/src/main/java/com/doin/app/auth/AuthViewModel.kt) selects the store, pauses a running timer on account changes and retires the previous workspace.
- **Task and timer state.** [DoinViewModel](app/src/main/java/com/doin/app/viewmodel/DoinViewModel.kt) coordinates task edits, templates and session history. The domain layer calculates progress, scheduling conflicts and timer duration.
- **Offline edits.** [AccountStore](app/src/main/java/com/doin/app/data/AccountStore.kt) saves changes locally. [FirestoreSync](app/src/main/java/com/doin/app/data/FirestoreSync.kt) checks revisions in transactions and processes server-confirmed snapshots. Deletion markers prevent stale copies from restoring deleted items.
- **Background alerts.** [Focus alarms](app/src/main/java/com/doin/app/focus/FocusAlarm.kt) and [task reminders](app/src/main/java/com/doin/app/reminders/TaskReminders.kt) use separate one-shot alarms. They recheck persisted state before acting. Alerts can arrive late when exact alarm access is unavailable.

## Project structure

```text
DOIN/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/doin/app/
│       │   │   ├── MainActivity.kt
│       │   │   ├── auth/          Sign-in screens, controller and workspace selection
│       │   │   ├── data/          Local stores, serialization and Firestore sync
│       │   │   ├── domain/        Scheduling, timer and Insights calculations
│       │   │   ├── focus/         Timer alarms and completion alerts
│       │   │   ├── model/         Tasks, dates, sessions, templates and preferences
│       │   │   ├── reminders/     Task scheduling and reminder delivery
│       │   │   ├── ui/            Screens, components, icons, previews and theme
│       │   │   └── viewmodel/     Workspace state and user actions
│       │   └── res/               Android resources and backup rules
│       ├── test/                  Local JVM and Robolectric tests
│       └── androidTest/           Device instrumentation test
├── gradle/                        Version catalog, JVM criteria and wrapper
├── operator/                      Private Admin SDK deletion processor and runbook
├── web/delete-account/             Browser deletion request page (unconfigured)
├── tests/rules.mjs                Firestore emulator checks
├── firebase.json                  Emulator and rules configuration
├── firestore.rules                Owner-only document access rules
└── FIRESTORE.md                   Sync behavior and verification guide
```

## Installation and setup

Use Android Studio with Android SDK Platform **37**, a **JDK 25** toolchain for the Gradle daemon and a device or emulator running **API 24+**. The app module targets Java 11 source and bytecode compatibility. Use a Google Play services device or emulator to exercise Google sign-in.

### 1. Clone the repository

```sh
git clone https://github.com/Shreya34-sys/DOIN.git
cd DOIN
```

### 2. Check the Gradle distribution

The checked-in [wrapper properties](gradle/wrapper/gradle-wrapper.properties) point to a local Windows ZIP. If that file is unavailable, change only `distributionUrl` in your local checkout before the first sync.

```properties
distributionUrl=https\://services.gradle.org/distributions/gradle-9.6.0-bin.zip
```

Keep the existing `distributionSha256Sum`. It matches the [Gradle 9.6.0 binary distribution](https://gradle.org/release-checksums/). The [daemon configuration](gradle/gradle-daemon-jvm.properties) specifies JDK 25.

### 3. Configure Firebase

1. Register an Android app with package `com.doin.app` in your development Firebase project.
2. Enable **Email/Password** and **Google** in Firebase Authentication. Add the signing certificate’s SHA-1 fingerprint for [Google sign-in](https://firebase.google.com/docs/auth/android/google-signin). Run `sh gradlew :app:signingReport` or `.\gradlew.bat :app:signingReport` to find it.
3. Download the updated Android configuration to `app/google-services.json`. The build uses the Google Services plugin and the generated web client ID, even if you plan to use offline mode.
4. To test cloud sync, configure the default Firestore database and review [firestore.rules](firestore.rules) before publishing rules to your development project. Follow the [sync guide](FIRESTORE.md) for verification.

Keep Firebase configuration, signing keys and service account credentials out of version control. The Android app requires no admin key.

### 4. Sync and run

Open the repository root in Android Studio. Select **File → Sync Project with Gradle Files**, choose the **app** configuration and a target device, then press **Run**. Choose **Continue offline** to explore the planner without signing in.

## Testing

Run from the repository root. The first command runs local tests and the second builds the debug APK.

**Windows · PowerShell**

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

**macOS · Linux**

```sh
sh gradlew :app:testDebugUnitTest
sh gradlew :app:assembleDebug
```

**Debug APK** · `app/build/outputs/apk/debug/app-debug.apk`

| Suite | What it checks |
| :--- | :--- |
| [Local Android tests](app/src/test/java/com/doin/app) | Authentication flows and layouts, timer accounting, conflicts, Insights, account isolation, sync merges, alarms, reminder delivery and Planner scrolling |
| [Device test](app/src/androidTest/java/com/doin/app/ExampleInstrumentedTest.kt) | The installed application package. Run `sh gradlew :app:connectedDebugAndroidTest` or `.\gradlew.bat :app:connectedDebugAndroidTest` with a device or emulator attached. |
| [Firestore rules](tests/rules.mjs) | Owner access, cross-account denial, signed-out requests and unsupported paths against a local demo project |

With Node.js and the Firebase CLI installed, run the rules suite separately.

```sh
firebase emulators:exec --only auth,firestore --project demo-doin "node tests/rules.mjs"
```

For a device check, enable **Profile → Notifications → Task reminders**, schedule a task a few minutes ahead and lock the screen. Verify one alert opens the right block. Repeat with a task completed before its start, then check a one-minute Custom Focus timer separately.

## Privacy and data storage

| Workspace | Where the data goes |
| :--- | :--- |
| **Continue offline** | Tasks, routines and sessions use the offline store. Signing in leaves those records in place. |
| **Signed in · Sync off** | Each Firebase UID has its own local store. Switching accounts leaves pending edits with their original owner. |
| **Signed in · Sync on** | Profile offers **Sync account only** or a one-time copy of offline tasks, finished sessions and templates. Copying preserves the originals and skips existing IDs. |

Firebase Authentication handles sign-in. The app’s Firestore records exclude authentication credentials, active timer ticks and notification permissions. Task reminder opt-in is local to each profile on each device.

The [security rules](firestore.rules) restrict access to the matching UID under `users/{uid}`. The app reads `settings/profile` and `settings/preferences` individually and stores tasks, finished sessions and templates in separate subcollections. **Synced** requires server confirmation with no pending edits.

### Account deletion

Signed-in users choose **Profile → Delete Account** and type `DELETE`. Only stale sessions need another sign-in check. The server blocks account writes on acceptance. A trusted worker automatically removes and verifies the user’s cloud records and Firebase identity. DOIN then erases that workspace and returns to login. If verification is delayed the workspace stays locked.

The [operator guide](operator/README.md) covers Spark quotas, the required always-on host, recovery and release checks. The [browser request page](web/delete-account/index.html) works independently of Android once configured. Its public configuration and hosting are still pending. Play Console requires a verified public URL before release.

## Future roadmap

**Google Calendar** · The [Profile screen](app/src/main/java/com/doin/app/ui/screens/ProfileScreen.kt) identifies calendar events in Planner as a future integration. Calendar sync is currently disconnected. No release date is specified.

---

<div align="center">

### Developer

**[Shreya Jangam](https://github.com/Shreya34-sys)**

[Project repository](https://github.com/Shreya34-sys/DOIN) · [Back to top](#doin)

</div>
