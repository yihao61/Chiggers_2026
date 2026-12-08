package com.example.ridervoice.ai

import java.util.Locale

// JOB: instant understanding of common phrases, with no internet needed.
// Anything this can't work out is passed on to AiInterpreter.kt.
//
// The words it matches live in Language.kt, so switching language swaps the whole
// vocabulary (trigger word, accept/reject/repeat, and the known mishearings).

enum class Command { ACCEPT, REJECT, REPEAT, WAKE_ONLY, UNCLEAR, NONE }

/** How closely speech must match the word lists. Chosen on the settings page. */
enum class Strictness(val windowWords: Int) {
    /** Exact words only, within two words of the trigger. Ignores Language.misheard. */
    STRICT(2),
    /** Exact words and known mishearings, within four words of the trigger. */
    NORMAL(4),
    /** Also Latin words one letter off (5+ letters), within six words of the trigger. */
    RELAXED(6)
}

class CommandParser(private var language: Language = Languages.default) {

    var strictness = Strictness.NORMAL

    fun setLanguage(language: Language) { this.language = language }

    /**
     * awake = true means the trigger word was heard a moment ago, so the command can come on its
     * own. Only the few words right after the trigger count, so normal conversation is ignored.
     *
     * An entry in Language.kt matches when it is:
     *  - a single Latin word appearing (whole-word) in the few words after the trigger, so
     *    "accept" never matches inside "unacceptable"; or
     *  - a multi-word Latin phrase such as "bu yao" appearing in the command region; or
     *  - a native-script phrase (Chinese/Tamil, which recognisers return with no spaces)
     *    appearing anywhere in the heard text.
     */
    fun parse(text: String, awake: Boolean): Command {
        val lower = text.lowercase(Locale.ROOT).replace("'", "").replace("’", "")

        // Latin words, in order, for whole-word matching and for the "few words after trigger" rule.
        val words = lower.split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }

        // Where did the trigger word appear? Check Latin words and native-script substrings.
        val wake = active(language.wake)
        val wakeAtWord = words.indexOfLast { it in wake || nearMiss(wake, it) }
        val heardWake = wakeAtWord != -1 || wake.matchesNative(lower)
        if (!heardWake && !awake) return Command.NONE

        // Command window: the few Latin words right after the trigger (or all of them when awake).
        val n = strictness.windowWords
        val window = if (wakeAtWord >= 0) words.drop(wakeAtWord + 1).take(n) else words.take(n)
        // Region text for phrase/native matching: from the trigger word onward, else everything.
        val region = regionAfterTrigger(lower, words, wakeAtWord)

        // A Latin word/phrase matches as a plain yes/no. A native-script entry also carries its
        // length, because native words overlap: the reject phrase 不要 ("don't want") contains
        // the accept word 要 ("want"), so when both match the longer, more specific one must win.
        fun latin(set: Set<String>) = set.any { entry ->
            !entry.isNativeScript() &&
                if (entry.contains(' ')) region.contains(entry) else entry in window
        } || window.any { nearMiss(set, it) }
        fun nativeLen(set: Set<String>) = set
            .filter { it.isNativeScript() && lower.contains(it) }
            .maxOfOrNull { it.length } ?: 0

        val accept = active(language.accept)
        val reject = active(language.reject)
        val yesNative = nativeLen(accept)
        val noNative = nativeLen(reject)
        val repNative = nativeLen(active(language.repeat))
        val yes = latin(accept) || yesNative > 0
        val no = latin(reject) || noNative > 0
        val rep = latin(active(language.repeat)) || repNative > 0

        if (window.isEmpty() && !yes && !no && !rep) {
            return if (heardWake) Command.WAKE_ONLY else Command.NONE
        }

        // Negation is only applied to whole Latin words ("don't accept"). Native-script negative
        // particles (for example 不) sit inside normal reject phrases like 不要, so matching them
        // as substrings would wrongly flip a clear reject into "unclear".
        val negated = window.any { it in language.negative }

        return when {
            // Native overlap: both matched only because the accept word sits inside the reject
            // phrase (不要 contains 要). The longer phrase is the real intent.
            yes && no && noNative > yesNative && !latin(accept) -> Command.REJECT
            yes && no && yesNative > noNative && !latin(reject) -> Command.ACCEPT
            yes && no -> Command.UNCLEAR          // "no, accept": a real mix, never guess
            no && negated -> Command.UNCLEAR      // "don't reject"
            yes && negated -> Command.REJECT      // "don't accept"
            yes -> Command.ACCEPT
            no -> Command.REJECT
            rep -> Command.REPEAT
            !heardWake -> Command.NONE            // background chatter after trigger: keep waiting
            else -> Command.UNCLEAR
        }
    }

    /** The text starting at the Latin trigger word, used for multi-word phrase matching. */
    private fun regionAfterTrigger(lower: String, words: List<String>, wakeAtWord: Int): String {
        if (wakeAtWord < 0) return lower
        val triggerWord = words[wakeAtWord]
        val at = lower.indexOf(triggerWord)
        return if (at >= 0) lower.substring(at + triggerWord.length) else lower
    }

    /** The word list for the current strictness: Strict drops the known mishearings. */
    private fun active(set: Set<String>) =
        if (strictness == Strictness.STRICT) set - language.misheard else set

    /** Relaxed only: a 5+ letter Latin word one letter away from a list word ("accent" for "accept"). */
    private fun nearMiss(set: Set<String>, word: String) =
        strictness == Strictness.RELAXED && word.length >= 5 && !word.isNativeScript() &&
            set.any { it.length >= 5 && !it.contains(' ') && !it.isNativeScript() && oneEditApart(it, word) }

    private fun String.isNativeScript() = any { it.code > 0x7F }

    private fun Set<String>.matchesNative(text: String) =
        any { it.isNativeScript() && text.contains(it) }
}

/** True when a and b differ by exactly one added, removed or changed letter. */
internal fun oneEditApart(a: String, b: String): Boolean {
    if (a == b || kotlin.math.abs(a.length - b.length) > 1) return false
    var i = 0
    var j = 0
    var edits = 0
    while (i < a.length && j < b.length) {
        if (a[i] == b[j]) { i++; j++; continue }
        if (++edits > 1) return false
        when {
            a.length > b.length -> i++
            a.length < b.length -> j++
            else -> { i++; j++ }
        }
    }
    return edits + (a.length - i) + (b.length - j) == 1
}
