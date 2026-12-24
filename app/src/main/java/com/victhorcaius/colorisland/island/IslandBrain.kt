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
import com.victhorcaius.colorisland.model.MiddleKind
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

    /** Nothing is going on, and still the island is there: the capsule, plain black. */
    Plain,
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
    /** The song whose words may be shown, also while something else is in the middle or the island is away by itself. */
    val song: IslandNotification? = null,
    /** It opened by itself for one more message of an app that has just sent one: only a line or two. */
    val brief: Boolean = false,
    /** Which way the last switch went: -1, 0 (none) or 1. */
    val turn: Int = 0,
    /** Put away behind the hole: what a tap or a swipe there brings back, the one that would show first at the beginning. */
    val behind: List<IslandNotification> = emptyList(),
    /** The plain island is put away behind the hole. */
    val bare: Boolean = false,
    val unlock: UnlockScan.State? = null
) {
    val waiting: Boolean get() = behind.isNotEmpty() || bare
}

/** What a swipe to the side has led to. */
enum class Swiped { Nowhere, ToAnother, Away, Back }

data class BrainRules(
    val autoHide: Boolean = true,
    val hideAfterMs: Long = 5_000L,
    /** What is put away stays as a [Stage.Dot]. */
    val dot: Boolean = false,
    /**
     * How many bubbles there are beside the capsule. A single one is on the right. With two of them news stands on the left as
     * soon as the right one is taken.
     */
    val bubbles: Int = 2,
    /** Who has the middle before others; whatever is not in here comes last and all alike. */
    val middle: List<MiddleKind> = MiddleKind.DEFAULT,
    /** Without anything to show it stays as [Stage.Plain], upright at least and only as long as nothing hides by itself. */
    val always: Boolean = false
)

/**
 * Decides what the island shows. No drawing and no Android in here: events and touches go in, a [Scene] comes out.
 *
 * With auto-hide off nothing in this class ever takes an event away by itself: it leaves when its app ends it or the user
 * swipes it into the camera. Everything runs on the thread of [scope].
 */
class IslandBrain(private val scope: CoroutineScope, private val clock: () -> Long = { System.nanoTime() / 1_000_000L }) {
    private val _scene = MutableStateFlow(Scene())
    val scene: StateFlow<Scene> = _scene

    var rules = BrainRules()
        set(value) {
            if (field == value) return
            val order = field.middle != value.middle
            field = value
            // The user has just put them in another order and wants to see it
            if (order && !(open && openedByUser)) {
                picked = null
                focus = shown().minByOrNull { weight(it) * 2 + if (it.key == focus) 0 else 1 }?.key
            }
            publish()
            restartTimers()
        }

    private var cards: List<IslandNotification> = emptyList()

    /** Put away by the user or by the timer. An event that changes in a way worth telling comes back. */
    private val away = HashSet<String>()
    /** The user has sent the island away, not the timer. */
    private var sentAway = false

    /** The same for the plain island: whoever has put the island away does not want it back only because an event has ended. */
    private var plainAway = false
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

    /** The user has brought it there by a swipe or a tap: then it stays, whatever would come before it otherwise. */
    private var picked: String? = null

    /** Who was there when the strip was last put right, null when it has to be done again. */
    private var settled: Set<String>? = null

    /** Who had the middle before a card opened by itself; it gets it back when that folds up again. */
    private var back: String? = null

    /** What was shown when everything was put away, and whether the user had picked it. */
    private var left: String? = null
    private var leftPicked = false
    private var open = false
    private var openedByUser = false
    private var brief = false

    /** When a message of each app last opened the island. */
    private val told = HashMap<String, Long>()
    private var turn = 0
    private var covered = false
    private var aside = false
    private var asideJob: Job? = null
    private var held = false
    private var typing = false
    private var unlock: UnlockScan.State? = null

