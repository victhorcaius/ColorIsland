/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.victhorcaius.colorisland.adb.ShellLink
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.util.IslandGrants
import com.victhorcaius.colorisland.util.runCatchingLogged
import com.victhorcaius.colorisland.util.runSuspendCatchingLogged
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@AndroidEntryPoint
class AutostartReceiver : BroadcastReceiver() {

    @Inject lateinit var settingsRepository: ColorIslandSettingsRepository

    override fun onReceive(context: Context, intent: Intent) {
        runCatchingLogged("AutostartReceiver", "Autostart broadcast callback failed") {
            val action = intent.action ?: return@runCatchingLogged
            if (action != Intent.ACTION_BOOT_COMPLETED &&
                action != Intent.ACTION_MY_PACKAGE_REPLACED &&
                action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
                action != Intent.ACTION_USER_PRESENT
            ) return@runCatchingLogged

            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    runSuspendCatchingLogged(
                        "AutostartReceiver",
                        "Failed handling autostart broadcast"
                    ) {
                        // A cleaner or a system update may have taken some of the permissions back
                        if (settingsRepository.settings.first().enabled && shellSoon() &&
                            IslandGrants.missing(context).isNotEmpty()
                        ) {
                            IslandGrants.grantAll(context)
                        }
                    }
                } finally {
                    runCatchingLogged("AutostartReceiver", "goAsync finish failed") {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    /** After a boot the helper is not there yet when this runs. */
    private suspend fun shellSoon(): Boolean =
        withTimeoutOrNull(WAIT_MS) { ShellLink.report.first { it.state == ShellLink.State.Ready } } != null

    private companion object {
        const val WAIT_MS = 6_000L
    }
}
