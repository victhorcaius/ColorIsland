/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.service

import android.service.notification.StatusBarNotification
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.model.IslandMode
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShadeSuppressorTest {
    private var now = 1_000L
    private var active: Array<StatusBarNotification>? = emptyArray()
    private val cancelled = mutableListOf<String>()


    private fun sbn(key: String, packageName: String = "com.example.chat"): StatusBarNotification {
        val sbn = mockk<StatusBarNotification>()
        every { sbn.key } returns key
        every { sbn.packageName } returns packageName
        return sbn
    }









}

class ShadeSyncRulesTest {



    @Test
    fun theStartupPassesKeepTheirWaits() {
        assertArrayEquals(longArrayOf(1_500L, 3_500L), ShadeSyncRules.INITIAL_RESYNC_DELAYS_MS)
    }
}
