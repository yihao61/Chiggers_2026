# Rider Voice

Rider Voice is an Android prototype for delivery riders. It reads offers aloud and lets riders respond and record delivery progress by voice. GrabFood, foodpanda, and Deliveroo are simulated using local sample orders.

## Features at a glance

| Feature | Behaviour |
| --- | --- |
| Multi-platform demo | Select GrabFood, foodpanda, and Deliveroo. Manage up to three active deliveries, one per platform. Offers appear one at a time. |
| Spoken alerts and timed decisions | Hear the platform, payout, distance, pickup and drop-off. Accept or reject by voice or tap within 60 seconds after the first announcement. Repeating preserves the timer. |
| Smart Routing and Maps | Compares every valid pickup and drop-off sequence for up to three orders. Shows the ordered stops in **Orders** and opens Maps for the next stop in bicycle or motorbike mode. |
| Delivery progress | Record pickups and confirm drop-offs by voice or tap. A live timer measures elapsed time after pickup. |
| Shift controls | Start, pause, resume, and end the demo shift. Pausing or ending cancels in-progress demo deliveries. Resume enables fresh offers. |
| Orders and Stats | Review active deliveries and recent decisions. Stats shows combined earnings, acceptance rate, delivery counts, timing records, and monthly delivery and payout totals. |
| Voice and appearance | English, Mandarin, Malay, and Tamil. Strict, Normal, and Relaxed voice matching. Normal, Light, Dark, and Follow Phone appearance. |
| Demo queue | 45 local sample orders. Use **Reload sample orders** when the queue is clear. |

## Smart Routing

The planner considers up to 90 pickup-before-drop-off sequences when three orders are awaiting pickup. It estimates travel, restaurant readiness, pickup service, and handoff service. A route qualifies if known cutoffs and delivery deadlines allow a three-minute buffer. It chooses the earliest finish, favouring more slack at the tightest stop if routes finish within 30 seconds of one another.

The app advises keeping the current plan when a new demo offer would put an accepted delivery at risk. For accepted orders with no qualifying route, it flags the affected platforms and shows the sequence with the smallest worst deadline shortfall. Missing delivery deadlines produce a provisional route and a visible warning.

The demo uses simulated travel legs and readiness times. With a local `ROUTES_API_KEY` and location permission, **Directions** refreshes the plan using Google Routes road estimates from the rider's current location. Completing stops updates the planned sequence. While the app is in the foreground, configured road estimates refresh when the rider has no pending offer or confirmation. Live platform intake and platform-side order actions remain pending.

## Ride flow

1. In **Settings**, choose **App language**, bicycle or motorbike directions, and the delivery apps for your sample offers. The language choice applies to the interface, spoken prompts, and voice recognition. Tap **Start shift** and grant microphone access to enable voice. The decision controls also work with microphone access off.
2. The app reads the offer and starts its 60-second decision timer. Say **“Rider, accept”**, **“Rider, reject”**, or **“Rider, repeat”**. A repeat keeps the original deadline.
3. On an accepted job, say **“Rider, directions”** to hear the current destination and open the maps app. Rider Voice listens in the foreground, and the delivery stays saved while maps is open. Return to Rider Voice for the next delivery action.
4. Say **“Rider, picked up”** to move to drop-off. Say **“Rider, delivered”** and then **“confirm delivery”** to finish. The confirmation is tied to that delivery. Completed fees appear under **Today**.
5. Use **Rider, status**, **Rider, pause offers**, **Rider, resume**, **Rider, help**, and **Rider, end shift** for shift controls. Pausing or ending a shift cancels unfinished demo deliveries.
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

For a clean run, end the shift and confirm **Settings → Debug data → Reset sample data**. This clears order history, the active delivery, and earnings on that install, then restores the 45 pending sample orders. It keeps app settings, including language.

## Build

Open the repository root in Android Studio and run the app configuration. For a debug APK from PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug
```

The app uses native Android Views. MainActivity owns decisions and the shift lifecycle. OrderDb stores offers and delivery progress in SQLite, Voice manages speech sessions, and CommandParser handles local commands. The current work and deferred checks are in the team plan. [PLAN.md](PLAN.md)

### Test voice controls on a physical Android phone

Use a physical Android phone for voice testing. An emulator can exercise the demo flow, but its Android speech service may lack support for the selected recognition language.

1. On the phone, tap **Build number** seven times in **Settings → About phone**, then enable **USB debugging** in **Developer options**. Menu names may vary by device.
2. Connect the unlocked phone to your computer with a USB data cable. Approve the USB debugging prompt for your computer.
3. In Android Studio, select the **app** run configuration, choose your phone in the device dropdown, and click **Run**. Android Studio installs and opens Rider Voice.
4. While stationary, choose a language in **Settings → App language**, start a demo shift, and grant microphone access. Wait for the offer announcement to finish. Try **“Rider, repeat”** in English, **“Rider, ulang”** in Malay, or **“骑手，再说一遍”** in Mandarin. Confirm that the app repeats the offer and preserves the decision timer.

If the phone does not appear in Android Studio, try another USB data cable or port. On Windows, you may need the manufacturer's USB driver. See [Run apps on a hardware device](https://developer.android.com/studio/run/device).

### Configure or replace the Gemini API key

1. Open [Google AI Studio API keys](https://aistudio.google.com/apikey), choose **Create API key**, and select the project you want to use. If the old key expires or is revoked, create a replacement.
2. Add or replace the following entry in `local.properties` at the repository root. If you already use `.env`, you can update that file instead. A nonblank value in `local.properties` takes precedence.

   ```properties
   GEMINI_API_KEY=your_key_here
   ```

3. Rebuild and run the app so Gradle picks up the new key. Confirm that startup shows **Gemini AI is ON**, then test a natural-language response to a demo offer. The startup message confirms that a key is configured. A successful request confirms that the key works.

Both configuration files are ignored by Git. Gradle embeds the key in the APK, so use this configuration for local testing and distribute demo APKs built without the key. The built-in voice commands remain available without Gemini.

## Shift home artwork

The hero photo was created with built-in ImageGen. [Rider hero asset](app/src/main/res/drawable-nodpi/rider_shift_hero.png)

> Use case: photorealistic-natural. Asset type: wide landscape hero photo for an Android delivery-rider shift home screen. Candid editorial photograph of one Singapore food courier on a small black electric delivery moped, from behind and a little to the side, wearing a neutral helmet and dark sea-green jacket, compact matte-black delivery box. Rider is on the right third of the frame, parked safely at a quiet Singapore shophouse side street at blue hour, looking ahead. Real urban Singapore, muted teal and charcoal shadows, warm amber storefront spill and soft bokeh, dry asphalt, contemporary documentary photography with natural texture. Horizontally spacious, designed to center-crop to a very wide 2.3:1 card; keep helmet, jacket, and box inside the central height. Left half substantially darker and quieter so an app can place its own overlaid title and button there. No typography, logos, app UI, numbers, readable signs, illustration, or watermarks. Wide landscape.
