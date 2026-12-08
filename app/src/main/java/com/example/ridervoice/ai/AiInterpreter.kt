package com.example.ridervoice.ai

import com.example.ridervoice.voice.RiderLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** Integration point for a provider that returns one of ACCEPT, REJECT, REPEAT, or UNCLEAR. */
internal fun interface SentenceClassifier {
    suspend fun classify(text: String, language: RiderLanguage): String?
}

internal class AiInterpreter(
    private val classifier: SentenceClassifier = SentenceClassifier { _, _ -> null },
    private val timeoutMs: Long = 2_500L
) {
    suspend fun interpret(candidate: SentenceCandidate): Command {
        val label = try {
            withTimeoutOrNull(timeoutMs) { classifier.classify(candidate.text, candidate.language) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        val command = when (label?.trim()) {
            "ACCEPT" -> Command.ACCEPT
            "REJECT" -> Command.REJECT
            "REPEAT" -> Command.REPEAT
            else -> Command.UNCLEAR
        }
        return if (command == candidate.intent) command else Command.UNCLEAR
    }
}
