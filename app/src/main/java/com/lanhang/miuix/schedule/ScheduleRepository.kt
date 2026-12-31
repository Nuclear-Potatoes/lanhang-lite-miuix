package com.lanhang.miuix.schedule

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.lanhang.miuix.BuildConfig
import com.lanhang.miuix.R
import com.lanhang.miuix.net.ApiClient
import com.lanhang.miuix.net.ApiException
import com.lanhang.miuix.net.MiniappApi
import com.lanhang.miuix.session.Session
import com.lanhang.miuix.widget.ScheduleWidgetUpdater
import java.io.File

/**
 * 课表数据仓库：
 * - 首次加载：优先读本地缓存，无缓存则网络拉取
 * - 刷新：网络拉取并覆盖缓存
 */
object ScheduleRepository {
    private const val TAG = "ScheduleRepo"
    private val gson = Gson()
    private lateinit var cacheFile: File
    private lateinit var appDir: File

    fun init(context: Context) {
        appDir = context.filesDir
        cacheFile = File(appDir, "schedule_cache.json")
    }

    /** 读本地缓存；null 表示无缓存或解析失败 */
    fun loadCached(): ScheduleResponse? {
        // 演示版：直接返回内存里的测试课表，不读缓存也不联网
        if (BuildConfig.DEMO) return com.lanhang.miuix.demo.DemoData.schedule
        if (!cacheFile.exists()) return null
        return try {
            val json = cacheFile.readText()
            gson.fromJson(json, ScheduleResponse::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "loadCached failed: $e")
            null
        }
    }

    /** 读某周缓存；null 表示无缓存或解析失败 */
    fun loadCachedWeek(week: Int): ScheduleResponse? {
        // 演示版：所有周都返回同一份测试课表
        if (BuildConfig.DEMO) return com.lanhang.miuix.demo.DemoData.schedule
        val f = File(appDir, "schedule_w$week.json")
        if (!f.exists()) return null
        return try {
            gson.fromJson(f.readText(), ScheduleResponse::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "loadCachedWeek $week failed: $e")
            null
        }
    }

    /**
     * 全学期出现过的课程名（去重、按名字排序）。
     *
     * 第二十八轮（用户：「扩展课表中课程选色的多样性……不要有课程的颜色出现重复」）：
     * 要保证「不同课不同色」，就必须先知道本学期到底有哪些课 —— 按名字 hashCode 取色相必然撞色
     * （高数B1 和 航空航天概论 就是同一档绿）。所以这里扫一遍已缓存的周文件
     * （`schedule_w{N}.json`），把课程名收齐，交给 [CourseColors] 均分色相。
     *
     * 只读缓存、不发网络请求；缓存里没有的周次直接跳过。
     */
    fun allCachedCourseNames(): List<String> {
        // 演示版：直接用测试课表的课程名（保证配色表与课表一致）
        if (BuildConfig.DEMO) return com.lanhang.miuix.demo.DemoData.courseNames()
        if (!::appDir.isInitialized) return emptyList()
        val names = sortedSetOf<String>()
        val meta = loadCached()?.data
        fun collect(d: ScheduleData?) {
            d?.schedule?.forEach { day ->
                day.periods?.forEach { period ->
                    period.courses?.forEach { course ->
                        val n = course.name?.trim().orEmpty()
                        if (n.isNotEmpty()) names.add(n)
                    }
                }
            }
        }
        collect(meta)
        val first = meta?.weekInfo?.startWeek?.trim()?.toIntOrNull() ?: 1
        val last = meta?.weekInfo?.endWeek?.trim()?.toIntOrNull() ?: first
        if (last >= first) {
            for (w in first..last) collect(loadCachedWeek(w)?.data)
        }
        // 2026-10-30（用户：「课程颜色不需要配置，按照你的取色逻辑保证不要与现有课程重复」）：
        // 手动课程名也要进这张表。否则它会落到 [CourseColors.fallback] 的 hash 兜底色相上，
        // 跟某门教务课撞成同一个颜色 —— 手动课和教务课在同一张网格里，撞色就分不清了。
        runCatching { ManualCourseStore.usedNames() }.getOrDefault(emptyList()).forEach { names.add(it) }
        // 第 176 轮：日程名同样并入。它们也画在同一张网格里（ScheduleEventStore.toCourseItem），
        // 之前漏了这一步，日程全走 hash 兜底色相，两条日程之间、日程与课程之间都会撞色。
        runCatching { ScheduleEventStore.all().map { it.name.trim() } }.getOrDefault(emptyList())
            .forEach { if (it.isNotEmpty()) names.add(it) }
        return names.toList()
    }

