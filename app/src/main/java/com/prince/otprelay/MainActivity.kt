package com.prince.otprelay

import android.app.KeyguardManager
import android.os.Bundle
import androidx.compose.material3.Text
import com.prince.otprelay.sending.AutoSendLedger
import com.prince.otprelay.sending.SendPermissionSection
import com.prince.otprelay.sending.SendSessions
import com.prince.otprelay.sending.SendPhase
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import android.content.Intent
import com.prince.otprelay.history.HistoryActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.prince.otprelay.review.CandidateSessions
import com.prince.otprelay.review.ForegroundUnlockObserver
import com.prince.otprelay.review.NotificationPermissionSection
import com.prince.otprelay.review.OtpNotifications
import com.prince.otprelay.review.ReviewPresentationGate
import com.prince.otprelay.settings.SettingsRepository
import com.prince.otprelay.settings.SettingsViewModel
import com.prince.otprelay.settings.SettingsScreen
import com.prince.otprelay.sms.DetectionStatusStore
import com.prince.otprelay.sms.SmsPermissionSection
import com.prince.otprelay.ui.theme.OtpRelayTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val presentation = ReviewPresentationGate()

    override fun onResume() {
        super.onResume()
        CandidateSessions.refresh(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only an OTP held by a saved safety limit becomes a review candidate. Automatic
        // sends never set the review token, so they never open this dialog.
        lifecycle.addObserver(ForegroundUnlockObserver(this, ::presentPendingReview))
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                CandidateSessions.token.collect { presentPendingReview() }
            }
        }
        setContent {
            OtpRelayTheme {
                val model: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory(SettingsRepository(applicationContext)))
                val state by model.uiState.collectAsStateWithLifecycle()
                val detectionStatus by DetectionStatusStore.status.collectAsStateWithLifecycle()
                val sends by SendSessions.controller.states.collectAsStateWithLifecycle()
                val candidateToken by CandidateSessions.token.collectAsStateWithLifecycle()
                val ledger = remember { AutoSendLedger(applicationContext) }
                // Collection restarts whenever the screen returns, so the count is re-read then.
                val autoSent by ledger.recentCount.collectAsStateWithLifecycle(initialValue = null)
                SettingsScreen(state, model::recipientChanged, model::senderDraftChanged,
                    model::addSender, model::removeSender, model::detectionChanged, model::save, model::load,
                    onHistory = { startActivity(Intent(this@MainActivity, HistoryActivity::class.java)) },
                    onMaxAmount = model::maxAmountChanged, onMaxSends = model::maxSendsChanged,
                    onHoldUnknownAmount = model::holdUnknownAmountChanged, autoSentInLast24h = autoSent) {
                    SmsPermissionSection(this@MainActivity, detectionStatus)
                    SendPermissionSection(this@MainActivity) { }
                    NotificationPermissionSection(this@MainActivity, candidateToken)
                    sends.values.lastOrNull()?.let { result ->
                        Text("Last forwarding attempt: " + when (result.phase) {
                            SendPhase.READY -> "Ready"
                            SendPhase.PREPARING -> "Preparing"
                            SendPhase.SENDING -> "Sending..."
                            SendPhase.SENT -> "Sent. Recipient delivery is not confirmed."
                            SendPhase.FAILED -> result.failure?.explanation.orEmpty()
                            SendPhase.UNKNOWN -> "Result unknown. No automatic retry."
                        })
                    }
                }
            }
        }
    }

    /** Opens the review dialog for a held OTP, only while this screen is visible and unlocked. */
    private fun presentPendingReview() {
        CandidateSessions.refresh(applicationContext)
        val token = CandidateSessions.token.value
        if (presentation.take(token, lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),
                !getSystemService(KeyguardManager::class.java).isDeviceLocked,
                token != null && CandidateSessions.find(token) != null)) {
            startActivity(OtpNotifications.reviewIntent(this, requireNotNull(token)))
        }
    }
}
