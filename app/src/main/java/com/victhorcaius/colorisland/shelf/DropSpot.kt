/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */
package com.victhorcaius.colorisland.shelf

import android.content.ClipData
import android.os.Build
import android.view.DragEvent
import android.view.View
import androidx.compose.ui.geometry.Offset
import com.victhorcaius.colorisland.util.Android12
import com.victhorcaius.colorisland.util.quietly

/**
 * Hears of everything that is dragged on the phone, and takes what is let go above the island. Android tells the windows of
 * the system about each drag that may leave its app; no right of any kind is needed for that.
 */
internal class DropSpot(private val look: DragLook, private val side: Side) : View.OnDragListener {
    interface Side {
        /** Whether the shelf may offer itself now. */
        fun wanted(): Boolean
        fun begins()
        fun inside(on: Boolean)

        /** [dropped]: it was let go here. */
        fun ends(dropped: Boolean)
    }

    private var taken = false

    fun attach(view: View) {
        view.setOnDragListener(this)
        // With the contents comes the right to read them, and Android's own way of handing them over takes care of it
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Android12.receive(view, TYPES, ::take)
    }

    override fun onDrag(view: View, event: DragEvent): Boolean {
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> {
                if (event.localState === PhoneShelf.OWN || !side.wanted()) return false
                taken = false
                look.at = Offset(event.x, event.y)
                look.inside = false
                look.on = true
                side.begins()
            }
            DragEvent.ACTION_DRAG_ENTERED -> inside(true)
            DragEvent.ACTION_DRAG_LOCATION -> {
                look.at = Offset(event.x, event.y)
                inside(true)
            }
            DragEvent.ACTION_DRAG_EXITED -> inside(false)
            DragEvent.ACTION_DROP -> {
                look.at = Offset(event.x, event.y)
                // Not dealt with here, Android hands the contents to the listener above
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return false
                val right = quietly { permission(event) }
                val clip = event.clipData ?: return false
                take(clip, right)
            }
            DragEvent.ACTION_DRAG_ENDED -> end()
        }
        return true
    }

    /** The window goes, and with it whoever would have told the end. */
    fun forget() = end()

    private fun inside(on: Boolean) {
        if (look.inside == on) return
        look.inside = on
        side.inside(on)
    }

    private fun take(clip: ClipData, right: Any?) {
        taken = true
        Shelf.put(clip, right)
    }

    private fun end() {
        if (!look.on) return
        look.on = false
        look.inside = false
        side.ends(taken)
    }

    private companion object {
        /** Everything there is; Android does not accept that said with a single star. */
        val TYPES = arrayOf("image/*", "video/*", "audio/*", "text/*", "application/*", "font/*", "model/*", "message/*", "multipart/*")
    }

    /** What Android 12 does by itself. */
    private fun permission(event: DragEvent): Any? {
        val type = Class.forName("android.view.DragAndDropPermissions")
        val right = type.getMethod("obtain", DragEvent::class.java).invoke(null, event) ?: return null
        type.methods.first { it.name == "takeTransient" && it.parameterCount == 0 }.invoke(right)
        return right
    }
}