    fun cacheLastModified(): Long {
        if (!::cacheFile.isInitialized) return 0L
        return if (cacheFile.exists()) cacheFile.lastModified() else 0L
    }

    /** 某周缓存文件的写入时间；0 = 文件不存在（提醒选择「主缓存/周缓存谁更新」时用） */
    fun weekCacheLastModified(week: Int): Long {
        if (!::appDir.isInitialized) return 0L
        val f = File(appDir, "schedule_w$week.json")
        return if (f.exists()) f.lastModified() else 0L
    }

    /**
     * 该周缓存缺失时补拉一次（已存在则什么都不做）。
     *
     * 上课提醒的窗口是「今天起 7 天」，跨周那一段只能读 `schedule_w{N}.json`；
     * 不补拉的话，用户没在课表页翻到下一周，下周的课就一个闹钟都排不出来。
     * 不刷新小组件（updateWidget = false），避免 updateAll → load → 补拉的递归。
     */
    suspend fun ensureWeekCached(week: Int) {
        // 演示版不联网：周数据永远“已存在”
        if (BuildConfig.DEMO) return
        if (week < 1 || !::appDir.isInitialized) return
        if (loadCachedWeek(week) != null) return
        runCatching { refresh(week, updateWidget = false) }
    }

    /**
     * 网络拉取。week=null 表示不带周次参数（拿当前周次元信息），
     * 带周次则对齐官方 App 的 GetSchedule&week=N 请求。
     */
    suspend fun refresh(week: Int? = null, updateWidget: Boolean = true): ScheduleResponse {
        // 演示版：不握手、不请求 miniapp，直接返回内存测试课表
        if (BuildConfig.DEMO) return com.lanhang.miuix.demo.DemoData.schedule
        // 确保 miniapp 会话有效
        if (!hasMiniappSession()) {
            val ok = MiniappApi.handshake(Session.deviceId(AppContext.instance))
            if (!ok) {
                throw ApiException(-1, AppContext.instance.getString(R.string.error_schedule_login))
            }
        }
        val raw = MiniappApi.getScheduleRaw(week)
        val resp = gson.fromJson(raw, ScheduleResponse::class.java)
        if (resp?.code != 0 || resp.data == null) {
            throw ApiException(
                resp?.code ?: -1,
                resp?.msg ?: AppContext.instance.getString(R.string.error_schedule_request)
            )
        }
        if (week == null) {
            // 换学期（xnxqId 变了）时旧学期的按周缓存必须作废：
            // 它们躺在 filesDir 里不会被覆盖，而 load() 在「本周」优先读周文件，
            // 命中上一学期同号周的数据后课程会被周次过滤成空 —— 提醒与桌面小组件一起静默失效。
            val oldTerm = loadCached()?.data?.termId
            val newTerm = resp.data.termId
            if (!oldTerm.isNullOrBlank() && !newTerm.isNullOrBlank() && oldTerm != newTerm) {
                appDir.listFiles { f -> f.name.startsWith("schedule_w") && f.name.endsWith(".json") }
                    ?.forEach { it.delete() }
                Log.d(TAG, "term changed $oldTerm -> $newTerm, weekly caches cleared")
            }
            cacheFile.writeText(raw)
            val currentWeek = resp.data.weekInfo?.currentWeek?.trim()?.toIntOrNull() ?: 0
            if (currentWeek > 0) {
                Session.scheduleWeekAnchorAt = System.currentTimeMillis()
                Session.scheduleWeekAnchorWeek = currentWeek
            }
        } else {
            File(appDir, "schedule_w$week.json").writeText(raw)
        }
        Log.d(TAG, "refreshed week=$week ${raw.length} bytes")
        if (updateWidget) ScheduleWidgetUpdater.updateAll(AppContext.instance)
        return resp
    }

    /** 简易判断是否已有 miniapp 会话 Cookie */
    private fun hasMiniappSession(): Boolean {
        val cookies = ApiClient.allCookies()
        return cookies.keys.any { it.contains("miniapp") || it.contains("nchu.edu.cn") }
    }
}

// AppContext 已于第五十一轮搬进 :engine 模块（engine/.../schedule/AppContext.kt）：
// 协议层需要它，而协议层不能反向依赖 app 的业务源码。全限定名不变
// （com.lanhang.miuix.schedule.AppContext），所以本文件及其他调用方都不需要改。
