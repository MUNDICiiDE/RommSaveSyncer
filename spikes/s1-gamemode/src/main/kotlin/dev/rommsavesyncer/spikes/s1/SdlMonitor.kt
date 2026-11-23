package dev.rommsavesyncer.spikes.s1

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sun.jna.Memory
import com.sun.jna.ptr.IntByReference
import kotlin.concurrent.thread
import kotlin.math.abs

private const val INIT_GAMEPAD = 0x2000
private const val EVENT_AXIS_MOTION = 0x650
private const val EVENT_BUTTON_DOWN = 0x651
private const val EVENT_BUTTON_UP = 0x652
private const val EVENT_ADDED = 0x653
private const val EVENT_REMOVED = 0x654

// SDL_Event is a 128-byte union; the gamepad events share this prefix layout.
private const val EVENT_BYTES = 128L
private const val OFFSET_WHICH = 16L
private const val OFFSET_CODE = 20L
private const val OFFSET_AXIS_VALUE = 24L
private const val BYTE_MASK = 0xFF
private const val AXIS_SLOTS = 8
private const val AXIS_LOG_STEP = 8_000
private const val POLL_MS = 8L
private const val MAX_EVENTS = 10
private const val BACKGROUND_HINT = "SDL_JOYSTICK_ALLOW_BACKGROUND_EVENTS"

private val BUTTON_NAMES =
    listOf(
        "A",
        "B",
        "X",
        "Y",
        "Back",
        "Guide",
        "Start",
        "LeftStick",
        "RightStick",
        "LeftShoulder",
        "RightShoulder",
        "DPadUp",
        "DPadDown",
        "DPadLeft",
        "DPadRight",
    )
private val AXIS_NAMES = listOf("LeftX", "LeftY", "RightX", "RightY", "TriggerL", "TriggerR")
private val TYPE_NAMES =
    listOf(
        "unknown",
        "standard",
        "xbox360",
        "xboxone",
        "ps3",
        "ps4",
        "ps5",
        "switch-pro",
        "joycon-left",
        "joycon-right",
        "joycon-pair",
        "gamecube",
    )

/** What the SDL3 panel shows; written from the SDL thread, read by Compose. */
class SdlState {
    var library by mutableStateOf("loading...")
    var init by mutableStateOf("not attempted")
    var gamepads by mutableStateOf<List<String>>(emptyList())
    var events by mutableStateOf<List<String>>(emptyList())

    fun record(event: String) {
        events = (events + event).takeLast(MAX_EVENTS)
    }
}

/** Loads SDL3, initialises the gamepad subsystem and polls events on one dedicated thread. */
class SdlMonitor(
    private val log: SpikeLog,
    private val onAction: (UiAction) -> Unit,
) {
    val state = SdlState()

    @Volatile private var running = true
    private val stick = StickMapper()
    private val opened = mutableSetOf<Int>()
    private val lastAxis = IntArray(AXIS_SLOTS)

    @Volatile private var worker: Thread? = null

    fun start() {
        worker = thread(name = "s1-sdl", isDaemon = true) { run() }
    }

    /** Asks the SDL thread to call SDL_Quit and waits up to [timeoutMs]; true if it finished. */
    fun stop(timeoutMs: Long): Boolean {
        running = false
        val thread = worker ?: return true
        thread.join(timeoutMs)
        return !thread.isAlive
    }

    private fun run() {
        val load = loadSdl3()
        val sdl = load.library
        state.library =
            if (sdl != null) {
                "loaded ${load.loadedFrom}, version ${formatSdlVersion(sdl.SDL_GetVersion())}"
            } else {
                "NOT loaded: ${load.errors.joinToString(" | ")}"
            }
        log.write("sdl", "library: ${state.library}")
        if (sdl != null && initGamepads(sdl)) {
            refreshGamepads(sdl)
            pollLoop(sdl)
        }
    }

    private fun initGamepads(sdl: Sdl3): Boolean {
        sdl.SDL_SetHint(BACKGROUND_HINT, "1")
        val ok = sdl.SDL_Init(INIT_GAMEPAD) != 0.toByte()
        state.init = if (ok) "SDL_Init(GAMEPAD) ok" else "SDL_Init(GAMEPAD) FAILED: ${sdl.SDL_GetError()}"
        log.write("sdl", state.init)
        return ok
    }

    private fun refreshGamepads(sdl: Sdl3) {
        val count = IntByReference()
        val ids = sdl.SDL_GetGamepads(count)
        val found = ids?.getIntArray(0, count.value)?.toList().orEmpty()
        sdl.SDL_free(ids)
        found.filter { opened.add(it) }.forEach { sdl.SDL_OpenGamepad(it) }
        state.gamepads = found.map { describeGamepad(sdl, it) }.ifEmpty { listOf("no gamepads connected") }
        log.write("sdl", "gamepads: ${state.gamepads.joinToString(" | ")}")
    }

    private fun describeGamepad(
        sdl: Sdl3,
        id: Int,
    ): String {
        val mappingPointer = sdl.SDL_GetGamepadMappingForID(id)
        val guid = mappingPointer?.getString(0)?.substringBefore(',') ?: "(no mapping)"
        sdl.SDL_free(mappingPointer)
        val type = TYPE_NAMES.getOrElse(sdl.SDL_GetGamepadTypeForID(id)) { "type?" }
        return "#$id ${sdl.SDL_GetGamepadNameForID(id)} guid=$guid type=$type"
    }

    private fun pollLoop(sdl: Sdl3) {
        val buffer = Memory(EVENT_BYTES)
        while (running) {
            while (sdl.SDL_PollEvent(buffer) != 0.toByte()) {
                handleEvent(sdl, buffer)
            }
            Thread.sleep(POLL_MS)
        }
        sdl.SDL_Quit()
    }

    private fun handleEvent(
        sdl: Sdl3,
        event: Memory,
    ) {
        when (val type = event.getInt(0)) {
            EVENT_BUTTON_DOWN, EVENT_BUTTON_UP -> {
                handleButton(event, type == EVENT_BUTTON_DOWN)
            }

            EVENT_AXIS_MOTION -> {
                handleAxis(event)
            }

            EVENT_ADDED, EVENT_REMOVED -> {
                publish("gamepad ${if (type == EVENT_ADDED) "added" else "removed"} #${event.getInt(OFFSET_WHICH)}")
                refreshGamepads(sdl)
            }
        }
    }

    private fun handleButton(
        event: Memory,
        down: Boolean,
    ) {
        val button = event.getByte(OFFSET_CODE).toInt() and BYTE_MASK
        val name = BUTTON_NAMES.getOrElse(button) { "button$button" }
        publish("button $name ${if (down) "down" else "up"} (pad #${event.getInt(OFFSET_WHICH)})")
        if (down) gamepadButtonAction(button)?.let(onAction)
    }

    private fun handleAxis(event: Memory) {
        val axis = event.getByte(OFFSET_CODE).toInt() and BYTE_MASK
        val value = event.getShort(OFFSET_AXIS_VALUE).toInt()
        // Axes report constantly; only note a change of at least AXIS_LOG_STEP.
        if (axis < AXIS_SLOTS && abs(value - lastAxis[axis]) >= AXIS_LOG_STEP) {
            lastAxis[axis] = value
            val name = AXIS_NAMES.getOrElse(axis) { "axis$axis" }
            publish("axis $name = $value (pad #${event.getInt(OFFSET_WHICH)})")
        }
        stick.onAxis(axis, value)?.let(onAction)
    }

    private fun publish(event: String) {
        state.record(event)
        log.write("sdl-event", event)
    }
}
