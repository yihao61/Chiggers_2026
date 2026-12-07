package com.example.ridervoice.ai

import com.example.ridervoice.orders.Order

// JOB: understand full sentences and other languages using an AI model.

object AiInterpreter {

    /**
     * Called when the rider clearly spoke to the app, but CommandParser couldn't work it out.
     * Example: "Rider, hmm this one quite far leh, next one please"
     *
     * Call onResult exactly once, on the main thread, with ACCEPT, REJECT, REPEAT or UNCLEAR.
     * If the AI fails, takes too long or isn't sure, return UNCLEAR so the app asks again.
     * Never guess ACCEPT.
     */
    fun interpret(sentence: String, order: Order, onResult: (Command) -> Unit) {
        // TODO: call the AI model here. For now the app simply asks the rider again.
        onResult(Command.UNCLEAR)
    }
}
