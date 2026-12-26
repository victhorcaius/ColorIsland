package com.victhorcaius.colorisland.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import android.graphics.Bitmap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteArtworkTest {
    @Test
    fun `only SoundCloud image servers over HTTPS are fetched`() {
        assertTrue(RemoteArtwork.allowed("https://i1.sndcdn.com/artworks-000308141235-7ep8lo-large.jpg"))
        assertTrue(RemoteArtwork.allowed("https://sndcdn.com/artworks-1-t500x500.jpg"))
        assertFalse(RemoteArtwork.allowed("http://i1.sndcdn.com/artworks-1-large.jpg"))
        assertFalse(RemoteArtwork.allowed("https://sndcdn.com.example.org/artworks-1.jpg"))
        assertFalse(RemoteArtwork.allowed("https://example.org/sndcdn.com.jpg"))
        assertFalse(RemoteArtwork.allowed("file:///sdcard/cover.jpg"))
        assertFalse(RemoteArtwork.allowed("not a url"))
    }

    @Test
    fun `the 500 pixel size is asked first and the address as it is comes second`() {
        val address = "https://i1.sndcdn.com/artworks-000308141235-7ep8lo-large.jpg"
        assertEquals(
            listOf("https://i1.sndcdn.com/artworks-000308141235-7ep8lo-t500x500.jpg", address),
            RemoteArtwork.candidates(address)
        )
        val other = "https://i1.sndcdn.com/artworks-1-t300x300.jpg"
        assertEquals(listOf(other), RemoteArtwork.candidates(other))
    }

    @Test
    fun `asking twice while it is on its way fetches once and tells both`() {
        val address = "https://i1.sndcdn.com/artworks-two-large.jpg"
        val calls = AtomicInteger()
        val gate = CountDownLatch(1)
        val told = CountDownLatch(2)
        val picture = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        RemoteArtwork.fetch = { calls.incrementAndGet(); gate.await(5, TimeUnit.SECONDS); picture }
        RemoteArtwork.load(address) { told.countDown() }
        RemoteArtwork.load(address) { told.countDown() }
        gate.countDown()
        assertTrue(told.await(5, TimeUnit.SECONDS))
        assertEquals(1, calls.get())
        var again: Bitmap? = null
        RemoteArtwork.load(address) { again = it }
        assertEquals("known pictures are given at once", picture, again)
    }

    @Test
    fun `an address that failed is not asked again straight away`() {
        val address = "https://i1.sndcdn.com/artworks-none-large.jpg"
        val calls = AtomicInteger()
        val asked = CountDownLatch(1)
        RemoteArtwork.fetch = { calls.incrementAndGet(); asked.countDown(); null }
        RemoteArtwork.load(address) { }
        assertTrue(asked.await(5, TimeUnit.SECONDS))
        Thread.sleep(200)
        RemoteArtwork.load(address) { }
        Thread.sleep(200)
        assertEquals(1, calls.get())
    }
}
