package com.example.ridervoice.ui

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.example.ridervoice.orders.Order

// JOB: everything the rider sees. Redesign this freely, but keep the functions
// marked "Used by MainActivity", because the rest of the app calls them.

class RiderScreen(
    private val activity: Activity,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onShift: () -> Unit,
    onReset: () -> Unit,
    onLanguage: () -> Unit
) {
    private val dp = activity.resources.displayMetrics.density

    private val status = label(22f, "#FFFFFF")
    private val fee = label(64f, "#7CF29A")
    private val details = label(22f, "#FFFFFF")
    private val countdown = label(20f, "#FFD166")
    private val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
    private val heard = label(16f, "#B8C4D6")
    private val score = label(14f, "#B8C4D6")
    private val acceptButton = button("Accept", "#1E8E4E", onAccept)
    private val rejectButton = button("Reject", "#B3403A", onReject)
    private val shiftButton = button("Start shift", "#2F6FDE", onShift)
    private val resetButton = button("Reset demo", "#46536A", onReset)
    private val languageButton = button("Language", "#46536A", onLanguage)

    init {
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            val pad = (20 * dp).toInt()
            setPadding(pad, pad, pad, pad)
            listOf(
                status, fee, details, countdown, bar, heard,
                row(rejectButton, acceptButton), row(resetButton, shiftButton),
                languageButton, score
            ).forEach { addView(it, LinearLayout.LayoutParams(-1, -2)) }
        }
        // The outer layout keeps everything clear of the status and navigation bars.
        activity.setContentView(LinearLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#101826"))
            fitsSystemWindows = true
            addView(content, LinearLayout.LayoutParams(-1, -1))
        })
    }

    // ── Used by MainActivity ──

    fun showMessage(text: String) { status.text = text }

    fun showHeard(text: String) { heard.text = text }

    fun showShift(on: Boolean) { shiftButton.text = if (on) "End shift" else "Start shift" }

    fun showLanguage(label: String) { languageButton.text = "Language: $label" }

    fun showScore(accepted: Int, rejected: Int, expired: Int, waiting: Int) {
        score.text = "Accepted $accepted   Rejected $rejected   Timed out $expired   Waiting $waiting"
    }

    fun showOrder(order: Order) {
        fee.text = order.fee
        details.text = "${order.platform} app\n${order.restaurant}\n${order.pickup} → ${order.dropoff}\n${order.km}"
        setButtons(true)
    }

    fun showTimeLeft(leftMs: Long, totalMs: Long) {
        countdown.text = "${(leftMs + 999) / 1000}s to decide"
        bar.progress = (leftMs * 1000 / totalMs).toInt()
    }

    fun clearOrder() {
        fee.text = "–"
        details.text = "\n\n\n"
        countdown.text = ""
        heard.text = ""
        bar.progress = 0
        setButtons(false)
    }

    // ── Building blocks ──

    private fun setButtons(on: Boolean) {
        listOf(acceptButton, rejectButton).forEach {
            it.isEnabled = on
            it.alpha = if (on) 1f else 0.35f
        }
    }

    private fun label(size: Float, color: String) = TextView(activity).apply {
        textSize = size
        setTextColor(Color.parseColor(color))
        gravity = Gravity.CENTER
        setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
    }

    private fun button(text: String, color: String, action: () -> Unit) = Button(activity).apply {
        this.text = text
        textSize = 18f
        setTextColor(Color.WHITE)
        background.setTint(Color.parseColor(color))
        minHeight = (64 * dp).toInt()
        setOnClickListener { action() }
    }

    private fun row(a: View, b: View) = LinearLayout(activity).apply {
        addView(a, LinearLayout.LayoutParams(0, -2, 1f))
        addView(b, LinearLayout.LayoutParams(0, -2, 1f))
    }
}
