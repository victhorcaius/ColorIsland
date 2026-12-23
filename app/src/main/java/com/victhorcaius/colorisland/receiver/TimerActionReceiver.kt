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
import com.victhorcaius.colorisland.util.InAppTimer
import com.victhorcaius.colorisland.util.runCatchingLogged

class TimerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatchingLogged("TimerActionReceiver", "Timer action handling failed") {
            InAppTimer.handle(context, intent.action)
        }
    }
}
