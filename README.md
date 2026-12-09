# Rider Voice

Rider Voice is a voice-first Android prototype for delivery riders. It reads incoming offers aloud and guides riders from acceptance through pickup and drop-off. The app uses a local demo queue for testing the full delivery flow.

## Features at a glance

| Feature | What it does | Status |
| --- | --- | --- |
| **Spoken order alerts** | Reads the payout, distance, pickup, and drop-off for incoming demo offers. | Available |
| **Timed order decisions** | Gives the rider 60 seconds after the first announcement to accept or reject by voice or tap. Unanswered offers expire. | Available |
| **Hands-free delivery progress** | Guides the rider through pickup, drop-off, and delivery confirmation. Supports one active delivery at a time. | Available |
| **Maps directions** | Opens navigation to the current stop using the selected bicycle or motorbike mode. | Available |
| **Multilingual voice controls** | Supports English, Mandarin, Malay, and Tamil with adjustable command strictness. | Available |
| **Shift controls** | **Start shift** resumes a saved delivery or loads the next available demo order. **End shift** stops listening and preserves an accepted delivery. Riders can pause and resume new offers. | Available |
| **Order history and earnings** | **Orders** shows accepted and rejected offers and delivery progress. **Today** shows earnings from completed deliveries. | Available |
| **Performance Chart** | Replaces Order History and Earnings with a chart of all recorded earnings over time, including past shifts. | Planned |
| **Simpler shift controls** | Removes Pause Offers and Resume. **End shift** ends the current offer or delivery. **Start shift** generates a new order. | Planned |
| **Appearance settings** | Offers Normal, Light, Dark, and Follow Phone. | Available |
| **Demo order queue** | Provides 40 local sample orders for testing. | Available |

## Try a delivery

1. In **Settings**, choose your app language, travel mode, and demo delivery platforms.
2. Tap **Start shift**. Grant microphone access to enable voice commands. The on-screen buttons also work with the microphone off.
3. After hearing the offer, say **“Rider, accept”**, **“Rider, reject”**, or **“Rider, repeat.”** Repeating the offer keeps its original deadline.
4. After accepting, say **“Rider, directions”** to hear the current destination and open Maps. Return to Rider Voice for the next delivery action. Voice recognition runs while Rider Voice is in the foreground.
5. Say **“Rider, picked up”** to move to drop-off. At drop-off, say **“Rider, delivered”**, then **“confirm delivery”**. The completed fee appears under **Today**.
6. Use **Orders** to review decisions and delivery progress. When the demo queue is empty, use **Settings → Reload sample orders** to refill it and keep the existing history.

## Voice commands

| Say | Action |
| --- | --- |
| Accept / Reject | Respond to a pending offer. During delivery confirmation, Accept confirms and Reject cancels. |
| Repeat | Reread the pending offer, the current destination, or the shift status. |
| Directions | Read the current delivery stop and open Maps. |
| Picked up | Save pickup progress and switch to drop-off. |
| Delivered | Ask the rider to confirm drop-off. |
| Confirm delivery / Cancel | Complete the delivery or return to drop-off. |
| Status / Help | Read delivery progress or the commands available at the current stage. |
| Pause offers / Resume | Suspend or resume new offers. |
| End shift | End the session. If an offer is pending, the voice command asks the rider to decide first. |

Say the wake word with the command or say it by itself, wait for the beep, and give the command within eight seconds.

| Language | Wake word | Example actions |
| --- | --- | --- |
| English | Rider | accept, reject, repeat, directions, picked up, delivered, confirm delivery |
| Mandarin | 骑手 / 騎手 | 接单, 拒单, 再说一遍, 导航, 已取餐, 已送达, 确认送达 |
| Malay | Rider, penunggang, or pemandu | terima, tolak, ulang, arah, sudah ambil, sudah hantar, sahkan penghantaran |
| Tamil | ஓட்டுநர் / டிரைவர் | ஏற்று, நிராகரி, மீண்டும் சொல், வழி, எடுத்துவிட்டேன், கொடுத்துவிட்டேன், விநியோகத்தை உறுதிசெய் |

The language setting applies to the interface, spoken prompts, and speech recognition. **Strict** requires exact commands. **Normal** also accepts known variants and supported phrases. **Relaxed** can tolerate a small wake-word error. The app checks speech locally first and can send eligible unmatched phrases to Gemini when configured. Unclear commands leave the order unchanged.

## Build and run

Open the repository root in Android Studio, let Gradle sync, and run the **app** configuration on an emulator or Android phone.

To build a debug APK from PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug
```

Gemini is optional. For local testing, set `GEMINI_API_KEY` in `local.properties` or `.env` at the repository root. Keep these files and the key out of Git.

## Inspect or reset demo data

With the debug app running, open **View → Tool Windows → App Inspection → Database Inspector** in Android Studio. The app stores order decisions and delivery stages in the `orders` table of `/data/user/0/com.example.ridervoice/databases/orders.db` for the primary device user. [Database Inspector guide](https://developer.android.com/studio/inspect/database)

```sql
SELECT id, restaurant, pickup, dropoff, fee_cents, status, delivery_stage, delivered_at
FROM orders
WHERE status IN ('ACCEPTED', 'REJECTED')
ORDER BY id DESC;
```

To start a clean demo, end the shift and confirm **Settings → Debug data → Reset sample data**. This clears local order history, active delivery, and earnings, then restores the 40 sample orders. App settings are preserved.

## Project structure

| Component | Responsibility |
| --- | --- |
| `MainActivity` | Shift lifecycle, order decisions, and delivery progress |
| `RiderScreen` | Rider screens and appearance settings |
| `OrderDb` | Demo offers, delivery history, and earnings in SQLite |
| `Voice` | Speech recognition and spoken prompts |
| `CommandParser` | Wake-word handling and local command parsing |

See the [team plan](PLAN.md) for workstreams and verification.

## Shift home artwork

The shift home photo was created with ImageGen. [View the rider hero asset](app/src/main/res/drawable-nodpi/rider_shift_hero.png)

<details>
<summary>Original image prompt</summary>

> Use case: photorealistic-natural. Asset type: wide landscape hero photo for an Android delivery-rider shift home screen. Candid editorial photograph of one Singapore food courier on a small black electric delivery moped, from behind and a little to the side, wearing a neutral helmet and dark sea-green jacket, compact matte-black delivery box. Rider is on the right third of the frame, parked safely at a quiet Singapore shophouse side street at blue hour, looking ahead. Real urban Singapore, muted teal and charcoal shadows, warm amber storefront spill and soft bokeh, dry asphalt, contemporary documentary photography with natural texture. Horizontally spacious, designed to center-crop to a very wide 2.3:1 card; keep helmet, jacket, and box inside the central height. Left half substantially darker and quieter so an app can place its own overlaid title and button there. No typography, logos, app UI, numbers, readable signs, illustration, or watermarks. Wide landscape.

</details>
