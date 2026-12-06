import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.*
import androidx.compose.ui.scene.*
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Density
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class DrawingTest {
    private class TestScene(width: Int, height: Int, density: Density = Density(1f), content: @Composable () -> Unit) {
        val roots = mutableListOf<PlatformRootForTest>()
        private val context = object : ComposeSceneContext {
            override val platformContext = object : PlatformContext by PlatformContext.Empty {
                override val rootForTestListener = object : PlatformContext.RootForTestListener {
                    override fun onRootForTestCreated(root: PlatformRootForTest) { roots.add(root) }
                    override fun onRootForTestDisposed(root: PlatformRootForTest) { roots.remove(root) }
                }
            }
        }
        private val scene = CanvasLayersComposeScene(density = density, size = IntSize(width, height), composeSceneContext = context)
        private val canvas = Canvas(ImageBitmap(width, height))
        init { scene.setContent(content) }
        fun render(time: Long) = scene.render(canvas, time)
        fun close() = scene.close()
    }
    private fun tree(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { tree(it) }

    @OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
    @Test fun enlargeFromWordList() {
        val word = Word("ink", "чернила", strokes = listOf(Stroke(1, 9f, listOf(Mark(.1f,.2f), Mark(.8f,.7f)))))
        Disk(java.nio.file.Files.createTempDirectory("word-pictures")).use { disk ->
            for (theme in listOf("Cozy", "Garage", "Terminal")) {
                val session = Session(disk, Profile(theme = theme, level = "B1", motion = false, words = mapOf("ink" to word)))
                session.page = "My Words"
                val scene = TestScene(1100, 820) { Screen(session) }
                try {
                    var time = 0L
                    fun render() { repeat(18) { time += 16_000_000; scene.render(time) } }
                    fun picture(label: String) = scene.roots.flatMap { tree(it.semanticsOwner.rootSemanticsNode) }
                        .single { label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
                    render()
                    val preview = picture("Рисунок слова ink")
                    val small = preview.boundsInRoot
                    assertTrue(small.width > 300f)
                    assertTrue(preview.config[SemanticsActions.OnClick].action!!.invoke())
                    render()
                    val large = picture("Увеличенный рисунок слова ink").boundsInRoot
                    assertTrue(large.width > 1.5f * small.width)
                    assertEquals(small.width / small.height, large.width / large.height, .03f)
                    assertEquals(word, session.p.words["ink"])
                } finally { scene.close() }
            }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
    @Test fun clearCancelUndoAndSave() {
        val source = Word("ink", "чернила", strokes = listOf(Stroke(3, 5f, listOf(Mark(.1f, .1f), Mark(.8f, .9f)))))
        for (dpi in listOf(1f, 1.5f, 2f)) {
            var saved: Word? = null
            val scene = TestScene((1000*dpi).toInt(), (720*dpi).toInt(), Density(dpi)) {
                Drawing(source, {}, { saved = it })
            }
            try {
                var time = 0L
                fun render() { repeat(3) { time += 32_000_000; scene.render(time) } }
                fun click(text: String) {
                    val nodes = scene.roots.flatMap { tree(it.semanticsOwner.rootSemanticsNode) }
                    val button = nodes.last { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true &&
                        SemanticsActions.OnClick in n.config }
                    assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
                    render()
                }
                render()
                click("Стереть всё")
                click("Оставить рисунок")
                click("Сохранить")
                assertEquals(source, saved)
                click("Стереть всё")
                click("Стереть всё")
                click("Сохранить")
                assertEquals(emptyList(), saved?.strokes)
                click("Отменить штрих")
                click("Сохранить")
                assertEquals(source, saved)
            } finally { scene.close() }
        }
    }
}
