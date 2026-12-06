import java.awt.AWTEvent
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.nio.file.*
import java.util.Base64
import com.google.gson.JsonParser

class Activity:AutoCloseable {
    @Volatile private var last=System.nanoTime()
    private val listener=AWTEventListener {last=System.nanoTime()}
    init {Toolkit.getDefaultToolkit().addAWTEventListener(listener,AWTEvent.KEY_EVENT_MASK or AWTEvent.MOUSE_EVENT_MASK or AWTEvent.MOUSE_WHEEL_EVENT_MASK)}
    fun recent()=(System.nanoTime()-last)<60_000_000_000L
    override fun close(){Toolkit.getDefaultToolkit().removeAWTEventListener(listener)}
}
object Startup {
    private val key="HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    fun enabled()=ProcessBuilder("reg.exe","query",key,"/v","FriendglishCompose").start().waitFor()==0
    fun set(on:Boolean){
        val launcher=System.getProperty("jpackage.app-path") ?: error("Автозагрузка доступна из portable-сборки.")
        require(Files.isRegularFile(Paths.get(launcher)))
        val args=if(on)listOf("add",key,"/v","FriendglishCompose","/t","REG_SZ","/d","\""+launcher+"\"","/f") else listOf("delete",key,"/v","FriendglishCompose","/f")
        check(ProcessBuilder(listOf("reg.exe")+args).start().waitFor()==0){"Windows отклонила изменение автозагрузки"}
    }
}
data class ArchiveEntry(val text:String,val answer:String,val ink:String)
fun archive(profile:Profile):List<ArchiveEntry>{
    val obj=profile.legacy?.let {JsonParser.parseString(it).asJsonObject} ?: return emptyList()
    val entries=mutableListOf<ArchiveEntry>()
    fun com.google.gson.JsonObject.string(k:String)=get(k)?.takeUnless {it.isJsonNull}?.asString.orEmpty()
    val reviews=obj.get("Reviews")
    if(reviews?.isJsonObject==true)for((_,item) in reviews.asJsonObject.entrySet()) {
        if(!item.isJsonObject)continue
        val review=item.asJsonObject
        val block=review.get("Block")
        entries+=ArchiveEntry(if(block?.isJsonObject==true)block.asJsonObject.string("En") else "",review.string("Translation"),review.string("Drawing"))
    }
    val draft=obj.get("Draft")
    if(draft?.isJsonObject==true)entries+=ArchiveEntry("Черновик WPF",draft.asJsonObject.string("Text"),draft.asJsonObject.string("Ink"))
    return entries
}
fun inkImage(encoded:String):ByteArray {
    val script=checkNotNull(Profile::class.java.getResourceAsStream("/ink-preview.ps1")).bufferedReader().use {it.readText()}
    val p=ProcessBuilder("powershell.exe","-STA","-NoProfile","-NonInteractive","-EncodedCommand",Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))).start()
    p.outputStream.bufferedWriter().use {it.write(encoded);it.newLine()}
    val result=p.inputStream.bufferedReader().use {it.readText()}
    check(p.waitFor()==0){"Старый рисунок не удалось открыть"}
    return Base64.getDecoder().decode(result)
}

