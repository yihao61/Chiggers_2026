package com.example.ridervoice.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class CommandParserTest {
    @Test
    fun `accepts complete affirmative phrases addressed to the app`() {
        for (phrase in listOf("Rider, accept", "Rider, except", "Hey Rider, please take it", "Rider, I’ll accept.")) {
            assertEquals(phrase, Command.ACCEPT, CommandParser.parse(phrase, awake = false))
        }
    }

    @Test
    fun `ignores standalone accept outside the wake window`() {
        assertEquals(Command.NONE, CommandParser.parse("accept", awake = false))
        assertEquals(Command.WAKE_ONLY, CommandParser.parse("Rider", awake = false))
        assertEquals(Command.ACCEPT, CommandParser.parse("accept", awake = true))
    }

    @Test
    fun `keeps background chatter from becoming a decision`() {
        assertEquals(Command.UNCLEAR, CommandParser.parse("Rider, take your time", awake = false))
        assertEquals(Command.NONE, CommandParser.parse("we should take a break", awake = true))
        assertEquals(Command.NONE, CommandParser.parse("tell Rider accept", awake = false))
    }

    @Test
    fun `keeps corrections and conditions from becoming decisions`() {
        val ambiguous = listOf(
            "Rider, I think I’ll accept. Actually, don’t accept.",
            "Rider, accept. Actually, Rider, reject.",
            "Rider, accept if the pickup is close",
            "Rider, no, accept",
            "Rider, don’t reject",
            "Rider, accept 不要"
        )
        for (phrase in ambiguous) {
            assertEquals(phrase, Command.UNCLEAR, CommandParser.parse(phrase, awake = false))
        }
    }

    @Test
    fun `preserves explicit reject and repeat commands`() {
        assertEquals(Command.REJECT, CommandParser.parse("Rider, reject", awake = false))
        assertEquals(Command.REJECT, CommandParser.parse("Rider, don’t accept", awake = false))
        assertEquals(Command.REPEAT, CommandParser.parse("Rider, repeat", awake = false))
    }

    @Test
    fun `keeps the order pending when final recognition alternatives disagree`() {
        val conflicting = listOf("Rider, reject", "Rider, repeat", "Rider, don't reject", "accept")
        for (alternative in conflicting) {
            val options = listOf("Rider, accept", alternative)
            assertEquals(alternative, Command.UNCLEAR, CommandParser.parseAlternatives(options, awake = false))
        }
        assertEquals(
            Command.UNCLEAR,
            CommandParser.parseAlternatives(listOf("Rider, take your time", "Rider, take it"), awake = false)
        )
    }

    @Test
    fun `uses agreeing alternatives and ignores commands found only in a lower ranked alternative`() {
        assertEquals(
            Command.ACCEPT,
            CommandParser.parseAlternatives(listOf("Rider, accept", "Ryder, except"), awake = false)
        )
        assertEquals(
            Command.NONE,
            CommandParser.parseAlternatives(listOf("take your time", "take it"), awake = true)
        )
        assertEquals(Command.NONE, CommandParser.parseAlternatives(emptyList(), awake = true))
    }
}
