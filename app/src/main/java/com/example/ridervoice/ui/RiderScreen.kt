package com.example.ridervoice.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.ridervoice.R
import com.example.ridervoice.ai.Strictness
import com.example.ridervoice.orders.Delivery
import com.example.ridervoice.orders.DeliveryApp
import com.example.ridervoice.orders.DeliveryStage
import com.example.ridervoice.orders.Order
import com.example.ridervoice.orders.OrderRecord
import com.example.ridervoice.orders.OrderStatus
import com.example.ridervoice.orders.RiderStats
import com.example.ridervoice.orders.RiderSummary
import com.example.ridervoice.orders.TravelMode
import com.example.ridervoice.orders.formatCents
import com.example.ridervoice.voice.RiderLanguage
import com.example.ridervoice.voice.VoiceStatus
import com.example.ridervoice.voice.shiftSpeech
import com.example.ridervoice.voice.withRiderLanguage

internal data class RiderViewState(
    val shiftOn: Boolean,
    val paused: Boolean,
    val language: RiderLanguage,
    val travelMode: TravelMode,
    val summary: RiderSummary,
    val offer: Order?,
    val deliveries: List<Delivery>,
    val confirmingId: Long?,
    val message: String?,
    val strictness: Strictness,
    val deliveryApps: Set<DeliveryApp>,
    val smartRoute: String?
)

