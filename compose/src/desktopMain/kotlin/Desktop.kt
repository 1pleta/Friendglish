import com.google.gson.*
import com.google.gson.reflect.TypeToken
import java.nio.file.*
import java.nio.channels.FileChannel
import java.time.LocalDate
import java.util.Base64

val codec = GsonBuilder().setPrettyPrinting().create()
inline fun <reified T> Gson.decodeFromString(text:String):T = fromJson(text, object:TypeToken<T>(){}.type)
private fun resource(name:String) = checkNotNull(Profile::class.java.getResourceAsStream("/"+name)).bufferedReader().use { it.readText().removePrefix("\uFEFF") }
const val adaptedWindowId = "open-window-1914-adapted-v1"
val books by lazy {
    listOf("little-red-hen", "peter-rabbit", "open-window", "jumping-frog",
        "tell-tale-heart", "quest-of-iranon", "prophets-paradise").map {
        codec.decodeFromString<Book>(resource("literature/$it.json"))
    }
}
val originalBook get() = books.first { it.id == "open-window-1914-original-v1" }
val dictionary by lazy {
    codec.decodeFromString<Map<String,String>>(resource("dictionary.json")) +
        codec.decodeFromString<Map<String,String>>(resource("literature/glossary.json"))
}
fun Line.gloss(word: String) = hints[word] ?: dictionary[word].orEmpty()
fun today() = LocalDate.now().toEpochDay()

