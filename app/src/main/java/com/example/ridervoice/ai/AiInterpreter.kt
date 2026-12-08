package com.example.ridervoice.ai

<<<<<<< HEAD
import android.os.Handler
import android.os.Looper
import com.example.ridervoice.BuildConfig
import com.example.ridervoice.orders.Order
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

// JOB: understand full sentences and other languages using an AI model (Gemini).
//
// This is the fallback: CommandParser handles the quick, common phrases offline. Only when it
// can't work out a sentence does the app send it here. We ask Gemini to classify the sentence
// into exactly one of ACCEPT / REJECT / REPEAT / UNCLEAR and nothing else.

object AiInterpreter {

    // Fast, cheap model that's good enough for one-word classification.
    private const val MODEL = "gemini-2.0-flash"
    private const val ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"

    // If Gemini is slow, we stop waiting and ask the rider again rather than leave them hanging.
    private const val TIMEOUT_MS = 6_000

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

=======
import com.example.ridervoice.orders.Order

// JOB: understand full sentences and other languages using an AI model.

object AiInterpreter {

>>>>>>> e7a3cbb4ebcf987000f0988727f9ae1bf1149166
    /**
     * Called when the rider clearly spoke to the app, but CommandParser couldn't work it out.
     * Example: "Rider, hmm this one quite far leh, next one please"
     *
<<<<<<< HEAD
     * Calls onResult exactly once, on the main thread, with ACCEPT, REJECT, REPEAT or UNCLEAR.
     * If the AI fails, takes too long or isn't sure, returns UNCLEAR so the app asks again.
     * Never guesses ACCEPT.
     */
    fun interpret(sentence: String, order: Order, language: Language, onResult: (Command) -> Unit) {
        val key = BuildConfig.GEMINI_API_KEY
        if (key.isBlank() || sentence.isBlank()) {
            main.post { onResult(Command.UNCLEAR) }
            return
        }

        // Guard so onResult runs once even if the timeout and the network both fire.
        val done = AtomicBoolean(false)
        fun finish(command: Command) {
            if (done.compareAndSet(false, true)) main.post { onResult(command) }
        }

        // Safety net: if nothing comes back in time, treat it as unclear.
        main.postDelayed({ finish(Command.UNCLEAR) }, TIMEOUT_MS.toLong())

        worker.execute {
            val command = try {
                classify(sentence, order, language, key)
            } catch (e: Exception) {
                Command.UNCLEAR
            }
            finish(command)
        }
    }

    /** One blocking HTTPS call to Gemini. Returns a Command; any problem becomes UNCLEAR. */
    private fun classify(sentence: String, order: Order, language: Language, key: String): Command {
        val body = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userPrompt(sentence, order, language))))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0)            // deterministic, no creativity
                put("maxOutputTokens", 4)         // one short word is all we want
                put("candidateCount", 1)
            })
        }

        val conn = (URL("$ENDPOINT?key=$key").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }

        return try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return Command.UNCLEAR
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            toCommand(extractText(text))
        } finally {
            conn.disconnect()
        }
    }

    /** Pulls the model's reply text out of the Gemini response JSON. */
    private fun extractText(json: String): String =
        JSONObject(json)
            .optJSONArray("candidates")?.optJSONObject(0)
            ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)
            ?.optString("text").orEmpty()

    /** Maps the model's word to a Command. Anything unexpected is UNCLEAR, never a guessed ACCEPT. */
    private fun toCommand(reply: String): Command =
        when (reply.trim().uppercase().filter { it.isLetter() }) {
            "ACCEPT" -> Command.ACCEPT
            "REJECT" -> Command.REJECT
            "REPEAT" -> Command.REPEAT
            else -> Command.UNCLEAR
        }

    private val SYSTEM_PROMPT = """
        You help a food-delivery rider handle one order hands-free while driving.
        The rider just said something and you must decide what they meant about THIS order.

        Reply with EXACTLY ONE of these words and nothing else, no punctuation, no explanation:
        ACCEPT  - the rider wants to take the order
        REJECT  - the rider wants to skip, decline or pass on the order
        REPEAT  - the rider wants to hear the order details again
        UNCLEAR - anything else, or you are not sure

        The rider may speak English, Mandarin, Malay, Tamil, Singlish, or a mix, and the speech
        may be mis-transcribed. Judge intent, not exact words. Treat phrases like "too far",
        "not worth", "next one", "pass", "skip" as REJECT; "take it", "ok lah", "can", "confirm"
        as ACCEPT; "say again", "what was that" as REPEAT.

        Safety rule: if there is any real doubt, answer UNCLEAR. Never answer ACCEPT unless the
        rider clearly wants the order, because wrongly accepting costs the rider money.
    """.trimIndent()

    private fun userPrompt(sentence: String, order: Order, language: Language): String =
        """
        Order: ${order.spoken(language)}
        The rider said: "$sentence"
        Your one-word answer:
        """.trimIndent()
=======
     * Call onResult exactly once, on the main thread, with ACCEPT, REJECT, REPEAT or UNCLEAR.
     * If the AI fails, takes too long or isn't sure, return UNCLEAR so the app asks again.
     * Never guess ACCEPT.
     */
    fun interpret(sentence: String, order: Order, onResult: (Command) -> Unit) {
        // TODO: call the AI model here. For now the app simply asks the rider again.
        onResult(Command.UNCLEAR)
    }
>>>>>>> e7a3cbb4ebcf987000f0988727f9ae1bf1149166
}
