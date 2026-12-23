/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 *
 * Part of ColorIsland, not of the original app.
 */

package com.victhorcaius.colorisland.island

import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.IslandPriority
import com.victhorcaius.colorisland.util.UnlockScan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class Stage {
    /** Nothing but the camera hole, whether or not something waits behind it. */
    Hidden,
    Capsule,
    Card,

    /** The phone looks for a face, or a finger has just been read. */
    Unlock
}

/** What the island shows right now. There is one shape and it is in one stage, so two things can never overlap. */
data class Scene(
    val stage: Stage = Stage.Hidden,
    val card: IslandNotification? = null,
    /** What the other apps have on the island, one event each. An open island lists them under its first card. */
    val others: List<IslandNotification> = emptyList(),
    /** The user opened it, so everything is shown; a card that opened by itself shows only its own news. */
    val whole: Boolean = false,
    /** Which way the last switch went: -1, 0 (none) or 1. */
    val turn: Int = 0,
    /** Something was put away behind the hole, a swipe there brings it back. */
    val waiting: Boolean = false,
    val unlock: UnlockScan.State? = null
)

data class BrainRules(
    val autoHide: Boolean = true,
    val hideAfterMs: Long = 5_000L
)

/**
 * Decides what the island shows. No drawing and no Android in here: events and touches go in, a [Scene] comes out.
 *
 * With auto-hide off nothing in this class ever takes an event away by itself: it leaves when its app ends it or the user
 * swipes it into the camera. Everything runs on the thread of [scope].
 */
class IslandBrain(private val scope: CoroutineScope) {
    private val _scene = MutableStateFlow(Scene())
    val scene: StateFlow<Scene> = _scene

    var rules = BrainRules()
        set(value) {
            if (field == value) return
            field = value
            publish()
            restartTimers()
        }

    private var cards: List<IslandNotification> = emptyList()

    /** Put away by the user or by the timer. An event that changes in a way worth telling comes back. */
    private val away = HashSet<String>()
    private var focus: String? = null

    /** What the user has swiped into the lens one after the other, the last one at the end. Swiping out brings them back. */
    private val passed = ArrayList<String>()

    /** What was shown when everything was put away. */
    private var left: String? = null
    private var open = false
    private var openedByUser = false
    private var turn = 0
    private var covered = false
    private var held = false
    private var typing = false
    private var unlock: UnlockScan.State? = null

    private var hideJob: Job? = null
    private var closeJob: Job? = null

    // ---- what happens on the phone

    /** The events the island may show now, the most important one first. */
    fun show(list: List<IslandNotification>) {
        val before = cards.associateBy { it.key }
        val known = cards.isNotEmpty() || list.isEmpty()
        cards = list
        val keys = list.mapTo(HashSet()) { it.key }
        away.retainAll(keys)
        val names = list.mapTo(HashSet()) { it.group }
        passed.retainAll(names)
        var changed = false
        for (card in list) {
            val old = before[card.key]
            if (old != null && !isNews(old, card)) continue
            away.remove(card.key)
            passed.remove(card.group)
            // The newest event is the one to look at, but it does not push a call or an open card aside
            if (known || focus == null) if (mayTakeOver(card)) focus = card.key
            changed = true
        }
        if (focus != null && focus !in keys) {
            focus = null
            turn = 0
            if (open) shut()
        }
        publish()
        if (changed || before.keys != keys) restartTimers()
    }

    /** [key] arrived and is worth opening by itself. */
    fun open(key: String) {
        val card = cards.firstOrNull { it.key == key } ?: return
        if (covered || !mayTakeOver(card)) return
        away.remove(key)
        focus = key
        turn = 0
        if (!open) {
            open = true
            openedByUser = false
        }
        publish()
        restartTimers()
    }

    /** The shade is open, the screen is turned, a video fills it: the island steps back and forgets nothing. */
    fun cover(on: Boolean) {
        if (covered == on) return
        covered = on
        if (on) shut()
        publish()
        restartTimers()
    }

    fun unlock(state: UnlockScan.State) {
        val next = state.takeIf { it.active }
        if (next == unlock) return
        if (next != null && unlock == null) shut()
        unlock = next
        publish()
        restartTimers()
    }

    // ---- what the user does

    /** A finger is on the island: nothing closes under it. */
    fun hold(on: Boolean) {
        if (held == on) return
        held = on
        restartTimers()
    }

    fun typing(on: Boolean) {
        if (typing == on) return
        typing = on
        if (on) openedByUser = true
        restartTimers()
    }

    /** The user has done something with the open card: it now stays until they leave it. */
    fun engage() {
        if (!open || openedByUser) return
        openedByUser = true
        restartTimers()
    }

    fun tap() {
        when (_scene.value.stage) {
            Stage.Capsule -> openNow()
            Stage.Hidden -> if (away.isNotEmpty() && !covered) {
                bringBack()
                openNow()
            }
            else -> Unit
        }
    }

    /**
     * Swipe into the camera: another app's event takes the place, the next one when the finger went left ([way] 1), the one
     * before when it went right (-1). Once all of them have had their turn everything waits behind the lens.
     */
    fun inward(way: Int) {
        val now = current() ?: return
        passed.remove(now.group)
        passed += now.group
        val groups = groups()
        val at = groups.indexOfFirst { it.first().group == now.group }
        val next = (1 until groups.size).map { groups[(at + it * way).mod(groups.size)] }.firstOrNull { it.first().group !in passed }
        if (next == null) return hide()
        focus = next.first().key
        turn = way
        publish()
        restartTimers()
    }

