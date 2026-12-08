package com.example.ridervoice.ai

import java.util.Locale

enum class Command { ACCEPT, REJECT, REPEAT, WAKE_ONLY, UNCLEAR, NONE }

object CommandParser {
    private val wake = setOf("rider", "ryder", "writer", "raider")
    private val wakeIntroductions = setOf("hey", "ok", "okay")
    private val words = Regex("[\\p{L}\\p{M}\\p{N}]+(?:'[\\p{L}\\p{M}\\p{N}]+)*")
    private val accept = setOf(
        "accept", "accept it", "accept the order", "except", "yes", "take it", "take the order",
        "i'll accept", "i'll accept the order", "i will accept", "i will accept the order"
    )
    private val reject = setOf("reject", "reject it", "reject the order", "skip", "decline", "no", "don't accept")
    private val repeat = setOf("repeat", "repeat it", "repeat the order", "again")

    /** A command starts with a wake address or follows an earlier wake within its window. */
    fun parse(text: String, awake: Boolean): Command {
        val tokens = words.findAll(text.lowercase(Locale.US).replace('’', '\''))
            .map { it.value }
            .toList()
        if (tokens.isEmpty()) return Command.NONE

        val wakeIndex = if (tokens.first() in wakeIntroductions) 1 else 0
        val hasWakeAddress = tokens.getOrNull(wakeIndex) in wake
        if (!hasWakeAddress && !awake) return Command.NONE

        val commandWords = if (hasWakeAddress) tokens.drop(wakeIndex + 1) else tokens
        if (commandWords.isEmpty()) return Command.WAKE_ONLY

        // Match the entire phrase so chatter, conditions, and later corrections cannot accept.
        val phrase = commandWords.joinToString(" ").removePrefix("please ").removeSuffix(" please")
        return when (phrase) {
            in accept -> Command.ACCEPT
            in reject -> Command.REJECT
            in repeat -> Command.REPEAT
            else -> if (hasWakeAddress) Command.UNCLEAR else Command.NONE
        }
    }

    /** Use the primary final transcript and ask again if another transcript disagrees. */
    fun parseAlternatives(options: List<String>, awake: Boolean): Command {
        val primary = parse(options.firstOrNull().orEmpty(), awake)
        if (primary == Command.NONE) return Command.NONE
        return if (options.drop(1).any { parse(it, awake) != primary }) Command.UNCLEAR else primary
    }
}
