package com.example.ridervoice

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Spinner
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ridervoice.ai.AiInterpreter
import com.example.ridervoice.orders.OrderDb
import com.example.ridervoice.orders.OrderTotals
import com.example.ridervoice.voice.RiderLanguage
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
        assertEquals(8, db.totals().pending)

        heard(activity, "Rider, repeat")
        awaitText(activity, "52s to decide")
        heard(activity, "Rider, except")

        awaitText(activity, "Order accepted.")
        assertEquals(OrderTotals(1, 0, 0, 7, 720), db.totals())
    }

    @Test
    fun tappingWhileThinkingWinsAndALateReplyCannotAcceptTheNextOrder() = withOrder { activity, _, db ->
        val response = askClassifier(activity)
        tap(activity, "Reject")
        awaitText(activity, "Order skipped.")
        assertEquals(OrderTotals(0, 1, 0, 7, 0), db.totals())

        awaitOrderReady(activity)
        response.complete("ACCEPT")
        awaitMainThread()
        assertEquals(OrderTotals(0, 1, 0, 7, 0), db.totals())
        tap(activity, "Accept")
        assertEquals(OrderTotals(1, 1, 0, 6, 540), db.totals())
    }

    @Test
    fun timeoutWinsOverAReplyAndEndingTheShiftKeepsTheNextOrderPending() = withOrder { activity, clock, db ->
        val expiredResponse = askClassifier(activity)
        clock.addAndGet(DECISION_MS)
        awaitText(activity, "Time is up. Order skipped.")
        expiredResponse.complete("ACCEPT")
        awaitMainThread()
        assertEquals(OrderTotals(0, 0, 1, 7, 0), db.totals())

        awaitOrderReady(activity)
        val stoppedResponse = askClassifier(activity)
        activity.onActivity { it.stopShift("Shift ended.") }
        stoppedResponse.complete("ACCEPT")
        awaitMainThread()
        assertEquals(OrderTotals(0, 0, 1, 7, 0), db.totals())
    }

    @Test
    fun languageChangeKeepsTheDeadlineAndDiscardsThePreviousLanguageReply() = withOrder { activity, clock, db ->
        val response = askClassifier(activity)
        clock.addAndGet(9_000)
        activity.onActivity { languagePicker(it).setSelection(RiderLanguage.MANDARIN.ordinal) }
        awaitText(activity, RiderLanguage.MANDARIN.label)
        awaitText(activity, "51s to decide")
        response.complete("ACCEPT")
        awaitMainThread()
        assertEquals(OrderTotals(0, 0, 0, 8, 0), db.totals())

        heard(activity, "骑手，接单")
        awaitText(activity, "Order accepted.")
        assertEquals(OrderTotals(1, 0, 0, 7, 720), db.totals())
    }

    private fun askClassifier(activity: ActivityScenario<MainActivity>): CompletableDeferred<String> {
        val response = CompletableDeferred<String>()
        activity.onActivity {
            it.interpreter = AiInterpreter({ _, _ ->
                withContext(NonCancellable) { response.await() }
            }, timeoutMs = 90_000)
            it.onRecognitionFinal(listOf("Rider, I'd like to accept this order"))
        }
        awaitText(activity, "Thinking…")
        return response
    }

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

    private fun withOrder(run: (ActivityScenario<MainActivity>, AtomicLong, OrderDb) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "activity-test-${UUID.randomUUID()}.db"
        val clock = AtomicLong(10_000)
        var preferences: SharedPreferences? = null
        var originalLanguage: String? = null
        try {
            OrderDb(context, name).use { db ->
                ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                    scenario.onActivity { activity ->
                        preferences = activity.getPreferences(Context.MODE_PRIVATE)
                        originalLanguage = preferences?.getString("voice_language", null)
                        languagePicker(activity).setSelection(RiderLanguage.ENGLISH.ordinal)
                        activity.db.close()
                        activity.db = OrderDb(context, name)
                        activity.elapsedRealtime = clock::get
                        activity.startShift()
                    }
                    awaitOrderReady(scenario)
                    run(scenario, clock, db)
                }
            }
        } finally {
            preferences?.edit()?.putString("voice_language", originalLanguage)?.commit()
            context.deleteDatabase(name)
        }
    }

    private fun awaitText(activity: ActivityScenario<MainActivity>, text: String) =
        awaitView(activity, text) { it == text }

    private fun awaitOrderReady(activity: ActivityScenario<MainActivity>) =
        awaitView(activity, "a running countdown") { it.endsWith("s to decide") }

    private fun awaitView(activity: ActivityScenario<MainActivity>, expected: String, predicate: (String) -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 35_000
        while (SystemClock.elapsedRealtime() < deadline) {
            var found = false
            activity.onActivity { found = findText(it.findViewById(android.R.id.content), predicate) != null }
            if (found) return
            SystemClock.sleep(100)
        }
        fail("Expected rider screen state was unavailable: $expected")
    }

    private fun languagePicker(activity: MainActivity): Spinner =
        checkNotNull(findView(activity.findViewById(android.R.id.content)) { it is Spinner }) as Spinner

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
