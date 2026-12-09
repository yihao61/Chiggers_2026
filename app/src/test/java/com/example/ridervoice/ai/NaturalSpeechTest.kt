package com.example.ridervoice.ai

import com.example.ridervoice.voice.RiderLanguage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NaturalSpeechTest {
    private val english = RiderLanguage.ENGLISH

    private fun assertCommand(expected: Command, vararg phrases: String) {
        for (phrase in phrases) assertEquals(phrase, expected, CommandParser.parse(phrase, awake = false))
    }

    @Test
    fun understandsCommonWaysToSayEachCommand() {
        assertCommand(Command.PICKED_UP, "Rider, yap order has been picked up", "Rider, picked up already", "Rider, I got the food", "Rider, pick up")
        assertCommand(Command.DELIVERED, "Rider, deliver", "Rider, ok delivered liao", "Rider, dropped it off", "Rider, order has been delivered")
        assertCommand(Command.DIRECTIONS, "Rider, open the map", "Rider, navigate", "Rider, map please")
        assertCommand(Command.REPEAT, "Rider, repeat order", "Rider, say that again")
        assertCommand(Command.ACCEPT, "Rider, accept order", "Rider, accept lah")
        assertCommand(Command.REJECT, "Rider, reject order", "Rider, this one too far", "Rider, next one")
    }

    @Test
    fun doesNotActOnNotYetOrUnaddressedSpeech() {
        assertCommand(Command.UNCLEAR, "Rider, not picked up yet", "Rider, I haven't delivered", "Rider, take me through that again")
        assertCommand(Command.NONE, "order has been picked up", "delivered", "open the map")
    }

    @Test
    fun otherGuessesOnlyBlockACommandWhenTheyMeanSomethingElse() {
        fun resolve(vararg guesses: String) = CommandParser.resolve(guesses.toList(), false, english).command
        assertEquals(Command.ACCEPT, resolve("rider accept", "right accept", "rider accepts"))
        assertEquals(Command.DELIVERED, resolve("rider delivered", "writer delivered", "right delivered"))
        assertEquals(Command.UNCLEAR, resolve("rider accept", "rider don't accept"))
        assertEquals(Command.UNCLEAR, resolve("rider accept", "rider i can't accept this"))
        assertEquals(Command.NONE, resolve("right accept", "rider accept"))
    }

    @Test
    fun onlySpeechAfterTheWakeWordCanReachTheAi() {
        fun freeText(text: String, awake: Boolean) = CommandParser.resolve(listOf(text), awake, english).freeText
        assertEquals("aiyo the uncle just passed me the food", freeText("Rider, aiyo the uncle just passed me the food", false))
        assertEquals("the uncle passed me the food", freeText("the uncle passed me the food", true))
        assertNull(freeText("the uncle passed me the food", false))
        assertNull(freeText("Rider, accept", false))
    }

    @Test
    fun assistantOnlyReturnsCommandsThatFitTheSituation() = runBlocking {
        suspend fun ask(reply: String?, text: String, situation: RideSituation) =
            SpeechAssistant { _, _ -> reply }.interpret(text, english, situation)
        assertEquals(Command.PICKED_UP, ask("PICKED_UP\n", "uncle passed me the food", RideSituation.PICKUP))
        assertEquals(Command.UNCLEAR, ask("PICKED_UP", "still not ready", RideSituation.PICKUP))
        assertEquals(Command.UNCLEAR, ask("ACCEPT", "sounds good", RideSituation.DROPOFF))
        assertEquals(Command.UNCLEAR, ask("ACCEPT", "我不要这个", RideSituation.OFFER))
        for (reply in listOf(null, "", "maybe ACCEPT", "accept")) {
            assertEquals(Command.UNCLEAR, ask(reply, "sounds good", RideSituation.OFFER))
        }
        assertEquals(
            Command.UNCLEAR,
            SpeechAssistant { _, _ -> error("no internet") }.interpret("sounds good", english, RideSituation.OFFER)
        )
        for (situation in RideSituation.entries) ask("UNCLEAR", "hello", situation)
    }
}