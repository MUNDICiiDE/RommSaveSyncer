@file:Suppress("FunctionNaming", "FunctionName", "ktlint:standard:function-naming")

package dev.rommsavesyncer.spikes.s1

import com.sun.jna.Library
import com.sun.jna.Native
import kotlin.system.exitProcess

private const val SDL_QUIT_TIMEOUT_MS = 500L

/** libc `_exit`: ends the process without atexit handlers or C destructors. */
interface LibC : Library {
    fun _exit(status: Int)
}

/**
 * Compose's own `exitProcess` runs C destructors, and libGLX's destructor can deadlock in libX11
 * (about 1 launch in 20 under Xwayland). The default therefore ends with `_exit`;
 * `S1_EXIT=normal` restores `exitProcess` so the device can show whether the normal path hangs too.
 */
@Suppress("TooGenericExceptionCaught")
fun finishProcess(
    code: Int,
    log: SpikeLog,
    sdl: SdlMonitor,
    uptimeMs: Long,
) {
    val normal = System.getenv("S1_EXIT") == "normal"
    val mode = if (normal) "normal (exitProcess)" else "_exit (libc)"
    log.write("lifecycle", "exit $code after $uptimeMs ms, mode=$mode")
    val sdlDone = sdl.stop(SDL_QUIT_TIMEOUT_MS)
    log.write("lifecycle", "SDL_Quit ${if (sdlDone) "done" else "skipped, no answer within $SDL_QUIT_TIMEOUT_MS ms"}")
    if (normal) exitProcess(code)
    try {
        Native.load("c", LibC::class.java)._exit(code)
    } catch (e: Throwable) {
        log.write("lifecycle", "_exit unavailable, falling back to halt: ${e.stackTraceToString()}")
        Runtime.getRuntime().halt(code)
    }
}
