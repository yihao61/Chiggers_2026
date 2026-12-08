package com.example.ridervoice

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.example.ridervoice.ai.AiInterpreter
import com.example.ridervoice.ai.Command
import com.example.ridervoice.ai.CommandParser
import com.example.ridervoice.ai.SentenceCandidate
import com.example.ridervoice.orders.Order
import com.example.ridervoice.orders.OrderDb
import com.example.ridervoice.orders.OrderStatus
import com.example.ridervoice.ui.RiderScreen
import com.example.ridervoice.voice.RiderLanguage
import com.example.ridervoice.voice.Voice
import com.example.ridervoice.voice.VoiceStatus
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

const val DECISION_MS = 60_000L
const val WAKE_MS = 8_000L
const val NEXT_ORDER_MS = 4_000L

class MainActivity : ComponentActivity() {
    private class ActiveOrder(val order: Order) {
        var deadline: Long? = null
        var awakeUntil = 0L
    }

    internal lateinit var db: OrderDb
    private lateinit var screen: RiderScreen
    private lateinit var voice: Voice
    private var language = RiderLanguage.ENGLISH
    private var voiceStatus = VoiceStatus(null, null, null)
    private val handler = Handler(Looper.getMainLooper())

    internal var interpreter = AiInterpreter()
    internal var elapsedRealtime: () -> Long = SystemClock::elapsedRealtime
    private var classification: Job? = null
    private var onShift = false
    private var requestingMicrophone = false
    private val microphoneRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (requestingMicrophone) {
            requestingMicrophone = false
            showVoiceStatus()
            startShift()
        }
    }
    private var active: ActiveOrder? = null

    private val nextOrder = Runnable { showNextOrder() }
    private val tick = object : Runnable {
        override fun run() {
            val deadline = active?.deadline ?: return
            val left = deadline - elapsedRealtime()
            if (left <= 0) {
                decide(OrderStatus.EXPIRED)
            } else {
                screen.showTimeLeft(left, DECISION_MS)
                handler.postDelayed(this, minOf(left, 250L))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val savedLanguage = getPreferences(MODE_PRIVATE).getString("voice_language", null)
        language = RiderLanguage.entries.firstOrNull { it.name == savedLanguage } ?: RiderLanguage.ENGLISH
        db = OrderDb(this)
        screen = RiderScreen(
            activity = this,
            initialLanguage = language,
            onLanguage = ::selectLanguage,
            onAccept = { decide(OrderStatus.ACCEPTED) },
            onReject = { decide(OrderStatus.REJECTED) },
            onShift = ::toggleShift,
            onReset = {
                stopShift("Demo reset. Tap Start shift.")
                db.reset()
                screen.showScore(db.totals())
            }
        )
        voice = Voice(this, language, ::onRecognitionFinal) {
            voiceStatus = it
            showVoiceStatus()
        }
        showIdle("Tap Start shift.")
        showVoiceStatus()
    }

    private fun showVoiceStatus() = screen.showVoice(voiceStatus, microphoneAllowed())

    private fun microphoneAllowed(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun toggleShift() {
        when {
            onShift -> stopShift("Shift ended.")
            requestingMicrophone -> return
            microphoneAllowed() -> startShift()
            else -> {
                requestingMicrophone = true
                microphoneRequest.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    internal fun startShift() {
        if (onShift) return
        onShift = true
        screen.showShift(true)
        showIdle("Waiting for orders…")
        scheduleNextOrder(2_000)
    }

    internal fun stopShift(message: String) {
        onShift = false
        requestingMicrophone = false
        active = null
        handler.removeCallbacksAndMessages(null)
        cancelClassification()
        voice.stopAll()
        screen.showShift(false)
        showIdle(message)
    }

    private fun scheduleNextOrder(delay: Long = NEXT_ORDER_MS) {
        handler.removeCallbacks(nextOrder)
        handler.postDelayed(nextOrder, delay)
    }

    private fun showNextOrder() {
        if (!onShift || active != null) return
        val order = db.nextPending()
        if (order == null) {
            stopShift("No more orders. Tap Reset demo.")
            return
        }
        val session = ActiveOrder(order)
        active = session
        screen.showOrder(order)
        announce(session)
    }

    private fun announce(session: ActiveOrder) {
        screen.showMessage("Announcing order…")
        voice.say(session.order.spoken(language)) {
            if (active === session) {
                if (session.deadline == null) {
                    session.deadline = elapsedRealtime() + DECISION_MS
                    handler.post(tick)
                }
                listen(session)
            }
        }
    }

    private fun decide(requested: OrderStatus) {
        val session = active ?: return
        val expired = session.deadline?.let { elapsedRealtime() >= it } == true
        val outcome = if (expired) OrderStatus.EXPIRED else requested
        active = null
        handler.removeCallbacks(tick)
        cancelClassification()
        if (!db.finish(session.order.id, outcome)) {
            voice.stopAll()
            showIdle("Order already closed.")
            scheduleNextOrder()
            return
        }
        val (message, spoken) = when (outcome) {
            OrderStatus.ACCEPTED -> "Order accepted." to language.accepted
            OrderStatus.REJECTED -> "Order skipped." to language.rejected
            OrderStatus.EXPIRED -> "Time is up. Order skipped." to language.expired
            OrderStatus.PENDING -> error("A decision must close the order")
        }
        showIdle(message)
        voice.say(spoken) {
            if (onShift && active == null) scheduleNextOrder()
        }
    }

    private fun showIdle(message: String) {
        screen.clearOrder()
        screen.showMessage(message)
        screen.showScore(db.totals())
    }

    private fun selectLanguage(selected: RiderLanguage) {
        if (language == selected) return
        language = selected
        getPreferences(MODE_PRIVATE).edit().putString("voice_language", selected.name).apply()
        cancelClassification()
        voice.selectLanguage(selected)

        val session = active
        if (session == null) {
            if (onShift) scheduleNextOrder()
        } else {
            session.awakeUntil = 0
            if (session.deadline == null) announce(session) else listen(session)
        }
    }

    private fun listen(session: ActiveOrder) {
        if (!isListeningTime(session)) return
        if (microphoneAllowed()) {
            screen.showListening("Say “${language.example}”")
            voice.listen()
        } else {
            screen.showMessage("Order ready", "Microphone off. Tap Accept or Reject.")
        }
    }

    private fun isListeningTime(session: ActiveOrder): Boolean =
        active === session && session.deadline?.let { elapsedRealtime() < it } == true

    internal fun onRecognitionFinal(options: List<String>) {
        val session = active ?: return
        if (!isListeningTime(session) || classification != null) return
        val awake = elapsedRealtime() < session.awakeUntil
        val decision = CommandParser.resolve(options, awake, language)
        val candidate = decision.sentence
        if (candidate == null) act(session, decision.command) else classify(session, candidate)
    }

    private fun classify(session: ActiveOrder, candidate: SentenceCandidate) {
        voice.stopListening()
        screen.showMessage("Thinking…", "You can still tap Accept or Reject.")
        val request = lifecycleScope.launch(start = CoroutineStart.LAZY) {
            val answer = interpreter.interpret(candidate)
            if (classification !== coroutineContext[Job]) return@launch
            classification = null
            if (isListeningTime(session)) act(session, answer)
        }
        classification = request
        request.start()
    }

    private fun cancelClassification() {
        val request = classification
        classification = null
        request?.cancel()
    }

    private fun act(session: ActiveOrder, command: Command) {
        if (!isListeningTime(session)) return
        when (command) {
            Command.ACCEPT -> decide(OrderStatus.ACCEPTED)
            Command.REJECT -> decide(OrderStatus.REJECTED)
            Command.REPEAT -> announce(session)
            Command.WAKE_ONLY -> {
                session.awakeUntil = elapsedRealtime() + WAKE_MS
                voice.beep()
                screen.showListening(language.listeningPrompt)
                if (microphoneAllowed()) voice.listen()
            }
            Command.UNCLEAR -> {
                screen.showMessage("Please try again", "Say “${language.example}”")
                voice.say(language.clarification) { listen(session) }
            }
            Command.NONE -> listen(session)
        }
    }

    override fun onResume() {
        super.onResume()
        showVoiceStatus()
    }

    override fun onStop() {
        if (onShift || requestingMicrophone) stopShift("Paused. Tap Start shift.")
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        cancelClassification()
        voice.release()
        db.close()
        super.onDestroy()
    }
}
