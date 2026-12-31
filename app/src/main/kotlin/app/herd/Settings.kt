package app.herd

import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.herd.player.ExerciseSex

/** "system", "light" or "dark". */
var Theme by mutableStateOf("system")

@Composable
private fun Heading(text: String) = Text(text, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Section(text: String) = Text(text, Modifier.padding(start = 8.dp, top = 12.dp, bottom = 2.dp), color = Quiet, fontSize = 13.sp, fontWeight = FontWeight.Bold)

@Composable
fun <T> Segments(options: List<Pair<String, T>>, chosen: T, onChoose: (T) -> Unit) {
    Segmented(options.map { it.first }, options.indexOfFirst { it.second == chosen }) { onChoose(options[it].second) }
}

@Composable
fun SwitchRow(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = Quiet, fontSize = 13.sp)
        }
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Primary))
    }

@Composable
fun SettingsScreen(
    saved: SharedPreferences, modifier: Modifier, padding: PaddingValues,
) {
    val context = LocalContext.current
    var remind by remember { mutableStateOf(saved.getBoolean("remind", false)) }
    var at by remember { mutableIntStateOf(saved.getInt("remindAt", 18 * 60)) }
    var blocked by remember { mutableStateOf(false) }
    var sets by remember { mutableIntStateOf(saved.getInt("sets", 3)) }
    var reps by remember { mutableIntStateOf(saved.getInt("reps", 10)) }
    var rest by remember { mutableIntStateOf(saved.getInt("rest", 60)) }

    fun setRemind(on: Boolean) {
        remind = on
        saved.edit().putBoolean("remind", on).apply()
        Reminder.schedule(context)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        blocked = !it
        if (it) setRemind(true)
    }
    fun keep(key: String, value: Int) = saved.edit().putInt(key, value).apply()

    Column(modifier.verticalScroll(rememberScrollState()).padding(padding), Arrangement.spacedBy(8.dp)) {
        Section(tr("Workout", "Latihan"))
        Panel {
            Heading(tr("New exercise defaults", "Bawaan latihan baru"))
            Stepper(tr("Sets", "Set"), sets, 1, 1) { sets = it; keep("sets", it) }
            Stepper("Reps", reps, 1, 1) { reps = it; keep("reps", it) }
            Stepper(tr("Rest (seconds)", "Istirahat (detik)"), rest, 15, 0) { rest = it; keep("rest", it) }
        }
        Panel {
            SwitchRow(tr("Daily workout reminder", "Pengingat latihan harian"), if (remind) tr("Every day", "Setiap hari") else tr("Off", "Mati"), remind) { on ->
                val needs = on && Build.VERSION.SDK_INT >= 33 &&
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                if (needs) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else { blocked = false; setRemind(on) }
            }
            if (remind) Row(
                Modifier.fillMaxWidth().press {
                    pickTime(context, at) {
                        at = it
                        keep("remindAt", it)
                        Reminder.schedule(context)
                    }
                }.background(Mist, RoundedCornerShape(16.dp)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("Reminder time", "Jam pengingat"), Modifier.weight(1f), color = Ink, fontSize = 15.sp)
                Text("%02d:%02d".format(at / 60, at % 60), color = Primary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            if (blocked) Text(tr("Allow notifications in Android settings.", "Izinkan notifikasi di pengaturan Android."), color = Coral, fontSize = 13.sp)
        
        }
        Section(tr("Devices and health", "Perangkat dan kesehatan"))
        HealthPanel(saved)
        Section(tr("Data", "Data"))
        BackupPanel(saved)
        Section(tr("Appearance", "Tampilan"))
        Panel {
            Heading(tr("Language", "Bahasa"))
            Segments(listOf("Indonesia" to "id", "English" to "en"), Lang) {
                Lang = it
                saved.edit().putString("lang", it).apply()
            }
            Heading(tr("Theme", "Tema"))
            Segments(listOf(tr("System", "Sistem") to "system", tr("Light", "Terang") to "light", tr("Dark", "Gelap") to "dark"), Theme) {
                Theme = it
                saved.edit().putString("theme", it).apply()
            }
        }
        Section(tr("About", "Tentang"))
        Panel {
            Heading(tr("Version ", "Versi ") + BuildConfig.VERSION_NAME)
            Action(Updater.label, Modifier.fillMaxWidth(), if (Updater.available) Style.PRIMARY else Style.SECONDARY, !Updater.working) { Updater.tap(context) }
        }
    }
}

private fun pickTime(context: Context, minutes: Int, onPick: (Int) -> Unit) {
    val style = if (Dark) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert
    TimePickerDialog(context, style, { _, hour, minute -> onPick(hour * 60 + minute) }, minutes / 60, minutes % 60, true).show()
}
