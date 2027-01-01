package app.herd

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import app.herd.player.ExerciseLibrary

/** The running workout in the notification shade and, on Android 16, as a status chip. */
object LiveUpdate {
    private var names = emptyMap<String, String>()

    private fun exerciseName(context: Context, id: String): String {
        if (names.isEmpty()) names = runCatching { ExerciseLibrary(context.assets).exercises().associate { it.id to it.title } }.getOrDefault(emptyMap())
        return names[id] ?: id
    }

    /** The picture of the exercise on white, so it reads on a dark shade. */
    private fun picture(context: Context, id: String): Bitmap? = runCatching {
        val thumb = context.assets.open("thumbs/$id.webp").use { BitmapFactory.decodeStream(it) }
        Bitmap.createBitmap(thumb.width, thumb.height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).apply { drawColor(Color.WHITE); drawBitmap(thumb, 0f, 0f, null) }
        }
    }.getOrNull()

    fun show(context: Context, workout: Workout?) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (workout == null) return manager.cancel(4)
        manager.createNotificationChannel(NotificationChannel("live", tr("Running workout", "Latihan berjalan"), NotificationManager.IMPORTANCE_LOW))
        val sets = workout.items.sumOf { it.sets.size }
        val done = workout.items.sumOf { step -> step.sets.count { it.done } }
        val resting = workout.restEnd > System.currentTimeMillis()
        // The exercise in hand: the first one with a set left.
        val step = workout.items.firstOrNull { s -> s.sets.any { !it.done } }
        val at = step?.sets?.indexOfFirst { !it.done } ?: 0
        val set = step?.sets?.get(at)
        val name = step?.let { exerciseName(context, it.id) } ?: tr("All sets done", "Semua set selesai")
        val target = if (set == null || step.mode != "" || set.reps.isEmpty()) "" else " · ${set.kg.ifEmpty { "0" }} kg × ${set.reps}"
        val turn = if (step == null) tr("Open Herd to finish", "Buka Herd untuk menyelesaikan") else "Set ${at + 1}/${step.sets.size}$target"
        val tap = PendingIntent.getActivity(context, 4, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val notice = Notification.Builder(context, "live").setSmallIcon(R.drawable.ic_mark)
            .setContentTitle(if (resting) tr("Resting", "Istirahat") else name)
            .setContentText(if (resting) tr("Next: ", "Lanjut: ") + "$name · $turn" else turn)
            .setSubText(tr("$done/$sets sets done", "$done/$sets set selesai"))
            .setLargeIcon(step?.let { picture(context, it.id) })
            .setColor(0xff2f8fe8.toInt())
            .setContentIntent(tap).setOngoing(true).setOnlyAlertOnce(true)
            // Counts down during a rest, and up from the start otherwise.
            .setWhen(if (resting) workout.restEnd else workout.start).setShowWhen(true)
            .setUsesChronometer(true).setChronometerCountDown(resting)
        notice.extras.putBoolean("android.requestPromotedOngoing", true)
        if (Build.VERSION.SDK_INT >= 36) {
            notice.setStyle(Notification.ProgressStyle()
                // One segment for each exercise.
                .setProgressSegments(workout.items.filter { it.sets.isNotEmpty() }.map { Notification.ProgressStyle.Segment(it.sets.size).setColor(0xff4da8ff.toInt()) })
                .setProgress(done))
            // With no text of its own, the chip shows the countdown.
            if (!resting) notice.setShortCriticalText(if (step == null) "✓" else "${at + 1}/${step.sets.size}")
        } else notice.setProgress(sets, done, false)
        manager.notify(4, notice.build())
    }
}
