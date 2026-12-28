# MyIntervals

[Read in Russian](README_RU.md)

[Download the Android APK](dist/interval-timer.apk?raw=true)

MyIntervals is a repeating interval timer for workouts, exercises, stretching, and other activities that use equal periods of time. It helps you track elapsed time and completed intervals without watching your phone.

Choose a duration in minutes and seconds, then tap **Start**. A short beep sounds halfway through each interval. At the end, the app announces the completed interval's number and immediately starts the next one. The timer repeats until you tap **Stop**. For example, choose **00:30** for 30-second exercises: the first beep sounds after 15 seconds, and interval numbers are announced after 30, 60, 90 seconds, and so on.

This is a native app for Android 8.0 and later. The interface is in Russian. No account is required, and the app does not request internet access. Spoken announcements use an offline voice installed on your phone.

## Usage

1. Install `dist/interval-timer.apk` on your Android device, allowing installation from the source you use to open the APK.
2. Choose minutes and seconds using the two dropdowns, then tap **Start** (`Старт`). The supported duration is **00:01 to 60:00**. Selecting 60 minutes sets seconds to 00. Starting with 00:00 is disabled.
3. The duration dropdowns are at the top, with the **Start / Stop** button directly below. The current interval number and elapsed time appear without extra labels. A horizontal progress bar has four equal segments, followed by the remaining time. A single short beep sounds at 50%; for a 3-second interval, this happens after 1.5 seconds.
4. At the end of each interval, only its number is spoken: “1,” then “2,” and so on, using the selected language and voice. The next interval starts automatically, independently of how long the announcement takes.
5. Tap **Stop** (`Стоп`) in the app or its notification. Starting again begins a new session from interval 1.

The last valid duration is saved. When upgrading from a version with minutes-only input, the previous duration is migrated automatically. You cannot change the duration while the timer is running. After stopping, the counts and progress remain visible while the app screen stays open.

## Voice and background operation

Choose a language and voice in **Speech** (`Озвучивание`). After selection, a sample plays: “Это мой голос” for Russian, “This is my voice” for English, or “1, 2, 3” for other languages. This setting controls the language of spoken numbers; the interface remains in Russian. Your selection is saved and also applies while the timer runs in the background. You can change the language and voice during a session without resetting progress. Opening the app normally does not play a sample.

The midpoint beep is bundled with the app and works offline, even when no speech voice is available. The beep was created with Sound. The original WAV is stored in `assets/audio-source`; the app uses `app/src/main/res/raw/midpoint_beep.wav`. The sound uses media volume and stops when you stop the timer.

The app uses Android's system TextToSpeech engine. The lists show installed offline voices from the current engine; voice names come from that engine. Russian is selected by default. If a language or voice is missing, tap **Android voice settings** (`Настройки голоса Android`) to install it. The initial voice download may require internet access; installed offline voices work without it. If the selected voice is unavailable, the timer continues without spoken announcements and shows a message. Adjust media volume to change playback volume.

The timer runs in a foreground service with a persistent notification and a partial CPU wake lock. For continuous cues with the screen off, allow the battery optimization exemption in the **Screen-off operation** (`Работа с выключенным экраном`) section. The first start without the exemption opens Android's request; only the user can grant it. If declined, the timer still runs, but Android may defer sounds while idle. You can grant the exemption later using the button in this section. The exemption remains enabled after stopping, while the timer's wake lock is released when you tap Stop.

Android ignores ordinary wake locks during Doze, including those held by foreground services. Exempted apps can hold partial wake locks. Idle alarms cannot replace this for short intervals because their firing frequency is limited. See the [Android Doze documentation](https://developer.android.com/training/monitoring-device-state/doze-standby).

On **HONOR**, search Settings for **App launch**, select **MyIntervals**, disable **Manage automatically**, and enable **Run in background**. If restrictions persist, also allow **Auto-launch** and **Secondary launch**. In **Battery optimization → All apps → MyIntervals**, select **Don't allow**, which disallows battery optimization rather than app execution. Labels vary by MagicOS version. See [HONOR's instructions](https://www.honor.com/uk/support/content/en-us00685514/).

On Android 13 and later, allow notifications to see progress and the Stop action outside the app. Denying notification permission does not block the timer.

Force-stopping the app, restarting the phone, or the system terminating the process ends the session. Sessions are not restored automatically. Some manufacturers apply additional restrictions to background apps; you may need to allow background operation in battery settings. The wake lock uses battery during an active session and is released when the timer stops.

## Building

Requirements: JDK 17, Android SDK Platform 35, and Build Tools 35.0.0. Open the project folder in Android Studio, or set the SDK path in `local.properties`:

```properties
sdk.dir=/absolute/path/to/Android/sdk
```

```sh
./gradlew assembleDebug
./gradlew lintDebug
bash scripts/test-timer.sh
```

Build output: `app/build/outputs/apk/debug/app-debug.apk`. The installation copy is `dist/interval-timer.apk`. The APK uses a debug signing key; publishing requires release signing.

The repository includes the Gradle wrapper. SDK installations, JDK installations, dependency caches, `local.properties`, and signing keys are excluded from Git. Configure your own local SDK path before building.

GitHub Actions runs the timer tests, builds the debug APK, and checks Android Lint on pushes and pull requests. Successful runs provide the APK and Lint reports as downloadable artifacts. CI uses its own debug signing key, so its APK may require uninstalling an existing build signed with a different key.

The foreground service uses the `specialUse` type, with its purpose described in the manifest. Publishing on Google Play requires declaring this use case and submitting it for review according to the [Android documentation](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use).

## Verification

`scripts/test-timer.sh` checks interval boundaries, timing without accumulated drift after delayed callbacks, stopping, restarting, the 1–3600 second range, and long sessions. It covers durations of 1 second, 1 minute 15 seconds, and 60 minutes. It also checks midpoint cues, including half-second boundaries for odd durations, prevention of duplicate or stale cues after rollover, stopping, and resetting for a new session. It requires only `java` and `javac`.

On a device, check both dropdowns, the disabled Start action at 00:00, the 60:00 limit, duration persistence after reopening and rotation, repeated intervals with midpoint beeps, all four progress segments, voice samples, number-only announcements, operation with the screen off, and stopping from the notification. No physical device or emulator was used for verification in the current environment.
