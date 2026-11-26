package com.prince.otprelay.sending

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.prince.otprelay.settings.AutoSendLimits
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.autoSendLedger by preferencesDataStore(name = "auto_send_ledger")

/**
 * Times of automatic submissions in the last 24 hours, for the configurable daily limit.
 * Persisted because Android may stop the process between messages. Holds wall-clock
 * timestamps only: never a code, amount, sender, recipient or message body.
 */
internal class AutoSendLedger(
    private val store: DataStore<Preferences>,
    private val now: () -> Long = System::currentTimeMillis
) {
    constructor(context: Context) : this(context.applicationContext.autoSendLedger)

    /** For display. Emits null when the ledger cannot be read. */
    val recentCount: Flow<Int?> = store.data.map<Preferences, Int?> { recent(it, now()).size }
        .catch { if (it is IOException) emit(null) else throw it }

    /** Throws [IOException] when unreadable, so the caller can fail closed. */
    suspend fun sentInLast24h(): Int = recent(store.data.first(), now()).size

    suspend fun record() {
        store.edit { preferences ->
            val time = now()
            preferences[KEY] = (recent(preferences, time) + time).takeLast(AutoSendLimits.MAX_SENDS).joinToString(",")
        }
    }

    // An entry dated a full window ahead of the clock is implausible and dropped, so a
    // corrected clock cannot hold the count indefinitely. Nearer future entries still count.
    private fun recent(preferences: Preferences, time: Long): List<Long> =
        preferences[KEY].orEmpty().split(',').mapNotNull { it.toLongOrNull() }
            .filter { it > time - WINDOW_MS && it < time + WINDOW_MS }.sorted()

    companion object {
        const val WINDOW_MS = 24 * 60 * 60 * 1000L
        private val KEY = stringPreferencesKey("auto_send_times")
    }
}
