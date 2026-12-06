package org.friendglish.reader

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private const val releases = "https://github.com/1pleta/Friendglish/releases"
private const val apkLimit = 128L * 1024 * 1024
private val hosts = setOf("github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")

private fun <T> fetch(address: String, read: (InputStream) -> T): T {
    var url = URL(address)
    repeat(6) {
        require(url.protocol == "https" && url.host in hosts && url.userInfo == null && url.port in listOf(-1,443))
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 7000
            connection.readTimeout = 20000
            when (connection.responseCode) {
                200 -> return connection.inputStream.use(read)
                in 300..399 -> url = URL(url, requireNotNull(connection.getHeaderField("Location")))
                else -> error("Метаданные или файл релиза недоступны")
            }
        } finally { connection.disconnect() }
    }
    error("Слишком много перенаправлений")
}

internal data class AndroidRelease(val version: String, val code: Long, val notes: String, val size: Long, val hash: String) {
    fun verifyDownload(bytes: Long, digest: String) {
        require(bytes == size && digest == hash) { "Не совпадает SHA-256 или размер APK" }
    }
    fun verifyPackage(name: String, versionName: String?, versionCode: Long, signing: Set<String>,
                      installedName: String, installedCode: Long, installedSigning: Set<String>) {
        require(name == installedName && versionCode == code && code > installedCode && versionName == version) {
            "Неверный пакет или версия"
        }
        require(signing.isNotEmpty() && signing == installedSigning) { "Не совпадает подпись APK" }
    }

    companion object {
        fun latest(): AndroidRelease = fetch("$releases/latest/download/android-update.json") { input ->
            val data = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                require(data.size() + n <= 65536)
                data.write(buffer, 0, n)
            }
            val json = JSONObject(data.toString("UTF-8").removePrefix("\uFEFF"))
            AndroidRelease(json.getString("version"), json.getLong("versionCode"), json.getString("notes"),
                json.getLong("size"), json.getString("sha256")).also {
                require(it.version.matches(Regex("""[0-9]{1,6}(\.[0-9]{1,6}){2,3}""")) && it.code > 0 &&
                    it.size in 1..apkLimit && it.hash.matches(Regex("[0-9a-f]{64}")))
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun PackageInfo.code() = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()

@Suppress("DEPRECATION")
private fun PackageInfo.certificates() =
    (if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else signatures)
        .orEmpty().map { it.toCharsString() }.toSet()

internal class AndroidUpdates(app: Application) : AndroidViewModel(app) {
    private val context = app.applicationContext
    private val pm = context.packageManager
    @Suppress("DEPRECATION")
    private val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    private val installed = pm.getPackageInfo(context.packageName, flags)
    val currentVersion: String get() = installed.versionName.orEmpty()
    private val history = context.getSharedPreferences("update-status", Context.MODE_PRIVATE)
    var lastResult by mutableStateOf(history.getString("last", "").orEmpty()); private set
    private fun record(result: String) {
        lastResult = result
        history.edit().putString("last", result).apply()
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false
    private var busy by mutableStateOf(false)
    private var manual = false
    var visible by mutableStateOf(false); private set
    var release by mutableStateOf<AndroidRelease?>(null); private set
    var status by mutableStateOf(""); private set
    var percent by mutableIntStateOf(-1); private set
    private var ready by mutableStateOf<File?>(null)
    val canInstall get() = ready != null
    val canDownload get() = !busy && release != null && !canInstall

    fun checkAtStartup() { if (!started) { started = true; check(false) } }
    fun check(show: Boolean) {
        manual = manual || show
        if (show) visible = true
        if (busy) return
        if (ready?.isFile == true) return
        busy = true
        release = null
        status = "Проверяем обновления…"
        scope.launch {
            try {
                val next = withContext(Dispatchers.IO) { AndroidRelease.latest() }
                if (next.code > installed.code()) { release = next; visible = true; status = "" }
                else status = "Установлена актуальная версия."
                record(if (release != null) "Доступна версия " + next.version else status)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                status = "Не удалось проверить обновления. Чтение доступно без интернета."
                record("Последняя проверка не удалась.")
                visible = manual
            } finally { busy = false; manual = false }
        }
    }
    fun dismiss() { visible = false; manual = false }

    fun download() {
        val next = release ?: return
        if (busy) return
        busy = true
        percent = 0
        status = "Загрузка APK"
        scope.launch {
            try {
                ready = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                    // Remove abandoned downloads after a day; a system installer can still be reading a recent file.
                    dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.delete() }
                    val file = File.createTempFile("friendglish-", ".apk", dir)
                    try {
                        val digest = MessageDigest.getInstance("SHA-256")
                        var count = 0L
                        var reported = -1
                        val job = currentCoroutineContext()
                        fetch("$releases/download/v${next.version}/Friendglish-android.apk") { input ->
                            file.outputStream().use { output ->
                                val buf = ByteArray(65536)
                                while (true) {
                                    job.ensureActive()
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    count += n
                                    require(count <= next.size)
                                    digest.update(buf, 0, n)
                                    output.write(buf, 0, n)
                                    val value = (100 * count / next.size).toInt()
                                    if (value != reported) { reported = value; scope.launch { percent = value } }
                                }
                            }
                        }
                        val hash = digest.digest().joinToString("") { "%02x".format(it) }
                        next.verifyDownload(count, hash)
                        val archive = requireNotNull(pm.getPackageArchiveInfo(file.path, flags)) { "Некорректный APK" }
                        next.verifyPackage(archive.packageName, archive.versionName, archive.code(), archive.certificates(),
                            context.packageName, installed.code(), installed.certificates())
                        file
                    } catch (e: Exception) { file.delete(); throw e }
                }
                status = "APK проверен. Подтвердите установку в Android."
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                status = "Обновление не установлено. " + (e.localizedMessage ?: "Ошибка загрузки")
            } finally { busy = false; percent = -1 }
        }
    }
    fun install(activity: Context) {
        val file = ready ?: return
        try {
            if (!file.isFile) { ready = null; status = "Загрузите APK повторно."; return }
            if (Build.VERSION.SDK_INT >= 26 && !pm.canRequestPackageInstalls()) {
                status = "Разрешите установку из Friendglish, вернитесь и нажмите «Установить»."
                activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)))
                return
            }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", file)
            activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (e: Exception) { status = "Установщик Android недоступен." }
    }
    override fun onCleared() { scope.cancel() }
}

@Composable internal fun AndroidUpdateDialog(updates: AndroidUpdates) {
    if (!updates.visible) return
    val context = LocalContext.current
    AlertDialog(onDismissRequest = updates::dismiss, title = { Text(updates.release?.let { "Обновление " + it.version } ?: "Обновления") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            updates.release?.let { Text(it.notes) }
            Text(updates.status)
            if (updates.percent >= 0) { LinearProgressIndicator(progress = { updates.percent / 100f }); Text("${updates.percent}%") }
        } }, confirmButton = {
            if (updates.canInstall) TextButton(onClick = { updates.install(context) }) { Text("Установить") }
            else if (updates.canDownload) TextButton(onClick = updates::download) { Text("Загрузить APK") }
        }, dismissButton = { TextButton(onClick = updates::dismiss) { Text("Закрыть") } })
}
