package dev.rommsavesyncer.spikes.s1

import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.interfaces.Properties

internal const val SERVICE = "org.freedesktop.secrets"
internal const val SERVICE_PATH = "/org/freedesktop/secrets"
internal const val DEFAULT_ALIAS_PATH = "/org/freedesktop/secrets/aliases/default"
internal const val NO_OBJECT = "/"
internal const val SERVICE_IFACE = "org.freedesktop.Secret.Service"
internal const val COLLECTION_IFACE = "org.freedesktop.Secret.Collection"

/** Collects the steps of one probe, logging each as it happens. */
internal class Steps(
    private val log: SpikeLog,
    private val tag: String,
) {
    private val collected = mutableListOf<String>()

    val lines: List<String> get() = synchronized(collected) { collected.toList() }

    fun add(text: String) {
        synchronized(collected) { collected += text }
        log.write(tag, text)
    }

    /** Full stack trace goes to the log only; the panel gets [summary]. */
    fun fail(
        summary: String,
        e: Throwable,
    ) {
        add(summary)
        log.write(tag, "stack trace: ${e.stackTraceToString()}")
    }

    /** Runs [block]; reports "label: value" or the failure and returns null. */
    @Suppress("TooGenericExceptionCaught")
    fun <T> attempt(
        label: String,
        block: () -> T,
    ): T? =
        try {
            block().also { add("$label: $it") }
        } catch (e: Exception) {
            fail("$label: FAILED ${e::class.simpleName}: ${e.message}", e)
            null
        } catch (e: LinkageError) {
            fail("$label: FAILED ${e::class.simpleName}: ${e.message}", e)
            null
        }
}

internal fun serviceProxy(conn: DBusConnection): SecretService =
    conn.getRemoteObject(SERVICE, SERVICE_PATH, SecretService::class.java)

internal fun collectionProperty(
    conn: DBusConnection,
    path: String,
    name: String,
): Any = conn.getRemoteObject(SERVICE, path, Properties::class.java).Get<Any>(COLLECTION_IFACE, name)

internal fun collectionLocked(
    conn: DBusConnection,
    path: String,
): Boolean = collectionProperty(conn, path, "Locked") as Boolean

/** The path behind the `default` alias, or null when there is none. */
internal fun defaultCollectionPath(
    service: SecretService,
    steps: Steps,
): String? = steps.attempt("ReadAlias(default)") { service.ReadAlias("default").path }?.takeIf { it != NO_OBJECT }

internal fun pathString(value: Any?): String = (value as? DBusPath)?.path ?: value.toString()
