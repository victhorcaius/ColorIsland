/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */
package com.victhorcaius.colorisland.shelf

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Looper
import android.view.ContentInfo
import android.view.View
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ShelfTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val folder = File(context.filesDir, "read").apply { mkdirs() }

    private fun picture(w: Int, h: Int, clear: Boolean) = ByteArrayOutputStream().also { out ->
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            if (!clear) c.drawColor(Color.WHITE)
            c.drawCircle(w / 2f, h / 2f, h / 3f, Paint().apply { color = Color.RED })
        }.compress(Bitmap.CompressFormat.PNG, 100, out)
    }.toByteArray()

    private fun offer(name: String, bytes: ByteArray?): Uri = Uri.parse("content://some.app/files/$name").also { uri ->
        if (bytes != null) shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { ByteArrayInputStream(bytes) }
        else shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { throw SecurityException("no right") }
    }

    private fun clip(type: String, vararg uris: Uri) =
        ClipData(null, arrayOf(type), ClipData.Item(uris.first())).also { c -> uris.drop(1).forEach { c.addItem(ClipData.Item(it)) } }

    private fun put(clip: ClipData) = CountDownLatch(1).let { done ->
        Shelf.put(clip) { done.countDown() }
        assertTrue(done.await(10, TimeUnit.SECONDS))
    }

    @Test
    fun `it knows what it has been given`() {
        val reader = ShelfReader(context, folder)
        val given = listOf(
            clip("image/png", offer("photo.png", picture(300, 200, clear = false))), clip("image/png", offer("cat.png", picture(200, 200, clear = true))),
            clip("application/pdf", offer("offer.pdf", ByteArray(40))), clip("*/*", offer("song.mp3", ByteArray(40))),
            ClipData.newPlainText(null, "See you at 7"), ClipData.newPlainText(null, " https://www.example.com/a?b=c ")
        ).map { reader.read(it, 5).single() }
        assertEquals(
            listOf(ShelfKind.Picture, ShelfKind.Sticker, ShelfKind.File, ShelfKind.Audio, ShelfKind.Text, ShelfKind.Link), given.map { it.kind }
        )
        assertEquals("PDF", given[2].ending)
        assertEquals("example.com", given[5].host)
        assertNotNull("a photo has a small picture", reader.thumb(given[0]))
        assertEquals("its own copy, as it was", 40L, File(folder, given[2].file!!).length())
        assertEquals(given, ShelfItem.read(ShelfItem.write(given)))
    }

    @Test
    fun `what cannot be read is asked for another way, and else left`() {
        val closed = clip("image/png", offer("closed.png", null))
        assertTrue(ShelfReader(context, folder).read(closed, 5).isEmpty())
        val deep = ShelfReader(context, folder) { _, to -> to.writeBytes(picture(300, 200, clear = false)).let { true } }
        assertEquals(ShelfKind.Picture, deep.read(closed, 5).single().kind)
        // Another app must not make the island read its own files
        val own = File(context.filesDir, "secret.txt").apply { writeText("x") }
        assertFalse(deep.read(ClipData.newRawUri(null, Uri.fromFile(own)), 5).any { it.file != null })
    }

    /** As Android 12 and later do it with what is let go above the island's window. */
    @Test
    fun `what is let go above the window lands on the shelf`() {
        Shelf.start(context)
        Shelf.remove(Shelf.items.value.map { it.id })
        val view = View(context)
        DropSpot(DragLook(), object : DropSpot.Side {
            override fun wanted() = true
            override fun begins() = Unit
            override fun inside(on: Boolean) = Unit
            override fun ends(dropped: Boolean) = Unit
        }).attach(view)
        val left = view.performReceiveContent(ContentInfo.Builder(ClipData.newPlainText(null, "Let go here"), ContentInfo.SOURCE_DRAG_AND_DROP).build())
        assertEquals("nothing is left over for the view itself", null, left)
        val until = System.currentTimeMillis() + 10_000L
        while (Shelf.items.value.none { it.text == "Let go here" } && System.currentTimeMillis() < until) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20L)
        }
        assertTrue(Shelf.items.value.any { it.text == "Let go here" })
    }

    @Test
    fun `five stay, the oldest one makes room, and the copies go with them`() {
        Shelf.start(context)
        Shelf.remove(Shelf.items.value.map { it.id })
        put(ClipData.newPlainText(null, "one"))
        put(clip("application/pdf", *(2..4).map { offer("$it.pdf", ByteArray(9)) }.toTypedArray()))
        put(ClipData.newPlainText(null, "five"))
        assertEquals(listOf("one", "2.pdf", "3.pdf", "4.pdf", "five"), Shelf.items.value.map { it.name })
        put(ClipData.newPlainText(null, "six"))
        put(ClipData.newPlainText(null, "seven"))
        assertEquals(listOf("3.pdf", "4.pdf", "five", "six", "seven"), Shelf.items.value.map { it.name })
        val place = Shelf.fileOf(Shelf.items.value.first())!!.parentFile!!.parentFile!!
        assertEquals("only two copies are left", 2, place.listFiles()!!.count { it.isDirectory })
        put(ClipData.newPlainText(null, "five"))
        assertEquals("the same text is not there twice", listOf("3.pdf", "4.pdf", "six", "seven", "five"), Shelf.items.value.map { it.name })
        val kept = ShelfItem.read(File(place, "items.json").readText())
        assertEquals("and all of it survives a restart", Shelf.items.value, kept)
    }

    @Test
    fun `a name cannot lead out of the shelf`() {
        assertEquals("_.._etc_passwd", ShelfItem.safeName("/../etc/passwd"))
        assertEquals("file", ShelfItem.safeName("..."))
        assertEquals("Báo giá (2).pdf", ShelfItem.safeName("Báo giá (2).pdf"))
    }
}
