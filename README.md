# HackRift 2026 · Rider Voice

Rider Voice is an Android demo for delivery riders. It reads an incoming order aloud so the rider can accept, reject, or hear it again by voice. Accept and Reject buttons provide a tap fallback during an active order.

- [Team plan and backlog](PLAN.md)
- [Collaboration instructions for teammates and AI agents](AGENTS.md)

## How the demo works

1. Tap **Start shift** and grant microphone permission. The app loads the next pending demo order and reads its fee, distance, pickup, and drop-off aloud.
2. After the announcement, the app starts a 60-second decision timer and listens. Say **“Rider, accept”**, **“Rider, reject”**, or **“Rider, repeat”**. You can also say **“Rider”**, wait for the beep, and give the command within eight seconds.
3. An isolated **“accept”** is ignored outside the wake window. An undecided order times out and is skipped. **Repeat** replays the order while the existing timer keeps running.
4. The app saves accepted, rejected, and timed-out orders in its on-device database and shows their counts. **Reset demo** restores the five sample orders. Leaving the app ends the active shift. An undecided order remains pending.

## Code map

| Area | Source | Responsibility |
| --- | --- | --- |
| App flow | [MainActivity.kt](app/src/main/java/com/example/ridervoice/MainActivity.kt) | Shift, microphone permission, active order, wake window, decision timer, and final outcomes |
| Rider UI | [RiderScreen.kt](app/src/main/java/com/example/ridervoice/ui/RiderScreen.kt) | Android Views for the order, transcript, countdown, controls, and counts |
| Local commands | [CommandParser.kt](app/src/main/java/com/example/ridervoice/ai/CommandParser.kt) | English wake words, complete command phrases, recognition variants such as “except,” and agreement across final recognition alternatives |
| Sentence fallback | [AiInterpreter.kt](app/src/main/java/com/example/ridervoice/ai/AiInterpreter.kt) | Stub for the planned Gemini integration. Unclear voice input currently prompts the rider again through the local decision flow |
| Voice | [Voice.kt](app/src/main/java/com/example/ridervoice/voice/Voice.kt) | Android speech recognition, text-to-speech, wake beep, and microphone restarts |
| Demo orders | [Orders.kt](app/src/main/java/com/example/ridervoice/orders/Orders.kt) | Five seeded Singapore routes, fee and distance formatting, and SQLite order status |

## Current gaps

- **English voice decisions:** “Rider, take your time,” chatter during the wake window, and utterances with corrections leave the order pending. The app asks again when final recognition alternatives disagree on a command.
- **Language and voice:** Recognition starts in Singapore English (`en-SG`) and falls back to US English on unsupported-language errors. Text-to-speech requests UK English. The parser tokenizes English text. The language picker, Mandarin, Malay, and real-device voice validation are planned.
- **Order flow:** The demo shows outcome counts. Earnings and additional fixtures are planned. Starting a shift currently requires microphone permission, so button fallback applies once an order is on screen.
- **Test coverage:** JVM tests cover the English wake gate, complete phrases, and conflicting recognition alternatives. The [plan](PLAN.md#demo-verification) lists the on-device demo checks.

## Run locally

Open the repository root in Android Studio and run the `app` configuration. The checked-in build targets Android SDK 36 with compile SDK 36.1, supports Android API 24 and up, and requests JDK 21 for the Gradle daemon. For command-line builds, set `ANDROID_HOME` or set `sdk.dir` in `local.properties` at the repository root. Use a physical Android phone to verify the mic, speaker, and headset.

From the repository root in PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

On macOS or Linux, run `sh ./gradlew :app:assembleDebug :app:testDebugUnitTest` from the repository root. With an Android device or emulator connected, run `:app:connectedDebugAndroidTest` through the same wrapper for instrumentation tests.