internal class RiderScreen(
    private val activity: Activity,
    private val onShift: () -> Unit,
    private val onPauseOffers: () -> Unit,
    private val onAccept: () -> Unit,
    private val onReject: () -> Unit,
    private val onDirections: (Delivery) -> Unit,
    private val onAdvance: (Delivery) -> Unit,
    private val onConfirm: (Delivery) -> Unit,
    private val onCancel: () -> Unit,
    private val onLanguage: (RiderLanguage) -> Unit,
    private val onTravelMode: (TravelMode) -> Unit,
    private val onStrictness: (Strictness) -> Unit,
    private val onDeliveryApp: (DeliveryApp) -> Unit,
    private val onRefill: () -> Unit,
    private val onResetSampleData: (() -> Unit)?,
    private val orders: () -> List<OrderRecord>,
    private val stats: () -> RiderStats
) {
    private enum class Tab { RIDE, ORDERS, STATS, SETTINGS }
    private enum class Icon { WAVE, ROUTE, ORDERS, STATS, SETTINGS, PIN, CHECK }

    private enum class Appearance(val label: String) {
        NORMAL("Normal"), LIGHT("Light"), DARK("Dark"), SYSTEM("Follow phone")
    }

    private enum class Palette(
        val baseColor: Int,
        val surface: Int,
        val raised: Int,
        val line: Int,
        val ink: Int,
        val muted: Int,
        val accent: Int,
        val warning: Int,
        val onAccent: Int,
        val danger: Int
    ) {
        NORMAL(
            0xFF0A1716.toInt(), 0xFF112321.toInt(), 0xFF172F2A.toInt(), 0xFF2C4941.toInt(),
            0xFFEEFAF4.toInt(), 0xFFA4BEB5.toInt(), 0xFF6FF1BF.toInt(), 0xFFFFCA82.toInt(),
            0xFF072B20.toInt(), 0xFFFFB0A4.toInt()
        ),
        LIGHT(
            0xFFF4EFE6.toInt(), 0xFFFFFBF3.toInt(), 0xFFEAE2D3.toInt(), 0xFF9C907E.toInt(),
            0xFF202A36.toInt(), 0xFF4F555E.toInt(), 0xFF704B16.toInt(), 0xFF874410.toInt(),
            0xFFFFFBF3.toInt(), 0xFF912F32.toInt()
        ),
        DARK(
            0xFF141D2A.toInt(), 0xFF1C2838.toInt(), 0xFF263549.toInt(), 0xFF69798E.toInt(),
            0xFFF5EFE5.toInt(), 0xFFCBD2DA.toInt(), 0xFFE6C589.toInt(), 0xFFFFBD82.toInt(),
            0xFF201808.toInt(), 0xFFFFB6AB.toInt()
        )
    }

    private val preferences = activity.getSharedPreferences("rider_appearance", Context.MODE_PRIVATE)
    private var appearance = Appearance.entries.firstOrNull {
        it.name == preferences.getString("appearance", null)
    } ?: Appearance.NORMAL
    private var palette = resolvePalette()

    private val baseColor get() = palette.baseColor
    private val surface get() = palette.surface
    private val raised get() = palette.raised
    private val line get() = palette.line
    private val ink get() = palette.ink
    private val muted get() = palette.muted
    private val mint get() = palette.accent
    private val amber get() = palette.warning
    private val dark get() = palette.onAccent
    private val danger get() = palette.danger

    private fun resolvePalette(): Palette = when (appearance) {
        Appearance.NORMAL -> Palette.NORMAL
        Appearance.LIGHT -> Palette.LIGHT
        Appearance.DARK -> Palette.DARK
        Appearance.SYSTEM -> {
            val nightMode = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            if (nightMode == Configuration.UI_MODE_NIGHT_YES) Palette.DARK else Palette.LIGHT
        }
    }

    private fun selectAppearance(next: Appearance) {
        if (next == appearance) return
        appearance = next
        preferences.edit().putString("appearance", next.name).apply()
        val scrollPosition = scroll.scrollY
        draw()
        scroll.post { if (tab == Tab.SETTINGS) scroll.scrollTo(0, scrollPosition) }
    }

    private fun applyPalette() {
        palette = resolvePalette()
        root.setBackgroundColor(baseColor)
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = palette == Palette.LIGHT
            isAppearanceLightNavigationBars = palette == Palette.LIGHT
        }
    }

    private var state: RiderViewState? = null
    private var localized = activity.withRiderLanguage(RiderLanguage.ENGLISH)
    private var tab = Tab.RIDE
    private var micAllowed = false
    private var awake = false
    private var voice = VoiceStatus(null, null, null)
    private var voiceTitle: TextView? = null
    private var voiceDetail: TextView? = null
    private var timer: TimerDial? = null
    private var timeMs: Long? = null
    private var totalTimeMs = 60_000L

    private val header = row()
    private val content = column()
    private val footer = column()
    private val scroll = ScrollView(activity).apply {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        addView(content, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private val root = column().apply {
        addView(header, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        addView(footer, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    init {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        applyPalette()
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        activity.setContentView(root)
        ViewCompat.requestApplyInsets(root)
    }

    fun render(next: RiderViewState) {
        val previous = state
        if (previous?.language != next.language) localized = activity.withRiderLanguage(next.language)
        state = next
        if (previous?.offer?.id != next.offer?.id) timeMs = null
        // Jump to the Ride tab when a new offer arrives or the shift toggles, so the rider sees it.
        // Deliveries live on the Orders tab, so delivery changes don't force a tab switch.
        val newOffer = next.offer != null && previous?.offer?.id != next.offer.id
        val changedWork = newOffer || previous?.shiftOn != next.shiftOn
        if (changedWork) tab = Tab.RIDE
        draw()
        if (changedWork) scroll.scrollTo(0, 0)
    }

    fun showVoice(status: VoiceStatus, microphoneAllowed: Boolean, awake: Boolean) {
        voice = status
        this.awake = awake
        micAllowed = microphoneAllowed
        refreshVoice()
    }

    fun showTimeLeft(leftMs: Long, totalMs: Long) {
        timeMs = leftMs
        totalTimeMs = totalMs
        timer?.show(leftMs, totalMs)
    }

    private fun draw() {
        val screen = state ?: return
        applyPalette()
        header.removeAllViews()
        content.removeAllViews()
        footer.removeAllViews()
        timer = null
        voiceTitle = null
        voiceDetail = null
        content.setPadding(dp(20), dp(8), dp(20), dp(20))
        drawHeader(screen)
        when (tab) {
            Tab.RIDE -> when {
                screen.offer != null -> drawOffer(screen, screen.offer)
                else -> drawHome(screen)
            }
            Tab.ORDERS -> drawOrders(screen)
            Tab.STATS -> drawStats()
            Tab.SETTINGS -> drawSettings(screen)
        }
        drawFooter(screen)
        refreshVoice()
    }

    private fun drawHeader(screen: RiderViewState) {
        header.setPadding(dp(20), dp(12), dp(20), dp(14))
        addIcon(header, Icon.WAVE, dark, mint, 36)
        header.addView(text(string(R.string.app_name), 21, ink, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
            marginStart = dp(10)
        })
        val stateText = when {
            !screen.shiftOn -> string(R.string.off_shift)
            screen.paused -> string(R.string.offers_paused)
            else -> string(R.string.on_shift)
        }
        val stateColor = if (screen.shiftOn && !screen.paused) mint else muted
        header.addView(pill(stateText, stateColor))
    }

    private fun drawHome(screen: RiderViewState) {
        if (!screen.shiftOn) {
            // An ended or paused shift cancels any active delivery, so there is never one to resume.
            content.add(hero(string(R.string.ready_to_ride), string(R.string.shift_intro)))
            content.add(button(string(R.string.start_shift), primary = true, action = onShift), 12)
        } else {
            val (title, details) = when {
                screen.paused -> string(R.string.offers_paused) to string(R.string.paused_hint)
                else -> string(R.string.waiting_orders) to string(R.string.waiting_hint)
            }
            content.add(card(raised).apply {
                addIcon(this, Icon.WAVE, mint, surface, 46)
                add(text(title, 29, ink, true), 14)
                add(text(details, 15, muted), 6)
            })
        }

        screen.message?.let { content.add(text(it, 15, mint, true), 13) }
        content.add(text(string(R.string.today), 18, ink, true), 22)
        content.add(row().apply {
            weighted(this, metric(string(R.string.earned), formatCents(screen.summary.earnedToday), mint))
            weighted(this, metric(string(R.string.delivered), screen.summary.deliveredToday.toString()), gap = 8)
        }, 9)
        content.add(voiceCard(), 14)
        if (screen.shiftOn) {
            content.add(row().apply {
                weighted(this, button(if (screen.paused) string(R.string.resume_offers) else string(R.string.pause_offers), action = onPauseOffers))
                weighted(this, button(string(R.string.end_shift), action = onShift), 8)
            }, 12)
        }
    }

    private fun hero(title: String, detail: String): View = FrameLayout(activity).apply {
        val scale = activity.resources.configuration.fontScale
        val height = 208 + ((scale - 1f).coerceAtLeast(0f) * 82).toInt()
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(height))
        background = rounded(surface, 24)
        clipToOutline = true
        addView(ImageView(activity).apply {
            setImageResource(R.drawable.rider_shift_hero)
            scaleType = ImageView.ScaleType.CENTER_CROP
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(View(activity).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.argb(235, 7, 23, 23), Color.argb(150, 7, 23, 23), Color.TRANSPARENT)
            )
        }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(column().apply {
            setPadding(dp(20), dp(28), dp(60), dp(26))
            gravity = Gravity.CENTER_VERTICAL
            add(text(title, 35, Palette.NORMAL.ink, true))
            add(text(detail, 15, Palette.NORMAL.muted), 9)
        }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    private fun drawOffer(screen: RiderViewState, order: Order) {
        content.add(text(string(R.string.incoming_order), 28, ink, true))
        content.add(card().apply {
            add(row().apply {
                weighted(this, column().apply {
                    add(platformLabel(order))
                    add(text(string(R.string.delivery_fee), 14, muted), 4)
                    add(text(order.fee, 42, mint, true), 2)
                    add(text(string(R.string.total_distance, order.km), 16, ink, true), 2)
                })
                val dial = TimerDial()
                timer = dial
                addView(dial, LinearLayout.LayoutParams(dp(72), dp(72)).apply { marginStart = dp(12) })
                dial.show(timeMs, totalTimeMs)
            })
            add(divider(), 16)
            add(routeStop(string(R.string.pickup), order.pickup, order.restaurant, mint), 14)
            add(routeStop(string(R.string.dropoff), order.dropoff, "", amber), 17)
        }, 14)
        screen.message?.let { content.add(text(it, 15, amber, true), 12) }
        content.add(voiceCard(), 14)
    }

    /** One active-delivery card on the Orders tab, with its own stage, route and action buttons. */
    private fun deliveryCard(screen: RiderViewState, delivery: Delivery): View {
        val pickup = delivery.stage == DeliveryStage.PICKUP
        val confirming = screen.confirmingId == delivery.order.id
        return card().apply {
            add(platformLabel(delivery.order))
            add(row().apply {
                weighted(this, pill(if (pickup) string(R.string.pickup) else string(R.string.picked_up), mint, if (pickup) raised else surface))
                weighted(this, pill(string(R.string.dropoff), if (pickup) muted else mint, if (pickup) surface else raised), 8)
            }, 8)
            // After pickup, show a live timer counting how long this delivery has been in progress.
            delivery.pickedUpAt?.takeIf { delivery.stage == DeliveryStage.DROPOFF }?.let { pickedUpAt ->
                add(row().apply {
                    weighted(this, text(string(R.string.delivering_for), 14, muted, true))
                    addView(ElapsedTimer(pickedUpAt))
                }, 12)
            }
            add(divider(), 16)
            add(text(if (confirming) string(R.string.delivered_to) else if (pickup) string(R.string.head_to_pickup) else string(R.string.head_to_dropoff), 15, mint, true), 16)
            add(text(delivery.destination, 30, ink, true), 4)
            if (pickup) add(text(delivery.order.restaurant, 17, muted), 5)
            add(routeStop(if (pickup) string(R.string.next_dropoff) else string(R.string.picked_up_from),
                if (pickup) delivery.order.dropoff else delivery.order.pickup, "", if (pickup) amber else muted), 20)
            add(divider(), 16)
            add(row().apply {
                weighted(this, metric(string(R.string.delivery_fee), delivery.order.fee, mint))
                weighted(this, metric(string(R.string.route_distance), delivery.order.km), 8)
            }, 12)
            add(row().apply {
                if (confirming) {
                    weighted(this, button(string(R.string.cancel), action = onCancel))
                    weighted(this, button(string(R.string.confirm), primary = true) { onConfirm(delivery) }, 10)
                } else {
                    weighted(this, button(string(R.string.directions)) { onDirections(delivery) })
                    weighted(this, button(
                        if (pickup) string(R.string.picked_up) else string(R.string.delivered),
                        primary = true
                    ) { onAdvance(delivery) }, 10)
                }
            }, 14)
        }
    }

    private fun drawOrders(screen: RiderViewState) {
        content.add(text(string(R.string.orders), 28, ink, true))
        screen.smartRoute?.let { route ->
            content.add(card().apply {
                add(text(string(R.string.smart_routing), 19, ink, true))
                add(text(route, 15, muted), 8)
            }, 14)
        }
        screen.message?.let { content.add(text(it, 15, amber, true), 12) }

        // Active deliveries first: each shows its stage and its own action buttons.
        if (screen.deliveries.isNotEmpty()) {
            content.add(text(string(R.string.active_delivery), 18, ink, true), 16)
            for (delivery in screen.deliveries) content.add(deliveryCard(screen, delivery), 10)
        }

        val records = orders().filter { it.stage == null || it.stage == DeliveryStage.DELIVERED }
        if (records.isEmpty()) {
            if (screen.deliveries.isEmpty()) {
                content.add(card().apply { add(text(string(R.string.history_empty), 17, ink, true)) }, 14)
            }
            return
        }
        content.add(text(string(R.string.recent_orders), 18, ink, true), 20)
        for (record in records) {
            val order = record.order
            val label = when {
                record.stage == DeliveryStage.DELIVERED -> string(R.string.delivered)
                record.stage == DeliveryStage.PICKUP -> string(R.string.pickup_due)
                record.stage == DeliveryStage.DROPOFF -> string(R.string.dropoff_due)
                record.status == OrderStatus.ACCEPTED -> string(R.string.accepted)
                record.status == OrderStatus.REJECTED -> string(R.string.rejected)
                else -> continue
            }
            content.add(card().apply {
                add(row().apply {
                    weighted(this, text(order.restaurant, 17, ink, true))
                    addView(text(order.fee, 17, mint, true))
                })
                add(platformLabel(order), 5)
                add(text("${order.pickup} → ${order.dropoff}", 15, muted), 5)
                add(text(label, 13, if (record.stage != null) mint else muted, true), 7)
            }, 10)
        }
    }

    private fun drawStats() {
        val s = stats()
        content.add(text(string(R.string.stats), 28, ink, true))

        // Delivery time: today's average and all-time average, plus the fastest run.
        content.add(text(string(R.string.delivery_time), 18, ink, true), 20)
        content.add(row().apply {
            weighted(this, metric(string(R.string.avg_today), formatDuration(s.avgDeliveryMsToday), mint))
            weighted(this, metric(string(R.string.avg_all_time), formatDuration(s.avgDeliveryMsAllTime)), gap = 8)
        }, 9)
        content.add(metric(string(R.string.fastest_delivery), formatDuration(s.fastestDeliveryMs), mint).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        }, 8)

        // Earnings: today and all-time.
        content.add(text(string(R.string.earnings), 18, ink, true), 20)
        content.add(row().apply {
            weighted(this, metric(string(R.string.earned_today), formatCents(s.earnedTodayCents), mint))
            weighted(this, metric(string(R.string.earned_all_time), formatCents(s.earnedAllTimeCents)), gap = 8)
        }, 9)

        // Deliveries and how reliably offers are accepted.
        content.add(text(string(R.string.deliveries), 18, ink, true), 20)
        content.add(row().apply {
            weighted(this, metric(string(R.string.delivered_today), s.deliveredToday.toString(), mint))
            weighted(this, metric(string(R.string.delivered_all_time), s.deliveredAllTime.toString()), gap = 8)
        }, 9)
        val acceptance = s.acceptanceRate?.let { "${Math.round(it * 100)}%" } ?: "–"
        content.add(row().apply {
            weighted(this, metric(string(R.string.acceptance_rate), acceptance))
            weighted(this, metric(string(R.string.offers_rejected), (s.rejectedAllTime + s.expiredAllTime).toString()), gap = 8)
        }, 9)

        // Per-month breakdown with a simple proportional bar for deliveries.
        content.add(text(string(R.string.deliveries_per_month), 18, ink, true), 20)
        if (s.months.isEmpty()) {
            content.add(card().apply { add(text(string(R.string.no_deliveries_yet), 15, muted)) }, 9)
        } else {
            val peak = s.months.maxOf { it.deliveries }.coerceAtLeast(1)
            for (month in s.months) {
                content.add(card().apply {
                    add(row().apply {
                        weighted(this, text(month.label, 15, ink, true))
                        addView(text(string(R.string.month_summary, month.deliveries, formatCents(month.earnedCents)), 14, muted, true))
                    })
                    add(bar(month.deliveries.toFloat() / peak), 8)
                }, 9)
            }
        }
    }

    /** A thin proportional bar, fraction in 0..1, used for the monthly delivery counts. */
    private fun bar(fraction: Float): View {
        val filled = fraction.coerceIn(0.02f, 1f)
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(8))
            background = rounded(raised, 4)
            addView(View(activity).apply { background = rounded(mint, 4) },
                LinearLayout.LayoutParams(0, MATCH_PARENT, filled))
            if (filled < 1f) addView(View(activity), LinearLayout.LayoutParams(0, MATCH_PARENT, 1f - filled))
        }
    }

    private fun platformColor(app: DeliveryApp): Int {
        if (palette != Palette.LIGHT) return app.color
        return when (app) {
            DeliveryApp.GRAB -> 0xFF166344.toInt()
            DeliveryApp.FOODPANDA -> 0xFF943354.toInt()
            DeliveryApp.DELIVEROO -> 0xFF17636B.toInt()
        }
    }

    private fun platformLabel(order: Order): TextView {
        val app = DeliveryApp.entries.firstOrNull { it.label == order.platform }
        return text(order.platform, 14, app?.let(::platformColor) ?: muted, true)
    }

    /** Formats a duration in milliseconds as "Mm Ss" (or "Ss" under a minute); "–" when null. */
    private fun formatDuration(ms: Long?): String {
        if (ms == null || ms < 0) return "–"
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
    }

    private fun settingOption(
        label: String, selected: Boolean, selectedColor: Int = mint, enabled: Boolean = true, action: () -> Unit
    ) = row().apply {
        setPadding(dp(16), dp(10), dp(16), dp(10))
        minimumHeight = dp(54)
        background = touchBackground(if (selected) raised else surface, 14)
        weighted(this, text(label, 16, if (selected) selectedColor else ink, true))
        if (selected) addIcon(this, Icon.CHECK, selectedColor, null, 26)
        contentDescription = label
        isSelected = selected
        isEnabled = enabled
        if (enabled) setOnClickListener { action() }
        accessibilityClassNameCompat()
    }

    private fun drawSettings(screen: RiderViewState) {
        content.add(text(string(R.string.settings), 28, ink, true))
        content.add(text("Appearance", 18, ink, true), 17)
        for (option in Appearance.entries) {
            content.add(settingOption(option.label, option == appearance) { selectAppearance(option) }, 7)
        }
        content.add(text(string(R.string.language), 18, ink, true), 17)
        content.add(text(string(R.string.language_detail), 14, muted), 4)
        for (language in RiderLanguage.entries) {
            content.add(settingOption(language.label, language == screen.language) { onLanguage(language) }, 7)
        }
        content.add(text(string(R.string.directions_mode), 18, ink, true), 17)
        content.add(row().apply {
            weighted(this, button(string(R.string.bicycle), primary = screen.travelMode == TravelMode.BICYCLE) {
                onTravelMode(TravelMode.BICYCLE)
            })
            weighted(this, button(string(R.string.motorbike), primary = screen.travelMode == TravelMode.MOTORBIKE) {
                onTravelMode(TravelMode.MOTORBIKE)
            }, 8)
        }, 8)
        content.add(text(string(R.string.voice_strictness), 18, ink, true), 17)
        content.add(text(string(R.string.voice_strictness_detail), 14, muted), 4)
        for (level in Strictness.entries) {
            val label = string(when (level) {
                Strictness.STRICT -> R.string.voice_strict
                Strictness.NORMAL -> R.string.voice_normal
                Strictness.RELAXED -> R.string.voice_relaxed
            })
            content.add(settingOption(label, level == screen.strictness) { onStrictness(level) }, 7)
        }
        content.add(voiceCard(), 15)
        content.add(text(string(R.string.delivery_apps), 18, ink, true), 17)
        content.add(text(string(R.string.delivery_apps_detail), 14, muted), 4)
        for (app in DeliveryApp.entries) {
            val selected = app in screen.deliveryApps
            val canToggle = !selected || screen.deliveryApps.size > 1
            content.add(settingOption(app.label, selected, platformColor(app), canToggle) { onDeliveryApp(app) }, 7)
        }
        content.add(card().apply {
            add(text(string(R.string.order_source), 18, ink, true))
            add(text(string(R.string.sample_queue), 15, muted), 4)
            add(button(string(R.string.reload_samples), action = onRefill), 11)
        }, 15)
        onResetSampleData?.let { resetSampleData ->
            content.add(card().apply {
                add(text(string(R.string.debug_data), 18, ink, true))
                if (screen.shiftOn) add(text(string(R.string.end_shift_to_reset), 14, muted), 4)
                add(button(string(R.string.reset_sample_data), color = danger, action = resetSampleData).apply {
                    isEnabled = !screen.shiftOn
                    if (screen.shiftOn) alpha = 0.5f
                }, 11)
            }, 15)
        }
        screen.message?.let { content.add(text(it, 15, mint, true), 11) }
    }

    private fun drawFooter(screen: RiderViewState) {
        footer.setPadding(dp(20), dp(8), dp(20), dp(12))
        when {
            tab == Tab.RIDE && screen.offer != null -> footer.add(row().apply {
                weighted(this, button(string(R.string.reject), color = danger, action = onReject))
                weighted(this, button(string(R.string.accept), primary = true, action = onAccept), 10)
            })
            else -> footer.add(row().apply {
                background = rounded(surface, 20, line)
                setPadding(dp(6), dp(5), dp(6), dp(5))
                weighted(this, navItem(Tab.RIDE, Icon.ROUTE, string(R.string.ride)))
                weighted(this, navItem(Tab.ORDERS, Icon.ORDERS, string(R.string.orders)), 4)
                weighted(this, navItem(Tab.STATS, Icon.STATS, string(R.string.stats)), 4)
                weighted(this, navItem(Tab.SETTINGS, Icon.SETTINGS, string(R.string.settings)), 4)
            })
        }
    }

    private fun navItem(destination: Tab, icon: Icon, label: String) = column().apply {
        val selected = tab == destination
        val tint = if (selected) mint else muted
        gravity = Gravity.CENTER
        minimumHeight = dp(58)
        setPadding(dp(4), dp(4), dp(4), dp(4))
        background = touchBackground(if (selected) raised else surface, 15)
        addIcon(this, icon, tint, null, 23)
        add(text(label, 13, tint, true).apply { gravity = Gravity.CENTER }, 3)
        contentDescription = label
        isSelected = selected
        setOnClickListener {
            if (tab != destination) {
                tab = destination
                draw()
                scroll.scrollTo(0, 0)
            }
        }
    }

    private fun voiceCard() = row().apply {
        background = rounded(surface, 18, line)
        setPadding(dp(14), dp(13), dp(14), dp(13))
        addIcon(this, Icon.WAVE, mint, raised, 42)
        val details = column().apply {
            voiceTitle = text("", 16, ink, true)
            voiceDetail = text("", 14, muted)
            add(checkNotNull(voiceTitle))
            add(checkNotNull(voiceDetail), 3)
        }
        weighted(this, details, 12)
    }

    private fun refreshVoice() {
        val screen = state ?: return
        val speech = screen.language.shiftSpeech
        val title = when {
            !micAllowed -> string(R.string.microphone_off)
            !screen.shiftOn -> string(R.string.voice_standby)
            voice.speaking -> string(R.string.reading_aloud)
            voice.recognitionBlocked -> string(R.string.voice_unavailable)
            voice.listening -> string(if (awake) R.string.listening else R.string.waiting_for_wake)
            else -> string(R.string.voice_ready)
        }
        val detail = when {
            tab == Tab.SETTINGS -> listOfNotNull(
                voice.recognitionTag?.let { string(R.string.microphone_locale, it) },
                voice.speechTag?.let { string(R.string.playback_locale, it) },
                voice.notice
            ).joinToString(" · ").ifBlank { screen.language.label }
            screen.shiftOn && micAllowed && voice.speaking -> string(R.string.microphone_paused)
            !micAllowed -> string(R.string.tap_controls_available)
            !screen.shiftOn -> string(R.string.voice_starts_with_shift, screen.language.label)
            voice.recognitionBlocked -> voice.notice ?: string(R.string.use_tap_controls)
            screen.confirmingId != null -> speech.confirmDropoff
            screen.offer != null -> speech.offerHelp
            screen.deliveries.any { it.stage == DeliveryStage.PICKUP } -> string(R.string.say_either_command, speech.directionsExample, speech.pickupExample)
            screen.deliveries.isNotEmpty() -> string(R.string.say_either_command, speech.directionsExample, speech.dropoffExample)
            else -> string(R.string.say_status_command, speech.statusExample)
        }
        voiceTitle?.text = title
        voiceDetail?.text = detail
    }

    private fun routeStop(label: String, address: String, extra: String, tint: Int) = row().apply {
        gravity = Gravity.TOP
        addIcon(this, Icon.PIN, tint, raised, 32)
        weighted(this, column().apply {
            add(text(label, 13, muted, true))
            add(text(address, 21, ink, true), 2)
            if (extra.isNotEmpty()) add(text(extra, 14, muted), 3)
        }, 11)
    }

    private fun metric(label: String, value: String, tint: Int = ink) = column().apply {
        background = rounded(raised, 15)
        setPadding(dp(11), dp(10), dp(11), dp(10))
        add(text(value, 20, tint, true))
        add(text(label, 12, muted), 4)
    }

    private fun pill(label: String, tint: Int, fill: Int = raised) = text(label, 13, tint, true).apply {
        gravity = Gravity.CENTER
        background = rounded(fill, 20)
        setPadding(dp(12), dp(6), dp(12), dp(6))
    }

    private fun card(fill: Int = surface) = column().apply {
        background = rounded(fill, 22, line)
        setPadding(dp(17), dp(16), dp(17), dp(16))
    }

    private fun button(
        label: String, primary: Boolean = false,
        color: Int = if (primary) dark else ink, action: () -> Unit
    ) = text(label, 17, color, true).apply {
        gravity = Gravity.CENTER
        background = touchBackground(if (primary) mint else raised, 15)
        minimumHeight = dp(58)
        setPadding(dp(10), dp(10), dp(10), dp(10))
        accessibilityClassNameCompat()
        setOnClickListener { action() }
    }

    private fun View.accessibilityClassNameCompat() {
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View,
                info: android.view.accessibility.AccessibilityNodeInfo
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.Button::class.java.name
            }
        }
    }

    private fun divider() = View(activity).apply {
        setBackgroundColor(line)
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(1))
    }

    private fun string(@StringRes id: Int, vararg args: Any): String = localized.getString(id, *args)

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density + 0.5f).toInt()

    private fun text(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(activity).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun touchBackground(color: Int, radius: Int) =
        RippleDrawable(
            ColorStateList.valueOf(if (palette == Palette.LIGHT) 0x23202A36 else 0x23FFFFFF),
            rounded(color, radius),
            null
        )

    private fun row() = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun column() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    private fun LinearLayout.add(view: View, top: Int = 0) {
        val height = view.layoutParams?.height ?: WRAP_CONTENT
        addView(view, LinearLayout.LayoutParams(MATCH_PARENT, height).apply { topMargin = dp(top) })
    }

    private fun weighted(parent: LinearLayout, view: View, gap: Int = 0) {
        parent.addView(view, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(gap) })
    }

    private fun addIcon(parent: LinearLayout, icon: Icon, tint: Int, fill: Int?, size: Int) {
        val glyph = Glyph(icon, tint)
        if (fill != null) glyph.background = rounded(fill, size / 3)
        parent.addView(glyph, LinearLayout.LayoutParams(dp(size), dp(size)))
    }

    private inner class Glyph(private val icon: Icon, tint: Int) : View(activity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint
            strokeWidth = 1.7f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
        }

        init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

        override fun onDraw(canvas: Canvas) {
            val size = minOf(width, height) * 0.65f
            canvas.save()
            canvas.translate((width - size) / 2f, (height - size) / 2f)
            canvas.scale(size / 24, size / 24)
            when (icon) {
                Icon.WAVE -> {
                    canvas.drawLine(3f, 10f, 3f, 14f, paint)
                    canvas.drawLine(7.5f, 6.5f, 7.5f, 17.5f, paint)
                    canvas.drawLine(12f, 3f, 12f, 21f, paint)
                    canvas.drawLine(16.5f, 7.5f, 16.5f, 16.5f, paint)
                    canvas.drawLine(21f, 10.5f, 21f, 13.5f, paint)
                }
                Icon.ROUTE -> {
                    canvas.drawLine(6f, 16f, 17f, 7f, paint)
                    canvas.drawLine(12f, 7f, 17f, 7f, paint)
                    canvas.drawLine(17f, 7f, 17f, 12f, paint)
                    canvas.drawCircle(5f, 17f, 2f, paint)
                }
                Icon.ORDERS -> {
                    canvas.drawRoundRect(5f, 3f, 19f, 21f, 2f, 2f, paint)
                    for (y in listOf(8f, 12f, 16f)) canvas.drawLine(8f, y, 16f, y, paint)
                }
                Icon.STATS -> {
                    canvas.drawLine(4f, 20f, 20f, 20f, paint)
                    canvas.drawLine(7f, 20f, 7f, 14f, paint)
                    canvas.drawLine(12f, 20f, 12f, 8f, paint)
                    canvas.drawLine(17f, 20f, 17f, 11f, paint)
                }
                Icon.SETTINGS -> {
                    canvas.drawLine(3f, 7f, 21f, 7f, paint)
                    canvas.drawLine(3f, 17f, 21f, 17f, paint)
                    canvas.drawLine(8f, 4f, 8f, 10f, paint)
                    canvas.drawLine(16f, 14f, 16f, 20f, paint)
                }
                Icon.PIN -> {
                    canvas.drawCircle(12f, 10f, 4.3f, paint)
                    canvas.drawLine(12f, 14.3f, 12f, 20f, paint)
                }
                Icon.CHECK -> {
                    canvas.drawLine(5f, 12f, 10f, 17f, paint)
                    canvas.drawLine(10f, 17f, 19f, 8f, paint)
                }
            }
            canvas.restore()
        }
    }

    /** A text view that counts up from [since], refreshing once a second while it's on screen. */
    private inner class ElapsedTimer(private val since: Long) : TextView(activity) {
        private val refresh = object : Runnable {
            override fun run() {
                text = formatDuration(System.currentTimeMillis() - since)
                postDelayed(this, 1_000)
            }
        }

        init {
            textSize = 15f
            setTextColor(mint)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            refresh.run()
        }

        override fun onDetachedFromWindow() {
            removeCallbacks(refresh)
            super.onDetachedFromWindow()
        }
    }

    private inner class TimerDial : View(activity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val arc = RectF()
        init { contentDescription = string(R.string.timer_starts_after_announcement) }

        private var remaining: Long? = null
        private var total = 60_000L

        fun show(left: Long?, max: Long) {
            if (remaining == left && total == max) return
            remaining = left
            total = max
            contentDescription = left?.let { string(R.string.timer_time_left, (it + 999) / 1000) }
                ?: string(R.string.timer_starts_after_announcement)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val left = remaining
            val tint = if (left != null && left <= 15_000) amber else mint
            val inset = dp(5).toFloat()
            arc.set(inset, inset, width - inset, height - inset)
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeWidth = dp(4).toFloat()
            paint.color = line
            canvas.drawOval(arc, paint)
            if (left != null) {
                paint.color = tint
                canvas.drawArc(arc, -90f, 360f * left.toFloat() / total, false, paint)
            }
            paint.style = Paint.Style.FILL
            paint.color = tint
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            paint.textSize = dp(23).toFloat()
            canvas.drawText(left?.let { string(R.string.timer_short, (it + 999) / 1000) } ?: "–", width / 2f,
                height / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
        }
    }
}