package com.example.ridervoice.ai

import com.example.ridervoice.voice.RiderLanguage
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AiInterpreterTest {
    private val candidate = SentenceCandidate("i'd like to accept this order", RiderLanguage.ENGLISH, Command.ACCEPT)

    @Test
    fun acceptsOnlyAWellFormedMatchingLabel() = runBlocking {
        assertEquals(Command.ACCEPT, AiInterpreter({ _, _ -> "ACCEPT" }).interpret(candidate))
        for (label in listOf(null, "", "accept", "REJECT", "WAKE_ONLY", "{\"command\":\"ACCEPT\"}")) {
            assertEquals(Command.UNCLEAR, AiInterpreter({ _, _ -> label }).interpret(candidate))
        }
    }

    @Test
    fun usesTheLocalSentenceMatchWithoutAProvider() = runBlocking {
        assertEquals(Command.ACCEPT, AiInterpreter().interpret(candidate))
    }

    @Test
    fun mapsProviderErrorsAndTimeoutToUnclear() = runBlocking {
        assertEquals(Command.UNCLEAR, AiInterpreter({ _, _ -> error("synthetic network failure") }).interpret(candidate))
        assertEquals(
            Command.UNCLEAR,
            AiInterpreter({ _, _ -> awaitCancellation() }, timeoutMs = 20).interpret(candidate)
        )
    }
}
