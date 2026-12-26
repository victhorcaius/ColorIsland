/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.service

import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.session.MediaSession
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import com.victhorcaius.colorisland.data.ColorIslandCommand
import com.victhorcaius.colorisland.data.ColorIslandSettings
import com.victhorcaius.colorisland.data.ColorIslandSettingsRepository
import com.victhorcaius.colorisland.data.INotificationRepository
import com.victhorcaius.colorisland.model.CallActionRole
import com.victhorcaius.colorisland.model.DndChoice
import com.victhorcaius.colorisland.model.IslandEvent
import com.victhorcaius.colorisland.model.IslandMode
import com.victhorcaius.colorisland.model.IslandNotification
import com.victhorcaius.colorisland.model.IslandNotificationAction
import com.victhorcaius.colorisland.model.NotificationMedia
import com.victhorcaius.colorisland.model.RepliedCards
import com.victhorcaius.colorisland.model.TransferKind
import com.victhorcaius.colorisland.model.TransferState
import com.victhorcaius.colorisland.model.VoipCallDetector
import com.victhorcaius.colorisland.service.NotificationCardReader.cardText
import com.victhorcaius.colorisland.service.NotificationCardReader.cardTitle
import com.victhorcaius.colorisland.service.NotificationCardReader.miuiClockValues
import com.victhorcaius.colorisland.service.NotificationCardReader.miuiFocusActions
import com.victhorcaius.colorisland.service.NotificationCardReader.readCustomViews
import com.victhorcaius.colorisland.service.NotificationCardReader.resolveActions
import com.victhorcaius.colorisland.service.NotificationCardReader.standardActionsOf
import com.victhorcaius.colorisland.util.AppLogRecorder
import com.victhorcaius.colorisland.util.CallCardRules
import com.victhorcaius.colorisland.util.CallStyleExtras
import com.victhorcaius.colorisland.util.RemoteArtwork
import com.victhorcaius.colorisland.util.ClockPackageRules
import com.victhorcaius.colorisland.util.DemoEvents
import com.victhorcaius.colorisland.util.DemoNotification
import com.victhorcaius.colorisland.util.EnvironmentDiagnostics
import com.victhorcaius.colorisland.util.ModuleLink
import com.victhorcaius.colorisland.util.NotificationFilter
import com.victhorcaius.colorisland.util.NotificationMediaReader
import com.victhorcaius.colorisland.util.NotificationTrace
import com.victhorcaius.colorisland.util.NotificationViewInspector
import com.victhorcaius.colorisland.util.OemDeviceRules
import com.victhorcaius.colorisland.util.RecordingClock
import com.victhorcaius.colorisland.util.StalePostGuard
import com.victhorcaius.colorisland.util.TimerStopwatchParser
import com.victhorcaius.colorisland.util.TransferClassifier
import com.victhorcaius.colorisland.util.TransferDetector
import com.victhorcaius.colorisland.util.TransferExpiry
import com.victhorcaius.colorisland.util.TransferInput
import com.victhorcaius.colorisland.util.TransferVerdict
import com.victhorcaius.colorisland.util.expandedText
import com.victhorcaius.colorisland.util.isCallEnded
import com.victhorcaius.colorisland.util.isOverlayAccessibilityServiceEnabled
import com.victhorcaius.colorisland.util.isScreenRecordingComplete
import com.victhorcaius.colorisland.util.readerTextWithoutPictures
import com.victhorcaius.colorisland.util.runCatchingLogged
import com.victhorcaius.colorisland.util.runSuspendCatchingLogged
import com.victhorcaius.colorisland.util.toIslandMode
import com.victhorcaius.colorisland.util.transferKind
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@AndroidEntryPoint
class ColorIslandNotificationListenerService : NotificationListenerService() {
    @Volatile private var currentSettings = ColorIslandSettings.Default
    private val admission by lazy { NotificationAdmission(this) { currentSettings } }
    private val shadeHost = object : ShadeSyncHost {
        override fun readActive(): Array<StatusBarNotification>? = inTheShade()
        override var settings: ColorIslandSettings
            get() = currentSettings
            set(value) { currentSettings = value }
        override fun overlayReady() = ensureOverlayServiceRunning()
        override fun accessibilityEnabled() = isOverlayAccessibilityServiceEnabled()
        // qualified: the plain name would resolve to this member and call itself
        override fun alreadyShown(sbn: StatusBarNotification) =
            this@ColorIslandNotificationListenerService.alreadyShown(sbn)
        override fun dropCard(key: String) = dropStaleCard(key)
        override fun post(sbn: StatusBarNotification, settings: ColorIslandSettings) {
            handleNotificationPosted(sbn, settings, isInitialSync = true)
        }
    }
    private val shadeSync by lazy {
        NotificationShadeSync(this, repository, notificationRepository, admission, shadeHost)
    }
    private val coroutineExceptionHandler = CoroutineExceptionHandler { _, error ->
        AppLogRecorder.e(TAG, "unhandled listener coroutine failure", error)
    }
    private val serviceScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default + coroutineExceptionHandler)
    private val mainScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + coroutineExceptionHandler)
    @Inject lateinit var repository: ColorIslandSettingsRepository
    @Inject lateinit var notificationRepository: INotificationRepository
    private val autoExpandSlot = AutoExpandSlot(
        SystemClock::elapsedRealtime, AUTO_EXPAND_DEBOUNCE_MS, AUTO_EXPAND_BURST_MS
    )

    private val viewButtonReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            runCatchingLogged(TAG, "View button click dispatch failed") {
                NotificationViewInspector.click(intent.data)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        begin()
    }

    /** Apart from [onCreate] so that a test can do without the injection. */
    internal fun begin() {
        AppLogRecorder.restore(applicationContext)
        runCatchingLogged(TAG, "Failed to register view button receiver") {
            ContextCompat.registerReceiver(
                this,
                viewButtonReceiver,
                IntentFilter(NotificationViewInspector.ACTION_CLICK).apply {
                    addDataScheme(NotificationViewInspector.SCHEME)
                },
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        serviceScope.launch {
            runSuspendCatchingLogged(TAG, "Settings collector failed") {
                var wasEnabled: Boolean? = null
                repository.settings.collect { settings ->
                    currentSettings = settings
                    if (settings.enabled && wasEnabled == false && inTheShade() != null) {
                        serviceScope.launch {
                            runSuspendCatchingLogged(TAG, "Shade sync after enabling failed") {
                                shadeSync.initialSync(trigger = "island enabled", onlyMissing = true)
                            }
                        }
                    }
                    wasEnabled = settings.enabled
                    AppLogRecorder.applySetting(applicationContext, settings.recordLogs)
                    tracer.logRelevantSettings(settings)
                    if (settings.disabledNotificationPackages.isNotEmpty()) {
                        val currentIslandNotifications = notificationRepository.notifications.value
                        currentIslandNotifications
                            .filter { it.packageName in settings.disabledNotificationPackages }
                            .forEach { notificationRepository.removeNotification(it.key) }
                    }
                }
            }
        }
        serviceScope.launch {
            runSuspendCatchingLogged(TAG, "Command collector failed") {
                notificationRepository.commands.collect { command ->
                    runCatchingLogged(TAG, "Notification command failed") { handleCommand(command) }
                }
            }
        }
        val waiting = synchronized(early) {
            alive = this
            early.values.toList().also { early.clear() }
        }
        waiting.forEach { hand -> runCatchingLogged(TAG, "Early notification not taken") { hand(this) } }
    }

    private fun handleCommand(command: ColorIslandCommand) {
        when (command) {
            is ColorIslandCommand.CancelNotification -> {
                forceCancelNotification(command.key)
            }
            is ColorIslandCommand.TimerStopped -> {
                clocks.forgetTimer(command.packageName)
            }
            is ColorIslandCommand.ReplySent -> {
                replyGraceUntil[command.key] = SystemClock.elapsedRealtime() + REPLY_GRACE_MS
            }
            is ColorIslandCommand.SyncShade -> {
                if (inTheShade() != null) {
                    serviceScope.launch {
                        runSuspendCatchingLogged(TAG, "Shade sync failed") {
                            shadeSync.initialSync(trigger = "overlay started", onlyMissing = true)
                        }
                    }
                }
            }
            else -> Unit
        }
    }

    private val callPostGuard = StalePostGuard()

    private val callEnded = CallEndedCards(
        scope = serviceScope,
        repository = { notificationRepository }
    )

    private val voip = VoipCardCoordinator(
        context = this,
        scope = serviceScope,
        host = object : VoipCardHost {
            override val repository: INotificationRepository get() = notificationRepository
            override val ownPackageName: String get() = packageName
            override val settings: ColorIslandSettings get() = currentSettings
            override val isConnected: Boolean get() = isSystemConnected

            override fun activeNotifications(): List<StatusBarNotification>? =
                inTheShade()?.toList()

            override fun endCard(key: String) {
                callEnded.remove(key)
            }

            override fun handlePost(sbn: StatusBarNotification, settings: ColorIslandSettings) {
                handleNotificationPosted(sbn, settings)
            }
        }
    )

    private val clocks = NotificationClockReader()
    private val tracer = NotificationTracer()
    private var recordingWatchdog: Job? = null
    private var transferExpiryJob: Job? = null
    private val replyGraceUntil = ConcurrentHashMap<String, Long>()

    private fun startTransferExpirySweep() {
        if (transferExpiryJob?.isActive == true) return
        transferExpiryJob = serviceScope.launch {
            while (true) {
                notificationRepository.notifications.first { all -> all.any { it.mode == IslandMode.DownloadUpload } }
                delay(30_000L)
                val keys = TransferExpiry.keysToExpire(
                    notificationRepository.notifications.value, System.currentTimeMillis(), TRANSFER_EXPIRY_MINUTES
                )
                keys.forEach { key ->
                    latePictures.cancel(key)
                    notificationRepository.removeNotification(key)
                }
            }
        }
    }

    private fun startRecordingWatchdog() {
        if (recordingWatchdog?.isActive == true) return
        // Sample cards from the Demo tab have no notification behind them on purpose
        fun recordings(all: List<IslandNotification>) = all.filter {
            (it.mode == IslandMode.ScreenRecording || it.mode == IslandMode.AudioRecording) && !DemoEvents.isDemoKey(it.key)
        }
        recordingWatchdog = serviceScope.launch {
            while (true) {
                // Nothing to watch and nobody to wake as long as nothing is recorded
                if (recordings(notificationRepository.notifications.value).isEmpty()) {
                    clocks.clearRecordings()
                    notificationRepository.notifications.first { recordings(it).isNotEmpty() }
                }
                delay(500L)
                val cards = recordings(notificationRepository.notifications.value)
                if (cards.isEmpty()) continue
                val active = runCatchingLogged(TAG, "Recording watchdog could not read notifications") {
                    inTheShade()?.toList()
                } ?: continue
                val activeByKey = active.associateBy { it.key }
                cards.forEach { card ->
                    val backing = activeByKey[card.key]
                    if (backing == null || backing.notification.isScreenRecordingComplete()) {
                        pendingRemovals.remove(card.key)?.cancel()
                        clocks.forgetRecording(card.key)
                        notificationRepository.removeNotification(card.key)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        AppLogRecorder.w("ListenerLifecycle", "listener destroyed (pid=${Process.myPid()})")
        if (alive === this) alive = null
        try {
            unregisterReceiver(viewButtonReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was already unregistered
        }
        NotificationViewInspector.forgetAll()
        recordingWatchdog?.cancel()
        transferExpiryJob?.cancel()
        recordingWatchdog = null
        clocks.clear()
        voip.stop()
        isSystemConnected = false
        ListenerCare.bound(this, false)
        autoExpandSlot.reset()
        callPostGuard.clear()
        pendingRemovals.values.forEach { it.cancel() }
        pendingRemovals.clear()
        icons.clear()
        serviceScope.cancel()
        mainScope.cancel()
        super.onDestroy()
    }

    private val pendingRemovals = ConcurrentHashMap<String, Job>()

    private val finishedCards = FinishedCardRemover(
        scope = serviceScope,
        repository = { notificationRepository },
        pendingRemovals = pendingRemovals
    )

    private val shownPostTimes = ConcurrentHashMap<String, Long>()

    private fun noteShown(sbn: StatusBarNotification) {
        if (shownPostTimes.size > SHOWN_POSTS_MAX) shownPostTimes.clear()
        shownPostTimes[sbn.key] = sbn.postTime
    }

    private fun alreadyShown(sbn: StatusBarNotification): Boolean = shownPostTimes[sbn.key] == sbn.postTime

    private val appLabels by lazy { AppLabelCache(packageManager) }
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        onNotificationPosted(sbn, null)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap?) = posted(sbn, rankingMap, null)

    /** [passedOn]: what system UI knows about the notification when it, not the system, delivers it. */
    private fun posted(sbn: StatusBarNotification, rankingMap: RankingMap?, passedOn: CapturedNotificationRanking?) {
        runCatchingLogged(TAG, "onNotificationPosted callback failed") {
        if (sbn.packageName == packageName && !DemoNotification.isDemo(sbn)) return@runCatchingLogged

        val notification = sbn.notification
        callPostGuard.notePosted(sbn.key, sbn.postTime)
        tracer.tracePost(
            this, currentSettings, sbn, rankingMap,
            suppressionReason = { suppressionReasonFor(sbn, rankingMap) },
            eventFor = ::listenerEventFor
        )

        val isGroupSummary = NotificationModeRules.isGroupSummary(
            notification.flags, NotificationFilter.isCallNotification(notification)
        )
        if (isGroupSummary) {
            tracer.traceStage(sbn, "DROPPED", "stage=group-summary")
            pendingRemovals.remove(sbn.key)?.cancel()
            return@runCatchingLogged
        }

        // Capture channel sound and ranking synchronously before synchronous cancel removes it from currentRanking
        val capturedRanking = passedOn ?: runCatchingLogged(TAG, "Failed to capture notification ranking") {
            CapturedNotificationRanking.of(sbn.key, rankingMap, currentRanking)
        }

        pendingRemovals.remove(sbn.key)?.cancel()

        endSupersededRecordingCard(sbn)

        serviceScope.launch {
            runSuspendCatchingLogged(TAG, "NotificationPosted async failed") {
                val asyncReason = suppressionReasonFor(sbn, rankingMap)
                if (asyncReason != null) {
                    tracer.traceStage(sbn, "DROPPED", "stage=async-filter reason=$asyncReason")
                    return@runSuspendCatchingLogged
                }

                val settings = repository.settings.first()
                currentSettings = settings
                if (!settings.enabled) {
                    tracer.traceStage(sbn, "DROPPED", "stage=async-settings reason=island-disabled")
                    return@runSuspendCatchingLogged
                }

                handleNotificationPosted(sbn, settings, capturedRanking = capturedRanking)
            }
        }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap?, reason: Int) {
        runCatchingLogged(TAG, "onNotificationRemoved callback failed") {
        tracer.traceStage(sbn, "SYSTEM-REMOVED", "reason=$reason(${NotificationModeRules.removalReasonName(reason)}) onIsland=${notificationRepository.notifications.value.any { it.key == sbn.key }}")

        scheduleRemoval(sbn, reason, "NotificationRemoved handling failed") {
            tracer.traceStage(sbn, "ISLAND-REMOVED", "reason=$reason(${NotificationModeRules.removalReasonName(reason)})")
            NotificationTrace.forget(sbn.key)
            latePictures.cancel(sbn.key)
        }
        }
    }

    /**
     * Takes the card for a removed notification off the island after the mode's delay, unless the removal was
     * the app's own reply or shade cancel. [forgetExtras] runs first, only for a removal that goes through.
     * A removal without a [reason] cannot be told from our own shade cancel.
     */
    private fun scheduleRemoval(
        sbn: StatusBarNotification,
        reason: Int?,
        failureLabel: String,
        forgetExtras: () -> Unit = {}
    ) {
        pendingRemovals.remove(sbn.key)?.cancel()
        val endedAtMs = System.currentTimeMillis()
        if (reason != null && reason != REASON_LISTENER_CANCEL) callPostGuard.noteRemoved(sbn.key, sbn.postTime)

        val job = serviceScope.launch {
            runSuspendCatchingLogged(TAG, failureLabel) {
                delay(removalDelayMs(sbn.key))
                if (sbn.packageName == packageName && !DemoNotification.isDemo(sbn)) return@runSuspendCatchingLogged

                val now = SystemClock.elapsedRealtime()
                if (now < (replyGraceUntil[sbn.key] ?: 0L)) {
                    return@runSuspendCatchingLogged
                }
                replyGraceUntil.remove(sbn.key)
                forgetExtras()
                clocks.forgetRecording(sbn.key)
                NotificationViewInspector.forget(sbn.key)
                callEnded.remove(sbn.key, endedAtMs)
            }
            pendingRemovals.remove(sbn.key)
        }
        pendingRemovals[sbn.key] = job
    }

    private fun endSupersededRecordingCard(sbn: StatusBarNotification) {
        val held = notificationRepository.notifications.value
            .firstOrNull { it.key == sbn.key && it.mode == IslandMode.ScreenRecording } ?: return
        val modeNow = sbn.notification.toIslandMode(sbn)
        if (modeNow == IslandMode.ScreenRecording) return
        tracer.traceStage(sbn, "ISLAND-REMOVED", "reason=recording-ended-by-repost heldMode=${held.mode} newMode=$modeNow")
        pendingRemovals.remove(sbn.key)?.cancel()
        clocks.forgetRecording(sbn.key)
        notificationRepository.removeNotification(sbn.key)
    }

    // Keep the no-arg override as a fallback (some OEMs may only call this one).
    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        runCatchingLogged(TAG, "onNotificationRemoved fallback callback failed") {
        scheduleRemoval(sbn, reason = null, "NotificationRemoved (no reason) handling failed")
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isSystemConnected = true
        ListenerCare.bound(this, true)
        AppLogRecorder.i(
            "ListenerLifecycle",
            "onListenerConnected pid=${Process.myPid()} " +
                EnvironmentDiagnostics.snapshot(this)
        )
        passedOnNow.clear()
        startLookouts()
        try {
            serviceScope.launch {
                runSuspendCatchingLogged(TAG, "ListenerConnected failed") {
                    shadeSync.initialSync(trigger = "listener connected", onlyMissing = false)
                }
            }
        } catch (e: Exception) {
            AppLogRecorder.e(TAG, "onListenerConnected callback failed", e)
        }
    }

    override fun onListenerDisconnected() {
        isSystemConnected = false
        ListenerCare.bound(this, false)
        AppLogRecorder.w(
            "ListenerLifecycle",
            "onListenerDisconnected: the system unbound the listener, requesting a rebind. While it is disconnected no notification or call reaches the island. " +
                EnvironmentDiagnostics.snapshot(this)
        )
        super.onListenerDisconnected()
        try {
            requestRebind(
                ComponentName(
                    this,
                    ColorIslandNotificationListenerService::class.java
                )
            )
        } catch (e: Exception) {
            AppLogRecorder.e(TAG, "Notification-listener self-rebind failed", e)
        }
    }

    private fun startLookouts() {
        voip.start()
        startRecordingWatchdog()
        startTransferExpirySweep()
    }

    /** A card whose notification is gone from the shade: stops what was still waiting on its key. */
    private fun dropStaleCard(key: String) {
        pendingRemovals.remove(key)?.cancel()
        latePictures.cancel(key)
        clocks.forgetRecording(key)
    }

    private fun ensureOverlayServiceRunning(): Boolean {
        return isOverlayAccessibilityServiceEnabled() || Settings.canDrawOverlays(this)
    }

    internal fun handleNotificationPosted(
        sbn: StatusBarNotification,
        settings: ColorIslandSettings,
        isInitialSync: Boolean = false,
        capturedRanking: CapturedNotificationRanking? = null
    ) {
        if (sbn.packageName == packageName && !DemoNotification.isDemo(sbn)) return
        val notification = sbn.notification
        val handleReason = suppressionReasonFor(sbn)
        if (handleReason != null) {
            tracer.traceStage(sbn, "DROPPED", "stage=handle-filter reason=$handleReason initialSync=$isInitialSync")
            return
        }

        val extras = notification.extras
        val mode = notification.toIslandMode(sbn)

        val shouldIslandOnly = shouldBeIslandOnly(notification, mode)

        val mediaInfo = if (mode == IslandMode.Music) media.findInfo(notification, sbn.packageName) else null
        val appName = postingAppName(sbn)

        val isNewNotif = notificationRepository.notifications.value.none { it.key == sbn.key }

        val existingNotif = notificationRepository.notifications.value.find { it.key == sbn.key
            || (it.mode == IslandMode.IncomingCall && it.packageName == sbn.packageName) }
        val isMiuiRom = OemDeviceRules.isMiuiOrHyperOs(null)
        val baseActions = (standardActionsOf(icons, sbn, notification,
            mode) + if (isMiuiRom) miuiFocusActions(extras) else emptyList())
            .distinctBy { it.title.trim().lowercase() to it.pendingIntent }

        // Some clocks and recorders keep time and buttons in a custom view
        val isShadeFixCard = (mode == IslandMode.Timer || mode == IslandMode.Stopwatch) &&
            ClockPackageRules.usesShadeFixes(sbn.packageName)
        val viewInfo = readCustomViews(this, sbn, notification, mode, isShadeFixCard)
        val actions = resolveActions(sbn, mode, baseActions, viewInfo, isShadeFixCard)
        val isNowRinging = actions.any { VoipCallDetector.classifyCallAction(it.title) == CallActionRole.Answer } ||
            (mode == IslandMode.IncomingCall && CallStyleExtras.looksRinging(notification))
        // While the outgoing call is dialing, i.e. before the other side picks up, there is no timer
        val connectingText = if (mode == IslandMode.IncomingCall && !isNowRinging) {
            CallStyleExtras.connectingStatus(notification)
        } else {
            null
        }
        val isNowConnecting = connectingText != null

        val recordingState = clocks.recordingStateFor(sbn, notification, extras, mode, viewInfo, actions,
            isShadeFixCard)

        val timer = readTimerPost(sbn, notification, mode, actions, viewInfo, existingNotif, isShadeFixCard)
        val miuiClock = if (isMiuiRom) miuiClockValues(notification, mode, existingNotif) else MiuiClockValues()

        val computedTimeMillis = clocks.cardTimeMillis(
            sbn, notification, extras, mode, existingNotif, recordingState, isNowRinging, isNowConnecting,
            timer.frozenMs, timer.viewRunningMs, timer.viewShownMs, timer.paused, isShadeFixCard, isMiuiRom
        )

        val notifTitle = cardTitle(mediaInfo, extras, notification, mode)
        val notifText = cardText(mediaInfo, extras, notification, mode)

        val transferVerdict = if (mode == IslandMode.DownloadUpload) {
            TransferDetector.evaluate(
                TransferInput.fromNotification(notification, sbn.packageName, false)
            )
        } else {
            null
        }

        tracer.traceStage(
            sbn, "ISLAND-POST",
            "mode=$mode islandOnly=$shouldIslandOnly new=$isNewNotif" +
                " ringing=$isNowRinging initialSync=$isInitialSync" +
                " autoExpandSetting=${settings.autoExpandOnNotification}"
        )
        val pictures = readPictures(sbn, notification, mode, notifText)
        if (isStalePost(sbn, mode)) return
        if (mode == IslandMode.IncomingCall) {
            replaceSupersededCallCards(sbn, actions, isNowRinging, isNowConnecting, connectingText)
        }
        // the system delivering the very same post again
        val repostOfShownPost = !isInitialSync && alreadyShown(sbn)
        if (repostOfShownPost) {
            tracer.traceStage(sbn, "NO-AUTO-EXPAND", "stage=repost-of-shown-post mode=$mode postTime=${sbn.postTime} (already shown once, no second auto-expand)")
        }
        noteShown(sbn)
        // the timer ran out (a timer whose shade view still counts down has not). Just finished = the card
        // shown for this key was still running, so the post is a re-announcement and not a repost
        val timerFinished = mode == IslandMode.Timer && PostedNotificationRules.isTimerDone(
            TimerStopwatchParser.isTimerFinished(notification), timer.viewRunningMs
        )
        val timerJustFinished = timerFinished &&
            existingNotif?.takeIf { it.key == sbn.key }?.timerFinished != true
        val content = PostedContent(
            sbn, notification, mode, appName, notifTitle, notifText, computedTimeMillis, actions, pictures
        )
        val buildParams = buildIslandNotification(
            content = content,
            mediaInfo = mediaInfo,
            transferVerdict = transferVerdict,
            recordingState = recordingState,
            timer = timer,
            miuiClock = miuiClock,
            connectingText = connectingText,
            isShadeFixCard = isShadeFixCard,
            timerFinished = timerFinished,
            capturedRanking = capturedRanking
        )
        val card = buildParams
        notificationRepository.postNotification(
            card,
            autoExpand = shouldAutoExpand(
                sbn, settings, mode, isMiuiRom, isInitialSync, repostOfShownPost, shouldIslandOnly,
                timerJustFinished, capturedRanking
            )
        )
        if (mediaInfo != null && mediaInfo.artwork == null) mediaInfo.artworkUrl?.let { address ->
            val key = sbn.key
            val shown = card.title
            RemoteArtwork.load(address) { bitmap ->
                notificationRepository.updateNotification(key) { if (it.title == shown) it.copy(largeIcon = bitmap) else it }
            }
        }

        afterPost(
            content, isInitialSync, timer.viewRunningMs
        )
    }

    private class PostedContent(
        val sbn: StatusBarNotification,
        val notification: Notification,
        val mode: IslandMode,
        val appName: String,
        val title: String,
        val text: String,
        val timeMillis: Long,
        val actions: List<IslandNotificationAction>,
        val pictures: List<NotificationMedia>
    )

    private class TimerPost(
        val paused: Boolean,
        val viewRunningMs: Long?,
        val viewShownMs: Long?,
        val frozenMs: Long?
    )

    private fun postingAppName(sbn: StatusBarNotification): String {
        // Try the app info attached to the notification before showing the package name.
        val packageAppName = runCatchingLogged(TAG, "GetApplicationInfo failed") {
            val appInfo = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } ?: PostedAppInfo.of(sbn.notification)?.let {
            runCatchingLogged(TAG, "Label from notification app info failed") {
                packageManager.getApplicationLabel(it).toString()
            }
        } ?: sbn.packageName
        // The posting app's own name unless it posts for a sub-app, as the system's notification header does
        return PostedAppInfo.subAppName(sbn.notification, packageAppName) ?: packageAppName
    }

    private fun readTimerPost(
        sbn: StatusBarNotification,
        notification: Notification,
        mode: IslandMode,
        actions: List<IslandNotificationAction>,
        viewInfo: NotificationViewInspector.Result?,
        existingNotif: IslandNotification?,
        isShadeFixCard: Boolean
    ): TimerPost {
        // a paused timer's text often shows its full length
        val paused = clocks.isTimerPausedPost(sbn, notification, mode, actions, isShadeFixCard)
        val viewRunningMs: Long? = if (mode == IslandMode.Timer && !paused) {
            viewInfo?.countdownRemainingMs
        } else {
            null
        }
        val viewShownMs: Long? = if (mode == IslandMode.Timer) {
            viewInfo?.shownTimeSeconds?.let { it * 1000L }
        } else {
            null
        }
        val frozenMs = clocks.frozenTimerMs(
            sbn, notification, mode, existingNotif, viewInfo, isShadeFixCard, paused, viewShownMs
        )
        return TimerPost(paused, viewRunningMs, viewShownMs, frozenMs)
    }

    private fun afterPost(
        content: PostedContent,
        isInitialSync: Boolean,
        timerViewRunningMs: Long?
    ) {
        val sbn = content.sbn
        val notification = content.notification
        val mode = content.mode
        val extras = notification.extras
        if (mode == IslandMode.Notification && content.pictures.isEmpty()
            && mediaReader.expectsPicture(notification, content.text)) {
            latePictures.schedule(sbn, notification, content.text)
        }

        when (mode) {
            IslandMode.Music -> {
                replacePreviousMusicCard(sbn)
            }
            IslandMode.IncomingCall -> finishIncomingCallPost(sbn, notification)
            IslandMode.DownloadUpload -> finishedCards.scheduleFinishedTransferRemoval(sbn, notification, extras,
                isInitialSync)
            IslandMode.ScreenRecording, IslandMode.AudioRecording ->
                finishedCards.scheduleFinishedRecordingRemoval(sbn, notification)
            IslandMode.Timer -> finishedCards.scheduleFinishedTimerRemoval(sbn, notification, timerViewRunningMs)
            else -> Unit
        }
    }

    private fun readPictures(
        sbn: StatusBarNotification,
        notification: Notification,
        mode: IslandMode,
        notifText: String
    ): List<NotificationMedia> {
        return if (mode == IslandMode.Notification) {
            runCatchingLogged(TAG, "Notification picture could not be read") {
                // Fast read only: the card must not wait for Shizuku's shell
                mediaReader.read(sbn.key, notification, notifText, sbn.packageName, allowFallbacks = false)
            }.orEmpty()
        } else {
            emptyList()
        }
    }

    private fun isStalePost(sbn: StatusBarNotification, mode: IslandMode): Boolean {
        if (callPostGuard.isStale(sbn.key, sbn.postTime)) {
            // a newer post for this key, its removal
            tracer.traceStage(sbn, "DROPPED", "stage=stale-post mode=$mode postTime=${sbn.postTime} (newer post, removal or dismissal already seen)")
            return true
        }
        return false
    }

    private fun replaceSupersededCallCards(
        sbn: StatusBarNotification,
        actions: List<IslandNotificationAction>,
        isNowRinging: Boolean,
        isNowConnecting: Boolean,
        connectingText: String?
    ) {
        val replaced = CallCardRules.supersededKeys(
            notificationRepository.notifications.value, sbn.key, sbn.packageName, isNowRinging
        )
        replaced.forEach { oldKey ->
            pendingRemovals.remove(oldKey)?.cancel()
            voip.forgetPromoted(oldKey)
            notificationRepository.removeNotification(oldKey)
        }
        AppLogRecorder.i(
            "CallCard",
            "pkg=${sbn.packageName} key=${sbn.key} ringing=$isNowRinging connecting=$isNowConnecting" +
                " buttons=${actions.map { it.title }} status='${connectingText.orEmpty()}'" +
                " replacedOldCards=$replaced"
        )
    }

    private fun buildIslandNotification(
        content: PostedContent,
        mediaInfo: MediaInfo?,
        transferVerdict: TransferVerdict?,
        recordingState: RecordingClock.State?,
        timer: TimerPost,
        miuiClock: MiuiClockValues,
        connectingText: String?,
        isShadeFixCard: Boolean,
        timerFinished: Boolean = false,
        capturedRanking: CapturedNotificationRanking? = null
    ): IslandNotification {
        val sbn = content.sbn
        val notification = content.notification
        val mode = content.mode
        val isStopwatch = mode == IslandMode.Stopwatch
        val barProgress = notification.extras.getInt(Notification.EXTRA_PROGRESS, 0)
        val barProgressMax = notification.extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val textPercent = if (barProgressMax <= 0) transferVerdict?.percent else null
        return IslandNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = content.appName,
            title = content.title,
            text = content.text,
            timeMillis = content.timeMillis,
            lastPostedMs = System.currentTimeMillis(),
            icon = PostedAppInfo.subAppName(notification, appLabels.labelOf(sbn.packageName))
                ?.let { icons.subApp(notification, it, sbn.packageName) }
                ?: icons.app(sbn.packageName, PostedAppInfo.of(notification)),
            smallIcon = if (mode == IslandMode.Music) icons.small(notification, sbn.packageName) else null,
            // A cover fetched from its address comes before the app's own large icon, which is often only its logo
            largeIcon = mediaInfo?.artwork ?: mediaInfo?.artworkUrl?.let(RemoteArtwork::cached) ?: icons.large(notification),
            actionIntents = content.actions,
            category = notification.category,
            progress = textPercent ?: barProgress,
            progressMax = if (textPercent != null) 100 else barProgressMax,
            mediaPositionMs = mediaInfo?.positionMs,
            mediaPositionAt = mediaInfo?.positionAt ?: 0L,
            mediaSpeed = mediaInfo?.speed ?: 1f,
            mediaDurationMs = mediaInfo?.durationMs,
            mediaIsPlaying = mediaInfo?.isPlaying == true,
            mediaToken = runCatchingLogged(TAG, "GetMediaToken failed") {
                val ex = notification.extras
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ex.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    ex.getParcelable(Notification.EXTRA_MEDIA_SESSION)
                }
            } ?: mediaInfo?.sessionToken,
            mode = mode,
            contentIntent = notification.contentIntent,
            stopwatchElapsedSeconds = miuiClock.stopwatchElapsedSeconds,
            stopwatchChronometerBase = miuiClock.stopwatchChronometerBase,
            timerRemainingSeconds = miuiClock.timerRemainingSeconds,
            timerTotalMs = if (mode == IslandMode.Timer) TimerStopwatchParser.parseTimerTotalMs(notification) else null,
            exactClock = (isShadeFixCard || timer.viewRunningMs != null || (timer.viewShownMs ?: 0L) > 0L) &&
                mode == IslandMode.Timer,
            timerFinished = timerFinished,
            transferKind = if (mode == IslandMode.DownloadUpload) {
                notification.transferKind(sbn.packageName)
            } else {
                TransferKind.DOWNLOAD
            },
            transferState = transferVerdict?.state ?: TransferState.ACTIVE,
            transferDetail = transferVerdict?.detail.orEmpty(),
            recordingFrozenMs = recordingState?.frozenMs ?: timer.frozenMs,
            recordingPaused = (recordingState?.frozenMs != null &&
                (isStopwatch || !notification.isScreenRecordingComplete())) ||
                (mode == IslandMode.Timer && (timer.paused ||
                    TimerStopwatchParser.isTimerPaused(notification))),
            isSilent = mode == IslandMode.Notification && isSilentNotification(sbn, capturedRanking = capturedRanking),
            callStatusText = connectingText.orEmpty(),
            media = content.pictures,
            readerText = if (content.pictures.isNotEmpty()) {
                runCatchingLogged(TAG, "Picture reader text could not be read") {
                    notification.readerTextWithoutPictures(content.text)
                }.orEmpty()
            } else {
                ""
            },
            bigText = if (mode == IslandMode.Notification) {
                runCatchingLogged(TAG, "Expanded text could not be read") {
                    notification.expandedText()
                }.orEmpty()
            } else {
                ""
            }
        )
    }

    private fun shouldAutoExpand(
        sbn: StatusBarNotification,
        settings: ColorIslandSettings,
        mode: IslandMode,
        isMiuiRom: Boolean,
        isInitialSync: Boolean,
        repostOfShownPost: Boolean,
        shouldIslandOnly: Boolean,
        timerJustFinished: Boolean = false,
        capturedRanking: CapturedNotificationRanking? = null
    ): Boolean = AutoExpandDecision.shouldAutoExpand(
        isMiuiRom = isMiuiRom,
        isInitialSync = isInitialSync,
        mode = mode,
        repostOfShownPost = repostOfShownPost,
        timerJustFinished = timerJustFinished,
        shouldIslandOnly = shouldIslandOnly,
        autoExpandOnNotification = settings.autoExpandOnNotification,
        mayAutoExpand = {
            !(mode == IslandMode.Notification && isSilentNotification(sbn, capturedRanking = capturedRanking))
        },
        quietedByDnd = {
            val quieted = settings.dnd != DndChoice.Open && isBlockedByDoNotDisturb(sbn, capturedRanking = capturedRanking)
            if (quieted) tracer.traceStage(sbn, "NO-AUTO-EXPAND", "stage=do-not-disturb mode=$mode")
            quieted
        },
        claimSlot = { autoExpandSlot.claim(sbn.key) }
    )

    private fun replacePreviousMusicCard(sbn: StatusBarNotification) {
        notificationRepository.notifications.value
            .filter {
                PostedNotificationRules.isReplacedMusicCard(it.mode, it.packageName, it.key, sbn.packageName, sbn.key)
            }
            .forEach { notificationRepository.removeNotification(it.key) }
    }

    private fun finishIncomingCallPost(sbn: StatusBarNotification, notification: Notification) {
        voip.onVoipCallPost(sbn.key)
        if (notification.isCallEnded()) {
            pendingRemovals.remove(sbn.key)?.cancel()
            callEnded.remove(sbn.key)
        }
    }

    internal fun isBlockedByDoNotDisturb(
        sbn: StatusBarNotification,
        rankingMap: RankingMap? = null,
        filterOverride: Int? = null,
        capturedRanking: CapturedNotificationRanking? = null
    ): Boolean = admission.isBlockedByDoNotDisturb(sbn, rankingMap, filterOverride, capturedRanking)

    internal fun isSilentNotification(
        sbn: StatusBarNotification,
        rankingMap: RankingMap? = null,
        capturedRanking: CapturedNotificationRanking? = null
    ): Boolean = admission.isSilent(sbn, rankingMap, capturedRanking)

    internal fun shouldSuppressFromIsland(
        sbn: StatusBarNotification,
        rankingMap: RankingMap? = null,
        filterOverride: Int? = null
    ): Boolean = admission.shouldSuppress(sbn, rankingMap, filterOverride)

    /** Rule that keeps [sbn] off the island, or null when it may be shown. */
    internal fun suppressionReasonFor(
        sbn: StatusBarNotification,
        rankingMap: RankingMap? = null,
        filterOverride: Int? = null
    ): String? = admission.suppressionReason(sbn, rankingMap, filterOverride)

    private fun listenerEventFor(notification: Notification, mode: IslandMode, packageName: String): IslandEvent? =
        admission.listenerEventFor(notification, mode, packageName)

    internal fun shouldBeIslandOnly(notification: Notification, mode: IslandMode): Boolean =
        admission.shouldBeIslandOnly(notification, mode)

    private val latePictures by lazy {
        LatePictureReader(serviceScope, callPostGuard, { notificationRepository }, { mediaReader })
    }

    private fun forceCancelNotification(key: String) {
        // This is an explicit user action, so the island copy must disappear as well
        callPostGuard.noteRemoved(key, System.currentTimeMillis())
        latePictures.cancel(key)
        try {
            if (isSystemConnected) cancelNotification(key) else ModuleLink.cancelNotification(key)
        } catch (e: Exception) {
            AppLogRecorder.e(TAG, "forceCancel failed", e)
        }
        notificationRepository.removeNotification(key)
    }

    private fun removalDelayMs(key: String): Long {
        val card = notificationRepository.notifications.value.firstOrNull { it.key == key }
        return NotificationModeRules.removalDelayMs(card?.mode)
    }

    private val icons by lazy { NotificationIconLoader(applicationContext) }

    private val media by lazy {
        NotificationMediaLookup(applicationContext, ComponentName(this,
            ColorIslandNotificationListenerService::class.java))
    }

    private val mediaReader by lazy { NotificationMediaReader(applicationContext) }

    // ---- notifications system UI passes on while the system does not bind this listener

    private val passedOnNow = ConcurrentHashMap<String, StatusBarNotification>()

    /** Null when nobody can say: an unbound listener reads an empty shade, and that must not end any card. */
    private fun inTheShade(): Array<StatusBarNotification>? = when {
        isSystemConnected -> activeNotifications
        ListenerCare.path.value == ListenerCare.Path.Relay -> passedOnNow.values.toTypedArray()
        else -> null
    }

    private fun takePassedOn(sbn: StatusBarNotification, ranking: CapturedNotificationRanking, wasThere: Boolean) {
        if (isSystemConnected) return
        passedOnNow[sbn.key] = sbn
        startLookouts()
        if (!wasThere) return posted(sbn, null, ranking)
        serviceScope.launch {
            runSuspendCatchingLogged(TAG, "Notification from the shade not taken") {
                val settings = repository.settings.first()
                currentSettings = settings
                if (!settings.enabled || suppressionReasonFor(sbn) != null) return@runSuspendCatchingLogged
                val mode = sbn.notification.toIslandMode(sbn)
                // Messages from before are no news any more
                if (!NotificationModeRules.isPersistent(mode)) return@runSuspendCatchingLogged
                handleNotificationPosted(sbn, settings, isInitialSync = true, capturedRanking = ranking)
            }
        }
    }

    private fun takeRemoval(key: String, reason: Int) {
        val sbn = passedOnNow.remove(key) ?: return
        if (!isSystemConnected) onNotificationRemoved(sbn, null, reason)
    }

    companion object {
        private const val SHOWN_POSTS_MAX = 400

        /** A transfer that has not said anything for this long is taken for dead. */
        private const val TRANSFER_EXPIRY_MINUTES = 15

        @Volatile private var alive: ColorIslandNotificationListenerService? = null

        /** What system UI passed on before this service was there to take it. */
        private val early = LinkedHashMap<String, (ColorIslandNotificationListenerService) -> Unit>()

        internal fun passedOn(sbn: StatusBarNotification, importance: Int, mayBeHeard: Boolean, wasThere: Boolean) {
            val hand = { to: ColorIslandNotificationListenerService ->
                to.takePassedOn(sbn, CapturedNotificationRanking(importance, mayBeHeard), wasThere)
            }
            synchronized(early) {
                val service = alive
                if (service == null) {
                    if (early.size >= EARLY_MAX) early.remove(early.keys.first())
                    early[sbn.key] = hand
                    null
                } else service
            }?.let(hand)
        }

        internal fun passedOnRemoval(key: String, reason: Int) {
            synchronized(early) {
                early.remove(key)
                alive
            }?.takeRemoval(key, reason)
        }

        private const val EARLY_MAX = 80

        @Volatile
        var isSystemConnected: Boolean = false
            private set

        private const val TAG = "ColorIslandNotificationListener"
        private const val REPLY_GRACE_MS = 6000L
        private const val AUTO_EXPAND_DEBOUNCE_MS = 1500L
        private const val AUTO_EXPAND_BURST_MS = 250L
    }
}
