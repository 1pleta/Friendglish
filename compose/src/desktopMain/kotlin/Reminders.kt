import java.awt.SystemTray
import java.awt.TrayIcon
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

fun reminderPeriod(minutes: Int): Long =
    (minutes.takeIf { it in listOf(15, 30, 60, 120) } ?: 60) * 60_000L

internal suspend fun runReminders(
    period: Long,
    remaining: (Int) -> Unit,
    clock: () -> Long = { System.nanoTime() / 1_000_000L },
    sleep: suspend (Long) -> Unit = { delay(it) },
    dispatch: suspend () -> Unit
) {
    var deadline = clock() + period
    while (true) {
        val now = clock()
        if (now >= deadline) {
            deadline = now + period
            dispatch()
        }
        val left = (deadline - clock()).coerceAtLeast(1L)
        remaining(((left + 999) / 1000).toInt())
        sleep(minOf(1000L, left))
    }
}

internal object WindowsReminders {
    private val command by lazy {
        val script = checkNotNull(javaClass.getResourceAsStream("/remind.ps1")).bufferedReader().use { it.readText() }
        Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
    }

    private fun submit(text: String): String {
        val shell = Path.of(System.getenv("SystemRoot"),"System32","WindowsPowerShell","v1.0","powershell.exe")
        val builder = ProcessBuilder(shell.toString(), "-NoProfile", "-NonInteractive", "-EncodedCommand", command)
        builder.environment()["FRIENDGLISH_REMINDER_TEXT"] = text
        val process = try { builder.redirectError(ProcessBuilder.Redirect.DISCARD).start() } catch (_: java.io.IOException) { return "unavailable" }
        return try {
            if (!process.waitFor(12, TimeUnit.SECONDS)) "timeout"
            else process.inputStream.bufferedReader().use { it.readText().trim() }.ifEmpty { "unknown" }
        } finally { if(process.isAlive) process.destroyForcibly() }
    }

    fun deliver(message: String): String {
        val status = runCatching {
            val native = submit(message)
            if(native == "unavailable" && SystemTray.isSupported()) {
                val icon = SystemTray.getSystemTray().trayIcons.firstOrNull { it.toolTip == "Friendglish" }
                if(icon == null) "tray-unavailable" else {
                    icon.displayMessage("Friendglish",message,TrayIcon.MessageType.NONE)
                    "tray-submitted"
                }
            } else native
        }.getOrElse { "error-" + it.javaClass.simpleName }
        // Retain only the latest attempt, never the profile or lesson text.
        runCatching {
            val root=Path.of(System.getenv("LOCALAPPDATA"),"Friendglish","Compose")
            Files.writeString(root.resolve("last-reminder.log"),java.time.Instant.now().toString()+" "+status)
        }
        return status
    }
}
