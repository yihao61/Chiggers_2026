# Rider Voice

Rider Voice is a voice-first Android prototype for delivery riders. Its 40-order simulator uses **GrabFood**, **foodpanda**, and **Deliveroo** as demo platforms. Offers, decisions, deliveries, shifts, and payouts are simulated on the device.

## Features at a glance

| Feature | Available on `kiro` | Pending |
| --- | --- | --- |
| **Multi-platform** | Select any of the three demo platforms in **Settings**. The app presents one offer at a time and supports two active deliveries at once, one per platform. | Detect live offers from connected rider apps and compare nearby orders across platforms. |
| **Timed order decisions** | Accept or reject by tap or voice. A named command targets the matching offer. The 60-second countdown starts after the first announcement and continues during a repeat. | Submit live acceptance and rejection through the originating platform. |
| **Maps directions** | Choose bicycle or motorbike mode. **Directions** automatically compares valid pickup and drop-off sequences for active deliveries and opens the selected route in Google Maps. | Verify routing with live platform data and on-device Maps behaviour. |
| **Hands-free delivery progress** | Update pickup and drop-off by platform. Confirm drop-off to complete the delivery and record its payout. | Sync delivery status with each platform and handle its required steps. |
| **Shift controls** | Start Shift serves a fresh demo offer when available. End Shift closes open demo orders for the named platform or ends the whole session when no platform is named. | Connect shift controls to live platforms. |
| **Performance chart** | **Statistics**, immediately left of **Settings**, shows completed demo earnings by day across shifts. View **Total** or filter by Grab, Foodpanda, or Deliveroo. | Import and report verified live payouts. |
| **Spoken offer alerts** | Reads the platform, payout, distance, pickup, and drop-off. | Announce live offers and provide standalone payout, distance, and nearby-order queries. |
| **Multilingual voice** | English, Mandarin, Malay, and Tamil. Strict, Normal, and Relaxed command matching. | Verify recognition on real phones, including headsets and background noise. |
| **Appearance** | Normal, Light, Dark, and Follow Phone. | |
| **Demo orders** | A 40-order local queue. **Reload sample orders** refills an empty queue when deliveries are clear. | |

## Run the demo

1. Open the repository root in Android Studio, let Gradle sync, and run **app** on a device or emulator.
2. In **Settings**, select a language, travel mode, and demo platforms. Tap **Start shift**. Grant microphone access for voice commands. The decision buttons also work with the microphone off.
3. Accept a demo offer and open **Orders**. Use **Directions**, then return to Rider Voice to mark pickups and deliveries. The app listens while it is in the foreground.

### Smart Routing

With multiple accepted orders, both the Directions button and voice command compare stop sequences using road travel estimates from the rider's current location. Each pickup precedes its own drop-off. The route with the earliest finish that preserves every known deadline wins. Among routes that finish within 30 seconds of the earliest, the app prefers more time before the tightest deadline. The planner allows two minutes at each stop and a three-minute deadline buffer. If all routes risk a deadline, the app warns the rider and chooses the route with the smallest worst shortfall.

For a debug demo, enable Google Routes API and set `ROUTES_API_KEY` in the untracked `local.properties` or `.env` file, then rebuild and grant location access when prompted. With unavailable location or road estimates, Directions opens the requested next stop and reports that route estimates are unavailable. Each request recalculates from the current location and active order stages.

Newly accepted demo orders receive a simulated deadline 35 minutes after acceptance. Older active orders have provisional timing. The demo uses a fixed stop allowance when restaurant readiness is unknown. Live platform deadlines, restaurant readiness, and route-based checks for pending offers require platform integration.
4. Mark the order picked up, then delivered, and confirm the drop-off. Open **Statistics** to see the completed payout.

## Voice commands

Say the wake word with the command or say it on its own and give the command within eight seconds of the beep. Use the platform's spoken name, such as **Grab**, **Foodpanda**, or **Deliveroo**, before or after the command. The parser recognises common variants such as “GrabFood”, “Panda”, and “Deliver Roo”.

| Example | What happens |
| --- | --- |
| “Rider, accept Grab” | Accept the current Grab offer and start its delivery. |
| “Rider, reject Foodpanda” | Reject the current Foodpanda offer and allow the queue to advance. |
| “Rider, repeat” | Reread the pending offer, current destination, or status, depending on the session state. |
| “Rider, Deliveroo directions” | Request directions from the Deliveroo card by voice. Smart Routing includes all active deliveries when estimates are available. |
| “Rider, Grab picked up” | Move the active Grab delivery from pickup to drop-off. |
| “Rider, Grab delivered” | Ask for drop-off confirmation. Say “confirm delivery” or “cancel” during the 15-second voice response window. |
| “Rider, status” / “Rider, help” | Hear current delivery progress or prompts for the current stage. |
| “Rider, end shift Grab” | End Grab's demo shift and close its unfinished orders. |
| “Rider, end shift” | End the full session and close its unfinished demo orders. |

| Language | Wake word | Example actions |
| --- | --- | --- |
| English | Rider | accept, reject, repeat, directions, picked up, delivered, confirm delivery |
| Mandarin | 骑手 / 騎手 | 接单, 拒单, 再说一遍, 导航, 已取餐, 已送达, 确认送达 |
| Malay | Rider, penunggang, or pemandu | terima, tolak, ulang, arah, sudah ambil, sudah hantar, sahkan penghantaran |
| Tamil | ஓட்டுநர் / டிரைவர் | ஏற்று, நிராகரி, மீண்டும் சொல், வழி, எடுத்துவிட்டேன், கொடுத்துவிட்டேன், விநியோகத்தை உறுதிசெய் |

**Strict** requires exact command phrases. **Normal** also recognises supported variants and natural phrases. **Relaxed** tolerates some wake-word mishearings across the supported languages. The app checks supported phrases locally. If Gemini is configured, eligible unmatched text can be sent for interpretation. Keep `GEMINI_API_KEY` in an untracked local configuration file and use demo data for testing.

If a named platform has no delivery at the requested stage, directions and progress commands can use the sole eligible delivery. If several deliveries are eligible, the app asks the rider to specify a platform or reports that the named platform has no matching delivery.

## Build and verification

From PowerShell at the repository root:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

The debug app includes **Settings → Debug data → Reset sample data**. End the shift before resetting. Reset clears this installation's demo progress and earnings, restores 40 pending sample orders, and preserves app settings.

With the debug app running, use **Android Studio → View → Tool Windows → App Inspection → Database Inspector** to inspect the `orders` table in `orders.db`. For example:

```sql
SELECT id, platform, restaurant, pickup, dropoff, fee_cents, status, delivery_stage, delivered_at
FROM orders
ORDER BY id DESC;
```

## Project structure

| Component | Responsibility |
| --- | --- |
| `MainActivity` | Shifts, offer decisions, delivery progress, and Maps handoff |
| `RiderScreen` | Ride, Orders, Statistics, Settings, and appearance |
| `OrderDb` | Demo orders, delivery state, and earnings aggregation in SQLite |
| `Voice` and `CommandParser` | Speech recognition, spoken prompts, and local command parsing |
| `SpeechAssistant` | Optional Gemini interpretation of eligible voice transcripts |

See the [team plan](PLAN.md) for workstreams and test coverage. The shift home photo was created with ImageGen. [View the asset](app/src/main/res/drawable-nodpi/rider_shift_hero.png).
