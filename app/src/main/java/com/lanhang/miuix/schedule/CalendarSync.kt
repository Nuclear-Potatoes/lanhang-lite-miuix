package com.lanhang.miuix.schedule

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

/**
 * 第 168 轮：把本机「日程」同步进 Android 系统日历。
 *
 * 通过 [CalendarContract] 直接写入用户的可写日历，重复规则映射为 RRULE，
 * 提醒写入系统日历 Reminders 表。用 DESCRIPTION 里的稳定标记
 * `lanhang-miuix-event:<id>` 做幂等定位，因此不需要改动 [ScheduleEvent] 的序列化格式：
 * 编辑日程时先删旧条目再插新条目，删除/清空日程时按标记精确清理，
 * 不会动用户日历里其它来源的事件。
 */
object CalendarSync {

    private const val TAG = "lanhang-miuix-event:"
    private const val DESCRIPTION_MARKER = "lanhang-miuix-calendar-sync"

    private val EVENT_PROJECTION = arrayOf(
        CalendarContract.Events._ID,
        CalendarContract.Events.DESCRIPTION,
    )
    private val CALENDAR_PROJECTION = arrayOf(
        CalendarContract.Calendars._ID,
        CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
        CalendarContract.Calendars.VISIBLE,
        CalendarContract.Calendars.IS_PRIMARY,
    )

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.WRITE_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED

    /** 选取一个可写且可见的日历，优先主日历 */
    private fun writableCalendarId(context: Context): Long? {
        val uri = CalendarContract.Calendars.CONTENT_URI
        // Android CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL >= 500 为可写（WRITE/OWNER）
        val selection = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ? AND " +
            "${CalendarContract.Calendars.VISIBLE} = 1"
        val args = arrayOf("500")
        val cursor = runCatching {
            context.contentResolver.query(uri, CALENDAR_PROJECTION, selection, args, null)
        }.getOrNull() ?: return null
        return cursor.use { c ->
            var first: Long? = null
            var primary: Long? = null
            while (c.moveToNext()) {
                val id = c.getLong(0)
                if (first == null) first = id
                if (c.getInt(3) == 1) {
                    primary = id
                    break
                }
            }
            primary ?: first
        }
    }

    private fun ownedEventIds(context: Context, eventId: String? = null): List<Long> {
        val selection = "${CalendarContract.Events.DESCRIPTION} LIKE ?"
        val marker = if (eventId == null) "%$TAG%" else "%$TAG$eventId%"
        val cursor = runCatching {
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                EVENT_PROJECTION,
                selection,
                arrayOf(marker),
                null,
            )
        }.getOrNull() ?: return emptyList()
        return cursor.use { c ->
            val ids = mutableListOf<Long>()
            while (c.moveToNext()) {
                val desc = c.getString(1).orEmpty()
                if (eventId == null || desc.contains(TAG + eventId)) ids.add(c.getLong(0))
            }
            ids
        }
    }

    private fun deleteByIds(context: Context, ids: List<Long>) {
        ids.forEach { id ->
            runCatching {
                val uri = CalendarContract.Events.CONTENT_URI
                context.contentResolver.delete(
                    uri,
                    "${CalendarContract.Events._ID} = ? AND ${CalendarContract.Events.DESCRIPTION} LIKE ?",
                    arrayOf(id.toString(), "%$TAG%"),
                )
            }
        }
    }

    private fun epochMillis(date: LocalDate, minuteOfDay: Int): Long {
        val day = if (minuteOfDay >= 1440) date.plusDays((minuteOfDay / 1440).toLong()) else date
        val minute = minuteOfDay % 1440
        return LocalDateTime.of(day.year, day.monthValue, day.dayOfMonth, minute / 60, minute % 60)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun rruleOf(repeat: String): String? = when (repeat) {
        "daily" -> "FREQ=DAILY"
        "weekly" -> "FREQ=WEEKLY"
        "monthly" -> "FREQ=MONTHLY"
        "yearly" -> "FREQ=YEARLY"
        else -> null
    }

    private fun reminderMinutes(reminder: String): Int? = when (reminder) {
        "none" -> null
        "ontime" -> 0
        else -> reminder.toIntOrNull()
    }

    /**
     * 写入或更新一条日程到系统日历；无权限或无可用日历时返回 false（不抛异常）。
     */
    fun upsert(context: Context, event: ScheduleEvent): Boolean {
        if (!hasPermission(context)) {
            Log.w("CalendarSync", "upsert skipped: no WRITE_CALENDAR permission")
            return false
        }
        val calendarId = writableCalendarId(context)
        if (calendarId == null) {
            Log.w("CalendarSync", "upsert skipped: no writable calendar")
            return false
        }
        deleteByIds(context, ownedEventIds(context, event.id))
        val start = event.startDate
        val end = if (event.endMinute > event.startMinute) start else start.plusDays(1)
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, event.name.trim())
            put(CalendarContract.Events.EVENT_LOCATION, event.location.trim())
            put(CalendarContract.Events.DESCRIPTION, buildString {
                append(TAG).append(event.id).append('\n')
                append(DESCRIPTION_MARKER)
                if (event.note.isNotBlank()) append('\n').append(event.note.trim())
            })
            put(CalendarContract.Events.DTSTART, epochMillis(start, event.startMinute))
            put(CalendarContract.Events.DTEND, epochMillis(end, event.endMinute))
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
            put(CalendarContract.Events.RRULE, rruleOf(event.repeat))
            val minutes = reminderMinutes(event.reminder)
            put(CalendarContract.Events.HAS_ALARM, if (minutes != null) 1 else 0)
        }
        val uri = runCatching {
            context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        }.getOrElse {
            Log.e("CalendarSync", "insert failed: ${it.message}", it)
            return false
        } ?: return false
        val insertedId = uri.lastPathSegment?.toLongOrNull() ?: return false
        Log.i("CalendarSync", "upserted eventId=${event.id} title=${event.name} calendarId=$calendarId rrule=${rruleOf(event.repeat)} reminder=${reminderMinutes(event.reminder)}")
        val minutes = reminderMinutes(event.reminder)
        if (minutes != null) {
            runCatching {
                context.contentResolver.insert(
                    CalendarContract.Reminders.CONTENT_URI,
                    ContentValues().apply {
                        put(CalendarContract.Reminders.EVENT_ID, insertedId)
                        put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALARM)
                        put(CalendarContract.Reminders.MINUTES, minutes)
                    },
                )
            }
        }
        return true
    }

    fun remove(context: Context, eventId: String) {
        if (!hasPermission(context)) return
        val ids = ownedEventIds(context, eventId)
        deleteByIds(context, ids)
        Log.i("CalendarSync", "removed eventId=$eventId rows=${ids.size}")
    }

    fun clearAll(context: Context) {
        if (!hasPermission(context)) return
        val ids = ownedEventIds(context)
        deleteByIds(context, ids)
        Log.i("CalendarSync", "cleared rows=${ids.size}")
    }
}
