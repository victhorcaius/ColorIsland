/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.model.DndChoice
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification

/** Which of the events on the phone the island shows, and which of them open by themselves. */
object IslandFilter {
    /** These say nothing new while their own app is in front of the user. */
    private val OWN_APP_SHOWS_IT = setOf(
        IslandMode.Music, IslandMode.Navigation, IslandMode.Timer, IslandMode.Stopwatch, IslandMode.AudioRecording,
        IslandMode.LiveActivity
    )

    fun visible(
        cards: List<IslandNotification>,
        settings: ColorIslandSettings,
        /** The app in front, null when it is not known: then nothing is left out because of it. */
        front: String?,
        locked: Boolean
    ): List<IslandNotification> = IslandBrain.order(cards.filter { card ->
        val event = IslandEvent.forNotification(card)
        when {
            event != null && !settings.isEventEnabled(event.id) -> false
            // Nobody but the user is to see what is on it
            locked && card.mode == IslandMode.Shelf -> false
            locked && settings.hideAllOnLockScreen && event != IslandEvent.CALL -> false
            else -> !inOwnApp(card, front)
        }
    })

    private fun inOwnApp(card: IslandNotification, front: String?): Boolean {
        if (front.isNullOrEmpty() || card.packageName != front) return false
        return card.mode in OWN_APP_SHOWS_IT ||
            card.mode == IslandMode.IncomingCall && !card.isCallRinging && !card.isCallConnecting
    }

    /** Whether [card] goes once its app is in front: a message because it was read, the rest because the app shows it. */
    fun goesWithItsApp(card: IslandNotification): Boolean =
        card.contentIntent != null && (card.mode == IslandMode.Notification || inOwnApp(card, card.packageName))

    /** [quiet]: Do Not Disturb is on. What comes then is on the island, too, but it does not open for it. */
    fun opens(card: IslandNotification, settings: ColorIslandSettings, quiet: Boolean = false): Boolean {
        val event = IslandEvent.forNotification(card) ?: return false
        if (card.mode == IslandMode.IncomingCall) return card.isCallRinging
        if (quiet && settings.dnd != DndChoice.Open) return false
        return settings.autoExpandOnNotification && card.isLoud && event in IslandEvent.AUTO_EXPAND_BY_DEFAULT
    }
}
