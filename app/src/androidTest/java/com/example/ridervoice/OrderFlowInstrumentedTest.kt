package com.example.ridervoice

import android.content.Context
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ridervoice.ai.AiInterpreter
import com.example.ridervoice.orders.DeliveryStage
import com.example.ridervoice.orders.OrderDb
import com.example.ridervoice.orders.OrderTotals
import com.example.ridervoice.voice.RiderLanguage
import com.example.ridervoice.voice.withRiderLanguage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

@RunWith(AndroidJUnit4::class)
class OrderFlowInstrumentedTest {
    private companion object {
        // Number of demo orders seeded into a fresh database (see OrderDb.seed).
        const val SEED_ORDERS = 40
    }

    @Test
    fun onlyAWakeGatedUnambiguousCommandClosesTheOrder() = withOrder { activity, clock, db ->
        heard(activity, "accept")
        heard(activity, "Rider")
        heard(activity, "we should take a break")
        clock.addAndGet(WAKE_MS + 1)
        heard(activity, "accept")
        heard(activity, "Rider, take your time")
        heard(activity, "Rider, I think I’ll accept. Actually, don’t accept.")
        heard(activity, "Rider, accept", "Rider, reject")
        assertEquals(SEED_ORDERS, db.totals().pending)

        heard(activity, "Rider, repeat")
        awaitDescription(activity, "Time left 52 sec")
        heard(activity, "Rider, except")

        awaitText(activity, "Order accepted.")
        // Offers arrive in random order, so assert on counts and the completed delivery's own fee,
        // not a fixed order. One order is now accepted and in delivery; the rest stay pending.
        val accepted = db.activeDeliveries().single()
        val totals = db.totals()
        assertEquals(1, totals.accepted)
        assertEquals(SEED_ORDERS - 1, totals.pending)
        assertEquals(accepted.order.feeCents.toLong(), totals.earnedCents)
    }

    @Test
    fun tappingWhileThinkingWinsAndALateReplyCannotAcceptTheNextOrder() = withOrder { activity, _, db ->
        val response = askClassifier(activity)
        tap(activity, "Reject")
        awaitText(activity, "Order rejected.")
        assertEquals(OrderTotals(0, 1, 0, SEED_ORDERS - 1, 0), db.totals())

        awaitOrderReady(activity)
        response.complete("ACCEPT")
        awaitMainThread()
        // The late AI reply must not accept the next order.
        assertEquals(OrderTotals(0, 1, 0, SEED_ORDERS - 1, 0), db.totals())
        tap(activity, "Accept")
        // One accepted now; its fee (whichever order it was) is the only earnings.
        val accepted = db.activeDeliveries().single()
        val totals = db.totals()
        assertEquals(1, totals.accepted)
        assertEquals(1, totals.rejected)
        assertEquals(SEED_ORDERS - 2, totals.pending)
        assertEquals(accepted.order.feeCents.toLong(), totals.earnedCents)
    }

    @Test
    fun timeoutWinsOverAReplyAndEndingTheShiftKeepsTheNextOrderPending() = withOrder { activity, clock, db ->
        val expiredResponse = askClassifier(activity)
        clock.addAndGet(DECISION_MS)
        awaitText(activity, "Offer timed out.")
        expiredResponse.complete("ACCEPT")
        awaitMainThread()
        assertEquals(OrderTotals(0, 0, 1, SEED_ORDERS - 1, 0), db.totals())

        awaitOrderReady(activity)
        val stoppedResponse = askClassifier(activity)
        activity.onActivity { it.stopShift("Shift ended.") }
        stoppedResponse.complete("ACCEPT")
        awaitMainThread()
        assertEquals(OrderTotals(0, 0, 1, SEED_ORDERS - 1, 0), db.totals())
    }

