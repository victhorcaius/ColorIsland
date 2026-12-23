/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.os.Handler
import android.os.HandlerThread
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A thread for one kind of question. To ask Android which windows there are, or whose they are, can take as long as the
 * app in question needs to answer, and one that is just starting needs very long: the island would stand still meanwhile.
 * Asked again before it has begun it answers once; asked while it works it looks once more afterwards.
 */
internal class SideThread(name: String) {
    private val thread = HandlerThread(name).apply { start() }
    private val handler = Handler(thread.looper)
    private val asked = AtomicBoolean(false)

    fun ask(question: () -> Unit) {
        if (asked.getAndSet(true)) return
        val taken = handler.post {
            asked.set(false)
            runCatchingLogged(thread.name, "Not answered") { question() }
        }
        if (!taken) asked.set(false)
    }

    fun stop() {
        thread.quitSafely()
    }
}
