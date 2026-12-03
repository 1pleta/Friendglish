import java.nio.file.Files
import kotlin.io.path.*
fun verifyProfiles() {
    val root=Files.createTempDirectory("friendglish-test-")
    val old=root.resolve("profile.json")
    val fixture="""{"Version":2,"Theme":"Garage","Position":2,"Level":"B1","Words":{"Window":"окно"},"Reviews":{"1-2":{"Drawing":"old-data","Translation":"Мой перевод"}},"Extra":"future"}"""
    old.writeText(fixture)
    Disk(root).use { disk->
        val p=disk.read()
        check(p.theme=="Garage" && p.positions[originalBook.id]==2 && p.words["window"]?.ru=="окно")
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
    Disk(bad).use {check(it.read().positions[originalBook.id]==2)}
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
        check(d.retry().positions[originalBook.id]==2)
    }
    check(pending.resolve("Compose/profile-deferred.json").readText().contains("C1"))
    val log=pending.resolve("Compose/startup.log").readText()
    check(!log.contains("private-marker") && !log.contains("window",true))
    val rejected=Files.createTempDirectory("fg-clean-")
    rejected.resolve("profile.json").writeText("broken-json")
    Disk(rejected).use {d->runCatching {d.read()};d.startSeparate(false)}
    Disk(rejected).use {d->check(d.read()==Profile())}
    check(rejected.resolve("profile.json").readText()=="broken-json")
    check(books.size==6 && books.map {it.id}.distinct().size==6)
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




