package app.herd

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as Tone
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.herd.player.Exercise
import java.text.DateFormat
import java.util.Date

private fun newImage(context: Context): Uri? = context.contentResolver.insert(
    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
    ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "herd-${System.currentTimeMillis()}.jpg")
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Herd")
    },
)

/** A 9:16 card: the photo, the trained muscles and the numbers of the workout. */
private fun card(context: Context, uri: Uri, record: Record, exercises: List<Exercise>): Bitmap {
    val photo = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        d.setTargetSampleSize(maxOf(1, minOf(info.size.width, info.size.height) / 1080))
    }
    val out = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val scale = maxOf(1080f / photo.width, 1920f / photo.height)
    val w = photo.width * scale
    val h = photo.height * scale
    c.drawBitmap(photo, null, RectF((1080 - w) / 2, (1920 - h) / 2, (1080 + w) / 2, (1920 + h) / 2), paint)
    fun shade(from: Float, to: Float, start: Int, end: Int) {
        c.drawRect(0f, from, 1080f, to, Paint().apply { shader = LinearGradient(0f, from, 0f, to, start, end, Shader.TileMode.CLAMP) })
    }
    shade(0f, 320f, 0xB0000000.toInt(), 0)
    shade(1100f, 1920f, 0, 0xF0000000.toInt())
    fun text(s: String, x: Float, y: Float, size: Float, color: Int = Color.WHITE, right: Boolean = false) {
        paint.color = color
        paint.textSize = size
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        c.drawText(s, x, y, paint)
    }
    // The logo of the app on its blue tile. The launcher picture has wide margins.
    paint.color = 0xFF0E3C6D.toInt()
    c.drawRoundRect(RectF(72f, 72f, 192f, 192f), 34f, 34f, paint)
    val logo = BitmapFactory.decodeResource(context.resources, R.drawable.ic_logo, BitmapFactory.Options().apply { inScaled = false })
    c.drawBitmap(logo, Rect(108, 108, 324, 324), RectF(72f, 72f, 192f, 192f), paint)
    text(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(record.start)), 1008f, 146f, 40f, right = true)

    val byId = exercises.associateBy { it.id }
    val muscles = record.items.flatMap { byId[it.id]?.muscles.orEmpty() }.groupBy { it.name }
        .mapValues { m -> m.value.maxOf { it.share.toFloat() } }
    fun layer(name: String, at: RectF, tint: Int?) = runCatching {
        val b = context.assets.open("thumbs/$name.webp").use { BitmapFactory.decodeStream(it) }
        paint.color = Color.BLACK
        paint.colorFilter = tint?.let { BlendModeColorFilter(it, BlendMode.MODULATE) }
        c.drawBitmap(b, null, at, paint)
        paint.colorFilter = null
    }
    for ((i, side) in listOf("front", "back").withIndex()) {
        val left = 370f + i * 310f
        val at = RectF(left, 920f, left + 440f, 1360f)
        layer("recovery-$side", at, null)
        for ((name, share) in muscles) layer("recovery-$side-$name", at, if (share >= 0.5f) 0xE60E3C6D.toInt() else 0xB37CC4FF.toInt())
    }

    text(record.name, 72f, 1470f, 76f)
    paint.color = 0x66FFFFFF
    c.drawRect(72f, 1515f, 1008f, 1518f, paint)
    val minutes = (record.end - record.start) / 60000
    text(tr("Time", "Waktu"), 72f, 1585f, 34f, Color.LTGRAY)
    text(if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m", 72f, 1665f, 64f)
    text(tr("Lifted", "Beban"), 440f, 1585f, 34f, Color.LTGRAY)
    text("%,d kg".format(record.volume().toLong()), 440f, 1665f, 64f, 0xFF4DA8FF.toInt())
    text("Set", 1008f, 1585f, 34f, Color.LTGRAY, true)
    text("${record.items.sumOf { it.sets.size }}", 1008f, 1665f, 64f, right = true)
    text("${record.items.size} " + tr("exercises", "latihan"), 72f, 1750f, 38f, Color.LTGRAY)
    if (record.bpm > 0) text("♥ ${record.bpm} bpm  ·  ${record.kcal} kcal", 1008f, 1750f, 38f, right = true)
    val groups = Groups.filter { g -> g.value.any { (muscles[it] ?: 0f) >= 0.5f } }.keys
    text(groups.joinToString("  ·  "), 72f, 1820f, 38f)
    return out
}

@Composable
fun ShareButton(record: Record, exercises: List<Exercise>, extra: @Composable RowScope.() -> Unit = {}) {
    val context = LocalContext.current
    var shot by remember { mutableStateOf<Uri?>(null) }
    var result by remember(record.start) { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    fun make(uri: Uri) {
        val made = runCatching { card(context, uri, record, exercises) }.getOrNull()
        result = made
        failed = made == null
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        shot?.let { if (ok) make(it) else context.contentResolver.delete(it, null, null) }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::make) }
    var choosing by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1.3f)) {
            Action(tr("📷 Photo", "📷 Foto"), Modifier.fillMaxWidth(), Style.PRIMARY) { choosing = true }
            DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                DropdownMenuItem(text = { Text(tr("Camera", "Kamera")) }, onClick = {
                    choosing = false
                    shot = newImage(context)
                    shot?.let { runCatching { camera.launch(it) }.onFailure { failed = true } }
                })
                DropdownMenuItem(text = { Text(tr("Gallery", "Galeri")) }, onClick = {
                    choosing = false
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                })
            }
        }
        extra()
    }
    if (failed) Text(tr("Could not make the picture.", "Gagal membuat gambar."), color = Danger)
    result?.let { bitmap ->
        Dialog(onDismissRequest = { result = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(Tone.Black).padding(16.dp), Arrangement.spacedBy(16.dp)) {
                BackButton { result = null }
                Image(bitmap.asImageBitmap(), null, Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
                Row {
                    Action(tr("Save & share", "Simpan & bagikan"), Modifier.weight(1f), Style.PRIMARY) {
                        val uri = newImage(context) ?: return@Action
                        context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                        val send = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(Intent.createChooser(send, null))
                    }
                }
            }
        }
    }
}
