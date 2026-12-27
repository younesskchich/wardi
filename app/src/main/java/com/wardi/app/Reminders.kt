package com.wardi.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * التذكيرات النظامية — بلا أي مكتبة خارجية.
 *
 * الصفحة تحسب التواريخ وتكتبها في SharedPreferences عبر الجسر في MainActivity،
 * وهذه الملفات تقرأ منها وتقرر عند التشغيل: هل اليوم موعد الدورة أو التبويض أو
 * لم تُسجَّل يومياتكِ؟ الجدولة عبر JobScheduler، وإعادة الجدولة بعد الإقلاع عبر
 * BootReceiver. كل شيء محلي، بلا شبكة.
 */
object ReminderStore {
    const val PREFS = "wardi_reminders"
    const val JOB_ID = 4201

    const val KEY_LAST_START = "lastStart"
    const val KEY_CYCLE_LEN = "cycleLength"
    const val KEY_PERIOD_DUR = "periodDuration"
    const val KEY_PERIOD_ON = "periodOn"
    const val KEY_OV_ON = "ovOn"
    const val KEY_DAILY_ON = "dailyOn"
    const val KEY_LAST_LOGGED = "lastLoggedISO"

    const val KEY_PILL_ON = "pillOn"
    const val KEY_PILL_PACK = "pillPack"
    const val KEY_PILL_START = "pillStart"
    const val KEY_PILL_TIME = "pillTime"
    const val KEY_PILL_MARKED = "pillMarkedISO"

    fun anyOn(ctx: Context): Boolean {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return p.getBoolean(KEY_PERIOD_ON, false) ||
            p.getBoolean(KEY_OV_ON, false) ||
            p.getBoolean(KEY_DAILY_ON, false) ||
            p.getBoolean(KEY_PILL_ON, false)
    }
}

object ReminderScheduler {

    /** يضمن وجود الوظيفة عندما يكون تذكير واحد على الأقل مفعّلاً، ويلغيها إن أُغلقت كلها. */
    fun sync(ctx: Context) {
        val js = ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        if (!ReminderStore.anyOn(ctx)) {
            js.cancel(ReminderStore.JOB_ID)
            return
        }
        if (js.getPendingJob(ReminderStore.JOB_ID) != null) return
        val component = ComponentName(ctx, ReminderJobService::class.java)
        val job = JobInfo.Builder(ReminderStore.JOB_ID, component)
            // كل ٦ ساعات: يعطي أكثر من فرصة في اليوم، وأندرويد قد يؤجلها في وضع Doze.
            .setPeriodic(TimeUnit.HOURS.toMillis(6))
            .setPersisted(true)
            .build()
        try {
            js.schedule(job)
        } catch (e: Exception) {
            // بعض الأجهزة ترفض setPersisted؛ نحاول بدونها بدل أن نفشل بصمت.
            try {
                js.schedule(
                    JobInfo.Builder(ReminderStore.JOB_ID, component)
                        .setPeriodic(TimeUnit.HOURS.toMillis(6))
                        .build()
                )
            } catch (ignored: Exception) {
            }
        }
    }
}

object ReminderEngine {

    private const val DAY_MS = 86_400_000L

    private fun dayStart(ts: Long): Long {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        c.timeInMillis = ts
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun parseISO(s: String?): Long? {
        if (s == null || s.length < 10) return null
        return try {
            val y = s.substring(0, 4).toInt()
            val m = s.substring(5, 7).toInt()
            val d = s.substring(8, 10).toInt()
            val c = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            c.clear()
            c.set(y, m - 1, d, 0, 0, 0)
            c.timeInMillis
        } catch (e: Exception) {
            null
        }
    }

    private fun isoOf(ts: Long): String {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        c.timeInMillis = ts
        val y = c.get(Calendar.YEAR)
        val m = c.get(Calendar.MONTH) + 1
        val d = c.get(Calendar.DAY_OF_MONTH)
        return String.format("%04d-%02d-%02d", y, m, d)
    }

    fun run(ctx: Context) {
        val prefs = ctx.getSharedPreferences(ReminderStore.PREFS, Context.MODE_PRIVATE)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) return

        val today = dayStart(System.currentTimeMillis())
        val todayISO = isoOf(today)

        // تذكيرات الدورة تعمل فقط إذا كانت هناك بيانات دورة.
        val lastStart = parseISO(prefs.getString(ReminderStore.KEY_LAST_START, null))
        if (lastStart != null) {
            val len = prefs.getInt(ReminderStore.KEY_CYCLE_LEN, 28).coerceIn(21, 40)

            // بداية الدورة الحالية: نتدحرج للأمام أو للخلف بمضاعفات طول الدورة.
            var cycleStart = lastStart
            var guard = 0
            while (today - cycleStart >= len * DAY_MS && guard++ < 400) cycleStart += len * DAY_MS
            guard = 0
            while (today < cycleStart && guard++ < 400) cycleStart -= len * DAY_MS

            val ovulationDay = max(1, len - 14)
            val ovulationDate = cycleStart + (ovulationDay - 1) * DAY_MS
            val nextPeriod = cycleStart + len * DAY_MS
            val daysToPeriod = ((nextPeriod - today) / DAY_MS).toInt()
            val daysToOvulation = ((ovulationDate - today) / DAY_MS).toInt()

            if (prefs.getBoolean(ReminderStore.KEY_PERIOD_ON, false) &&
                daysToPeriod in 0..2 &&
                prefs.getString("sent_period", "") != todayISO
            ) {
                val whenText = when (daysToPeriod) {
                    0 -> "اليوم"
                    1 -> "غداً"
                    else -> "بعد يومين"
                }
                val title = if (daysToPeriod == 0) "دورتكِ اليوم" else "دورتكِ تقترب"
                val body = if (daysToPeriod == 0) {
                    "متوقع أن تبدأ اليوم — خذيها بهدوء وجهّزي ما تحتاجين."
                } else {
                    "متوقع أن تبدأ $whenText — خصّصي وقتاً للراحة وجهّزي ما تحتاجين."
                }
                Notifier.post(ctx, Notifier.CH_PERIOD, 1001, title, body, "home")
                prefs.edit().putString("sent_period", todayISO).apply()
            }

            if (prefs.getBoolean(ReminderStore.KEY_OV_ON, false) &&
                daysToOvulation == 0 &&
                prefs.getString("sent_ovulation", "") != todayISO
            ) {
                Notifier.post(
                    ctx, Notifier.CH_OVULATION, 1002,
                    "يوم التبويض المتوقع",
                    "اليوم هو يوم التبويض في دورتكِ — أعلى فرصة للخصوبة.",
                    "home"
                )
                prefs.edit().putString("sent_ovulation", todayISO).apply()
            }
        }

        if (prefs.getBoolean(ReminderStore.KEY_DAILY_ON, false)) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val lastLogged = prefs.getString(ReminderStore.KEY_LAST_LOGGED, "")
            if (hour >= 18 && lastLogged != todayISO && prefs.getString("sent_daily", "") != todayISO) {
                Notifier.post(
                    ctx, Notifier.CH_DAILY, 1003,
                    "كيف كان يومكِ؟",
                    "دقيقة واحدة تكفي لتسجيل مزاجكِ وأعراضكِ في وردي.",
                    "log"
                )
                prefs.edit().putString("sent_daily", todayISO).apply()
            }
        }

