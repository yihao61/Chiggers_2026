package com.example.ridervoice.ai

import com.example.ridervoice.voice.RiderLanguage
import java.util.Locale

enum class Strictness { STRICT, NORMAL, RELAXED }

enum class Command {
    ACCEPT, REJECT, REPEAT, STATUS, HELP, DIRECTIONS, PAUSE, RESUME, END_SHIFT,
    PICKED_UP, DELIVERED, CONFIRM_DELIVERY, CANCEL, WAKE_ONLY, UNCLEAR, NONE
}

data class SentenceCandidate(val text: String, val language: RiderLanguage, val intent: Command)

/**
 * freeText holds what the rider said after the wake word when no local phrase matched it.
 * Speech that wasn't addressed to the app never gets a freeText, so it never reaches the AI.
 */
data class SpeechDecision(
    val command: Command,
    val sentence: SentenceCandidate? = null,
    val freeText: String? = null,
    /** The delivery platform named in the command ("Grab", "Foodpanda", "Deliveroo"), if any. */
    val platform: String? = null
)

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
                "i'll accept", "i'll accept the order", "i will accept", "i will accept the order",
                "accept order", "accept this order", "accept this one", "take this order", "take this one",
                "i'll take it", "i will take it"
            ),
            setOf(
                "reject", "reject it", "reject the order", "skip", "decline", "no", "don't accept", "dont accept",
                "reject order", "reject this order", "reject this one", "skip it", "skip this order", "skip this one",
                "next", "next one", "pass", "don't want", "dont want", "too far", "this one too far"
            ),
            setOf(
                "repeat", "repeat it", "repeat the order", "again", "say again",
                "repeat order", "repeat that", "say that again", "say it again", "can you repeat", "can you repeat that"
            ),
            listOf("um", "uh", "well", "ok", "okay", "yeah", "yep", "yup", "yap", "alright"),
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

    // Spoken or misheard platform names mapped to the canonical DeliveryApp label.
    // Lets the rider say which delivery a command is about: "Rider, Grab delivered".
    private val platformNames: Map<String, String> = mapOf(
        "grab" to "Grab", "grap" to "Grab", "crab" to "Grab", "grab food" to "Grab", "grabfood" to "Grab",
        "foodpanda" to "Foodpanda", "food panda" to "Foodpanda", "panda" to "Foodpanda", "fuudpanda" to "Foodpanda",
        "foot panda" to "Foodpanda", "food pander" to "Foodpanda", "food banda" to "Foodpanda",
        "deliveroo" to "Deliveroo", "deliver roo" to "Deliveroo", "deliveroos" to "Deliveroo",
        "deliveru" to "Deliveroo", "delivaroo" to "Deliveroo", "delivery roo" to "Deliveroo"
    )

    // Add more ways to say each command here. A phrase must match the whole command after "Rider".
    private val englishOperations = mapOf(
        Command.STATUS to listOf("status"),
        Command.HELP to listOf("help"),
        Command.DIRECTIONS to listOf(
            "directions", "direction", "open maps", "open map", "open the map", "map", "maps", "show map",
            "show me the map", "navigate", "navigation", "start navigation", "where do i go", "where am i going",
            "give me directions", "give me the directions", "get directions", "show directions", "show me directions",
            "show me the directions", "show me the way", "take me there", "how do i get there", "open google maps"
        ),
        Command.PAUSE to listOf("pause offers", "pause", "pause orders"),
        Command.RESUME to listOf("resume", "resume offers", "resume orders"),
        Command.END_SHIFT to listOf("end shift", "end my shift"),
        Command.PICKED_UP to listOf(
            "picked up", "order picked up", "pick up", "pickup", "picked it up", "i picked it up", "i've picked it up",
            "picked up the order", "i picked up the order", "i've picked up the order", "picked up the food",
            "order has been picked up", "the order has been picked up", "order is picked up", "food picked up",
            "collected", "order collected", "food collected", "i've collected it", "got the order", "got the food",
            "i got the order", "i got the food", "i've got the order", "i've got the food"
        ),
        Command.DELIVERED to listOf(
            "delivered", "deliver", "delivers", "delivery", "delivered it", "i delivered it", "i've delivered it",
            "order delivered", "food delivered", "delivered the order", "i've delivered the order",
            "order has been delivered", "the order has been delivered", "order is delivered",
            "delivery done", "delivery complete", "delivery completed",
            "dropped off", "drop off", "dropped it off", "i dropped it off", "i've dropped it off", "order dropped off"
        ),
        Command.CONFIRM_DELIVERY to listOf("confirm delivery", "confirm", "confirmed", "yes confirm"),
        Command.CANCEL to listOf("cancel")
    ).flatMap { (command, phrases) -> phrases.map { it to command } }.toMap()

    private val englishEndings = listOf(" already", " liao", " lah", " la", " leh", " thanks", " thank you")

    private val operations = mapOf(
        RiderLanguage.ENGLISH to englishOperations,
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

    private val negativeWords = setOf(
        "no", "not", "never", "cannot", "dont", "cant", "wont", "didnt", "havent", "wait", "stop", "actually",
        "jangan", "tak", "tidak", "bukan", "belum", "tunggu",
        "vendam", "illai", "வேண்டாம்", "வேணாம்", "இல்லை", "இன்னும்"
    )

    /** True if the sentence might be saying no, not yet or wait. */
    fun soundsNegative(text: String): Boolean {
        val lower = text.lowercase(Locale.ROOT).replace('’', '\'')
        return lower.any { it in "不别別没沒未等" } ||
                words.findAll(lower).any { it.value in negativeWords || it.value.endsWith("n't") }
    }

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
        if (primary.command == Command.NONE || primary.command == Command.WAKE_ONLY) return primary
        if (primary.command == Command.UNCLEAR && primary.sentence == null) return primary
        val disagree = options.drop(1).any {
            val alternative = interpret(it, awake, language, strictness)
            when {
                strictness == Strictness.STRICT ->
                    alternative.command != primary.command || alternative.sentence?.intent != primary.sentence?.intent ||
                        alternative.platform != primary.platform
                // The phone's other guesses often mishear "Rider". Those guesses say nothing about the command.
                alternative.command == Command.NONE || alternative.command == Command.WAKE_ONLY -> false
                primary.sentence != null -> alternative.sentence?.intent != primary.sentence.intent
                alternative.command == Command.UNCLEAR -> alternative.sentence != null || soundsNegative(it)
                else -> alternative.command != primary.command || alternative.platform != primary.platform
            }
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

        val wake = if (english && allowAliases) phrases.wake + englishWakeAliases else phrases.wake
        val afterWake = removePrefix(addressed, wake, separator)
            ?: if (strictness == Strictness.RELAXED) removeApproximateWake(addressed, wake, separator) else null
        if (afterWake == null && !awake) return ignored
        val body = afterWake ?: utterance
        if (body.isEmpty()) return SpeechDecision(Command.WAKE_ONLY)

        // "Rider, Grab delivered" names which delivery the command is about. Strip the platform
        // from the front and remember it; the rest is matched as a normal command. If nothing
        // sensible follows the platform, keep the original text so ordinary phrases still work.
        val (platform, afterPlatform) = stripPlatform(body, separator)

        decideFrom(afterPlatform, phrases, language, allowAliases, strictness, afterWake, platform)
            ?.let { return it }
        if (platform == null) {
            val (trailingPlatform, commandText) = stripTrailingPlatform(body, separator)
            if (trailingPlatform != null) {
                decideFrom(commandText, phrases, language, allowAliases, strictness, afterWake, trailingPlatform)
                    ?.let { return it }
                return unclear
            }
        }
        if (platform != null) {
            // Platform named but command unclear (e.g. "Rider, Grab"): try the original body too.
            return unclear
        }
        return when {
            strictness == Strictness.STRICT -> if (afterWake != null) unclear else ignored
            afterWake != null -> SpeechDecision(Command.UNCLEAR, freeText = body)
            else -> SpeechDecision(Command.NONE, freeText = body)
        }
    }

    /** Matches a command (with optional filler/ending trimming) in [body]; null if none matched. */
    private fun decideFrom(
        body: String, phrases: Phrases, language: RiderLanguage, allowAliases: Boolean,
        strictness: Strictness, afterWake: String?, platform: String?
    ): SpeechDecision? {
        if (body.isEmpty()) return null
        val separator = if (language == RiderLanguage.MANDARIN) "" else " "
        val english = language == RiderLanguage.ENGLISH
        val polite = when (language) {
            RiderLanguage.ENGLISH -> body.removePrefix("please ").removeSuffix(" please")
            RiderLanguage.MANDARIN -> body.removePrefix("请").removePrefix("請")
            RiderLanguage.MALAY -> body.removePrefix("sila ").removePrefix("tolong ")
            RiderLanguage.TAMIL -> body.removePrefix("தயவுசெய்து ")
        }
        matchCommand(polite, phrases, language, allowAliases)?.let { return SpeechDecision(it, platform = platform) }
        if (strictness == Strictness.STRICT) return null

        // "Yap, order picked up already" means the same as "order picked up".
        var casual = removePrefix(polite, phrases.fillers, separator)?.ifEmpty { null } ?: polite
        if (english) englishEndings.firstOrNull { casual.endsWith(it) }?.let { casual = casual.removeSuffix(it) }
        if (casual != polite) matchCommand(casual, phrases, language, allowAliases)
            ?.let { return SpeechDecision(it, platform = platform) }

        // An indirect accept/reject/repeat sentence only makes sense without a platform prefix.
        if (platform == null) {
            val sentence = removePrefix(body, phrases.fillers, separator) ?: body
            phrases.indirect[sentence]?.let {
                return SpeechDecision(Command.UNCLEAR, SentenceCandidate(body, language, it))
            }
        }
        return null
    }

    /** Pulls a leading platform name off the command body. Returns the canonical label and the rest. */
    private fun stripPlatform(body: String, separator: String): Pair<String?, String> {
        // Longest names first so "grab food" wins over "grab", "food panda" over "panda".
        for ((spoken, label) in platformNames.entries.sortedByDescending { it.key.length }) {
            val name = if (separator.isEmpty()) spoken.replace(" ", "") else spoken
            val rest = when {
                body == name -> ""
                separator.isNotEmpty() && body.startsWith("$spoken$separator") -> body.removePrefix("$spoken$separator")
                separator.isEmpty() && body.startsWith(name) -> body.removePrefix(name)
                else -> continue
            }
            return label to rest
        }
        return null to body
    }

    private fun stripTrailingPlatform(body: String, separator: String): Pair<String?, String> {
        for ((spoken, label) in platformNames.entries.sortedByDescending { it.key.length }) {
            val suffix = separator + if (separator.isEmpty()) spoken.replace(" ", "") else spoken
            if (body.length > suffix.length && body.endsWith(suffix)) {
                return label to body.removeSuffix(suffix)
            }
        }
        return null to body
    }

    private fun matchCommand(
        text: String, phrases: Phrases, language: RiderLanguage, allowAliases: Boolean
    ): Command? = operations.getValue(language)[text] ?: when {
        language == RiderLanguage.ENGLISH && allowAliases && text in setOf("except", "write a set") -> Command.ACCEPT
        text in phrases.accept -> Command.ACCEPT
        text in phrases.reject -> Command.REJECT
        text in phrases.repeat -> Command.REPEAT
        else -> null
    }

    // Relax only the wake word, in any language. Every decision still requires a full command
    // match, so a near-miss trigger never becomes a decision on its own.
    private fun removeApproximateWake(text: String, wake: List<String>, separator: String): String? {
        latinApproximateWake(text, wake, separator)?.let { return it }
        if (separator.isEmpty()) nativeApproximateWake(text, wake)?.let { return it }
        return null
    }

    // Space-separated scripts (English, Malay, romanised Tamil): fuzzy-match the first word
    // against Latin wake words of length >= 5, then return the rest of the sentence.
    private fun latinApproximateWake(text: String, wake: List<String>, separator: String): String? {
        if (separator.isEmpty()) return null
        val first = text.substringBefore(separator)
        if (first.length < 5 || first.any { it !in 'a'..'z' }) return null
        val latinWake = wake.filter { it.length >= 5 && it.all { char -> char in 'a'..'z' } }
        return if (latinWake.any { oneEditApart(it, first) }) text.substringAfter(separator, "") else null
    }

    // No-separator scripts (Mandarin): the wake word sits at the very start with nothing between
    // it and the command. Tolerate a single changed character in the native wake word, then take
    // the remainder as the command body. Restricted to wake words of length >= 2 to stay safe.
    private fun nativeApproximateWake(text: String, wake: List<String>): String? {
        for (word in wake.filter { it.length >= 2 && it.none { char -> char in 'a'..'z' } }) {
            if (text.length < word.length) continue
            val head = text.substring(0, word.length)
            if (head != word && oneEditApart(word, head)) return text.substring(word.length)
        }
        return null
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