    @Test
    fun languageChangeKeepsTheDeadlineAndDiscardsThePreviousLanguageReply() = withOrder { activity, clock, db ->
        val response = askClassifier(activity)
        clock.addAndGet(9_000)
        activity.onActivity { it.selectLanguage(RiderLanguage.MANDARIN) }
        awaitDescription(activity, withRiderLanguage(RiderLanguage.MANDARIN).getString(R.string.timer_time_left, 51L))
        response.complete("ACCEPT")
        awaitMainThread()
        // The reply from the previous language is discarded; nothing is accepted yet.
        assertEquals(OrderTotals(0, 0, 0, SEED_ORDERS, 0), db.totals())

        heard(activity, "骑手，接单")
        awaitText(activity, withRiderLanguage(RiderLanguage.MANDARIN).getString(R.string.order_accepted))
        val accepted = db.activeDeliveries().single()
        val totals = db.totals()
        assertEquals(1, totals.accepted)
        assertEquals(SEED_ORDERS - 1, totals.pending)
        assertEquals(accepted.order.feeCents.toLong(), totals.earnedCents)
    }

    @Test
    fun localSentenceAcceptsAndOnlyTheCompletedDeliveryEarnsTheFee() = withOrder { activity, _, db ->
        heard(activity, "Rider, I'd like to accept this order")
        awaitText(activity, "Order accepted.")
        val accepted = db.activeDeliveries().single()
        assertEquals(DeliveryStage.PICKUP, accepted.stage)
        assertEquals(0L, db.summary().earnedToday)

        // Active deliveries and their action buttons now live on the Orders tab.
        tapDescription(activity, "Orders")
        tap(activity, "Picked up")
        assertEquals(DeliveryStage.DROPOFF, db.activeDeliveries().single().stage)
        tap(activity, "Delivered")
        tap(activity, "Confirm")
        assertEquals(emptyList<Any>(), db.activeDeliveries())
        assertEquals(accepted.order.feeCents.toLong(), db.summary().earnedToday)
        assertEquals(1, db.summary().deliveredToday)
    }

    @Test
    fun aPlatformNamedVoiceCommandAdvancesThatPlatformsDelivery() = withOrder { activity, _, db ->
        heard(activity, "Rider, accept")
        awaitText(activity, "Order accepted.")
        val delivery = db.activeDeliveries().single()
        assertEquals(DeliveryStage.PICKUP, delivery.stage)

        // Say the delivery's own platform: "Rider, <platform> picked up".
        heard(activity, "Rider, ${delivery.order.platform} picked up")
        awaitText(activity, "Pickup recorded.")
        assertEquals(DeliveryStage.DROPOFF, db.activeDeliveries().single().stage)
    }

    @Test
    fun settingsKeepOneAppAndPersistItsBrandWithTheOffer() = withOrder(
        beforeShift = { activity ->
            tapDescription(activity, "Settings")
            tapDescription(activity, "Grab")
            tapDescription(activity, "Foodpanda")
            tapDescription(activity, "Strict")
            activity.onActivity {
                val root = it.findViewById<View>(android.R.id.content)
                assertTrue(findDescription(root, "Deliveroo")?.isEnabled == false)
                assertTrue(findDescription(root, "Strict")?.isSelected == true)
            }
            activity.recreate()
            tapDescription(activity, "Settings")
            activity.onActivity {
                val root = it.findViewById<View>(android.R.id.content)
                assertTrue(findDescription(root, "Deliveroo")?.isEnabled == false)
                assertTrue(findDescription(root, "Strict")?.isSelected == true)
            }
        }
    ) { activity, _, db ->
        awaitText(activity, "Deliveroo")
        heard(activity, "Rider, except")
        assertEquals(SEED_ORDERS, db.totals().pending)
        tap(activity, "Accept")
        assertEquals("Deliveroo", db.activeDeliveries().single().order.platform)
        assertEquals("Deliveroo", db.orderHistory().single().order.platform)
    }

