/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package com.victhorcaius.colorisland.model

enum class TransferKind(val pointsUp: Boolean, val badge: String, val fallbackTitle: String) {
    DOWNLOAD(false, say("Đang tải xuống", "Downloading"), say("Đang tải tệp", "Downloading file")),
    UPLOAD(true, say("Đang tải lên", "Uploading"), say("Đang tải tệp lên", "Uploading file")),
    BACKUP(true, say("Đang sao lưu", "Backing up"), say("Đang sao lưu", "Backing up")),
    COPY_MOVE(false, say("Đang chép", "Copying"), say("Đang chép tệp", "Copying files")),
    DELETE(false, say("Đang xoá", "Deleting"), say("Đang xoá tệp", "Deleting files")),
    INSTALL(false, say("Đang cài", "Installing"), say("Đang cài app", "Installing app"))
}

enum class TransferState(val badge: String?) {
    ACTIVE(null),
    PAUSED(say("Tạm dừng", "Paused")),
    WAITING(say("Đang chờ", "Waiting")),
    FAILED(say("Thất bại", "Failed")),
    COMPLETE(say("Xong", "Done"))
}

object TransferTick {
    const val HOLD_MS = 1_000L

    fun isDone(n: IslandNotification): Boolean =
        n.mode == IslandMode.DownloadUpload &&
            (n.transferState == TransferState.COMPLETE || (n.progressMax > 0 && n.progress >= n.progressMax))
}

class TransferTickHold(private val holdMs: Long = TransferTick.HOLD_MS) {
    var key: String? = null
        private set
    private var untilMs = 0L

    fun begin(key: String, nowMs: Long) {
        this.key = key
        untilMs = nowMs + holdMs
    }

    fun active(nowMs: Long): Boolean = key != null && nowMs < untilMs

    fun remainingMs(nowMs: Long): Long = if (key == null) 0L else (untilMs - nowMs).coerceAtLeast(0L)

    fun clear() {
        key = null
        untilMs = 0L
    }
}
