package dev.rommsavesyncer.spikes.s1

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import java.util.concurrent.Executors

private const val NANOS_PER_MS = 1_000_000L

/** What the Secret Service panel shows. */
class SecretState {
    var status by mutableStateOf<List<String>>(listOf("not probed yet"))
    var actions by mutableStateOf<List<String>>(emptyList())
    var busy by mutableStateOf(false)
}

/** Probes org.freedesktop.secrets on the session bus; every action runs on one background thread. */
class SecretServiceProbe(
    private val log: SpikeLog,
) {
    val state = SecretState()
    private val executor =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "s1-secrets").apply { isDaemon = true }
        }

    fun refresh() = submit("status") { state.status = connected("secrets", ::runStatus) }

    fun testWriteReadDelete() =
        submit("write-read-delete") {
            state.actions = connected("secrets-test", ::runWriteReadDelete)
            state.status = connected("secrets", ::runStatus)
        }

    fun tryUnlock() =
        submit("unlock") {
            state.actions = connected("secrets-unlock", ::runUnlock)
            state.status = connected("secrets", ::runStatus)
        }

    private fun submit(
        name: String,
        block: () -> Unit,
    ) {
        if (state.busy) return
        state.busy = true
        executor.execute {
            val started = System.nanoTime()
            try {
                block()
            } finally {
                log.write("secrets", "$name finished in ${(System.nanoTime() - started) / NANOS_PER_MS} ms")
                state.busy = false
            }
        }
    }

    private fun connected(
        tag: String,
        body: (DBusConnection, Steps) -> Unit,
    ): List<String> {
        val steps = Steps(log, tag)
        steps
            .attempt("connect to the session bus") { DBusConnectionBuilder.forSessionBus().build() }
            ?.use { body(it, steps) }
        return steps.lines
    }
}