    /** Swipe out of the camera: brings back what went in last. False when nothing did, and then nothing moves. */
    fun outward(way: Int): Boolean {
        if (covered) return false
        val now = current() ?: return reveal()
        val back = generateSequence { passed.removeLastOrNull() }.firstOrNull { it != now.group }
            ?: cards.filter { it.key in away && it.group != now.group }.let { list -> list.firstOrNull { it.key == left } ?: list.firstOrNull() }?.group
            ?: return false
        val group = cards.filter { it.group == back }
        away.removeAll(group.mapTo(HashSet()) { it.key })
        focus = group.first().key
        turn = way
        publish()
        restartTimers()
        return true
    }

    /** Everything that waits behind the lens is there again, beginning with what was seen last. */
    fun reveal(): Boolean {
        if (away.isEmpty() || covered) return false
        bringBack()
        publish()
        restartTimers()
        return true
    }

    /** All at once behind the lens, only a ringing call stays. */
    fun hide() {
        left = current()?.key ?: left
        shut()
        cards.filterNot { it.mustStay() }.forEach { away += it.key }
        focus = null
        turn = 0
        publish()
        restartTimers()
    }

    fun close() {
        if (!open) return
        shut()
        publish()
        restartTimers()
    }

    /** The next app's event, [step] is 1 or -1. False when there is no other, and then nothing moves. */
    fun turn(step: Int): Boolean {
        val groups = groups()
        if (groups.size < 2) return false
        val now = groups.indexOfFirst { group -> group.any { it.key == current()?.key } }.coerceAtLeast(0)
        focus = groups[(now + step).mod(groups.size)].first().key
        turn = step
        if (open) openedByUser = true
        publish()
        restartTimers()
        return true
    }

    // ---- inside

    private fun openNow() {
        open = true
        openedByUser = true
        publish()
        restartTimers()
    }

    private fun shut() {
        open = false
        openedByUser = false
        typing = false
    }

    private fun bringBack() {
        away.clear()
        val card = cards.firstOrNull { it.key == left }
        focus = card?.key
        passed.remove(card?.group)
        turn = 0
    }

    private fun shown(): List<IslandNotification> = cards.filter { it.key !in away }

    private fun current(): IslandNotification? = shown().let { list -> list.firstOrNull { it.key == focus } ?: list.firstOrNull() }

    /** One group for each app that sends messages, one for each of the other events. Newest first inside. */
    private fun groups(): List<List<IslandNotification>> =
        shown().groupBy { it.group }.values.toList()

    private fun othersThan(now: IslandNotification): List<IslandNotification> {
        val groups = groups()
        val at = groups.indexOfFirst { group -> group.any { it.key == now.key } }
        return (1 until groups.size).map { groups[(at + it).mod(groups.size)].first() }
    }

    private fun mayTakeOver(card: IslandNotification): Boolean {
        val now = current() ?: return true
        if (now.key == card.key || card.mustStay()) return true
        return !now.mustStay() && !typing && !(open && openedByUser)
    }

    private fun publish() {
        val now = current()
        if (now == null) shut()
        val waiting = cards.filter { it.key in away }
        _scene.value = when {
            unlock != null -> Scene(Stage.Unlock, unlock = unlock)
            covered -> Scene(Stage.Hidden)
            now != null -> Scene(
                if (open) Stage.Card else Stage.Capsule, now, others = othersThan(now), whole = open && openedByUser,
                turn = turn, waiting = waiting.isNotEmpty()
            )
            waiting.isEmpty() -> Scene(Stage.Hidden)
            else -> Scene(Stage.Hidden, waiting = true)
        }
    }

    private fun restartTimers() {
        hideJob?.cancel()
        closeJob?.cancel()
        if (held || typing || covered || unlock != null) return
        val card = current() ?: return
        if (open) {
            val wait = when {
                card.mustStay() -> return
                !openedByUser -> OPEN_MS
                rules.autoHide -> READ_MS
                else -> return
            }
            closeJob = scope.launch {
                delay(wait)
                close()
            }
        } else if (rules.autoHide && shown().any { !it.staysOut() }) {
            hideJob = scope.launch {
                delay(rules.hideAfterMs)
                left = current()?.key ?: left
                shown().filterNot { it.staysOut() }.forEach { away += it.key }
                focus = null
                turn = 0
                publish()
            }
        }
    }

    companion object {
        /** A card that opened by itself closes again after this. */
        const val OPEN_MS = 5_000L

        /** A card the user opened and then left alone, with auto-hide on. */
        const val READ_MS = 15_000L

        /** Needs an answer: never pushed aside, never put away. */
        private fun IslandNotification.mustStay() = mode == IslandMode.IncomingCall && isCallRinging

        /** What the user follows all the time is not put away by the timer. */
        private fun IslandNotification.staysOut() = mode == IslandMode.IncomingCall || mode == IslandMode.Navigation

        /** One for each app that sends messages, one for each of the other events. */
        private val IslandNotification.group: String
            get() = if (mode == IslandMode.Notification) "app:$packageName" else key

        /** Whether the change from [old] to [new] is worth showing again after it was put away. */
        internal fun isNews(old: IslandNotification, new: IslandNotification): Boolean = when (new.mode) {
            IslandMode.Notification ->
                old.timeMillis != new.timeMillis || old.title != new.title || old.text != new.text
            IslandMode.Music -> new.mediaIsPlaying && !old.mediaIsPlaying
            IslandMode.Timer -> new.timerFinished && !old.timerFinished
            IslandMode.IncomingCall -> new.isCallRinging && !old.isCallRinging
            IslandMode.DownloadUpload -> new.transferState != old.transferState
            else -> old.mode != new.mode || old.category != new.category
        }

        fun order(list: List<IslandNotification>): List<IslandNotification> = IslandPriority.order(list)
    }
}
