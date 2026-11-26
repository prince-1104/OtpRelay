package com.prince.otprelay.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.PreferencesSerializer
import androidx.datastore.core.okio.OkioStorage
import okio.FileSystem
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import okio.Path.Companion.toPath

class SettingsRepositoryTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    // Explicit storage is necessary: createWithPath also selects FileStorage in
    // the Android artifact, whose rename cannot replace an existing Windows file.
    private fun createStore(scope: CoroutineScope, file: File) = PreferenceDataStoreFactory.create(
        storage = OkioStorage(FileSystem.SYSTEM, PreferencesSerializer) { file.absolutePath.toPath() },
        scope = scope
    )

    @Test fun defaultsAreEmptyAndDetectionIsOff() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = createStore(scope, temporaryFolder.root.resolve("defaults.preferences_pb"))
            assertEquals(RelaySettings(), SettingsRepository(store).settings.first())
        } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
    }

    @Test fun savesNormalizedSettingsAcrossStoreRecreationAndRemovesSenders() = runTest {
        val file = temporaryFolder.root.resolve("persist.preferences_pb")
        var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val firstStore = createStore(scope, file)
        try {
            SettingsRepository(firstStore).save(RelaySettings("0044 20 7946 0018", setOf("vm-hdfcbk", "567890"), true))
            assertEquals(setOf("trusted_recipient", "approved_senders", "detection_enabled"),
                firstStore.data.first().asMap().keys.map { it.name }.toSet())
        } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val repository = SettingsRepository(createStore(scope, file))
            assertEquals(RelaySettings("+442079460018", setOf("VM-HDFCBK", "567890"), true), repository.settings.first())
            repository.save(RelaySettings("+442079460018", setOf("567890"), false))
            assertEquals(setOf("567890"), repository.settings.first().approvedSenders)
            assertFalse(repository.settings.first().detectionEnabled)
            repository.save(RelaySettings())
            assertEquals(RelaySettings(), repository.settings.first())
        } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
    }

    @Test fun savesSafetyLimitsAcrossRecreationAndRemovesThemWhenCleared() = runTest {
        val file = temporaryFolder.root.resolve("limits.preferences_pb")
        val limited = RelaySettings("+442079460018", setOf("VM-HDFCBK"), true,
            maxAutoAmount = 5000, maxAutoSendsPer24h = 10, holdUnknownAmount = true)
        var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = createStore(scope, file)
            SettingsRepository(store).save(limited)
            assertEquals(setOf("trusted_recipient", "approved_senders", "detection_enabled",
                "max_auto_amount", "max_auto_sends_24h", "hold_unknown_amount"),
                store.data.first().asMap().keys.map { it.name }.toSet())
        } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val store = createStore(scope, file)
            val repository = SettingsRepository(store)
            assertEquals(limited, repository.settings.first())
            // Each limit can be changed or cleared independently at any time.
            repository.save(limited.copy(maxAutoAmount = 20000, maxAutoSendsPer24h = null))
            assertEquals(20000L, repository.settings.first().maxAutoAmount)
            assertNull(repository.settings.first().maxAutoSendsPer24h)
            val cleared = limited.copy(maxAutoAmount = null, maxAutoSendsPer24h = null, holdUnknownAmount = false)
            repository.save(cleared)
            assertEquals(cleared, repository.settings.first())
            assertEquals(setOf("trusted_recipient", "approved_senders", "detection_enabled"),
                store.data.first().asMap().keys.map { it.name }.toSet())
        } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
    }

    @Test fun invalidLimitsAreRejectedWithoutOverwritingExistingSettings() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val repository = SettingsRepository(createStore(scope, temporaryFolder.root.resolve("badlimits.preferences_pb")))
            val valid = RelaySettings("+442079460018", setOf("VM-HDFCBK"), true, maxAutoAmount = 5000, maxAutoSendsPer24h = 10)
            repository.save(valid)
            listOf(valid.copy(maxAutoAmount = 0), valid.copy(maxAutoAmount = -1),
                valid.copy(maxAutoAmount = AutoSendLimits.MAX_AMOUNT + 1), valid.copy(maxAutoSendsPer24h = 0),
                valid.copy(maxAutoSendsPer24h = AutoSendLimits.MAX_SENDS + 1)).forEach {
                try {
                    repository.save(it)
                    fail("Invalid limits should be rejected")
                } catch (_: IllegalArgumentException) { /* Expected. */ }
            }
            assertEquals(valid, repository.settings.first())
        } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
    }

    @Test fun invalidSaveDoesNotOverwriteExistingSettings() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val repository = SettingsRepository(createStore(scope, temporaryFolder.root.resolve("invalid.preferences_pb")))
            val valid = RelaySettings("+442079460018", setOf("VM-HDFCBK"), true)
            repository.save(valid)
            try {
                repository.save(RelaySettings("bad", emptySet(), true))
                fail("Invalid settings should be rejected")
            } catch (_: IllegalArgumentException) { /* Expected. */ }
            assertEquals(valid, repository.settings.first())
        } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
    }
}
