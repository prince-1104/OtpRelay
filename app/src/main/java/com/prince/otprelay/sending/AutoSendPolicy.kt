package com.prince.otprelay.sending

import com.prince.otprelay.settings.RelaySettings

internal enum class AutoSendDecision { SEND, HOLD_OVER_AMOUNT, HOLD_UNKNOWN_AMOUNT, HOLD_DAILY_LIMIT }

/**
 * Decides whether a detected OTP may be sent without confirmation. Pure: no I/O, no payload retained.
 *
 * [amount] is the best-effort detected transaction amount, or null when none was read.
 * [sentInLast24h] is the number of automatic sends in the rolling window, or null when the
 * count could not be read. With a daily limit set, an unreadable count holds the OTP.
 */
internal fun autoSendDecision(settings: RelaySettings, amount: String?, sentInLast24h: Int?): AutoSendDecision {
    val cap = settings.maxAutoAmount
    if (cap != null) {
        val value = amount?.toBigDecimalOrNull()
        when {
            value == null -> if (settings.holdUnknownAmount) return AutoSendDecision.HOLD_UNKNOWN_AMOUNT
            // Strictly above the cap is held; an amount equal to the cap is still sent.
            value > cap.toBigDecimal() -> return AutoSendDecision.HOLD_OVER_AMOUNT
        }
    }
    val limit = settings.maxAutoSendsPer24h
    if (limit != null && (sentInLast24h == null || sentInLast24h >= limit)) return AutoSendDecision.HOLD_DAILY_LIMIT
    return AutoSendDecision.SEND
}
