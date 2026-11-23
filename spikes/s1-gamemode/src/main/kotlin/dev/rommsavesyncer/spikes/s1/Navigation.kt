package dev.rommsavesyncer.spikes.s1

import androidx.compose.ui.input.key.Key
import kotlin.math.abs

/** Everything controller, keyboard and mouse input is reduced to. */
enum class UiAction { UP, DOWN, LEFT, RIGHT, ACTIVATE, BACK }

enum class Control { KEEP_LOCAL, USE_ROMM, CONTINUE, SECRET_TEST, SECRET_UNLOCK }

private val LAYOUT: List<List<Control>> =
    listOf(
        listOf(Control.KEEP_LOCAL, Control.USE_ROMM),
        listOf(Control.CONTINUE),
        listOf(Control.SECRET_TEST, Control.SECRET_UNLOCK),
    )

/** Moves the selection one step on the button grid; it clamps at the edges. */
fun move(
    current: Control,
    action: UiAction,
): Control {
    val row = LAYOUT.indexOfFirst { current in it }
    val col = LAYOUT[row].indexOf(current)
    val (newRow, newCol) =
        when (action) {
            UiAction.UP -> (row - 1).coerceAtLeast(0) to col
            UiAction.DOWN -> (row + 1).coerceAtMost(LAYOUT.lastIndex) to col
            UiAction.LEFT -> row to (col - 1).coerceAtLeast(0)
            UiAction.RIGHT -> row to (col + 1).coerceAtMost(LAYOUT[row].lastIndex)
            else -> row to col
        }
    return LAYOUT[newRow].let { it[newCol.coerceAtMost(it.lastIndex)] }
}

fun keyAction(key: Key): UiAction? =
    when (key) {
        Key.DirectionUp -> UiAction.UP
        Key.DirectionDown -> UiAction.DOWN
        Key.DirectionLeft -> UiAction.LEFT
        Key.DirectionRight -> UiAction.RIGHT
        Key.Enter, Key.NumPadEnter -> UiAction.ACTIVATE
        Key.Escape -> UiAction.BACK
        else -> null
    }

private const val BUTTON_SOUTH = 0
private const val BUTTON_EAST = 1
private const val BUTTON_DPAD_UP = 11
private const val BUTTON_DPAD_DOWN = 12
private const val BUTTON_DPAD_LEFT = 13
private const val BUTTON_DPAD_RIGHT = 14

fun gamepadButtonAction(button: Int): UiAction? =
    when (button) {
        BUTTON_SOUTH -> UiAction.ACTIVATE
        BUTTON_EAST -> UiAction.BACK
        BUTTON_DPAD_UP -> UiAction.UP
        BUTTON_DPAD_DOWN -> UiAction.DOWN
        BUTTON_DPAD_LEFT -> UiAction.LEFT
        BUTTON_DPAD_RIGHT -> UiAction.RIGHT
        else -> null
    }

private const val AXIS_LEFT_X = 0
private const val AXIS_LEFT_Y = 1
private const val STICK_PRESS = 16_000
private const val STICK_RELEASE = 8_000

/** Turns left-stick motion into one UiAction per push; the stick must return near centre to repeat. */
class StickMapper {
    private val horizontal = Latch()
    private val vertical = Latch()

    fun onAxis(
        axis: Int,
        value: Int,
    ): UiAction? =
        when (axis) {
            AXIS_LEFT_X -> pick(horizontal.update(value), UiAction.LEFT, UiAction.RIGHT)
            AXIS_LEFT_Y -> pick(vertical.update(value), UiAction.UP, UiAction.DOWN)
            else -> null
        }

    private fun pick(
        edge: Int,
        negative: UiAction,
        positive: UiAction,
    ): UiAction? =
        when {
            edge < 0 -> negative
            edge > 0 -> positive
            else -> null
        }

    private class Latch {
        private var direction = 0

        /** Returns -1 or 1 on the moment the stick crosses the press threshold, otherwise 0. */
        fun update(value: Int): Int {
            val next =
                when {
                    value <= -STICK_PRESS -> -1
                    value >= STICK_PRESS -> 1
                    abs(value) < STICK_RELEASE -> 0
                    else -> direction
                }
            val edge = if (next != direction) next else 0
            direction = next
            return edge
        }
    }
}
