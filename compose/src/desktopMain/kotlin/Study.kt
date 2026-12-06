import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.*
import java.time.LocalDate

@Composable fun Learn(s:Session){
    val book=s.book
    LaunchedEffect(book.id) { if (s.p.book != book.id) s.update(s.p.copy(book = book.id)) }
    val line=book.sentences.getOrNull(s.position)
    if(line==null){Heading("Книга прочитана");Btn("В библиотеку"){s.page="Notebook"};return}
    val key=book.id+"/"+line.id
    val available=(2-s.p.hints[key].orEmpty().size).coerceIn(0,2)
    var word by remember(key){mutableStateOf("")}
    val tokens=remember(key,line.en){englishWord.findAll(line.en).toList()}
    var choosing by remember(key){mutableStateOf(false)}
    val density=LocalDensity.current
    var layout by remember(key){mutableStateOf<TextLayoutResult?>(null)}
    var anchor by remember(key){mutableStateOf(DpOffset.Zero)}
    fun selectWord(token:MatchResult){
        layout?.let {result->val bounds=result.getBoundingBox(token.range.first);anchor=with(density){DpOffset(bounds.left.toDp(),(bounds.bottom-result.size.height).toDp())}}
        choosing=false
        word=token.value.lowercase()
    }
    var draw by remember(key){mutableStateOf<Word?>(null)}
    Text(book.title+"   ›   Глава "+(book.chapterAt(s.position)+1)+"     ·     "+(s.position+1)+" / "+book.sentences.size)
    LinearProgressIndicator(s.position.toFloat()/book.sentences.size,Modifier.fillMaxWidth())
    Tile {
        Box {
            ClickableText(AnnotatedString(line.en),onTextLayout={layout=it},style=TextStyle(color=MaterialTheme.colors.onSurface,fontFamily=androidx.compose.ui.text.font.FontFamily.Serif,fontSize=30.sp,lineHeight=40.sp)){offset->
                tokens.firstOrNull {offset in it.range}?.let(::selectWord)
            }
            DropdownMenu(offset=anchor,expanded=word.isNotEmpty(),onDismissRequest={word=""}){
                if(word.isNotEmpty()){
                    val w=s.p.words[word] ?: Word(word,line.gloss(word),line.en,book.title,added=today())
                    val seen=word in s.p.hints[key].orEmpty()
                    Column(Modifier.widthIn(min=248.dp,max=320.dp).padding(horizontal=16.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Text(word,Modifier.weight(1f),fontSize=16.sp);WordTool("♪","Озвучить слово"){s.speak(word)};WordTool(if(word in s.p.words)"★" else "☆","Сохранить слово"){s.word(w)};WordTool("✎","Рисунок слова"){draw=w;word=""}}
                        when {line.gloss(word).isBlank()->Text("Перевода в словаре пока нет")
                            seen->Text(line.gloss(word),fontSize=28.sp,fontWeight=androidx.compose.ui.text.font.FontWeight.Bold)
                            else->TextButton(enabled=available>0,onClick={s.update(s.p.hint(key,word))}){Text("Открыть перевод")}
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Btn(s.label("Прослушать")){s.speak(line.en)}
            Box {
                OutlinedButton(onClick={choosing=true},shape=panelShape){Text(s.label("Лупа")+" · Осталось: "+available+"/2")}
                DropdownMenu(expanded=choosing,onDismissRequest={choosing=false}){
                    Text("Выберите слово",Modifier.padding(horizontal=16.dp,vertical=8.dp),fontSize=13.sp)
                    tokens.distinctBy {it.value.lowercase()}.forEach {token->
                        DropdownMenuItem(onClick={selectWord(token)}){Text(token.value)}
                    }
                }
            }
        }
        OutlinedTextField(s.p.answers[key].orEmpty(),{s.update(s.p.copy(answers=s.p.answers+(key to it)))},Modifier.fillMaxWidth(),label={Text(s.label("Твой перевод"))})
        if(key in s.p.revealed){Column(Modifier.fillMaxWidth().background(accent.copy(alpha=.09f),panelShape).padding(14.dp)){Text(s.label("Эталонный перевод"),color=accent,fontSize=12.sp);Text(line.ru,fontSize=17.sp)}
            fun finish(home:Boolean){
                if(s.book.id!=book.id || book.sentences.getOrNull(s.position)?.id!=line.id)return
                val next=s.position+1
                val day=LocalDate.now().toString()
                s.update(s.p.copy(positions=s.p.positions+(book.id to next),days=s.p.days+(day to (s.p.days[day].orZero()+1))))
                if(home && s.position==next)s.page="Home"
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Btn(s.label("Продолжить")){finish(false)}
                TextButton(onClick={finish(true)}){Text(s.label("На главную"))}
            }
        }else Btn("Показать перевод"){s.update(s.p.copy(revealed=s.p.revealed+key))}
    }
    draw?.let {Drawing(it,{draw=null}){saved->s.word(saved);draw=null}}
}
@Composable private fun WordTool(icon:String,label:String,onClick:()->Unit) {
    IconButton(onClick=onClick,modifier=Modifier.padding(2.dp).size(42.dp).background(accent.copy(alpha=.10f),panelShape).semantics {contentDescription=label}) {Text(icon,fontSize=23.sp,color=accent)}
}
private fun Int?.orZero()=this ?: 0
private val inks=listOf(Color.Black,Color(0xFF935CB7),Color.Red,Color.Blue,Color(0xFF337A49))
// The standard desktop dialog is 580 dp wide, with 16 dp padding on either side.
private const val inkWidth = 548f
private const val inkHeight = 210f
private const val inkRatio = inkWidth / inkHeight

private fun DrawScope.paintStrokes(strokes: List<Stroke>) {
    val scale = size.width / inkWidth
    fun point(mark: Mark) = Offset(mark.x * size.width, mark.y * size.height)
    for (stroke in strokes) {
        val color = inks.getOrElse(stroke.color) { Color.Black }
        val width = stroke.width * scale
        val first = stroke.points.firstOrNull() ?: continue
        drawCircle(color, width / 2, point(first))
        for (index in 1 until stroke.points.size) {
            drawLine(color, point(stroke.points[index - 1]), point(stroke.points[index]), width, StrokeCap.Round)
        }
    }
}

@Composable internal fun WordPicture(word: Word, modifier: Modifier) {
    Canvas(modifier.aspectRatio(inkRatio).background(Color.White)) { paintStrokes(word.strokes) }
}

@Composable private fun PictureViewer(word: Word, close: () -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.padding(16.dp).widthIn(max = 960.dp), shape = panelShape) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Heading(word.en)
                WordPicture(word, Modifier.fillMaxWidth().semantics { contentDescription = "Увеличенный рисунок слова ${word.en}" })
                TextButton(onClick = close) { Text("Закрыть") }
            }
        }
    }
}

