/**
 * Soundsphere Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.soundsphere.shared.mascot

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BeatTrackerTest {
    private val rate = 44_100

    /** A kick on every beat, a quieter hat between beats and a little noise. */
    private fun drums(
        bpm: Double,
        firstBeat: Double,
        random: Random,
    ): (Double) -> Float {
        val period = 60 / bpm
        return { time ->
            val sinceKick = (time - firstBeat).mod(period)
            val sinceHat = (time - firstBeat + period / 2).mod(period)
            val kick = 0.7 * exp(-sinceKick * 18) * sin(2 * PI * 60 * sinceKick)
            val hat = 0.12 * exp(-sinceHat * 60) * (random.nextDouble() * 2 - 1)
            (kick + hat + 0.02 * (random.nextDouble() * 2 - 1)).toFloat()
        }
    }

    private fun BeatTracker.play(
        startUs: Long,
        seconds: Double,
        sound: (Double) -> Float,
    ) {
        val frames = (seconds * rate).toInt()
        for (first in 0 until frames step 1024) {
            val positionUs = startUs + first * 1_000_000L / rate
            add(positionUs, rate, min(1024, frames - first)) { sound(startUs / 1e6 + (first + it).toDouble() / rate) }
        }
    }

    private fun assertOnBeat(
        grid: BeatGrid,
        beatSeconds: Double,
    ) {
        val phase = grid.phaseAt((beatSeconds * 1_000_000).toLong())
        assertTrue(min(phase, 1 - phase) < 0.1f, "phase $phase at $beatSeconds")
    }

    @Test
    fun `finds tempo and beat`() {
        for (bpm in listOf(90.0, 104.0, 128.0, 150.0)) {
            val tracker = BeatTracker()
            tracker.play(20_000_000, 8.0, drums(bpm, 20.13, Random(1)))
            val grid = tracker.grid
            assertNotNull(grid, "no beat at $bpm")
            assertEquals(bpm, 60e6 / grid.periodUs, bpm * 0.02)
            assertOnBeat(grid, 20.13 + 12 * 60 / bpm)
        }
    }

    @Test
    fun `slow songs may count double but stay on the beat`() {
        val tracker = BeatTracker()
        tracker.play(20_000_000, 8.0, drums(75.0, 20.13, Random(1)))
        val bpm = 60e6 / tracker.grid!!.periodUs
        assertEquals(75.0, if (bpm > 110) bpm / 2 else bpm, 1.5)
        assertOnBeat(tracker.grid!!, 20.13 + 9 * 60 / 75.0)
    }

    @Test
    fun `starts again after a jump in the song`() {
        val tracker = BeatTracker()
        tracker.play(0, 8.0, drums(120.0, 0.0, Random(1)))
        assertNotNull(tracker.grid)
        tracker.play(60_000_000, 1.0, drums(90.0, 60.2, Random(1)))
        assertNull(tracker.grid)
        tracker.play(61_000_000, 7.0, drums(90.0, 60.2, Random(1)))
        assertOnBeat(tracker.grid!!, 60.2 + 9 * 60 / 90.0)
    }

    @Test
    fun `finds no beat in silence or steady noise`() {
        val silent = BeatTracker()
        silent.play(0, 8.0) { 0f }
        assertNull(silent.grid)
        for (seed in 1..6) {
            val random = Random(seed)
            val noisy = BeatTracker()
            noisy.play(0, 8.0) { random.nextFloat() - 0.5f }
            assertNull(noisy.grid, "beat in noise $seed")
        }
    }

    /** Two seconds of 16-bit stereo drums at a time, as the player hands them over. */
    private fun SongBeat.play(
        player: HeardPosition,
        seconds: Int,
        bpm: Double,
    ) {
        val sound = drums(bpm, 0.0, Random(1))
        for (first in 0 until seconds * rate step 1024) {
            val data = ByteArray(1024 * 4)
            for (frame in 0 until 1024) {
                val value = (sound((first + frame).toDouble() / rate) * 32767).toInt()
                for (channel in 0..1) {
                    data[frame * 4 + channel * 2] = value.toByte()
                    data[frame * 4 + channel * 2 + 1] = (value shr 8).toByte()
                }
            }
            accept(player, data, 2, rate, first.toLong())
        }
    }

    @Test
    fun `reads the player's sound and a fading song does not take the beat back`() {
        val old = HeardPosition { 6_000 }
        val new = HeardPosition { 6_000 }
        SongBeat.isWanted = false
        SongBeat.play(old, 8, 120.0)
        assertNull(SongBeat.current())

        SongBeat.isWanted = true
        SongBeat.play(old, 8, 120.0)
        val beat = assertNotNull(SongBeat.current())
        assertEquals(0.5f, beat.periodSeconds, 0.01f)
        assertTrue(min(beat.phase, 1 - beat.phase) < 0.1f, "phase ${beat.phase}")

        SongBeat.play(new, 8, 90.0)
        SongBeat.play(old, 1, 120.0)
        assertEquals(60 / 90f, assertNotNull(SongBeat.current()).periodSeconds, 0.02f)
        SongBeat.isWanted = false
    }
}
