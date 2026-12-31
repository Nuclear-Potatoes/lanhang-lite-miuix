package com.lanhang.miuix

import android.app.Application
import android.app.Application.ActivityLifecycleCallbacks
import com.lanhang.miuix.grades.GradesRepository
import com.lanhang.miuix.net.ApiClient
import com.lanhang.miuix.net.MiniappApi
import com.lanhang.miuix.net.MomentsApi
import com.lanhang.miuix.schedule.AppContext
import com.lanhang.miuix.schedule.ScheduleRepository
import com.lanhang.miuix.session.AppLanguage
import com.lanhang.miuix.session.Session

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        installCrashLogger()
        ApiClient.init(this)
        MiniappApi.init(this)
        MomentsApi.init(this)
        Session.init(this)
        // 第 186 轮：AppContext 必须排在 applyTheme() 之前。
        // applyTheme() 里的 NexioStyle.init() / BottomBarStyleStore.init() 都靠 AppContext.instance
        // 读 SharedPreferences，而它是 lateinit —— 以前这里排在 applyTheme 之后，
        // 两个 init 里 runCatching 吞掉了 UninitializedPropertyAccessException 直接返回默认值，
        // 结果是「界面材质」「底栏样式」改完重启就丢（材质退回柔光、底栏退回贴边）。
        AppContext.init(this)
        // 旧版用 AppCompat 的 per-app language 会把语言写进系统设置，
        // 它的优先级高于我们 wrap 的语言，所以这里清一次，避免「跟随系统」被系统记录盖掉
        if (!androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().isEmpty) {
            androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
                androidx.core.os.LocaleListCompat.getEmptyLocaleList()
            )
        }
        // 语言必须在任何 Activity 创建前 prime（见 LocaleHelper：不用系统的 per-app locale）
        AppLanguage.apply(Session.language)
        // 主题档位的进程级真相源：必须在任何 Activity 创建前就位。
        // 2026-10-30：系统切夜间模式界面不变（深色不跟随系统）就是因为各处读的是
        // Activity 缓存/被 createConfigurationContext 冻结的 configuration，详见 ThemeState 注释。
        com.lanhang.miuix.ui.miuix.ThemeState.init(this)
        applyTheme()
        // 校园网密码的 Keystore 存储（第十六轮）
        com.lanhang.miuix.campusnet.CampusNetStore.init(this)
        ScheduleRepository.init(this)
        GradesRepository.init(this)
        // 工作圈关键词过滤 + 上课提醒（第三十一轮）
        com.lanhang.miuix.moments.MomentsFilterStore.init(this)
        // 第一百零八轮：「消息」页显示全部互动 / 只看我的帖子（本机开关）
        com.lanhang.miuix.moments.MomentMessageScope.init(this)
        // 第一百一十六轮：工作圈「保留已删除动态」的开关（未启用该能力的变体是空实现）
        com.lanhang.miuix.moments.DeletedFeedGuard.init(this)
        com.lanhang.miuix.ui.miuix.PredictiveBack.init(this)
        com.lanhang.miuix.schedule.ClassReminderStore.init(this)
        // 演示版：把测试用户写进工作圈 / 通讯录共用的用户缓存（不发任何请求）
        if (BuildConfig.DEMO) {
            com.lanhang.miuix.demo.DemoData.seed()
        }
        // 私信：通知设置初始化等；由变体实现提供，未启用的变体为空实现
        com.lanhang.miuix.im.ImSupport.onAppCreate()
        // 每次冷启动对一次账：应用更新、改过时区、上次排定失败都靠这一步自愈
        com.lanhang.miuix.schedule.ClassReminder.rearm(this)
        com.lanhang.miuix.schedule.ScheduleEventReminder.rearm(this)
        // 对话框宿主跟踪：任何地方误传 Application context 时也能挂到前台 Activity 上
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: android.app.Activity) {
                (activity as? androidx.activity.ComponentActivity)?.let { com.lanhang.miuix.ui.miuix.DialogHost.onResumed(it) }
                // 主题对账：通知栏/快捷开关切深浅色时，config change 不一定派发到进程，
                // 一回到前台就主动问一次系统（详见 ThemeState.refresh 的注释）。
                val wasDark = com.lanhang.miuix.ui.miuix.ThemeState.isDark
                com.lanhang.miuix.ui.miuix.ThemeState.refresh(activity)
                if (wasDark != com.lanhang.miuix.ui.miuix.ThemeState.isDark) {
                    // Compose 层读的是 state，自己会重组；XML 背景色与自绘课表得手动补一刀
                    activity.window?.decorView?.let { decor -> decor.post { decor.invalidate() } }
                    (activity as? com.lanhang.miuix.ui.MainActivity)?.onSystemThemeChanged()
                }
            }

            override fun onActivityPaused(activity: android.app.Activity) {
                (activity as? androidx.activity.ComponentActivity)?.let { com.lanhang.miuix.ui.miuix.DialogHost.onPaused(it) }
            }

            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) {}
            override fun onActivityStarted(activity: android.app.Activity) {}
            override fun onActivityStopped(activity: android.app.Activity) {}
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
            override fun onActivityDestroyed(activity: android.app.Activity) {}
        })
    }

    /**
     * 未捕获异常落盘：`filesDir/crash-<时间>.txt`（只留最近 5 个）。
     * adb 取：`adb shell run-as com.lanhang.miuix cat files/crash-<时间>.txt`
     * 2026-10-24 加：切页/对话框崩溃现场靠它定位，别再靠猜。
     */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val text = android.util.Log.getStackTraceString(throwable)
                android.util.Log.e("LanhangCrash", text)
                val name = "crash-" + System.currentTimeMillis() + ".txt"
                val dir = filesDir
                java.io.File(dir, name).writeText(text, Charsets.UTF_8)
                // 同时写一份到 /sdcard/Android/data/<包名>/files/，用户在文件管理器里能直接拿到
                runCatching {
                    getExternalFilesDir(null)?.let { ext -> java.io.File(ext, name).writeText(text, Charsets.UTF_8) }
                }
                dir.listFiles { _, name -> name.startsWith("crash-") }
                    ?.sortedByDescending { it.name }
                    ?.drop(5)
                    ?.forEach { it.delete() }
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun applyTheme() {
        // 进程级主题状态同步一份：Compose 层读 ThemeState.isDark，不再依赖 Activity configuration
        com.lanhang.miuix.ui.miuix.ThemeState.applyMode(Session.themeMode)
        com.lanhang.miuix.ui.miuix.NexioStyle.init()
        // 第 186 轮：底栏形态（贴边 / 悬浮）也从同一份 SharedPreferences 读回
        com.lanhang.miuix.ui.shell.BottomBarStyleStore.init()
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
            when (Session.themeMode) {
                "light" -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
                "dark" -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
                else -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }
}
