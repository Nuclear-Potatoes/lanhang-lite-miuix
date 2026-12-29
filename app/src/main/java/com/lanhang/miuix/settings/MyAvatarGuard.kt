package com.lanhang.miuix.settings

import android.content.Context
import android.net.Uri
import android.util.Log
import com.lanhang.miuix.net.StaffBrief
import com.lanhang.miuix.schedule.AppContext
import com.lanhang.miuix.session.Session
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 本人头像「本地锁定 + 被同步覆盖后自动写回」（第一百一十三轮，参考 lanhang-lite `6fcd3dd`）。
 *
 * 背景：`PUT /staffs/{uid}/portrait` 改完立即生效，但学校组织架构定时同步会把
 * `portrait_url` 改回人事库原值，过一阵头像自己变回旧图。
 *
 * 对策两层：
 * 1. **本地显示锁定**：上传成功后把 512/1024 两档 JPEG 原子写入 `filesDir/my_avatar/`，
 *    展示「我」头像的地方优先用本地 `file://` 地址 —— 不依赖远端是否被改回，
 *    顺带绕开内网照片服务在校外/流量下加载不出来的问题。
 * 2. **服务端自动写回**：任何接口拉到本人资料时发现头像已不是本次上传的值，
 *    后台用已上传的 URL 重新 PUT 一次；URL 被媒体服务清理则用本地 JPEG 重传。
 *    写回有冷却时间，避免和学校同步互相覆盖。
 */
object MyAvatarGuard {
    private const val TAG = "MyAvatarGuard"
    private const val PREFS = "my_avatar_guard"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_UID = "uid"
    private const val KEY_THUMB = "thumb_url"
    private const val KEY_BIG = "big_url"
    private const val KEY_ORIG_THUMB = "orig_thumb_url"
    private const val KEY_ORIG_BIG = "orig_big_url"
    private const val KEY_LAST_PUSH_AT = "last_push_at"
    private const val KEY_LAST_CHECK_AT = "last_check_at"

    /** 自动写回最小间隔：20 分钟，避免学校每次同步都和客户端互相覆盖 */
    private const val PUSH_COOLDOWN_MS = 20 * 60 * 1000L

    /** 回前台主动校验的最小间隔：30 分钟（大于写回冷却，避免刚改完就被自己拦住） */
    private const val CHECK_INTERVAL_MS = 30 * 60 * 1000L

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pushing = AtomicBoolean(false)

    /** 撤回时递增，使已排队/飞行中的写回任务在发请求前主动放弃 */
    @Volatile
    private var generation: Int = 0

