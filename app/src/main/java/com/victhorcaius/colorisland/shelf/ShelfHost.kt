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
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.core.content.FileProvider
import com.victhorcaius.colorisland.util.quietly
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The shelf as a card sees it, on the real island and on the little phone in the app. */
internal interface ShelfHost {
    val items: StateFlow<List<ShelfItem>>
    val thumbs: StateFlow<Map<String, Bitmap>>
    val coming: StateFlow<Int>
    val refused: StateFlow<Boolean>

    fun copy(item: ShelfItem)
    fun open(item: ShelfItem)
    fun share(items: List<ShelfItem>)
    fun remove(items: List<ShelfItem>)

    /** Lets [items] go along with the finger that lies on [view]. False when that does not work. */
    fun dragOut(view: View, items: List<ShelfItem>): Boolean
}

internal val LocalShelf = staticCompositionLocalOf<ShelfHost> { NoShelf }

private object NoShelf : ShelfHost {
    override val items = MutableStateFlow(emptyList<ShelfItem>())
    override val thumbs = MutableStateFlow(emptyMap<String, Bitmap>())
    override val coming = MutableStateFlow(0)
    override val refused = MutableStateFlow(false)
    override fun copy(item: ShelfItem) = Unit
    override fun open(item: ShelfItem) = Unit
    override fun share(items: List<ShelfItem>) = Unit
    override fun remove(items: List<ShelfItem>) = Unit
    override fun dragOut(view: View, items: List<ShelfItem>) = false
}

/** Something that is being dragged across the screen, out of whatever app. */
@Stable
internal class DragLook {
    var on by mutableStateOf(false)

    /** It is above the island. */
    var inside by mutableStateOf(false)

    /** Where the finger is, window px. */
    var at by mutableStateOf(Offset.Zero)
}

internal val LocalDrag = staticCompositionLocalOf { DragLook() }

/** The real one. */
internal class PhoneShelf(private val context: Context) : ShelfHost {
    override val items get() = Shelf.items
    override val thumbs get() = Shelf.thumbs
    override val coming get() = Shelf.coming
    override val refused get() = Shelf.refused

    override fun copy(item: ShelfItem) {
        quietly { context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clipOf(listOf(item)) ?: return) }
    }

    override fun open(item: ShelfItem) {
        val view = when {
            item.kind == ShelfKind.Link -> Intent(Intent.ACTION_VIEW, Uri.parse(item.text.trim()))
            else -> uriOf(item)?.let { Intent(Intent.ACTION_VIEW).setDataAndType(it, item.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        } ?: return share(listOf(item))
        quietly { context.startActivity(view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } ?: share(listOf(item))
    }

    override fun share(items: List<ShelfItem>) {
        val clip = clipOf(items) ?: return
        val files = items.mapNotNull(::uriOf)
        val texts = items.filter { it.file == null }.joinToString("\n") { it.text }
        val send = Intent(if (files.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND)
        send.type = when {
            files.isEmpty() -> "text/plain"
            else -> items.filter { it.file != null }.map { it.mime }.distinct().let { types ->
                types.singleOrNull() ?: types.map { it.substringBefore('/') }.distinct().singleOrNull()?.let { "$it/*" } ?: "*/*"
            }
        }
        if (texts.isNotEmpty()) send.putExtra(Intent.EXTRA_TEXT, texts)
        if (files.size > 1) send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files)) else files.firstOrNull()?.let { send.putExtra(Intent.EXTRA_STREAM, it) }
        send.clipData = clip
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        quietly { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
    }

    override fun remove(items: List<ShelfItem>) = Shelf.remove(items.map { it.id })

    override fun dragOut(view: View, items: List<ShelfItem>): Boolean = quietly(false) {
        val clip = clipOf(items) ?: return@quietly false
        val shadow = ShelfShadow(view, items, thumbs.value)
        view.startDragAndDrop(clip, shadow, OWN, View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ or View.DRAG_FLAG_OPAQUE)
    }

    private fun uriOf(item: ShelfItem): Uri? = Shelf.fileOf(item)?.let { file -> quietly { FileProvider.getUriForFile(context, "${context.packageName}.shelf", file) } }

    /** As an app would put it on the clipboard. */
    private fun clipOf(items: List<ShelfItem>): ClipData? {
        val parts = items.mapNotNull { item ->
            if (item.file == null) ClipData.Item(item.text, item.html) else uriOf(item)?.let { ClipData.Item(it) }
        }
        if (parts.isEmpty()) return null
        val types = items.flatMap { if (it.html != null) listOf(ClipDescription.MIMETYPE_TEXT_PLAIN, ClipDescription.MIMETYPE_TEXT_HTML) else listOf(it.mime) }.distinct()
        return ClipData(ClipDescription("ColorIsland", types.toTypedArray()), parts.first()).also { clip -> parts.drop(1).forEach(clip::addItem) }
    }

    companion object {
        /** Marks what comes from the shelf itself: it is not offered to be put there again. */
        val OWN = Any()
    }
}
