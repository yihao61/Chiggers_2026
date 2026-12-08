package com.example.ridervoice.ai

import java.util.Locale

// JOB: instant understanding of common phrases, with no internet needed.
// Anything this can't work out is passed on to AiInterpreter.kt.
<<<<<<< HEAD
//
// The words it matches live in Language.kt, so switching language swaps the whole
// vocabulary (trigger word, accept/reject/repeat, and the known mishearings).

enum class Command { ACCEPT, REJECT, REPEAT, WAKE_ONLY, UNCLEAR, NONE }

class CommandParser(private var language: Language = Languages.default) {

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
        val wakeAtWord = words.indexOfLast { it in language.wake }
        val heardWake = wakeAtWord != -1 || language.wake.matchesNative(lower)
        if (!heardWake && !awake) return Command.NONE

        // Command window: the few Latin words right after the trigger (or all of them when awake).
        val window = if (wakeAtWord >= 0) words.drop(wakeAtWord + 1).take(4) else words.take(4)
        // Region text for phrase/native matching: from the trigger word onward, else everything.
        val region = regionAfterTrigger(lower, words, wakeAtWord)

        // A Latin word/phrase matches as a plain yes/no. A native-script entry also carries its
        // length, because native words overlap: the reject phrase 不要 ("don't want") contains
        // the accept word 要 ("want"), so when both match the longer, more specific one must win.
        fun latin(set: Set<String>) = set.any { entry ->
            !entry.isNativeScript() &&
                if (entry.contains(' ')) region.contains(entry) else entry in window
        }
        fun nativeLen(set: Set<String>) = set
            .filter { it.isNativeScript() && lower.contains(it) }
            .maxOfOrNull { it.length } ?: 0

        val yesNative = nativeLen(language.accept)
        val noNative = nativeLen(language.reject)
        val repNative = nativeLen(language.repeat)
        val yes = latin(language.accept) || yesNative > 0
        val no = latin(language.reject) || noNative > 0
        val rep = latin(language.repeat) || repNative > 0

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
            yes && no && noNative > yesNative && !latin(language.accept) -> Command.REJECT
            yes && no && yesNative > noNative && !latin(language.reject) -> Command.ACCEPT
            yes && no -> Command.UNCLEAR          // "no, accept": a real mix, never guess
=======

enum class Command { ACCEPT, REJECT, REPEAT, WAKE_ONLY, UNCLEAR, NONE }

object CommandParser {
    // Includes words that "rider" and "accept" are often misheard as.
    private val wake = setOf("rider", "ryder", "writer", "raider")
    private val accept = setOf("accept", "except", "yes", "take")
    private val reject = setOf("reject", "skip", "decline", "no")
    private val repeat = setOf("repeat", "again")
    private val negative = setOf("dont", "not", "cannot", "cant", "never")

    /**
     * awake = true means "Rider" was heard a moment ago, so the command can come on its own.
     * Only the few words right after "Rider" count, so normal conversation is ignored.
     */
    fun parse(text: String, awake: Boolean): Command {
        val words = text.lowercase(Locale.US)
            .replace("'", "").replace("’", "")
            .split(Regex("[^a-z]+"))
            .filter { it.isNotEmpty() }

        val wakeAt = words.indexOfLast { it in wake }
        if (wakeAt == -1 && !awake) return Command.NONE

        val next = words.drop(wakeAt + 1).take(4)
        if (next.isEmpty()) return if (wakeAt >= 0) Command.WAKE_ONLY else Command.NONE

        val yes = next.any { it in accept }
        val no = next.any { it in reject }
        val negated = next.any { it in negative }

        return when {
            yes && no -> Command.UNCLEAR          // "no, accept": never guess, ask again
>>>>>>> e7a3cbb4ebcf987000f0988727f9ae1bf1149166
            no && negated -> Command.UNCLEAR      // "don't reject"
            yes && negated -> Command.REJECT      // "don't accept"
            yes -> Command.ACCEPT
            no -> Command.REJECT
<<<<<<< HEAD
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

    private fun String.isNativeScript() = any { it.code > 0x7F }

    private fun Set<String>.matchesNative(text: String) =
        any { it.isNativeScript() && text.contains(it) }
=======
            next.any { it in repeat } -> Command.REPEAT
            wakeAt == -1 -> Command.NONE          // background chatter after "Rider": keep waiting
            else -> Command.UNCLEAR
        }
    }
>>>>>>> e7a3cbb4ebcf987000f0988727f9ae1bf1149166
}
