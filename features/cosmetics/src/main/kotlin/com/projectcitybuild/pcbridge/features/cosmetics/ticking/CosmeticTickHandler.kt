package com.projectcitybuild.pcbridge.features.cosmetics.ticking

/**
 * Shows cosmetics that change with the time or with the position of the player.
 * Bind implementations to this interface.
 *
 * Do not make a different timer for cosmetics: with one loop, the server
 * finds the movement and the viewers of each player one time.
 */
interface CosmeticTickHandler {
    /**
     * Runs on the main thread, approximately 8 times in each second. Read only
     * from memory.
     */
    fun tick(frame: CosmeticFrame)

    /**
     * Removes all that the players still see. Runs on the main thread before a
     * hot reload. After this, [tick] does not run again.
     */
    fun stop() = Unit
}
