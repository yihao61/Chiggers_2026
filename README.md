# Rider Voice

Rider Voice is a voice assistant for Android delivery riders. The app uses a 40-order local simulator.

## Features at a glance

| Feature | Implemented in the demo | Yet to be implemented |
| --- | --- | --- |
| **Multi-Platform** | Select demo platforms in Settings. Offers display their platform, with up to two active deliveries, one per platform. | Detect and receive live offers from two delivery apps. |
| **Timed Order Decisions** | Accept or reject an offer by voice or tap within 60 seconds of its first announcement. Name the platform before or after the command. | Submit decisions through the originating live app. |
| **Maps Directions** | Set delivery priority in **Orders**. Directions for the priority delivery open Maps with its next stop first and the other delivery’s next stop second. | Verify routing with live platform data. |
| **Hands-Free Delivery Progress** | Target pickup and drop-off commands by platform. Drop-off completion requires confirmation. | Sync progress and follow each live app’s status requirements. |
| **Shift Controls** | Start Shift serves a fresh demo offer when available. End Shift closes open demo orders for the named platform, or ends the entire shift if no platform is specified. | End shifts through live platform integrations. |
| **Performance Chart** | **Statistics**, immediately left of **Settings**, shows completed demo earnings by day across shifts, with **Total** and per-platform filters. | Include verified live earnings. |
| **Spoken Order Alerts** | Reads payout, distance, pickup, and drop-off for demo offers. | Announce details supplied by live integrations. |
| **Multilingual Voice Controls** | English, Mandarin, Malay, and Tamil, with adjustable command strictness. | Verify headset and noisy-environment speech on a real phone. |
| **Appearance Settings** | Normal, Light, Dark, and Follow Phone. | |
| **Demo Order Queue** | 40 local sample orders for testing. | |

## Try the demo

1. Choose a language, travel mode, and delivery platforms in **Settings**. Tap **Start shift**. Grant microphone access for voice commands or use the on-screen controls.
2. For a Grab offer, say **“Rider, accept Grab”**, **“Rider, reject Grab”**, or **“Rider, repeat.”** Repeating keeps the original deadline.
3. Open **Orders** to manage active deliveries. Say **“Rider, Grab picked up”** at pickup, then **“Rider, Grab delivered”** at drop-off and **“confirm delivery”** when prompted.
4. Open **Statistics** to see completed payouts. Say **“Rider, end shift Grab”** to end Grab’s demo shift, or **“Rider, end shift”** to end the whole session.

## Voice controls

| Language | Wake word | Example actions |
| --- | --- | --- |
| English | Rider | accept, reject, repeat, directions, picked up, delivered, confirm delivery |
| Mandarin | 骑手 / 騎手 | 接单, 拒单, 再说一遍, 导航, 已取餐, 已送达, 确认送达 |
| Malay | Rider, penunggang, or pemandu | terima, tolak, ulang, arah, sudah ambil, sudah hantar, sahkan penghantaran |
| Tamil | ஓட்டுநர் / டிரைவர் | ஏற்று, நிராகரி, மீண்டும் சொல், வழி, எடுத்துவிட்டேன், கொடுத்துவிட்டேன், விநியோகத்தை உறுதிசெய் |

You can say the wake word alone, wait for the beep, then give the command within eight seconds. The app uses the phone’s speech service and listens during a foreground shift. Known commands are interpreted locally. Eligible unmatched phrases can be sent to Gemini when configured. In **Settings**, **Strict** requires exact commands, **Normal** also recognises known variants and supported sentences like “I’d like to accept this order,” and **Relaxed** also tolerates a small wake-word error. Ambiguous commands leave the order pending in all three modes.

## Debugging order data

The app stores decisions and delivery stages in the private Android SQLite database at `/data/user/0/com.example.ridervoice/databases/orders.db` for the primary device user. Use **Android Studio → View → Tool Windows → App Inspection → Database Inspector** with the debug app running. Open the `orders` table to inspect or export the data. [Android Studio Database Inspector](https://developer.android.com/studio/inspect/database)

```sql
SELECT id, restaurant, pickup, dropoff, fee_cents, status, delivery_stage, delivered_at
FROM orders
WHERE status IN ('ACCEPTED', 'REJECTED')
ORDER BY id DESC;
```

For a clean run, end the shift and confirm **Settings → Debug data → Reset sample data**. This clears order history, the active delivery, and earnings on that install, then restores the 40 pending sample orders. It keeps app settings, including language.

## Build

Open the repository root in Android Studio and run the app configuration. For a debug APK from PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug
```

The app uses native Android Views. MainActivity owns decisions and the shift lifecycle. OrderDb stores offers and delivery progress in SQLite, Voice manages speech sessions, and CommandParser handles local commands. The current work and deferred checks are in the team plan. [PLAN.md](PLAN.md)

## Shift home artwork

The hero photo was created with built-in ImageGen. [Rider hero asset](app/src/main/res/drawable-nodpi/rider_shift_hero.png)

> Use case: photorealistic-natural. Asset type: wide landscape hero photo for an Android delivery-rider shift home screen. Candid editorial photograph of one Singapore food courier on a small black electric delivery moped, from behind and a little to the side, wearing a neutral helmet and dark sea-green jacket, compact matte-black delivery box. Rider is on the right third of the frame, parked safely at a quiet Singapore shophouse side street at blue hour, looking ahead. Real urban Singapore, muted teal and charcoal shadows, warm amber storefront spill and soft bokeh, dry asphalt, contemporary documentary photography with natural texture. Horizontally spacious, designed to center-crop to a very wide 2.3:1 card; keep helmet, jacket, and box inside the central height. Left half substantially darker and quieter so an app can place its own overlaid title and button there. No typography, logos, app UI, numbers, readable signs, illustration, or watermarks. Wide landscape.
