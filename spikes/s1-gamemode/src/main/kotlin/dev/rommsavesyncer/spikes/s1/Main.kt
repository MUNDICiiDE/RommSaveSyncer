package dev.rommsavesyncer.spikes.s1

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.lang.management.ManagementFactory
import kotlin.system.exitProcess

private const val USAGE_EXIT_CODE = 2
private const val WINDOW_DEBOUNCE_MS = 300L

private fun uptimeMs(): Long = System.currentTimeMillis() - ManagementFactory.getRuntimeMXBean().startTime

fun main(args: Array<String>) {
    val spikeArgs = parseArgs(args)
    if (spikeArgs == null) {
        System.err.println(USAGE)
        exitProcess(USAGE_EXIT_CODE)
    }
    val log = SpikeLog.open()
    log.write("lifecycle", "start phase=${spikeArgs.phase} emulator=${spikeArgs.emulatorCommand} log=${log.file}")
    val secrets = SecretServiceProbe(log)
    val model = SpikeModel(spikeArgs, log, secrets)
    val sdl = SdlMonitor(log, model::onAction).also { it.start() }
    if (spikeArgs.phase != Phase.DUMMY) secrets.refresh()

    environmentLines().forEach { log.write("env", it) }
    application(exitProcessOnExit = false) {
        LaunchedEffect(model.exitRequested) {
            if (model.exitRequested) exitApplication()
        }
        Window(
            onCloseRequest = ::exitApplication,
            title = "RommSaveSyncer S1 spike",
            state = rememberWindowState(placement = WindowPlacement.Fullscreen),
            undecorated = true,
            onPreviewKeyEvent = model::onKey,
        ) {
            FocusLogging(window, model)
            WindowLogging(window, log)
            SpikeScreen(model, window, sdl.state, secrets.state)
        }
    }

    finishProcess(0, log, sdl, uptimeMs())
}

/** Logs the window lines once the window attaches and after every size or focus change settles. */
@Composable
private fun WindowLogging(
    window: java.awt.Window,
    log: SpikeLog,
) {
    val info = LocalWindowInfo.current
    LaunchedEffect(info) {
        snapshotFlow { info.containerSize to info.isWindowFocused }.collectLatest { (size, focused) ->
            delay(WINDOW_DEBOUNCE_MS)
            windowLines(window, "${size.width}x${size.height}", focused).forEach { log.write("window", it) }
        }
    }
}

private fun other(event: WindowEvent): String = event.oppositeWindow?.javaClass?.simpleName ?: "none"

/** Logs every focus change seen by AWT and by Compose, with timestamps (the answer to question 1). */
@Composable
private fun FocusLogging(
    window: java.awt.Window,
    model: SpikeModel,
) {
    val info = LocalWindowInfo.current
    DisposableEffect(window) {
        val listener =
            object : WindowAdapter() {
                override fun windowGainedFocus(e: WindowEvent) = model.logFocus("AWT focus GAINED other=${other(e)}")

                override fun windowLostFocus(e: WindowEvent) = model.logFocus("AWT focus LOST other=${other(e)}")

                override fun windowActivated(e: WindowEvent) = model.logFocus("AWT window activated")

                override fun windowDeactivated(e: WindowEvent) = model.logFocus("AWT window deactivated")
            }
        window.addWindowListener(listener)
        window.addWindowFocusListener(listener)
        model.logFocus("window attached, ${uptimeMs()} ms after JVM start, isFocused=${window.isFocused}")
        onDispose {
            window.removeWindowListener(listener)
            window.removeWindowFocusListener(listener)
        }
    }
    LaunchedEffect(info) {
        snapshotFlow { info.isWindowFocused }.collect { model.logFocus("Compose isWindowFocused=$it") }
    }
}
