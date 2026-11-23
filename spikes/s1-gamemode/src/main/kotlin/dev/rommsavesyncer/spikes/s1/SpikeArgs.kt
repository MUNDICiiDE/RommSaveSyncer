package dev.rommsavesyncer.spikes.s1

enum class Phase { PRE, POST, DUMMY }

/** [emulatorCommand] is what follows `--`; it is only displayed, the wrapper script runs it. */
data class SpikeArgs(
    val phase: Phase,
    val emulatorCommand: List<String>,
)

const val USAGE = "usage: s1-gamemode --phase pre|post|dummy [-- <emulator command...>]"

fun parseArgs(args: Array<String>): SpikeArgs? {
    val separator = args.indexOf("--")
    val own = if (separator >= 0) args.take(separator) else args.toList()
    val emulator = if (separator >= 0) args.drop(separator + 1) else emptyList()
    val flagIndex = own.indexOf("--phase")
    val phase =
        own.getOrNull(flagIndex + 1)?.let { value ->
            Phase.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
        }
    return if (flagIndex >= 0 && phase != null) SpikeArgs(phase, emulator) else null
}
