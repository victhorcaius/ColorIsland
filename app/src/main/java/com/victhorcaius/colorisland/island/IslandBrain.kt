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
import java.util.Collections
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class Stage {
    /** Nothing but the camera hole, whether or not something waits behind it. */
    Hidden,

    /** Put away on a screen that lies on its side, where no camera hides it: a small round picture is left. */
    Dot,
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
    /**
     * What stands in the bubbles beside the capsule: the next ones on either side, where a swipe leads to. The rest of
     * [others] waits further out.
     */
    val rightBubble: IslandNotification? = null,
    val leftBubble: IslandNotification? = null,
    /** The user opened it, so everything is shown; a card that opened by itself shows only its own news. */
    val whole: Boolean = false,
    /** Which way the last switch went: -1, 0 (none) or 1. */
    val turn: Int = 0,
    /** Put away behind the hole: what a tap or a swipe there brings back, the one that would show first at the beginning. */
    val behind: List<IslandNotification> = emptyList(),
    val unlock: UnlockScan.State? = null
) {
    val waiting: Boolean get() = behind.isNotEmpty()
}

/** What a swipe to the side has led to. */
enum class Swiped { Nowhere, ToAnother, Away, Back }

data class BrainRules(
    val autoHide: Boolean = true,
    val hideAfterMs: Long = 5_000L,
    /** What is put away stays as a [Stage.Dot]. */
    val dot: Boolean = false,
    /** There are bubbles beside the capsule. Once one of them is taken, news stands on the left and leaves the middle alone. */
    val bubbles: Boolean = true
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

    /**
     * The groups side by side, as on a strip that runs through the middle: a swipe moves it on by one. Nobody changes places
     * by themselves, so a swipe back finds the same one.
     */
    private val strip = ArrayList<String>()

    /** The group whose app the user has just opened. It is about to go, so it does not show up again in between. */
    private var opened: String? = null
    private var openedJob: Job? = null

    /** The group in the middle. */
    private var main: String? = null

    /** Who was there when the strip was last put right, null when it has to be done again. */
    private var settled: Set<String>? = null

    /** Who had the middle before a card opened by itself; it gets it back when that folds up again. */
    private var back: String? = null

    /** What was shown when everything was put away. */
    private var left: String? = null
    private var open = false
    private var openedByUser = false
    private var turn = 0
    private var covered = false
    private var aside = false
    private var asideJob: Job? = null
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
        val groups = list.mapTo(LinkedHashSet()) { it.group }
        val row = strip.toList()
        strip.retainAll(groups)
        // What is new stands on the left of the middle
        for (group in (groups - strip.toSet()).reversed()) moveBeside(group)
        var changed = false
        for (card in list) {
            val old = before[card.key]
            if (old != null && !isNews(old, card)) continue
            away.remove(card.key)
            if (old != null && card.group == opened) opened = null
            // The newest event is the one to look at, but it does not push a call or an open card aside
            if (known || focus == null) if (goesBeside(card)) moveBeside(card.group) else if (mayTakeOver(card)) focus = card.key
            changed = true
        }
        if (focus != null && focus !in keys) {
            // What stood beside it moves up
            focus = successor(row, before[focus]?.group)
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
        if (!open) {
            // Only a visit: with two others there it goes to its bubble afterwards
            if (goesBeside(card)) {
                moveBeside(card.group)
                back = main
            }
            open = true
            openedByUser = false
        }
        focus = key
        turn = 0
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

    /** Something of the system opens on top, started from the island: it steps aside in one movement for a moment. */
    fun stepAside() {
        aside = true
        shut()
        publish()
        restartTimers()
        asideJob?.cancel()
        asideJob = scope.launch {
            delay(ASIDE_MS)
            aside = false
            publish()
            restartTimers()
        }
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
            Stage.Hidden, Stage.Dot -> if (away.isNotEmpty() && !covered && !aside) {
                bringBack()
                openNow()
            }
            else -> Unit
        }
    }

    /**
     * A swipe along the strip, [way] is 1 when the finger went left and -1 when it went right. Back again leads to the one
     * before. Beyond the last one on either side everything goes behind the lens, and a swipe there brings it back.
     */
    fun swipe(way: Int): Swiped {
        if (covered || aside || typing || unlock != null) return Swiped.Nowhere
        val now = current() ?: return if (reveal()) Swiped.Back else Swiped.Nowhere
        val groups = groups()
        val next = groups.getOrNull(groups.indexOfFirst { it.first().group == now.group } + way)
        if (next == null) {
            if (cards.all { it.mustStay() || it.key in away }) return Swiped.Nowhere
            hide()
            return Swiped.Away
        }
        focus = next.first().key
        main = next.first().group
        turn = way
        if (open) openedByUser = true
        publish()
        restartTimers()
        return Swiped.ToAnother
    }

    /** Everything that waits behind the lens is there again, beginning with what was seen last. */
    fun reveal(): Boolean {
        if (away.isEmpty() || covered) return false
        bringBack()
        publish()
        restartTimers()
        return true
    }

    /** The one beside the capsule was tapped: the two change places. */
    fun choose(key: String) {
        if (covered || aside || typing || open) return
        val group = shown().firstOrNull { it.key == key }?.group ?: return
        val here = strip.indexOf(main)
        val there = strip.indexOf(group)
        if (here >= 0 && there >= 0) Collections.swap(strip, here, there)
        main = group
        focus = key
        turn = 0
        publish()
        restartTimers()
    }

    /** On the open island [key] comes first, and after it whoever is next to it on the strip. */
    fun turnTo(key: String) {
        if (!open || typing) return
        val card = shown().firstOrNull { it.key == key } ?: return
        focus = key
        main = card.group
        openedByUser = true
        turn = 1
        publish()
        restartTimers()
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

    /**
     * The user opens the app [key] belongs to. The card goes behind the lens in one movement, or the next event takes its
     * place. Should its app not take the event away it is back after a moment.
     */
    fun leave(key: String) {
        opened = cards.firstOrNull { it.key == key }?.group
        shut()
        turn = 0
        // Whoever takes the place keeps it
        focus = successor(strip, opened) ?: current()?.key
        publish()
        restartTimers()
        openedJob?.cancel()
        openedJob = scope.launch {
            delay(OPENED_MS)
            opened = null
            publish()
            restartTimers()
        }
    }

    fun close() {
        if (!open) return
        shut()
        publish()
        restartTimers()
    }

    // ---- inside

    private fun openNow() {
        open = true
        openedByUser = true
        publish()
        restartTimers()
    }

    private fun shut() {
        if (open && !openedByUser) back?.let { group -> shown().firstOrNull { it.group == group }?.let { focus = it.key } }
        back = null
        open = false
        openedByUser = false
        typing = false
    }

    private fun bringBack() {
        away.clear()
        settled = null
        focus = left?.takeIf { key -> cards.any { it.key == key } }
        turn = 0
    }

    private fun shown(): List<IslandNotification> = cards.filter { it.key !in away && it.group != opened }

    private fun current(): IslandNotification? = shown().let { list -> list.firstOrNull { it.key == focus } ?: list.firstOrNull() }

    /** One group for each app that sends messages, one for each of the other events, in their order on the strip. */
    private fun groups(of: List<IslandNotification> = shown()): List<List<IslandNotification>> =
        of.groupBy { it.group }.entries.sortedBy { strip.indexOf(it.key) }.map { it.value }

    /** The first events of all other groups: the one in the middle, if this is only a visitor, then along the strip and round. */
    private fun othersThan(now: IslandNotification, of: List<IslandNotification> = shown()): List<IslandNotification> {
        val groups = groups(of)
        val at = groups.indexOfFirst { group -> group.any { it.key == now.key } }
        return (1 until groups.size).map { groups[(at + it).mod(groups.size)].first() }.sortedBy { it.group != main }
    }

    /** Who follows when [gone] ends: the one on its right, or else the one on its left. */
    private fun successor(row: List<String>, gone: String?): String? {
        val at = row.indexOf(gone)
        if (at < 0) return null
        val there = shown().mapTo(HashSet()) { it.group }
        val next = row.drop(at).firstOrNull { it in there } ?: row.take(at).lastOrNull { it in there }
        return shown().firstOrNull { it.group == next }?.key
    }

    /** The middle and one bubble are taken by others: news stands beside them and leaves them where they are. */
    private fun goesBeside(card: IslandNotification): Boolean =
        rules.bubbles && !card.mustStay() && !(open && openedByUser) && card.group != main &&
            shown().mapTo(HashSet()) { it.group }.let { main in it && (it - card.group).size >= 2 }

    /** To the place on the left of the middle; who is beside it already stays there. */
    private fun moveBeside(group: String) {
        val row = groups().map { it.first().group }
        val away = row.indexOf(group) - row.indexOf(main)
        if (group in strip && main in row && abs(away) == 1) return
        strip.remove(group)
        strip.add(strip.indexOf(main).coerceAtLeast(0), group)
    }

    /**
     * Puts the strip right after somebody has come or gone: with three or more there is one on each side of the middle, the
     * last one of the longer side goes round to the other. A swipe or a tapped bubble changes nothing here.
     */
    private fun settle(now: IslandNotification) {
        if (now.group != main) settled = null
        main = now.group
        val row = groups().map { it.first().group }
        if (row.toSet() == settled) return
        settled = row.toSet()
        if (row.size < 3) return
        if (row.first() == main) move(row.last(), strip.indexOf(main))
        else if (row.last() == main) move(row.first(), strip.indexOf(main) + 1)
    }

    private fun move(group: String, to: Int) {
        val from = strip.indexOf(group)
        strip.removeAt(from)
        strip.add(if (from < to) to - 1 else to, group)
    }

    private fun mayTakeOver(card: IslandNotification): Boolean {
        val now = current() ?: return true
        if (now.key == card.key || card.mustStay()) return true
        return !now.mustStay() && !typing && !(open && openedByUser)
    }

    private fun publish() {
        val now = current()
        // A card that has opened by itself is a guest and changes nothing
        if (now == null) shut() else if (!open || openedByUser) settle(now)
        _scene.value = when {
            unlock != null -> Scene(Stage.Unlock, unlock = unlock)
            covered || aside -> Scene(Stage.Hidden)
            now != null -> Scene(
                if (open) Stage.Card else Stage.Capsule, now, others = othersThan(now),
                rightBubble = beside(now, 1), leftBubble = beside(now, -1), whole = open && openedByUser,
                turn = turn
            )
            else -> {
                val waiting = cards.filter { it.key in away }
                val first = waiting.firstOrNull { it.key == left } ?: waiting.firstOrNull()
                if (first == null) Scene(Stage.Hidden)
                else Scene(if (rules.dot) Stage.Dot else Stage.Hidden, behind = listOf(first) + othersThan(first, waiting))
            }
        }
    }

    private fun beside(now: IslandNotification, way: Int): IslandNotification? {
        if (!rules.bubbles) return null
        val groups = groups()
        return groups.getOrNull(groups.indexOfFirst { it.first().group == now.group } + way)?.first()
    }

    private fun restartTimers() {
        hideJob?.cancel()
        closeJob?.cancel()
        if (held || typing || covered || aside || unlock != null) return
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

        /** Long enough for a sheet of the system to be there; as long as that covers the island it stays away anyway. */
        const val ASIDE_MS = 1_200L

        /** An app that has been opened from its card has this long to take the event away. */
        const val OPENED_MS = 2_500L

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
