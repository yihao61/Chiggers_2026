package com.example.ridervoice.ai

import com.example.ridervoice.voice.RiderLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MultilingualCommandTest {
    @Test
    fun mandarinCommandsPreserveChineseAndHandleBothScripts() {
        val language = RiderLanguage.MANDARIN
        assertEquals(Command.WAKE_ONLY, CommandParser.parse("小騎手", false, language))
        assertEquals(Command.NONE, CommandParser.parse("接单", false, language))
        assertEquals(Command.ACCEPT, CommandParser.parse("接单", true, language))
        assertEquals(Command.ACCEPT, CommandParser.parse("騎手，請接單", false, language))
        assertEquals(Command.REJECT, CommandParser.parse("骑手，不要接单", false, language))
        assertEquals(Command.REPEAT, CommandParser.parse("骑手再说一遍", false, language))
        assertEquals(Command.UNCLEAR, CommandParser.parse("骑手，接单。等一下，别接。", false, language))
        assertEquals(Command.NONE, CommandParser.parse("今天接单不容易", true, language))
    }

    @Test
    fun malayCommandsRespectWakeAndRejectBackgroundChatter() {
        val language = RiderLanguage.MALAY
        assertEquals(Command.WAKE_ONLY, CommandParser.parse("Hai penunggang", false, language))
        assertEquals(Command.NONE, CommandParser.parse("terima", false, language))
        assertEquals(Command.ACCEPT, CommandParser.parse("tolong terima pesanan", true, language))
        assertEquals(Command.REJECT, CommandParser.parse("Rider, jangan terima", false, language))
        assertEquals(Command.REPEAT, CommandParser.parse("Rider, baca semula", false, language))
        assertEquals(Command.UNCLEAR, CommandParser.parse("Rider, terima. Tunggu, jangan terima.", false, language))
        assertEquals(Command.NONE, CommandParser.parse("terima kasih", true, language))
    }

    @Test
    fun forwardsOnlyEligibleUnambiguousSentences() {
        val english = RiderLanguage.ENGLISH
        val indirect = "um i'd like to accept this order"
        assertEquals(
            SentenceCandidate(indirect, english, Command.ACCEPT),
            CommandParser.resolve(listOf("Rider, $indirect"), false, english).sentence
        )
        val ineligible = listOf(
            listOf(indirect),
            listOf("Rider, take your time"),
            listOf("Rider, I'd like to accept this order, actually don't"),
            listOf("Rider, I'd like to accept this order 不要"),
            listOf("Rider, $indirect", "Rider, I'd rather skip this order"),
            listOf("Rider, $indirect", "Rider, take a break")
        )
        for (alternatives in ineligible) {
            assertNull(alternatives.toString(), CommandParser.resolve(alternatives, false, english).sentence)
        }
        assertEquals(
            Command.REJECT,
            CommandParser.resolve(listOf("骑手，这单太远了，换下一单吧"), false, RiderLanguage.MANDARIN).sentence?.intent
        )
        assertEquals(
            Command.REPEAT,
            CommandParser.resolve(
                listOf("Rider, boleh bacakan butiran pesanan sekali lagi"), false, RiderLanguage.MALAY
            ).sentence?.intent
        )
    }
}
