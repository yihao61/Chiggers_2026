# Rider Voice team plan

Rider Voice is built around quick order decisions and a hands-free delivery workflow. The rider can read price, route, and time remaining in one glance, hear an order, then accept, reject, or repeat it by voice. The tap controls remain available as a fallback.

## Branch integration

- [x] Codex on `zl` integrated `main` into the delivery workflow. Settings include delivery apps and voice strictness, Tamil uses the shared app and speech language, and sentence matching stays on-device.
- The debug APK, 17 JVM tests, and 10 Android 17 (API 37) emulator tests passed. Coverage includes the decision deadline, late replies, persisted app settings and branding, completed-delivery earnings, recognizer session isolation, and upgrade from the original orders database. Physical-phone audio and fluent-speaker review remain open. [Activity tests](app/src/androidTest/java/com/example/ridervoice/OrderFlowInstrumentedTest.kt), [SQLite tests](app/src/androidTest/java/com/example/ridervoice/OrderDbInstrumentedTest.kt), [recognizer tests](app/src/androidTest/java/com/example/ridervoice/voice/VoiceRecognitionInstrumentedTest.kt)

## Voice-first rider workflow

Owner: Codex on `zl` (rider UI, order intake and persistence, voice controls, and app flow).

- [x] Use hard-coded orders through the local store while Firebase is a placeholder, and preserve order and delivery history.
- [x] Give riders a focused shift screen and an at-a-glance layout for offers and the active delivery.
- [x] Support wake-gated shift controls, order decisions, directions, pickup, and drop-off by voice with tap fallback.
- [x] Keep route and progress available across navigation handoffs and app restarts.

The debug APK assembled. An isolated Android emulator preview showed the shift home, live offer, pickup, drop-off, and confirmation screens. A delivery reopened at the saved drop-off stage and credited its $7.20 fee after confirmation. Voice validation on a physical device and Firebase integration are deferred.

- [x] Codex on `zl`: Show accepted and rejected offers in rider history, and keep the pending dispatch queue internal. Debug APK build and SQLite history checks passed.

- [ ] Codex on zl: Add a unified app language and debug dataset reset for the rider settings.

## Repository layout

- [x] **Codex:** Verify the Markdown links and build instructions after moving the Android project to the repository root. All relative links resolve, and the Windows debug build and unit tests pass.

## First task · Prevent false accepts

Owner: Codex on `zl` (parser and activity-flow regression checks).

- [x] **Languages + Orders and testing:** Fix [CommandParser.kt](app/src/main/java/com/example/ridervoice/ai/CommandParser.kt) before expanding vocabulary or enabling Gemini. Match deliberate short commands and approved phrases. Check the whole utterance for context, negation, or conflicting intent before treating it as an accept.
- [x] Add regression tests for “Rider, take your time,” “we should take a break” inside the wake window, and a correction beyond the first four words, such as “Rider, I think I’ll accept. Actually, don’t accept.” Verify that ambiguous phrases leave the order pending, explicit commands and “Rider, except” still work, and “accept” outside the wake window stays ignored. Exercise conflicting recognition alternatives in the activity flow.

## Workstream ownership

Set the owner when a task is claimed. The file column lists each workstream's starting point.

| Workstream | Owner | Starting point |
| --- | --- | --- |
| UI | Codex on `zl` | [`ui/RiderScreen.kt`](app/src/main/java/com/example/ridervoice/ui/RiderScreen.kt) |
| AI sentences | Codex on `zl` | [`ai/AiInterpreter.kt`](app/src/main/java/com/example/ridervoice/ai/AiInterpreter.kt) |
| Languages | Codex on `zl` | [`voice/RiderLanguage.kt`](app/src/main/java/com/example/ridervoice/voice/RiderLanguage.kt) and [`ai/CommandParser.kt`](app/src/main/java/com/example/ridervoice/ai/CommandParser.kt) |
| Voice | Codex on `zl` | [`voice/Voice.kt`](app/src/main/java/com/example/ridervoice/voice/Voice.kt) |
| Orders and testing | Codex on `zl` | [`orders/Orders.kt`](app/src/main/java/com/example/ridervoice/orders/Orders.kt) and device testing |

### 1. UI

- [x] Make price, route, distance, countdown, and Accept/Reject easy to scan. Check the layout on a small phone and at larger system text sizes.
- [x] Add a language picker with a visible selected language. Use the shared language identifiers and display names from Languages. Route changes through `MainActivity` so Voice and Languages receive the same selection.
- [x] Cover waiting, announcing, listening, thinking, and decision states. Show the earnings total from Orders and testing and keep the tap controls reachable during an active order.

### 2. AI sentences

- [x] Keep sentence classification on-device. Use deliberate whole-utterance matches for the supported indirect phrases and leave ambiguous speech pending.
- [x] Interpret only eligible final transcripts after the wake gate and local rule check. Keep unrelated conversation, ambiguous accepts, and conflicting recognition alternatives from becoming decisions. Test filler words, indirect phrasing, negation, and mixed-language sentences.
- [x] Deliver the result exactly once on the main thread. Map timeouts, network or configuration failures, and malformed output to `UNCLEAR`. Verify with Voice and Orders and testing that a late reply cannot change an expired, answered, or replaced order.

### 3. Languages

