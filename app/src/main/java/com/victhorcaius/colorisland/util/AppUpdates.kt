/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.victhorcaius.colorisland.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** New versions of the app and what changed in them, from its page on GitHub. Only ever asked when the user presses a button. */
object AppUpdates {
    const val PAGE = "https://github.com/victhorcaius/ColorIsland"
    private const val API = "https://api.github.com/repos/victhorcaius/ColorIsland"
    private const val TAG = "AppUpdates"
    private const val TIMEOUT_MS = 15_000

    data class Release(val version: String, val apk: String?, val size: Long) {
        fun isNewerThan(installed: String): Boolean = compareVersions(version, installed) > 0
    }

    data class Change(val title: String, val lines: List<String>)
    data class Changes(val version: String, val date: String?, val list: List<Change>)

    /** The file is not what it should be: damaged, or not signed with the key of this app. */
    class NotGenuine : IOException("not a genuine update")

    /** The newest release of this edition, null when there is none yet. What GitHub calls the latest is the one for root. */
    suspend fun latest(): Release? = withContext(Dispatchers.IO) { get("$API/releases?per_page=60")?.let(::newestOf) }

    /** The commits that led to the newest tag. */
    suspend fun changes(): Changes? = withContext(Dispatchers.IO) {
        val tags = tagsOf(get("$API/tags?per_page=100") ?: return@withContext null)
        val newest = tags.firstOrNull() ?: return@withContext null
        val before = tags.getOrNull(1)
        val commits = before?.let { get("$API/compare/${it.name}...${newest.name}") }?.let { JSONObject(it).optJSONArray("commits") }
            ?.takeIf { it.length() > 0 }
            ?: JSONArray().put(JSONObject(get("$API/commits/${newest.sha}") ?: return@withContext null))
        changesOf(newest.name, commits)
    }

