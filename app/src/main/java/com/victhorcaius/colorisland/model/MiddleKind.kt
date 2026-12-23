/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.model

/** What can stand in the middle of the island. The user puts them in order; whatever is not in the order goes to the bubbles. */
enum class MiddleKind(val id: String) {
    Music("music"),
    Call("call"),
    Route("route"),
    Clock("clock"),
    Record("record"),
    Delivery("delivery"),
    Transfer("transfer"),
    Message("message"),

    /** Ring mode, charger, volume, torch, headphones: it is there for a moment and says one thing. */
    State("state");

    companion object {
        /** Music before all, then what goes on for a while. */
        val DEFAULT = listOf(Music, Call, Route, Clock, Record, Delivery)

        fun of(card: IslandNotification): MiddleKind = when (card.mode) {
            IslandMode.Music -> Music
            IslandMode.IncomingCall -> Call
            IslandMode.Navigation -> Route
            IslandMode.Timer, IslandMode.Stopwatch -> Clock
            IslandMode.ScreenRecording, IslandMode.AudioRecording -> Record
            IslandMode.LiveActivity -> Delivery
            IslandMode.DownloadUpload -> Transfer
            IslandMode.Notification -> Message
            else -> State
        }

        fun write(order: List<MiddleKind>): String = order.joinToString(",") { it.id }

        /** Null when nothing was chosen yet; an empty choice is one, too. */
        fun read(text: String?): List<MiddleKind>? =
            text?.split(',')?.mapNotNull { id -> entries.firstOrNull { it.id == id.trim() } }?.distinct()
    }
}
