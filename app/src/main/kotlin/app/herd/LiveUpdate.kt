package app.herd

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** The running workout in the notification shade and, on Android 16, as a status chip. */
object LiveUpdate {
    fun show(context: Context, workout: Workout?) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (workout == null) return manager.cancel(4)
        manager.createNotificationChannel(NotificationChannel("live", tr("Running workout", "Latihan berjalan"), NotificationManager.IMPORTANCE_LOW))
        val sets = workout.items.sumOf { it.sets.size }
        val done = workout.items.sumOf { step -> step.sets.count { it.done } }
        val resting = workout.restEnd > System.currentTimeMillis()
        val tap = PendingIntent.getActivity(context, 4, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val notice = Notification.Builder(context, "live").setSmallIcon(R.drawable.ic_mark)
            .setContentTitle(if (resting) tr("Rest", "Istirahat") + " · " + workout.name else workout.name)
            .setContentText(tr("$done of $sets sets", "$done dari $sets set"))
            .setContentIntent(tap).setOngoing(true).setOnlyAlertOnce(true)
            // Counts down during a rest, and up from the start otherwise.
            .setWhen(if (resting) workout.restEnd else workout.start).setShowWhen(true)
            .setUsesChronometer(true).setChronometerCountDown(resting)
        notice.extras.putBoolean("android.requestPromotedOngoing", true)
        if (Build.VERSION.SDK_INT >= 36) {
            notice.setStyle(Notification.ProgressStyle()
                .setProgressSegments(listOf(Notification.ProgressStyle.Segment(sets.coerceAtLeast(1))))
                .setProgress(done))
            // With no text of its own, the chip shows the countdown.
            if (!resting) notice.setShortCriticalText("$done/$sets")
        } else notice.setProgress(sets, done, false)
        manager.notify(4, notice.build())
    }
}
