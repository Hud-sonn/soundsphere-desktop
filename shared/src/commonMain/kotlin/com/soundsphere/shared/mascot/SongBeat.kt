/**
 * Soundsphere Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.soundsphere.shared.mascot

import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** [phase] runs from 0 on a beat to 1 at the next, [periodSeconds] later. */
data class Beat(
    val phase: Float,
    val periodSeconds: Float,
)

/** Where the sound that is heard right now comes from. */
fun interface HeardPosition {
    fun positionMs(): Long
}

/**
 * The beat of the song that is playing. The player hands over its sound on the way out, and nothing is worked out
 * unless [isWanted] is true.
 */
object SongBeat {
    /** Turned on only while something on screen moves to the music. */
    @Volatile
    var isWanted = false

    private class Source(
        val player: HeardPosition,
    ) {
        val tracker = BeatTracker()

        @Volatile
        var lastSound = TimeSource.Monotonic.markNow()
    }

    @Volatile
    private var source: Source? = null

    /** The song that faded out last. Its final seconds must not take the beat back from the new one. */
    private var faded: HeardPosition? = null

    /**
     * Takes the 16-bit little-endian [data] that starts at [startFrame] of the song. While two songs fade into each
     * other, the one that started last sets the beat.
     */
    fun accept(
        player: HeardPosition,
        data: ByteArray,
        channels: Int,
        rate: Int,
        startFrame: Long,
    ) {
        if (!isWanted || channels <= 0 || rate <= 0) return
        val current = sourceOf(player) ?: return
        current.lastSound = TimeSource.Monotonic.markNow()
        val frameBytes = channels * 2
        val lastChannel = (channels.coerceAtMost(2) - 1) * 2
        current.tracker.add(startFrame * 1_000_000 / rate, rate, data.size / frameBytes) { frame ->
            val at = frame * frameBytes
            (data.sampleAt(at) + data.sampleAt(at + lastChannel)) / 65536f
        }
    }

    /** The beat that is audible now, or null when the music has no clear one. */
    fun current(): Beat? {
        val current = source ?: return null
        val grid = current.tracker.grid ?: return null
        return Beat(grid.phaseAt(current.player.positionMs() * 1000), grid.periodUs / 1_000_000f)
    }

    private fun sourceOf(player: HeardPosition): Source? {
        val current = source
        if (current?.player === player) return current
        if (player === faded && current != null && current.lastSound.elapsedNow() < SILENT_AFTER) return null
        faded = current?.player
        return Source(player).also { source = it }
    }

    private fun ByteArray.sampleAt(index: Int) = (this[index].toInt() and 0xff) or (this[index + 1].toInt() shl 8)

    private val SILENT_AFTER = 3.seconds
}
