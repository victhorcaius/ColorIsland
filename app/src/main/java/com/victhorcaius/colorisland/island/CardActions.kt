/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import android.app.ActivityOptions
import android.app.RemoteInput
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import com.victhorcaius.colorisland.data.ColorIslandCommand
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.model.CallActionRole
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.IslandNotificationAction
import com.victhorcaius.colorisland.model.VoipCallDetector
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.ButtonPress
import com.victhorcaius.colorisland.util.CallHangUps
import com.victhorcaius.colorisland.util.HotspotStateMonitor
import com.victhorcaius.colorisland.util.HotspotUtil
import com.victhorcaius.colorisland.util.NotificationViewInspector
import com.victhorcaius.colorisland.util.SilentActionGuard
import com.victhorcaius.colorisland.util.TorchWatch
import com.victhorcaius.colorisland.util.quietly
import com.victhorcaius.colorisland.util.sendIntentWithOptions

/** What the buttons on a card do. */
open class CardActions(private val context: Context, private val repository: INotificationRepository) {

    /** Presses one of the card's own buttons. True when its app got it. */
    open fun press(card: IslandNotification, action: IslandNotificationAction): Boolean = when {
        card.mode == IslandMode.Flashlight -> true.also { TorchWatch.turnOff(context) }
        card.key == HotspotStateMonitor.KEY_HOTSPOT -> true.also { HotspotUtil.turnOff(context) }
        else -> {
            // A recorder's button may open its app; the overlay then sends the user straight back
            val quiet = card.mode == IslandMode.ScreenRecording || card.mode == IslandMode.AudioRecording
            if (quiet) SilentActionGuard.arm(card.packageName)
            fire(card, action).also { sent ->
                if (!sent && quiet) SilentActionGuard.disarm()
                if (sent && card.mode == IslandMode.IncomingCall) afterCallButton(card, action)
            }
        }
    }

    private fun fire(card: IslandNotification, action: IslandNotificationAction): Boolean {
        val intent = action.pendingIntent
        val refusal = ButtonPress.refusal(
            hasIntent = intent != null, viaView = action.viaView,
            liveLabels = if (action.viaView) NotificationViewInspector.liveLabels(card.key) else emptyList(),
            title = action.title
        )
        if (refusal != null || intent == null) {
            AppLogRecorder.w(TAG, "pkg=${card.packageName} '${action.title}' not sent: $refusal")
            return false
        }
        return sendIntentWithOptions(context, intent)
    }

    private fun afterCallButton(card: IslandNotification, action: IslandNotificationAction) {
        if (VoipCallDetector.classifyCallAction(action.title) == CallActionRole.HangUp) CallHangUps.mark(card.key)
        // The ringing card has no notification of its own to go with
        if (card.isCallRinging) repository.removeNotification(card.key)
    }

    open fun playPause(card: IslandNotification) = repository.sendCommand(ColorIslandCommand.PlayPause(card.packageName))
    open fun next(card: IslandNotification) = repository.sendCommand(ColorIslandCommand.SkipNext(card.packageName))
    open fun previous(card: IslandNotification) = repository.sendCommand(ColorIslandCommand.SkipPrevious(card.packageName))
    open fun seek(card: IslandNotification, ms: Long) = repository.sendCommand(ColorIslandCommand.SeekTo(card.packageName, ms))

    /** The system's own list of speakers and headphones, for this player. */
    fun chooseOutput(card: IslandNotification) {
        quietly {
            context.sendBroadcast(
                Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").setPackage("com.android.systemui")
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putExtra("package_name", card.packageName)
            )
        }
    }

    open fun reply(card: IslandNotification, action: IslandNotificationAction, text: String): Boolean {
        val intent = action.pendingIntent ?: return false
        val key = action.remoteInputKey ?: return false
        val filled = Intent()
        RemoteInput.addResultsToIntent(
            arrayOf(RemoteInput.Builder(key).build()), filled, Bundle().apply { putCharSequence(key, text) }
        )
        RemoteInput.setResultsSource(filled, RemoteInput.SOURCE_FREE_FORM_INPUT)
        val sent = quietly(false) {
            val options = ActivityOptions.makeBasic()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                options.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            }
            intent.send(context, 0, filled, null, null, null, options.toBundle())
            true
        }
        if (sent) repository.sendCommand(ColorIslandCommand.ReplySent(card.key))
        return sent
    }

    open fun copy(code: String) {
        val clip = ClipData.newPlainText("code", code)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        }
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    }

    /** Whether [openApp] has anything to open. */
    fun opensSomething(card: IslandNotification): Boolean = card.contentIntent != null || card.mode != IslandMode.Flashlight && card.mode != IslandMode.Shelf

    /** Opens what the card is about. Blocking: the system answers only when it has begun to start the app. */
    fun openApp(card: IslandNotification) {
        val opened = card.contentIntent?.let { sendIntentWithOptions(context, it) } ?: settingsFor(card)
        // The app takes its own notification away; a message the user has just opened need not wait for that
        if (opened && card.mode == IslandMode.Notification) repository.removeNotificationsForPackage(card.packageName)
    }

    private fun settingsFor(card: IslandNotification): Boolean {
        val page = when (card.mode) {
            IslandMode.Bluetooth -> android.provider.Settings.ACTION_WIRELESS_SETTINGS
            IslandMode.Hotspot -> android.provider.Settings.ACTION_WIRELESS_SETTINGS
            IslandMode.Volume -> android.provider.Settings.ACTION_SOUND_SETTINGS
            IslandMode.Battery -> Intent.ACTION_POWER_USAGE_SUMMARY
            IslandMode.Flashlight -> return false
            else -> null
        }
        val intent = page?.let { Intent(it) } ?: context.packageManager.getLaunchIntentForPackage(card.packageName)
            ?: return false
        return quietly(false) {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }
    }


    private companion object {
        const val TAG = "CardActions"
    }
}
