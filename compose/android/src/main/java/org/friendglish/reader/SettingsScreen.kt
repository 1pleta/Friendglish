package org.friendglish.reader

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable internal fun SettingsScreen(prefs: Progress, updates: AndroidUpdates) {
    val context = LocalContext.current
    val enabled = prefs.remindersEnabled
    var allowed by remember { mutableStateOf(StudyReminders.allowed(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = StudyReminders.allowed(context)
    }
    val systemSettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        allowed = StudyReminders.allowed(context)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Внешний вид", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (theme in listOf("Cozy", "Garage", "Terminal"))
                FilterChip(prefs.text("theme","Cozy") == theme, { prefs.put("theme", theme) }, { Text(theme) })
        }
        HorizontalDivider()
        Text("Уведомления", style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth().toggleable(enabled, role = Role.Switch) { checked ->
            prefs.put("reminders.enabled", if (checked) "1" else "0")
            StudyReminders.schedule(context, prefs, reset = true)
            allowed = StudyReminders.allowed(context)
            if (checked && !allowed && Build.VERSION.SDK_INT >= 33)
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }, verticalAlignment = Alignment.CenterVertically) {
            Text("Напоминать о чтении", Modifier.weight(1f))
            Switch(enabled, onCheckedChange = null)
        }
        Text("Интервал напоминаний")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (minutes in reminderIntervals) FilterChip(prefs.reminderMinutes == minutes, {
                prefs.put("reminders.minutes", minutes.toString())
                StudyReminders.schedule(context, prefs, reset = true)
            }, { Text("$minutes мин") })
        }
        if (enabled && !allowed) {
            Text("Android блокирует уведомления Friendglish.")
            TextButton(onClick = {
                val intent = if (Build.VERSION.SDK_INT >= 26)
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
                systemSettings.launch(intent)
            }) { Text("Открыть настройки Android") }
        }
        HorizontalDivider()
        Text("Обновления", style = MaterialTheme.typography.titleLarge)
        Text("Текущая версия · " + updates.currentVersion)
        Text(updates.lastResult.ifEmpty { "Результат проверки пока недоступен" })
        Button(onClick = { updates.check(true) }) { Text("Проверить обновления") }
    }
}
