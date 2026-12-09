package com.example.ridervoice

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.annotation.StringRes
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.location.Location
import android.location.LocationManager
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlin.coroutines.resume
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.example.ridervoice.ai.AiInterpreter
import com.example.ridervoice.ai.Command
import com.example.ridervoice.ai.CommandParser
import com.example.ridervoice.ai.GeminiModel
import com.example.ridervoice.ai.RideSituation
import com.example.ridervoice.ai.SentenceCandidate
import com.example.ridervoice.ai.SpeechAssistant
import com.example.ridervoice.ai.Strictness
import com.example.ridervoice.orders.Delivery
import com.example.ridervoice.orders.DeliveryApp
import com.example.ridervoice.orders.DeliveryStage
import com.example.ridervoice.orders.Order
import com.example.ridervoice.orders.OrderDb
import com.example.ridervoice.orders.OrderStatus
import com.example.ridervoice.orders.TravelMode
import com.example.ridervoice.ui.RiderScreen
import com.example.ridervoice.ui.RiderViewState
import com.example.ridervoice.voice.RiderLanguage
import com.example.ridervoice.voice.Voice
import com.example.ridervoice.voice.VoiceStatus
import com.example.ridervoice.voice.destinationSpeech
import com.example.ridervoice.voice.deliverySummarySpeech
import com.example.ridervoice.voice.shiftSpeech
import com.example.ridervoice.voice.withRiderLanguage
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.example.ridervoice.orders.RoadEtas
import com.example.ridervoice.orders.SmartRouting
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

const val DECISION_MS = 60_000L
const val WAKE_MS = 8_000L
const val CONFIRM_MS = 15_000L
const val NEXT_ORDER_MS = 4_000L

class MainActivity : ComponentActivity() {
    private class Offer(val order: Order, var deadline: Long? = null)

    internal lateinit var db: OrderDb
    internal var interpreter = AiInterpreter()

    /** Understands natural sentences. It's null when there is no Gemini key, and set commands still work. */
    internal var assistant: SpeechAssistant? =
        BuildConfig.GEMINI_API_KEY.takeIf { it.isNotBlank() }?.let { SpeechAssistant(GeminiModel(it)) }
    internal var elapsedRealtime: () -> Long = SystemClock::elapsedRealtime

    private lateinit var screen: RiderScreen
    private lateinit var voice: Voice
    private val handler = Handler(Looper.getMainLooper())
    private var language = RiderLanguage.ENGLISH
    private lateinit var localized: Context
    private val debuggable get() = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    private val preferences by lazy { getPreferences(MODE_PRIVATE) }
    private var travelMode = TravelMode.BICYCLE
    private var strictness = Strictness.NORMAL
    private var deliveryApps = DeliveryApp.entries.toSet()
    private var voiceStatus = VoiceStatus(null, null, null)
    private var foreground = false
    private var onShift = false
    private var endedPlatforms = emptySet<String>()
    private var requestingMicrophone = false
    private var offer: Offer? = null
    private var deliveries: List<Delivery> = emptyList()
    private var confirmationFor: Long? = null
    private var awakeUntil = 0L
    private var classification: Job? = null
    private var message: String? = null
    private val speech get() = language.shiftSpeech

