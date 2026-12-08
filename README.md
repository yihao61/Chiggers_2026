# Rider Voice

Rider Voice is a voice-first Android rider app. It reads incoming offers aloud and guides the rider from acceptance to pickup and drop-off. Orders currently come from a small fixed local queue. A dispatcher or Firebase can supply the queue later.

## Ride flow

1. In **Settings**, choose **App language**, bicycle or motorbike directions, and the delivery apps for your sample offers. The language choice applies to the interface, spoken prompts, and voice recognition. Tap **Start shift** and grant microphone access to enable voice. The decision controls also work with microphone access off.
2. The app reads the offer and starts its 60-second decision timer. Say **“Rider, accept”**, **“Rider, reject”**, or **“Rider, repeat”**. A repeat keeps the original deadline.
3. On an accepted job, say **“Rider, directions”** to hear the current destination and open the maps app. Rider Voice listens in the foreground, and the delivery stays saved while maps is open. Return to Rider Voice for the next delivery action.
4. Say **“Rider, picked up”** to move to drop-off. Say **“Rider, delivered”** and then **“confirm delivery”** to finish. The confirmation is tied to that delivery. Completed fees appear under **Today**.
5. Use **“Rider, status”**, **“Rider, pause offers”**, **“Rider, resume”**, **“Rider, help”**, and **“Rider, end shift”** for shift controls. The app keeps one active delivery and saves it across restarts.
6. **Orders** shows offers you accepted or rejected, with progress for accepted deliveries. **Settings → Reload sample orders** appends the fixed queue when it is empty and preserves the existing history.

## Voice controls

| Language | Wake word | Example actions |
| --- | --- | --- |
| English | Rider | accept, reject, repeat, directions, picked up, delivered, confirm delivery |
| Mandarin | 骑手 / 騎手 | 接单, 拒单, 再说一遍, 导航, 已取餐, 已送达, 确认送达 |
| Malay | Rider, penunggang, or pemandu | terima, tolak, ulang, arah, sudah ambil, sudah hantar, sahkan penghantaran |
| Tamil | ஓட்டுநர் / டிரைவர் | ஏற்று, நிராகரி, மீண்டும் சொல், வழி, எடுத்துவிட்டேன், கொடுத்துவிட்டேன், விநியோகத்தை உறுதிசெய் |

You can say the wake word alone, wait for the beep, then give the command within eight seconds. The app uses the phone’s speech service and listens during a foreground shift. Rider Voice classifies recognised text on-device. In **Settings**, **Strict** requires exact commands, **Normal** also recognises known variants and supported sentences like “I’d like to accept this order,” and **Relaxed** also tolerates a small wake-word error. Ambiguous commands leave the order pending in all three modes.

## Debugging order data

The app stores decisions and delivery stages in the private Android SQLite database at `/data/user/0/com.example.ridervoice/databases/orders.db` for the primary device user. Use **Android Studio → View → Tool Windows → App Inspection → Database Inspector** with the debug app running. Open the `orders` table to inspect or export the data. [Android Studio Database Inspector](https://developer.android.com/studio/inspect/database)

```sql
SELECT id, restaurant, pickup, dropoff, fee_cents, status, delivery_stage, delivered_at
FROM orders
WHERE status IN ('ACCEPTED', 'REJECTED')
ORDER BY id DESC;
```

For a clean run, end the shift and confirm **Settings → Debug data → Reset sample data**. This clears order history, the active delivery, and earnings on that install, then restores the eight pending sample orders. It keeps app settings, including language.

## Build

Open the repository root in Android Studio and run the app configuration. For a debug APK from PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug
```

The app uses native Android Views. MainActivity owns decisions and the shift lifecycle. OrderDb stores offers and delivery progress in SQLite, Voice manages speech sessions, and CommandParser handles local commands. The current work and deferred checks are in the team plan. [PLAN.md](PLAN.md)

## Shift home artwork

The hero photo was created with built-in ImageGen. [Rider hero asset](app/src/main/res/drawable-nodpi/rider_shift_hero.png)

> Use case: photorealistic-natural. Asset type: wide landscape hero photo for an Android delivery-rider shift home screen. Candid editorial photograph of one Singapore food courier on a small black electric delivery moped, from behind and a little to the side, wearing a neutral helmet and dark sea-green jacket, compact matte-black delivery box. Rider is on the right third of the frame, parked safely at a quiet Singapore shophouse side street at blue hour, looking ahead. Real urban Singapore, muted teal and charcoal shadows, warm amber storefront spill and soft bokeh, dry asphalt, contemporary documentary photography with natural texture. Horizontally spacious, designed to center-crop to a very wide 2.3:1 card; keep helmet, jacket, and box inside the central height. Left half substantially darker and quieter so an app can place its own overlaid title and button there. No typography, logos, app UI, numbers, readable signs, illustration, or watermarks. Wide landscape.
