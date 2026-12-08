package com.example.ridervoice.ai

import com.example.ridervoice.voice.RiderLanguage
import java.util.Locale

enum class Strictness { STRICT, NORMAL, RELAXED }

enum class Command {
    ACCEPT, REJECT, REPEAT, STATUS, HELP, DIRECTIONS, PAUSE, RESUME, END_SHIFT,
    PICKED_UP, DELIVERED, CONFIRM_DELIVERY, CANCEL, WAKE_ONLY, UNCLEAR, NONE
}

data class SentenceCandidate(val text: String, val language: RiderLanguage, val intent: Command)

data class SpeechDecision(val command: Command, val sentence: SentenceCandidate? = null)

object CommandParser {
    private data class Phrases(
        val wake: List<String>,
        val introductions: List<String>,
        val accept: Set<String>,
        val reject: Set<String>,
        val repeat: Set<String>,
        val fillers: List<String>,
        val indirect: Map<String, Command>
    )

    private val vocabularies = mapOf(
        RiderLanguage.ENGLISH to Phrases(
            listOf("rider"), listOf("hey", "ok", "okay"),
            setOf(
                "accept", "accept it", "accept the order", "yes", "take it", "take the order",
                "i'll accept", "i'll accept the order", "i will accept", "i will accept the order"
            ),
            setOf("reject", "reject it", "reject the order", "skip", "decline", "no", "don't accept", "dont accept"),
            setOf("repeat", "repeat it", "repeat the order", "again", "say again"),
            listOf("um", "uh", "well"),
            mapOf(
                "i'd like to accept this order" to Command.ACCEPT,
                "i want to take this order" to Command.ACCEPT,
                "could you accept this order for me" to Command.ACCEPT,
                "this one quite far leh next one please" to Command.REJECT,
                "i'd rather skip this order" to Command.REJECT,
                "could you read the order again" to Command.REPEAT
            )
        ),
        RiderLanguage.MANDARIN to Phrases(
            listOf("小骑手", "小騎手", "骑手", "騎手", "司机", "司機", "rider"), listOf("嗨"),
            setOf("接单", "接單", "接受订单", "接受訂單", "确认接单", "確認接單"),
            setOf("拒单", "拒單", "拒绝", "拒絕", "跳过", "跳過", "不要", "不要接单", "不要接單"),
            setOf("重复", "重複", "再说一遍", "再說一遍", "再念一遍"),
            listOf("嗯", "呃"),
            mapOf(
                "我想接这个订单" to Command.ACCEPT,
                "我想接這個訂單" to Command.ACCEPT,
                "这单太远了换下一单吧" to Command.REJECT,
                "這單太遠了換下一單吧" to Command.REJECT,
                "可以再念一遍订单吗" to Command.REPEAT,
                "可以再念一遍訂單嗎" to Command.REPEAT
            )
        ),
        RiderLanguage.MALAY to Phrases(
            listOf("rider", "penunggang", "pemandu"), listOf("hai", "hei"),
            setOf("terima", "terima pesanan", "terima tempahan", "ambil pesanan ini"),
            setOf("tolak", "tolak pesanan", "langkau", "jangan terima"),
            setOf("ulang", "ulang pesanan", "baca semula"),
            listOf("erm", "emm"),
            mapOf(
                "saya mahu menerima pesanan ini" to Command.ACCEPT,
                "pesanan ini terlalu jauh pilih yang seterusnya" to Command.REJECT,
                "boleh bacakan butiran pesanan sekali lagi" to Command.REPEAT
            )
        ),
        RiderLanguage.TAMIL to Phrases(
            listOf("ஓட்டுநர்", "டிரைவர்", "rider", "driver", "ottunar"), listOf("ஹே"),
            setOf("ஏற்று", "ஆர்டரை ஏற்று", "எடு", "ஏத்துக்க", "etru", "sari", "edu"),
            setOf("நிராகரி", "தவிர்", "வேண்டாம்", "வேணாம்", "vendam"),
            setOf("மீண்டும்", "திரும்ப", "மீண்டும் சொல்", "meendum", "thirumba"),
            listOf("ம்"),
            mapOf(
                "இந்த ஆர்டரை ஏற்க விரும்புகிறேன்" to Command.ACCEPT,
                "இந்த ஆர்டரைத் தவிர்க்க விரும்புகிறேன்" to Command.REJECT,
                "ஆர்டரை மீண்டும் சொல்ல முடியுமா" to Command.REPEAT
            )
        )
    )

