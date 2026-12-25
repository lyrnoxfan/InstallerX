package com.yg.installerx

import com.yg.installerx.SettingsStore.Phase
import org.junit.Assert.*
import org.junit.Test

class SettingsStoreTest {
    private val queue = ArrayDeque<Runnable>()
    private val store = SettingsStore({ queue.addLast(it) }, { it.run() })
    private val key = Config.KEEP_APK
    private val service = Any()
    private val data = mutableMapOf<String, Any>()
    private var writes = 0
    private var accept = true
    private val storage = object : SettingsStore.Storage {
        override fun read() = data
        override fun write(key: String, value: Boolean): Boolean {
            writes++
            data[key] = value // Even a failed write can change the service's local cache.
            return accept
        }
    }

    private fun connect() {
        store.bind(service) { storage }
        assertEquals(Phase.LOADING, store.state.phase)
        queue.removeFirst().run()
        assertEquals(Phase.READY, store.state.phase)
    }

    @Test fun defaultsAreOptInAndDoNotOverwriteStoredChoices() {
        val defaults = setOf(Config.KEEP_APK, Config.SHOW_PACKAGE_INFO, Config.REMOVE_INSTALL_ADS)
        assertEquals(defaults, Config.allKeys.filter(Config::defaultOf).toSet())
        assertFalse(Config.defaultOf("unknown"))
        data[key] = false
        connect()
        assertEquals(false, store.state.value(key))
        assertEquals(0, writes)
    }

    @Test fun offlineOrMalformedSettingsNeverWrite() {
        store.save(store.state, key, false)
        data[key] = "not a boolean"
        connect()
        assertNull(store.state.value(key))
        assertEquals(true, store.state.value(Config.SHOW_PACKAGE_INFO))
        store.save(store.state, key, false)
        store.save(store.state, "unknown", true)
        store.save(store.state, Config.FORCE_32BIT_SUPPORT, true)
        assertTrue(queue.isEmpty())
    }

    @Test fun failedOpenIsReadOnlyAndRecoversOnRebind() {
        store.bind(service) { throw IllegalStateException() }
        queue.removeFirst().run()
        assertEquals(Phase.READ_ERROR, store.state.phase)
        store.save(store.state, key, false)
        connect()
    }

    @Test fun duplicateOrStaleInputDoesNotProduceSecondCommit() {
        connect()
        val before = store.state
        store.save(before, key, false)
        assertEquals(Phase.SAVING, store.state.phase)
        assertEquals(true, store.state.value(key))
        store.save(before, key, false)
        queue.removeFirst().run()
        store.save(before, key, true)
        assertEquals(false, store.state.value(key))
        assertEquals(1, writes)
        assertTrue(queue.isEmpty())
    }

    @Test fun failedCommitUsesLastConfirmedSnapshot() {
        connect()
        accept = false
        store.save(store.state, key, false)
        queue.removeFirst().run()
        assertEquals(Phase.WRITE_ERROR, store.state.phase)
        assertEquals(true, store.state.value(key))
        store.save(store.state, key, false)
        assertTrue(queue.isEmpty())
    }

    @Test fun obsoleteReadAndDeathCannotReplaceNewService() {
        val old = Any()
        store.bind(old) { storage }
        store.bind(service) { storage }
        queue.removeFirst().run()
        assertEquals(Phase.LOADING, store.state.phase)
        queue.removeFirst().run()
        store.disconnect(old)
        assertEquals(Phase.READY, store.state.phase)
    }

    @Test fun stoppedObserverAndLateCompletionAreIgnored() {
        connect()
        var calls = 0
        val listener: (SettingsStore.State) -> Unit = { calls++ }
        store.observe(listener)
        store.remove(listener)
        store.save(store.state, key, false)
        store.disconnect(service)
        queue.removeFirst().run()
        assertEquals(Phase.OFFLINE, store.state.phase)
        assertEquals(0, writes)
        assertEquals(1, calls)
    }

    @Test fun disconnectDuringCommitIgnoresLateAcknowledgement() {
        val main = ArrayDeque<Runnable>()
        val model = SettingsStore({ it.run() }, { main.addLast(it) })
        model.bind(service) { storage }
        main.removeFirst().run()
        model.save(model.state, key, false)
        assertEquals(1, writes)
        model.disconnect(service)
        main.removeFirst().run()
        assertEquals(Phase.OFFLINE, model.state.phase)
    }
}
