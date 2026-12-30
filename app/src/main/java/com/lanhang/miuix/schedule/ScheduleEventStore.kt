package com.lanhang.miuix.schedule

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * 第 131 轮：本机「日程」数据（与手动课程同属本地数据，不上传）。
 *
 * 日程按日期存，通过 [repeat] 规则展开到具体某一天，再转成 [CourseItem]
 * 混入课表网格与周视图 —— 颜色同样走 [CourseColors] 的整学期均分色相算法，
 * 不提供手动选色（用户要求「日程颜色和课程颜色由算法自动分配」）。
 */
data class ScheduleEvent(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val date: String = "",              // yyyy-MM-dd
    val startMinute: Int = 9 * 60,
    val endMinute: Int = 10 * 60,
    val location: String = "",
    val note: String = "",
    /** none / daily / weekly / monthly / yearly */
    val repeat: String = "none",
    /** none / ontime / 5 / 15 / 30 / 60 / 1440（提前分钟数） */
    val reminder: String = "none",
) {
    val startDate: LocalDate
        get() = runCatching { LocalDate.parse(date) }.getOrDefault(LocalDate.now())

    /** 某一天是否命中这条日程（含重复规则） */
    fun occursOn(day: LocalDate): Boolean {
        val start = startDate
        if (day.isBefore(start)) return false
        // 第 165 轮：月/年重复遇到「31 日但当月只有 30 天」时对到月末，
        // 否则 1/31 的每月日程在 2、4、6、9、11 月会整月消失。
        val dayMatches = start.dayOfMonth == day.dayOfMonth ||
            (start.dayOfMonth > 28 && day.dayOfMonth == day.lengthOfMonth())
        return when (repeat) {
            "daily" -> true
            "weekly" -> ChronoUnit.DAYS.between(start, day) % 7 == 0L
            "monthly" -> dayMatches
            "yearly" -> start.monthValue == day.monthValue && dayMatches
            else -> day == start
        }
    }

    /** 转成课表渲染项：按分钟定位走 byClock，节次只用于排序 */
    fun toCourseItem(): CourseItem = CourseItem(
        course = Course(
            name = name,
            room = location.ifBlank { null },
            weekRange = null,
            oddEven = null,
        ),
        periodStart = (startMinute / 60).coerceIn(1, PeriodClock.count),
        periodEnd = (startMinute / 60).coerceIn(1, PeriodClock.count),
        startMinute = startMinute,
        endMinute = endMinute,
        eventId = id,
    )
}

object ScheduleEventStore {
    private const val PREF = "schedule_events"
    private const val KEY = "items"
    private var cache: MutableList<ScheduleEvent>? = null

    private fun prefs() = AppContext.instance.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun load(): MutableList<ScheduleEvent> {
        cache?.let { return it }
        val list = mutableListOf<ScheduleEvent>()
        val raw = prefs().getString(KEY, null)
        if (!raw.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    list.add(
                        ScheduleEvent(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = o.optString("name"),
                            date = o.optString("date").ifBlank { LocalDate.now().toString() },
                            startMinute = o.optInt("st", 9 * 60),
                            endMinute = o.optInt("et", 10 * 60),
                            location = o.optString("loc"),
                            note = o.optString("nt"),
                            repeat = o.optString("rp").ifBlank { "none" },
                            reminder = o.optString("rm").ifBlank { "none" },
                        )
                    )
                }
            }
        }
        cache = list
        return list
    }

    private fun persist(list: List<ScheduleEvent>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("name", e.name)
                    put("date", e.date)
                    put("st", e.startMinute)
                    put("et", e.endMinute)
                    put("loc", e.location)
                    put("nt", e.note)
                    put("rp", e.repeat)
                    put("rm", e.reminder)
                }
            )
        }
        prefs().edit().putString(KEY, arr.toString()).apply()
        cache = list.toMutableList()
        // 第 165 轮：日程增删改后立刻重排提醒闹钟，让「提醒」真正生效
        runCatching { ScheduleEventReminder.rearm(AppContext.instance) }
    }

    fun all(): List<ScheduleEvent> = load().toList()

    fun byId(id: String): ScheduleEvent? = all().firstOrNull { it.id == id }

    fun upsert(event: ScheduleEvent) {
        val list = load()
        val idx = list.indexOfFirst { it.id == event.id }
        if (idx >= 0) list[idx] = event else list.add(event)
        persist(list)
        // 第 168 轮：增删改本地日程时同步到手机系统日历（无权限时静默跳过）
        runCatching { CalendarSync.upsert(AppContext.instance, event) }
    }

    fun remove(id: String) {
        val list = load()
        list.removeAll { it.id == id }
        persist(list)
        runCatching { CalendarSync.remove(AppContext.instance, id) }
    }

    /** 第 168 轮：删除全部日程（含系统日历同步删除） */
    fun clear() {
        persist(emptyList())
        runCatching { CalendarSync.clearAll(AppContext.instance) }
    }

    /** 某天实际要显示的日程（包括重复展开），按开始时间排序 */
    fun eventsOn(day: LocalDate): List<CourseItem> =
        load()
            .filter { it.name.isNotBlank() && it.occursOn(day) }
            .sortedBy { it.startMinute }
            .map { it.toCourseItem() }
}