    private fun askClassifier(activity: ActivityScenario<MainActivity>): CompletableDeferred<String> {
        val response = CompletableDeferred<String>()
        activity.onActivity {
            it.interpreter = AiInterpreter({ _, _ ->
                withContext(NonCancellable) { response.await() }
            }, timeoutMs = 90_000)
            it.onRecognitionFinal(listOf("Rider, I'd like to accept this order"))
        }
        awaitText(activity, "Checking your command…")
        return response
    }

    private fun withRiderLanguage(language: RiderLanguage): Context =
        InstrumentationRegistry.getInstrumentation().targetContext.withRiderLanguage(language)

    private fun heard(activity: ActivityScenario<MainActivity>, vararg options: String) {
        activity.onActivity { it.onRecognitionFinal(options.toList()) }
    }

    private fun tap(activity: ActivityScenario<MainActivity>, text: String) {
        activity.onActivity {
            val button = checkNotNull(findText(it.findViewById(android.R.id.content)) { label -> label == text })
            assertTrue("$text should be enabled", button.isEnabled)
            assertTrue("$text should have a click handler", button.performClick())
        }
    }

    private fun tapDescription(activity: ActivityScenario<MainActivity>, label: String) {
        activity.onActivity {
            val option = checkNotNull(findDescription(it.findViewById(android.R.id.content), label))
            assertTrue("$label should have a click handler", option.performClick())
        }
    }

    private fun withOrder(
        beforeShift: (ActivityScenario<MainActivity>) -> Unit = {},
        run: (ActivityScenario<MainActivity>, AtomicLong, OrderDb) -> Unit
    ) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "activity-test-${UUID.randomUUID()}.db"
        val clock = AtomicLong(10_000)
        val preferences = context.getSharedPreferences(MainActivity::class.java.simpleName, Context.MODE_PRIVATE)
        val keys = listOf("voice_language", "strictness", "apps")
        val original = keys.associateWith { preferences.getString(it, null) }
        preferences.edit()
            .putString("voice_language", RiderLanguage.ENGLISH.name)
            .remove("strictness").remove("apps").commit()
        try {
            OrderDb(context, name).use { db ->
                ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                    beforeShift(scenario)
                    scenario.onActivity { activity ->
                        activity.db.close()
                        activity.db = OrderDb(context, name)
                        activity.elapsedRealtime = clock::get
                        activity.assistant = null
                        activity.startShift()
                    }
                    awaitOrderReady(scenario)
                    run(scenario, clock, db)
                }
            }
        } finally {
            preferences.edit().apply { original.forEach { (key, value) -> putString(key, value) } }.commit()
            context.deleteDatabase(name)
        }
    }

    private fun awaitText(activity: ActivityScenario<MainActivity>, text: String) =
        awaitView(activity, text) { root -> findText(root) { it == text } != null }

    private fun awaitDescription(activity: ActivityScenario<MainActivity>, text: String) =
        awaitView(activity, text) { root -> findDescription(root, text) != null }

    private fun awaitOrderReady(activity: ActivityScenario<MainActivity>) =
        awaitDescription(activity, "Time left 60 sec")

    private fun awaitView(activity: ActivityScenario<MainActivity>, expected: String, predicate: (View) -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 35_000
        while (SystemClock.elapsedRealtime() < deadline) {
            var found = false
            activity.onActivity { found = predicate(it.findViewById(android.R.id.content)) }
            if (found) return
            SystemClock.sleep(100)
        }
        fail("Expected rider screen state was unavailable: $expected")
    }

    private fun findDescription(root: View, label: String): View? =
        findView(root) { it.isShown && it.contentDescription == label }

    private fun findText(view: View, predicate: (String) -> Boolean): View? =
        findView(view) { it.isShown && it is TextView && predicate(it.text.toString()) }

    private fun findView(view: View, predicate: (View) -> Boolean): View? {
        if (predicate(view)) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                val match = findView(view.getChildAt(index), predicate)
                if (match != null) return match
            }
        }
        return null
    }

    private fun awaitMainThread() {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }
}