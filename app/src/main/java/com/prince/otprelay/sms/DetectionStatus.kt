package com.prince.otprelay.sms

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DetectionStatus {
    WAITING, LIKELY_OTP_OBSERVED, AUTO_FORWARD_STARTED, AUTO_FORWARD_BLOCKED, UNAPPROVED_SENDER, NO_MATCHING_CODE, INVALID_BROADCAST, STALE_MESSAGE, PROCESSING_UNAVAILABLE,
    // A saved safety limit held the OTP for manual review; nothing was sent automatically.
    HELD_OVER_AMOUNT, HELD_UNKNOWN_AMOUNT, HELD_DAILY_LIMIT
}

/** Process-local, payload-free status. No sender, body, code, or history is retained. */
object DetectionStatusStore {
    private val mutableStatus = MutableStateFlow(DetectionStatus.WAITING)
    val status = mutableStatus.asStateFlow()
    fun report(status: DetectionStatus) { mutableStatus.value = status }
}