class Disk(private val root:Path) : AutoCloseable {
    private val dir=Files.createDirectories(root.resolve("Compose"))
    private val channel=FileChannel.open(dir.resolve("session.lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE)
    private val lock=checkNotNull(channel.tryLock()) { "Friendglish уже открыт" }
    private val primary=dir.resolve("profile.json")
    private val deferred=dir.resolve("profile-deferred.json")
    private var file=primary

    private fun log(source:String, stage:String, problem:Exception?=null) {
        // Only fixed stage/source identifiers and exception types belong in this log.
        val diagnostic=listOfNotNull(java.time.Instant.now().toString(),source,stage,
            problem?.javaClass?.simpleName,problem?.cause?.javaClass?.simpleName).joinToString(" ")
        runCatching { Files.writeString(dir.resolve("startup.log"),diagnostic+System.lineSeparator(),
            StandardOpenOption.CREATE,StandardOpenOption.APPEND) }
    }
    private fun loadCompose(path:Path):Profile {
        val obj=JsonParser.parseString(decodeProfile(Files.readAllBytes(path))).asJsonObject
        require(obj.get("schema")?.asInt==3)
        return codec.fromJson(obj,Profile::class.java)
    }
    fun read():Profile {
        file=primary
        if(Files.exists(primary)) return try {loadCompose(primary)} catch(e:Exception) {
            log("compose","read",e);throw e
        }
        val candidates=listOf(root.resolve("profile.json"),root.resolve("profile.bak")).filter { !Files.notExists(it) }
        if(candidates.isEmpty() && !Files.exists(deferred)) return Profile()
        if(Files.exists(deferred)) throw ImportUnavailable()
        return importLegacy(candidates)
    }
    fun retry():Profile {
        if(Files.exists(primary)) return read()
        return importLegacy(listOf(root.resolve("profile.json"),root.resolve("profile.bak")).filter { !Files.notExists(it) })
    }
    fun startSeparate(postpone:Boolean):Profile {
        check(Files.notExists(primary))
        val profile=if(Files.exists(deferred)) loadCompose(deferred) else Profile()
        file=if(postpone) deferred else primary
        save(profile)
        return profile
    }
    private fun importLegacy(candidates:List<Path>):Profile {
        for(path in candidates) {
            val source=if(path.fileName.toString()=="profile.json") "wpf-main" else "wpf-backup"
            var stage="read"
            try {
                val raw=Files.readAllBytes(path)
                stage="decode"
                val text=decodeProfile(raw)
                stage="json"
                val obj=JsonParser.parseString(text).asJsonObject
                stage="schema"
                val imported=migrate(obj)
                stage="backup"
                Files.write(Files.createTempFile(dir,"wpf-backup-", ".json"),raw)
                file=primary
                stage="save"
                save(imported)
                log(source,"imported")
                return imported
            } catch(e:Exception) { log(source,stage,e) }
        }
        throw ImportUnavailable()
    }
    fun save(p:Profile) {
        val temp=Files.createTempFile(dir,"profile-", ".tmp")
        try {
            java.io.FileOutputStream(temp.toFile()).use { it.write(codec.toJson(p).encodeToByteArray()); it.fd.sync() }
            Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
        } finally { Files.deleteIfExists(temp) }
    }
    override fun close() { lock.release();channel.close() }
}
class ImportUnavailable:Exception()
fun decodeProfile(raw:ByteArray):String {
    val prefix=raw.take(4).map {it.toInt() and 255}
    val charset=when {
        prefix.take(2)==listOf(0xff,0xfe) -> Charsets.UTF_16LE
        prefix.take(2)==listOf(0xfe,0xff) -> Charsets.UTF_16BE
        else -> Charsets.UTF_8
    }
    return charset.newDecoder().decode(java.nio.ByteBuffer.wrap(raw)).toString().removePrefix("\uFEFF")
}
fun migrate(old:JsonObject):Profile {
    fun field(name:String)=old.entrySet().firstOrNull { it.key.equals(name,true) }?.value
    fun str(name:String)=field(name)?.takeUnless { it.isJsonNull }?.asString
    require((str("Version")?.toInt() ?: 0) in 0..2)
    require(old.keySet().any { it.equals("Position",true)||it.equals("Words",true)||it.equals("Reviews",true) })
    val position=str("Position")?.toInt() ?: 0
    require(position in 0..102)
    val words=field("Words") as? JsonObject ?: JsonObject()
    return Profile(theme=str("Theme") ?: "Cozy",level=str("Level") ?: "",book=originalBook.id,
        positions=mapOf(adaptedWindowId to position),legacy=old.toString(),quiet=str("Quiet")?.toBooleanStrictOrNull() ?: true,
        reminderMinutes=str("Interval")?.toIntOrNull() ?: 60,
        words=words.entrySet().filter { it.value.isJsonPrimitive && it.value.asJsonPrimitive.isString }.associate { (k,v)->k.lowercase() to Word(k,v.asString) })
}
object Speech {
    private var child:Process?=null
    private fun encodedScript(script:String)=Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
    private fun process(script:String)=ProcessBuilder("powershell.exe","-NoProfile","-NonInteractive","-EncodedCommand",encodedScript(script))
    private val init="Add-Type -AssemblyName System.Speech; \$s=New-Object System.Speech.Synthesis.SpeechSynthesizer;"
    fun voices():List<String> {
        val p=process(init+"[Console]::OutputEncoding=[Text.Encoding]::UTF8; \$s.GetInstalledVoices() | Where-Object { \$_.Enabled -and \$_.VoiceInfo.Culture.TwoLetterISOLanguageName -eq 'en' } | ForEach-Object { \$_.VoiceInfo.Name }").start()
        return p.inputStream.bufferedReader(Charsets.UTF_8).use { it.readLines() }.filter { it.isNotBlank() }
    }
    @Synchronized fun start(text:String,voice:String,rate:Int):Process {
        stop()
        require(voice.isNotBlank()) { "Добавьте английский голос в параметрах речи Windows." }
        val cmd=process(init+"\$ErrorActionPreference='Stop'; \$s.SelectVoice(\$env:FG_VOICE); \$s.Rate=[int]\$env:FG_RATE; \$s.Speak([Text.Encoding]::UTF8.GetString([Convert]::FromBase64String([Console]::ReadLine())));")
        cmd.environment()["FG_VOICE"]=voice
        cmd.environment()["FG_RATE"]=rate.coerceIn(-10,10).toString()
        return cmd.start().also { child=it; it.outputStream.bufferedWriter().use { w->w.write(Base64.getEncoder().encodeToString(text.encodeToByteArray()));w.newLine() } }
    }
    @Synchronized fun stop() { child?.destroyForcibly();child=null }
}