@Composable fun Drawing(w:Word,close:()->Unit,save:(Word)->Unit){
    var strokes by remember(w){mutableStateOf(w.strokes)}
    var color by remember {mutableStateOf(0)}
    var width by remember {mutableStateOf(4f)}
    var erase by remember {mutableStateOf(false)}
    val undo=remember(w) {mutableStateListOf<List<Stroke>>()}
    var confirmClear by remember(w) { mutableStateOf(false) }
    Dialog(onDismissRequest=close){Surface {Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Heading(w.en);Text(w.ru)
        Row {inks.forEachIndexed {i,c->Box(Modifier.padding(3.dp).size(if(i==color && !erase) 30.dp else 24.dp).background(c).clickable {color=i;erase=false})}}
        Row {listOf(2f,5f,9f).forEach {TextButton(onClick={width=it;erase=false}){Text(it.toInt().toString())}};TextButton(onClick={erase=!erase}){Text(if(erase)"✓ Ластик" else "Ластик")}}
        Canvas(Modifier.widthIn(max = inkWidth.dp).fillMaxWidth().aspectRatio(inkRatio).background(Color.White).border(1.dp,Color.LightGray).pointerInput(color,width,erase){
            awaitEachGesture {
                val down=awaitFirstDown();undo.add(strokes)
                fun mark(p:Offset)=Mark((p.x/size.width).coerceIn(0f,1f),(p.y/size.height).coerceIn(0f,1f))
                fun removeAt(p:Mark){strokes=strokes.filterNot {it.points.any {q-> kotlin.math.abs(q.x-p.x)*size.width<14 && kotlin.math.abs(q.y-p.y)*size.height<14}}}
                val first=mark(down.position)
                var stroke=Stroke(color,width,listOf(first))
                if(erase)removeAt(first) else strokes=strokes+stroke
                down.consume()
                do { val event=awaitPointerEvent();val change=event.changes.first()
                    val pt=mark(change.position)
                    if(erase)removeAt(pt) else {stroke=stroke.copy(points=stroke.points+pt);strokes=strokes.dropLast(1)+stroke}
                    change.consume()
                }while(change.pressed)
            }
        }) { paintStrokes(strokes) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(enabled = undo.isNotEmpty(), onClick = { strokes = undo.removeAt(undo.lastIndex) }) {
                Text("Отменить штрих")
            }
            OutlinedButton(enabled = strokes.isNotEmpty(), onClick = { confirmClear = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colors.error)) {
                Text("Стереть всё")
            }
        }
        if (confirmClear) AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Стереть весь рисунок?") },
            text = { Text("Будут удалены все штрихи рисунка «${w.en}».") },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Оставить рисунок") } },
            confirmButton = { TextButton(onClick = {
                undo.add(strokes)
                strokes = emptyList()
                confirmClear = false
            }) { Text("Стереть всё", color = MaterialTheme.colors.error) } }
        )
        Row {Btn("Сохранить"){save(w.copy(strokes=strokes))};TextButton(onClick=close){Text("Закрыть")}}
    }}}
}

