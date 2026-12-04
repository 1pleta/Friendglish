val englishWord = Regex("[\\p{L}]+(?:['’-][\\p{L}]+)*")
data class Line(val id: Int, val en: String, val ru: String, val hints: Map<String,String>)
data class Book(
    val id: String, val title: String, val author: String, val level: String,
    val year: Int, val genre: String, val description: String, val source: String,
    val rights: String, val wordCount: Int, val chapterStarts: List<Int>, val sentences: List<Line>
) {
    fun chapterEnd(index: Int) = chapterStarts.getOrNull(index + 1) ?: sentences.size
    fun chapterAt(position: Int) = chapterStarts.indexOfLast { it <= position }
    val chapters get() = chapterStarts.mapIndexed { i, start -> sentences.subList(start, chapterEnd(i)) }
}
data class Mark(val x: Float, val y: Float)
data class Stroke(val color: Int, val width: Float, val points: List<Mark>)
data class Attempt(val day: Long, val grade: Int)
data class Word(val en: String, val ru: String, val example: String="", val source: String="", val strokes: List<Stroke> = emptyList(), val status: String="Новое", val due: Long=0, val history: List<Attempt> = emptyList(), val added: Long=0) {
    fun review(day: Long, grade: Int): Word {
        val interval = when(grade) { 0 -> 1; 1 -> 2; 2 -> 4; else -> 8 }
        return copy(due=day+interval, history=history+Attempt(day,grade), status=if(grade==3) "Запомнил" else "Изучаю")
    }
}
data class Profile(val schema: Int=3, val theme: String="Cozy", val level: String="", val book: String="", val positions: Map<String,Int> = emptyMap(), val answers: Map<String,String> = emptyMap(), val revealed: Set<String> = emptySet(), val hints: Map<String,Set<String>> = emptyMap(), val words: Map<String,Word> = emptyMap(), val days: Map<String,Int> = emptyMap(), val listeningSeconds:Long=0, val activeSeconds: Long=0, val motion: Boolean=true, val legacy: String?=null, val voice: String="", val speed: Int=0, val quiet: Boolean=true, val reminderMinutes:Int=60) {
    fun hint(key:String, word:String): Profile {
        val seen=hints[key].orEmpty()
        return if(word in seen || seen.size>=2) this else copy(hints=hints+(key to (seen+word)))
    }
}
val levels = listOf("A1","A2","B1","B2","C1","C2")
val levelNames = listOf("Начинаю с простых фраз","Читаю короткие истории","Понимаю основной сюжет","Разбираю детали повествования","Понимаю подтекст","Различаю оттенки авторского стиля")