        // حبة منع الحمل: يوم حبة فعّالة، لم تُسجَّل اليوم، وحان الوقت.
        if (prefs.getBoolean(ReminderStore.KEY_PILL_ON, false)) {
            val pStart = parseISO(prefs.getString(ReminderStore.KEY_PILL_START, null))
            if (pStart != null) {
                val act = if (prefs.getString(ReminderStore.KEY_PILL_PACK, "21/7") == "28") 28 else 21
                val n = ((today - pStart) / DAY_MS).toInt()
                val idx = if (n >= 0) n % 28 else -1
                val activeDay = idx >= 0 && idx < act
                val markedToday = prefs.getString(ReminderStore.KEY_PILL_MARKED, "") == todayISO
                val time = prefs.getString(ReminderStore.KEY_PILL_TIME, "21:00") ?: "21:00"
                val hh = time.substringBefore(":").trim().toIntOrNull() ?: 21
                val mm = time.substringAfter(":", "0").trim().toIntOrNull() ?: 0
                val now = Calendar.getInstance()
                val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
                if (activeDay && !markedToday && nowMin >= hh * 60 + mm &&
                    prefs.getString("sent_pill", "") != todayISO
                ) {
                    Notifier.post(
                        ctx, Notifier.CH_PILL, 1004,
                        "حبة منع الحمل",
                        "حان وقت حبة اليوم — بعد ما تاخذيها سجّليها في وردي.",
                        "log"
                    )
                    prefs.edit().putString("sent_pill", todayISO).apply()
                }
            }
        }
    }
}

object Notifier {

    const val CH_PERIOD = "wardi_period"
    const val CH_OVULATION = "wardi_ovulation"
    const val CH_DAILY = "wardi_daily"
    const val CH_PILL = "wardi_pill"

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        fun channel(id: String, name: String, desc: String) {
            if (nm.getNotificationChannel(id) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(id, name, NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = desc
                    }
                )
            }
        }
        channel(CH_PERIOD, "تذكير الدورة", "تنبيه قبل موعد الدورة المتوقع بيومين")
        channel(CH_OVULATION, "تذكير التبويض", "تنبيه في يوم التبويض المتوقع")
        channel(CH_DAILY, "تذكير التسجيل اليومي", "تنبيه إذا لم تُسجَّل يومياتكِ")
        channel(CH_PILL, "تذكير حبة منع الحمل", "تنبيه يومي في الوقت الذي تختارينه")
    }

    private fun smallIcon(ctx: Context): Int {
        val id = ctx.resources.getIdentifier("ic_notify", "drawable", ctx.packageName)
        return if (id != 0) id else android.R.drawable.ic_popup_reminder
    }

    fun post(ctx: Context, channelId: String, notifId: Int, title: String, body: String, route: String) {
        ensureChannels(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) return

        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_ROUTE, route)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        val pi = PendingIntent.getActivity(ctx, notifId, intent, flags)

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(ctx, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(ctx)
        }
        builder.setSmallIcon(smallIcon(ctx))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            builder.setPriority(Notification.PRIORITY_DEFAULT)
        }
        try {
            nm.notify(notifId, builder.build())
        } catch (e: SecurityException) {
            // الإذن سُحب من إعدادات النظام بعد الجدولة.
        }
    }
}

class ReminderJobService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        try {
            ReminderEngine.run(applicationContext)
        } catch (t: Throwable) {
            // لا نُسقط الوظيفة: المحاولة القادمة بعد ٦ ساعات.
        }
        jobFinished(params, false)
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            ReminderScheduler.sync(context)
        }
    }
}
