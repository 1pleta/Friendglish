import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import java.time.LocalDate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale

@Composable fun Dashboard(s:Session) {
    val terminal=s.p.theme=="Terminal"
    val garage=s.p.theme=="Garage"
    val shape=panelShape
    BoxWithConstraints(Modifier.fillMaxWidth().height(if(garage) 202.dp else 158.dp)
        .clip(shape).background(if(garage) Color(0xff17191c) else MaterialTheme.colors.surface)){
        val narrow=maxWidth<510.dp
        when {
            garage -> {
                var entered by remember { mutableStateOf(!s.p.motion) }
                LaunchedEffect(Unit){entered=true}
                val opacity by androidx.compose.animation.core.animateFloatAsState(if(entered)1f else 0f,tween(if(s.p.motion)320 else 0))
                Image(painterResource("GarageNight.jpg"),null,Modifier.graphicsLayer {alpha=opacity}.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(if(narrow).78f else .68f),contentScale=ContentScale.Crop,alignment=Alignment.CenterEnd)
                Spacer(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xff141517),.34f to Color(0xff141517),.66f to Color.Transparent)))
            }
            terminal -> Canvas(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.33f)){
                val c=Color(0xff82cb99)
                for(i in 0..15) drawLine(c.copy(alpha=.16f),Offset(i*size.width/15,0f),Offset(i*size.width/15,size.height))
                for(i in 0..7) drawLine(c.copy(alpha=.16f),Offset(0f,i*size.height/7),Offset(size.width,i*size.height/7))
                val values=(6 downTo 0).map {s.p.days[LocalDate.now().minusDays(it.toLong()).toString()] ?: 0}
                val peak=values.maxOrNull()?.coerceAtLeast(1) ?: 1
                val points=values.mapIndexed {i,n->Offset(size.width*i/6,size.height*(.77f-.55f*n/peak))}
                points.zipWithNext().forEach {(a,b)->drawLine(c,a,b,2f)}
            }
            else -> {
                Spacer(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xfffbf8ff),Color(0xffe6d9f4)))))
                Image(painterResource("Puffy.png"),null,Modifier.align(Alignment.CenterEnd).fillMaxWidth(if(narrow).29f else .39f).fillMaxHeight().padding(8.dp))
            }
        }
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(if(narrow).69f else .58f).padding(if(narrow)14.dp else 24.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
            Text(s.book.title.uppercase(),color=accent,fontSize=11.sp,letterSpacing=1.5.sp,fontWeight=FontWeight.Bold)
            Text(if(garage)"READY TO DRIVE" else if(terminal)"> SESSION READY" else "Привет, мой друг!",fontSize=if(narrow)24.sp else 32.sp,lineHeight=36.sp,fontWeight=FontWeight.Bold)
            if(garage){
                val meter by animateIntAsState(s.p.positions.values.sum(),tween(if(s.p.motion)400 else 0))
                Text("ПРОБЕГ   %06d".format(meter),Modifier.background(Color(0xcc151719),RoundedCornerShape(4.dp)).padding(8.dp),fontFamily=FontFamily.Monospace,color=accent)
            } else Text(if(terminal)"Локальная библиотека готова." else "Сегодня хороший день для чтения.",fontSize=14.sp)
        }
    }
    Tile {
        val sec=s.remainingSeconds
        val minutes=(sec+59)/60
        Text(when {
            garage -> "До следующего выезда: "+minutes+" км"
            terminal -> "NEXT SESSION: %02d:%02d".format(sec/60,sec%60)
            else -> "◷  Следующее занятие через "+minutes+" мин"
        },fontWeight=FontWeight.Bold,fontFamily=if(garage||terminal) FontFamily.Monospace else FontFamily.Default)
        val fraction=(sec/(s.p.reminderMinutes.coerceAtLeast(1)*60f)).coerceIn(0f,1f)
        if(garage||terminal) Row(horizontalArrangement=Arrangement.spacedBy(3.dp)){
            repeat(32){i->Spacer(Modifier.weight(1f).height(5.dp).background(accent.copy(alpha=if(i<kotlin.math.ceil(fraction*32))1f else .16f)))}
        }else LinearProgressIndicator(fraction,Modifier.fillMaxWidth(),color=accent)
    }
    val catalogIds=books.map {it.id}.toSet()
    val archivedChapters=s.p.positions.filterKeys {it !in catalogIds}.map {(id,n)-> if(id==adaptedWindowId && n==102) 13 else n/8}.sum()
    val chapterCount=archivedChapters + books.sumOf {b->b.chapters.indices.count {i->(s.p.positions[b.id] ?: 0)>=b.chapterEnd(i)}}
    val stats=listOf(s.p.positions.values.sum() to s.label("предложений"),s.p.words.size to "моих слов",(s.p.activeSeconds/60).toInt() to s.label("минут занятий"),chapterCount to s.label("глав завершено"))
    BoxWithConstraints {
        val columns=if(maxWidth>=580.dp)4 else 2
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            stats.chunked(columns).forEach {row->Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){row.forEach {(n,label)->
                Surface(Modifier.weight(1f),shape=shape,border=BorderStroke(1.dp,accent.copy(alpha=.20f)),color=MaterialTheme.colors.surface){
                    Column(Modifier.padding(13.dp)){Text(n.toString(),fontSize=29.sp,fontWeight=FontWeight.Bold,color=accent);Text(label,fontSize=13.sp)}
                }
            }}}
        }
    }
    BoxWithConstraints {
        if(maxWidth>=600.dp)Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Column(Modifier.weight(1.2f)){CurrentBook(s)}
            Column(Modifier.weight(1f)){Week(s)}
        }else Column(verticalArrangement=Arrangement.spacedBy(10.dp)){CurrentBook(s);Week(s)}
    }
    BoxWithConstraints {
        if(maxWidth>=600.dp) Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Column(Modifier.weight(.85f)){ReviewQueue(s)}
            Column(Modifier.weight(1.35f)){SkillsSummary(s)}
        } else Column(verticalArrangement=Arrangement.spacedBy(10.dp)){ReviewQueue(s);SkillsSummary(s)}
    }
}
@Composable private fun ReviewQueue(s:Session) {
    val due=s.p.words.values.count {it.due<=today()}
    Tile {
        Text(s.label("Повторение слов"),fontWeight=FontWeight.Bold)
        Text(if(due>0)"Ждут повторения: "+due else "Сегодня очередь пуста")
        Btn(s.label("Мои слова")){s.page="My Words"}
    }
}
@Composable private fun SkillsSummary(s:Session) {
    Tile {
        Text(s.label("Развитие навыков"),fontWeight=FontWeight.Bold)
        val completed=books.flatMap {book->book.sentences.take(s.p.positions[book.id] ?: 0).map {book.id+"/"+it.id}}
        val catalogIds=books.map {it.id}.toSet()
        val archived=s.p.revealed.filter {key-> val id=key.substringBefore("/"); id !in catalogIds && (key.substringAfter("/").toIntOrNull() ?: Int.MAX_VALUE) <= (s.p.positions[id] ?: 0)}
        val tracked=completed.filter {it in s.p.revealed} + archived
        val independent=tracked.count {s.p.hints[it].isNullOrEmpty()}
        Text(if(tracked.isEmpty())"Самостоятельность перевода появится после первого урока." else "Без подсказок: "+independent+" из "+tracked.size)
        Text("Книг прочитано: "+books.count {(s.p.positions[it.id] ?: 0)>=it.sentences.size}+"   ·   Дней чтения: "+s.p.days.size)
        Text("Повторений: "+s.p.words.values.sumOf {it.history.size}+"   ·   Запомнил: "+s.p.words.values.count {it.status=="Запомнил"}+"   ·   Аудио: "+s.p.listeningSeconds/60+" мин")
    }
}
@Composable private fun CurrentBook(s:Session) {
    Tile {
        Text(s.label("Текущая книга"),fontWeight=FontWeight.Bold)
        Heading(s.book.title)
        TextButton(onClick={s.page="Notebook"}) { Text("Выбрать книгу") }
        Text(s.book.author+"   ·   "+s.book.level)
        Text("Глава "+(s.book.chapterAt(s.position)+1).coerceAtMost(s.book.chapters.size)+" из "+s.book.chapters.size)
        LinearProgressIndicator(s.position.toFloat()/s.book.sentences.size,Modifier.fillMaxWidth())
        Btn(if(s.position<s.book.sentences.size)s.label("Продолжить чтение") else "В библиотеку"){s.page=if(s.position<s.book.sentences.size)"Learn" else "Notebook"}
    }
}
@Composable private fun Week(s:Session) {
    val days=(6 downTo 0).map {LocalDate.now().minusDays(it.toLong())}
    val peak=days.maxOf {s.p.days[it.toString()] ?: 0}.coerceAtLeast(1)
    Tile {
        Text(s.label("Активность за неделю"),fontWeight=FontWeight.Bold)
        Row(Modifier.height(110.dp),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalAlignment=Alignment.Bottom){
            days.forEach {day->
                val n=s.p.days[day.toString()] ?: 0
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                    Text(n.toString(),fontSize=11.sp)
                    Spacer(Modifier.fillMaxWidth().height((2+58*n/peak).dp).background(accent,RoundedCornerShape(3.dp)))
                    Text(listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс")[day.dayOfWeek.value-1],fontSize=11.sp)
                }
            }
        }
        Text(s.label("Прочитанные предложения"),fontSize=12.sp)
    }
}






