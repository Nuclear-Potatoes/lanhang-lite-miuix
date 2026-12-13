package com.lanhang.miuix.moments

import android.content.Context
import android.content.SharedPreferences

/**
 * 第一百零八轮：「消息」页显示范围的本地开关。
 *
 * 第二十四轮定的规则是「只提示与我自己的帖子有关的互动」，但服务端 `/message/history`
 * 其实还会把「我参与过的帖子」上的新互动推下来（我赞过/评论过的别人的动态，别人再评论，
 * 我也会收到一条）。现在给用户一个本机开关：
 *
 * - 关闭（默认）= 只保留我自己帖子上的互动，和以前一致；
 * - 打开 = 服务端返回什么就显示什么，包括别人动态下我参与过的互动。
 *
 * 只影响**展示与角标口径**，不改变任何请求参数 —— 两种模式拉的是同一份 `/message/history`。
 */
object MomentMessageScope {

    private const val FILE = "lanhang_moment_message"
    private const val KEY_ALL = "all_interactions"

    private var sp: SharedPreferences? = null

    fun init(context: Context) {
        sp = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    /** true = 显示全部互动；false（默认）= 只显示我自己帖子上的互动 */
    var allInteractions: Boolean
        get() = sp?.getBoolean(KEY_ALL, false) ?: false
        set(value) {
            sp?.edit()?.putBoolean(KEY_ALL, value)?.apply()
        }
}
