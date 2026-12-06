import androidx.compose.runtime.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.*
import java.awt.SystemTray
import kotlinx.coroutines.*

object ReminderWindowProbe {
    @JvmStatic fun main(args: Array<String>) = application(exitProcessOnExit = false) {
        var visible by remember { mutableStateOf(true) }
        val tray = SystemTray.isSupported()
        if (tray) Tray(painterResource("Puffy.png"), tooltip = "Friendglish")
        Window(onCloseRequest = { visible = false }, visible = visible, title = "Friendglish reminder test") {}
        LaunchedEffect(Unit) {
            try {
                runReminders(1500, {}) {
                    val status = withContext(Dispatchers.IO) { WindowsReminders.deliver("Friendglish reminder test") }
                    println("windowVisible=$visible traySupported=$tray delivery=$status")
                    if (visible) visible = false else exitApplication()
                }
            } finally { exitApplication() }
        }
    }
}
