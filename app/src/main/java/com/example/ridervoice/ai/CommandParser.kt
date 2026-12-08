package com.example.ridervoice.ai

import java.util.Locale

// JOB: instant understanding of common phrases, with no internet needed.
// Anything this can't work out is passed on to AiInterpreter.kt.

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
            no && negated -> Command.UNCLEAR      // "don't reject"
            yes && negated -> Command.REJECT      // "don't accept"
            yes -> Command.ACCEPT
            no -> Command.REJECT
            next.any { it in repeat } -> Command.REPEAT
            wakeAt == -1 -> Command.NONE          // background chatter after "Rider": keep waiting
            else -> Command.UNCLEAR
        }
    }
}
