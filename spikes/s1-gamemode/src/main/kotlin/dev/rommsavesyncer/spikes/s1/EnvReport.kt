package dev.rommsavesyncer.spikes.s1

import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import java.awt.Window

private const val MAX_VALUE_CHARS = 100

private val WATCHED =
    listOf(
        "XDG_CURRENT_DESKTOP",
        "XDG_SESSION_TYPE",
        "XDG_SESSION_DESKTOP",
        "DISPLAY",
        "WAYLAND_DISPLAY",
        "DBUS_SESSION_BUS_ADDRESS",
        "SteamGameId",
        "SteamAppId",
        "SteamEnv",
        "GAMESCOPE_WAYLAND_DISPLAY",
        // Steam sets these for native games and can poison host libraries.
        "LD_LIBRARY_PATH",
        "LD_PRELOAD",
        "SDL_GAMECONTROLLERCONFIG",
        // Steam hides the real pad behind its virtual one with these (Q2).
        "SDL_GAMECONTROLLER_IGNORE_DEVICES",
        "SDL_GAMECONTROLLER_IGNORE_DEVICES_EXCEPT",
        "SteamDeck",
        "S1_EXIT",
    )

private fun describe(
    name: String,
    value: String?,
): String = if (value == null) "$name: absent" else "$name=${value.take(MAX_VALUE_CHARS)}"

fun environmentLines(env: Map<String, String> = System.getenv()): List<String> {
    val compat = env.keys.filter { it.startsWith("STEAM_COMPAT_") }.sorted()
    val jvm = "java ${System.getProperty("java.version")} on ${System.getProperty("os.name")}"
    return WATCHED.map { describe(it, env[it]) } +
        compat.map { describe(it, env[it]) }.ifEmpty { listOf("STEAM_COMPAT_*: absent") } +
        "$jvm, headless=${GraphicsEnvironment.isHeadless()}"
}

fun windowLines(
    window: Window,
    composeSize: String,
    composeFocused: Boolean,
): List<String> {
    val screen = Toolkit.getDefaultToolkit().screenSize
    return listOf(
        "AWT window ${window.width}x${window.height} at ${window.x},${window.y}",
        "Compose container $composeSize",
        "screen ${screen.width}x${screen.height}",
        "AWT window.isFocused=${window.isFocused} isActive=${window.isActive}",
        "Compose isWindowFocused=$composeFocused",
    )
}