    private var routeRequest: Job? = null
    private var pendingDirections: Delivery? = null
    private val locationRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val current = pendingDirections
        pendingDirections = null
        if (current != null && current in deliveries) directions(current, requestPermission = false)
    }

    private val microphoneRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (requestingMicrophone) {
            requestingMicrophone = false
            showVoiceStatus()
            startShift()
        }
    }
    private val nextOffer = Runnable { showNextOffer() }
    private val wakeEnded = Runnable { showVoiceStatus() }
    private val tick = object : Runnable {
        override fun run() {
            val deadline = offer?.deadline ?: return
            if (!foreground) return
            val left = deadline - elapsedRealtime()
            if (left <= 0) decide(OrderStatus.EXPIRED)
            else {
                screen.showTimeLeft(left, DECISION_MS)
                handler.postDelayed(this, minOf(left, 250L))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val savedLanguage = preferences.getString("voice_language", null)
        language = RiderLanguage.entries.firstOrNull { it.name == savedLanguage }
            ?: when (preferences.getString("language", null)) {
                "ZH" -> RiderLanguage.MANDARIN
                "MS" -> RiderLanguage.MALAY
                "TA" -> RiderLanguage.TAMIL
                else -> RiderLanguage.ENGLISH
            }
        localized = withRiderLanguage(language)
        val savedTravelMode = preferences.getString("travel_mode", null)
        travelMode = TravelMode.entries.firstOrNull { it.name == savedTravelMode } ?: TravelMode.BICYCLE
        val savedStrictness = preferences.getString("strictness", null)
        strictness = Strictness.entries.firstOrNull { it.name == savedStrictness } ?: Strictness.NORMAL
        val savedApps = preferences.getString("apps", null)?.split(',').orEmpty()
        deliveryApps = DeliveryApp.entries.filter { it.name in savedApps }.toSet().ifEmpty { deliveryApps }
        db = OrderDb(this)
        deliveries = db.activeDeliveries()
        onShift = savedInstanceState?.getBoolean("shift") == true
        endedPlatforms = savedInstanceState?.getStringArrayList("ended_platforms")?.toSet().orEmpty()
        requestingMicrophone = savedInstanceState?.getBoolean("requesting_microphone") == true
        if (onShift) {
            val id = savedInstanceState?.getLong("offer_id") ?: 0
            val deadline = savedInstanceState?.getLong("offer_deadline")?.takeIf { it > 0 }
            val platform = savedInstanceState?.getString("offer_platform")
            offer = db.pendingOrder(id)?.let { Offer(it.copy(platform = platform ?: appFor(it).label), deadline) }
        }
        screen = RiderScreen(
            activity = this,
            onShift = ::toggleShift,
            onEndPlatform = { endPlatform(it.label) },
            earnings = db::earningsByDay,
            onAccept = { decide(OrderStatus.ACCEPTED) },
            onReject = { decide(OrderStatus.REJECTED) },
            onDirections = { directions(it) },
            onAdvance = ::advanceFromTap,
            onConfirm = ::confirmDropoff,
            onCancel = ::cancelDropoff,
            onLanguage = ::selectLanguage,
            onTravelMode = ::selectTravelMode,
            onStrictness = ::selectStrictness,
            onDeliveryApp = ::toggleDeliveryApp,
            onRefill = ::refillQueue,
            onResetSampleData = if (debuggable) ::confirmResetSampleData else null,
            stats = { db.stats() }
        )
        voice = Voice(this, language, ::onRecognitionFinal) {
            voiceStatus = it
            showVoiceStatus()
        }
        render()
        showVoiceStatus()
        // Test builds only: shows at launch whether the Gemini key made it into the app.
        if (debuggable) {
            val ai = if (assistant != null) "Gemini AI is ON" else "Gemini AI is OFF: no key in local.properties"
            Toast.makeText(this, ai, Toast.LENGTH_LONG).show()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("shift", onShift)
        outState.putStringArrayList("ended_platforms", ArrayList(endedPlatforms))
        outState.putBoolean("requesting_microphone", requestingMicrophone)
        outState.putLong("offer_id", offer?.order?.id ?: 0)
        outState.putString("offer_platform", offer?.order?.platform)
        outState.putLong("offer_deadline", offer?.deadline ?: 0)
    }

    private fun render() {
        screen.render(RiderViewState(
            onShift, language, travelMode, db.summary(), offer?.order,
            deliveries, confirmationFor, message,
            strictness, deliveryApps, endedPlatforms
        ))
        if (offer?.deadline != null) {
            screen.showTimeLeft((checkNotNull(offer?.deadline) - elapsedRealtime()).coerceAtLeast(0), DECISION_MS)
        }
    }

    private fun showVoiceStatus() =
        screen.showVoice(voiceStatus, microphoneAllowed(), awake = elapsedRealtime() < awakeUntil)

    /** Lets the rider answer without saying "Rider" again for a short time, like Siri after it wakes up. */
    private fun stayAwake(durationMs: Long) {
        awakeUntil = elapsedRealtime() + durationMs
        showVoiceStatus()
        handler.removeCallbacks(wakeEnded)
        handler.postDelayed(wakeEnded, durationMs + 50)
    }

    private fun microphoneAllowed(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun toggleShift() {
        when {
            onShift -> stopShift(string(R.string.shift_ended), speak = true)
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
        endedPlatforms = emptySet()
        deliveries = db.activeDeliveries()
        if (deliveries.isEmpty()) db.refillQueue()
        clearInteraction()
        message = null
        render()
        if (foreground) {
            keepScreenAwake()
            // Resume announces a single saved delivery; with several, just start the shift.
            val resume = deliveries.singleOrNull()?.let(::spokenDestination)
            say(resume ?: speech.started) { readyForWork(500) }
        }
    }

    internal fun stopShift(message: String) = stopShift(message, speak = false)

    private fun stopShift(message: String, speak: Boolean) {
        onShift = false
        db.closeShiftOrders(offer?.order, platform = null)
        deliveries = db.activeDeliveries()
        endedPlatforms = emptySet()
        requestingMicrophone = false
        offer = null
        handler.removeCallbacksAndMessages(null)
        clearInteraction()
        voice.stopAll()
        this.message = message
        keepScreenAwake()
        render()
        if (speak && foreground) voice.say(speech.ended) {}
    }

    private fun clearInteraction() {
        awakeUntil = 0
        confirmationFor = null
        cancelClassification()
    }

    private fun readyForWork(delay: Long = NEXT_ORDER_MS) {
        if (!foreground || !onShift) return
        listen()
        // Offers keep coming while at least one platform is free to take a new delivery.
        if (offer == null && confirmationFor == null && hasFreePlatform()) {
            handler.removeCallbacks(nextOffer)
            handler.postDelayed(nextOffer, delay)
        }
    }

    /** True when at least one selected platform has no active delivery. */
    private fun hasFreePlatform(): Boolean {
        val busy = deliveries.map { it.order.platform }.toSet()
        return deliveries.size < 2 && deliveryApps.any { it.label !in busy && it.label !in endedPlatforms }
    }

    private fun showNextOffer() {
        if (!foreground || !onShift || offer != null || confirmationFor != null) return
        val busy = deliveries.map { it.order.platform }.toSet()
        if (!hasFreePlatform()) return
        val available = deliveryApps.filter { it.label !in busy && it.label !in endedPlatforms }
        val order = db.somePending(1).firstOrNull() ?: return
        clearInteraction()
        val current = Offer(order.copy(platform = available.random().label))
        offer = current
        announce(current)
    }

    private fun announce(current: Offer) {
        if (!foreground || offer !== current) return
        message = if (current.deadline == null) string(R.string.reading_offer) else string(R.string.repeating_offer)
        render()
        say(current.order.spoken(language)) {
            if (offer === current) {
                if (current.deadline == null) {
                    current.deadline = elapsedRealtime() + DECISION_MS
                    handler.removeCallbacks(tick)
                    handler.post(tick)
                }
                message = null
                render()
                listen()
            }
        }
    }

    private fun decide(requested: OrderStatus) {
        val current = offer ?: return
        val expired = current.deadline?.let { elapsedRealtime() >= it } == true
        val outcome = if (expired) OrderStatus.EXPIRED else requested
        val decided = if (outcome == OrderStatus.ACCEPTED) {
            db.acceptForDelivery(current.order.id, current.order.platform,
                deliverByMillis = System.currentTimeMillis() + 35 * 60_000L)
        } else db.finish(current.order.id, outcome, current.order.platform)

        val acceptedPlatform = current.order.platform
        offer = null
        handler.removeCallbacks(tick)
        clearInteraction()
        deliveries = db.activeDeliveries()
        if (!decided) {
            message = string(R.string.order_unavailable)
            render()
            readyForWork()
            return
        }
        val prompt = when (outcome) {
            OrderStatus.ACCEPTED -> {
                message = string(R.string.order_accepted)
                val accepted = deliveries.firstOrNull { it.order.platform == acceptedPlatform }
                language.accepted + (accepted?.let { " " + spokenDestination(it) } ?: "")
            }
            OrderStatus.REJECTED -> {
                message = string(R.string.order_rejected)
                language.rejected
            }
            OrderStatus.EXPIRED -> {
                message = string(R.string.offer_timed_out)
                language.expired
            }
            OrderStatus.PENDING, OrderStatus.CANCELLED -> error("A decision must close the offer")
        }
        render()
        say(prompt) { readyForWork() }
    }

    private fun spokenDestination(current: Delivery): String =
        language.destinationSpeech(current.stage == DeliveryStage.PICKUP, current.destination)

    /** The delivery currently waiting on dropoff confirmation, if any. */
    private fun confirming(): Delivery? =
        confirmationFor?.let { id -> deliveries.firstOrNull { it.order.id == id } }

    /**
     * Resolves which delivery a voice command refers to. A named platform targets that platform's
     * delivery; without a platform it only resolves when there is exactly one delivery (at the
     * wanted stage), so the app never guesses between several. Returns null and speaks a hint
     * when it can't tell which one.
     */
    private fun resolveDelivery(platform: String?, stage: DeliveryStage?): Delivery? {
        val candidates = deliveries.filter { stage == null || it.stage == stage }
        if (platform != null) {
            val match = deliveries.firstOrNull { it.order.platform == platform }
            if (match != null && (stage == null || match.stage == stage)) return match
            // The named platform has no matching delivery. If there's still exactly one delivery
            // at the wanted stage, the intent is unambiguous, so act on it rather than refuse
            // (the brand word is easily misheard). Otherwise say the platform has no delivery.
            if (candidates.size == 1) return candidates.single()
            say(speech.noPlatformDelivery)
            return null
        }
        return when {
            candidates.size == 1 -> candidates.single()
            candidates.isEmpty() -> { say(speech.unavailable); null }
            else -> { say(speech.whichPlatform); null }
        }
    }

    private fun advanceFromTap(target: Delivery) {
        if (offer?.let { it.deadline == null } == true) return
        if (target.stage == DeliveryStage.PICKUP) pickUp(target) else requestDropoffConfirmation(target)
    }

    private fun pickUp(target: Delivery) {
        if (target.stage != DeliveryStage.PICKUP) {
            say(speech.unavailable)
            return
        }
        updateDelivery(target, string(R.string.pickup_recorded), speech.pickedUp + " " + language.destinationSpeech(false, target.order.dropoff))
    }

    private fun updateDelivery(current: Delivery, written: String, spoken: String) {
        val changed = db.advance(current)
        deliveries = db.activeDeliveries()
        clearInteraction()
        message = if (changed) written else string(R.string.delivery_changed)
        render()
        say(if (changed) spoken else speech.unavailable) { readyForWork() }
    }

    private fun requestDropoffConfirmation(target: Delivery) {
        if (target.stage != DeliveryStage.DROPOFF) {
            say(speech.unavailable)
            return
        }
        confirmationFor = target.order.id
        awakeUntil = 0
        message = null
        render()
        say(speech.confirmDropoff) {
            if (confirmationFor == target.order.id) stayAwake(CONFIRM_MS)
            listen()
        }
    }

    private fun confirmDropoff(target: Delivery) {
        if (confirmationFor != target.order.id || target.stage != DeliveryStage.DROPOFF) {
            say(speech.unavailable)
            return
        }
        updateDelivery(target, string(R.string.delivery_completed), speech.delivered)
    }

    private fun cancelDropoff() {
        if (confirmationFor == null) {
            listen()
            return
        }
        confirmationFor = null
        awakeUntil = 0
        render()
        say(speech.cancelled) { readyForWork() }
    }

    private fun directions(current: Delivery, requestPermission: Boolean = true) {
        if (offer?.let { it.deadline == null } == true || current !in deliveries) return
        if (confirmationFor != null) {
            say(speech.unavailable)
            return
        }
        routeRequest?.cancel()
        val active = deliveries.toList()
        val mode = travelMode
        val key = BuildConfig.ROUTES_API_KEY
        if (active.size > 1 && key.isNotBlank() && !locationAllowed() && requestPermission) {
            pendingDirections = current
            locationRequest.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            return
        }
        routeRequest = lifecycleScope.launch {
            val plan = if (active.size > 1 && key.isNotBlank() && locationAllowed()) {
                riderLocation()?.let { location ->
                    withContext(Dispatchers.IO) {
                        val stops = SmartRouting.stops(active)
                        val legs = try {
                            RoadEtas.fetch(key, location, stops, mode)
                        } catch (_: java.io.IOException) {
                            null
                        } catch (_: org.json.JSONException) {
                            null
                        }
                        legs?.let { SmartRouting.plan(stops, System.currentTimeMillis()) { from, to -> it[from to to] } }
                    }
                }
            } else null
            if (!foreground || !onShift || deliveries != active || travelMode != mode ||
                confirmationFor != null || offer?.let { it.deadline == null } == true) return@launch
            val stops = plan?.stops?.map { it.delivery } ?: listOf(current)
            val warning = when {
                plan == null && active.size > 1 -> string(R.string.route_estimates_unavailable)
                plan?.minimumSlack?.let { it < 0 } == true -> string(R.string.route_deadline_risk)
                plan != null && !plan.deadlinesKnown -> string(R.string.route_deadlines_unknown)
                else -> null
            }
            message = warning
            render()
            say(listOfNotNull(warning, spokenDestination(stops.first())).joinToString(" ")) {
                if (deliveries == active && travelMode == mode && confirmationFor == null &&
                    offer?.let { it.deadline == null } != true) openDirections(stops, mode)
            }
        }
    }

    private fun locationAllowed(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private suspend fun riderLocation(): Location? = withTimeoutOrNull(5_000L) {
        suspendCancellableCoroutine { continuation ->
            val manager = getSystemService(LocationManager::class.java)
            val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
                .firstOrNull { manager.isProviderEnabled(it) }
            if (provider == null) {
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }
            val cancellation = CancellationSignal()
            continuation.invokeOnCancellation { cancellation.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(manager, provider, cancellation, { handler.post(it) }) {
                    if (continuation.isActive) continuation.resume(it)
                }
            } catch (_: SecurityException) {
                if (continuation.isActive) continuation.resume(null)
            } catch (_: IllegalArgumentException) {
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }

    private fun openDirections(stops: List<Delivery>, mode: TravelMode) {
        val addresses = stops.map { it.destination + ", Singapore" }
        val route = Uri.parse("https://www.google.com/maps/dir/").buildUpon()
            .appendQueryParameter("api", "1")
            .appendQueryParameter("destination", addresses.last())
            .appendQueryParameter("travelmode", mode.mapsValue)
            .appendQueryParameter("dir_action", "navigate")
        if (addresses.size > 1) route.appendQueryParameter("waypoints", addresses.dropLast(1).joinToString("|"))
        val maps = Intent(Intent.ACTION_VIEW, route.build()).setPackage("com.google.android.apps.maps")
        val otherMaps = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(addresses.first())))
        if (!openMap(maps) && !openMap(otherMaps)) {
            message = string(R.string.maps_not_found)
            render()
            say(speech.mapsUnavailable)
        }
    }

    private fun openMap(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    private fun selectTravelMode(selected: TravelMode) {
        if (travelMode == selected) return
        travelMode = selected
        preferences.edit().putString("travel_mode", selected.name).apply()
        render()
    }

    private fun selectStrictness(selected: Strictness) {
        if (strictness == selected) return
        strictness = selected
        preferences.edit().putString("strictness", selected.name).apply()
        awakeUntil = 0
        if (classification != null) {
            cancelClassification()
            message = null
        }
        voice.stopListening()
        render()
        listen()
    }

    private fun toggleDeliveryApp(app: DeliveryApp) {
        if (app in deliveryApps && deliveryApps.size == 1) return
        deliveryApps = if (app in deliveryApps) deliveryApps - app else deliveryApps + app
        preferences.edit().putString("apps", deliveryApps.joinToString(",") { it.name }).apply()
        render()
    }

    private fun appFor(order: Order): DeliveryApp {
        val selected = DeliveryApp.entries.filter { it in deliveryApps }
        return selected[(order.id % selected.size).toInt()]
    }

    private fun endPlatform(platform: String) {
        if (!onShift || deliveryApps.none { it.label == platform } || platform in endedPlatforms) {
            say(speech.unavailable)
            return
        }
        if (deliveryApps.all { it.label == platform || it.label in endedPlatforms }) {
            stopShift(string(R.string.shift_ended), speak = true)
            return
        }

        val closingOffer = offer?.takeIf { it.order.platform == platform }
        val needsAnnouncement = offer?.deadline == null && offer != null && closingOffer == null
        db.closeShiftOrders(closingOffer?.order, platform)
        endedPlatforms = endedPlatforms + platform
        deliveries = db.activeDeliveries()
        if (closingOffer != null) {
            offer = null
            handler.removeCallbacks(tick)
        }
        if (deliveries.none { it.order.id == confirmationFor }) confirmationFor = null
        cancelClassification()
        awakeUntil = 0
        message = getString(R.string.platform_shift_ended, platform)
        render()
        say(checkNotNull(message)) {
            if (needsAnnouncement) offer?.let(::announce) else readyForWork(0)
        }
    }

    internal fun selectLanguage(selected: RiderLanguage) {
        if (language == selected) return
        language = selected
        localized = withRiderLanguage(selected)
        preferences.edit().putString("voice_language", selected.name).apply()
        clearInteraction()
        voice.selectLanguage(selected)
        message = null
        render()
        if (offer?.deadline == null && offer != null) offer?.let(::announce)
        else readyForWork()
    }

    private fun string(@StringRes id: Int): String = localized.getString(id)

    private fun confirmResetSampleData() {
        if (!debuggable || onShift) return
        AlertDialog.Builder(this)
            .setTitle(string(R.string.reset_sample_data))
            .setMessage(string(R.string.reset_data_warning))
            .setNegativeButton(string(R.string.cancel), null)
            .setPositiveButton(string(R.string.reset)) { _, _ ->
                if (!onShift) {
                    db.reset()
                    deliveries = emptyList()
                    stopShift(string(R.string.sample_data_reset), speak = false)
                }
            }
            .show()
    }

    private fun refillQueue() {
        message = if (db.refillQueue()) string(R.string.samples_loaded) else string(R.string.finish_queue_before_reloading)
        render()
        if (onShift) readyForWork()
    }

    private fun say(text: String, finished: () -> Unit = ::listen) {
        if (!foreground) return
        voice.say(text) {
            if (foreground && onShift) finished()
        }
    }

    private fun listen() {
        if (foreground && onShift && microphoneAllowed() &&
            (offer == null || offer?.deadline?.let { elapsedRealtime() < it } == true)
        ) voice.listen()
    }

    internal fun onRecognitionFinal(options: List<String>) {
        if (!foreground || !onShift || classification != null) return
        val current = offer
        val now = elapsedRealtime()
        if (current != null) {
            val deadline = current.deadline ?: return
            if (now >= deadline) {
                decide(OrderStatus.EXPIRED)
                return
            }
        }
        val result = CommandParser.resolve(options, now < awakeUntil, language, strictness)
        val candidate = result.sentence
        val freeText = result.freeText
        when {
            current != null && candidate != null -> classify(current, candidate)
            freeText != null && assistant != null ->
                askAssistant(freeText, addressed = result.command == Command.UNCLEAR)
            else -> act(result.command, result.platform)
        }
    }

    private fun situation(): RideSituation = when {
        offer != null -> RideSituation.OFFER
        confirmationFor != null -> RideSituation.CONFIRMING
        deliveries.any { it.stage == DeliveryStage.PICKUP } -> RideSituation.PICKUP
        deliveries.any { it.stage == DeliveryStage.DROPOFF } -> RideSituation.DROPOFF
        else -> RideSituation.WAITING
    }

    private fun askAssistant(text: String, addressed: Boolean) {
        val helper = assistant ?: return
        val askedOffer = offer
        val askedDeliveries = deliveries
        val askedConfirmation = confirmationFor
        val askedSituation = situation()
        voice.stopListening()
        message = string(R.string.checking_command)
        render()
        val request = lifecycleScope.launch(start = CoroutineStart.LAZY) {
            val answer = helper.interpret(text, language, askedSituation)
            if (classification !== coroutineContext[Job]) return@launch
            classification = null
            message = null
            render()
            // Ignore a late answer if the order changed or ran out of time while the AI was thinking.
            val current = offer === askedOffer && deliveries == askedDeliveries && confirmationFor == askedConfirmation &&
                    askedOffer?.deadline?.let { elapsedRealtime() >= it } != true
            if (current && (addressed || answer != Command.UNCLEAR)) act(answer) else listen()
        }
        classification = request
        request.start()
    }

    private fun classify(current: Offer, candidate: SentenceCandidate) {
        voice.stopListening()
        message = string(R.string.checking_command)
        render()
        val request = lifecycleScope.launch(start = CoroutineStart.LAZY) {
            val answer = interpreter.interpret(candidate)
            if (classification !== coroutineContext[Job]) return@launch
            classification = null
            if (foreground && offer === current && elapsedRealtime() < (current.deadline ?: 0)) {
                message = null
                act(answer)
            }
        }
        classification = request
        request.start()
    }

    private fun cancelClassification() {
        val request = classification
        classification = null
        if (request != null) message = null
        request?.cancel()
    }

    private fun help(): String = when {
        confirmationFor != null -> speech.confirmDropoff
        offer != null -> speech.offerHelp
        deliveries.any { it.stage == DeliveryStage.PICKUP } -> speech.pickupHelp
        deliveries.any { it.stage == DeliveryStage.DROPOFF } -> speech.dropoffHelp
        else -> speech.waitingHelp
    }

    private fun reportStatus() {
        val summary = language.deliverySummarySpeech(db.summary().deliveredToday)
        val active = deliveries.joinToString(" ") { spokenDestination(it) }
        say(if (active.isNotEmpty()) "$active $summary" else summary)
    }

    private fun act(command: Command, platform: String? = null) {
        val targetPlatform = when (command) {
            Command.ACCEPT, Command.REJECT, Command.REPEAT -> offer?.order?.platform ?: confirming()?.order?.platform
            Command.CONFIRM_DELIVERY, Command.CANCEL -> confirming()?.order?.platform
            else -> null
        }
        if (platform != null && targetPlatform != null && platform != targetPlatform) {
            say(speech.noPlatformDelivery)
            return
        }
        when (command) {
            Command.ACCEPT -> when {
                offer != null -> decide(OrderStatus.ACCEPTED)
                confirmationFor != null -> confirming()?.let(::confirmDropoff)
                else -> say(speech.unavailable)
            }
            Command.REJECT -> when {
                offer != null -> decide(OrderStatus.REJECTED)
                confirmationFor != null -> cancelDropoff()
                else -> say(speech.unavailable)
            }
            Command.REPEAT -> when {
                offer != null -> announce(checkNotNull(offer))
                deliveries.isNotEmpty() -> resolveDelivery(platform, stage = null)?.let { say(spokenDestination(it)) }
                else -> reportStatus()
            }
            Command.STATUS -> reportStatus()
            Command.HELP -> say(help())
            Command.DIRECTIONS -> {
                val target = if (platform == null) deliveries.firstOrNull()
                    else resolveDelivery(platform, stage = null)
                if (target == null && platform == null) say(speech.unavailable)
                target?.let { directions(it) }
            }
            Command.PAUSE, Command.RESUME -> say(speech.unavailable)
            Command.END_SHIFT -> if (platform != null) endPlatform(platform)
                else stopShift(string(R.string.shift_ended), speak = true)
            Command.PICKED_UP -> resolveDelivery(platform, DeliveryStage.PICKUP)?.let(::pickUp)
            Command.DELIVERED -> resolveDelivery(platform, DeliveryStage.DROPOFF)?.let(::requestDropoffConfirmation)
            Command.CONFIRM_DELIVERY -> confirming()?.let(::confirmDropoff) ?: say(speech.unavailable)
            Command.CANCEL -> cancelDropoff()
            Command.WAKE_ONLY -> {
                stayAwake(WAKE_MS)
                voice.beep()
                listen()
            }
            Command.UNCLEAR -> say(if (offer != null) language.clarification else help()) {
                stayAwake(if (confirmationFor != null) CONFIRM_MS else WAKE_MS)
                listen()
            }
            Command.NONE -> listen()
        }
    }

    private fun keepScreenAwake() {
        if (foreground && onShift) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        keepScreenAwake()
        showVoiceStatus()
        val current = offer
        if (current == null) {
            readyForWork(0)
        } else if (current.deadline == null) {
            announce(current)
        } else {
            handler.removeCallbacks(tick)
            tick.run()
            listen()
        }
    }

    override fun onPause() {
        foreground = false
        clearInteraction()
        handler.removeCallbacksAndMessages(null)
        voice.stopAll()
        keepScreenAwake()
        render()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        cancelClassification()
        voice.release()
        db.close()
        super.onDestroy()
    }
}