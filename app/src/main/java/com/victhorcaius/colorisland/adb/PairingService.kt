/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.adb

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.victhorcaius.colorisland.MainActivity
import com.victhorcaius.colorisland.R
import com.victhorcaius.colorisland.util.AppLanguage
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.IslandGrants
import com.victhorcaius.colorisland.util.ShellAccess
import com.victhorcaius.colorisland.util.quietly
import com.victhorcaius.colorisland.util.shellQuote
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Android shows the pairing code in a window of its settings and takes it away as soon as another app comes to the front.
 * So the code is typed into a notification: this service waits for that window, asks there, and ends when the app is connected.
 */
class PairingService : Service() {
    enum class Stage { Idle, Looking, Asking, Pairing, Connecting, WrongCode, Failed, Done }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val manager by lazy { getSystemService(NotificationManager::class.java) }
    private var looking: Job? = null
    private var port = 0

    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.speaking(base))
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            STOP -> stop(Stage.Idle)
            CODE -> {
                val code = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_CODE)?.toString().orEmpty()
                val at = intent.getIntExtra(KEY_PORT, port)
                if (code.count { it.isDigit() } == 6 && at > 0) pair(at, code) else show(Stage.WrongCode)
            }
            else -> look()
        }
        return START_NOT_STICKY
    }

    private fun look() {
        port = 0
        show(Stage.Looking)
        looking?.cancel()
        looking = scope.launch {
            launch {
                AdbFinder.ports(this@PairingService, AdbFinder.PAIRING)
                    .catch { AppLogRecorder.w(TAG, "pairing window not looked for", it) }
                    .collect { found ->
                        port = found
                        if (_stage.value != Stage.Pairing && _stage.value != Stage.Connecting) show(Stage.Asking)
                    }
            }
            delay(PATIENCE_MS)
            stop(Stage.Idle)
        }
    }

    private fun pair(at: Int, code: String) {
        show(Stage.Pairing)
        scope.launch {
            try {
                ShellLink.pair(this@PairingService, at, code)
            } catch (e: IOException) {
                AppLogRecorder.w(TAG, "not paired", e)
                return@launch show(if (e is WrongCode) Stage.WrongCode else Stage.Failed)
            }
            looking?.cancel()
            show(Stage.Connecting)
            stop(if (finish(this@PairingService)) Stage.Done else Stage.Failed)
        }
    }

    private fun stop(last: Stage) {
        show(last)
        looking?.cancel()
        // When it worked the app itself is in front again
        val stays = last == Stage.Failed
        @Suppress("DEPRECATION")
        stopForeground(!stays)
        if (stays) manager.notify(ID, notification(last).setOngoing(false).build())
        stopSelf()
    }

    override fun onDestroy() {
        if (_stage.value.running) _stage.value = Stage.Idle
        scope.cancel()
        super.onDestroy()
    }

    // ---- what is to be seen

    private fun show(stage: Stage) {
        _stage.value = stage
        // Android wants to see it even when the service is about to end
        quietly { startForeground(ID, notification(stage).build()) } ?: AppLogRecorder.w(TAG, "no notification")
    }

    private fun notification(stage: Stage): Notification.Builder {
        // No sound and no vibration, but on top of the others
        val channel = NotificationChannel(CHANNEL, getString(R.string.pair_channel), NotificationManager.IMPORTANCE_HIGH)
        channel.setSound(null, null)
        manager.createNotificationChannel(channel)
        val (title, text) = when (stage) {
            Stage.Idle, Stage.Looking -> R.string.pair_looking to R.string.pair_looking_note
            Stage.Asking -> R.string.pair_asking to R.string.pair_asking_note
            Stage.Pairing, Stage.Connecting -> R.string.pair_working to R.string.pair_working_note
            Stage.WrongCode -> R.string.pair_wrong to R.string.pair_wrong_note
            Stage.Failed -> R.string.pair_failed to R.string.pair_failed_note
            Stage.Done -> R.string.pair_done to R.string.pair_done_note
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE
        )
        val builder = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_color_island)
            .setContentTitle(getString(title)).setContentText(getString(text))
            .setStyle(Notification.BigTextStyle().bigText(getString(text)))
            .setOnlyAlertOnce(stage == Stage.Pairing || stage == Stage.Connecting).setOngoing(true).setContentIntent(open)
        if (stage == Stage.Asking || stage == Stage.WrongCode || stage == Stage.Failed && port > 0) builder.addAction(answer())
        if (stage.running) builder.addAction(
            Notification.Action.Builder(
                null, getString(R.string.pair_stop),
                PendingIntent.getService(this, 1, intent(this, STOP), PendingIntent.FLAG_IMMUTABLE)
            ).build()
        )
        return builder
    }

    private fun answer(): Notification.Action {
        // The system writes the answer into it
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val send = PendingIntent.getForegroundService(
            this, 2, intent(this, CODE).putExtra(KEY_PORT, port), PendingIntent.FLAG_UPDATE_CURRENT or mutable
        )
        return Notification.Action.Builder(null, getString(R.string.pair_type), send)
            .addRemoteInput(RemoteInput.Builder(KEY_CODE).setLabel(getString(R.string.pair_code)).build()).build()
    }

    companion object {
        private const val TAG = "PairingService"
        private const val CHANNEL = "pairing"
        private const val ID = 4101
        private const val CODE = "code"
        private const val STOP = "stop"
        private const val KEY_CODE = "code"
        private const val KEY_PORT = "port"
        private const val PATIENCE_MS = 600_000L

        private val _stage = MutableStateFlow(Stage.Idle)
        val stage: StateFlow<Stage> = _stage

        private val Stage.running get() = this != Stage.Idle && this != Stage.Done && this != Stage.Failed

        private fun intent(context: Context, action: String?) = Intent(context, PairingService::class.java).setAction(action)

        fun start(context: Context) {
            quietly { context.startForegroundService(intent(context, null)) }
        }

        /** The phone knows the app now: connect, take everything that is needed, and come back to the front. */
        internal suspend fun finish(context: Context): Boolean {
            // The service that takes connections may need a moment after the pairing
            for (again in 0 until 3) {
                if (ShellLink.connect(context, asked = true).state == ShellLink.State.Ready) break
                delay(1_200L)
            }
            if (!ShellLink.ready) return false
            IslandGrants.grantAll(context)
            ShellAccess.runShellForOutput("cmd statusbar collapse; am start -n ${shellQuote("${context.packageName}/${MainActivity::class.java.name}")}")
            return true
        }
    }
}
