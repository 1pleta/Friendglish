import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.*
import java.nio.file.*
import kotlinx.coroutines.*
import java.awt.SystemTray

// Standalone integration driver. Only run with a disposable LOCALAPPDATA and local signed feed.
@OptIn(ExperimentalComposeUiApi::class)
fun main(args:Array<String>){
    require(args.size==2 && System.getenv("FRIENDGLISH_UPDATE_FOLDER")!=null)
    val sandbox=Path.of(args[0]).toAbsolutePath()
    val data=Path.of(System.getenv("LOCALAPPDATA")).toAbsolutePath()
    require(data.startsWith(sandbox))
    val root=sandbox.resolve("Friendglish")
    System.setProperty("jpackage.app-path",root.resolve("Friendglish.exe").toString())
    Disk(data.resolve("Friendglish")).use {disk->
        val s=Session(disk,disk.read())
        runBlocking {s.updates.check(true)}
        check(s.updates.show)
        val captures=Files.createDirectories(Path.of(args[1]))
        for(theme in listOf("Cozy","Garage","Terminal")){
            s.update(s.p.copy(theme=theme,level="B1",motion=false))
            val scene=ImageComposeScene(1000,720){Screen(s)}
            try {
                repeat(20){scene.render(it*16_000_000L).close()}
                scene.render().use {Files.write(captures.resolve(theme+".png"),it.encodeToData()!!.bytes)}
            }finally{scene.close()}
        }
        Files.copy(data.resolve("Friendglish/Compose/profile.json"),sandbox.resolve("before.json"))
        application {
            if(SystemTray.isSupported()) Tray(painterResource("Puffy.png"),tooltip="Friendglish update test")
            LaunchedEffect(Unit){
                delay(300)
                Files.writeString(sandbox.resolve("tray.txt"),SystemTray.isSupported().toString())
                s.updates.install(s){exitApplication()}
                if(!s.updates.busy){error(s.updates.status)}
            }
        }
    }
}
