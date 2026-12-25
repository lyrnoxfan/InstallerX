package com.yg.installerx

import java.util.concurrent.Executor

/** State and observers are confined to the UI thread. Only storage calls run on io. */
internal class SettingsStore(private val io: Executor, private val ui: Executor) {
    interface Storage {
        fun read(): Map<String, *>
        fun write(key: String, value: Boolean): Boolean
    }

    enum class Phase { OFFLINE, LOADING, READY, SAVING, READ_ERROR, WRITE_ERROR }

    data class State(
        val phase: Phase,
        val values: Map<String, *> = emptyMap<String, Boolean>(),
        val pending: String? = null
    ) {
        fun value(key: String): Boolean? = if (values.containsKey(key)) {
            values[key] as? Boolean
        } else Config.defaultOf(key)
    }

    private val observers = mutableSetOf<(State) -> Unit>()
    private var owner: Any? = null
    private var storage: Storage? = null
    @Volatile private var generation = 0L
    var state = State(Phase.OFFLINE)
        private set(value) {
            field = value
            observers.toList().forEach { it(value) }
        }

    fun observe(listener: (State) -> Unit) {
        observers.add(listener)
        listener(state)
    }

    fun remove(listener: (State) -> Unit) {
        observers.remove(listener)
    }

    fun bind(service: Any, open: () -> Storage) {
        val token = ++generation
        owner = service
        storage = null
        state = State(Phase.LOADING)
        io.execute {
            if (generation != token) return@execute
            val result = try {
                val source = open()
                source to source.read().toMap()
            } catch (_: Exception) {
                null
            }
            ui.execute complete@{
                if (generation != token) return@complete
                storage = result?.first
                state = if (result == null) State(Phase.READ_ERROR) else State(Phase.READY, result.second)
            }
        }
    }

    fun disconnect(service: Any) {
        if (owner !== service) return
        generation++
        owner = null
        storage = null
        state = State(Phase.OFFLINE)
    }

    fun save(expected: State, key: String, checked: Boolean) {
        val source = storage ?: return
        if (state !== expected || state.phase != Phase.READY) return
        if (key !in Config.allKeys || key == Config.FORCE_32BIT_SUPPORT) return
        val old = expected.value(key) ?: return
        if (old == checked) return
        val token = generation
        state = expected.copy(phase = Phase.SAVING, pending = key)
        io.execute {
            if (generation != token) return@execute
            val saved = try {
                source.write(key, checked)
            } catch (_: Exception) {
                false
            }
            ui.execute complete@{
                if (generation != token) return@complete
                // RemotePreferences updates its in-memory cache even on a failed commit.
                // Do not trust that cache until a fresh connection provides a snapshot.
                state = if (saved) {
                    expected.copy(values = expected.values + (key to checked))
                } else {
                    expected.copy(phase = Phase.WRITE_ERROR)
                }
            }
        }
    }
}
