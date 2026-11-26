package com.prince.otprelay.review

import org.junit.Assert.*
import org.junit.Test

class ReviewPresentationGateTest {
    @Test fun replacesOpenReviewForSecondAndThirdOtpOnlyOnce() {
        val gate = ReviewPresentationGate()
        assertFalse(gate.takeReplacement("first", "first", false, true, true, true))
        assertTrue(gate.takeReplacement("first", "second", false, true, true, true))
        assertFalse(gate.takeReplacement("first", "second", false, true, true, true))
        assertTrue(gate.takeReplacement("second", "third", false, true, true, true))
    }

    @Test fun replacementWaitsForSendCompletionAndUnlock() {
        val gate = ReviewPresentationGate()
        assertFalse(gate.takeReplacement("first", "second", true, true, true, true))
        assertFalse(gate.takeReplacement("first", "second", false, true, false, true))
        assertFalse(gate.takeReplacement("first", "second", false, false, true, true))
        assertFalse(gate.takeReplacement("first", "second", false, true, true, false))
        assertTrue(gate.takeReplacement("first", "second", false, true, true, true))
    }

    @Test fun waitsForUnlockWithoutConsumingTheCandidate() {
        val gate = ReviewPresentationGate()
        assertFalse(gate.take("candidate-a", true, false, true))
        assertTrue(gate.take("candidate-a", true, true, true))
    }

    @Test fun neverPresentsFromBackgroundEvenAfterUnlock() {
        val gate = ReviewPresentationGate()
        assertFalse(gate.take("candidate-a", false, true, true))
        assertTrue(gate.take("candidate-a", true, true, true))
    }

    @Test fun rejectsExpiredOrMissingCandidates() {
        val gate = ReviewPresentationGate()
        assertFalse(gate.take(null, true, true, true))
        assertFalse(gate.take("expired", true, true, false))
    }

    @Test fun repeatedUnlockAndResumeDoNotOpenDuplicateDialogs() {
        val gate = ReviewPresentationGate()
        assertTrue(gate.take("candidate-a", true, true, true))
        assertFalse(gate.take("candidate-a", true, true, true))
        assertTrue(gate.take("candidate-b", true, true, true))
    }
}
