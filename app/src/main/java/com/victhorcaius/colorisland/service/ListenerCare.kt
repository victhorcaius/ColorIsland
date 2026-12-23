/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.service.notification.StatusBarNotification
import com.victhorcaius.colorisland.util.AppComponents
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.IslandGrant
import com.victhorcaius.colorisland.util.IslandGrants
import com.victhorcaius.colorisland.util.ModuleLink
import com.victhorcaius.colorisland.util.RootAccess
import com.victhorcaius.colorisland.util.quietly
import com.victhorcaius.colorisland.util.runSuspendCatchingLogged
import com.victhorcaius.colorisland.util.shellQuote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Sees to it that notifications really arrive. ColorOS may leave the listener of an app unbound although the permission
 * is there; asking Android for a rebind does nothing in that case, because on paper it is bound. So the permission is
 * taken and given again, first the gentle way, then with root, then by the module, and until one of them works system UI
 * passes the notifications on ([ModuleLink]).
 */
object ListenerCare : ModuleLink.ListenerSide {
    enum class Path {
        /** Nothing arrives yet. */
        None,

        /** Android itself delivers. */
        Direct,

        /** The module inside system UI passes them on. */
        Relay
    }

    private const val TAG = "ListenerCare"
    private const val PATIENCE_MS = 2_500L
    private val pauses = longArrayOf(20_000L, 120_000L, 600_000L)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _path = MutableStateFlow(Path.None)
    val path: StateFlow<Path> = _path

    private var job: Job? = null
    @Volatile private var bound = false
    @Volatile private var relayed = false

    /** The listener was bound or let go by the system. */
    fun bound(context: Context, on: Boolean) {
        bound = on
        publish()
        if (!on) look(context)
    }

    /** System UI has begun, or stopped, to pass notifications on. */
    override fun relayed(on: Boolean) {
        relayed = on
        publish()
    }

    override fun posted(sbn: StatusBarNotification, importance: Int, mayBeHeard: Boolean, wasThere: Boolean) =
        ColorIslandNotificationListenerService.passedOn(sbn, importance, mayBeHeard, wasThere)

    override fun removed(key: String, reason: Int) = ColorIslandNotificationListenerService.passedOnRemoval(key, reason)

    private fun publish() {
        _path.value = if (bound) Path.Direct else if (relayed) Path.Relay else Path.None
        // Two deliveries of one notification would be one too many
        ModuleLink.setRelayWanted(!bound)
        ModuleLink.setListening(bound || relayed)
    }

    /** Looks after the listener until it is bound. Cheap to call again. */
    fun look(context: Context) {
        val app = context.applicationContext
        publish()
        if (bound || job?.isActive == true) return
        job = scope.launch {
            runSuspendCatchingLogged(TAG, "Listener not looked after") {
                if (arrives()) return@runSuspendCatchingLogged
                for (round in 0..pauses.size) {
                    if (IslandGrant.NotificationAccess.granted(app)) {
                        startByHand(app)
                        for ((name, step) in steps) {
                            AppLogRecorder.w(TAG, "listener not bound, trying: $name")
                            if (step(app) && arrives()) return@runSuspendCatchingLogged
                        }
                    }
                    delay(pauses.getOrElse(round) { return@runSuspendCatchingLogged })
                    if (bound) return@runSuspendCatchingLogged
                }
            }
        }
    }

    /** An instance of our own, for the relay to talk to. Bound by the system it becomes the same one. */
    private fun startByHand(app: Context) {
        quietly { app.startService(Intent().setComponent(listener(app))) }
    }

    private suspend fun arrives(): Boolean {
        repeat((PATIENCE_MS / 100L).toInt()) {
            if (bound) return true
            delay(100L)
        }
        return bound
    }

    private val steps: List<Pair<String, suspend (Context) -> Boolean>> = listOf(
        "switching the component" to ::switchComponent,
        "root" to ::throughRoot,
        "module" to { _ -> withContext(Dispatchers.IO) { ModuleLink.renewListener() } }
    )

    private fun listener(context: Context) = ComponentName(context.packageName, AppComponents.LISTENER_SERVICE)

    private suspend fun switchComponent(context: Context): Boolean = quietly(false) {
        val pm = context.packageManager
        pm.setComponentEnabledSetting(listener(context), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        delay(300L)
        pm.setComponentEnabledSetting(listener(context), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        delay(300L)
        // Being switched off for a moment can cost the permission
        if (!IslandGrant.NotificationAccess.granted(context)) IslandGrants.grantAll(context)
        true
    }

    private suspend fun throughRoot(context: Context): Boolean {
        if (!RootAccess.hasPermission()) return false
        val name = shellQuote(listener(context).flattenToString())
        return RootAccess.runShellForOutput(
            "cmd notification disallow_listener $name; sleep 0.4; cmd notification allow_listener $name; true"
        ).isSuccess
    }
}
