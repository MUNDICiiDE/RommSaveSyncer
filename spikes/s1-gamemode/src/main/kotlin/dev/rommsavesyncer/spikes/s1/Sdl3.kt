@file:Suppress("FunctionNaming", "FunctionName", "ktlint:standard:function-naming")

package dev.rommsavesyncer.spikes.s1

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference

/*
 * SDL3 C functions bound by JNA. C `bool` is returned as Byte, not Boolean: JNA would read a
 * Java boolean as a 4-byte int, but the C ABI only defines the low byte. SDL_JoystickID and
 * SDL_InitFlags are Uint32 and map to Int.
 */
interface SdlCore : Library {
    fun SDL_GetVersion(): Int

    fun SDL_Init(flags: Int): Byte

    fun SDL_Quit()

    fun SDL_GetError(): String?

    fun SDL_SetHint(
        name: String,
        value: String,
    ): Byte

    fun SDL_PollEvent(event: Pointer): Byte

    fun SDL_free(mem: Pointer?)
}

interface SdlGamepadApi : Library {
    fun SDL_GetGamepads(count: IntByReference): Pointer?

    fun SDL_GetGamepadNameForID(instanceId: Int): String?

    fun SDL_GetGamepadTypeForID(instanceId: Int): Int

    /** Returns a malloc'd "guid,name,mapping..." string (free with SDL_free), or null. */
    fun SDL_GetGamepadMappingForID(instanceId: Int): Pointer?

    fun SDL_OpenGamepad(instanceId: Int): Pointer?
}

interface Sdl3 :
    SdlCore,
    SdlGamepadApi

class SdlLoadResult(
    val library: Sdl3?,
    val loadedFrom: String?,
    val errors: List<String>,
)

/** Tries `S1_SDL3_PATH`, then the system `libSDL3.so.0` and `libSDL3.so`; keeps every error. */
fun loadSdl3(): SdlLoadResult {
    val candidates = listOfNotNull(System.getenv("S1_SDL3_PATH"), "libSDL3.so.0", "libSDL3.so")
    val errors = mutableListOf<String>()
    for (name in candidates) {
        try {
            return SdlLoadResult(Native.load(name, Sdl3::class.java), name, errors)
        } catch (e: UnsatisfiedLinkError) {
            errors += "$name: ${e.message}"
        }
    }
    return SdlLoadResult(null, null, errors)
}

private const val VERSION_MAJOR_UNIT = 1_000_000
private const val VERSION_MINOR_UNIT = 1_000

/** SDL_GetVersion packs major*1000000 + minor*1000 + micro. */
fun formatSdlVersion(packed: Int): String =
    "${packed / VERSION_MAJOR_UNIT}.${packed / VERSION_MINOR_UNIT % VERSION_MINOR_UNIT}.${packed % VERSION_MINOR_UNIT}"
