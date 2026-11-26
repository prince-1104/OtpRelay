package com.prince.otprelay.sending

import com.prince.otprelay.review.CandidateStore
import com.prince.otprelay.settings.RelaySettings
import com.prince.otprelay.sms.IncomingSmsProcessor
import com.prince.otprelay.sms.SmsPart
import org.junit.Assert.*
import org.junit.Test

class AutoForwardingTest {
    private val settings = RelaySettings("+442079460018", setOf("VM-TESTBK"), true)
    private fun detection(code: String = "482619", timestamp: Long = 1) =
        IncomingSmsProcessor().candidate(listOf(SmsPart("VM-TESTBK", "OTP: $code", timestamp)), settings, true)!!

    @Test fun savedEnabledSettingsAuthorizeOnlyTheSameRecipientAndApprovedSender() {
        val candidate = detection()
        assertTrue(autoForwardAllowed(settings, candidate))
        assertFalse(autoForwardAllowed(settings.copy(detectionEnabled = false), candidate))
        assertFalse(autoForwardAllowed(settings.copy(recipient = "+442079460019"), candidate))
        assertFalse(autoForwardAllowed(settings.copy(approvedSenders = setOf("VM-OTHER")), candidate))
        assertFalse(autoForwardAllowed(RelaySettings(), candidate))
    }

    @Test fun secondOtpCanSubmitWhileFirstResultIsPendingAndReplayCannotSubmitAgain() {
        val store = CandidateStore { 1000 }
        val controller = SendController()
        val first = store.offer(detection())!!
        val firstAttempt = controller.begin(first, automatic = true)!!
        assertTrue(controller.submitted(first, firstAttempt))
        store.discard(first)
        assertNull(store.offer(detection()))
        val second = store.offer(detection("391742", 2))!!
        val secondAttempt = controller.begin(second, automatic = true)!!
        assertTrue(controller.submitted(second, secondAttempt))
        assertNull(controller.begin(second, automatic = true))
        assertTrue(controller.result(first, firstAttempt, null))
        store.discard(first)
        assertNotNull(store.find(second))
        assertEquals(SendPhase.SENDING, controller.state(second).phase)
        assertTrue(controller.result(second, secondAttempt, null))
    }

    @Test fun capacityDoesNotEvictPendingResults() {
        val controller = SendController()
        val attempts = (0 until 64).map { index ->
            val token = "candidate-$index"
            val attempt = controller.begin(token, automatic = true)!!
            assertTrue(controller.submitted(token, attempt))
            attempt
        }
        assertNull(controller.begin("overflow", automatic = true))
        assertTrue(controller.result("candidate-0", attempts[0], null))
        assertNotNull(controller.begin("next", automatic = true))
        assertEquals(SendPhase.SENDING, controller.state("candidate-1").phase)
    }
}