    private val englishWakeAliases = listOf("ryder", "writer", "raider", "rhida", "rida")
    private val operations = mapOf(
        RiderLanguage.ENGLISH to mapOf(
            "status" to Command.STATUS, "help" to Command.HELP,
            "directions" to Command.DIRECTIONS, "open maps" to Command.DIRECTIONS,
            "pause offers" to Command.PAUSE, "resume" to Command.RESUME, "resume offers" to Command.RESUME,
            "end shift" to Command.END_SHIFT, "picked up" to Command.PICKED_UP,
            "order picked up" to Command.PICKED_UP, "delivered" to Command.DELIVERED,
            "confirm delivery" to Command.CONFIRM_DELIVERY, "cancel" to Command.CANCEL
        ),
        RiderLanguage.MANDARIN to mapOf(
            "查看状态" to Command.STATUS, "查看狀態" to Command.STATUS, "帮助" to Command.HELP,
            "幫助" to Command.HELP, "导航" to Command.DIRECTIONS, "導航" to Command.DIRECTIONS,
            "暂停接单" to Command.PAUSE, "暫停接單" to Command.PAUSE,
            "继续接单" to Command.RESUME, "繼續接單" to Command.RESUME,
            "结束班次" to Command.END_SHIFT, "結束班次" to Command.END_SHIFT,
            "已取餐" to Command.PICKED_UP, "已送达" to Command.DELIVERED, "已送達" to Command.DELIVERED,
            "确认送达" to Command.CONFIRM_DELIVERY, "確認送達" to Command.CONFIRM_DELIVERY,
            "取消" to Command.CANCEL
        ),
        RiderLanguage.MALAY to mapOf(
            "status" to Command.STATUS, "bantuan" to Command.HELP,
            "arah" to Command.DIRECTIONS, "buka peta" to Command.DIRECTIONS,
            "jeda pesanan" to Command.PAUSE, "sambung" to Command.RESUME,
            "tamat syif" to Command.END_SHIFT, "sudah ambil" to Command.PICKED_UP,
            "sudah hantar" to Command.DELIVERED, "sahkan penghantaran" to Command.CONFIRM_DELIVERY,
            "batal" to Command.CANCEL
        ),
        RiderLanguage.TAMIL to mapOf(
            "நிலை" to Command.STATUS, "உதவி" to Command.HELP, "வழி" to Command.DIRECTIONS,
            "ஆர்டர்களை நிறுத்து" to Command.PAUSE, "தொடரவும்" to Command.RESUME,
            "ஷிப்டை முடி" to Command.END_SHIFT, "எடுத்துவிட்டேன்" to Command.PICKED_UP,
            "கொடுத்துவிட்டேன்" to Command.DELIVERED, "விநியோகத்தை உறுதிசெய்" to Command.CONFIRM_DELIVERY,
            "ரத்து செய்" to Command.CANCEL
        )
    )

    private val words = Regex("[\\p{L}\\p{M}\\p{N}]+(?:'[\\p{L}\\p{M}\\p{N}]+)*")
    private val ignored = SpeechDecision(Command.NONE)
    private val unclear = SpeechDecision(Command.UNCLEAR)

    fun parse(
        text: String, awake: Boolean, language: RiderLanguage = RiderLanguage.ENGLISH,
        strictness: Strictness = Strictness.NORMAL
    ): Command = interpret(text, awake, language, strictness).command

    fun parseAlternatives(options: List<String>, awake: Boolean, language: RiderLanguage = RiderLanguage.ENGLISH): Command =
        resolve(options, awake, language).command

