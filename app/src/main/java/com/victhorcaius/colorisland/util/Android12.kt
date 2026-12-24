/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.content.ClipData
import android.media.AudioManager
import android.os.Build
import android.view.OnReceiveContentListener
import android.view.View
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import java.util.concurrent.Executor

/**
 * What names types that Android 11 does not have. They stay in here, untouched by the shrinker ([Keep]): moved into a class
 * that older phones load as well, such a type keeps that whole class from starting there.
 */
@Keep
@RequiresApi(Build.VERSION_CODES.S)
internal object Android12 {
    /** The answer is for [forgetMode]. */
    fun watchMode(audio: AudioManager, on: Executor, told: (Int) -> Unit): Any =
        AudioManager.OnModeChangedListener { told(it) }.also { audio.addOnModeChangedListener(on, it) }

    fun forgetMode(audio: AudioManager, watch: Any) {
        (watch as? AudioManager.OnModeChangedListener)?.let(audio::removeOnModeChangedListener)
    }

    /** What is let go above [view]: the contents, and the right to read them for as long as somebody holds on to it. */
    fun receive(view: View, types: Array<String>, take: (ClipData, Any) -> Unit) = view.setOnReceiveContentListener(
        types, OnReceiveContentListener { _, contents ->
            take(contents.clip, contents)
            null
        }
    )
}
