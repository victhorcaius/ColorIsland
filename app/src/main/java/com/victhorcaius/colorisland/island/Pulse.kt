/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import android.os.SystemClock
import android.view.Choreographer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Turns so slow that a dot moves by less than its own size from one of these to the next. */
internal const val SLOW_BEATS = 30
internal const val BEATS = 60

/**
 * Who is due in which frame. What runs side by side comes in the same frames, and each beat is counted from the frame of the
 * one before, so they are even on any screen, which a mere wait of so many milliseconds is not. [ask]: for the first frame
 * after that time, or for none any more; both times in ns.
 */
internal class Beats(private val clock: () -> Long, private val ask: (Long?) -> Unit) {
    /** Told the time of the frame a beat is drawn in; answers how many beats a second there have to be from then on. */
    class Follower internal constructor(internal val step: (Long) -> Int, internal var due: Long) {
        internal var period = 0L
    }

    private val all = ArrayList<Follower>()
    private var asked: Long? = null

    fun follow(step: (Long) -> Int): Follower {
        // With the next beat of the others when that is near, and they stay together from then on
        val now = clock()
        val next = all.minOfOrNull { it.due }?.takeIf { it - now < NEAR } ?: now
        return Follower(step, next).also {
            all += it
            book()
        }
    }

    fun leave(follower: Follower) {
        all -= follower
        if (all.isEmpty()) book()
    }

    /** The frame that was asked for is drawn now. */
    fun frame(now: Long) {
        asked = null
        for (i in all.indices) {
            val f = all.getOrNull(i) ?: break
            if (f.due > now + maxOf(EARLY, f.period * 3 / 10)) continue
            f.period = 1_000_000_000L / f.step(now)
            f.due = now + f.period
        }
        book()
    }

    private fun book() {
        val due = all.minOfOrNull { it.due - EARLY }
        if (due == asked) return
        asked = due
        ask(due)
    }

    private companion object {
        /** Half a frame of a fast screen: the frame next to the beat is the one, be it a little before or after. */
        const val EARLY = 4_000_000L
        const val NEAR = 35_000_000L
    }
}

/**
 * The one clock for everything that goes on moving for as long as it is there, such as a cover that turns or the words of a
 * song. A capsule that plays music all day must not have the phone draw every frame there is, nor wake it more than once for
 * a picture: what is drawn is decided in that very frame, without another thread or a second round. Only for the main thread.
 */
internal object Pulse {
    private val beats = Beats({ SystemClock.uptimeMillis() * MS }) { from ->
        val frames = Choreographer.getInstance()
        frames.removeFrameCallback(frame)
        if (from != null) frames.postFrameCallbackDelayed(frame, (from / MS - SystemClock.uptimeMillis()).coerceAtLeast(0L))
    }

    // All in one: whoever shows any of it hears of it once, and still draws it in this frame
    private val frame: Choreographer.FrameCallback = Choreographer.FrameCallback { now -> Snapshot.withMutableSnapshot { beats.frame(now) } }

    fun follow(step: (Long) -> Int): Beats.Follower = beats.follow(step)
    fun leave(follower: Beats.Follower) = beats.leave(follower)

    private const val MS = 1_000_000L
}

/** Follows the [Pulse] with [step] while [run], and only as long as what it belongs to is on the screen. Anew for other [keys]. */
@Composable
internal fun OnBeats(run: Boolean, vararg keys: Any?, step: (Long) -> Int) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, run, *keys) {
        var follower: Beats.Follower? = null
        fun rest() {
            follower?.let(Pulse::leave)
            follower = null
        }
        // Hears at once of what has been already
        val watch = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START && follower == null) follower = Pulse.follow(step)
            if (event == Lifecycle.Event.ON_STOP) rest()
        }
        if (run) lifecycle.addObserver(watch)
        onDispose {
            lifecycle.removeObserver(watch)
            rest()
        }
    }
}

/** Seconds, running only while [run], [rate] times a second. */
@Composable
internal fun rememberSeconds(run: Boolean, rate: Int = SLOW_BEATS): () -> Float {
    var t by remember { mutableFloatStateOf(0f) }
    val last = remember { longArrayOf(0L) }
    OnBeats(run, rate) { now ->
        if (last[0] != 0L) t += ((now - last[0]) / 1e9f).coerceIn(0f, 0.1f)
        last[0] = now
        rate
    }
    return remember { { t } }
}
