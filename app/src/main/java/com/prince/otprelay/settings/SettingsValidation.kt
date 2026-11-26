package com.prince.otprelay.settings

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import java.util.Locale

object PhoneNumbers {
    private val util = PhoneNumberUtil.getInstance()

    // No default region, extensions, vanity letters, or silently discarded content.
    fun normalize(input: String): String? {
        val trimmed = input.trim()
        if (!Regex("[+0-9(). \\-]+").matches(trimmed)) return null
        val compact = trimmed.replace(Regex("[(). \\-]"), "")
        val international = if (compact.startsWith("00")) "+${compact.drop(2)}" else compact
        if (!Regex("\\+[1-9][0-9]{6,14}").matches(international)) return null
        return try {
            val parsed = util.parse(international, "ZZ")
            if (util.isValidNumber(parsed)) util.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164)
            else null
        } catch (_: NumberParseException) {
            null
        }
    }
}

object SenderIds {
    fun normalize(input: String): String? {
        val value = input.trim()
        // Validate before case folding: characters such as long-s must not turn
        // into an approved ASCII ID through Unicode uppercasing.
        if (!Regex("[A-Za-z0-9][A-Za-z0-9-]{1,19}").matches(value)) return null
        if (value.all { it in '0'..'9' } && !Regex("[0-9]{3,8}").matches(value)) return null
        return value.uppercase(Locale.ROOT)
    }
}

/** Optional auto-send safety limits. A blank field always means "no limit". */
object AutoSendLimits {
    const val MAX_AMOUNT = 999_999_999_999L
    const val MAX_SENDS = 1000

    /** Whole currency units only. Returns null for blank or invalid input. */
    fun amount(raw: String): Long? {
        val value = raw.trim()
        if (!Regex("[0-9]{1,12}").matches(value)) return null
        return value.toLongOrNull()?.takeIf(::validAmount)
    }

    fun sends(raw: String): Int? {
        val value = raw.trim()
        if (!Regex("[0-9]{1,4}").matches(value)) return null
        return value.toIntOrNull()?.takeIf(::validSends)
    }

    fun validAmount(value: Long) = value in 1..MAX_AMOUNT
    fun validSends(value: Int) = value in 1..MAX_SENDS

    fun amountError(raw: String): String? = if (raw.isBlank() || amount(raw) != null) null
        else "Enter a whole amount above zero without commas or decimals, or leave empty for no limit."

    fun sendsError(raw: String): String? = if (raw.isBlank() || sends(raw) != null) null
        else "Enter a whole number from 1 to $MAX_SENDS, or leave empty for no limit."
}

data class SettingsErrors(val recipient: String? = null, val senders: String? = null,
    val maxAmount: String? = null, val maxSends: String? = null) {
    val isValid get() = recipient == null && senders == null && maxAmount == null && maxSends == null
}

fun validateSettings(recipient: String, senders: Set<String>, enabled: Boolean): SettingsErrors =
    SettingsErrors(
        recipient = when {
            recipient.isBlank() && !enabled -> null
            PhoneNumbers.normalize(recipient) == null -> "Enter a valid phone number with a country code, such as +91 or +44."
            else -> null
        },
        senders = when {
            enabled && senders.isEmpty() -> "Add at least one approved sender before enabling detection."
            senders.any { SenderIds.normalize(it) == null } -> "Check the approved sender IDs."
            else -> null
        }
    )
