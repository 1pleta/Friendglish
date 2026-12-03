import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.*
import java.nio.file.Paths
import java.time.LocalDate
import java.awt.SystemTray

class Session(val disk:Disk, initial:Profile) {
    val updates by lazy {Updates()}
    var quit:()->Unit={}
    var p by mutableStateOf(initial); private set
    var remainingSeconds by mutableIntStateOf(initial.reminderMinutes*60)
    var page by mutableStateOf("Home")
    var notice by mutableStateOf("")
    var voices by mutableStateOf(emptyList<String>())
    val book get()=books.find { it.id==p.book } ?: originalBook
    val position get()=p.positions[book.id] ?: 0
    fun update(next:Profile) { if(next!=p) try {disk.save(next);p=next} catch(e:Exception){notice="Ошибка сохранения: "+e.message} }
    fun speak(text:String) { runCatching { Speech.start(text,p.voice.takeIf { it in voices } ?: voices.firstOrNull().orEmpty(),p.speed) }.onFailure {notice=it.message.orEmpty()} }
    fun word(w:Word) {update(p.copy(words=p.words+(w.en.lowercase() to w)))}
}
val accent:Color @Composable get()=MaterialTheme.colors.primary
val panelShape:RoundedCornerShape @Composable get()=RoundedCornerShape(if(MaterialTheme.colors.isLight) 18.dp else if(accent==Color(0xFF79C98B)) 3.dp else 8.dp)
@Composable fun Btn(label:String, action:()->Unit) {
    Button(onClick=action,shape=panelShape,contentPadding=PaddingValues(horizontal=16.dp, vertical=8.dp)) {Text(label)}
}
@Composable fun Tile(content:@Composable ColumnScope.()->Unit) {
    Surface(shape=panelShape,border=BorderStroke(1.dp,accent.copy(alpha=.16f)),color=MaterialTheme.colors.surface,elevation=if(MaterialTheme.colors.isLight) 2.dp else 0.dp) {
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
    }
}
@Composable fun Heading(text:String) {Text(text,fontSize=24.sp,fontWeight=FontWeight.Bold)}
fun main() {
    val disk=runCatching {Disk(Paths.get(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"),"Friendglish"))}
    val initial=disk.mapCatching { Session(it,it.read()) }
    application {
        var session by remember { mutableStateOf(initial) }
        val s=session.getOrNull()
        var visible by remember { mutableStateOf(true) }
        if(s!=null){
            s.quit={exitApplication()}
            LaunchedEffect(s,s.updates.automatic){
                if(s.updates.automatic && s.updates.root!=null)while(true){s.updates.check(false);delay(86_400_000L)}
            }
        }
        val hasTray=SystemTray.isSupported()
        val tray=rememberTrayState()
        if(s!=null && hasTray) {
            Tray(icon=painterResource("Puffy.png"),state=tray,tooltip="Friendglish",onAction={visible=true},menu={
                Item("Открыть",onClick={visible=true})
                Item("Выход",onClick={exitApplication()})
            })
        }
        LaunchedEffect(s,s?.p?.reminderMinutes) {
            if(s==null)return@LaunchedEffect
            val period=s.p.reminderMinutes.coerceIn(1,120)*60000L
            fun now()=System.nanoTime()/1_000_000L
            var deadline=now()+period
            while(true){
                val time=now()
                if(time>=deadline){
                    deadline=time+period
                    if(hasTray)tray.sendNotification(Notification("Friendglish",s.label("Следующее задание")))
                }
                s.remainingSeconds=((deadline-time+999)/1000).toInt()
                delay(1000)
            }
        }
        DisposableEffect(Unit){onDispose {Speech.stop();disk.getOrNull()?.close()}}
        Window(onCloseRequest={if(hasTray && s!=null){visible=false;Speech.stop()} else exitApplication()},visible=visible,title="Friendglish v0.3.0",state=rememberWindowState(width=1060.dp,height=710.dp)) {
            if(s==null) {
                val storage=disk.getOrNull()
                val legacy=session.exceptionOrNull() is ImportUnavailable
                MaterialTheme(colors=lightColors(primary=Color(0xFF75569F),surface=Color(0xFFF6F2FC))) {
                    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colors.surface) {}
                    AlertDialog(onDismissRequest={exitApplication()},shape=RoundedCornerShape(16.dp),
                        title={Text("Friendglish · Открытие профиля")},
                        text={Text(if(legacy) "Импорт WPF требует внимания. Ваши исходные файлы сохранены. Можно начать с отдельным профилем. Если отложить импорт, занятия сохранятся отдельно, а при следующем запуске мы снова предложим импорт."
                            else "Не удалось открыть хранилище Friendglish. Закройте другие экземпляры приложения и проверьте доступ к папке профиля.")},
                        buttons={Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                            if(storage!=null) {
                                Btn("Повторить попытку"){session=runCatching {Session(storage,storage.retry())}}
                                if(legacy){
                                    Btn("Отложить импорт"){session=runCatching {Session(storage,storage.startSeparate(true))}}
                                    TextButton(onClick={session=runCatching {Session(storage,storage.startSeparate(false))}}){Text("Продолжить с отдельным профилем")}
                                }
                            }
                            TextButton(onClick={exitApplication()}){Text("Закрыть")}
                        }})
                }
                return@Window
            }
            val activity=remember {Activity()}
            DisposableEffect(activity){onDispose {activity.close()}}
            val focus=LocalWindowInfo.current.isWindowFocused
            LaunchedEffect(visible,focus,s.page) {
                if(visible && focus && s.page in listOf("Learn","My Words","Notebook")) while(true){delay(15000);if(activity.recent())s.update(s.p.copy(activeSeconds=s.p.activeSeconds+15))}
            }
            LaunchedEffect(Unit){s.voices=withContext(Dispatchers.IO){runCatching {Speech.voices()}.getOrDefault(emptyList())}}
            Screen(s)
            LaunchedEffect(s){confirmUpdatedStartup()}
        }
    }
}
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable fun Screen(s:Session) {
    val terminal=s.p.theme=="Terminal"
    val palette=when(s.p.theme){
        "Garage"->darkColors(primary=Color(0xFFF2A65A),primaryVariant=Color(0xFFFFB86B),secondary=Color(0xFFFFB86B),secondaryVariant=Color(0xFFF2A65A),onSurface=Color(0xFFE5E8EB),background=Color(0xFF141619),surface=Color(0xFF202328))
        "Terminal"->darkColors(primary=Color(0xFF79C98B),background=Color(0xFF080D09),surface=Color(0xFF101C13),onSurface=Color(0xFFB9E9C3))
        else->lightColors(primary=Color(0xFF75569F),background=Color(0xFFF6F2FC),surface=Color.White,onSurface=Color(0xFF514361))
    }
    MaterialTheme(colors=palette,typography=Typography(defaultFontFamily=if(terminal) FontFamily.Monospace else FontFamily.SansSerif)){
        Surface(color=palette.background) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(if(s.p.theme=="Garage")180.dp else 157.dp).fillMaxHeight().background(palette.surface).padding(10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(if(terminal) "Friendglish_" else "Friendglish",fontWeight=FontWeight.Bold,fontSize=if(terminal)16.sp else 20.sp,maxLines=1)
                    Text("Your little English friend.",fontSize=11.sp)
                    Spacer(Modifier.height(18.dp))
                    for(page in listOf("Home","Learn","Notebook","My Words","Settings")){
                        val active=page==s.page
                        val navLabel:@Composable ()->Unit={
                        Text(s.label(page),Modifier.fillMaxWidth().background(if(active) accent.copy(alpha=.22f) else Color.Transparent,RoundedCornerShape(8.dp)).clickable {Speech.stop();s.page=page}.padding(11.dp),fontWeight=if(active) FontWeight.Bold else FontWeight.Normal)
                        }
                        if(s.p.theme=="Garage") TooltipArea(tooltip={Surface(shape=panelShape,elevation=3.dp){Text(page,Modifier.padding(8.dp))}}){navLabel()} else navLabel()
                    }
                    Spacer(Modifier.weight(1f)); Text("v0.3.0  ·  Офлайн",fontSize=12.sp)
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(18.dp)) {
                    Crossfade(targetState=s.page,animationSpec=tween(if(s.p.motion) 220 else 0)) {page->
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
                            when(page) {"Home"->Dashboard(s);"Learn"->key(s.book.id,s.position){Learn(s)};"My Words"->Words(s);"Notebook"->Library(s);else->Settings(s)}
                        }
                    }
                }
            }
        }
        UpdateOffer(s)
        if(s.p.level.isEmpty()) AlertDialog(onDismissRequest={},title={Text("С какого уровня начнём?")},text={Column {levels.forEachIndexed { i,l->TextButton(onClick={s.update(s.p.copy(level=l,book=(books.find { it.level==l } ?: originalBook).id))}){Text(l+"  "+levelNames[i])} }}},confirmButton={})
        if(s.notice.isNotEmpty()) AlertDialog(onDismissRequest={s.notice=""},text={Text(s.notice)},confirmButton={Btn("Понятно"){s.notice=""}})
    }
}
@Composable fun Settings(s:Session){
    var startup by remember { mutableStateOf(runCatching {Startup.enabled()}.getOrDefault(false)) }
    Heading(s.label("Настройки"))
    UpdateSettings(s)
    Tile {Text("Тема");Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("Cozy","Garage","Terminal").forEach {Btn(it){s.update(s.p.copy(theme=it))}}}
        }
    Tile {Text("Уровень: "+s.p.level);Row {levels.forEach {TextButton(onClick={s.update(s.p.copy(level=it))}){Text(it)}}}
        Btn(if(s.p.motion)"Анимации включены" else "Анимации выключены"){s.update(s.p.copy(motion=!s.p.motion))}
    }
    Tile { Text("Интервал напоминаний · "+s.p.reminderMinutes+" мин")
        Row {listOf(15,30,60,120).forEach {TextButton(onClick={s.update(s.p.copy(reminderMinutes=it))}){Text("$it мин")}}}
        Btn(if(startup)"Отключить автозагрузку" else "Включить автозагрузку"){runCatching {Startup.set(!startup);startup=!startup}.onFailure {s.notice=it.message.orEmpty()}}
    }
    Tile {    Text("Голос: "+s.p.voice.ifBlank {s.voices.firstOrNull() ?: "Добавьте английский голос в параметрах речи Windows"})
        s.voices.forEach { TextButton(onClick={s.update(s.p.copy(voice=it))}){Text(it)} }
        Text("Скорость речи: "+s.p.speed); Slider(s.p.speed.toFloat(),{s.update(s.p.copy(speed=it.toInt()))},valueRange=-5f..5f,steps=9)
        Text("Friendglish 0.3.0 · Pleta · MIT");Text("github.com/1pleta/Friendglish")
    }
}









