package dev.rommsavesyncer.spikes.s1

import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.interfaces.DBusSigHandler
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

private const val PROMPT_TIMEOUT_SECONDS = 120L

/** Calls Service.Unlock on the default collection and, if a prompt object comes back, runs it. */
internal fun runUnlock(
    conn: DBusConnection,
    steps: Steps,
) {
    val service = serviceProxy(conn)
    val target = defaultCollectionPath(service, steps) ?: DEFAULT_ALIAS_PATH
    val result = steps.attempt("Unlock([$target])") { service.Unlock(arrayOf(DBusPath(target))) }
    if (result != null) {
        steps.add("  already unlocked: ${result.unlocked.map { it.path }}")
        steps.add("  prompt object: ${result.prompt.path} (\"/\" means no prompt needed)")
        if (result.prompt.path != NO_OBJECT) runPrompt(conn, result.prompt.path, steps)
    }
    steps.attempt("Locked of $target afterwards") { collectionLocked(conn, target) }
}

@Suppress("TooGenericExceptionCaught")
private fun runPrompt(
    conn: DBusConnection,
    promptPath: String,
    steps: Steps,
) {
    val prompt = conn.getRemoteObject(SERVICE, promptPath, SecretPrompt::class.java)
    val completed = CountDownLatch(1)
    val handler =
        DBusSigHandler<SecretPrompt.Completed> { signal ->
            try {
                steps.add("Prompt.Completed: dismissed=${signal.dismissed} result=${signal.result.value}")
            } catch (e: RuntimeException) {
                steps.fail("Prompt.Completed handler failed: ${e.message}", e)
            }
            completed.countDown()
        }
    steps.attempt("Prompt.Prompt, waited up to $PROMPT_TIMEOUT_SECONDS s (true = Completed arrived)") {
        val subscription =
            try {
                conn.addSigHandler(SecretPrompt.Completed::class.java, prompt, handler)
            } catch (e: Exception) {
                steps.fail("addSigHandler failed: ${e::class.simpleName}: ${e.message}", e)
                throw e
            }
        subscription.use {
            prompt.Prompt("")
            completed.await(PROMPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        }
    }
}
