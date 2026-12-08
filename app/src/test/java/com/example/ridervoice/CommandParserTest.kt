package com.example.ridervoice

import com.example.ridervoice.ai.Command
import com.example.ridervoice.ai.CommandParser
import com.example.ridervoice.ai.Languages
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests for the offline phrase matcher. These run on the host, no device needed.
 * They cover the trigger word, the common commands, the known mishearings, negation,
 * the "awake" window, and the other languages.
 */
class CommandParserTest {

    private fun en() = CommandParser(Languages.ENGLISH)

    // ── English: basic commands after the trigger word ──

    @Test fun acceptAfterTrigger() {
        assertEquals(Command.ACCEPT, en().parse("rider accept", awake = false))
    }

    @Test fun rejectAfterTrigger() {
        assertEquals(Command.REJECT, en().parse("rider reject", awake = false))
    }

    @Test fun repeatAfterTrigger() {
        assertEquals(Command.REPEAT, en().parse("rider say again", awake = false))
    }

    // ── Mishearings are understood ──

    @Test fun exceptIsHeardAsAccept() {
        assertEquals(Command.ACCEPT, en().parse("rider except", awake = false))
    }

    @Test fun writerIsHeardAsTrigger() {
        assertEquals(Command.ACCEPT, en().parse("writer accept", awake = false))
    }

    @Test fun raiderTakeIsAccept() {
        assertEquals(Command.ACCEPT, en().parse("raider take", awake = false))
    }

    // ── Negation ──

    @Test fun dontAcceptIsReject() {
        assertEquals(Command.REJECT, en().parse("rider don't accept", awake = false))
    }

    @Test fun dontRejectIsUnclear() {
        assertEquals(Command.UNCLEAR, en().parse("rider don't reject", awake = false))
    }

    @Test fun yesAndNoTogetherIsUnclear() {
        assertEquals(Command.UNCLEAR, en().parse("rider no accept", awake = false))
    }

    // ── Trigger-word rules ──

    @Test fun noTriggerAndNotAwakeIsNone() {
        assertEquals(Command.NONE, en().parse("accept this one", awake = false))
    }

    @Test fun awakeAllowsCommandWithoutTrigger() {
        assertEquals(Command.ACCEPT, en().parse("accept", awake = true))
    }

    @Test fun triggerAloneIsWakeOnly() {
        assertEquals(Command.WAKE_ONLY, en().parse("rider", awake = false))
    }

    @Test fun chatterAfterTriggerKeepsWaiting() {
        // Words far after the trigger are ignored; nothing command-like in range.
        assertEquals(Command.UNCLEAR, en().parse("rider hello how are you", awake = false))
    }

    @Test fun wholeWordOnlyNotSubstring() {
        // "accept" must not match inside a longer word.
        assertEquals(Command.UNCLEAR, en().parse("rider unacceptable traffic", awake = false))
    }

    // ── Other languages ──

    @Test fun malayAccept() {
        val p = CommandParser(Languages.MALAY)
        assertEquals(Command.ACCEPT, p.parse("pemandu terima", awake = false))
    }

    @Test fun malayReject() {
        val p = CommandParser(Languages.MALAY)
        assertEquals(Command.REJECT, p.parse("pemandu tolak", awake = false))
    }

    @Test fun mandarinAcceptNativeScript() {
        val p = CommandParser(Languages.MANDARIN)
        assertEquals(Command.ACCEPT, p.parse("司机接单", awake = false))
    }

    @Test fun mandarinRejectNativeScript() {
        val p = CommandParser(Languages.MANDARIN)
        assertEquals(Command.REJECT, p.parse("司机不要", awake = false))
    }

    @Test fun tamilAcceptRomanised() {
        val p = CommandParser(Languages.TAMIL)
        assertEquals(Command.ACCEPT, p.parse("driver sari", awake = false))
    }

    @Test fun switchingLanguageChangesVocabulary() {
        val p = en()
        // "rider" is still a trigger word in Malay audio, but English has no "terima",
        // so the English parser can't turn this into ACCEPT.
        assertEquals(Command.UNCLEAR, p.parse("rider terima", awake = false))
        // After switching, the same words are understood.
        p.setLanguage(Languages.MALAY)
        assertEquals(Command.ACCEPT, p.parse("pemandu terima", awake = false))
    }
}
