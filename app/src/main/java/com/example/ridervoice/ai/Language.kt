package com.example.ridervoice.ai

// JOB: the trigger and command words for each language the rider can switch to.
//
// Why words, not just translations: the phone's speech recognition often mishears
// short commands, so each list includes common wrong guesses too (for example the
// phone writing "except" when the rider said "accept"). CommandParser matches against
// these lists, so adding a mishearing here instantly makes it understood.
//
// Matching is on lowercased, punctuation-stripped words (see CommandParser), so every
// entry here must be lowercase with no punctuation. For languages the phone transcribes
// in Latin letters (Malay, and romanised Mandarin/Tamil that recognisers often return),
// keep plain ASCII. Native-script forms are included as well so either transcription works.

/**
 * Everything the app says aloud or shows on screen, in one language. Kept here, next to that
 * language's words, so switching language changes the subtitles and the spoken sentences too,
 * each with the right grammar. Place and platform names stay as-is: they are proper nouns.
 *
 * The order sentence/details are built from parts so numbers and names slot in correctly:
 * @param orderSpoken   reads the order aloud. Args: platform, dollars text, distance text, route.
 * @param orderDetails  the on-screen order block. Args: platform, restaurant, route, distance.
 * @param route         joins two places, e.g. "Bedok to Tampines". Args: pickup, dropoff.
 * @param dollars       money read aloud. Args: whole dollars, cents (cents is "" when none).
 * @param distance      distance read aloud and shown. Args: value with one decimal.
 */
data class Phrases(
    val orderSpoken: (String, String, String, String) -> String,
    val orderDetails: (String, String, String, String) -> String,
    val route: (String, String) -> String,
    val dollars: (Int, Int) -> String,
    val distance: (String) -> String,
    // Fixed lines. The ones passed to the voice must read naturally in this language.
    val tapStart: String,
    val waitingForOrders: String,
    val newOrder: String,
    val accepted: String,
    val skipped: String,
    val timedOut: String,
    val sayCommand: String,
    val thinking: String,
    val yesWhich: String,
    val askAgain: String,
    val noMoreOrders: String,
    val demoReset: String,
    val shiftEnded: String,
    val paused: String,
    val micNeeded: String,
    val secondsToDecide: (Long) -> String,
    val scoreboard: (Int, Int, Int, Int) -> String
)

/**
 * One rider-selectable language.
 *
 * @param code         label shown on the switch button.
 * @param speechLocale BCP-47 tag handed to the mic and the fallback order (en-SG, ms-MY, ...).
 * @param ttsLocale    tag used to pick the text-to-speech voice. Usually matches speechLocale.
 * @param wake         words that stand in for the trigger word ("Rider"), with mishearings.
 * @param accept       words meaning "take this order", with mishearings.
 * @param reject       words meaning "skip this order", with mishearings.
 * @param repeat       words asking to hear the order again.
 * @param negative     words that flip the meaning ("don't", "cannot"), used for "don't accept".
 * @param phrases      everything spoken or shown, in this language.
 * @param misheard     entries of the lists above that are only mishearings; Strict mode ignores them.
 */
data class Language(
    val code: String,
    val name: String,
    val speechLocale: String,
    val ttsLocale: String,
    val wake: Set<String>,
    val accept: Set<String>,
    val reject: Set<String>,
    val repeat: Set<String>,
    val negative: Set<String>,
    val phrases: Phrases,
    val misheard: Set<String> = emptySet()
) {
    val label: String get() = "$name ($code)"
}

object Languages {

    val ENGLISH = Language(
        code = "EN",
        name = "English",
        speechLocale = "en-SG",
        ttsLocale = "en-GB",
        // "rider" is often heard as these.
        // "rider, accept" is also heard as "write a set" and "rider asap".
        wake = setOf("rider", "ryder", "writer", "raider", "rhida", "rida", "write"),
        // "accept" is often heard as "except" / "a set"; "take" and "ok" are natural too.
        accept = setOf(
            "accept", "except", "accepts", "excerpt", "a set", "aset", "asset", "asap",
            "yes", "yep", "yeah", "take", "ok", "okay", "confirm", "sure"
        ),
        reject = setOf("reject", "rejects", "skip", "decline", "declined", "no", "nope", "pass", "cancel", "next"),
        repeat = setOf("repeat", "again", "pardon", "what", "say"),
        negative = setOf("dont", "not", "cannot", "cant", "never", "wont"),
        phrases = Phrases(
            orderSpoken = { platform, money, dist, route -> "$platform order. $money. $dist. $route." },
            orderDetails = { platform, restaurant, route, dist -> "$platform app\n$restaurant\n$route\n$dist" },
            route = { from, to -> "$from to $to" },
            dollars = { dollars, cents -> if (cents == 0) "$dollars dollars" else "$dollars dollars $cents" },
            distance = { km -> "$km kilometres" },
            tapStart = "Tap Start shift",
            waitingForOrders = "Waiting for orders...",
            newOrder = "New order",
            accepted = "Order accepted.",
            skipped = "Order skipped.",
            timedOut = "Time is up. Order skipped.",
            sayCommand = "Say \"Rider, accept\" or \"Rider, reject\"",
            thinking = "Thinking...",
            yesWhich = "Yes? Accept or reject?",
            askAgain = "Sorry, accept or reject?",
            noMoreOrders = "No more orders. Tap Reset demo.",
            demoReset = "Demo reset. Tap Start shift",
            shiftEnded = "Shift ended",
            paused = "Paused. Tap Start shift",
            micNeeded = "Microphone permission is needed",
            secondsToDecide = { s -> "${s}s to decide" },
            scoreboard = { a, r, e, w -> "Accepted $a   Rejected $r   Timed out $e   Waiting $w" }
        ),
        misheard = setOf(
            "ryder", "writer", "raider", "rhida", "rida", "write",
            "except", "excerpt", "a set", "aset", "asset", "asap"
        )
    )

