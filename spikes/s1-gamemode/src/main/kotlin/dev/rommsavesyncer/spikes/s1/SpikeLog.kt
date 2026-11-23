package dev.rommsavesyncer.spikes.s1

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.APPEND
import java.nio.file.StandardOpenOption.CREATE
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

private val LINE_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSxxx")
private val FILE_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

fun nowStamp(): String = OffsetDateTime.now().format(LINE_STAMP)

/** Append-only log; `S1_LOG` (set by s1-wrap.sh) makes pre, emulator and post share one file. */
class SpikeLog(
    val file: Path,
) {
    fun write(
        tag: String,
        message: String,
    ) {
        val line = "${nowStamp()} [$tag] ${message.replace('\n', '|')}\n"
        synchronized(this) {
            Files.writeString(file, line, UTF_8, CREATE, APPEND)
        }
    }

    companion object {
        fun open(): SpikeLog {
            val configured = System.getenv("S1_LOG")?.let { Path.of(it) }
            val dir = Path.of(System.getProperty("user.home"), "rommsavesyncer-s1")
            val file = configured ?: dir.resolve("s1-${OffsetDateTime.now().format(FILE_STAMP)}.log")
            Files.createDirectories(file.toAbsolutePath().parent)
            return SpikeLog(file)
        }
    }
}
