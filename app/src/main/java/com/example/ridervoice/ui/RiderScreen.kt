package com.example.ridervoice.ui

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.ridervoice.orders.Order
import com.example.ridervoice.orders.OrderTotals
import com.example.ridervoice.orders.formatCents
import com.example.ridervoice.voice.RiderLanguage
import com.example.ridervoice.voice.VoiceStatus

class RiderScreen(
    private val activity: Activity,
    initialLanguage: RiderLanguage,
    onLanguage: (RiderLanguage) -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onShift: () -> Unit,
    onReset: () -> Unit
) {
    private val ink = Color.rgb(236, 245, 244)
    private val muted = Color.rgb(177, 199, 196)
    private val accent = Color.rgb(140, 245, 185)
    private val panel = Color.rgb(24, 43, 47)
    private val surface = Color.rgb(13, 27, 31)

    private var listeningInstruction: String? = null
    private var recognitionBlocked = false

    private val status = label(22f, ink, bold = true).apply {
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val hint = label(16f, muted)
    private val fee = label(44f, accent, bold = true)
    private val distance = label(19f, ink, bold = true)
    private val source = label(16f, muted)
    private val pickup = label(20f, ink, bold = true)
    private val dropoff = label(20f, ink, bold = true)
    private val countdown = label(19f, accent, bold = true)
    private val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 1000
        progressTintList = ColorStateList.valueOf(accent)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val voiceStatus = label(14f, muted)
    private val voiceNotice = label(15f, ink)
    private val earnings = label(24f, accent, bold = true)
    private val score = label(15f, muted)
    private val acceptButton = button("Accept", Color.rgb(28, 108, 69), onAccept)
    private val rejectButton = button("Reject", Color.rgb(119, 46, 45), onReject)
    private val shiftButton = button("Start shift", Color.rgb(38, 83, 95), onShift)
    private val resetButton = button("Reset demo", Color.rgb(50, 66, 70), onReset)
    private val orderCard = column().apply {
        background = rounded(panel)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        val config = activity.resources.configuration
        val stackedPrice = config.fontScale >= 1.5f && config.screenWidthDp <= 360
        if (stackedPrice) {
            add(fee)
            addView(pair(distance, countdown))
        } else {
            addView(valueRow(fee, distance))
            add(countdown, 6)
        }
        add(pickup, 12)
        add(dropoff, 5)
        add(source, 8)
        add(bar, 4)
    }

    init {
        val languagePicker = Spinner(activity, Spinner.MODE_DROPDOWN).apply {
            id = View.generateViewId()
            val languages = RiderLanguage.entries
            adapter = ArrayAdapter(
                activity, android.R.layout.simple_spinner_item, languages.map { it.label }
            ).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            minimumHeight = dp(52)
            setSelection(languages.indexOf(initialLanguage))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                    onLanguage(languages[position])
                }

                override fun onNothingSelected(parent: AdapterView<*>) = Unit
            }
        }

        val content = column().apply {
            setPadding(dp(18), dp(12), dp(18), dp(18))
            add(label(18f, accent, bold = true).apply { text = "Rider Voice" })
            add(status, 10)
            add(orderCard, 12)
            add(hint, 8)
            add(label(16f, ink, bold = true).apply {
                text = "Voice language"
                labelFor = languagePicker.id
            }, 14)
            add(languagePicker)
            add(voiceStatus)
            add(voiceNotice, 4)
            add(pair(resetButton, shiftButton), 10)
            add(earnings, 14)
            add(score, 4)
        }
        val scroll = ScrollView(activity).apply {
            isFillViewport = true
            clipToPadding = false
            addView(content)
        }
        val decisions = pair(rejectButton, acceptButton).apply {
            setBackgroundColor(surface)
            setPadding(dp(18), dp(4), dp(18), dp(8))
        }
        val root = column().apply {
            setBackgroundColor(surface)
            addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            add(decisions)
        }
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        activity.setContentView(root)
        ViewCompat.requestApplyInsets(root)
    }

    fun showMessage(text: String, instruction: String = "") {
        listeningInstruction = null
        renderMessage(text, instruction)
    }

    fun showListening(instruction: String) {
        listeningInstruction = instruction
        renderListening()
    }

    private fun renderListening() {
        val instruction = listeningInstruction ?: return
        if (recognitionBlocked) renderMessage("Voice input unavailable", "")
        else renderMessage("Listening", instruction)
    }

    private fun renderMessage(text: String, instruction: String) {
        if (status.text.toString() != text) status.text = text
        hint.text = instruction
        hint.visibility = if (instruction.isEmpty()) View.GONE else View.VISIBLE
    }

    fun showVoice(status: VoiceStatus, microphoneAllowed: Boolean) {
        recognitionBlocked = status.recognitionBlocked
        renderListening()
        val listening = when {
            !microphoneAllowed -> "Microphone off"
            recognitionBlocked -> "Mic unavailable"
            status.recognitionTag != null -> "Mic ${status.recognitionTag}"
            else -> "Mic on standby"
        }
        val speaking = status.speechTag?.let { "Speech $it" } ?: "Speech unavailable"
        voiceStatus.text = "$listening · $speaking"
        voiceNotice.text = status.notice.orEmpty()
        voiceNotice.visibility = if (status.notice == null) View.GONE else View.VISIBLE
    }

    fun showShift(on: Boolean) {
        shiftButton.text = if (on) "End shift" else "Start shift"
    }

    fun showScore(totals: OrderTotals) {
        earnings.text = "Earned ${formatCents(totals.earnedCents)}"
        score.text = "Accepted ${totals.accepted} · Rejected ${totals.rejected}\n" +
            "Timed out ${totals.expired} · Pending ${totals.pending}"
    }

    fun showOrder(order: Order) {
        orderCard.visibility = View.VISIBLE
        fee.text = order.fee
        distance.text = order.km
        source.text = "${order.platform} · ${order.restaurant}"
        pickup.text = "Pickup  ${order.pickup}"
        dropoff.text = "Drop-off  ${order.dropoff}"
        countdown.text = "Timer starts after audio"
        bar.progress = 0
        setButtons(true)
    }

    fun showTimeLeft(leftMs: Long, totalMs: Long) {
        val text = "${(leftMs + 999) / 1000}s to decide"
        if (countdown.text.toString() != text) {
            countdown.text = text
            bar.progress = (leftMs * 1000 / totalMs).toInt()
        }
    }

    fun clearOrder() {
        orderCard.visibility = View.GONE
        setButtons(false)
    }

    private fun setButtons(on: Boolean) {
        listOf(acceptButton, rejectButton).forEach {
            it.isEnabled = on
            it.alpha = if (on) 1f else 0.45f
        }
    }

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density + 0.5f).toInt()

    private fun label(size: Float, color: Int, bold: Boolean = false) = TextView(activity).apply {
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(16).toFloat()
    }

    private fun button(text: String, color: Int, action: () -> Unit) = Button(activity).apply {
        this.text = text
        isAllCaps = false
        textSize = 18f
        setTextColor(Color.WHITE)
        backgroundTintList = ColorStateList.valueOf(color)
        minHeight = dp(56)
        setOnClickListener { action() }
    }

    private fun column() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    private fun LinearLayout.add(view: View, top: Int = 0) {
        addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(top) })
    }

    private fun valueRow(first: View, second: View) = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(first, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        addView(second, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
    }

    private fun pair(first: View, second: View) = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(first, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(5) })
        addView(second, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = dp(5) })
    }
}
