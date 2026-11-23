package dev.rommsavesyncer.spikes.s1

import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.types.Variant

private const val ITEM_LABEL = "RommSaveSyncer S1 spike test"
private const val SECRET_VALUE = "s1-spike-secret"

/** Creates, reads back and deletes one item of our own; no other item is touched. */
internal fun runWriteReadDelete(
    conn: DBusConnection,
    steps: Steps,
) {
    val service = serviceProxy(conn)
    val session = steps.attempt("OpenSession(plain)") { service.OpenSession("plain", Variant("")).result }
    val collection = session?.let { unlockedDefaultCollection(conn, service, steps) }
    val item = if (session != null && collection != null) createItem(conn, collection, session, steps) else null
    if (session != null && item != null) {
        readItem(conn, item, session, steps)
        deleteItem(conn, item, steps)
    }
}

private fun unlockedDefaultCollection(
    conn: DBusConnection,
    service: SecretService,
    steps: Steps,
): String? {
    val path = defaultCollectionPath(service, steps)
    val locked = path?.let { steps.attempt("Locked of $it") { collectionLocked(conn, it) } }
    if (locked != false) steps.add("no unlocked default collection: not writing (use 'Try unlock' first)")
    return path.takeIf { locked == false }
}

private fun createItem(
    conn: DBusConnection,
    collectionPath: String,
    session: DBusPath,
    steps: Steps,
): String? {
    val collection = conn.getRemoteObject(SERVICE, collectionPath, SecretCollection::class.java)
    val attributes = Variant(mapOf("app" to "rommsavesyncer-s1-spike"), "a{ss}")
    val properties =
        mapOf(
            "org.freedesktop.Secret.Item.Label" to Variant(ITEM_LABEL),
            "org.freedesktop.Secret.Item.Attributes" to attributes,
        )
    val secret = SecretStruct(session, ByteArray(0), SECRET_VALUE.toByteArray(), "text/plain")
    val created = steps.attempt("CreateItem('$ITEM_LABEL')") { collection.CreateItem(properties, secret, true) }
    if (created != null && created.prompt.path != NO_OBJECT) {
        steps.add("  CreateItem wants a prompt: ${created.prompt.path}")
    }
    return created?.item?.path?.takeIf { it != NO_OBJECT }
}

private fun readItem(
    conn: DBusConnection,
    itemPath: String,
    session: DBusPath,
    steps: Steps,
) {
    val item = conn.getRemoteObject(SERVICE, itemPath, SecretItem::class.java)
    steps.attempt("GetSecret, value round-trips") { String(item.GetSecret(session).value) == SECRET_VALUE }
}

private fun deleteItem(
    conn: DBusConnection,
    itemPath: String,
    steps: Steps,
) {
    val item = conn.getRemoteObject(SERVICE, itemPath, SecretItem::class.java)
    steps.attempt("Delete $itemPath, prompt object") { item.Delete().path }
}
