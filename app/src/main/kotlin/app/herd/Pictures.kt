package app.herd

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val cache = LruCache<String, ImageBitmap>(120)

/** A picture made by motions/thumbs.py during the build. */
@Composable
fun Picture(name: String, modifier: Modifier = Modifier) {
    val assets = LocalContext.current.assets
    var image by remember(name) { mutableStateOf(cache.get(name)) }
    LaunchedEffect(name) {
        if (image == null) image = withContext(Dispatchers.IO) {
            runCatching { assets.open("thumbs/$name.webp").use { BitmapFactory.decodeStream(it).asImageBitmap() } }.getOrNull()
        }?.also { cache.put(name, it) }
    }
    val shown = image
    if (shown != null) Image(shown, null, modifier) else Box(modifier)
}

@Composable
fun MuscleTile(name: String, active: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.width(80.dp).clip(shape).background(Color.White).border(2.dp, if (active) Cobalt else Color.White, shape)
            .selectable(active, onClick = onClick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Picture("muscle-$name", Modifier.size(64.dp))
        Text(name, color = if (active) Cobalt else Ink, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center)
    }
}
