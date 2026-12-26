/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.HandlerThread
import com.victhorcaius.colorisland.data.ColorIslandCommand
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.util.AppComponents
import com.victhorcaius.colorisland.util.MediaCardPatch
import com.victhorcaius.colorisland.util.RemoteArtwork
import com.victhorcaius.colorisland.util.MediaSessionFallbackRules
import com.victhorcaius.colorisland.util.MediaSessionWatcher
import com.victhorcaius.colorisland.util.MediaSnapshot
import com.victhorcaius.colorisland.util.quietly
import com.victhorcaius.colorisland.util.runSuspendCatchingLogged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Music from any app, straight from Android's list of media sessions. It needs the permission to read notifications but
 * not the listener itself, so a song shows even while the system has the listener switched off or not started yet.
 *
 * It has a thread of its own: players and the system are asked a lot when a song begins, and the island should not wait for it.
 */
class MusicFeed(
    private val context: Context,
    private val repository: INotificationRepository,
    private val settings: () -> ColorIslandSettings
) {
    private val component = ComponentName(context.packageName, AppComponents.LISTENER_SERVICE)
    private val lookup = NotificationMediaLookup(context, component)
    private val icons = NotificationIconLoader(context)
    private var scope: CoroutineScope? = null
    private val handler by lazy { Handler(HandlerThread("music").apply { start() }.looper) }
    private var watcher: MediaSessionWatcher? = null
    private var starting: Job? = null

    /** A song the user took off the island stays off until the next one. */
    private val dismissed = HashMap<String, String>()

    fun start() {
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + handler.asCoroutineDispatcher())
        scope = s
        s.launch { runSuspendCatchingLogged(TAG, "Media commands lost") { repository.commands.collect(::obey) } }
        starting = s.launch {
            // Refused until the permission is there, which a fresh install only gets a moment later
            while (true) {
                val next = MediaSessionWatcher(context, component, handler, ::update, ::ended)
                if (next.start()) {
                    watcher = next
                    break
                }
                delay(RETRY_MS)
            }
        }
    }

    fun stop() {
        val s = scope ?: return
        scope = null
        s.cancel()
        handler.post {
            watcher?.stop()
            watcher = null
            dismissed.clear()
        }
    }

    /** For good. */
    fun close() {
        stop()
        handler.looper.quitSafely()
    }

    private fun obey(command: ColorIslandCommand) {
        when (command) {
            is ColorIslandCommand.SeekTo -> lookup.bestControllerFor(command.packageName)?.transportControls?.seekTo(command.positionMs)
            is ColorIslandCommand.SkipNext -> controller(command.packageName)?.transportControls?.skipToNext()
            is ColorIslandCommand.SkipPrevious -> controller(command.packageName)?.transportControls?.skipToPrevious()
            is ColorIslandCommand.PlayPause -> controller(command.packageName)?.let {
                if (it.playbackState?.state == PlaybackState.STATE_PLAYING) it.transportControls.pause() else it.transportControls.play()
            }
            is ColorIslandCommand.CancelNotification -> if (MediaSessionFallbackRules.isSessionCardKey(command.key)) {
                val card = repository.notifications.value.firstOrNull { it.key == command.key } ?: return
                if (card.title.isNotBlank()) dismissed[card.packageName] = card.title
                repository.removeNotification(command.key)
            }
            else -> Unit
        }
    }

    private fun controller(packageName: String?): MediaController? =
        packageName?.let(lookup::bestControllerFor) ?: lookup.anyPlayingController()

    private fun ended(token: MediaSession.Token, packageName: String) {
        dismissed.remove(packageName)
        repository.notifications.value.filter {
            MediaSessionFallbackRules.isSessionCardKey(it.key) && it.packageName == packageName &&
                (it.mediaToken == null || it.mediaToken == token)
        }.forEach { repository.removeNotification(it.key) }
    }

    private fun update(song: MediaSnapshot) {
        val now = settings()
        val cards = repository.notifications.value
        val known = cards.filter { MediaCardPatch.appliesTo(it, song) }
        if (known.isNotEmpty()) {
            for (card in known) {
                if (MediaSessionFallbackRules.shouldRemoveSessionCard(card, song)) repository.removeNotification(card.key)
                else {
                    val newTrack = card.title != song.title.orEmpty()
                    repository.updateNotification(card.key) { MediaCardPatch.apply(it, song) }
                    if (song.artwork == null && (newTrack || card.largeIcon == null)) coverLater(card.key, song)
                }
            }
            return
        }
        val gone = dismissed[song.packageName]
        if (song.isSessionInactive || gone != null && song.title != null && song.title != gone) dismissed.remove(song.packageName)
        val wanted = MediaSessionFallbackRules.shouldCreateFallbackCard(
            snapshot = song, existingNotifications = cards, dismissedTitle = dismissed[song.packageName],
            ownPackage = context.packageName, serviceEnabled = now.enabled,
            musicDisabledEverywhere = !now.isEventEnabled(IslandEvent.MUSIC.id),
            disabledPackages = now.disabledNotificationPackages
        )
        if (!wanted) return
        val at = System.currentTimeMillis()
        repository.postNotification(
            IslandNotification(
                key = MediaSessionFallbackRules.sessionCardKey(song.packageName), packageName = song.packageName,
                appName = labelOf(song.packageName), title = song.title.orEmpty(), text = song.artist.orEmpty(),
                timeMillis = at, lastPostedMs = at, icon = icons.app(song.packageName),
                largeIcon = song.artwork ?: song.artworkUrl?.let(RemoteArtwork::cached),
                mediaPositionMs = song.positionMs, mediaPositionAt = song.positionAt, mediaSpeed = song.speed, mediaDurationMs = song.durationMs, mediaIsPlaying = song.isPlaying,
                mediaToken = song.sessionToken, mode = IslandMode.Music, contentIntent = opener(song.packageName)
            ),
            autoExpand = false
        )
        if (song.artwork == null) coverLater(MediaSessionFallbackRules.sessionCardKey(song.packageName), song)
    }

    /** The cover that only comes as an address: it is put on the card once it is fetched, if that card still shows [song]. */
    private fun coverLater(key: String, song: MediaSnapshot) {
        val address = song.artworkUrl ?: return
        RemoteArtwork.load(address) { bitmap ->
            repository.updateNotification(key) { if (it.title == song.title.orEmpty()) it.copy(largeIcon = bitmap) else it }
        }
    }

    private fun labelOf(packageName: String): String = quietly(packageName) {
        context.packageManager.let { it.getApplicationLabel(it.getApplicationInfo(packageName, 0)).toString() }
    }

    private fun opener(packageName: String): PendingIntent? = lookup.bestControllerFor(packageName)?.sessionActivity ?: quietly {
        context.packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(
                context, packageName.hashCode(), it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    private companion object {
        const val TAG = "MusicFeed"
        const val RETRY_MS = 3_000L
    }
}
