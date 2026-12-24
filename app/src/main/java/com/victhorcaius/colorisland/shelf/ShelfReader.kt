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
import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.victhorcaius.colorisland.util.quietly
import java.io.File
import java.util.UUID
import kotlin.math.max

/** Reads what an app hands over and makes the shelf's own copy of it. Everything in here takes its time. */
internal class ShelfReader(
    private val context: Context,
    private val folder: File,
    /** For what the app has shown but given no right to read. True when the file was written. */
    private val deeper: (Uri, File) -> Boolean = { _, _ -> false }
) {
    private val resolver: ContentResolver get() = context.contentResolver

    /** At most [most] of what is in [clip]. */
    fun read(clip: ClipData, most: Int): List<ShelfItem> {
        val types = clip.description?.let { d -> (0 until d.mimeTypeCount).map(d::getMimeType) }.orEmpty()
        return (0 until clip.itemCount).asSequence().mapNotNull { quietly { read(clip.getItemAt(it), types) } }.take(most).toList()
    }

    private fun read(item: ClipData.Item, types: List<String>): ShelfItem? {
        val uri = item.uri
        // Besides the picture itself apps like to add its address or its caption
        if (uri != null && readable(uri)) copy(uri, types)?.let { return it }
        val text = item.text?.toString()?.takeIf { it.isNotBlank() } ?: uri?.takeUnless { it.scheme in FILES }?.toString() ?: item.htmlText?.let(::plain)?.takeIf { it.isNotBlank() } ?: return null
        val link = ShelfItem.isLink(text)
        return ShelfItem(
            newId(), if (link) ShelfKind.Link else ShelfKind.Text, text.trim().lineSequence().first().take(80), "text/plain", text.take(MOST_TEXT),
            item.htmlText?.take(MOST_TEXT)?.takeIf { !link }
        )
    }

    /** Files only where the user keeps theirs: another app must not talk the island into handing out its own. */
    private fun readable(uri: Uri): Boolean = when (uri.scheme) {
        "content" -> true
        "file" -> quietly(false) { File(uri.path.orEmpty()).canonicalPath.startsWith("/storage/") }
        else -> false
    }

    @Suppress("DEPRECATION")
    private fun plain(html: String) = android.text.Html.fromHtml(html).toString().trim()

    private fun copy(uri: Uri, types: List<String>): ShelfItem? {
        val id = newId()
        val told = if (uri.scheme == "content") quietly { resolver.getType(uri) } else null
        // The description names the types of all items together: with a single one it is about this one
        val fromClip = types.filter { !it.startsWith("text/uri") && !it.endsWith("/*") }.singleOrNull()
        val known = nameOf(uri)
        val byName = known?.substringAfterLast('.', "")?.lowercase()?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
        val mime = told?.takeIf { it != ANY && !it.endsWith("/*") } ?: byName ?: fromClip ?: told ?: ANY
        val end = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        val name = ShelfItem.safeName(known ?: "${mime.substringBefore('/')}.${end ?: "bin"}").let { if ('.' in it || end == null) it else "$it.$end" }
        val place = File(folder, id).apply { mkdirs() }
        val file = File(place, name)
        val done = quietly(false) {
            val from = resolver.openInputStream(uri) ?: return@quietly false
            from.use { input -> file.outputStream().use { input.copyTo(it, 1 shl 16) } }
            true
        } || uri.scheme == "content" && quietly(false) { deeper(uri, file) }
        if (!done || file.length() == 0L) {
            place.deleteRecursively()
            return null
        }
        val kind = ShelfItem.kindOf(mime, name, mime.startsWith("image/") && seeThrough(file))
        val length = if (kind == ShelfKind.Video || kind == ShelfKind.Audio) lengthOf(file) else 0L
        return ShelfItem(id, kind, name, mime, file = "$id/$name", size = file.length(), lengthMs = length)
    }

    private fun nameOf(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        val told = quietly {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }
        return told?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { '.' in it }
    }

    /** A sticker: a small picture whose corners let the background through. */
    private fun seeThrough(file: File): Boolean = quietly(false) {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(file.path, it) }
        if (size.outWidth <= 0 || max(size.outWidth, size.outHeight) > STICKER_PX) return@quietly false
        val small = sampled(file, 64) ?: return@quietly false
        if (!small.hasAlpha()) return@quietly false
        val w = small.width - 1
        val h = small.height - 1
        listOf(0 to 0, w to 0, 0 to h, w to h).count { (x, y) -> small.getPixel(x, y) ushr 24 < 40 } >= 3
    }

    private fun lengthOf(file: File): Long = quietly(0L) {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(file.path)
            reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            reader.release()
        }
    }

    /** The small picture on the shelf, null when there is nothing to see in it. */
    fun thumb(item: ShelfItem): Bitmap? {
        val file = File(folder, item.file ?: return null)
        return when (item.kind) {
            ShelfKind.Picture, ShelfKind.Sticker -> quietly { picture(file, THUMB_PX) } ?: quietly { sampled(file, THUMB_PX) }
            ShelfKind.Video, ShelfKind.Audio -> quietly { inside(file, item.kind) }
            else -> null
        }
    }

    private fun inside(file: File, kind: ShelfKind): Bitmap? {
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(file.path)
            if (kind == ShelfKind.Video) reader.getScaledFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, THUMB_PX, THUMB_PX)
            else reader.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.let { scaled(it) }
        } finally {
            reader.release()
        }
    }

    private fun scaled(b: Bitmap): Bitmap {
        val by = THUMB_PX.toFloat() / max(b.width, b.height)
        return if (by >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * by).toInt().coerceAtLeast(1), (b.height * by).toInt().coerceAtLeast(1), true)
    }

    private fun sampled(file: File, px: Int): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(file.path, it) }
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = (minOf(size.outWidth, size.outHeight) / px).coerceAtLeast(1) })
    }

    /** Turned the way the camera was held. */
    private fun picture(file: File, px: Int): Bitmap? = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val by = max(1f, minOf(info.size.width, info.size.height) / px.toFloat())
        decoder.setTargetSize((info.size.width / by).toInt().coerceIn(1, MOST_PX), (info.size.height / by).toInt().coerceIn(1, MOST_PX))
        // The picture that goes along with the finger is painted without the graphics chip
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

    private fun newId() = UUID.randomUUID().toString().take(8)

    companion object {
        const val ANY = "application/octet-stream"
        const val THUMB_PX = 240
        private const val MOST_PX = 1_600
        private const val STICKER_PX = 1_100
        private const val MOST_TEXT = 200_000

        /** Where such an address cannot be read it is of no use to anybody. */
        private val FILES = setOf("content", "file", "android.resource")
    }
}
