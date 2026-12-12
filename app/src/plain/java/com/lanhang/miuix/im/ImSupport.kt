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
import com.lanhang.miuix.mine.ContactsUiState
import com.lanhang.miuix.ui.miuix.PageListStates
import com.lanhang.miuix.ui.miuix.rememberPageListStates

/**
 * 私信 / 通讯录 / 通知设置在 main 源集里的唯一入口（保守版实现）。
 *
 * 保守版不带融云 AAR，也不暴露私信 / 通讯录 / 好友 / 私信通知设置入口：
 * 非 UI 方法一律空实现，UI 方法渲染空 Box（入口已隐藏，属于不可达代码）。
 */
object ImSupport {

    const val ENABLED: Boolean = false

    /** 通讯录入口是否可见（自用版 / 演示版可见，保守版隐藏） */
    const val CONTACTS_ENABLED: Boolean = false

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
        Box(modifier.fillMaxSize())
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
