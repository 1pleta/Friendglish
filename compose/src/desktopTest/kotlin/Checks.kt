import java.nio.file.Files
import kotlin.io.path.*
fun verifyProfiles() {
    val root=Files.createTempDirectory("friendglish-test-")
    val old=root.resolve("profile.json")
    val fixture="""{"Version":2,"Theme":"Garage","Position":2,"Level":"B1","Words":{"Window":"окно"},"Reviews":{"1-2":{"Drawing":"old-data","Translation":"Мой перевод"}},"Extra":"future"}"""
    old.writeText(fixture)
    Disk(root).use { disk->
        val p=disk.read()
        check(p.theme=="Garage" && p.positions[adaptedWindowId]==2 && p.words["window"]?.ru=="окно")
        check(p.legacy!!.contains("old-data") && p.legacy.contains("future"))
        val h=p.hint("line","a").hint("line","a").hint("line","b").hint("line","c")
        check(h.hints["line"]==setOf("a","b"))
        val w=h.words.getValue("window").copy(strokes=listOf(Stroke(2,5f,listOf(Mark(.1f,.2f))))).review(40,2)
        val saved=h.copy(words=mapOf("window" to w),answers=mapOf("line" to "черновик"))
        disk.save(saved);check(disk.read()==saved)
    }
    Disk(root).use {check(it.read().words.size==1)}
    check(old.readText()==fixture)
    val backups=root.resolve("Compose").toFile().listFiles()!!.filter {it.name.startsWith("wpf-backup")}
    check(backups.single().readBytes().contentEquals(old.readBytes()))
    val bad=Files.createTempDirectory("friendglish-corrupt-")
    bad.resolve("profile.json").writeText("{")
    check(runCatching {Disk(bad).use {it.read()}}.isFailure)
    check(!bad.resolve("Compose/profile.json").exists())
    bad.resolve("profile.bak").writeText(fixture)
    Disk(bad).use {check(it.read().positions[adaptedWindowId]==2)}
    for(encoding in listOf(Charsets.UTF_8,Charsets.UTF_16LE,Charsets.UTF_16BE)) {
        val rootEncoding=Files.createTempDirectory("fg-encoding-")
        val src=rootEncoding.resolve("profile.json")
        val bytes=("\uFEFF"+"""{"version":"2","position":null,"words":{"x":"окно","optional":null},"UnknownField":true}""").toByteArray(encoding)
        src.writeBytes(bytes)
        Disk(rootEncoding).use { d->
            val imported=d.read()
            check(imported.words.getValue("x").ru=="окно" && imported.legacy!!.contains("UnknownField"))
        }
        check(src.readBytes().contentEquals(bytes))
    }
    val pending=Files.createTempDirectory("fg-pending-")
    val legacy=pending.resolve("profile.json")
    legacy.writeText("""{"Version":31,"Position":2,"Private":"private-marker"}""")
    Disk(pending).use {d->
        check(runCatching {d.read()}.exceptionOrNull() is ImportUnavailable)
        val fresh=d.startSeparate(true)
        d.save(fresh.copy(level="C1"))
    }
    check(!pending.resolve("Compose/profile.json").exists())
    Disk(pending).use { d->
        check(runCatching {d.read()}.exceptionOrNull() is ImportUnavailable)
        check(d.startSeparate(true).level=="C1")
        legacy.writeText(fixture)
        check(d.retry().positions[adaptedWindowId]==2)
    }
    check(pending.resolve("Compose/profile-deferred.json").readText().contains("C1"))
    val log=pending.resolve("Compose/startup.log").readText()
    check(!log.contains("private-marker") && !log.contains("window",true))
    val rejected=Files.createTempDirectory("fg-clean-")
    rejected.resolve("profile.json").writeText("broken-json")
    Disk(rejected).use {d->runCatching {d.read()};d.startSeparate(false)}
    Disk(rejected).use {d->check(d.read()==Profile())}
    check(rejected.resolve("profile.json").readText()=="broken-json")
    check(books.size==7 && books.map {it.id}.distinct().size==7)
    for(book in books) {
        check(book.wordCount <= 3000)
        check(book.chapterStarts.first()==0 && book.chapterStarts.zipWithNext().all { (a,b)->a<b })
        check(book.sentences.map { it.id }.distinct().size==book.sentences.size)
        check(book.sentences.sumOf { englishWord.findAll(it.en).count() } == book.wordCount)
        val expected=Files.readString(java.nio.file.Paths.get("../content/literature/"+book.id.substringBeforeLast("-original-v1").substringBeforeLast("-")+".txt"))
        check(expected.trim().split(Regex("\\s+")).joinToString(" ") == book.sentences.joinToString(" ") {it.en})
        for(line in book.sentences) {
            val choices=englishWord.findAll(line.en.lowercase()).map { it.value }.distinct().toList()
            check(choices.size>=2 && line.ru.any {it in 'А'..'я'})
            check(choices.all {line.gloss(it).isNotBlank()}) { "Missing gloss: ${book.id}/${line.id}" }
            val key=book.id+"/"+line.id
            val first=choices.last()
            val second=choices.first()
            val selected=Profile().hint(key,first).hint(key,first).hint(key,second).hint(key,"extra")
            check(selected.hints[key]==setOf(first,second))
        }
    }
    check(books.none {it.id==adaptedWindowId})
    Disk(root).use { disk ->
        val oldProfile=disk.read().copy(book=adaptedWindowId,positions=mapOf(adaptedWindowId to 27),
            answers=mapOf("$adaptedWindowId/1" to "мой старый перевод"))
        disk.save(oldProfile)
        val session=Session(disk,disk.read())
        check(session.book==originalBook && session.position==0)
        val other=books.first()
        session.update(session.p.copy(book=other.id,positions=session.p.positions+(other.id to 3)))
        session.update(session.p.copy(book=originalBook.id))
        check(session.position==0 && session.p.answers==oldProfile.answers && session.p.words==oldProfile.words)
        check(disk.read().positions[other.id]==3)
        val firstEnd=other.chapterEnd(0)
        session.update(session.p.copy(book=other.id,positions=session.p.positions+(other.id to firstEnd)))
        check(session.book.chapterAt(session.position)==1)
        check(other.chapters.first()==other.sentences.take(firstEnd))
        val strokes=listOf(Stroke(1,4f,listOf(Mark(.15f,.2f),Mark(.55f,.75f))))
        session.word(Word("hen","курочка",other.sentences.first().en,other.title,strokes))
        session.update(session.p.copy(book=originalBook.id))
        check(disk.read().words.getValue("hen").strokes==strokes)

    }
    for(book in books)check(book.sentences.isNotEmpty() && book.sentences.all {it.en.isNotBlank() && it.ru.isNotBlank()})
    var hints=Profile()
    for(line in originalBook.sentences.take(5)){
        val key=originalBook.id+"/"+line.id
        val words=Regex("[A-Za-z-]+").findAll(line.en.lowercase()).map {it.value}.filter {it in dictionary}.distinct().take(2).toList()
        check(words.size==2 && hints.hints[key].isNullOrEmpty())
        for(word in words) hints=hints.hint(key,word).hint(key,word)
        check(hints.hints[key]?.size==2 && hints.hint(key,"another")==hints)
    }
    check(hints.hints.size==5)
    check(dictionary.isNotEmpty())
}
fun main(){verifyProfiles();println("PASS: profile import, backup, repeat import, corrupt input, fallback, hints, review, drawing, draft, catalog.")}




