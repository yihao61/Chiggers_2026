package com.example.ridervoice.ui

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.example.ridervoice.ai.Language
import com.example.ridervoice.ai.Languages
import com.example.ridervoice.ai.Strictness
import com.example.ridervoice.orders.DeliveryApp

// JOB: everything the rider sees: the order screen and the settings page. Redesign this freely,
// but keep the functions marked "Used by MainActivity", because the rest of the app calls them.

private const val BG_TOP = 0xFF0B1220.toInt()
private const val BG_BOTTOM = 0xFF131E33.toInt()
private const val SURFACE = 0xFF18233A.toInt()
private const val SURFACE_2 = 0xFF243250.toInt()
private const val BORDER = 0xFF2C3D60.toInt()
private const val TRACK = 0xFF2A3754.toInt()
private const val TEXT = 0xFFF1F5F9.toInt()
private const val TEXT_SOFT = 0xFFCBD5E1.toInt()
private const val MUTED = 0xFF8B9BB4.toInt()
private const val WARN = 0xFFFBBF24.toInt()
private const val ACCEPT = 0xFF16A34A.toInt()
private const val REJECT = 0xFFDC2626.toInt()
private const val PRIMARY = 0xFF3B82F6.toInt()

class RiderScreen(
    private val activity: Activity,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onShift: () -> Unit,
    onReset: () -> Unit,
    onLanguage: (Language) -> Unit,
    onApp: (DeliveryApp) -> Unit,
    onStrictness: (Strictness) -> Unit
) {
    private val dp = activity.resources.displayMetrics.density

    // ── Order screen ──
    private val appBadge = text(14f, Color.WHITE, bold = true).apply {
        setPadding(px(14), px(6), px(14), px(6))
        setOnClickListener { openSettings() }
    }
    private val gear = text(22f, TEXT_SOFT).apply {
        text = "⚙"
        gravity = Gravity.CENTER
        background = touch(rounded(SURFACE, 14f, BORDER))
        contentDescription = "Settings"
        layoutParams = LinearLayout.LayoutParams(px(44), px(44))
        setOnClickListener { openSettings() }
    }
    private val liveDot = View(activity).apply { layoutParams = LinearLayout.LayoutParams(px(10), px(10)) }
    private val status = text(17f, TEXT).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
    private val orderLabel = text(12f, MUTED, bold = true).apply { letterSpacing = 0.12f }
    private val fee = text(56f, TEXT).apply { typeface = Typeface.create("sans-serif-black", Typeface.NORMAL) }
    private val details = text(17f, TEXT_SOFT).apply { setLineSpacing(0f, 1.25f) }
    private val countdown = text(15f, WARN, bold = true)
    private val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
    private val heard = text(14f, MUTED)
    private val score = text(13f, MUTED).apply { gravity = Gravity.CENTER }
    private val acceptButton = button("✓  Accept", ACCEPT, onAccept)
    private val rejectButton = button("✕  Reject", REJECT, onReject)
    private val shiftButton = button("Start shift", PRIMARY, onShift)
    private val resetButton = text(15f, MUTED).apply {
        text = "Reset demo"
        gravity = Gravity.CENTER
        setPadding(0, px(12), 0, px(12))
        setOnClickListener { onReset() }
    }

    // ── Settings page ──
    private val appChips = DeliveryApp.entries.associateWith { app -> chip(app.label) { onApp(app) } }
    private val languageChips = Languages.all.associateWith { lang -> chip(lang.label) { onLanguage(lang) } }
    private val strictnessCards = Strictness.entries.associateWith { s -> option(s) { onStrictness(s) } }

    private val mainPage = page(
        row(
            text(22f, TEXT).apply { text = "Rider Voice"; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD) },
            appBadge, gear, weightFirst = true
        ),
        card(row(liveDot, status, gapDp = 10)),
        card(orderLabel, fee, details, row(countdown), bar, heard),
        row(rejectButton, acceptButton, equal = true),
        shiftButton,
        resetButton,
        score
    )

    private val settingsPage = page(
        row(
            text(22f, TEXT).apply { text = "Settings"; typeface = Typeface.create("sans-serif-medium", Typeface.BOLD) },
            text(16f, Color.WHITE, bold = true).apply {
                text = "Done"
                setPadding(px(18), px(8), px(18), px(8))
                background = touch(rounded(PRIMARY, 20f))
                setOnClickListener { closeSettings() }
            },
            weightFirst = true
        ),
        section("Delivery apps", "Pick every app you deliver for. Orders come in from all of them."),
        grid(appChips.values.toList(), perRow = 3),
        section("Language", "What you say, and what the app says back."),
        grid(languageChips.values.toList(), perRow = 2),
        section("Voice strictness", "How closely what you say must match the commands."),
        *strictnessCards.values.toTypedArray()
    ).apply { visibility = View.GONE }

    private val backCallback: Any? =
        if (Build.VERSION.SDK_INT >= 33) OnBackInvokedCallback { closeSettings() } else null

    init {
        bar.layoutParams = LinearLayout.LayoutParams(-1, px(10)).apply { topMargin = px(8) }
        bar.progressDrawable = progressBar(PRIMARY)
        listOf(acceptButton, rejectButton).forEach { it.minHeight = px(76) }
        showShift(false)
        activity.setContentView(FrameLayout(activity).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(BG_TOP, BG_BOTTOM))
            // Keeps everything clear of the status and navigation bars.
            fitsSystemWindows = true
            addView(mainPage, FrameLayout.LayoutParams(-1, -1))
            addView(settingsPage, FrameLayout.LayoutParams(-1, -1))
        })
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 35) {
            activity.window.statusBarColor = BG_TOP
            activity.window.navigationBarColor = BG_BOTTOM
        }
    }

    // ── Used by MainActivity ──

    fun showMessage(text: String) { status.text = text }

    fun showHeard(text: String) { heard.text = text }

    fun showShift(on: Boolean) {
        shiftButton.text = if (on) "End shift" else "Start shift"
        shiftButton.background = touch(rounded(if (on) SURFACE_2 else PRIMARY, 18f))
        liveDot.background = oval(if (on) ACCEPT else MUTED)
    }

    /** Highlights the current choices on the settings page. */
    fun showSettings(language: Language, apps: Set<DeliveryApp>, strictness: Strictness) {
        appChips.forEach { (a, chip) -> select(chip, a in apps, a.color) }
        languageChips.forEach { (l, chip) -> select(chip, l == language, PRIMARY) }
        strictnessCards.forEach { (s, card) -> select(card, s == strictness, PRIMARY) }
        val only = apps.singleOrNull()
        appBadge.text = only?.label ?: "${apps.size} apps"
        appBadge.background = touch(rounded(only?.color ?: PRIMARY, 20f))
    }

    /** Text already built in the current language by MainActivity. */
    fun showScore(text: String) { score.text = text }

    /** detailsText is the localized order block; fee stays as the numeric amount. */
    fun showOrder(feeText: String, detailsText: String, app: DeliveryApp) {
        fee.text = feeText
        details.text = detailsText
        orderLabel.text = "${app.label.uppercase()} ORDER"
        orderLabel.setTextColor(app.color)
        val progress = bar.progress
        bar.progressDrawable = progressBar(app.color)
        bar.progress = progress
        setButtons(true)
    }

    /** countdownText is the localized "Ns to decide" line. */
    fun showTimeLeft(countdownText: String, leftMs: Long, totalMs: Long) {
        countdown.text = countdownText
        bar.progress = (leftMs * 1000 / totalMs).toInt()
    }

    fun clearOrder() {
        orderLabel.text = "NO ORDER YET"
        orderLabel.setTextColor(MUTED)
        fee.text = "–"
        details.text = "\n\n"
        countdown.text = ""
        heard.text = ""
        bar.progress = 0
        setButtons(false)
    }

    /** Returns true if the settings page was open and is now closed. */
    fun closeSettings(): Boolean {
        if (settingsPage.visibility != View.VISIBLE) return false
        settingsPage.visibility = View.GONE
        mainPage.visibility = View.VISIBLE
        if (Build.VERSION.SDK_INT >= 33) {
            activity.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(backCallback as OnBackInvokedCallback)
        }
        return true
    }

    // ── Settings page ──

    private fun openSettings() {
        if (settingsPage.visibility == View.VISIBLE) return
        mainPage.visibility = View.GONE
        settingsPage.visibility = View.VISIBLE
        if (Build.VERSION.SDK_INT >= 33) {
            activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback as OnBackInvokedCallback
            )
        }
    }

    private fun section(title: String, hint: String) = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, px(14), 0, 0)
        addView(text(13f, MUTED, bold = true).apply { text = title.uppercase(); letterSpacing = 0.12f })
        addView(text(14f, TEXT_SOFT).apply { text = hint; setPadding(0, px(4), 0, 0) })
    }

    private fun chip(label: String, action: () -> Unit) = text(16f, TEXT, bold = true).apply {
        text = label
        gravity = Gravity.CENTER
        setPadding(px(8), px(14), px(8), px(14))
        setOnClickListener { action() }
    }

    private fun option(s: Strictness, action: () -> Unit): View {
        val (title, about) = when (s) {
            Strictness.STRICT -> "Strict" to "Only the exact words, right after the wake word. Fewest wrong accepts."
            Strictness.NORMAL -> "Normal" to "Also understands common mishearings, like \"write a set\" for \"rider, accept\"."
            Strictness.RELAXED -> "Relaxed" to "Also accepts words one letter off. Best for noisy roads, but more mistakes."
        }
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(18), px(14), px(18), px(14))
            addView(text(17f, TEXT, bold = true).apply { text = title })
            addView(text(14f, TEXT_SOFT).apply { text = about; setPadding(0, px(4), 0, 0) })
            setOnClickListener { action() }
        }
    }

    private fun select(view: View, on: Boolean, color: Int) {
        view.background = touch(if (on) rounded(color, 16f) else rounded(SURFACE, 16f, BORDER))
    }

    // ── Building blocks ──

    private fun setButtons(on: Boolean) {
        listOf(acceptButton, rejectButton).forEach {
            it.isEnabled = on
            it.alpha = if (on) 1f else 0.35f
        }
    }

    private fun px(value: Int) = (value * dp).toInt()

    private fun text(size: Float, color: Int, bold: Boolean = false) = TextView(activity).apply {
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun button(label: String, color: Int, action: () -> Unit) = Button(activity).apply {
        text = label
        textSize = 19f
        isAllCaps = false
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        stateListAnimator = null
        background = touch(rounded(color, 18f))
        minHeight = px(60)
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radiusDp: Float, stroke: Int = 0) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusDp * dp
        if (stroke != 0) setStroke(px(1), stroke)
    }

    private fun oval(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun touch(background: Drawable) = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), background, null)

    private fun progressBar(color: Int) = LayerDrawable(
        arrayOf<Drawable>(rounded(TRACK, 5f), ClipDrawable(rounded(color, 5f), Gravity.START, ClipDrawable.HORIZONTAL))
    ).apply {
        setId(0, android.R.id.background)
        setId(1, android.R.id.progress)
    }

    /** A scrolling column of views with even spacing. */
    private fun page(vararg views: View) = ScrollView(activity).apply {
        isFillViewport = true
        addView(LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(16), px(20), px(20))
            views.forEach { addView(it, spaced()) }
        })
    }

    private fun card(vararg views: View) = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(20), px(16), px(20), px(18))
        background = rounded(SURFACE, 22f, BORDER)
        views.forEach { addView(it, LinearLayout.LayoutParams(-1, -2)) }
    }

    /**
     * Views side by side. equal: same widths. weightFirst: the first view takes the spare width.
     * gapDp: space between views.
     */
    private fun row(
        vararg views: View, equal: Boolean = false, weightFirst: Boolean = false,
        gapDp: Int = 12
    ) = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        views.forEachIndexed { i, v ->
            val params = (v.layoutParams as? LinearLayout.LayoutParams) ?: when {
                equal || (weightFirst && i == 0) -> LinearLayout.LayoutParams(0, -2, 1f)
                else -> LinearLayout.LayoutParams(-2, -2)
            }
            if (i > 0) params.leftMargin = px(gapDp)
            addView(v, params)
        }
    }

    private fun grid(views: List<View>, perRow: Int) = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        views.chunked(perRow).forEachIndexed { i, chunk ->
            val line = row(*chunk.toTypedArray(), equal = true, gapDp = 10)
            // Pad short last rows so every chip keeps the same width.
            repeat(perRow - chunk.size) { line.addView(View(activity), LinearLayout.LayoutParams(0, 0, 1f).apply { leftMargin = px(10) }) }
            addView(line, LinearLayout.LayoutParams(-1, -2).apply { if (i > 0) topMargin = px(10) })
        }
    }

    private fun spaced() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(14) }
}
