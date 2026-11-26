package com.prince.otprelay.sending

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.prince.otprelay.settings.AutoSendLimits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class AutoSendLedgerTest {
    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }

    private var time = 1_800_000_000_000L
    private val store = MemoryStore()
    private val ledger = AutoSendLedger(store) { time }

    @Test fun countsEachRecordedSendIncludingSameMillisecond() = runTest {
        assertEquals(0, ledger.sentInLast24h())
        ledger.record()
        ledger.record()
        time += 1
        ledger.record()
        assertEquals(3, ledger.sentInLast24h())
        assertEquals(3, ledger.recentCount.first())
    }

    @Test fun sendsLeaveTheWindowExactlyTwentyFourHoursLater() = runTest {
        ledger.record()
        time += 60_000
        ledger.record()
        time += AutoSendLedger.WINDOW_MS - 60_001
        assertEquals(2, ledger.sentInLast24h())
        time += 1 // The first send is now exactly 24 hours old.
        assertEquals(1, ledger.sentInLast24h())
        time += 60_000
        assertEquals(0, ledger.sentInLast24h())
    }

    @Test fun surviveStoreRecreationAndPruneOldEntriesOnWrite() = runTest {
        ledger.record()
        time += AutoSendLedger.WINDOW_MS
        val recreated = AutoSendLedger(store) { time }
        assertEquals(0, recreated.sentInLast24h())
        recreated.record()
        assertEquals(1, recreated.sentInLast24h())
        assertEquals(time.toString(), store.data.value[stringPreferencesKey("auto_send_times")])
    }

    @Test fun storesOnlyTimestampsAndIgnoresMalformedOrImplausibleEntries() = runTest {
        store.updateData { mutablePreferencesOf(stringPreferencesKey("auto_send_times") to
            "junk,,${time - 5},482619,${time + AutoSendLedger.WINDOW_MS + 1},${time + 1000}") }
        // The recent entry and the slightly-ahead entry count; junk, ancient and far-future do not.
        assertEquals(2, ledger.sentInLast24h())
        ledger.record()
        assertEquals(setOf("auto_send_times"), store.data.value.asMap().keys.map { it.name }.toSet())
        assertTrue(store.data.value[stringPreferencesKey("auto_send_times")]!!.matches(Regex("[0-9]+(,[0-9]+)*")))
        assertEquals(3, ledger.sentInLast24h())
    }

    @Test fun isBoundedToTheLargestConfigurableLimit() = runTest {
        repeat(AutoSendLimits.MAX_SENDS + 5) { time += 1; ledger.record() }
        assertEquals(AutoSendLimits.MAX_SENDS, ledger.sentInLast24h())
    }

    @Test fun unreadableLedgerThrowsForTheDecisionAndShowsUnavailable() = runTest {
        val broken = object : DataStore<Preferences> {
            override val data get() = flow<Preferences> { throw IOException("Synthetic read failure") }
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                throw IOException("Synthetic write failure")
        }
        val unreadable = AutoSendLedger(broken) { time }
        try {
            unreadable.sentInLast24h()
            fail("An unreadable ledger must not report a count")
        } catch (_: IOException) { /* Expected: the forwarder holds the OTP. */ }
        assertNull(unreadable.recentCount.first())
    }
}
