# Working on Rider Voice

Read [README.md](README.md) for the current app and [PLAN.md](PLAN.md) for tasks, shared files, and acceptance checks. These instructions apply to teammates and AI agents across the repository.

## Coordinate changes

- Claim a plan item before editing. Record the owner in the plan or linked issue so two people or agents can avoid editing the same code. Use one focused branch or pull request per task.
- Coordinate changes to `MainActivity.kt`, shared order or command types, and Gradle or manifest files with the affected workstream owners. Flag interface changes in the handoff and update every affected caller together.
- Keep changes focused on the task and preserve existing team edits. Follow the current Kotlin and Android Views conventions when changing the rider screen.
- Hand off with the user-visible change, affected files or interfaces, checks run and their results, and any follow-up or blocker. Mark a checklist item complete after its acceptance checks pass and link the pull request or test evidence when available.

## Protect the order flow

- Keep `MainActivity` responsible for order decisions. Each order may reach one final status. Ignore callbacks for a previous order or after a decision, timeout, shift end, or reset.
- Keep Accept and Reject buttons available while an order is actionable. Preserve the one-minute timer after the first announcement. A repeat, wake word, recognition retry, or AI request must leave the existing deadline in place.
- Require a wake word in the utterance or a valid wake window before interpreting speech. Use a clear, affirmative command or sentence before accepting. For ambiguous or conflicting input, ask again or keep listening. Act on final recognition results only.
- Keep the mic paused during spoken prompts and stop voice work when the shift or activity stops. Coordinate recognition language, spoken language, and command vocabulary when adding a language.
- Keep service credentials, signing material, and raw rider audio or transcripts out of Git, test fixtures, and pull request logs. Use synthetic phrases and demo orders. Send only the text and order fields needed for sentence classification, and keep local commands usable when Gemini is unavailable.
- Keep fees and earnings in integer cents until formatting them for display. Preserve existing on-device data when a schema change requires an upgrade.

## Verify and report

- Run the Gradle wrapper from the repository root. In PowerShell, use `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest`. On macOS or Linux, use `sh ./gradlew :app:assembleDebug :app:testDebugUnitTest`.
- Add regression cases for changed command parsing, decision behavior, or earnings calculations. Use a real Android phone for mic, speaker, headset, noise, and language checks. Use [the demo checklist](PLAN.md#demo-verification) for the flows affected by the change.
- For a bug, record the build or commit, device and Android version if relevant, language, audio setup, exact demo phrase or actions, and expected and observed results. State which checks the environment prevented or which checks remain open.