    val MANDARIN = Language(
        code = "ZH",
        name = "中文",
        speechLocale = "cmn-Hans-CN",
        ttsLocale = "zh-CN",
        // 司机 (driver) as the trigger, plus romanised mishearings.
        wake = setOf("司机", "骑手", "师傅", "siji", "si ji", "sea gee"),
        // 接 / 接单 / 好 / 要 (accept, take order, ok, want), with romanisations.
        accept = setOf("接", "接单", "接受", "好", "好的", "要", "行", "可以", "jie", "jie dan", "hao", "yao"),
        // 拒 / 拒绝 / 不要 / 跳过 / 下一个 (reject, don't want, skip, next).
        reject = setOf("拒", "拒绝", "不要", "不接", "跳过", "下一个", "取消", "ju jue", "bu yao", "tiao guo"),
        repeat = setOf("重复", "再说", "再一次", "什么", "chong fu", "zai shuo"),
        // 不 / 别 / 不能 (not / don't / cannot).
        negative = setOf("不", "别", "不能", "bu", "bie"),
        phrases = Phrases(
            // "Green 订单。7 块 2。3.2 公里。Bedok 到 Tampines。"
            orderSpoken = { platform, money, dist, route -> "$platform 订单。$money。$dist。$route。" },
            orderDetails = { platform, restaurant, route, dist -> "$platform 平台\n$restaurant\n$route\n$dist" },
            route = { from, to -> "$from 到 $to" },
            dollars = { dollars, cents -> if (cents == 0) "$dollars 块" else "$dollars 块 $cents" },
            distance = { km -> "$km 公里" },
            tapStart = "点击开始接单",
            waitingForOrders = "正在等待订单…",
            newOrder = "新订单",
            accepted = "订单已接受。",
            skipped = "订单已跳过。",
            timedOut = "时间到，订单已跳过。",
            sayCommand = "请说「司机，接单」或「司机，拒绝」",
            thinking = "正在思考…",
            yesWhich = "请问，接单还是拒绝？",
            askAgain = "不好意思，接单还是拒绝？",
            noMoreOrders = "没有更多订单了，点击重置。",
            demoReset = "已重置，点击开始接单",
            shiftEnded = "已收工",
            paused = "已暂停，点击开始接单",
            micNeeded = "需要麦克风权限",
            secondsToDecide = { s -> "还有 $s 秒决定" },
            scoreboard = { a, r, e, w -> "已接 $a   已拒 $r   超时 $e   等待 $w" }
        )
    )

    val MALAY = Language(
        code = "MS",
        name = "Melayu",
        speechLocale = "ms-MY",
        ttsLocale = "ms-MY",
        // "pemandu" (driver) as trigger; recognisers often split or mishear it.
        wake = setOf("pemandu", "rider", "ryder", "mandu", "pak"),
        // terima / ambil / ya / ok / setuju (accept, take, yes, ok, agree).
        accept = setOf("terima", "ambil", "ya", "ok", "okay", "setuju", "boleh", "ambek"),
        // tolak / langkau / tidak / tak / batal / seterusnya (reject, skip, no, cancel, next).
        reject = setOf("tolak", "langkau", "tidak", "tak", "batal", "seterusnya", "lepas"),
        repeat = setOf("ulang", "sekali", "lagi", "apa"),
        // tidak / tak / jangan / tak boleh (not / don't / cannot).
        negative = setOf("tidak", "tak", "jangan", "bukan"),
        phrases = Phrases(
            // "Pesanan Green. 7 ringgit 20. 3.2 kilometer. Bedok ke Tampines."
            orderSpoken = { platform, money, dist, route -> "Pesanan $platform. $money. $dist. $route." },
            orderDetails = { platform, restaurant, route, dist -> "Aplikasi $platform\n$restaurant\n$route\n$dist" },
            route = { from, to -> "$from ke $to" },
            dollars = { dollars, cents -> if (cents == 0) "$dollars ringgit" else "$dollars ringgit $cents" },
            distance = { km -> "$km kilometer" },
            tapStart = "Tekan Mula syif",
            waitingForOrders = "Menunggu pesanan...",
            newOrder = "Pesanan baharu",
            accepted = "Pesanan diterima.",
            skipped = "Pesanan dilangkau.",
            timedOut = "Masa tamat. Pesanan dilangkau.",
            sayCommand = "Sebut \"Pemandu, terima\" atau \"Pemandu, tolak\"",
            thinking = "Sedang berfikir...",
            yesWhich = "Ya? Terima atau tolak?",
            askAgain = "Maaf, terima atau tolak?",
            noMoreOrders = "Tiada lagi pesanan. Tekan Set semula.",
            demoReset = "Demo ditetapkan semula. Tekan Mula syif",
            shiftEnded = "Syif tamat",
            paused = "Dijeda. Tekan Mula syif",
            micNeeded = "Kebenaran mikrofon diperlukan",
            secondsToDecide = { s -> "$s saat untuk putuskan" },
            scoreboard = { a, r, e, w -> "Diterima $a   Ditolak $r   Tamat masa $e   Menunggu $w" }
        )
    )

