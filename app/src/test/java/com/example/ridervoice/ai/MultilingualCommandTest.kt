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
    fun tamilUsesWholeCommandsAndSupportsTheDeliveryFlow() {
        val language = RiderLanguage.TAMIL
        assertEquals(Command.WAKE_ONLY, CommandParser.parse("ஓட்டுநர்", false, language))
        assertEquals(Command.NONE, CommandParser.parse("ஏற்று", false, language))
        assertEquals(Command.ACCEPT, CommandParser.parse("ஓட்டுநர், ஏற்று", false, language))
        assertEquals(Command.ACCEPT, CommandParser.parse("driver sari", false, language))
        assertEquals(Command.REJECT, CommandParser.parse("ஓட்டுநர், வேண்டாம்", false, language))
        assertEquals(Command.UNCLEAR, CommandParser.parse("ஓட்டுநர், ஏற்று. வேண்டாம்.", false, language))
        assertEquals(Command.PICKED_UP, CommandParser.parse("ஓட்டுநர், எடுத்துவிட்டேன்", false, language))
        assertEquals(Command.CONFIRM_DELIVERY, CommandParser.parse("விநியோகத்தை உறுதிசெய்", true, language))
    }

    @Test
    fun mainBranchWakeWordsFitTheExistingWholePhraseParser() {
        assertEquals(Command.ACCEPT, CommandParser.parse("司机接单", false, RiderLanguage.MANDARIN))
        assertEquals(Command.REJECT, CommandParser.parse("司机不要", false, RiderLanguage.MANDARIN))
        assertEquals(Command.ACCEPT, CommandParser.parse("pemandu terima", false, RiderLanguage.MALAY))
    }

    @Test
    fun strictnessDoesNotTurnFuzzyOrConflictingCommandsIntoAccepts() {
        assertEquals(Command.ACCEPT, CommandParser.parse("Rider, please accept", false, strictness = Strictness.STRICT))
        assertEquals(Command.UNCLEAR, CommandParser.parse("Rider, except", false, strictness = Strictness.STRICT))
        assertEquals(Command.ACCEPT, CommandParser.parse("Rider, except", false))
        assertEquals(Command.NONE, CommandParser.parse("write a set", false))
        assertEquals(Command.ACCEPT, CommandParser.parse("Rider, write a set", false))
        assertEquals(Command.NONE, CommandParser.parse("wider reject", false))
        assertEquals(Command.REJECT, CommandParser.parse("wider reject", false, strictness = Strictness.RELAXED))
        for (level in Strictness.entries) {
            val ambiguous = listOf(
                "Rider, ASAP", "Rider, accent", "Rider, asset", "Rider, take your time", "Rider, accept. Actually, don't accept."
            )
            for (phrase in ambiguous) {
                assertEquals(phrase, Command.UNCLEAR, CommandParser.parse(phrase, false, strictness = level))
            }
            assertEquals(
                Command.UNCLEAR,
                CommandParser.resolve(listOf("Rider, accept", "Rider, reject"), false, RiderLanguage.ENGLISH, level).command
            )
        }
    }

    @Test
    fun relaxedModeToleratesAMisheardWakeWordInEveryLanguage() {
        // English: "wider" ~ "rider". Normal ignores it; relaxed accepts the command after it.
        assertEquals(Command.NONE, CommandParser.parse("wider reject", false, RiderLanguage.ENGLISH))
        assertEquals(Command.REJECT, CommandParser.parse("wider reject", false, RiderLanguage.ENGLISH, Strictness.RELAXED))

        // Malay: "pemando" ~ "pemandu".
        assertEquals(Command.NONE, CommandParser.parse("pemando tolak", false, RiderLanguage.MALAY))
        assertEquals(Command.REJECT, CommandParser.parse("pemando tolak", false, RiderLanguage.MALAY, Strictness.RELAXED))

        // Tamil: "drivar" ~ "driver" (a romanised wake word).
        assertEquals(Command.NONE, CommandParser.parse("drivar sari", false, RiderLanguage.TAMIL))
        assertEquals(Command.ACCEPT, CommandParser.parse("drivar sari", false, RiderLanguage.TAMIL, Strictness.RELAXED))

        // Mandarin: "骑士" ~ "骑手" (one character changed), glued to the command with no space.
        assertEquals(Command.NONE, CommandParser.parse("骑士接单", false, RiderLanguage.MANDARIN))
        assertEquals(Command.ACCEPT, CommandParser.parse("骑士接单", false, RiderLanguage.MANDARIN, Strictness.RELAXED))
    }

    @Test
    fun relaxedModeStillRejectsUnrelatedWakeWordsAndKeepsRequiringACommand() {
        // A far-off first word is not a near-miss wake word, so it stays ignored even when relaxed.
        assertEquals(Command.NONE, CommandParser.parse("hello reject", false, RiderLanguage.ENGLISH, Strictness.RELAXED))
        assertEquals(Command.NONE, CommandParser.parse("makan tolak", false, RiderLanguage.MALAY, Strictness.RELAXED))
        // A near-miss wake word with no valid command still never becomes a decision.
        assertEquals(Command.WAKE_ONLY, CommandParser.parse("wider", false, RiderLanguage.ENGLISH, Strictness.RELAXED))
        assertEquals(Command.UNCLEAR, CommandParser.parse("wider blah blah", false, RiderLanguage.ENGLISH, Strictness.RELAXED))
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
