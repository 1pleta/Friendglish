import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

private data class Jacket(val color: Color, val emblem: String, val shortTitle: String)
private val jackets = mapOf(
    "little-red-hen" to Jacket(Color(0xFF864031), "🌾", "THE LITTLE RED HEN"),
    "peter-rabbit" to Jacket(Color(0xFF395D4B), "🐇", "PETER RABBIT"),
    "open-window" to Jacket(Color(0xFF3F5871), "🪟", "THE OPEN WINDOW"),
    "jumping-frog" to Jacket(Color(0xFF426044), "🐸", "CALAVERAS COUNTY"),
    "tell-tale-heart" to Jacket(Color(0xFF613144), "♥", "THE TELL-TALE HEART"),
    "quest-of-iranon" to Jacket(Color(0xFF53406C), "☾", "IRANON"),
    "prophets-paradise" to Jacket(Color(0xFF685329), "🎭", "PROPHETS’ PARADISE")
)
@Composable fun BookCover(book: Book) {
    val jacket = jackets.getValue(book.id.substringBeforeLast("-original-v1").substringBeforeLast("-"))
    val paper = Color(0xFFFFE9BE)
    Box(Modifier.size(86.dp,122.dp).background(jacket.color,RoundedCornerShape(3.dp)).padding(5.dp)
        .border(1.dp,paper.copy(alpha=.65f)).padding(6.dp)) {
        Text(book.level, color=paper, fontSize=10.sp)
        Text(jacket.emblem,Modifier.align(Alignment.Center),color=paper,fontSize=27.sp)
        Text(jacket.shortTitle,Modifier.align(Alignment.BottomStart),color=paper,fontFamily=FontFamily.Serif,
            fontWeight=FontWeight.Bold,fontSize=9.sp,lineHeight=10.sp)
    }
}
