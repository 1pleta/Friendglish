package org.friendglish.reader

import Book
import Word
import englishWord
import levels
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable internal fun Loading(failed:Boolean) {
    Box(Modifier.fillMaxSize().safeDrawingPadding(),contentAlignment=Alignment.Center) {
        if(failed) Text("Не удалось открыть литературную коллекцию.") else CircularProgressIndicator()
    }
}
private val cozy = lightColorScheme(primary=Color(0xff73502c), background=Color(0xfffaf5eb),surface=Color(0xfffffcf5),surfaceVariant=Color(0xffeee3cf))
private val garage = darkColorScheme(primary=Color(0xffffac61),background=Color(0xff141619),surface=Color(0xff222428),surfaceVariant=Color(0xff35302b))
private val terminal = darkColorScheme(primary=Color(0xff86dda3),background=Color(0xff0c120e),surface=Color(0xff152119),surfaceVariant=Color(0xff203527))

@Composable internal fun ReaderApp(library:Collection, progress:Progress, updates: AndroidUpdates, openReading: Int, consumeOpen: ()->Unit, speak:(String)->Unit, stop:()->Unit) {
    val theme=progress.text("theme","Cozy")
    val palette=when(theme) {"Garage"->garage;"Terminal"->terminal;else->cozy}
    var settings by rememberSaveable { mutableStateOf(false) }
    val selectedId=progress.text("book")
    val book=remember(library,selectedId) { progress.lastBook(library.books) }
    var page by rememberSaveable { mutableStateOf(if (book != null) "reader" else "library") }
    fun libraryPage(){stop();page="library"}
    LaunchedEffect(openReading) {
        if (openReading != 0) { settings=false; page=if (book != null) "reader" else "library"; consumeOpen() }
    }
    BackHandler(settings) { settings = false }
    BackHandler(!settings && page!="library"){libraryPage()}
    MaterialTheme(colorScheme=palette) {
        Surface(Modifier.fillMaxSize(),color=palette.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(settings) TextButton(onClick={settings=false}) { Text("‹ Назад") }
                    else if(page!="library") TextButton(onClick={libraryPage()}) {Text("‹ Книги")}
                    Text(if(settings) "Настройки" else if(theme=="Terminal") "Friendglish_" else "Friendglish",Modifier.weight(1f),
                        fontFamily=if(theme=="Terminal") FontFamily.Monospace else FontFamily.Serif,
                        fontSize=22.sp,fontWeight=FontWeight.Bold)
                    if (!settings) IconButton(onClick={stop();settings=true}) {
                        Icon(androidx.compose.ui.res.painterResource(R.drawable.settings_gear), "Настройки")
                    }
                }
                HorizontalDivider()
                when {
                    settings -> SettingsScreen(progress,updates)
                    page=="words" -> Vocabulary(progress,speak)
                    page=="reader" && book!=null -> key(book.id,progress.position(book)) {
                        Lesson(book,library,progress,speak,stop,::libraryPage)
                    }
                    else -> Catalog(library.books,progress,theme,{chosen ->
                        progress.put("book",chosen.id);page="reader"
                    },{page="words"})
                }
            }
        }
        AndroidUpdateDialog(updates)
    }
}
private val emblems = mapOf("little-red-hen" to "🌾","peter-rabbit" to "🐇","open-window" to "🪟","jumping-frog" to "🐸",
    "tell-tale-heart" to "♥","quest-of-iranon" to "☾","prophets-paradise" to "🎭")

@Composable private fun Catalog(books:List<Book>,progress:Progress,theme:String,open:(Book)->Unit,words:()->Unit) {
    var filter by rememberSaveable {mutableStateOf("Все")}
    val filtered = remember(books, filter) {
        if (filter == "Все") books else books.filter { it.level == filter }
    }
    val scroll = key(filter) { rememberScrollState() }
    // The collection has seven cards. Lay them out on entry so dragging never composes a new card.
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text(when(theme){"Garage"->"Литературные маршруты";"Terminal"->"Каталог файлов";else->"Домашняя библиотека"},
                style=MaterialTheme.typography.headlineMedium)
            TextButton(onClick=words){Text("Мой словарь")}
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                (listOf("Все")+levels).forEach { item ->
                    FilterChip(selected=filter==item,onClick={filter=item},label={Text(item)})
                }
            }
        }
        for (book in filtered) {
            val pos=progress.position(book)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text(emblems.entries.firstOrNull {book.id.startsWith(it.key)}?.value.orEmpty(),fontSize=28.sp)
                        Text(book.title,style=MaterialTheme.typography.titleLarge,fontFamily=FontFamily.Serif)
                    }
                    Text(book.author+" · "+book.level+" · "+book.genre)
                    Text(book.description,style=MaterialTheme.typography.bodyMedium)
                    Text("Слов: "+book.wordCount+" · Глав: "+book.chapterStarts.size+" · Пройдено: "+pos+"/"+book.sentences.size,
                        style=MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator(progress={pos.toFloat()/book.sentences.size},modifier=Modifier.fillMaxWidth())
                    TextButton(onClick={open(book)}) {Text(when(pos){0->"Начать";book.sentences.size->"Книга прочитана";else->"Продолжить"})}
                }
            }
        }
    }
}