    val TAMIL = Language(
        code = "TA",
        name = "தமிழ்",
        speechLocale = "ta-IN",
        ttsLocale = "ta-IN",
        // "ஓட்டுநர்" (driver); romanised forms for Latin transcription.
        wake = setOf("ஓட்டுநர்", "டிரைவர்", "rider", "driver", "ottunar"),
        // ஏற்று / எடு / சரி / ஆம் / ஓகே (accept, take, ok, yes).
        accept = setOf("ஏற்று", "எடு", "சரி", "ஆம்", "ஓகே", "ஏத்துக்க", "etru", "sari", "aam", "edu"),
        // நிராகரி / தவிர் / வேண்டாம் / இல்லை / அடுத்தது (reject, skip, don't want, no, next).
        reject = setOf("நிராகரி", "தவிர்", "வேண்டாம்", "இல்லை", "அடுத்தது", "வேணாம்", "vendam", "illai", "adutathu"),
        repeat = setOf("மீண்டும்", "திரும்ப", "என்ன", "meendum", "thirumba"),
        // இல்லை / வேண்டாம் / முடியாது (no / don't / cannot).
        negative = setOf("இல்லை", "வேண்டாம்", "முடியாது", "illai", "vendam"),
        phrases = Phrases(
            // "Green ஆர்டர். 7 டாலர் 20. 3.2 கிலோமீட்டர். Bedok இலிருந்து Tampines."
            orderSpoken = { platform, money, dist, route -> "$platform ஆர்டர். $money. $dist. $route." },
            orderDetails = { platform, restaurant, route, dist -> "$platform ஆப்\n$restaurant\n$route\n$dist" },
            route = { from, to -> "$from இலிருந்து $to" },
            dollars = { dollars, cents -> if (cents == 0) "$dollars டாலர்" else "$dollars டாலர் $cents" },
            distance = { km -> "$km கிலோமீட்டர்" },
            tapStart = "ஷிப்ட் தொடங்க தட்டவும்",
            waitingForOrders = "ஆர்டருக்காக காத்திருக்கிறது...",
            newOrder = "புதிய ஆர்டர்",
            accepted = "ஆர்டர் ஏற்கப்பட்டது.",
            skipped = "ஆர்டர் தவிர்க்கப்பட்டது.",
            timedOut = "நேரம் முடிந்தது. ஆர்டர் தவிர்க்கப்பட்டது.",
            sayCommand = "\"டிரைவர், ஏற்று\" அல்லது \"டிரைவர், நிராகரி\" என்று சொல்லுங்கள்",
            thinking = "யோசிக்கிறது...",
            yesWhich = "சொல்லுங்கள்? ஏற்கவா நிராகரிக்கவா?",
            askAgain = "மன்னிக்கவும், ஏற்கவா நிராகரிக்கவா?",
            noMoreOrders = "வேறு ஆர்டர் இல்லை. மீட்டமை தட்டவும்.",
            demoReset = "டெமோ மீட்டமைக்கப்பட்டது. ஷிப்ட் தொடங்க தட்டவும்",
            shiftEnded = "ஷிப்ட் முடிந்தது",
            paused = "இடைநிறுத்தப்பட்டது. ஷிப்ட் தொடங்க தட்டவும்",
            micNeeded = "மைக்ரோஃபோன் அனுமதி தேவை",
            secondsToDecide = { s -> "முடிவு செய்ய $s வினாடிகள்" },
            scoreboard = { a, r, e, w -> "ஏற்றது $a   நிராகரித்தது $r   நேரம் முடிந்தது $e   காத்திருக்கிறது $w" }
        )
    )

    /** All switchable languages, in the order the switch button cycles through them. */
    val all = listOf(ENGLISH, MANDARIN, MALAY, TAMIL)

    val default = ENGLISH

    /** The language after the given one, wrapping back to the first. Used by the switch button. */
    fun next(current: Language): Language {
        val i = all.indexOf(current)
        return all[(i + 1) % all.size]
    }
}