- [x] Agree on the supported language IDs, recognition and text-to-speech locales, picker labels, wake words, and command phrases with UI and Voice. Use the same language definitions across the three workstreams.
- [x] Baseline English with direct commands, the two-part wake flow, and confirmed mishearings such as “except” for “accept.” Keep aliases in deliberate command contexts.
- [ ] Add Mandarin, then Malay. Preserve Chinese characters during parsing. For each language, ask a fluent speaker to review trigger words, commands, common mishearings, negation, and everyday phrases that should leave an order pending.

### 4. Voice

- [x] Apply the selected language to the recognizer and spoken order prompts. When switching languages, restart listening cleanly and verify that callbacks from the previous session cannot affect the current order. Show which language is active if a speech service falls back.
- [ ] Verify on a real Android phone with the built-in speaker/mic and a headset, in quiet and with background noise. Check beep-to-command timing, repeat playback, microphone recovery, and that the app's own speech leaves the order pending.
- [x] Exercise missing microphone permission, unavailable speech services, and network loss. Report how the screen and tap controls behave so the team can agree on any changes to button-only use.

### 5. Orders and testing

- [x] Add realistic Singapore demo orders with varied fees, routes, and distances.
- [x] Calculate demo earnings from accepted orders in SQLite using integer cents. Make the displayed total agree with the accepted count after a decision, an app restart, and a demo reset. Rejected or timed-out orders contribute zero.
- [ ] Run the [demo verification](#demo-verification) and file reproducible bugs. Start with the current demo and the English parser regression cases while the other workstreams are in progress.

## Integration order

1. Fix the false-accept path and verify the English baseline. UI redesign, fixtures, voice testing, language phrase lists, and Firebase setup can progress in parallel.
2. Agree on the language definitions before wiring the picker, parser, and voice settings together. Coordinate edits to `MainActivity.kt` in small pull requests with an owner for each integration.
3. Verify the wake-gated local rules in English, Mandarin, Malay, and Tamil. Run the demo checklist with the full set of changes.

## Demo verification

| Exercise | Expected result |
| --- | --- |
| Start shift, hear an order, and wait | Fee, distance, pickup, and drop-off are announced. The 60-second timer starts after the announcement. An unanswered order counts as timed out and advances. |
| Say “Rider, accept”, “Rider, reject”, and “Rider, repeat” on active orders | Accept and Reject save one decision each. Repeat replays the order and the original timer keeps running. |
| Say “Rider,” wait for the beep, then say “accept.” Also try “accept” with no wake word and after the wake window expires | The command after the beep works within eight seconds. “Accept” without an active wake window leaves the order pending. |
| Try “Rider, take your time,” “we should take a break” during the wake window, a negated sentence, and conflicting transcript alternatives | The examples of chatter and conflicting input leave the order pending. Negated speech never triggers unintended acceptance. |
| Tap a decision button while a test classifier is pending, then release its reply after timeout or shift end | A valid tap wins if the order is still active. Late responses leave the stored outcome and any subsequent order untouched. |
| Change language, try the approved wake and command phrases, then repeat with a headset and background noise | The selected or fallback language is clear. The app uses the corresponding voice and parser settings, and uncertain speech leaves the decision with the rider. |
| Accept two orders, reject one, time out on one, restart the app, then reset | Counts and accepted-only earnings survive restart. Reset restores the seed orders and zeroes the demo totals. |

## Verification on `zl`

- The debug build, 13 JVM tests, and seven Android 17 (API 37) emulator tests passed. The activity tests cover conflicting final transcripts, repeat timing, a language change, a tap during classification, and replies after timeout or shift end. [Activity regression tests](app/src/androidTest/java/com/example/ridervoice/OrderFlowInstrumentedTest.kt)
- The 320 dp emulator layout at 200% text size displayed the complete fee, distance, timer, pickup, drop-off, and both decision buttons. Denying microphone permission kept the buttons usable. The installed app showed $7.20 after accepting and relaunching, then reset to eight pending orders and $0.00. The SQLite test also verified two accepted orders, one rejected order, one timed-out order, and persistence across reopening the database. [SQLite regression test](app/src/androidTest/java/com/example/ridervoice/OrderDbInstrumentedTest.kt)
- A button-only Android 17 emulator run used the actual 60-second decision window. The screen held the timer during the announcement, the unanswered Clementi-to-Tuas order timed out, and the app advanced to Hougang-to-Serangoon. After restarting, it showed two accepted orders, one rejected, one timed out, four pending, and $12.60 earned. Reset restored eight pending orders and $0.00.
- The emulator showed a network warning while offline, and Reject persisted. With both speech-service apps temporarily disabled, Accept persisted and earned $5.40. The emulator settings were restored.
- The recognizer regression used synthetic callbacks to verify that switching languages requests zh-CN, falling back requests zh-TW, and callbacks from retired sessions cannot reach the order flow after a switch, a fallback, or a stop. [Recognizer regression test](app/src/androidTest/java/com/example/ridervoice/voice/VoiceRecognitionInstrumentedTest.kt)
- The rebuilt APK reached Listening with the emulator’s English recognizer using en-SG and reported an en-GB playback voice.
- The emulator used zh-CN and ms-MY playback voices. Its recognition service reported both languages unavailable, so spoken-command recognition for those languages remains part of the phone pass.
- The sentence-classifier checks use the local placeholder and synthetic responses. Live Firebase and Gemini setup is deferred.
- The physical-phone pass and fluent Mandarin, Malay, and Tamil review are deferred. Check the built-in mic and speaker, headset, quiet and noisy conditions, recognition during language changes, and whether playback leaves orders pending. [Demo verification](#demo-verification)
