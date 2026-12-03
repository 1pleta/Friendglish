import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.nio.file.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Properties
private class UpdatePrefs {
    private val file=Path.of(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"),"Friendglish","Compose","updates.properties")
    private val values=Properties()
    init {runCatching {Files.newInputStream(file).use {values.load(it)}}}
    fun get(key:String, fallback:String)=values.getProperty(key,fallback)
    fun put(key:String,value:String) {
        values.setProperty(key,value)
        Files.createDirectories(file.parent)
        val tmp=Files.createTempFile(file.parent,"updates-", ".tmp")
        try {
            Files.newOutputStream(tmp).use {values.store(it,null)}
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
        } finally {Files.deleteIfExists(tmp)}
    }
}

class Updates {
    private val prefs=UpdatePrefs()
    var automatic by mutableStateOf(prefs.get("automatic","true").toBoolean());private set
    var last by mutableStateOf(prefs.get("last","—"));private set
    var plan by mutableStateOf<UpdatePlan?>(null);private set
    var busy by mutableStateOf(false);private set
    var show by mutableStateOf(false)
    var status by mutableStateOf("")
    var full by mutableStateOf(false)
    var transferred by mutableLongStateOf(0)
    val root=installationRoot()
    val current=root?.let {runCatching {installedVersion(it)}.getOrNull()} ?: initialVersion
    fun automatic(value:Boolean){automatic=value;runCatching {prefs.put("automatic",value.toString())}.onFailure {status="Настройку не удалось сохранить"}}
    suspend fun check(manual:Boolean){
        if(busy || root==null)return
        busy=true;status="Проверяем…"
        try {
            val result=withContext(Dispatchers.IO){UpdateEngine(root).check()}
            full=false
            plan=result
            show=result!=null && (manual || prefs.get("later","")!=result.version)
            status=if(result==null)"Установлена актуальная версия" else "Доступно обновление "+result.version
        } catch(e:Exception){if(e is CancellationException)throw e;status=e.message?.takeIf {it.startsWith("Требуется полный") || it.startsWith("Подпись")} ?: "Не удалось проверить обновления. Можно продолжать офлайн."}
        finally{busy=false;last=LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));runCatching {prefs.put("last",last)}}
    }
    fun later(){runCatching {prefs.put("later",plan?.version.orEmpty())};show=false}
    suspend fun install(session:Session,quit:()->Unit){
        val offer=plan ?: return
        val directory=root ?: return
        if(busy)return
        busy=true;transferred=0;status="Загрузка и проверка"
        try{
            val tx=withContext(Dispatchers.IO){
                require(installedVersion(directory)==current)
                UpdateEngine(directory).stage(offer,full){transferred=it}
            }
            session.disk.save(session.p)
            val script=tx.resolve("install-update.ps1")
            Updates::class.java.getResourceAsStream("/install-update.ps1")!!.use {Files.write(script,byteArrayOf(0xef.toByte(),0xbb.toByte(),0xbf.toByte())+it.readBytes())}
            val process=ProcessBuilder("powershell.exe","-NoProfile","-STA","-WindowStyle","Hidden","-ExecutionPolicy","RemoteSigned","-File",script.toString())
            process.directory(tx.toFile())
            process.environment()["FG_OLD_PID"]=ProcessHandle.current().pid().toString()
            process.environment()["FG_INSTALL_ROOT"]=directory.toString()
            val helper=process.start()
            withTimeout(15000){
                while(!Files.exists(tx.resolve("armed"))){check(helper.isAlive){"Установщик не запустился"};delay(100)}
            }
            quit()
        }catch(e:Exception){status=if(e is AccessDeniedException)"Нет доступа к папке приложения. Перенесите portable в доступную папку." else "Установка остановлена: "+e.message;busy=false}
    }
}
@Composable fun UpdateSettings(s:Session){
    val u=s.updates
    val scope=rememberCoroutineScope()
    Tile {
        Text("Обновления · "+u.current)
        Text("Последняя проверка: "+u.last)
        Row {Checkbox(u.automatic,{u.automatic(it)});Text("Автоматическая проверка",Modifier.padding(10.dp))}
        Button(enabled=!u.busy && u.root!=null,onClick={scope.launch {u.check(true)}}){Text("Проверить обновления")}
        if(u.status.isNotBlank())Text(u.status)
        TextButton(onClick={java.awt.Desktop.getDesktop().browse(java.net.URI(projectUrl))}){Text("GitHub · Friendglish")}
    }
}
@Composable fun UpdateOffer(s:Session){
    val u=s.updates;val p=u.plan ?: return
    val scope=rememberCoroutineScope()
    if(u.show)AlertDialog(onDismissRequest={if(!u.busy)u.later()},shape=panelShape,
        title={Text(when(s.p.theme){"Garage"->"Доступен новый тюнинг";"Terminal"->"SYSTEM UPDATE AVAILABLE";else->"У твоего маленького друга есть обновление!"})},
        text={Column {
            if(s.p.theme=="Cozy")androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource("Puffy.png"),null,Modifier.height(60.dp))
            Text(u.current+" → "+p.version+" · "+(if(u.full)p.fullSize else p.bytes)+" байт")
            Text(p.notes);Text(u.status)
            if(!u.busy)Row {Checkbox(u.full,{u.full=it});Text("Полный пакет",Modifier.padding(10.dp))}
            if(u.busy)LinearProgressIndicator((u.transferred.toFloat()/(if(u.full)p.fullSize else p.bytes).coerceAtLeast(1)).coerceIn(0f,1f),Modifier.fillMaxWidth())
        }},
        confirmButton={Button(enabled=!u.busy,onClick={scope.launch {u.install(s,s.quit)}}){Text(when(s.p.theme){"Garage"->"Установить тюнинг";"Terminal"->"UPDATE";else->"Обновить"})}},
        dismissButton={TextButton(enabled=!u.busy,onClick={u.later()}){Text(if(s.p.theme=="Terminal")"LATER" else "Позже")}})
}
fun confirmUpdatedStartup(){
    val root=installationRoot() ?: return
    val ready=System.getenv("FG_UPDATE_READY")?.let {Path.of(it).normalize()} ?: return
    if(ready.fileName.toString()=="ready" && ready.parent.parent==root.parent && ready.parent.fileName.toString().matches(Regex("""\.friendglish-update-[0-9]+""")))
        Files.writeString(ready,"OK",StandardOpenOption.CREATE_NEW)
}



