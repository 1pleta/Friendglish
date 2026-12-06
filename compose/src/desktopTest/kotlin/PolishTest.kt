import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import java.nio.file.Files
import java.nio.file.Paths
import kotlin.test.Test

class PolishTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun screens(){
        Disk(Files.createTempDirectory("fg004-ui")).use { disk ->
            val s=Session(disk,Profile(level="B1",motion=false))
            for(theme in listOf("Garage","Cozy","Terminal")){
                s.update(s.p.copy(theme=theme))
                for(width in listOf(1060,800)){
                    for(page in listOf("Home","Learn","My Words","Notebook","Settings")){
                        s.page=page
                        val scene=ImageComposeScene(width,760){Screen(s)}
                        try {
                            scene.render().use { img ->
                                if((page=="Home" || page=="Settings" || page=="Notebook") && width==1060){
                                    val out=Paths.get("build","fg005")
                                    Files.createDirectories(out)
                                    Files.write(out.resolve(theme+"-"+page+".png"),img.encodeToData()!!.bytes)
                                }
                            }
                            if(page=="Learn" && width==1060){
                                val pt=Offset(if(theme=="Garage")224f else 201f,104f)
                                scene.sendPointerEvent(PointerEventType.Press,pt)
                                scene.sendPointerEvent(PointerEventType.Release,pt)
                                for(frame in 0..14) scene.render(1_000_000_000L+frame*16_000_000L).close()
                                scene.render().use {img -> Files.write(Paths.get("build","fg005",theme+"-learn.png"),img.encodeToData()!!.bytes)}
                            }
                        } finally {scene.close()}
                    }
                }
            }
        }
    }
}



