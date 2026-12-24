/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */
package com.victhorcaius.colorisland.shelf

import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

enum class ShelfKind { Picture, Sticker, Video, Audio, Text, Link, File }

/** Something the user has put on the shelf. It is the shelf's own copy: whatever becomes of where it came from, it stays. */
data class ShelfItem(
    val id: String,
    val kind: ShelfKind,
    /** File name, or the beginning of a text. */
    val name: String,
    val mime: String,
    val text: String = "",
    val html: String? = null,
    /** Name of the copy in the shelf's folder, null for a text. */
    val file: String? = null,
    val size: Long = 0L,
    /** Of a video or a sound. */
    val lengthMs: Long = 0L
) {
    /** "PDF", "ZIP": what stands on the sheet of a file. */
    val ending: String get() = name.substringAfterLast('.', "").takeIf { it.length in 1..4 }?.uppercase(Locale.ROOT) ?: ""

    /** Of a link: "example.com". */
    val host: String get() = text.trim().substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.")

    fun toJson(): JSONObject = JSONObject().put("id", id).put("kind", kind.name).put("name", name).put("mime", mime).put("text", text)
        .putOpt("html", html).putOpt("file", file).put("size", size).put("length", lengthMs)

    companion object {
        fun read(json: String): List<ShelfItem> {
            val list = JSONArray(json)
            return (0 until list.length()).mapNotNull { i ->
                val o = list.getJSONObject(i)
                val kind = ShelfKind.entries.firstOrNull { it.name == o.optString("kind") } ?: return@mapNotNull null
                ShelfItem(
                    o.getString("id"), kind, o.optString("name"), o.optString("mime"), o.optString("text"), o.optString("html").ifEmpty { null },
                    o.optString("file").ifEmpty { null }, o.optLong("size"), o.optLong("length")
                )
            }
        }

        fun write(items: List<ShelfItem>): String = JSONArray().also { list -> items.forEach { list.put(it.toJson()) } }.toString()

        private val LINK = Regex("^(https?|ftp)://\\S+$", RegexOption.IGNORE_CASE)

        fun isLink(text: String): Boolean = LINK.matches(text.trim())

        /** By its type, and by the end of its name where an app does not say more than "some file". */
        fun kindOf(mime: String, name: String, seeThrough: Boolean): ShelfKind {
            val type = mime.substringBefore('/').lowercase(Locale.ROOT)
            val end = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return when {
                type == "image" && seeThrough -> ShelfKind.Sticker
                type == "image" || end in PICTURES -> ShelfKind.Picture
                type == "video" || end in VIDEOS -> ShelfKind.Video
                type == "audio" || end in SOUNDS -> ShelfKind.Audio
                else -> ShelfKind.File
            }
        }

        private val PICTURES = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "avif")
        private val VIDEOS = setOf("mp4", "mkv", "mov", "webm", "3gp", "m4v")
        private val SOUNDS = setOf("mp3", "m4a", "ogg", "opus", "wav", "flac", "aac", "amr")

        /** A name that is safe in the shelf's own folder and still reads like the one it had. */
        fun safeName(name: String): String =
            name.map { if (it.isLetterOrDigit() || it in "._- ()") it else '_' }.joinToString("").trim('.', ' ').takeLast(80).ifEmpty { "file" }
    }
}
