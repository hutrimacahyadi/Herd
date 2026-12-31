package app.herd

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.util.Calendar

/** One notification a day at the chosen time. Android may deliver it a few minutes late. */
object Reminder {
    private const val SHOW = "app.herd.REMIND"

    fun schedule(context: Context) {
        val saved = context.getSharedPreferences("herd", Context.MODE_PRIVATE)
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java).setAction(SHOW),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarms.cancel(pending)
        if (!saved.getBoolean("remind", false)) return
        val minutes = saved.getInt("remindAt", 18 * 60)
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, minutes / 60)
            set(Calendar.MINUTE, minutes % 60)
            set(Calendar.SECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pending)
    }

    fun show(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("reminder", "Workout reminder", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val saved = context.getSharedPreferences("herd", Context.MODE_PRIVATE)
        val programs = saved.programs()
        val plan = today(programs, saved.history().filter { it.items.isNotEmpty() }, LocalDate.now())
        // Already trained, or a rest day: nothing to remind.
        if (plan.note == "Done today" || plan.next != null) return
        val program = plan.index?.let { programs[it] }
        val text = if (program == null) tr("Open Herd and pick a program.", "Buka Herd dan pilih program.")
        else tr("${program.steps.size} exercises · about ${program.minutes()} minutes", "${program.steps.size} latihan · sekitar ${program.minutes()} menit")
        manager.notify(
            1,
            Notification.Builder(context, "reminder").setSmallIcon(R.drawable.ic_mark)
                .setContentTitle(if (program == null) tr("Time to work out 💪", "Waktunya latihan 💪") else tr("Today: ", "Hari ini: ") + program.name + " 💪")
                .setContentText(text).setColor(0xff2f8fe8.toInt())
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }

    fun isShow(intent: Intent) = intent.action == SHOW
}

/** Shows the reminder, and sets the next one. Also runs after a restart, which clears alarms. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        loadLang(context)
        if (Reminder.isShow(intent)) Reminder.show(context)
        Reminder.schedule(context)
    }
}
