package org.friendglish.reader

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

internal val reminderIntervals = listOf(15, 30, 60, 120)
internal val Progress.remindersEnabled get() = text("reminders.enabled") == "1"
internal val Progress.reminderMinutes get() = text("reminders.minutes").toIntOrNull()?.takeIf { it in reminderIntervals } ?: 60

class StudyReminders : BroadcastReceiver() {
    companion object {
        const val OPEN = "org.friendglish.reader.OPEN_READING"
        private const val TICK = "org.friendglish.reader.REMINDER"
        private const val CHANNEL = "reading-reminders"
        private const val ID = 803
        internal var readingAppVisible = false

        fun allowed(context: Context): Boolean {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL, "Напоминания о чтении", NotificationManager.IMPORTANCE_HIGH))
                if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return false
            }
            return (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
                NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

        internal fun schedule(context: Context, prefs: Progress, reset: Boolean = false) {
            val manager = context.getSystemService(AlarmManager::class.java)
            val intent = Intent(context, StudyReminders::class.java).setAction(TICK)
            val existing = PendingIntent.getBroadcast(context, ID, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (!prefs.remindersEnabled) {
                existing?.let { manager.cancel(it); it.cancel() }
                context.getSystemService(NotificationManager::class.java).cancel(ID)
                return
            }
            if (existing != null && !reset) return
            val token = PendingIntent.getBroadcast(context, ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val period = prefs.reminderMinutes * 60_000L
            manager.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + period, period, token)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val prefs = Progress(context)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> schedule(context, prefs, reset = true)
            TICK -> {
                if (!prefs.remindersEnabled || readingAppVisible || !allowed(context)) return
                val open = Intent(context, ReaderActivity::class.java).setAction(OPEN)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val tap = PendingIntent.getActivity(context, ID, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val message = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.reminder_icon).setContentTitle("Пора вернуться к чтению")
                    .setContentText("Продолжить занятие в Friendglish").setAutoCancel(true)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setDefaults(NotificationCompat.DEFAULT_ALL).setOnlyAlertOnce(true).setContentIntent(tap).build()
                try { context.getSystemService(NotificationManager::class.java).notify(ID, message) }
                catch (_: SecurityException) { /* Permission was revoked after the check. */ }
            }
        }
    }
}
