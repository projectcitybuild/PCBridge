package com.projectcitybuild.pcbridge.runtime.chat

/**
 * Sends the chat messages of players to a destination that is not in the game.
 *
 * Bind implementations to this interface. The chat listener calls each
 * implementation one time for each message.
 */
fun interface ChatForwarder {
    /**
     * Do not block in this function, because it runs while the server handles
     * the message.
     */
    fun forwardChat(
        displayName: String,
        message: String,
    )
}
