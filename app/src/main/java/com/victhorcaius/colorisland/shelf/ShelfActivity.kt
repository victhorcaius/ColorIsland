/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */
package com.victhorcaius.colorisland.shelf

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager

/** Puts on the shelf what an app shares: the way for all those apps that let nothing be dragged. There is nothing to see of it. */
class ShelfActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        val clip = contents(intent) ?: return finish()
        Shelf.start(this)
        // The right to read it lasts as long as this activity
        Shelf.put(clip) { runOnUiThread(::finish) }
    }

    @Suppress("DEPRECATION")
    private fun contents(from: Intent): ClipData? {
        from.clipData?.takeIf { it.itemCount > 0 }?.let { return it }
        val files = from.getParcelableArrayListExtra<android.net.Uri>(Intent.EXTRA_STREAM).takeIf { from.action == Intent.ACTION_SEND_MULTIPLE }
            ?: listOfNotNull(from.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM).takeIf { from.action == Intent.ACTION_SEND })
        if (files.isNotEmpty()) return ClipData(null, arrayOf(from.type ?: ShelfReader.ANY), ClipData.Item(files.first())).also { clip ->
            files.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        }
        return from.getCharSequenceExtra(Intent.EXTRA_TEXT)?.let { ClipData.newPlainText(null, it) }
    }
}
