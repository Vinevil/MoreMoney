package com.moremoney.app.platform

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.moremoney.app.AppLanguage
import com.moremoney.app.MainActivity
import com.moremoney.app.R
import java.io.IOException
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object LocalReminders {
    private const val CHANNEL = "local_ledger_reminders"
    private const val DAILY = "com.moremoney.app.action.LOCAL_DAILY_REMINDER"
    private const val CREDIT = "com.moremoney.app.action.LOCAL_CREDIT_REMINDER"
    private const val DAILY_TIME = "daily_minute_of_day"
    private const val CREDIT_DAYS = "credit_repayment_days"
    private const val SCHEDULED_AT = "scheduled_at"
    private val creditTime = LocalTime.of(9, 0)

    private fun settings(context: Context) = context.getSharedPreferences("local_reminders", Context.MODE_PRIVATE)

    fun canNotify(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED)

    fun canScheduleExactly(context: Context): Boolean = Build.VERSION.SDK_INT < 31 ||
        context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    fun requestExactAlarmSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31 || canScheduleExactly(context)) return true
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            .setData(Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun configure(context: Context, dailyTime: LocalTime?, creditDays: Set<Int> = emptySet()) {
        settings(context).edit()
            .putInt(DAILY_TIME, dailyTime?.let { it.hour * 60 + it.minute } ?: -1)
            .putStringSet(CREDIT_DAYS, creditDays.filter { it in 1..31 }.map(Int::toString).toSet())
            .apply()
        reschedule(context)
    }

    internal suspend fun handle(context: Context, intent: Intent) {
        val action = intent.action
        if (action == DAILY || action == CREDIT) {
            val at = intent.getLongExtra(SCHEDULED_AT, Long.MIN_VALUE)
            val persisted = settings(context).getLong(action, Long.MAX_VALUE)
            if (at == persisted) {
                show(context, action, readPlatformLanguage(context))
                reschedule(context, action)
            }
        } else {
            reschedule(context)
        }
    }

    fun refreshChannelLanguage(context: Context, language: AppLanguage) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = manager.getNotificationChannel(CHANNEL) ?: return
        channel.name = context.localizedPlatformContext(language).getString(R.string.platform_notification_channel)
        manager.createNotificationChannel(channel)
    }

    private fun reschedule(context: Context, only: String? = null) {
        val preferences = settings(context)
        val now = ZonedDateTime.now()
        val canNotify = canNotify(context)
        if (only == null || only == DAILY) {
            val dailyMinute = preferences.getInt(DAILY_TIME, -1)
            val dailyAt = if (canNotify && dailyMinute in 0..1439) {
                nextDaily(now, LocalTime.of(dailyMinute / 60, dailyMinute % 60))
            } else null
            preferences.edit().putLong(DAILY, dailyAt ?: Long.MAX_VALUE).apply()
            schedule(context, DAILY, dailyAt)
        }
        if (only == null || only == CREDIT) {
            val creditDays = preferences.getStringSet(CREDIT_DAYS, emptySet()).orEmpty().mapNotNull(String::toIntOrNull)
            val creditAt = if (canNotify) nextCredit(now, creditDays) else null
            preferences.edit().putLong(CREDIT, creditAt ?: Long.MAX_VALUE).apply()
            schedule(context, CREDIT, creditAt)
        }
    }

    private fun nextDaily(now: ZonedDateTime, time: LocalTime): Long {
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        val next = if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
        return next.toInstant().toEpochMilli()
    }

    private fun nextCredit(now: ZonedDateTime, days: List<Int>): Long? {
        val month = YearMonth.from(now)
        return sequenceOf(month, month.plusMonths(1)).flatMap { candidate ->
            days.asSequence().map { day ->
                candidate.atDay(day.coerceIn(1, candidate.lengthOfMonth())).atTime(creditTime).atZone(now.zone)
            }
        }.filter { it.isAfter(now) }.minOrNull()?.toInstant()?.toEpochMilli()
    }

    private fun schedule(context: Context, action: String, at: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, LocalReminderReceiver::class.java).setAction(action)
        if (at == null) {
            PendingIntent.getBroadcast(context, 202, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                ?.let(alarms::cancel)
            return
        }
        intent.putExtra(SCHEDULED_AT, at)
        val operation = PendingIntent.getBroadcast(
            context, 202, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        if (canScheduleExactly(context)) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
                return
            } catch (_: SecurityException) {
                // The system may revoke exact alarm access between the check and scheduling.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
    }

    @SuppressLint("MissingPermission")
    private fun show(context: Context, action: String, language: AppLanguage) {
        if (!canNotify(context)) return
        val strings = context.localizedPlatformContext(language)
        val daily = action == DAILY
        val id = if (daily) 203 else 204
        val intent = if (daily) QuickAddTileService.intent(context) else Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, strings.getString(R.string.platform_notification_channel), NotificationManager.IMPORTANCE_DEFAULT,
        ))
        val title = if (daily) R.string.platform_notification_daily else R.string.platform_notification_credit
        try {
            manager.notify(id, NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.platform_quick_add)
                .setContentTitle(strings.getString(title))
                .setContentText(strings.getString(R.string.platform_notification_open))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .build())
        } catch (_: SecurityException) {
            // Notification access was withdrawn while this reminder was being dispatched.
        }
    }
}

class LocalReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    Intent.ACTION_LOCALE_CHANGED -> {
                        LocalReminders.refreshChannelLanguage(appContext, readPlatformLanguage(appContext))
                        refreshWidgets(appContext)
                    }
                    Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                        LocalReminders.handle(appContext, intent)
                        refreshWidgets(appContext)
                    }
                    else -> LocalReminders.handle(appContext, intent)
                }
            } catch (_: IOException) {
                // The preference file may be temporarily unavailable after an early system broadcast.
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun refreshWidgets(context: Context) {
        try {
            val dependencies = context.platformLanguageDependencies()
            PlatformWidgets.refreshFrom(context, dependencies.repository(), dependencies.preferences())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            // The launcher may be unavailable while applying a system change.
        }
    }
}
