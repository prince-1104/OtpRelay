package com.prince.otprelay.sending

import com.prince.otprelay.settings.RelaySettings
import org.junit.Assert.*
import org.junit.Test

class AutoSendPolicyTest {
    private val base = RelaySettings("+442079460018", setOf("VM-TESTBK"), true)

    @Test fun withoutLimitsEverythingIsSentAsBefore() {
        listOf("1", "5000", "999999999999", null).forEach { amount ->
            listOf(0, 5000, null).forEach { sent ->
                assertEquals(AutoSendDecision.SEND, autoSendDecision(base, amount, sent))
            }
        }
        // The unknown-amount switch is inert without a cap.
        assertEquals(AutoSendDecision.SEND, autoSendDecision(base.copy(holdUnknownAmount = true), null, 0))
    }

    @Test fun amountAboveTheCapIsHeldAndTheCapItselfIsSent() {
        val capped = base.copy(maxAutoAmount = 5000)
        listOf("1", "1507", "4999.99", "5000").forEach {
            assertEquals(it, AutoSendDecision.SEND, autoSendDecision(capped, it, 0))
        }
        listOf("5000.01", "5001", "25000", "999999999999").forEach {
            assertEquals(it, AutoSendDecision.HOLD_OVER_AMOUNT, autoSendDecision(capped, it, 0))
        }
    }

    @Test fun unknownAmountFollowsTheSwitchOnlyWhileACapIsSet() {
        val capped = base.copy(maxAutoAmount = 5000)
        assertEquals(AutoSendDecision.SEND, autoSendDecision(capped, null, 0))
        assertEquals(AutoSendDecision.HOLD_UNKNOWN_AMOUNT,
            autoSendDecision(capped.copy(holdUnknownAmount = true), null, 0))
        // An unparseable value is unknown, never treated as under the cap by accident.
        assertEquals(AutoSendDecision.HOLD_UNKNOWN_AMOUNT,
            autoSendDecision(capped.copy(holdUnknownAmount = true), "not a number", 0))
        assertEquals(AutoSendDecision.SEND, autoSendDecision(capped.copy(holdUnknownAmount = true), "899", 0))
    }

    @Test fun dailyLimitHoldsOnceReachedAndWhenTheCountIsUnavailable() {
        val limited = base.copy(maxAutoSendsPer24h = 10)
        assertEquals(AutoSendDecision.SEND, autoSendDecision(limited, "899", 0))
        assertEquals(AutoSendDecision.SEND, autoSendDecision(limited, "899", 9))
        assertEquals(AutoSendDecision.HOLD_DAILY_LIMIT, autoSendDecision(limited, "899", 10))
        assertEquals(AutoSendDecision.HOLD_DAILY_LIMIT, autoSendDecision(limited, "899", 11))
        assertEquals(AutoSendDecision.HOLD_DAILY_LIMIT, autoSendDecision(limited, null, null))
    }

    @Test fun bothLimitsApplyAndTheAmountReasonIsReportedFirst() {
        val both = base.copy(maxAutoAmount = 5000, maxAutoSendsPer24h = 2, holdUnknownAmount = true)
        assertEquals(AutoSendDecision.SEND, autoSendDecision(both, "5000", 1))
        assertEquals(AutoSendDecision.HOLD_DAILY_LIMIT, autoSendDecision(both, "5000", 2))
        assertEquals(AutoSendDecision.HOLD_OVER_AMOUNT, autoSendDecision(both, "5001", 2))
        assertEquals(AutoSendDecision.HOLD_UNKNOWN_AMOUNT, autoSendDecision(both, null, 2))
    }
}