    private fun sp(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun dir(context: Context): File =
        File(context.applicationContext.filesDir, "my_avatar")

    /**
     * 取目录里最新的一张（按前缀区分大图/缩略图）。
     * 2026-12-28：改名改为带时间戳 `big_<stamp>.jpg` / `thumb_<stamp>.jpg`，
     * 换图后 URL 跟着变，图片库（Coil）不会因为键还是同一个 `file://…/big.jpg` 而继续显示旧头像；
     * 旧版本留下的固定名 `big.jpg` / `thumb.jpg` 同样命中前缀，照常兼容读取。
     */
    private fun latestIn(dir: File, prefix: String): File? =
        dir.listFiles()
            ?.filter { it.name.startsWith(prefix) && it.name.endsWith(".jpg") && it.length() > 0L }
            ?.maxByOrNull { it.lastModified() }

    private fun isActive(context: Context): Boolean {
        val s = sp(context)
        val ownerUid = s.getString(KEY_UID, "").orEmpty()
        return s.getBoolean(KEY_ENABLED, false) &&
            ownerUid.isNotBlank() &&
            ownerUid == Session.userId
    }

    /** 上传成功后落盘本地图并开启保护（必须在 IO 线程调用） */
    fun onAvatarUploaded(
        context: Context,
        thumbUrl: String,
        bigUrl: String,
        thumbJpg: ByteArray,
        bigJpg: ByteArray,
        prevThumbUrl: String = "",
        prevBigUrl: String = "",
    ) {
        val ctx = context.applicationContext
        val stamp = System.currentTimeMillis()
        val dir = dir(ctx)
        val thumbName = "thumb_$stamp.jpg"
        val bigName = "big_$stamp.jpg"
        writeAtomic(File(dir, thumbName), thumbJpg)
        writeAtomic(File(dir, bigName), bigJpg)
        // 只保留最新这一对，清掉上一版和旧版固定名文件
        dir.listFiles()?.forEach { f ->
            if (f.name != thumbName && f.name != bigName) runCatching { f.delete() }
        }
        val editor = sp(ctx).edit()
            .putBoolean(KEY_ENABLED, true)
            .putString(KEY_UID, Session.userId)
            .putString(KEY_THUMB, thumbUrl)
            .putString(KEY_BIG, bigUrl)
            .putLong(KEY_LAST_PUSH_AT, 0L)
            // 刚上传成功，服务端此刻一定是新图，30 分钟内的主动校验没有意义
            .putLong(KEY_LAST_CHECK_AT, System.currentTimeMillis())
        // 学校原版地址只在还没记录过时保存一次，避免第二次换头像把上一张自定义图当原版
        val savedOrig = sp(ctx).getString(KEY_ORIG_THUMB, "").orEmpty()
        if (savedOrig.isBlank() && isSchoolPhotoUrl(prevThumbUrl)) {
            editor.putString(KEY_ORIG_THUMB, prevThumbUrl)
            editor.putString(
                KEY_ORIG_BIG,
                prevBigUrl.takeIf { isSchoolPhotoUrl(it) }.orEmpty().ifBlank { prevThumbUrl },
            )
        }
        editor.apply()
        Session.avatarUrl = Uri.fromFile(File(dir, bigName)).toString()
    }

    fun hasPinnedAvatar(): Boolean = isActive(AppContext.instance)

    data class RestoreOutcome(
        val serverOk: Boolean,
        val thumbUrl: String,
        val bigUrl: String,
    )

    /**
     * 撤回自定义头像、恢复学校原版（必须在 IO 线程调用）：
     * 1. 尽力把服务端写回学校原图（优先用首次改头像前记录的地址）；
     * 2. 无论写入成功与否，都关闭本地锁定、删除本地文件，本机立刻回到跟随服务端的状态。
     */
    fun restoreSchoolOriginal(context: Context): RestoreOutcome {
        val ctx = context.applicationContext
        generation++
        val s = sp(ctx)
        val origT = s.getString(KEY_ORIG_THUMB, "").orEmpty()
        val origB = s.getString(KEY_ORIG_BIG, "").orEmpty()

        val server = runCatching { AvatarChanger.currentServerPortrait() }.getOrNull()
        val serverT = server?.first.orEmpty()
        val serverB = server?.second.orEmpty()

        var targetT = origT
        var targetB = origB.ifBlank { origT }
        if (targetT.isBlank() && isSchoolPhotoUrl(serverT)) {
            targetT = serverT
            targetB = serverB.ifBlank { serverT }
        }

        val serverOk: Boolean = try {
            when {
                server != null && targetT.isBlank() -> true
                server != null && serverT == targetT -> true
                targetT.isNotBlank() ->
                    runCatching { AvatarChanger.reapplyPortrait(targetT, targetB) }.getOrDefault(false)
                else -> false
            }
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            false
        }

        val finalThumb = targetT.ifBlank { serverT }
        val finalBig = (targetB.ifBlank { targetT }).ifBlank { serverB.ifBlank { serverT } }

        s.edit().clear().apply()
        runCatching { dir(ctx).deleteRecursively() }
        Session.avatarUrl = finalBig.ifBlank { finalThumb }
        generation++
        pushing.set(false)
        return RestoreOutcome(serverOk = serverOk, thumbUrl = finalThumb, bigUrl = finalBig)
    }

    private fun isSchoolPhotoUrl(url: String): Boolean =
        url.contains("userphoto", ignoreCase = true)

    /** 自己头像的展示地址：优先本地文件（离线/校外也能秒出），没有才退回服务端地址 */
    fun selfDisplayUrl(): String? {
        val ctx = AppContext.instance
        if (!isActive(ctx)) return null
        localBigUri(ctx)?.let { return it }
        val s = sp(ctx)
        return s.getString(KEY_BIG, "").orEmpty()
            .ifBlank { s.getString(KEY_THUMB, "").orEmpty() }
            .takeIf { it.isNotBlank() }
    }

    /** 把「我」的资料里头像字段替换为本地锁定头像（供 UserInfoCache / UI 统一使用） */
    fun applyToBrief(brief: StaffBrief): StaffBrief {
        val ctx = AppContext.instance
        if (!isActive(ctx) || brief.id != Session.userId) return brief
        val local = localBigUri(ctx) ?: localThumbUri(ctx)
        return if (local != null) brief.copy(portrait_url = local) else brief
    }

    /**
     * 网络拉到一条本人资料时调用：若服务端头像已被组织架构同步覆盖，后台自动写回。
     * 非本人、未开启保护、服务端仍为新头像或处于冷却期内都直接返回。
     */
    fun onServerBrief(brief: StaffBrief?) {
        if (brief == null || brief.id.isNullOrBlank() || brief.id != Session.userId) return
        val ctx = AppContext.instance
        if (!isActive(ctx)) return
        val serverThumb = brief.portrait_url.orEmpty()
        if (serverMatches(ctx, serverThumb)) return

        val now = System.currentTimeMillis()
        val s = sp(ctx)
        val lastPush = s.getLong(KEY_LAST_PUSH_AT, 0L)
        if (now - lastPush < PUSH_COOLDOWN_MS) return
        if (!pushing.compareAndSet(false, true)) return
        // 先记时间再进协程：避免连续几批响应同时触发多次 PUT
        s.edit().putLong(KEY_LAST_PUSH_AT, now).apply()

        val pinnedThumb = s.getString(KEY_THUMB, "").orEmpty()
        val pinnedBig = s.getString(KEY_BIG, "").orEmpty()
        val gen = generation
        ioScope.launch {
            try {
                if (generation != gen || !isActive(ctx) || Session.userId.isBlank()) return@launch
                val ok = runCatching { AvatarChanger.reapplyPortrait(pinnedThumb, pinnedBig) }
                    .getOrDefault(false)
                if (ok || generation != gen) return@launch

                // URL 可能已被媒体服务回收：用本地持久化的 JPEG 重新上传一次
                val local = latestIn(dir(ctx), "big")
                if (local != null) {
                    runCatching { AvatarChanger.change(ctx, Uri.fromFile(local)) }
                        .onFailure { e ->
                            if (e is kotlinx.coroutines.CancellationException) throw e
                            Log.w(TAG, "自动写回头像失败", e)
                        }
                }
            } finally {
                pushing.set(false)
            }
        }
    }

    /**
     * 回前台主动校验（第一百一十五轮）。
     *
     * 为什么需要：[com.lanhang.miuix.mine.MineFragment] 的 `ensureStaff()` 与
     * [com.lanhang.miuix.moments.UserInfoCache.resolve] 都带「只拉一次」去重，
     * 一个进程里通常只在启动后拿到一次本人资料。若那一次学校组织架构同步还没跑，
     * 之后服务端被改回就不会再检查 —— 自己看本地图没问题，别人看到的却是学校旧图。
     *
     * 这里按 [CHECK_INTERVAL_MS] 节流主动拉一次 `GET /staffs/{uid}`，是否真的写回
     * 交给 [onServerBrief]（它自带 [PUSH_COOLDOWN_MS] 冷却与 URL 失效后的重传）。
     */
    fun checkAndRepush() {
        val ctx = AppContext.instance
        if (!isActive(ctx)) return
        val uid = Session.userId
        if (uid.isBlank()) return
        val now = System.currentTimeMillis()
        val s = sp(ctx)
        if (now - s.getLong(KEY_LAST_CHECK_AT, 0L) < CHECK_INTERVAL_MS) return
        // 先记时间再进协程：连续回前台不会叠出多次请求
        s.edit().putLong(KEY_LAST_CHECK_AT, now).apply()
        ioScope.launch {
            if (!isActive(ctx) || Session.userId != uid) return@launch
            val server = runCatching { AvatarChanger.currentServerPortrait() }
                .getOrNull() ?: return@launch
            onServerBrief(StaffBrief(id = uid, portrait_url = server.first))
        }
    }

    private fun serverMatches(context: Context, serverThumb: String): Boolean {
        val s = sp(context)
        val candidates = setOf(
            s.getString(KEY_THUMB, "").orEmpty(),
            s.getString(KEY_BIG, "").orEmpty(),
        ).filter { it.isNotBlank() }
        if (candidates.isEmpty()) return true
        if (serverThumb.isBlank()) return false
        return serverThumb in candidates
    }

    private fun localBigUri(context: Context): String? =
        latestIn(dir(context), "big")?.let { Uri.fromFile(it).toString() }

    private fun localThumbUri(context: Context): String? =
        latestIn(dir(context), "thumb")?.let { Uri.fromFile(it).toString() }

    /** 先写临时文件再替换，避免 UI 线程读到写了一半的图片 */
    private fun writeAtomic(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }
}
