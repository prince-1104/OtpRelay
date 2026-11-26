package com.prince.otprelay.review

import android.content.Context
import android.os.SystemClock
import com.prince.otprelay.sms.DetectedOtp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object CandidateSessions {
    private val store = CandidateStore(SystemClock::elapsedRealtime)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var expiry: Job? = null
    private val mutableToken = MutableStateFlow<String?>(null)
    val token = mutableToken.asStateFlow()

    /** Holds a candidate for manual review and posts the generic review notification. */
    @Synchronized fun offer(context: Context, detection: DetectedOtp): String? {
        val id = store.offer(detection) ?: return null
        expiry?.cancel()
        mutableToken.value = id
        val app = context.applicationContext
        // Replaces the previous generic notification, never adds a history of codes.
        expiry = scope.launch {
            delay(CandidateStore.LIFETIME_MS)
            discard(app, id)
        }
        OtpNotifications.show(app, id)
        return id
    }

    /**
     * Stages a candidate for an immediate automatic send. It never becomes the review
     * token and posts no notification, so a held review is left untouched. The caller
     * discards it once submitted; it also expires with the normal candidate lifetime.
     */
    @Synchronized fun offerAutomatic(detection: DetectedOtp): String? = store.offer(detection, automatic = true)

    fun find(id: String): OtpCandidate? = store.find(id)

    /** Coroutine delays can pause during device sleep; reconcile against elapsed time on resume. */
    @Synchronized fun refresh(context: Context) {
        val id = mutableToken.value ?: return
        if (store.find(id) == null) discard(context, id)
    }

    @Synchronized fun discard(context: Context, id: String) {
        store.discard(id)
        if (mutableToken.value == id) {
            mutableToken.value = null
            OtpNotifications.cancel(context)
        }
    }
}
