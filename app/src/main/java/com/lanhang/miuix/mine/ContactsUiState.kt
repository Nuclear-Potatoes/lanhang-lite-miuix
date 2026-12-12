package com.lanhang.miuix.mine

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lanhang.miuix.net.Department
import com.lanhang.miuix.net.StaffSearchHit

/**
 * 通讯录的跨页面状态（2026-10-26 用户反馈后提升到页面之上）。
 *
 * 用户从「通讯录 → 某部门 → 某人 → 个人主页」按返回时，应该回到**那个人所在的部门**，
 * 而不是回「我的」根页、也不是回到通讯录根层。个人主页现在是「我的」这一栈里的独立页面
 * （[MinePage.PROFILE_OTHER]），通讯录会离开组合，所以下钻栈与已加载的树不能再放在
 * `remember` 里，必须由 [MineScreen] 记住并传进来。
 *
 * 2026-12 双版本拆分：状态类留在 main 源集（`ContactsScreen` 自身已随通讯录迁到 self），
 * 「我的」页栈与顶栏返回逻辑仍按变体无关的方式持有它。
 */
@Stable
class ContactsUiState {
    var tree by mutableStateOf<List<Department>?>(null)
    var error by mutableStateOf<String?>(null)
    var query by mutableStateOf("")
    /** 重试计数：自增触发重新拉树 */
    var reload by mutableIntStateOf(0)

    /** 下钻栈：空 = 根层（教职工 / 学生 …） */
    val path = mutableStateListOf<Department>()

    /** 搜索命中的「人」（`POST /staffs/search`：学号 / 姓名都能查） */
    var staffHits by mutableStateOf<List<StaffSearchHit>>(emptyList())

    /** 人员搜索在飞：只在真的没结果时才显示「没有找到」 */
    var staffSearching by mutableStateOf(false)

    /**
     * 退一级目录（顶栏返回箭头 / 系统返回键都走这里）。
     * 已经在通讯录根层时返回 false，让调用方去退「我的」页栈。
     */
    fun popOneLevel(): Boolean {
        if (path.isEmpty()) return false
        path.removeAt(path.lastIndex)
        return true
    }

    /**
     * 返回一步：**先退出搜索**，再退一级目录。
     *
     * 第二十轮（2026-10-27）用户反馈：在通讯录里搜索、输入了内容之后点返回，
     * 会一路退回「我的」页——因为搜索态没被当成一层。现在搜索态是一层：
     * 返回先把关键词清空、留在刚才那一页通讯录，再按一次才退目录。
     */
    fun backOnce(): Boolean {
        if (query.isNotBlank()) {
            query = ""
            staffHits = emptyList()
            staffSearching = false
            return true
        }
        return popOneLevel()
    }
}
