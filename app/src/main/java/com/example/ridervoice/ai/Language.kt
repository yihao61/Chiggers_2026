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
    val negative: Set<String>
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
        wake = setOf("rider", "ryder", "writer", "raider", "rhida", "rida"),
        // "accept" is often heard as "except" / "a set"; "take" and "ok" are natural too.
        accept = setOf("accept", "except", "accepts", "excerpt", "yes", "yep", "yeah", "take", "ok", "okay", "confirm", "sure"),
        reject = setOf("reject", "rejects", "skip", "decline", "declined", "no", "nope", "pass", "cancel", "next"),
        repeat = setOf("repeat", "again", "pardon", "what", "say"),
        negative = setOf("dont", "not", "cannot", "cant", "never", "wont")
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
        negative = setOf("不", "别", "不能", "bu", "bie")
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
        negative = setOf("tidak", "tak", "jangan", "bukan")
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
        negative = setOf("இல்லை", "வேண்டாம்", "முடியாது", "illai", "vendam")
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
