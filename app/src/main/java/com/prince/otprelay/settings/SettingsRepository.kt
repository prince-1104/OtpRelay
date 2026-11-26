package com.prince.otprelay.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// One application-scoped DataStore instance per file, including across activity recreation.
private val Context.settingsDataStore by preferencesDataStore(name = "settings")

data class RelaySettings(
    val recipient: String = "",
    val approvedSenders: Set<String> = emptySet(),
    val detectionEnabled: Boolean = false,
    /** Auto-send only up to this whole amount; null means no cap. */
    val maxAutoAmount: Long? = null,
    /** Auto-send at most this many OTPs per rolling 24 hours; null means no limit. */
    val maxAutoSendsPer24h: Int? = null,
    /** With a cap set, hold OTPs whose amount could not be read instead of auto-sending them. */
    val holdUnknownAmount: Boolean = false
)

class SettingsRepository(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.settingsDataStore)

    val settings: Flow<RelaySettings> = store.data.map { preferences ->
        RelaySettings(
            recipient = preferences[RECIPIENT].orEmpty(),
            approvedSenders = preferences[SENDERS]?.toSet() ?: emptySet(),
            detectionEnabled = preferences[ENABLED] ?: false,
            // An out-of-range stored value is clamped to the strictest limit, never treated as "no limit".
            maxAutoAmount = preferences[MAX_AMOUNT]?.coerceIn(1, AutoSendLimits.MAX_AMOUNT),
            maxAutoSendsPer24h = preferences[MAX_SENDS]?.coerceIn(1, AutoSendLimits.MAX_SENDS),
            holdUnknownAmount = preferences[HOLD_UNKNOWN] ?: false
        )
    }

    suspend fun save(settings: RelaySettings) {
        require(validateSettings(settings.recipient, settings.approvedSenders, settings.detectionEnabled).isValid &&
            settings.maxAutoAmount?.let(AutoSendLimits::validAmount) != false &&
            settings.maxAutoSendsPer24h?.let(AutoSendLimits::validSends) != false) {
            "Invalid settings"
        }
        val recipient = if (settings.recipient.isBlank()) "" else requireNotNull(PhoneNumbers.normalize(settings.recipient))
        val senders = settings.approvedSenders.map { requireNotNull(SenderIds.normalize(it)) }.toSet()
        // Only configuration is persisted: these three fields plus optional safety limits.
        // No SMS or OTP payload API. Unset limits leave no key behind.
        store.edit { preferences ->
            preferences[RECIPIENT] = recipient
            preferences[SENDERS] = senders
            preferences[ENABLED] = settings.detectionEnabled
            if (settings.maxAutoAmount != null) preferences[MAX_AMOUNT] = settings.maxAutoAmount
            else preferences.remove(MAX_AMOUNT)
            if (settings.maxAutoSendsPer24h != null) preferences[MAX_SENDS] = settings.maxAutoSendsPer24h
            else preferences.remove(MAX_SENDS)
            if (settings.holdUnknownAmount) preferences[HOLD_UNKNOWN] = true
            else preferences.remove(HOLD_UNKNOWN)
        }
    }

    private companion object {
        val RECIPIENT = stringPreferencesKey("trusted_recipient")
        val SENDERS = stringSetPreferencesKey("approved_senders")
        val ENABLED = booleanPreferencesKey("detection_enabled")
        val MAX_AMOUNT = longPreferencesKey("max_auto_amount")
        val MAX_SENDS = intPreferencesKey("max_auto_sends_24h")
        val HOLD_UNKNOWN = booleanPreferencesKey("hold_unknown_amount")
    }
}
