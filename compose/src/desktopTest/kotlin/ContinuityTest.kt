import java.nio.file.Files
import kotlin.test.*

class ContinuityTest {
    @Test fun reopenProfile() {
        val root = Files.createTempDirectory("fg0082-reading")
        val book = books.last()
        val key = book.id + "/" + book.sentences[2].id
        Disk(root).use { disk ->
            val initial = Session(disk, disk.read())
            assertEquals("Notebook", initial.page)
            initial.update(initial.p.copy(book = book.id, positions = mapOf(book.id to 2),
                answers = mapOf(key to "черновик"), hints = mapOf(key to setOf("the", "and"))))
        }
        Disk(root).use { disk ->
            val session = Session(disk, disk.read())
            assertEquals("Learn", session.page)
            assertEquals(book.id, session.book.id)
            assertEquals(2, session.position)
            assertEquals("черновик", session.p.answers[key])
            assertEquals(2, session.p.hints[key]?.size)
            assertEquals("Notebook", Session(disk, session.p.copy(book = "removed-edition")).page)
        }
    }
}
