package org.friendglish.reader

import Book
import Word
import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

internal class Collection(context: Context) {
    private val gson = Gson()
    private val assets = context.assets
    private fun read(name: String) = assets.open("literature/$name").bufferedReader(Charsets.UTF_8)
    val books = assets.list("literature").orEmpty()
        .filter { it.endsWith(".json") && it != "glossary.json" }
        .map { name -> read(name).use { gson.fromJson(it, Book::class.java) } }
        .sortedWith(compareBy({it.level}, {it.title}))
    val glossary: Map<String,String> = read("glossary.json").use {
        gson.fromJson(it, object: TypeToken<Map<String,String>>(){}.type)
    }
}

internal class Progress(private val prefs: android.content.SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("reading-v1", Context.MODE_PRIVATE))
    fun lastBook(books: List<Book>) = text("book").let { id -> books.firstOrNull { it.id == id } }
    private val gson = Gson()
    private var revision by mutableIntStateOf(0)
    fun text(key: String, default: String = ""): String {
        revision
        return prefs.getString(key, default) ?: default
    }
    fun put(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
        revision++
    }
    fun position(book: Book) = (text("position/"+book.id).toIntOrNull() ?: 0).coerceIn(0,book.sentences.size)
    fun hints(key: String) = text("hints/"+key).split('|').filter { it.isNotEmpty() }
    fun reveal(key: String, word: String): Boolean {
        val seen=hints(key)
        if(word in seen) return true
        if(seen.size>=2) return false
        put("hints/"+key,(seen+word).joinToString("|"))
        return true
    }
    fun saved(word:String) = text("word/"+word).isNotEmpty()
    fun save(word:Word) = put("word/"+word.en,gson.toJson(word))
    fun words(): List<Word> {
        revision
        return prefs.all.filterKeys { it.startsWith("word/") }.values
            .map { gson.fromJson(it as String,Word::class.java) }.sortedBy { it.en }
    }
}

class ReaderActivity : ComponentActivity() {
    private var speech: TextToSpeech? = null
    private var ready by mutableStateOf(false)
    private var openReading by mutableIntStateOf(0)
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        val progress=Progress(this)
        openReading = state?.getInt("pendingReminder") ?: 0
        if (intent.action == StudyReminders.OPEN) { openReading++; intent.action = null }
        StudyReminders.schedule(this, progress)
        val updates = androidx.lifecycle.ViewModelProvider(this)[AndroidUpdates::class.java]
        updates.checkAtStartup()
        speech=TextToSpeech(applicationContext) { status ->
            runOnUiThread {
                val tts=speech
                if(status==TextToSpeech.SUCCESS && tts!=null) {
                    val voice=tts.voices.orEmpty().filter { it.locale.language=="en" && !it.isNetworkConnectionRequired &&
                        "notInstalled" !in it.features.orEmpty() }.maxByOrNull { it.quality }
                    ready=voice!=null && tts.setVoice(voice)==TextToSpeech.SUCCESS
                }
            }
        }
        setContent {
            var result by remember { mutableStateOf<Result<Collection>?>(null) }
            LaunchedEffect(Unit) { result=withContext(Dispatchers.IO) { runCatching { Collection(applicationContext) } } }
            val library=result?.getOrNull()
            if(library==null) Loading(result?.exceptionOrNull()!=null)
            else ReaderApp(library,progress,updates,openReading,{ openReading = 0 },::speak) { speech?.stop() }
        }
    }
    private fun speak(text:String) {
        if(!ready || speech?.speak(text,TextToSpeech.QUEUE_FLUSH,null,"reading")!=TextToSpeech.SUCCESS)
            Toast.makeText(this,"Выберите в настройках синтеза речи Android установленный английский голос для офлайн-чтения.",Toast.LENGTH_LONG).show()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("pendingReminder", openReading)
    }
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.action == StudyReminders.OPEN) openReading++
    }
    override fun onStart() { super.onStart(); StudyReminders.readingAppVisible = true }
    override fun onStop() { StudyReminders.readingAppVisible = false; speech?.stop(); super.onStop() }
    override fun onDestroy() { speech?.shutdown(); speech=null;super.onDestroy() }
}