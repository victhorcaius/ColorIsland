/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */
package com.victhorcaius.colorisland.util

import android.content.Context
import android.os.Build
import android.os.PerformanceHintManager
import android.os.Process
import android.os.SystemClock
import android.view.Choreographer
import androidx.annotation.RequiresApi

/**
 * Tells Android that the island is about to move. A phone at rest runs its processor slowly and goes faster only once
 * frames have come too late, and the app in front is the only one it looks after by itself. A phone that does not listen
 * to such hints stays as it is.
 */
internal class Boost(private val context: Context) {
    private var hints: Any? = null
    private var target = 0L
    private var until = 0L
    private var running = false

    private val frame = Choreographer.FrameCallback { step() }

    /** On the thread that draws, and only once something has been drawn: the other thread does not exist before that. */
    fun prepare(rate: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || hints != null) return
        target = (1_000_000_000L / rate.coerceIn(30f, 240f)).toLong()
        hints = quietly { open() }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun open(): Any? {
        val threads = listOfNotNull(Process.myTid(), Smoothness.renderThread()).toIntArray()
        return context.getSystemService(PerformanceHintManager::class.java)?.createHintSession(threads, target)
    }

    fun start() {
        if (hints == null) return
        until = SystemClock.uptimeMillis() + LONGEST_MS
        if (running) return
        running = true
        step()
    }

    fun stop() {
        until = 0L
    }

    /** Told as a little late: the clock is to go up before the first frame really is. */
    private fun step() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || SystemClock.uptimeMillis() >= until) {
            running = false
            return
        }
        quietly { (hints as? PerformanceHintManager.Session)?.reportActualWorkDuration(target * 5 / 4) }
        Choreographer.getInstance().postFrameCallback(frame)
    }

    fun close() {
        stop()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) quietly { (hints as? PerformanceHintManager.Session)?.close() }
        hints = null
    }

    private companion object {
        /** No movement takes longer; a finger that rests on the island needs no fast processor. */
        const val LONGEST_MS = 1_200L
    }
}