    fun resolve(
        options: List<String>, awake: Boolean, language: RiderLanguage, strictness: Strictness = Strictness.NORMAL
    ): SpeechDecision {
        val primary = interpret(options.firstOrNull().orEmpty(), awake, language, strictness)
        if (primary == ignored) return ignored
        val disagree = options.drop(1).any {
            val alternative = interpret(it, awake, language, strictness)
            alternative.command != primary.command || alternative.sentence?.intent != primary.sentence?.intent
        }
        return if (disagree) unclear else primary
    }

    private fun interpret(text: String, awake: Boolean, language: RiderLanguage, strictness: Strictness): SpeechDecision {
        val phrases = vocabularies.getValue(language)
        val separator = if (language == RiderLanguage.MANDARIN) "" else " "
        val utterance = words.findAll(text.lowercase(Locale.ROOT).replace('’', '\''))
            .joinToString(separator) { it.value }
        if (utterance.isEmpty()) return ignored

        val addressed = removePrefix(utterance, phrases.introductions, separator) ?: utterance
        val english = language == RiderLanguage.ENGLISH
        val allowAliases = strictness != Strictness.STRICT
        if (english && allowAliases && addressed == "write a set") return SpeechDecision(Command.ACCEPT)

        val wake = if (english && allowAliases) phrases.wake + englishWakeAliases else phrases.wake
        val afterWake = removePrefix(addressed, wake, separator)
            ?: if (strictness == Strictness.RELAXED) removeApproximateWake(addressed, phrases.wake) else null
        if (afterWake == null && !awake) return ignored
        val body = afterWake ?: utterance
        if (body.isEmpty()) return SpeechDecision(Command.WAKE_ONLY)

        val command = when (language) {
            RiderLanguage.ENGLISH -> body.removePrefix("please ").removeSuffix(" please")
            RiderLanguage.MANDARIN -> body.removePrefix("请").removePrefix("請")
            RiderLanguage.MALAY -> body.removePrefix("sila ").removePrefix("tolong ")
            RiderLanguage.TAMIL -> body.removePrefix("தயவுசெய்து ")
        }
        operations.getValue(language)[command]?.let { return SpeechDecision(it) }
        if (english && allowAliases && command == "except") return SpeechDecision(Command.ACCEPT)
        return when (command) {
            in phrases.accept -> SpeechDecision(Command.ACCEPT)
            in phrases.reject -> SpeechDecision(Command.REJECT)
            in phrases.repeat -> SpeechDecision(Command.REPEAT)
            else -> {
                val sentence = removePrefix(body, phrases.fillers, separator) ?: body
                val intent = if (strictness == Strictness.STRICT) null else phrases.indirect[sentence]
                when {
                    intent != null -> SpeechDecision(Command.UNCLEAR, SentenceCandidate(body, language, intent))
                    afterWake != null -> unclear
                    else -> ignored
                }
            }
        }
    }

    // Relax only the wake word. Every decision still requires a full command match.
    private fun removeApproximateWake(text: String, wake: List<String>): String? {
        val first = text.substringBefore(' ')
        if (first.length < 5 || first.any { it !in 'a'..'z' }) return null
        return if (wake.any { it.length >= 5 && it.all { char -> char in 'a'..'z' } && oneEditApart(it, first) }) {
            text.substringAfter(' ', "")
        } else null
    }

    private fun oneEditApart(expected: String, heard: String): Boolean {
        if (expected == heard || kotlin.math.abs(expected.length - heard.length) > 1) return false
        val (shorter, longer) = if (expected.length <= heard.length) expected to heard else heard to expected
        val difference = shorter.indices.firstOrNull { shorter[it] != longer[it] } ?: shorter.length
        return shorter.drop(difference + if (shorter.length == longer.length) 1 else 0) == longer.drop(difference + 1)
    }

    private fun removePrefix(text: String, prefixes: List<String>, separator: String): String? {
        val prefix = prefixes.firstOrNull { text == it || text.startsWith(it + separator) } ?: return null
        return text.removePrefix(prefix).removePrefix(separator)
    }
}
