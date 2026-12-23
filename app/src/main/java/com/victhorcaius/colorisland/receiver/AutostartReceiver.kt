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
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.util.IslandGrants
import com.victhorcaius.colorisland.util.RootShell
import com.victhorcaius.colorisland.util.runCatchingLogged
import com.victhorcaius.colorisland.util.runSuspendCatchingLogged
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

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
                        if (settingsRepository.settings.first().enabled && rootSoon() &&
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

    /** After a boot the root shell is still opening when this runs. */
    private suspend fun rootSoon(): Boolean {
        repeat(ROOT_WAIT_TRIES) {
            if (IslandGrants.possible()) return true
            if (!RootShell.wanted) return false
            delay(ROOT_WAIT_MS)
        }
        return IslandGrants.possible()
    }

    private companion object {
        const val ROOT_WAIT_TRIES = 14
        const val ROOT_WAIT_MS = 300L
    }
}