    /** Downloads the release and looks whether it is a newer version from the same hand. */
    suspend fun download(context: Context, release: Release, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val address = release.apk?.takeIf { it.startsWith("$PAGE/releases/download/") } ?: throw NotGenuine()
        val file = File(File(context.externalCacheDir ?: context.cacheDir, "update").apply { mkdirs() }, "ColorIsland.apk")
        val conn = open(address)
        try {
            if (conn.responseCode != 200) throw IOException("answer ${conn.responseCode}")
            val whole = conn.contentLengthLong.takeIf { it > 0 } ?: release.size
            conn.inputStream.use { from ->
                file.outputStream().use { to ->
                    val buffer = ByteArray(64 * 1024)
                    var got = 0L
                    while (true) {
                        ensureActive()
                        val n = from.read(buffer)
                        if (n < 0) break
                        to.write(buffer, 0, n)
                        got += n
                        if (whole > 0) onProgress((got * 100 / whole).toInt().coerceIn(0, 100))
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        if (!genuine(context, file)) {
            file.delete()
            throw NotGenuine()
        }
        file
    }

    private fun genuine(context: Context, file: File): Boolean = quietly(false) {
        val packages = context.packageManager
        val next = packages.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return false
        val own = packages.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val signers = next.signingInfo?.apkContentsSigners?.toSet().orEmpty()
        next.packageName == context.packageName && next.longVersionCode > own.longVersionCode &&
            signers.isNotEmpty() && signers == own.signingInfo?.apkContentsSigners?.toSet()
    }

    /**
     * Installs over this app. When it works this process ends in the middle of it, so the shell first steps out of the
     * group of processes that ends with the app, and opens the new version afterwards. Returning at all means it failed.
     */
    suspend fun install(context: Context, file: File): Boolean {
        val start = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component?.flattenToShortString()
            ?: return false
        val answer = ShellAccess.runShellForOutput(installCommand(file.path, start))
        AppLogRecorder.i(TAG, "install: ${answer.getOrElse { it.toString() }.trim().take(300)}")
        return answer.getOrNull()?.contains("Success") == true
    }

    internal fun installCommand(apk: String, start: String): String {
        val script = "for g in /sys/fs/cgroup /dev/cg2_bpf /acct; do { echo \$\$ > \$g/cgroup.procs; } 2>/dev/null; done; " +
            "cp \"$apk\" $COPY.apk && chmod 644 $COPY.apk && pm install -r $COPY.apk > $COPY.log 2>&1; r=\$?; " +
            "[ \$r -eq 0 ] && am start -n $start > /dev/null 2>&1; cat $COPY.log; rm -f $COPY.apk $COPY.log; exit \$r"
        return "sh -c '$script'"
    }

    /** What an update may have left where only the shell can reach. */
    suspend fun cleanUp(context: Context) {
        withContext(Dispatchers.IO) { listOfNotNull(context.externalCacheDir, context.cacheDir).forEach { File(it, "update").deleteRecursively() } }
        ShellAccess.runShellForOutput("rm -f $COPY.apk $COPY.log")
    }

    fun openPage(context: Context) {
        runCatchingLogged(TAG, "Page not opened") {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$PAGE/releases")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    // ---- reading the answers

    internal class Tag(val name: String, val sha: String)

    internal fun newestOf(json: String): Release? {
        val all = JSONArray(json)
        return (0 until all.length()).map { all.getJSONObject(it) }
            .filter { VERSION.matches(it.optString("tag_name")) && !it.optBoolean("draft") }
            .map(::releaseOf).maxWithOrNull { a, b -> compareVersions(a.version, b.version) }
    }

    private fun releaseOf(release: JSONObject): Release {
        val files = release.optJSONArray("assets") ?: JSONArray()
        val apk = (0 until files.length()).map { files.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") }
        return Release(bare(release.getString("tag_name")), apk?.optString("browser_download_url"), apk?.optLong("size") ?: 0L)
    }

    /** Newest version first. GitHub sorts them by letters, and there 1.10 comes before 1.9. */
    internal fun tagsOf(json: String): List<Tag> {
        val all = JSONArray(json)
        return (0 until all.length()).map { all.getJSONObject(it) }
            .map { Tag(it.getString("name"), it.getJSONObject("commit").getString("sha")) }
            .filter { VERSION.matches(it.name) }
            .sortedWith { a, b -> compareVersions(b.name, a.name) }
    }

    internal fun changesOf(tag: String, commits: JSONArray): Changes {
        val all = (0 until commits.length()).map { commits.getJSONObject(it) }.reversed()
        val date = all.firstOrNull()?.getJSONObject("commit")?.optJSONObject("committer")?.optString("date")?.take(10)
        val list = all.filter { (it.optJSONArray("parents")?.length() ?: 0) < 2 }.map { changeOf(it.getJSONObject("commit").getString("message")) }
        return Changes(bare(tag), date?.ifBlank { null }, list)
    }

    internal fun changeOf(message: String): Change {
        val lines = message.trim().lines().map { it.trim() }.filter { it.isNotEmpty() && !TRAILER.containsMatchIn(it) }
        return Change(lines.firstOrNull().orEmpty(), joined(lines.drop(1)))
    }

    /** Commit messages are broken into short lines; a line that does not begin a new point belongs to the one before. */
    private fun joined(lines: List<String>): List<String> {
        val out = ArrayList<String>()
        for (line in lines) {
            val point = line.startsWith("- ") || line.startsWith("* ")
            if (point || out.isEmpty()) out += line.removePrefix("- ").removePrefix("* ") else out[out.lastIndex] += " $line"
        }
        return out
    }

    internal fun compareVersions(a: String, b: String): Int {
        fun parts(v: String) = bare(v).substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    private fun bare(version: String) = version.trim().removePrefix(EDITION).removePrefix("v").removePrefix("V")

    /** Both editions live on one page. The tags of this one begin with its name. */
    private const val EDITION = "noroot-"
    private val VERSION = Regex("noroot-[vV]?\\d+(\\.\\d+)*")
    private val TRAILER = Regex("^(Co-authored-by|Signed-off-by|Reviewed-by|Change-Id):", RegexOption.IGNORE_CASE)
    private const val COPY = "/data/local/tmp/colorisland-update"

    // ---- the line to GitHub

    /** Null when there is no such thing there. */
    private fun get(address: String): String? {
        val conn = open(address)
        return try {
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            when (val code = conn.responseCode) {
                200 -> conn.inputStream.bufferedReader().use { it.readText() }
                404 -> null
                else -> throw IOException("answer $code")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun open(address: String): HttpURLConnection = (URL(address).openConnection() as HttpURLConnection).apply {
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        setRequestProperty("User-Agent", "ColorIsland/${BuildConfig.VERSION_NAME}")
    }
}
