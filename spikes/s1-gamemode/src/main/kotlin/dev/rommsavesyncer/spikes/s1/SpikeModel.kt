package dev.rommsavesyncer.spikes.s1

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

private const val NO_CHOICE = "none"
private const val MAX_FOCUS_EVENTS = 12

/** UI state and input handling shared by the prompt screen and the dummy emulator screen. */
class SpikeModel(
    val args: SpikeArgs,
    private val log: SpikeLog,
    private val secrets: SecretServiceProbe,
) {
    var selected by mutableStateOf(Control.KEEP_LOCAL)
        private set
    var choice by mutableStateOf(NO_CHOICE)
        private set
    var focusEvents by mutableStateOf<List<String>>(emptyList())
        private set
    var exitRequested by mutableStateOf(false)
        private set

    fun logFocus(event: String) {
        log.write("focus", event)
        focusEvents = (focusEvents + "${nowStamp().substring(TIME_START)} $event").takeLast(MAX_FOCUS_EVENTS)
    }

    fun onKey(event: KeyEvent): Boolean {
        val action = if (event.type == KeyEventType.KeyDown) keyAction(event.key) else null
        action?.let(::onAction)
        return action != null
    }

    fun onAction(action: UiAction) {
        log.write("input", "action=$action selected=$selected")
        when {
            args.phase == Phase.DUMMY -> {
                if (action == UiAction.ACTIVATE || action == UiAction.BACK) requestExit("dummy closed")
            }

            action == UiAction.BACK -> {
                choice = NO_CHOICE
                selected = Control.KEEP_LOCAL
            }

            action == UiAction.ACTIVATE -> {
                activate(selected)
            }

            else -> {
                selected = move(selected, action)
            }
        }
    }

    /** Mouse click: selects and activates in one step. */
    fun onClick(control: Control) {
        selected = control
        activate(control)
    }

    fun requestExit(reason: String) {
        log.write("lifecycle", "exit requested: $reason, choice=$choice")
        exitRequested = true
    }

    private fun activate(control: Control) {
        when (control) {
            Control.KEEP_LOCAL -> choice = "Keep local"
            Control.USE_ROMM -> choice = "Use RomM"
            Control.CONTINUE -> requestExit("Continue pressed")
            Control.SECRET_TEST -> secrets.testWriteReadDelete()
            Control.SECRET_UNLOCK -> secrets.tryUnlock()
        }
        log.write("input", "activated $control, choice=$choice")
    }

    private companion object {
        /** Skips "yyyy-MM-dd'T'" so the on-screen focus log is just the time. */
        const val TIME_START = 11
    }
}
