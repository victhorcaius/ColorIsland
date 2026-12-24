/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */
package com.victhorcaius.colorisland.util

import android.net.Uri
import java.io.File

/** Reads for the shelf what an app has shown but given nobody the right to read. */
internal object DeepReader {
    /** Blocking. True when all of it is in [to]. */
    fun read(uri: Uri, to: File): Boolean {
        // The address comes from another app and goes into a command line
        val quoted = "'" + uri.toString().replace("'", "'\\''") + "'"
        val process = RootAccess.openShellStream("content read --uri $quoted") ?: return false
        return try {
            process.inputStream.use { from -> to.outputStream().use { from.copyTo(it, 1 shl 16) } }
            process.waitFor() == 0 && to.length() > 0L
        } finally {
            process.destroy()
        }
    }
}
