package dev.rommsavesyncer.spikes.s1

import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.interfaces.DBus
import org.freedesktop.dbus.interfaces.Properties

internal fun runStatus(
    conn: DBusConnection,
    steps: Steps,
) {
    val bus = conn.getRemoteObject("org.freedesktop.DBus", "/org/freedesktop/DBus", DBus::class.java)
    // Asked first: the property reads below can start an activatable service.
    steps.attempt("bus name $SERVICE has an owner") { bus.NameHasOwner(SERVICE) }
    steps.attempt("$SERVICE is activatable") { SERVICE in bus.ListActivatableNames() }
    steps.attempt("Locked of $DEFAULT_ALIAS_PATH") { collectionLocked(conn, DEFAULT_ALIAS_PATH) }
    steps.attempt("ReadAlias(default)") { serviceProxy(conn).ReadAlias("default").path }
    val collections = steps.attempt("collections") { collectionPaths(conn) }.orEmpty()
    for (path in collections) {
        steps.attempt("  $path") {
            "label=${collectionProperty(conn, path, "Label")} locked=${collectionLocked(conn, path)}"
        }
    }
}

private fun collectionPaths(conn: DBusConnection): List<String> {
    val properties = conn.getRemoteObject(SERVICE, SERVICE_PATH, Properties::class.java)
    return when (val raw = properties.Get<Any>(SERVICE_IFACE, "Collections")) {
        is Array<*> -> raw.map(::pathString)
        is Collection<*> -> raw.map(::pathString)
        else -> listOf(pathString(raw))
    }
}
