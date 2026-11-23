package dev.rommsavesyncer.spikes.s1

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.awt.Window

private const val DUMMY_SECONDS = 20
private const val WINDOW_REFRESH_MS = 500L
private const val SECOND_MS = 1_000L
private const val SECRET_PANEL_LINES = 14
private const val LINE_WRAP_LIMIT = 3

private val Background = Color(0xFF101418)
private val Surface = Color(0xFF1C242C)
private val Selected = Color(0xFFFFC107)
private val Idle = Color(0xFF3A4652)
private val DummyBackground = Color(0xFF5A1010)

@Composable
fun SpikeScreen(
    model: SpikeModel,
    window: Window,
    sdl: SdlState,
    secrets: SecretState,
) {
    val dummy = model.args.phase == Phase.DUMMY
    // The dummy emulator closes on a click anywhere; the prompt screen has its own clickable buttons.
    val clickToClose = if (dummy) Modifier.clickable { model.onAction(UiAction.ACTIVATE) } else Modifier
    Row(
        Modifier
            .fillMaxSize()
            .background(if (dummy) DummyBackground else Background)
            .then(clickToClose)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (dummy) DummyPanel(model) else PromptPanel(model)
            Panel(
                "Secret Service" + if (secrets.busy) " (working...)" else "",
                secrets.status + secrets.actions,
                maxLines = SECRET_PANEL_LINES,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Panel("SDL3", listOf(sdl.library, sdl.init) + sdl.gamepads + "last events:" + sdl.events)
            Panel("Focus log (AWT + Compose)", model.focusEvents)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WindowPanel(window)
            Panel("Environment", environmentLines())
        }
    }
}

@Composable
private fun PromptPanel(model: SpikeModel) {
    Panel(
        "S1 spike, phase ${model.args.phase.name.lowercase()}",
        listOf(
            "Save conflict (mimic): Pokemon Emerald.srm",
            "emulator command: ${model.args.emulatorCommand.joinToString(" ").ifEmpty { "(none given)" }}",
            "chosen: ${model.choice}",
            "D-pad/stick move, A activates, B backs out",
        ),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PromptButton("Keep local", model.selected == Control.KEEP_LOCAL) { model.onClick(Control.KEEP_LOCAL) }
        PromptButton("Use RomM", model.selected == Control.USE_ROMM) { model.onClick(Control.USE_ROMM) }
    }
    PromptButton("Continue", model.selected == Control.CONTINUE) { model.onClick(Control.CONTINUE) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PromptButton("Test write/read/delete", model.selected == Control.SECRET_TEST) {
            model.onClick(Control.SECRET_TEST)
        }
        PromptButton("Try unlock", model.selected == Control.SECRET_UNLOCK) { model.onClick(Control.SECRET_UNLOCK) }
    }
}

@Composable
private fun DummyPanel(model: SpikeModel) {
    var remaining by remember { mutableIntStateOf(DUMMY_SECONDS) }
    LaunchedEffect(Unit) {
        while (remaining > 0) {
            delay(SECOND_MS)
            remaining--
        }
        model.requestExit("dummy emulator timeout")
    }
    Panel(
        "DUMMY EMULATOR (phase dummy)",
        listOf("closes in $remaining s, or press Esc / A / B / click", "if you see this, focus went to the emulator"),
    )
}

@Composable
private fun WindowPanel(window: Window) {
    val info = LocalWindowInfo.current
    val lines by produceState(emptyList<String>(), info) {
        while (true) {
            val size = info.containerSize
            value = windowLines(window, "${size.width}x${size.height}", info.isWindowFocused)
            delay(WINDOW_REFRESH_MS)
        }
    }
    Panel("Window", lines)
}

@Composable
private fun Panel(
    title: String,
    lines: List<String>,
    maxLines: Int = Int.MAX_VALUE,
) {
    Column(Modifier.background(Surface).padding(8.dp)) {
        BasicText(title, style = TextStyle(color = Selected, fontSize = 13.sp, fontWeight = FontWeight.Bold))
        val style = TextStyle(color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        // Over the cap, show the newest lines; the log keeps everything.
        val hidden = lines.size - maxLines
        if (hidden > 0) BasicText("... $hidden earlier lines only in the log", style = style)
        lines.takeLast(maxLines).forEach { BasicText(it, style = style, maxLines = LINE_WRAP_LIMIT) }
    }
}

@Composable
private fun PromptButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .background(Surface)
            .border(if (selected) 4.dp else 1.dp, if (selected) Selected else Idle)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = TextStyle(color = Color.White, fontSize = 18.sp))
    }
}
