package com.lanhang.miuix.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * 第 165 轮：日程「提醒」的真实调度。
 *
 * 此前 [ScheduleEvent.reminder] 只被写进 SharedPreferences，没有任何 AlarmManager 排程，
 * 用户界面上选了「提前 15 分钟」却永远不会响 —— 属于典型的假功能。
 *
 * 这里独立于上课提醒总开关 [ClassReminderStore.enabled]：日程提醒是用户给单条日程显式设置的，
 * 只受系统通知权限约束。闹钟槽位与 [ClassReminder] 的 0..MAX_SLOTS 分开，互不覆盖；
 * 系统广播（开机 / 改时间 / 换时区）由 [ClassReminderReceiver] 统一转调 [rearm]。
 */
object ScheduleEventReminder {
    const val ACTION = "com.lanhang.miuix.schedule.EVENT_REMINDER"
    const val EXTRA_EVENT_ID = "event_id"

    private const val TAG = "ScheduleEventReminder"
    private const val RC_BASE = 48000
    private const val MAX_SLOTS = 64
    private const val WINDOW_DAYS = 7

    data class Alarm(val event: ScheduleEvent, val triggerAt: Long, val startAt: Long)

    /** 提前分钟数；与 REMINDER_OPTIONS 的 key 一一对应 */
    private fun advanceMinutes(reminder: String): Int? = when (reminder) {
        "ontime" -> 0
        "5" -> 5
        "15" -> 15
        "30" -> 30
        "60" -> 60
        "1440" -> 1440
        else -> null
    }

    /** 未来 [WINDOW_DAYS] 天内所有该响的日程提醒，按触发时间升序 */
    fun upcoming(
        now: Long = System.currentTimeMillis(),
        windowDays: Int = WINDOW_DAYS,
    ): List<Alarm> {
        val zone = ZoneId.systemDefault()
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val end = today.plusDays(windowDays.toLong())
        val result = mutableListOf<Alarm>()
        for (event in ScheduleEventStore.all()) {
            val advance = advanceMinutes(event.reminder) ?: continue
            if (event.name.isBlank()) continue
            val first = maxOf(event.startDate, today)
            var day = first
            while (!day.isAfter(end)) {
                if (event.occursOn(day)) {
                    val startAt = day
                        .atTime(LocalTime.of(event.startMinute / 60, event.startMinute % 60))
                        .atZone(zone).toInstant().toEpochMilli()
                    if (startAt > now) {
                        val triggerAt = startAt - advance * 60_000L
                        result += Alarm(event, triggerAt, startAt)
                    }
                }
                day = day.plusDays(1)
            }
        }
        // 同一条日程同时命中多条规则时只保留一个；再按触发时刻排序
        return result
            .distinctBy { it.event.id to it.startAt }
            .sortedBy { it.triggerAt }
            .take(MAX_SLOTS)
    }

    /** 全量重排（幂等），由 App.onCreate、日程增删改、系统时间事件共同触发 */
    @Synchronized
    fun rearm(context: Context) {
        val app = context.applicationContext
        val manager = app.getSystemService(AlarmManager::class.java) ?: return
        if (!ClassReminderNotify.canNotify(app)) {
            cancelAll(app, manager)
            return
        }
        val desired = upcoming()
        for (i in desired.size until MAX_SLOTS) cancelSlot(app, manager, i)
        desired.forEachIndexed { index, alarm ->
            runCatching {
                manager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    alarm.triggerAt,
                    pending(app, index, alarm.event.id),
                )
            }
        }
        android.util.Log.d(TAG, "armed ${desired.size} event reminders")
    }

    /** 闹钟触发：二次校验日程仍存在且尚未开始，然后发通知并续排窗口 */
    fun handle(context: Context, eventId: String?) {
        val app = context.applicationContext
        val id = eventId ?: return
        val event = ScheduleEventStore.byId(id) ?: return
        if (advanceMinutes(event.reminder) == null) return
        val startAt = event.startDate
            .atTime(LocalTime.of(event.startMinute / 60, event.startMinute % 60))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (System.currentTimeMillis() >= startAt) return
        if (!ClassReminderNotify.canNotify(app)) return
        val time = String.format("%02d:%02d", event.startMinute / 60, event.startMinute % 60)
        val body = buildString {
            append(time)
            if (event.location.isNotBlank()) append(" · ").append(event.location)
            if (event.note.isNotBlank()) append(" · ").append(event.note)
        }
        val nid = 4900 + (kotlin.math.abs(id.hashCode()) % 90)
        ClassReminderNotify.show(app, nid, event.name, body)
        rearm(app)
    }

    private fun cancelAll(context: Context, manager: AlarmManager) {
        for (i in 0 until MAX_SLOTS) cancelSlot(context, manager, i)
    }

    private fun cancelSlot(context: Context, manager: AlarmManager, index: Int) {
        runCatching { manager.cancel(pending(context, index, null)) }
    }

    private fun pending(context: Context, index: Int, eventId: String?): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            RC_BASE + index,
            Intent(context, ClassReminderReceiver::class.java).apply {
                action = ACTION
                putExtra(EXTRA_EVENT_ID, eventId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
