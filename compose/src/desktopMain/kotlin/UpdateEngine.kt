import com.google.gson.JsonParser
import java.net.URI
import java.net.HttpURLConnection
import java.nio.file.*
import java.security.*
import java.security.spec.X509EncodedKeySpec
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.util.Locale

const val projectUrl="https://github.com/1pleta/Friendglish"
const val initialVersion="0.3.0.12"
data class ReleaseFile(val path:String,val size:Long,val hash:String,val url:String)
data class UpdatePlan(val version:String,val notes:String,val all:List<ReleaseFile>,val changed:List<ReleaseFile>,val fallback:String,val fullSize:Long,val fullHash:String) {
    val bytes get()=changed.sumOf {it.size}
}
fun versionParts(v:String):List<Int> {
    require(v.matches(Regex("""(0|[1-9][0-9]{0,5})(\.(0|[1-9][0-9]{0,5})){2,3}""")))
    return (v.split(".").map {it.toInt()}+0).take(4)
}
fun compareVersions(a:String,b:String):Int = versionParts(a).zip(versionParts(b)).map {(x,y)->x.compareTo(y)}.firstOrNull {it!=0} ?: 0
fun digest(path:Path):String {
    val hash=MessageDigest.getInstance("SHA-256")
    Files.newInputStream(path).use {input->val buf=ByteArray(65536);while(true){val n=input.read(buf);if(n<0)break;hash.update(buf,0,n)}}
    return java.util.HexFormat.of().formatHex(hash.digest())
}
fun safeRelative(name:String):String {
    require(name=="Friendglish.exe" || name=="version.txt" || name.startsWith("app/") || name.startsWith("runtime/"))
    for(part in name.split("/")){
        require(part.matches(Regex("[A-Za-z0-9_+.,()@ -]{1,180}")) && !part.endsWith('.') && !part.endsWith(' '))
        require(part.substringBefore('.').uppercase(Locale.ROOT) !in listOf("CON","PRN","AUX","NUL","CLOCK$")+(1..9).flatMap {listOf("COM"+it,"LPT"+it)})
    }
    return name
}
fun installationRoot():Path?=System.getProperty("jpackage.app-path")?.let {Path.of(it).toAbsolutePath().normalize().parent}
fun installedVersion(root:Path):String=Files.readString(root.resolve("version.txt")).trim().also {versionParts(it)}
interface ReleaseSource {fun open(url:String):InputStream}
object GithubRelease:ReleaseSource {
    override fun open(url:String):InputStream {
        var uri=URI(url)
        require(url.startsWith(projectUrl+"/releases/"))
        repeat(5){
            require(uri.scheme=="https" && uri.userInfo==null && uri.port in listOf(-1,443) && (uri.host=="github.com" || uri.host in listOf("release-assets.githubusercontent.com","objects.githubusercontent.com")))
            val c=uri.toURL().openConnection() as HttpURLConnection
            c.connectTimeout=7000;c.readTimeout=20000;c.instanceFollowRedirects=false
            if(c.responseCode in 300..399){val next=c.getHeaderField("Location");c.disconnect();uri=uri.resolve(next)}
            else {if(c.responseCode!=200){c.disconnect();error("Релиз недоступен")};return c.inputStream}
        }
        error("Слишком много перенаправлений")
    }
}
fun ReleaseSource.small(url:String,limit:Int):ByteArray=open(url).use {it.readNBytes(limit+1).also {b->require(b.size<=limit)}}
class LocalRelease(private val folder:Path):ReleaseSource {
    override fun open(url:String):InputStream {
        val name=URI(url).path.substringAfterLast('/')
        require(name.matches(Regex("[0-9a-f]{64}\\.bin|update-manifest\\.(json|sig)|Friendglish-win-x64\\.zip")))
        return Files.newInputStream(folder.resolve(name))
    }
}
fun configuredRelease():ReleaseSource=System.getenv("FRIENDGLISH_UPDATE_FOLDER")?.let {LocalRelease(Path.of(it))} ?: GithubRelease
class UpdateEngine(val root:Path,val source:ReleaseSource=configuredRelease()){
    private val key=UpdateEngine::class.java.getResourceAsStream("/update-public.der")!!.use {it.readBytes()}
    fun check():UpdatePlan?{
        val base=projectUrl+"/releases/latest/download/"
        val raw=source.small(base+"update-manifest.json",2_000_000)
        val signature=source.small(base+"update-manifest.sig",64)
        val verifier=Signature.getInstance("Ed25519")
        verifier.initVerify(KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(key)))
        verifier.update(raw)
        require(verifier.verify(signature)){"Подпись обновления недействительна"}
        val json=JsonParser.parseString(raw.decodeToString()).asJsonObject
        val v=json["version"].asString
        val current=installedVersion(root)
        if(compareVersions(v,current)<=0)return null
        val prefix=projectUrl+"/releases/download/v"+v+"/"
        val full=json["fullUrl"].asString.also {require(it==prefix+"Friendglish-win-x64.zip")}
        require(compareVersions(current,json["minimumVersion"].asString)>=0){"Требуется полный дистрибутив: "+full}
        val all=json["files"].asJsonArray.map {el->
            val f=el.asJsonObject
            val hash=f["sha256"].asString.also {require(it.matches(Regex("[0-9a-f]{64}")))}
            val url=f["url"].asString.also {require(it==prefix+hash+".bin")}
            ReleaseFile(safeRelative(f["path"].asString),f["size"].asLong.also {require(it in 0..2_000_000_000L)},hash,url)
        }
        require(all.size in 3..2000 && all.map {it.path.lowercase()}.distinct().size==all.size && all.sumOf {it.size}<=4_000_000_000L)
        require(all.map {it.path}.containsAll(listOf("Friendglish.exe","version.txt","app/Friendglish.cfg")))
        val fullSize=json["fullSize"].asLong.also {require(it in 1..4_000_000_000L)}
        val fullHash=json["fullSha256"].asString.also {require(it.matches(Regex("[0-9a-f]{64}")))}
        return UpdatePlan(v,json["changelog"].asString,all,all.filterNot {matches(local(it.path),it)},full,fullSize,fullHash)
    }
    private fun local(name:String):Path {
        var p=root
        for(part in safeRelative(name).split("/")){
            p=p.resolve(part)
            if(Files.exists(p,LinkOption.NOFOLLOW_LINKS)){
                val a=Files.readAttributes(p,java.nio.file.attribute.BasicFileAttributes::class.java,LinkOption.NOFOLLOW_LINKS)
                require(!a.isSymbolicLink && !a.isOther){"Ссылка в каталоге установки"}
            }
        }
        return p
    }
    private fun matches(path:Path,f:ReleaseFile)=Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)&&Files.size(path)==f.size&&digest(path)==f.hash
    fun stage(plan:UpdatePlan,full:Boolean=false,progress:(Long)->Unit):Path {
        val tx=Files.createTempDirectory(root.parent,".friendglish-update-")
        try {
            val image=Files.createDirectory(tx.resolve("next"))
            var done=0L
            val changes=plan.changed.toSet()
            if(full){
                val zip=tx.resolve("full.zip")
                source.open(plan.fallback).use {input->Files.newOutputStream(zip).use {out->
                    val buffer=ByteArray(65536)
                    while(true){val n=input.read(buffer);if(n<0)break;done+=n;require(done<=plan.fullSize);out.write(buffer,0,n);progress(done)}
                }}
                require(done==plan.fullSize && digest(zip)==plan.fullHash)
                java.util.zip.ZipFile(zip.toFile()).use {archive->
                    for(f in plan.all){
                        val entry=requireNotNull(archive.getEntry("Friendglish/"+f.path))
                        require(entry.size==f.size)
                        val path=image.resolve(f.path);Files.createDirectories(path.parent)
                        archive.getInputStream(entry).use {Files.copy(it,path)}
                        require(matches(path,f))
                    }
                }
                Files.delete(zip)
                require(installedVersion(image)==plan.version)
                return tx
            }
            for(f in plan.all){
                val target=image.resolve(f.path);Files.createDirectories(target.parent)
                if(f in changes)source.open(f.url).use {input->Files.newOutputStream(target,StandardOpenOption.CREATE_NEW).use {out->
                    val buf=ByteArray(65536);var count=0L
                    while(true){val n=input.read(buf);if(n<0)break;count+=n;require(count<=f.size);out.write(buf,0,n);done+=n;progress(done)}
                }} else Files.copy(local(f.path),target)
                require(matches(target,f)){"Не совпали размер или SHA-256"}
            }
            require(installedVersion(image)==plan.version)
            return tx
        }catch(e:Exception){tx.toFile().deleteRecursively();throw e}
    }
}


