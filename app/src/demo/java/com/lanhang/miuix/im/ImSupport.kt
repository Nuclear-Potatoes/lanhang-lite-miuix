package com.lanhang.miuix.im

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.lanhang.miuix.mine.ContactsScreen
import com.lanhang.miuix.mine.ContactsUiState
import com.lanhang.miuix.ui.miuix.PageListStates
import com.lanhang.miuix.ui.miuix.rememberPageListStates

/**
 * 私信 / 通讯录 / 通知设置在 main 源集里的唯一入口（演示版实现）。
 *
 * 演示版不带融云 AAR：私信、好友、通知设置一律空实现 / 空 Box；
 * 只有通讯录保留（数据由 main 的 ContactsScreen 在 BuildConfig.DEMO 下走本地测试名单）。
 */
object ImSupport {

    const val ENABLED: Boolean = false

    /** 通讯录入口是否可见：演示版需要展示测试名单，因此单独开一个开关 */
    const val CONTACTS_ENABLED: Boolean = true

    fun onAppCreate() {}

    fun onForeground() {}

    fun onBackground() {}

    fun onLogout() {}

    fun isGroup(peerId: String): Boolean = false

    fun handleIntent(activity: Activity, intent: Intent): Boolean = false

    fun ensureNotifyPermission(activity: Activity) {}

    fun notifySummary(context: Context): String = ""

    @Composable
    fun Conversations(
        modifier: Modifier = Modifier,
        listState: LazyListState = rememberLazyListState(),
        onOpenChat: (String, String) -> Unit,
        onOpenProfile: (String) -> Unit = {},
        onOpenFriendRequests: () -> Unit = {},
    ) {
        Box(modifier.fillMaxSize())
    }

    @Composable
    fun Chat(
        peerId: String,
        peerName: String,
        modifier: Modifier = Modifier,
        listState: LazyListState = rememberLazyListState(),
        onOpenProfile: (String) -> Unit = {},
        onOpenSelf: () -> Unit = {},
    ) {
        Box(modifier.fillMaxSize())
    }

    @Composable
    fun FriendRequests(
        modifier: Modifier = Modifier,
        listState: LazyListState = rememberLazyListState(),
    ) {
        Box(modifier.fillMaxSize())
    }

    @Composable
    fun Contacts(
        modifier: Modifier = Modifier,
        state: ContactsUiState,
        onOpenProfile: (String) -> Unit = {},
        listStates: PageListStates = rememberPageListStates("contacts"),
    ) {
        ContactsScreen(
            modifier = modifier,
            state = state,
            onOpenProfile = onOpenProfile,
            listStates = listStates,
        )
    }

    @Composable
    fun NotifySettings(
        modifier: Modifier = Modifier,
        listState: LazyListState = rememberLazyListState(),
    ) {
        Box(modifier.fillMaxSize())
    }

    @Composable
    fun FriendChip(uid: String) {}
}