@Composable fun Words(s:Session){
    var query by remember {mutableStateOf("")};var filter by remember {mutableStateOf("Все")}
    var editing by remember {mutableStateOf<Word?>(null)};var drawing by remember {mutableStateOf<Word?>(null)}
    var viewing by remember { mutableStateOf<Word?>(null) }
    var deleting by remember {mutableStateOf<Word?>(null)};var cards by remember {mutableStateOf(false)}
    var byDate by remember {mutableStateOf(false)}
    Heading(s.label("Мои слова"))
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){Btn("Добавить слово"){editing=Word("","",added=today())};Btn("Карточки"){cards=true}}
    OutlinedTextField(query,{query=it},label={Text("Поиск слов")})
    Row {listOf("Все","Новое","Изучаю","Запомнил").forEach {TextButton(onClick={filter=it}){Text(if(it==filter)"✓ "+it else it)}};TextButton(onClick={byDate=!byDate}){Text(if(byDate)"По дате" else "А–Я")}}
    val sorted=if(byDate)s.p.words.values.sortedByDescending {it.added} else s.p.words.values.sortedBy {it.en}
    if(sorted.isEmpty())Text("Добавьте первое слово из лупы или вручную.")
    sorted.filter {(filter=="Все"||it.status==filter)&&(it.en.contains(query,true)||it.ru.contains(query,true))}.forEach {w->Tile {
        Heading(w.en);Text(w.ru.ifBlank {"Введите свой перевод"})
        if (w.strokes.isNotEmpty()) WordPicture(w,
            Modifier.widthIn(max = 480.dp).fillMaxWidth().clickable(onClickLabel = "Увеличить рисунок") { viewing = w }
                .semantics { contentDescription = "Рисунок слова ${w.en}" })
        if(w.example.isNotBlank())Text(w.example,fontFamily=androidx.compose.ui.text.font.FontFamily.Serif,fontSize=17.sp);Text(listOf(w.source,w.status).filter {it.isNotBlank()}.joinToString("   ·   "),color=accent,fontSize=13.sp)
        Row {TextButton(onClick={s.speak(w.en)}){Text("Звук")};TextButton(onClick={drawing=w}){Text("Рисунок")};TextButton(onClick={editing=w}){Text("Изменить")};TextButton(onClick={deleting=w}){Text("Удалить")}}
    }}
    editing?.let {w->var en by remember(w){mutableStateOf(w.en)};var ru by remember(w){mutableStateOf(w.ru)}
        AlertDialog(onDismissRequest={editing=null},title={Text("Слово")},text={Column{OutlinedTextField(en,{en=it},enabled=w.en.isBlank(),label={Text("English")});OutlinedTextField(ru,{ru=it},label={Text("Перевод")})}},confirmButton={TextButton(enabled=en.isNotBlank()&&ru.isNotBlank(),onClick={val existing=s.p.words[en.trim().lowercase()] ?: w;s.word(existing.copy(en=en.trim(),ru=ru.trim()));editing=null}){Text("Сохранить")}},dismissButton={TextButton(onClick={editing=null}){Text("Отмена")}})
    }
    drawing?.let {Drawing(it,{drawing=null}){w->s.word(w);drawing=null}}
    viewing?.let { PictureViewer(it) { viewing = null } }
    deleting?.let {AlertDialog(onDismissRequest={deleting=null},text={Text("Удалить слово «"+it.en+"» вместе с рисунком?")},confirmButton={Btn("Удалить"){s.update(s.p.copy(words=s.p.words-it.en.lowercase()));deleting=null}},dismissButton={TextButton(onClick={deleting=null}){Text("Отмена")}})}
    if(cards){
        val w=s.p.words.values.filter {it.due<=today()}.minByOrNull {it.due}
        var flipped by remember(w){mutableStateOf(false)}
        AlertDialog(onDismissRequest={cards=false},title={Text(w?.en ?: "На сегодня всё")},text={Column{
            if(w!=null){TextButton(onClick={s.speak(w.en)}){Text(s.label("Прослушать"))};if(flipped){Text(w.ru);Text(w.example);if(w.strokes.isNotEmpty())TextButton(onClick={viewing=w;cards=false}){Text("Показать рисунок")};listOf("Забыл","Трудно","Помню","Легко").forEachIndexed {i,t->TextButton(onClick={s.word(w.review(today(),i))}){Text(t)}}}else Btn("Открыть ответ"){flipped=true}}
        }},confirmButton={TextButton(onClick={cards=false}){Text("Закрыть")}})
    }
}
@Composable fun Library(s:Session){
    val title = when (s.p.theme) {
        "Garage" -> "Литературные маршруты"
        "Terminal" -> "Каталог файлов"
        else -> "Домашняя библиотека"
    }
    Heading(title)
    var chapter by remember { mutableStateOf<Pair<Book,Int>?>(null) }
    var catalog by remember { mutableStateOf(true) }
    var level by remember { mutableStateOf("Все") }
    Row {
        TextButton(onClick={catalog=true}) { Text(if(catalog) "● Все книги" else "Все книги") }
        TextButton(onClick={catalog=false}) { Text(if(catalog) "● Завершённые главы" else "Завершённые главы") }
    }
    if (catalog) Row(Modifier.horizontalScroll(rememberScrollState())) {
        (listOf("Все") + levels).forEach { value ->
            TextButton(onClick={level=value}) { Text(if(value == level) "● $value" else value) }
        }
    }
    val visible = books.filter { book ->
        if(catalog) level == "Все" || book.level == level
        else (s.p.positions[book.id] ?: 0) >= book.chapterEnd(0)
    }
    if(visible.isEmpty()) Text("Прочитайте первую главу, и здесь появится её запись для прослушивания.")
    visible.forEach { book ->
        val pos=(s.p.positions[book.id] ?: 0).coerceIn(0,book.sentences.size)
        Tile {
            Row(horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                BookCover(book)
                Column(Modifier.weight(1f), verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    if(s.p.theme=="Terminal") Text(book.id + ".txt",color=accent,fontSize=11.sp)
                    Heading(book.title)
                    Text(book.author + " · " + book.year)
                    Text(book.level + " · " + book.genre + if(book.level==s.p.level) " · Ваш уровень" else "")
                    Text(book.description)
                }
            }
            Text("Слов: " + book.wordCount + " · Глав: " + book.chapterStarts.size + " · Прочитано: " + pos + "/" + book.sentences.size)
            LinearProgressIndicator(pos.toFloat()/book.sentences.size,Modifier.fillMaxWidth().height(5.dp))
            if(pos<book.sentences.size) Btn(if(pos==0) "Начать" else "Продолжить") {
                Speech.stop()
                s.update(s.p.copy(book=book.id))
                s.page="Learn"
            } else Text("Книга прочитана")
            book.chapterStarts.indices.filter {pos >= book.chapterEnd(it)}.forEach {i ->
                TextButton(onClick={chapter=book to i}) { Text("Глава "+(i+1)+" · Читать и слушать") }
            }
        }
    }
    var showArchive by remember {mutableStateOf(false)}
    val archived=remember(s.p.legacy){archive(s.p)}
    if(archived.isNotEmpty())Btn("Архив WPF"){showArchive=!showArchive}
    if(showArchive)archived.forEach {entry->Tile {
        Text(entry.text);Text(entry.answer)
        var bytes by remember(entry){mutableStateOf<ByteArray?>(null)}
        val scope=rememberCoroutineScope()
        if(entry.ink.isNotEmpty())TextButton(onClick={scope.launch {runCatching {withContext(Dispatchers.IO){inkImage(entry.ink)}}.onSuccess {bytes=it}.onFailure {s.notice=it.message.orEmpty()}}}){Text("Открыть рисунок")}
        bytes?.let {val bitmap=remember(it){org.jetbrains.skia.Image.makeFromEncoded(it).toComposeImageBitmap()};Image(bitmap,"Рисунок WPF",Modifier.fillMaxWidth().height(160.dp))}
    }}
    chapter?.let {(book,index)-> Player(s,book,index){chapter=null} }
}
@Composable fun Player(s:Session,book:Book,index:Int,close:()->Unit){
    val lines=book.chapters[index];var pos by remember {mutableStateOf(0)};var play by remember {mutableStateOf(false)}
    var show by remember {mutableStateOf(false)}
    DisposableEffect(Unit){onDispose {Speech.stop()}}
    LaunchedEffect(play,pos){if(play){
        val voice=s.p.voice.takeIf {it in s.voices} ?: s.voices.firstOrNull().orEmpty()
        try {
            val child=Speech.start(lines[pos].en,voice,s.p.speed)
            val start=System.nanoTime()
            try {while(child.isAlive){delay(120)}} finally {s.update(s.p.copy(listeningSeconds=s.p.listeningSeconds+(System.nanoTime()-start)/1_000_000_000L))}
            if(child.exitValue()!=0)error("Голос Windows недоступен")
            if(pos<lines.lastIndex)pos++ else play=false
        } catch(e:CancellationException){throw e} catch(e:Exception){play=false;s.notice=e.message.orEmpty()}
    }}
    Dialog(onDismissRequest=close){Surface{Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Heading(book.title);Text("Глава "+(index+1)+" · "+(pos+1)+" / "+lines.size)
        Text(lines[pos].en);if(show){Text(lines[pos].ru);Text(s.p.answers[book.id+"/"+lines[pos].id].orEmpty())}
        LinearProgressIndicator((pos+1f)/lines.size,Modifier.fillMaxWidth())
        Row {TextButton(onClick={Speech.stop();pos=(pos-1).coerceAtLeast(0)}){Text("Назад")};Btn(if(play)"Пауза" else "Слушать"){if(play)Speech.stop();play=!play};TextButton(onClick={Speech.stop();pos=(pos+1).coerceAtMost(lines.lastIndex)}){Text("Вперёд")}}
        TextButton(onClick={Speech.stop();play=false;pos=0}){Text("Стоп")};TextButton(onClick={show=!show}){Text("Перевод")};Btn("Закрыть",close)
    }}}
}







