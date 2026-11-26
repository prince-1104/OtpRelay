package com.prince.otprelay.sending

import android.content.Context
import com.prince.otprelay.review.CandidateSessions
import com.prince.otprelay.settings.RelaySettings
import com.prince.otprelay.settings.SenderIds
import com.prince.otprelay.settings.SettingsRepository
import com.prince.otprelay.settings.validateSettings
import com.prince.otprelay.sms.DetectedOtp
import com.prince.otprelay.sms.DetectionStatus
import com.prince.otprelay.sms.DetectionStatusStore
import com.prince.otprelay.sms.TransactionDetailsDetector
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * One attempt per newly delivered candidate. No queue, persistence of payloads or automatic
 * retries. A candidate over a saved safety limit is held for manual review instead of sent.
 */
internal object AutoForwarder {
    private val arrivals = Mutex()

    suspend fun forward(context: Context, detection: DetectedOtp) = arrivals.withLock {
        // Serialize preparation so simultaneous broadcasts cannot replace one another
        // between offering a candidate and submitting its SMS, and so the 24-hour
        // count cannot be read by two arrivals before either one is recorded.
        val settings = SettingsRepository(context).settings.first()
        if (!autoForwardAllowed(settings, detection)) return@withLock
        val ledger = AutoSendLedger(context)
        // Same detector and inputs as the candidate itself, so the limit is checked
        // against exactly the amount that would be sent.
        val amount = TransactionDetailsDetector()
            .detect(detection.sms.sender, detection.sms.body, detection.code).amount
        // Without a daily limit the ledger is not read, so it can never delay or block a send.
        val sentInLast24h = if (settings.maxAutoSendsPer24h == null) 0 else try {
            ledger.sentInLast24h()
        } catch (_: IOException) {
            null // Unknown count: the policy holds the OTP rather than risk exceeding the limit.
        }
        val held = when (autoSendDecision(settings, amount, sentInLast24h)) {
            AutoSendDecision.SEND -> null
            AutoSendDecision.HOLD_OVER_AMOUNT -> DetectionStatus.HELD_OVER_AMOUNT
            AutoSendDecision.HOLD_UNKNOWN_AMOUNT -> DetectionStatus.HELD_UNKNOWN_AMOUNT
            AutoSendDecision.HOLD_DAILY_LIMIT -> DetectionStatus.HELD_DAILY_LIMIT
        }
        if (held != null) {
            // Nothing is sent. The review notification and dialog require a deliberate tap.
            // A duplicate broadcast returns null here and changes nothing.
            if (CandidateSessions.offer(context, detection) != null) DetectionStatusStore.report(held)
            return@withLock
        }
        val token = CandidateSessions.offerAutomatic(detection) ?: return@withLock
        try {
            val candidate = CandidateSessions.find(token) ?: return@withLock
            val attempt = SendSessions.controller.begin(token, automatic = true)
            if (attempt == null) {
                DetectionStatusStore.report(DetectionStatus.AUTO_FORWARD_BLOCKED)
                return@withLock
            }
            val submitted = ConfirmedSmsSender.submit(context, candidate, attempt, candidate.bank.orEmpty(), candidate.amount.orEmpty())
            val state = SendSessions.controller.state(token)
            DetectionStatusStore.report(if (state.phase == SendPhase.FAILED)
                DetectionStatus.AUTO_FORWARD_BLOCKED else DetectionStatus.AUTO_FORWARD_STARTED)
            if (submitted) {
                // Count only texts handed to Android, while still holding the lock so the
                // next arrival sees it. The receiver's time budget must not cancel this
                // write after the SMS has already left.
                withContext(NonCancellable) {
                    try { ledger.record() } catch (_: IOException) { /* The SMS is already submitted. */ }
                }
            }
        } finally {
            // Submission already handed the text to Android. Do not leave a review or retry candidate.
            CandidateSessions.discard(context, token)
        }
    }
}

internal fun autoForwardAllowed(settings: RelaySettings, detection: DetectedOtp): Boolean =
    settings.detectionEnabled && settings.recipient == detection.recipient &&
        validateSettings(settings.recipient, settings.approvedSenders, true).isValid &&
        settings.approvedSenders.any { SenderIds.normalize(it) == detection.sms.sender }