@Composable private fun Lesson(book:Book, library:Collection, progress:Progress, speak:(String)->Unit,stop:()->Unit,home:()->Unit) {
    val pos=progress.position(book)
    val line=book.sentences.getOrNull(pos)
    if(line==null) {
        Column(Modifier.padding(20.dp)){Text(book.title,style=MaterialTheme.typography.headlineSmall);Text("Книга прочитана");Button(onClick=home){Text("В библиотеку")}}
        return
    }
    val key=book.id+"/"+line.id
    val seen=progress.hints(key)
    var selected by rememberSaveable(key){mutableStateOf("")}
    var limited by rememberSaveable(key){mutableStateOf(false)}
    val tokens=remember(line.en){englishWord.findAll(line.en).toList()}
    val ink=MaterialTheme.colorScheme.primary
    val annotated=buildAnnotatedString {
        append(line.en)
        for(token in tokens) if(token.value.lowercase() in seen) addStyle(SpanStyle(color=ink,textDecoration=TextDecoration.Underline),token.range.first,token.range.last+1)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(book.title,style=MaterialTheme.typography.titleLarge)
        Text("Глава "+(book.chapterAt(pos)+1)+" · Фрагмент "+(pos+1)+" из "+book.sentences.size)
        Text("Коснитесь слова для подсказки · Осталось "+(2-seen.size)+"/2",color=ink)
        ClickableText(annotated,Modifier.fillMaxWidth().padding(vertical=8.dp),
            style=MaterialTheme.typography.headlineSmall.copy(color=MaterialTheme.colorScheme.onSurface,fontFamily=FontFamily.Serif,lineHeight=35.sp)) { offset ->
            val token=tokens.firstOrNull {offset in it.range} ?: return@ClickableText
            val word=token.value.lowercase()
            limited=!progress.reveal(key,word)
            selected=if(limited) "" else word
        }
        if(limited) Text("Обе подсказки открыты. Нажмите на подчёркнутое слово, чтобы посмотреть его снова.")
        if(selected in seen) {
            val meaning=line.hints[selected] ?: library.glossary.getValue(selected)
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                Text(selected+" — "+meaning,style=MaterialTheme.typography.titleMedium)
                Row {
                    TextButton(onClick={speak(selected)}){Text("Озвучить")}
                    TextButton(enabled=!progress.saved(selected),onClick={progress.save(Word(selected,meaning,line.en,book.title))}) {
                        Text(if(progress.saved(selected)) "Сохранено" else "В словарь")
                    }
                }
            }}
        }
        OutlinedButton(onClick={speak(line.en)}){Text("Слушать предложение")}
        OutlinedTextField(value=progress.text("draft/"+key),onValueChange={progress.put("draft/"+key,it)},modifier=Modifier.fillMaxWidth(),minLines=2,label={Text("Ваш перевод")})
        val shown=progress.text("reference/"+key)=="1"
        if(shown) {
            Text("Эталонный перевод",color=ink,style=MaterialTheme.typography.labelLarge)
            Text(line.ru)
            Button(onClick={stop();progress.put("position/"+book.id,(pos+1).toString())}){Text(if(pos==book.sentences.lastIndex)"Завершить книгу" else "Дальше")}
        } else Button(onClick={progress.put("reference/"+key,"1")}){Text("Показать перевод")}
    }
}

@Composable private fun Vocabulary(progress:Progress,speak:(String)->Unit) {
    val words=progress.words()
    LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item {Text("Мой словарь",style=MaterialTheme.typography.headlineMedium)
            if(words.isEmpty()) Text("Во время чтения коснитесь слова и нажмите «В словарь».")}
        items(words,key={it.en}) {word->Card(Modifier.fillMaxWidth()){
            Column(Modifier.padding(14.dp)){Text(word.en+" — "+word.ru,style=MaterialTheme.typography.titleMedium)
                Text(word.example);Text(word.source,style=MaterialTheme.typography.labelMedium)
                TextButton(onClick={speak(word.en)}){Text("Озвучить")}}
        }}
    }
}