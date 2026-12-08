package com.example.ridervoice

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import com.example.ridervoice.ai.AiInterpreter
import com.example.ridervoice.ai.Command
import com.example.ridervoice.ai.CommandParser
import com.example.ridervoice.ai.Language
import com.example.ridervoice.ai.Languages
import com.example.ridervoice.orders.Order
import com.example.ridervoice.orders.OrderDb
import com.example.ridervoice.ui.RiderScreen
import com.example.ridervoice.voice.Voice

// JOB: connects everything. Order arrives -> read aloud -> listen -> accept or reject -> next order.

/** How long the rider has to decide. 60_000 = 1 minute. */
const val DECISION_MS = 60_000L

/** After hearing "Rider" alone, how long we wait for the next word. */
const val WAKE_MS = 8_000L

/** Gap between one order finishing and the next one arriving. */
const val NEXT_ORDER_MS = 4_000L

class MainActivity : Activity() {

    private lateinit var db: OrderDb
    private lateinit var screen: RiderScreen
    private lateinit var voice: Voice
    private val handler = Handler(Looper.getMainLooper())

    private var onShift = false
    private var current: Order? = null
    private var deadline = 0L
    private var awakeUntil = 0L

    private var language: Language = Languages.default
    private val parser = CommandParser(language)

    /** Shorthand for the current language's spoken and on-screen phrasing. */
    private val p get() = language.phrases

    private val nextOrder = Runnable { showNextOrder() }
    private val tick = object : Runnable {
        override fun run() {
            val left = deadline - SystemClock.elapsedRealtime()
            if (left <= 0) {
                decide("EXPIRED", p.timedOut)
                return
            }
            val seconds = (left + 999) / 1000
            screen.showTimeLeft(p.secondsToDecide(seconds), left, DECISION_MS)
            handler.postDelayed(this, 250)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        db = OrderDb(this)
        screen = RiderScreen(
            this,
            onAccept = { accept() },
            onReject = { reject() },
            onShift = { toggleShift() },
            onReset = {
                db.reset()
                stopShift(p.demoReset)
            },
            onLanguage = { cycleLanguage() }
        )
        voice = Voice(this, onHeard = { understand(it) }, onInfo = { screen.showHeard(it) })
        applyLanguage(language)
        clearOrder(p.tapStart)
    }

    // ── Shift ──

    private fun toggleShift() {
        if (onShift) { stopShift(p.shiftEnded); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        startShift()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) startShift()
        else screen.showMessage(p.micNeeded)
    }

    private fun startShift() {
        onShift = true
        screen.showShift(true)
        clearOrder(p.waitingForOrders)
        handler.postDelayed(nextOrder, 2_000)
    }

    private fun stopShift(message: String) {
        onShift = false
        handler.removeCallbacksAndMessages(null)
        voice.stopAll()
        screen.showShift(false)
        clearOrder(message)
    }

    // ── Language ──

    private fun cycleLanguage() = applyLanguage(Languages.next(language))

    private fun applyLanguage(lang: Language) {
        language = lang
        parser.setLanguage(lang)
        voice.setLanguage(lang)
        screen.showLanguage(lang.label)
        // Redraw whatever is on screen so the subtitle switches language immediately.
        showScoreboard()
        current?.let { screen.showOrder(it.fee, it.details(language)) }
    }

    // ── Orders ──

    private fun showNextOrder() {
        if (!onShift) return
        val order = db.nextPending()
        if (order == null) { stopShift(p.noMoreOrders); return }
        current = order
        awakeUntil = 0
        screen.showOrder(order.fee, order.details(language))
        screen.showMessage(p.newOrder)
        // The full minute starts only after the order has been read out.
        voice.say(order.spoken(language)) {
            deadline = SystemClock.elapsedRealtime() + DECISION_MS
            handler.post(tick)
            listen()
        }
    }

    private fun decide(newStatus: String, message: String) {
        val order = current ?: return
        handler.removeCallbacks(tick)
        db.setStatus(order.id, newStatus)
        clearOrder(message)
        voice.say(message) { if (onShift) handler.postDelayed(nextOrder, NEXT_ORDER_MS) }
    }

    private fun accept() = decide("ACCEPTED", p.accepted)
    private fun reject() = decide("REJECTED", p.skipped)

    private fun clearOrder(message: String) {
        current = null
        screen.clearOrder()
        screen.showMessage(message)
        showScoreboard()
    }

    private fun showScoreboard() {
        screen.showScore(
            p.scoreboard(
                db.count("ACCEPTED"), db.count("REJECTED"), db.count("EXPIRED"), db.count("PENDING")
            )
        )
    }

    // ── Understanding what was said ──

    private fun listen() {
        screen.showMessage(p.sayCommand)
        voice.listen()
    }

    private fun understand(options: List<String>) {
        val order = current ?: return
        val awake = SystemClock.elapsedRealtime() < awakeUntil
        val commands = options.map { parser.parse(it, awake) }
        // Use the best guess. If it made no sense, see whether another guess did.
        val command = commands.firstOrNull { it != Command.NONE && it != Command.UNCLEAR }
            ?.takeUnless { Command.ACCEPT in commands && Command.REJECT in commands }
            ?: if (commands.all { it == Command.NONE }) Command.NONE else Command.UNCLEAR

        if (command != Command.UNCLEAR) { act(command); return }

        // The quick rules couldn't work it out, so ask the AI.
        voice.stopListening()
        screen.showMessage(p.thinking)
        AiInterpreter.interpret(options.first(), order, language) { answer ->
            // Ignore the answer if the rider already decided or the time ran out.
            if (current === order) act(answer)
        }
    }

    private fun act(command: Command) {
        when (command) {
            Command.ACCEPT -> accept()
            Command.REJECT -> reject()
            Command.REPEAT -> current?.let { voice.say(it.spoken(language)) { listen() } }
            Command.WAKE_ONLY -> {
                awakeUntil = SystemClock.elapsedRealtime() + WAKE_MS
                voice.beep()
                screen.showMessage(p.yesWhich)
                voice.listen()
            }
            Command.UNCLEAR -> voice.say(p.askAgain) {
                awakeUntil = SystemClock.elapsedRealtime() + WAKE_MS
                listen()
            }
            Command.NONE -> voice.listen()
        }
    }

    // ── Leaving the app ──

    override fun onStop() {
        super.onStop()
        if (onShift) stopShift(p.paused)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        voice.release()
        db.close()
        super.onDestroy()
    }
}
