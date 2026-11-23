@file:Suppress("FunctionNaming", "FunctionName", "ktlint:standard:function-naming")

package dev.rommsavesyncer.spikes.s1

import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.Struct
import org.freedesktop.dbus.Tuple
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.annotations.Position
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.Variant

/*
 * Minimal dbus-java bindings for org.freedesktop.Secret.* (only what the spike calls).
 * Method names must match the D-Bus names exactly, hence the PascalCase.
 * Multi-value returns are Tuple subclasses, structs are Struct subclasses; @Position gives the order.
 */

class OpenSessionResult(
    @field:Position(0) @JvmField val output: Variant<*>,
    @field:Position(1) @JvmField val result: DBusPath,
) : Tuple()

class UnlockResult(
    @field:Position(0) @JvmField val unlocked: List<@JvmSuppressWildcards DBusPath>,
    @field:Position(1) @JvmField val prompt: DBusPath,
) : Tuple()

class CreateItemResult(
    @field:Position(0) @JvmField val item: DBusPath,
    @field:Position(1) @JvmField val prompt: DBusPath,
) : Tuple()

/** The Secret Service `(oayays)` struct: session, parameters, value, content type. */
@Suppress("MagicNumber")
class SecretStruct(
    @field:Position(0) @JvmField val session: DBusPath,
    @field:Position(1) @JvmField val parameters: ByteArray,
    @field:Position(2) @JvmField val value: ByteArray,
    @field:Position(3) @JvmField val contentType: String,
) : Struct()

@DBusInterfaceName("org.freedesktop.Secret.Service")
interface SecretService : DBusInterface {
    fun OpenSession(
        algorithm: String,
        input: Variant<*>,
    ): OpenSessionResult

    fun Unlock(objects: Array<DBusPath>): UnlockResult

    fun ReadAlias(name: String): DBusPath
}

@DBusInterfaceName("org.freedesktop.Secret.Collection")
interface SecretCollection : DBusInterface {
    fun CreateItem(
        properties: Map<String, @JvmSuppressWildcards Variant<*>>,
        secret: SecretStruct,
        replace: Boolean,
    ): CreateItemResult
}

@DBusInterfaceName("org.freedesktop.Secret.Item")
interface SecretItem : DBusInterface {
    fun Delete(): DBusPath

    fun GetSecret(session: DBusPath): SecretStruct
}

@DBusInterfaceName("org.freedesktop.Secret.Prompt")
interface SecretPrompt : DBusInterface {
    fun Prompt(windowId: String)

    /**
     * Signal `Completed(b dismissed, v result)`. dbus-java builds it reflectively with a public
     * constructor `(String path, <args matching the signature>)`, so the types are non-null.
     */
    class Completed(
        path: String,
        @JvmField val dismissed: Boolean,
        @JvmField val result: Variant<*>,
    ) : DBusSignal(path, dismissed, result)
}
