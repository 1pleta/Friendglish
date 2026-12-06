import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class MagnifierTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun buttonAfterReferenceTranslation() {
        Disk(Files.createTempDirectory("magnifier")).use { disk ->
            val key=originalBook.id+"/"+originalBook.sentences.first().id
            val session=Session(disk,Profile(level="B1",theme="Terminal",revealed=setOf(key),motion=false))
            session.page="Learn"
            val scene=ImageComposeScene(1000,700){Screen(session)}
            try {
                var time=0L
                fun frames() { repeat(18){ time+=16_000_000; scene.render(time).close() } }
                fun click(x:Float,y:Float) {
                    scene.sendPointerEvent(PointerEventType.Press,Offset(x,y))
                    scene.sendPointerEvent(PointerEventType.Release,Offset(x,y))
                    frames()
                }
                frames()
                click(400f,229f) // Magnifier, after revealing the reference.
                click(390f,320f) // "presently" from the list
                assertEquals(0,session.p.hints[key].orEmpty().size)
                click(550f,214f)
                assertEquals(setOf("presently"),session.p.hints[key])
                click(645f,160f) // Save to My Words.
                assertEquals("скоро",session.p.words["presently"]?.ru)
                click(850f,300f)
                click(220f,103f) // "My" directly in the English text.
                click(283f,214f)
                assertEquals(setOf("presently","my"),session.p.hints[key])
            } finally { scene.close() }
        }
    }
}

