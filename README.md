# HackRift 2026 · Rider Voice

Rider Voice is an Android demo for delivery riders. It announces the fee, distance, pickup, and drop-off for each demo order. Riders can accept, reject, or repeat the order by voice, or tap Accept or Reject.

- [Team plan and verification checklist](PLAN.md)
- [Collaboration instructions](AGENTS.md)

## Run the demo

1. Choose a voice language, tap **Start shift**, and grant microphone access for voice commands. If you decline, you can still use the decision buttons.
2. The app announces the order and then starts a 60-second decision timer. You can also tap during the announcement. **Repeat** replays the announcement while the original timer keeps running.
3. Use a wake word followed by a command, or say the wake word alone, wait for the beep, and give the command within eight seconds. The app shows the recognition and playback locales when they are available.
4. Accepted fees appear under **Earned**. Accepted, rejected, and timed-out orders survive app restarts. Leaving the app ends the shift and leaves an undecided order pending. **Reset demo** clears the history and restores eight sample orders. Installations upgraded from the original demo keep their five original orders and outcomes until reset.

## Voice phrases

| Language | Primary locale → fallback | Wake word | Accept | Reject | Repeat |
| --- | --- | --- | --- | --- | --- |
| English | en-SG → en-US | Rider | accept | reject | repeat |
| Mandarin | zh-CN → zh-TW | 骑手 / 騎手 | 接单 / 接單 | 拒单 / 拒單 | 再说一遍 / 再說一遍 |
| Malay | ms-MY → ms-SG | Rider or penunggang | terima | tolak | ulang |

English also recognizes “Rider, except” as an accept. Everyday phrases such as “Rider, take your time,” “骑手，今天接单很忙,” and “Rider, terima kasih” leave the order pending. The app asks for a fresh command when final recognition alternatives disagree. The Mandarin and Malay phrases are ready for fluent-speaker review.

The optional sentence-classifier interface is a local placeholder. It returns an unclear result so the rider can try a direct command. Direct voice commands run on the local parser, and tap decisions work independently of speech services.

## Code map

| Area | Source | Responsibility |
| --- | --- | --- |
| App flow | [MainActivity.kt](app/src/main/java/com/example/ridervoice/MainActivity.kt) | Owns the active order, timer, wake window, and final outcomes |
| Rider UI | [RiderScreen.kt](app/src/main/java/com/example/ridervoice/ui/RiderScreen.kt) | Shows the order, language, voice status, decision controls, and earnings |
| Language definitions | [RiderLanguage.kt](app/src/main/java/com/example/ridervoice/voice/RiderLanguage.kt) | Locales, labels, and spoken prompts |
| Local commands | [CommandParser.kt](app/src/main/java/com/example/ridervoice/ai/CommandParser.kt) | Matches complete phrases and checks final recognition alternatives |
| Sentence fallback | [AiInterpreter.kt](app/src/main/java/com/example/ridervoice/ai/AiInterpreter.kt) | Provider placeholder, bounded requests, and result validation |
| Voice | [Voice.kt](app/src/main/java/com/example/ridervoice/voice/Voice.kt) | Speech playback, recognizer sessions, fallback, and wake beep |
| Demo orders | [Orders.kt](app/src/main/java/com/example/ridervoice/orders/Orders.kt) | Sample routes, SQLite outcomes, and accepted-only earnings |

## Build and test

Open the repository root in Android Studio and run the app configuration. The project targets Android SDK 36 with compile SDK 36.1, supports Android API 24 and up, and requests JDK 21 for the Gradle daemon. For command-line builds, set `ANDROID_HOME` or set `sdk.dir` in the root `local.properties`.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

On macOS or Linux, run `sh ./gradlew :app:assembleDebug :app:testDebugUnitTest`. With a test device or emulator connected, run `:app:connectedDebugAndroidTest` through the same wrapper. The instrumentation uses synthetic recognition results and an isolated order database. To verify actual speech recognition, playback, the wake beep, headset routing, background noise, and phrase pronunciation, use a physical phone and follow the demo checklist. [Demo verification](PLAN.md#demo-verification)