    /** The card that is open for something that is being dragged across the screen. */
    private var offered: String? = null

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
        if (picked !in groups) picked = null
        for (group in (groups - strip.toSet()).reversed()) moveBeside(group)
        var changed = false
        for (card in list) {
            val old = before[card.key]
            if (old != null && !isNews(old, card)) continue
            away.remove(card.key)
            if (card.mode == IslandMode.Music) sentAway = false
            plainAway = false
            if (old != null && card.group == opened) opened = null
            // What matters most has the middle, all other news stands beside it; nobody pushes a call or an open card aside
            if (known) if (goesBeside(card)) moveBeside(card.group) else if (mayTakeOver(card)) focus = card.key
            changed = true
        }
        if (focus != null && focus !in keys) {
            focus = successor(row, before[focus]?.group)
            main = groupOf(focus)
            turn = 0
            if (open) shut()
        }
        publish()
        if (changed || before.keys != keys) restartTimers()
    }

    /** [key] arrived and is worth opening by itself. */
    fun open(key: String) {
        val card = cards.firstOrNull { it.key == key } ?: return
        val again = card.mode == IslandMode.Notification && told[card.group].let { it != null && clock() - it < AGAIN_MS }
        told[card.group] = clock()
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
        brief = again && !openedByUser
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

    /**
     * Something is being dragged: the card [key] is open for it as long as that goes on, whatever else there is and also where
     * the island would otherwise be out of the way. Null when it has ended; what was let go on it is then shown for a moment
     * if it was [taken].
     */
    fun offer(key: String?, taken: Boolean = false) {
        val before = offered
        if (before == key) return
        offered = key
        if (key == null && taken && !covered) cards.firstOrNull { it.key == before }?.let { card ->
            away.remove(card.key)
            if (!open) back = main
            open = true
            openedByUser = false
            brief = false
            focus = card.key
            turn = 0
        }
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
        if (on && brief) {
            brief = false
            publish()
        }
        restartTimers()
    }

    /** The user has done something with the open card: it now stays until they leave it. */
    fun engage() {
        if (!open || openedByUser) return
        openedByUser = true
        if (brief) {
            brief = false
            publish()
        }
        restartTimers()
    }

    /** Something on the open card takes its time. */
    fun keep() = restartTimers()

    fun tap() {
        when (_scene.value.stage) {
            Stage.Capsule -> openNow()
            Stage.Hidden, Stage.Dot -> if (away.isNotEmpty() && !covered && !aside) {
                bringBack()
                openNow()
            } else reveal()
            else -> Unit
        }
    }

    /**
     * A swipe along the strip, [way] is 1 when the finger went left and -1 when it went right. Back again leads to the one
     * before. Beyond the last one on either side everything goes behind the lens, and a swipe there brings it back. So does
     * the plain island when nothing else is there.
     */
    fun swipe(way: Int): Swiped {
        if (covered || aside || typing || unlock != null) return Swiped.Nowhere
        val now = current() ?: return when {
            reveal() -> Swiped.Back
            _scene.value.stage == Stage.Plain -> {
                hide()
                Swiped.Away
            }
            else -> Swiped.Nowhere
        }
        val groups = groups()
        val next = groups.getOrNull(groups.indexOfFirst { it.first().group == now.group } + way)
        if (next == null) {
            if (cards.all { it.mustStay() || it.key in away }) return Swiped.Nowhere
            hide()
            return Swiped.Away
        }
        focus = next.first().key
        pick(next.first().group)
        turn = way
        if (open) openedByUser = true
        brief = false
        publish()
        restartTimers()
        return Swiped.ToAnother
    }

    /** Everything that waits behind the lens is there again, beginning with what was seen last. */
    fun reveal(): Boolean {
        if (away.isEmpty() && !_scene.value.bare || covered) return false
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
        pick(group)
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
        pick(card.group)
        openedByUser = true
        brief = false
        turn = 1
        publish()
        restartTimers()
    }

    /** All at once behind the lens, only a ringing call stays. */
    fun hide() {
        remember()
        shut()
        cards.filterNot { it.mustStay() }.forEach { away += it.key }
        focus = null
        sentAway = true
        plainAway = true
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
        focus = successor(strip, opened)
        main = groupOf(focus)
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
        brief = false
        open = false
        openedByUser = false
        typing = false
    }

    private fun bringBack() {
        away.clear()
        sentAway = false
        plainAway = false
        settled = null
        val first = firstOf(cards)
        focus = first?.key
        picked = first?.group.takeIf { leftPicked && first?.key == left }
        turn = 0
    }

    /** The smaller, the closer to the middle. A call that rings needs an answer and is before all. */
    private fun weight(card: IslandNotification): Int =
        if (card.mustStay()) 0 else rules.middle.indexOf(MiddleKind.of(card)).let { if (it < 0) LAST else it + 1 }

    private fun pick(group: String) {
        main = group
        picked = group
    }

    private fun remember() {
        val now = current() ?: return
        left = now.key
        leftPicked = now.group == picked
        picked = null
    }

    /** Who comes back first: the one the user had picked, else what matters most, and of several alike the one seen last. */
    private fun firstOf(list: List<IslandNotification>): IslandNotification? =
        list.firstOrNull { it.key == left && leftPicked } ?: list.minByOrNull { weight(it) * 2 + if (it.key == left) 0 else 1 }

    private fun groupOf(key: String?): String? = cards.firstOrNull { it.key == key }?.group

    private fun shown(): List<IslandNotification> = cards.filter { it.key !in away && it.group != opened }

    private fun current(): IslandNotification? = shown().let { list -> list.firstOrNull { it.key == focus } ?: list.minByOrNull { weight(it) } }

    /** One group for each app that sends messages, one for each of the other events, in their order on the strip. */
    private fun groups(of: List<IslandNotification> = shown()): List<List<IslandNotification>> =
        of.groupBy { it.group }.entries.sortedBy { strip.indexOf(it.key) }.map { it.value }

    /** The first events of all other groups: the one in the middle, if this is only a visitor, then along the strip and round. */
    private fun othersThan(now: IslandNotification, of: List<IslandNotification> = shown()): List<IslandNotification> {
        val groups = groups(of)
        val at = groups.indexOfFirst { group -> group.any { it.key == now.key } }
        return (1 until groups.size).map { groups[(at + it).mod(groups.size)].first() }.sortedBy { it.group != main }
    }

    /** Who follows when [gone] ends: another one of the same group, else what matters most; of several alike the nearest, right first. */
    private fun successor(row: List<String>, gone: String?): String? {
        val at = row.indexOf(gone)
        if (at < 0) return null
        val there = shown()
        return (row.drop(at) + row.take(at).reversed()).mapNotNull { group -> there.firstOrNull { it.group == group } }
            .let { near -> near.firstOrNull { it.group == gone } ?: near.minByOrNull { weight(it) } }?.key
    }

    /**
     * Whether news stands beside the middle and leaves it alone: when something that matters more is there or the user has
     * picked it, and among equals once a bubble is taken.
     */
    private fun goesBeside(card: IslandNotification): Boolean {
        if (rules.bubbles == 0 || card.mustStay() || open && openedByUser || card.group == main) return false
        val now = shown().firstOrNull { it.group == main } ?: return false
        if (picked == main || weight(card) != weight(now)) return picked == main || weight(card) > weight(now)
        return rules.bubbles > 1 && shown().mapTo(HashSet()) { it.group }.let { (it - card.group).size >= 2 }
    }

    /**
     * To a place next to the middle: the free one, right before left, else where the less important one stands. Who is there
     * already stays. A single bubble is on the right.
     */
    private fun moveBeside(group: String) {
        val row = groups().map { it.first() }.filter { it.group in strip }
        val at = row.indexOfFirst { it.group == main }
        if (at < 0) {
            if (group !in strip) strip.add(0, group)
            return
        }
        val right = row.getOrNull(at + 1)
        val left = row.getOrNull(at - 1)
        if (group == right?.group || rules.bubbles > 1 && group == left?.group) return
        val toRight = rules.bubbles < 2 || right == null || left != null && weight(right) > weight(left)
        strip.remove(group)
        strip.add(strip.indexOf(main) + if (toRight) 1 else 0, group)
    }

    /**
     * Puts the strip right after somebody has come or gone: with three or more there is one on each side of the middle, the
     * last one of the longer side goes round to the other. A swipe or a tapped bubble changes nothing here.
     */
    private fun settle(now: IslandNotification) {
        val fresh = now.group != main
        if (fresh) picked = null
        main = now.group
        focus = now.key
        val row = groups().map { it.first().group }
        if (row.toSet() == settled && !fresh) return
        settled = row.toSet()
        // Pushed out of the middle by news one goes to the first bubble, the one on the right
        if (row.size == 2 && fresh && row.last() == main) move(row.first(), strip.indexOf(main) + 1)
        if (row.size < 3 || rules.bubbles < 2) return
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
        val guest = offered?.let { key -> cards.firstOrNull { it.key == key } }
        // A card that has opened by itself is a guest and changes nothing
        if (now == null) shut() else if (!open || openedByUser) settle(now)
        val seen = when {
            unlock != null -> Scene(Stage.Unlock, unlock = unlock)
            guest != null -> Scene(Stage.Card, guest, others = if (covered) emptyList() else groups().map { it.first() }.filter { it.group != guest.group }.sortedBy { it.group != main })
            covered || aside -> Scene(Stage.Hidden)
            now != null -> Scene(
                if (open) Stage.Card else Stage.Capsule, now, others = othersThan(now),
                rightBubble = beside(now, 1), leftBubble = beside(now, -1), whole = open && openedByUser, brief = open && brief,
                turn = turn
            )
            else -> {
                val waiting = cards.filter { it.key in away }
                val first = firstOf(waiting)
                val behind = if (first == null) emptyList() else listOf(first) + othersThan(first, waiting)
                when {
                    first != null -> Scene(if (rules.dot) Stage.Dot else Stage.Hidden, behind = behind)
                    // On its side there is no lens in the middle that it could be around
                    !rules.always || rules.autoHide || rules.dot -> Scene(Stage.Hidden)
                    plainAway -> Scene(Stage.Hidden, bare = true)
                    else -> Scene(Stage.Plain)
                }
            }
        }
        _scene.value = if (covered || aside || sentAway || unlock != null) seen else seen.copy(song = song())
    }

    private fun song(): IslandNotification? =
        cards.filter { it.mode == IslandMode.Music && it.group != opened }.let { songs -> songs.firstOrNull { it.mediaIsPlaying } ?: songs.firstOrNull() }

    private fun beside(now: IslandNotification, way: Int): IslandNotification? {
        val groups = groups()
        val at = groups.indexOfFirst { it.first().group == now.group }
        return when {
            rules.bubbles > 1 -> groups.getOrNull(at + way)
            // A single one shows whoever is next, on whichever side that is
            rules.bubbles == 1 && way > 0 -> groups.getOrNull(at + 1) ?: groups.getOrNull(at - 1)
            else -> null
        }?.first()
    }

    private fun restartTimers() {
        hideJob?.cancel()
        closeJob?.cancel()
        if (held || typing || covered || aside || unlock != null || offered != null) return
        val card = current() ?: return
        if (open) {
            val wait = when {
                card.mustStay() -> return
                brief -> BRIEF_MS
                card.mode == IslandMode.Shelf && !openedByUser -> TAKEN_MS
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
                remember()
                shown().filterNot { it.staysOut() }.forEach { away += it.key }
                focus = null
                turn = 0
                publish()
            }
        }
    }

    companion object {
        private const val LAST = 100

        /** A card that opened by itself closes again after this. */
        const val OPEN_MS = 5_000L
        const val BRIEF_MS = 3_500L

        /** Long enough to see that it is there now. */
        const val TAKEN_MS = 2_600L

        /** A message that follows the one before from the same app within this time is one more of a row. */
        const val AGAIN_MS = 60_000L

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
