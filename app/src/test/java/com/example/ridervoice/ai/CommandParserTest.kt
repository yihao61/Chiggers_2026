package com.example.ridervoice.ai

import com.example.ridervoice.voice.RiderLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class CommandParserTest {
    @Test
    fun namedCommandsAndConflictingTargets() {
        val language = RiderLanguage.ENGLISH
        val accept = CommandParser.resolve(listOf("Rider, accept GrabFood"), false, language)
        assertEquals(Command.ACCEPT, accept.command)
        assertEquals("Grab", accept.platform)

        val end = CommandParser.resolve(listOf("Rider, Foodpanda end shift"), false, language)
        assertEquals(Command.END_SHIFT, end.command)
        assertEquals("Foodpanda", end.platform)

        val conflict = CommandParser.resolve(
            listOf("Rider, accept Grab", "Rider, accept Panda"), false, language
        )
        assertEquals(Command.UNCLEAR, conflict.command)
    }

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
        val conflicting = listOf("Rider, reject", "Rider, repeat", "Rider, don't reject")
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

    private fun decide(phrase: String) =
        CommandParser.resolve(listOf(phrase), awake = false, language = RiderLanguage.ENGLISH)

    @Test
    fun `reads the platform named in a delivery command`() {
        decide("Rider, Grab delivered").let {
            assertEquals(Command.DELIVERED, it.command)
            assertEquals("Grab", it.platform)
        }
        decide("Rider, Foodpanda picked up").let {
            assertEquals(Command.PICKED_UP, it.command)
            assertEquals("Foodpanda", it.platform)
        }
        decide("Rider, Deliveroo confirm delivery").let {
            assertEquals(Command.CONFIRM_DELIVERY, it.command)
            assertEquals("Deliveroo", it.platform)
        }
    }

    @Test
    fun `reads the platform from common mishearings of the brand name`() {
        // The recogniser often splits or mangles brand names; these still resolve.
        assertEquals("Grab", decide("Rider, grab food picked up").platform)
        assertEquals("Foodpanda", decide("Rider, food panda delivered").platform)
        assertEquals("Foodpanda", decide("Rider, panda picked up").platform)
        assertEquals("Deliveroo", decide("Rider, deliver roo delivered").platform)
        decide("Rider, food panda picked up").let {
            assertEquals(Command.PICKED_UP, it.command)
            assertEquals("Foodpanda", it.platform)
        }
    }

    @Test
    fun `leaves the platform unset when no platform is named`() {
        decide("Rider, delivered").let {
            assertEquals(Command.DELIVERED, it.command)
            assertEquals(null, it.platform)
        }
        decide("Rider, picked up").let {
            assertEquals(Command.PICKED_UP, it.command)
            assertEquals(null, it.platform)
        }
    }

    @Test
    fun `a platform prefix does not break plain offer commands`() {
        // "Food panda" is two words; the command still resolves and names the platform.
        decide("Rider, food panda delivered").let {
            assertEquals(Command.DELIVERED, it.command)
            assertEquals("Foodpanda", it.platform)
        }
        // A platform word with no following command falls back to the plain reading.
        assertEquals(Command.ACCEPT, decide("Rider, accept").command)
    }
}