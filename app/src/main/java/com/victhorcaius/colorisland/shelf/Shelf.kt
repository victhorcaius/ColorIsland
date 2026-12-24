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
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.quietly
import java.io.File
import java.lang.ref.Reference
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * What the user has dragged onto the island: up to [ROOM] things that wait there to be dragged out again, like a clipboard
 * with several places. The oldest one comes first; when all places are taken it makes room for the next.
 */
object Shelf {
    const val ROOM = 5
    private const val TAG = "Shelf"
    private const val LIST = "items.json"
    private const val REFUSED_MS = 2_600L

    private val _items = MutableStateFlow<List<ShelfItem>>(emptyList())
    val items: StateFlow<List<ShelfItem>> = _items

    private val _thumbs = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val thumbs: StateFlow<Map<String, Bitmap>> = _thumbs

    /** How many things are being copied. */
    private val _coming = MutableStateFlow(0)
    val coming: StateFlow<Int> = _coming

    /** For a moment: the app has not let go of what was dragged here. */
    private val _refused = MutableStateFlow(false)
    val refused: StateFlow<Boolean> = _refused

    private fun refused() {
        _refused.value = true
        worker.schedule({ _refused.value = false }, REFUSED_MS, TimeUnit.MILLISECONDS)
    }

    /** Counts what has ever been put here: a number that has changed is news. */
    private val _news = MutableStateFlow(0)
    val news: StateFlow<Int> = _news

    private val worker by lazy { Executors.newSingleThreadScheduledExecutor { Thread(it, "shelf").apply { priority = Thread.MIN_PRIORITY + 2 } } }
    private var folder: File? = null
    private lateinit var reader: ShelfReader

    fun start(context: Context, deeper: (Uri, File) -> Boolean = { _, _ -> false }) {
        if (folder != null) return
        val app = context.applicationContext
        val place = File(app.filesDir, "shelf")
        folder = place
        reader = ShelfReader(app, place, deeper)
        worker.execute {
            quietly {
                place.mkdirs()
                val kept = quietly { ShelfItem.read(File(place, LIST).readText()) }.orEmpty()
                    .filter { it.file == null || File(place, it.file).isFile }
                _items.value = kept
                _thumbs.value = kept.mapNotNull { item -> reader.thumb(item)?.let { item.id to it } }.toMap()
                tidy(place)
            }
        }
    }

    /**
     * Copies what is in [clip]. The app it comes from allows that only as long as somebody holds the [right], or until [done]
     * is told.
     */
    fun put(clip: ClipData, right: Any? = null, done: () -> Unit = {}) {
        val count = clip.itemCount.coerceAtMost(ROOM)
        _coming.update { it + count }
        worker.execute {
            val new = quietly { reader.read(clip, ROOM) }.orEmpty()
            for (item in new) reader.thumb(item)?.let { _thumbs.value += item.id to it }
            if (new.isNotEmpty()) {
                change((_items.value.filterNot { old -> new.any { it.same(old) } } + new).takeLast(ROOM))
                _news.value++
            }
            _coming.update { it - count }
            if (new.isEmpty()) refused()
            AppLogRecorder.i(TAG, "put ${new.size} of ${clip.itemCount}: ${new.joinToString { it.kind.name }}")
            Reference.reachabilityFence(right)
            done()
        }
    }

    /** The same text or link once more moves to the end instead of standing there twice. */
    private fun ShelfItem.same(other: ShelfItem) = file == null && other.file == null && text == other.text

    fun remove(ids: Collection<String>) {
        worker.execute { change(_items.value.filterNot { it.id in ids }) }
    }

    private fun change(list: List<ShelfItem>) {
        _items.value = list
        val ids = list.mapTo(HashSet()) { it.id }
        _thumbs.value = _thumbs.value.filterKeys { it in ids }
        val place = folder ?: return
        quietly {
            val new = File(place, "$LIST.new")
            new.writeText(ShelfItem.write(list))
            new.renameTo(File(place, LIST))
        }
        tidy(place)
    }

    /** Copies nobody has any more. */
    private fun tidy(place: File) {
        val ids = _items.value.mapTo(HashSet()) { it.id }
        place.listFiles()?.filter { it.isDirectory && it.name !in ids }?.forEach { it.deleteRecursively() }
    }

    fun fileOf(item: ShelfItem): File? = item.file?.let { name -> folder?.let { File(it, name) } }?.takeIf { it.isFile }
}
