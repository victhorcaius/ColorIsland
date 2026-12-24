/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The unlock animation. It plays only what system UI reports through the module: a face scan while the phone really
 * looks for a face, a fingerprint when a finger was used. With neither set up there is nothing to report, so nothing plays
 */
object UnlockScan {
    enum class Kind { Face, Finger }

    enum class Verdict {
        /** Still looking. */
        None,
        Match,
        Fail,

        /** The phone stopped looking, nobody was there. */
        Gone
    }

    data class State(
        val session: Int = 0,
        val active: Boolean = false,
        val kind: Kind = Kind.Face,
        val verdict: Verdict = Verdict.None,
        /** When it began (elapsed time). */
        val at: Long = 0L,
        /** When the last one that matched came. */
        val matchedAt: Long = Long.MIN_VALUE / 2
    )

    /** Switched on by the user, see the event list. */
    @Volatile var enabled = false

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun onEvent(event: Int) {
        if (!enabled) return
        val now = SystemClock.elapsedRealtime()
        _state.update { next(it, event, now) }
    }

    /** Shows one without the phone being unlocked, for the app's preview. */
    fun demo(kind: Kind) = _state.update { begin(it, kind, Verdict.None, SystemClock.elapsedRealtime()) }

    fun demoMatch() = _state.update { if (it.active && it.verdict == Verdict.None) it.copy(verdict = Verdict.Match) else it }

    fun finish(session: Int) = _state.update { if (it.session == session) it.copy(active = false) else it }

    /** One match can be told twice: by the lock screen and by a prompt, or right after the scan began anew. */
    private const val SAME_MATCH_MS = 1_500L

    /** The screen can stay off after a finger that did not match: nobody plays that one, and nobody ends it. */
    private const val FORGOTTEN_MS = 10_000L

    /** Later than this it is no longer about the unlock the user just made. */
    fun stale(state: State): Boolean = SystemClock.elapsedRealtime() - state.at > STALE_MS
    private const val STALE_MS = 2_500L

    private fun begin(from: State, kind: Kind, verdict: Verdict, now: Long) =
        State(from.session + 1, true, kind, verdict, now, if (verdict == Verdict.Match) now else from.matchedAt)

    internal fun next(s: State, event: Int, now: Long): State {
        val active = s.active && now - s.at < FORGOTTEN_MS
        val open = active && s.verdict == Verdict.None
        val repeated = now - s.matchedAt < SAME_MATCH_MS
        return when (event) {
            UNLOCK_FACE_START -> if (active || repeated) s else begin(s, Kind.Face, Verdict.None, now)
            UNLOCK_FACE_MATCH -> when {
                repeated -> s
                open && s.kind == Kind.Face -> s.copy(verdict = Verdict.Match, matchedAt = now)
                else -> begin(s, Kind.Face, Verdict.Match, now)
            }
            UNLOCK_FACE_FAIL -> if (open && s.kind == Kind.Face) s.copy(verdict = Verdict.Fail) else s
            UNLOCK_FACE_STOP -> if (open && s.kind == Kind.Face) s.copy(verdict = Verdict.Gone) else s
            UNLOCK_FINGER_MATCH -> if (repeated) s else begin(s, Kind.Finger, Verdict.Match, now)
            // While a face scan runs a badly placed finger is no reason to end it
            UNLOCK_FINGER_FAIL -> if (active || repeated) s else begin(s, Kind.Finger, Verdict.Fail, now)
            else -> s
        }
    }

    // What the module of the root edition tells. Nobody tells it here, so nothing of this ever plays
    internal const val UNLOCK_FACE_START = 1
    internal const val UNLOCK_FACE_MATCH = 2
    internal const val UNLOCK_FACE_FAIL = 3
    internal const val UNLOCK_FACE_STOP = 4
    internal const val UNLOCK_FINGER_MATCH = 5
    internal const val UNLOCK_FINGER_FAIL = 6
}
