package com.example.ridervoice.ai

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Calls Google's Gemini API. The key comes from local.properties or .env, which must never go on GitHub. */
internal class GeminiModel(private val apiKey: String) : TextModel {

    override suspend fun ask(instructions: String, message: String): String? = withContext(Dispatchers.IO) {
        try {
            send(instructions, message)
        } catch (e: IOException) {
            // No internet, or Gemini took too long. Search Logcat for "RiderVoiceAI" to see this.
            Log.w(TAG, "Could not reach Gemini: ${e.message}")
            null
        } catch (e: JSONException) {
            Log.w(TAG, "Gemini sent a reply the app could not read: ${e.message}")
            null
        }
    }

    private fun send(instructions: String, message: String): String? {
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", textPart(instructions)))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", textPart(message))))
        val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 2_500
            connection.readTimeout = 4_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("x-goog-api-key", apiKey)
            connection.outputStream.use { it.write(body.toString().toByteArray()) }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                // Google explains the problem here, for example a wrong key or no free quota left.
                val reason = connection.errorStream?.bufferedReader()?.use { it.readText() }
                Log.w(TAG, "Gemini returned HTTP ${connection.responseCode}: $reason")
                return null
            }
            val response = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            return response.optJSONArray("candidates")?.optJSONObject(0)
                ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")
        } finally {
            connection.disconnect()
        }
    }

    private fun textPart(text: String) = JSONArray().put(JSONObject().put("text", text))

    private companion object {
        const val TAG = "RiderVoiceAI"
        const val ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"
    }
}