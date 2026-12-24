package com.remote.swim.phone

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TaskStackBuilder
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.remote.swim.core.Lesson
import com.remote.swim.core.nextReminder
import com.remote.swim.core.toDate
import java.time.Instant

/** Reminds of the session on a swim day. There is one alarm at a time, and it is set again after a restart of the phone. */
class Reminder : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // The alarm has no action, the news from the system has.
        if (intent.action == null) remind(context, Store(context))
        set(context)
    }

    companion object {
        private const val CHANNEL = "swim"

        /** Sets the next alarm, or takes it away when there is nothing to remind of. */
        fun set(context: Context) {
            val store = Store(context)
            val alarms = context.getSystemService(AlarmManager::class.java)
            val alarm = PendingIntent.getBroadcast(context, 0, Intent(context, Reminder::class.java), PendingIntent.FLAG_IMMUTABLE)
            val at = if (store.reminder) nextReminder(store.days, store.remindTime, Instant.ofEpochMilli(now()).atZone(zone)) else null
            if (at == null) alarms.cancel(alarm)
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), alarm)
        }

        private fun remind(context: Context, store: Store) {
            val results = store.results()
            if (results.any { it.startedAt.toDate(zone) == today() } || store.month?.marked?.values.orEmpty().any { it.toDate(zone) == today() }) return
            val next = store.month?.next(results)?.firstOrNull()
            val plan = store.plan
            val open = TaskStackBuilder.create(context).addNextIntent(Intent(context, MainActivity::class.java))
            if (next != null) open.addNextIntent(SessionActivity.intent(context, next))
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "تذكير بالسباحة", NotificationManager.IMPORTANCE_DEFAULT))
            manager.notify(
                1,
                NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_swim).setColor(context.getColor(R.color.brand))
                    .setContentTitle("اليوم نهار السباحة")
                    .setContentText(
                        if (next == null) "الحصص ديالك كاينين فالساعة"
                        else "${next.name} · ${next.totalDistance(plan.pool)} م · تقريبا ${Lesson.minutes(next, plan.cssSec)} د. ورك باش تشوف الشرح"
                    )
                    .setContentIntent(open.getPendingIntent(0, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                    .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true).build(),
            )
        }
    }
}
