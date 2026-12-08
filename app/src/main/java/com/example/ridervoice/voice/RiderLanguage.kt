package com.example.ridervoice.voice

import java.util.Locale

enum class RiderLanguage(
    val label: String,
    val localeTags: List<String>,
    val example: String,
    val listeningPrompt: String,
    val clarification: String,
    val accepted: String,
    val rejected: String,
    val expired: String
) {
    ENGLISH(
        "English", listOf("en-SG", "en-US"), "Rider, accept",
        "Accept or reject?", "Please say accept, reject, or repeat.",
        "Order accepted.", "Order skipped.", "Time is up. Order skipped."
    ),
    MANDARIN(
        "中文（普通话）", listOf("zh-CN", "zh-TW"), "骑手，接单",
        "接单还是拒单？", "请说接单、拒单或再说一遍。",
        "已接单。", "已跳过订单。", "时间到了，已跳过订单。"
    ),
    MALAY(
        "Bahasa Melayu", listOf("ms-MY", "ms-SG"), "Rider, terima",
        "Terima atau tolak?", "Sila sebut terima, tolak atau ulang.",
        "Pesanan diterima.", "Pesanan dilangkau.", "Masa tamat. Pesanan dilangkau."
    ),
    TAMIL(
        "தமிழ்", listOf("ta-IN", "ta-SG"), "ஓட்டுநர், ஏற்று",
        "ஏற்கவா, நிராகரிக்கவா?", "ஏற்று, நிராகரி அல்லது மீண்டும் சொல் என்று சொல்லுங்கள்.",
        "ஆர்டர் ஏற்கப்பட்டது.", "ஆர்டர் தவிர்க்கப்பட்டது.", "நேரம் முடிந்தது. ஆர்டர் தவிர்க்கப்பட்டது."
    );

    fun announce(platform: String, feeCents: Int, distanceM: Int, pickup: String, dropoff: String): String {
        val dollars = feeCents / 100
        val cents = feeCents % 100
        val distance = String.format(Locale.US, "%.1f", distanceM / 1000.0)
        return when (this) {
            ENGLISH -> {
                val fee = if (cents == 0) "$dollars dollars" else "$dollars dollars and $cents cents"
                "$platform order. $fee. $distance kilometres. $pickup to $dropoff."
            }
            MANDARIN -> {
                val fee = if (cents == 0) "${dollars}新元" else "${dollars}新元${cents}分"
                "$platform 的订单。配送费 $fee，距离 $distance 公里。从 $pickup 到 $dropoff。"
            }
            MALAY -> {
                val fee = if (cents == 0) "$dollars dolar" else "$dollars dolar dan $cents sen"
                "Pesanan $platform. Bayaran $fee. Jarak $distance kilometer. Dari $pickup ke $dropoff."
            }
            TAMIL -> {
                val fee = if (cents == 0) "$dollars டாலர்" else "$dollars டாலர் $cents சென்ட்"
                "$platform ஆர்டர். கட்டணம் $fee. தூரம் $distance கிலோமீட்டர். $pickup இலிருந்து $dropoff வரை."
            }
        }
    }
}
