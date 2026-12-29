package com.lanhang.miuix.mine

import com.lanhang.miuix.ui.miuix.pressableRow
import com.lanhang.miuix.ui.miuix.accentColor
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhang.miuix.R
import com.lanhang.miuix.im.ImSupport
import com.lanhang.miuix.moments.CommentEntry
import com.lanhang.miuix.moments.MomentItem
import com.lanhang.miuix.moments.MomentsScreen
import com.lanhang.miuix.net.StaffInfo
import com.lanhang.miuix.profile.ProfileStackHost
import com.lanhang.miuix.profile.ProfileStackState
import com.lanhang.miuix.profile.ProfileStore
import com.lanhang.miuix.session.Session
import com.lanhang.miuix.settings.UpdateChecker
import com.lanhang.miuix.settings.UpdatePrompt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.lanhang.miuix.ui.miuix.LanhangAvatar
import com.lanhang.miuix.ui.miuix.LanhangIcons
import com.lanhang.miuix.ui.miuix.g2.ContinuousRoundedRectangle
import com.lanhang.miuix.ui.miuix.NexioSectionLabel
import com.lanhang.miuix.ui.miuix.NexioSettingCard
import com.lanhang.miuix.ui.miuix.NexioSettingSearchBar
import com.lanhang.miuix.ui.miuix.NexioThemePreviewCards
import com.lanhang.miuix.ui.miuix.NexioUpdateHeroCard
import com.lanhang.miuix.ui.miuix.SettingRow
import com.lanhang.miuix.ui.miuix.MiuiNavStack
import com.lanhang.miuix.ui.miuix.rememberPageListStates
import com.lanhang.miuix.ui.miuix.showMiuixConfirm
import com.lanhang.miuix.ui.miuix.showMiuixInfo
import com.lanhang.miuix.ui.shell.ReportListScroll
import com.lanhang.miuix.ui.shell.ScrollToTop
import com.lanhang.miuix.ui.shell.animateScrollToTopSlow
import com.lanhang.miuix.ui.shell.ShellState
import com.lanhang.miuix.grades.GradesScreen
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.icon.extended.Notes
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Album
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Community
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Weeks
import top.yukonga.miuix.kmp.icon.extended.Scan
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Tasks
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image

/**
 * 「我的」这一栈里的页面编号。
 *
 * 层级只用来决定推入/返回的方向：[depth] 变大 = 往深处走（新页从右边滑进来），
 * 变小 = 返回（当前页往右滑出去）。设置 > 外观/课表工具/关于 是第三层。
 */
object MinePage {
    const val ROOT = 0
    /** 成绩（2026-10-26 第六轮从底栏挪进「我的」；底栏那个位置换成了「工作」） */
    const val GRADES = 1
    const val IDCARD = 2
    const val ALBUM = 3
    const val PROFILE = 4
    const val SETTINGS = 5
    const val APPEARANCE = 6
    const val TOOLS = 7
    const val ABOUT = 8
    const val CONTACTS = 9
    const val MESSAGES = 10
    const val IM = 11
    const val IM_CHAT = 12

    /** 第六十三轮第 3 条：私信 → 新的朋友（好友申请列表） */
    const val FRIEND_REQUESTS = 16

    /** 第六十三轮第 4 条：设置 → 通知（总开关 / 显示详情 / 免打扰时段） */
    const val NOTIFY_SETTINGS = 17

    /** 第七十三轮第 2 条：设置 → 账号 → 账号与安全（改密码 / 改手机号 / 权限控制入口） */
    const val ACCOUNT_SECURITY = 18

    /** 第七十三轮第 2 条：账号与安全 → 权限控制（谁能看到手机号、邮箱…） */
    const val PRIVACY_CONTROL = 19

    /**
     * 通讯录里点「查看个人主页」（2026-10-26 新增）。
     *
     * 以前这里直接切到工作圈 Tab 去看那个人的主页，于是「通讯录 → 某人主页 → 返回」
     * 会跳回「我的」根页（用户反馈的第 5 条）。现在主页是本栈里的第三层：
     * ROOT → CONTACTS → PROFILE_OTHER，返回就是退回通讯录那一级目录。
     */
    const val PROFILE_OTHER = 13

    /** 设置 → 工作圈 → 工作圈过滤（第三十一轮） */
    const val MOMENTS_FILTER = 14

    /** 设置 → 通用 → 上课提醒（第三十一轮） */
    const val CLASS_REMINDER = 15

    fun depth(page: Int): Int = when (page) {
        ROOT -> 0
        APPEARANCE, TOOLS, ABOUT, IM_CHAT, PROFILE_OTHER, MOMENTS_FILTER, CLASS_REMINDER,
        FRIEND_REQUESTS, NOTIFY_SETTINGS, ACCOUNT_SECURITY, PRIVACY_CONTROL -> 2
        else -> 1
    }

    /** 页面对应的顶栏标题（返回键由宿主 MainActivity 挂） */
    fun titleRes(page: Int): Int = when (page) {
        GRADES -> R.string.tab_grades
        IDCARD -> R.string.idcard_title
        ALBUM -> R.string.mine_album
        PROFILE -> R.string.profile_title
        SETTINGS -> R.string.mine_settings
        APPEARANCE -> R.string.settings_appearance
        TOOLS -> R.string.settings_schedule_tools
        ABOUT -> R.string.mine_about
        CONTACTS -> R.string.mine_contacts
        MESSAGES -> R.string.mine_messages
        PROFILE_OTHER -> R.string.mine_profile
        MOMENTS_FILTER -> R.string.moments_filter_title
        CLASS_REMINDER -> R.string.class_reminder_title
        IM, IM_CHAT -> R.string.mine_im
        FRIEND_REQUESTS -> R.string.friend_requests_title
        NOTIFY_SETTINGS -> R.string.notify_settings_title
        ACCOUNT_SECURITY -> R.string.account_security_title
        PRIVACY_CONTROL -> R.string.privacy_control_title
        else -> R.string.tab_mine
    }
}

/** 「我的」整栈的渲染状态（Fragment 侧 [MineFragment] 装配，Compose 侧只读） */
data class MineUiState(
    val page: Int = MinePage.ROOT,
    /**
     * 页面过渡方向：true = 往深一层推入（新页从右进），false = 返回上一级（当前页往右出）。
     *
     * 2026-10-26 第四轮：原来靠 [MinePage.depth] 猜方向，一旦「同一层之间跳」
     * （聊天页 → 某人主页，两者 depth 都是 2）就会把**返回**也演成**推入**。
     * 现在方向由 [MineFragment] 的页面栈直接决定，动画永远和真实的前进/后退一致。
     */
    val forward: Boolean = true,
    // 我的资料
    val name: String = "",
    val staffNo: String = "",
    val department: String = "",
    val avatarUrl: String = "",
    // 设置页需要的几行值
    val account: String = "--",
    val version: String = "--",
    val proto: String = "--",
    val themeLabel: String = "",
    val materialLabel: String = "",
    val languageLabel: String = "",
    // 身份码
    val idCard: IdCardUiState = IdCardUiState(),
    // 我自己的资料 + 我发过的动态（相册与个人主页共用这一份）
    val selfStaff: StaffInfo? = null,
    val selfItems: List<MomentItem> = emptyList(),
    val selfLoading: Boolean = false,
    val selfRefreshing: Boolean = false,
    val selfEnded: Boolean = false,
    val selfRevision: Int = 0,
    /** 工作圈互动消息未读数（「消息」行右上角的角标） */
    val unreadCount: Int = 0,
    // 私信（聊天页的对方）
    val imPeerId: String = "",
    val imPeerName: String = "",
    // 通讯录里点进来的人的主页（PROFILE_OTHER）
    val otherUserId: String = "",
    val otherStaff: StaffInfo? = null,
    val otherItems: List<MomentItem> = emptyList(),
    val otherLoading: Boolean = false,
    val otherRefreshing: Boolean = false,
    val otherEnded: Boolean = false,
    val otherRevision: Int = 0,
)

/**
 * 「我的」页（底栏第 4 个 Tab）。
 *
 * 结构：头像资料卡 + 工作 / 身份码 / 相册 / 设置 / 关于 五行入口，
 * 身份码、相册、个人主页、设置下的三页都是**本栈内的二级页**，
 * 统一走 [miuixPushTransform]（只有一张纸在动），返回键由 [MineFragment] 拦。
 */
@Composable
fun MineScreen(
    state: MineUiState,
    /** 通讯录的下钻栈 + 组织树：由 [MineFragment] 持有，顶栏返回键才能「先退一级目录」 */
    contactsState: ContactsUiState,
    onOpenGrades: () -> Unit,
    onOpenIdCard: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenAbout: () -> Unit,
    /** 设置 → 工作圈 → 工作圈过滤 */
    onOpenMomentsFilter: () -> Unit,
    /** 设置 → 通用 → 上课提醒 */
    onOpenClassReminder: () -> Unit,
    /** 设置 → 通用 → 通知（第六十三轮第 4 条） */
    onOpenNotifySettings: () -> Unit,
    /** 设置 → 账号 → 账号与安全（第七十三轮第 2 条） */
    onOpenAccountSecurity: () -> Unit,
    /** 账号与安全 → 权限控制（第七十三轮第 2 条） */
    onOpenPrivacyControl: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenMessages: () -> Unit,
    /** 「私信」入口 → 会话列表 */
    onOpenIm: () -> Unit,
    /** 会话列表 / 个人主页 → 和这个 userId 的聊天页（第二个参数是顶栏标题：单聊=姓名，群聊=群名） */
    onOpenImChat: (String, String) -> Unit,
    /** 私信 → 新的朋友（好友申请列表，第六十三轮第 3 条） */
    onOpenFriendRequests: () -> Unit,
    /** 通讯录里点「查看个人主页」→ 切到工作圈看这个人的主页 */
    onOpenOtherProfile: (String) -> Unit,
    /** 消息里点某条互动 → 切到工作圈 */
    onOpenMoments: (String) -> Unit,
    onTheme: () -> Unit,
    onThemePreset: (Boolean) -> Unit = {},
    onMaterial: () -> Unit,
    onLanguage: () -> Unit,
    onExport: () -> Unit,
    onDebugSchedule: () -> Unit,
    onDiagnostics: () -> Unit,
    onLogout: () -> Unit,
    onRefreshIdCard: () -> Unit,
    /** 我的页头像右下角铅笔角标改完头像后，由 Fragment 重新读本地头像刷新显示 */
    onAvatarChanged: () -> Unit,
    onRefreshSelf: () -> Unit,
    onLoadMoreSelf: () -> Unit,
    onLike: (MomentItem) -> Unit,
    onPostComment: (MomentItem, String?, String) -> Unit,
    onDeleteComment: (MomentItem, CommentEntry) -> Unit,
    onDeletePost: (MomentItem) -> Unit,
    onImage: (List<String>, List<String>, Int, android.graphics.Rect?) -> Unit,
    // 别人的个人主页：整块交给共享实现（profile/ProfileHost.kt，与工作圈同一份代码）
    profileStack: ProfileStackState,
    profileStore: ProfileStore,
    /** 主页顶栏标题（「X 的个人主页」）→ 由 Fragment 去改 Toolbar */
    onProfileTitle: (String) -> Unit,
    /** 主页上的「发私信」→ 和这个人聊 */
    onMessageOther: (String, String) -> Unit,
) {
    // 通讯录的下钻栈由 [MineFragment] 持有（2026-10-26 第二轮：顶栏返回键要能逐级退回，
    // 所以状态必须放得比本 Composable 更高一层）

    // 每个页面各自一份列表滚动位置，**挂在这一层 AnimatedContent 之外**。
    // 2026-10-26 第九轮（用户第 3 条）：从页面底部进二级菜单再返回，一级页会跳回顶部——
    // 因为 AnimatedContent 只组合当前那一页，离开时整棵子树被销毁，页面里的
    // rememberLazyListState() 跟着没了。key 用 MinePage 编号，同一页每次进来都取回自己那份。
    val pageLists = rememberPageListStates("mine")
    // 第 124 轮：设置目录页搜索框（按标题/副标题过滤分组行）
    var settingsQuery by remember { mutableStateOf("") }

    // 2026-11-03 第六十轮（用户第 3 条）：检查更新的状态放在这一层，**不放进「关于」页的 item**。
    // LazyColumn 的 item 滚出屏幕就会被回收，正在查的时候滑下去再滑回来，
    // 「正在检查…」和上次的结果都会不见；放在 MineScreen 里则跨页往返都还在。
    val checkUpdateContext = androidx.compose.ui.platform.LocalContext.current
    var updateChecking by remember { mutableStateOf(false) }
    var updateHint by remember { mutableStateOf<String?>(null) }

    // 统一转场：几何/时长/曲线全在 ui/miuix/NavPush.kt 的 NavMotion 里（第十轮重写）
    MiuiNavStack(
        key = state.page,
        forward = state.forward,
        pageBackground = colorResource(R.color.page_bg),
    ) { pageKey: Any ->
        val page = pageKey as Int
        // 每页自带不透明底色：推入/退出时两页会重叠，透明根会透出下面那一页
        // 列表型页面用「页面底色」（#F7F7F7 / 暗色 #000000）铺底，白卡片才能分出组；
        // 动态流（相册、个人主页）沿用 Miuix 的 background，和工作圈那页保持一致。
        val isFeedPage = page == MinePage.ALBUM || page == MinePage.PROFILE ||
            page == MinePage.PROFILE_OTHER
        val pageBg = if (isFeedPage) {
            MiuixTheme.colorScheme.background
        } else {
            colorResource(R.color.page_bg)
        }
        // 底色必须由页面自己铺（两页重叠时不能透出下面那一页）；
        // 圆角裁剪交给 MiuiNavStack，只在转场过程中裁。
        val pageModifier = Modifier
            .fillMaxSize()
            .background(pageBg)

        when (page) {
            MinePage.ALBUM -> Box(pageModifier) {
                // 点别人头像/名字进他人主页再返回：这一页的组合会被销毁重建，滚动位置要留住。
                // 与通讯录同款（ContactsScreen）：离开时存「下标+偏移」，等数据回来再补回去
                // —— 列表先变空再填满会把 LazyListState 的下标夹走，光靠状态对象本身不够。
                val albumListState = pageLists.of(MinePage.ALBUM)
                DisposableEffect(Unit) {
                    onDispose { pageLists.savePosition(MinePage.ALBUM, albumListState) }
                }
                LaunchedEffect(state.selfItems.size) {
                    if (state.selfItems.isNotEmpty()) {
                        pageLists.restorePosition(MinePage.ALBUM, albumListState)
                    }
                }
                MomentsScreen(
                    items = state.selfItems,
                    loading = state.selfLoading,
                    refreshing = state.selfRefreshing,
                    ended = state.selfEnded,
                    emptyText = stringResource(R.string.album_empty),
                    revision = state.selfRevision,
                    onRefresh = onRefreshSelf,
                    onLoadMore = onLoadMoreSelf,
                    onLike = onLike,
                    onPostComment = onPostComment,
                    onDeleteComment = onDeleteComment,
                    onDeletePost = onDeletePost,
                    onImage = onImage,
                    onOpenPublish = {},
                    // 相册里虽然都是我发的动态，但评论/点赞的人可能是别人：
                    // 点谁的头像就进谁的主页（自己 → 「我的主页」，别人 → 他人主页）
                    onOpenProfile = { id ->
                        if (id.isBlank() || id == Session.userId) onOpenProfile()
                        else onOpenOtherProfile(id)
                    },
                    showFab = false,
                    listState = albumListState,
                )
            }

            // 设置 → 通知（第六十三轮第 4 条）：与其它二级页同构，整页交给 NotifySettingsScreen。
            // 列表滚动位置走 pageLists，返回再进来仍停在原处。
            MinePage.NOTIFY_SETTINGS -> Box(pageModifier) {
                ImSupport.NotifySettings(
                    modifier = Modifier.fillMaxSize(),
                    listState = pageLists.of(MinePage.NOTIFY_SETTINGS),
                )
            }
            // 设置 → 账号 → 账号与安全（第七十三轮第 2 条）
            MinePage.ACCOUNT_SECURITY -> Box(pageModifier) {
                AccountSecurityScreen(
                    modifier = Modifier.fillMaxSize(),
                    listState = pageLists.of(MinePage.ACCOUNT_SECURITY),
                    onOpenPrivacy = onOpenPrivacyControl,
                )
            }

            // 账号与安全 → 权限控制（第七十三轮第 2 条）
            MinePage.PRIVACY_CONTROL -> Box(pageModifier) {
                PrivacyControlScreen(
                    modifier = Modifier.fillMaxSize(),
                    listState = pageLists.of(MinePage.PRIVACY_CONTROL),
                )
            }

            MinePage.PROFILE -> Box(pageModifier) {
                // 自己主页里点别人头像 → 他人主页 → 返回：同样要留住滚动位置（同相册）。
                val profileListState = pageLists.of(MinePage.PROFILE)
                DisposableEffect(Unit) {
                    onDispose { pageLists.savePosition(MinePage.PROFILE, profileListState) }
                }
                LaunchedEffect(state.selfItems.size) {
                    if (state.selfItems.isNotEmpty()) {
                        pageLists.restorePosition(MinePage.PROFILE, profileListState)
                    }
                }
                UserProfilePage(
                    staff = state.selfStaff,
                    userId = "",
                    isSelf = true,
                    items = state.selfItems,
                    loading = state.selfLoading,
                    refreshing = state.selfRefreshing,
                    ended = state.selfEnded,
                    revision = state.selfRevision,
                    emptyText = stringResource(R.string.profile_empty_self),
                    onRefresh = onRefreshSelf,
                    onLoadMore = onLoadMoreSelf,
                    onLike = onLike,
                    onPostComment = onPostComment,
                    onDeleteComment = onDeleteComment,
                    onDeletePost = onDeletePost,
                    onImage = onImage,
                    onOpenProfile = { id ->
                        if (id.isNotBlank() && id != Session.userId) onOpenOtherProfile(id)
                    },
                    listState = profileListState,
                )
            }

            MinePage.IDCARD -> Box(pageModifier) {
                IdCardScreen(
                    state = state.idCard,
                    onRefresh = onRefreshIdCard,
                    listState = pageLists.of(MinePage.IDCARD),
                )
            }

            // 通讯录：组织架构树 → 部门 → 成员资料卡（数据走主 API，页面自己取数）
            MinePage.CONTACTS -> Box(pageModifier) {
                ImSupport.Contacts(
                    modifier = Modifier.fillMaxSize(),
                    state = contactsState,
                    onOpenProfile = onOpenOtherProfile,
                    listStates = pageLists,
                )
            }

            // 别人的个人主页：通讯录 / 消息 / 私信 / 相册 点进来都是这一份实现
            // （与工作圈相同：profile/ProfileHost.kt）
            MinePage.PROFILE_OTHER -> Box(pageModifier) {
                ProfileStackHost(
                    stack = profileStack,
                    store = profileStore,
                    onTitle = onProfileTitle,
                    onOpenProfile = onOpenOtherProfile,
                    onMessage = onMessageOther,
                    onImage = onImage,
                    emptyText = stringResource(R.string.profile_empty_other),
                )
            }

            // 消息：工作圈互动消息（评论 / 赞）
            MinePage.MESSAGES -> Box(pageModifier) {
                MessagesScreen(
                    modifier = Modifier.fillMaxSize(),
                    listState = pageLists.of(MinePage.MESSAGES),
                    onOpenMoments = onOpenMoments,
                    onOpenProfile = onOpenOtherProfile,
                )
            }

            // 私信：单聊 / 群聊的会话列表（由变体实现提供，界面全是 Miuix）
            MinePage.IM -> Box(pageModifier) {
                ImSupport.Conversations(
                    modifier = Modifier.fillMaxSize(),
                    listState = pageLists.of(MinePage.IM),
                    onOpenChat = { peerId, title -> onOpenImChat(peerId, title) },
                    onOpenProfile = onOpenOtherProfile,
                    // 第六十三轮第 3 条：会话列表顶部的「新的朋友」入口
                    onOpenFriendRequests = onOpenFriendRequests,
                )
            }

            // 私信 → 新的朋友：好友申请列表（第六十三轮第 3 条）
            MinePage.FRIEND_REQUESTS -> Box(pageModifier) {
                ImSupport.FriendRequests(
                    modifier = Modifier.fillMaxSize(),
                    listState = pageLists.of(MinePage.FRIEND_REQUESTS),
                )
            }

            // 私信：和某个人的聊天页（点头像/姓名进主页：别人 → 他人主页，自己 → 我的主页）
            MinePage.IM_CHAT -> Box(pageModifier) {
                ImSupport.Chat(
                    peerId = state.imPeerId,
                    peerName = state.imPeerName,
                    modifier = Modifier.fillMaxSize(),
                    listState = pageLists.of(MinePage.IM_CHAT),
                    onOpenProfile = onOpenOtherProfile,
                    onOpenSelf = onOpenProfile,
                )
            }

            // 成绩：2026-10-26 第六轮从底栏降到这里（底栏那个位置让给「工作」）
            MinePage.GRADES -> Box(pageModifier) { GradesScreen(listState = pageLists.of(MinePage.GRADES)) }

            // 工作圈过滤 / 上课提醒：都是自带 LazyColumn 的设置页，整页交给它们
            // （第三十一轮；滚动状态仍按 MinePage 编号复用自己的那份）
            MinePage.MOMENTS_FILTER -> Box(pageModifier) {
                com.lanhang.miuix.moments.MomentsFilterScreen(
                    listState = pageLists.of(MinePage.MOMENTS_FILTER),
                )
            }

            MinePage.CLASS_REMINDER -> Box(pageModifier) {
                com.lanhang.miuix.schedule.ClassReminderScreen(
                    listState = pageLists.of(MinePage.CLASS_REMINDER),
                )
            }

            else -> {
                val mineListState = pageLists.of(page)
                ReportListScroll(mineListState, ShellState.TAB_MINE)
                // 双击底栏「我的」回到顶部（用 ScrollToTopEffect：从二级页/他人主页返回时
                // 本页组合会重建，普通 LaunchedEffect 会拿旧 tick 再滚一次顶）
                com.lanhang.miuix.ui.shell.ScrollToTopEffect(ShellState.TAB_MINE) {
                    mineListState.animateScrollToTopSlow()
                }
                LazyColumn(
                    modifier = pageModifier,
                    state = mineListState,
                    contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                ) {
                    when (page) {
                        MinePage.SETTINGS -> settingsDirectoryItems(
                            state = state,
                            query = settingsQuery,
                            onQueryChange = { settingsQuery = it },
                            onOpenAppearance = onOpenAppearance,
                            onOpenTools = onOpenTools,
                            onOpenMomentsFilter = onOpenMomentsFilter,
                            onOpenClassReminder = onOpenClassReminder,
                            onOpenNotifySettings = onOpenNotifySettings,
                            onOpenAccountSecurity = onOpenAccountSecurity,
                            onOpenPrivacyControl = onOpenPrivacyControl,
                            onLogout = onLogout,
                        )


                        MinePage.APPEARANCE -> settingsAppearanceItems(
                            state = state,
                            onTheme = onTheme,
                            onThemePreset = onThemePreset,
                            onMaterial = onMaterial,
                            onLanguage = onLanguage,
                        )

                        MinePage.TOOLS -> settingsToolsItems(
                            onExport = onExport,
                            onDebugSchedule = onDebugSchedule,
                        )

                        MinePage.ABOUT -> settingsAboutItems(
                            state = state,
                            onDiagnostics = onDiagnostics,
                            updateChecking = updateChecking,
                            updateHint = updateHint,
                            onCheckUpdate = {
                                // 版本号拿不到（packageManager 抛异常的兜底是 "--"）就没法比大小，
                                // 直接说明情况，别让用户看到一次莫名其妙的「发现新版本」。
                                // 注意：这一段是普通 lambda，不是 @Composable 作用域，
                                // 所以文案一律走 context.getString，不能用 stringResource。
                                val ctx = checkUpdateContext
                                if (!state.version.any { it.isDigit() }) {
                                    showMiuixInfo(
                                        context = ctx,
                                        title = ctx.getString(R.string.settings_check_update),
                                        message = ctx.getString(R.string.settings_check_update_no_version),
                                        confirm = ctx.getString(R.string.common_ok),
                                    )
                                } else {
                                    // 2026-11-15 第八十三轮：检查更新的整条链路收进 UpdatePrompt，
                                    // 与「打开 App 自动检查一次」共用同一份实现（用户要求走一个渠道）。
                                    updateHint = null
                                    UpdatePrompt.checkAndPrompt(
                                        context = ctx,
                                        currentVersion = state.version,
                                        onChecking = { updateChecking = it },
                                        onHint = { updateHint = it },
                                    )
                                }
                            },
                        )

                        else -> mineRootItems(
                            state = state,
                            onOpenIm = onOpenIm,
                            onOpenProfile = onOpenProfile,
                            onOpenGrades = onOpenGrades,
                            onOpenIdCard = onOpenIdCard,
                            onOpenAlbum = onOpenAlbum,
                            onOpenSettings = onOpenSettings,
                            onOpenAbout = onOpenAbout,
                            onOpenContacts = onOpenContacts,
                            onOpenMessages = onOpenMessages,
                            onAvatarChanged = onAvatarChanged,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 我的首页

private fun androidx.compose.foundation.lazy.LazyListScope.mineRootItems(
    state: MineUiState,
    onOpenProfile: () -> Unit,
    onOpenGrades: () -> Unit,
    onOpenIdCard: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenContacts: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenIm: () -> Unit,
    onAvatarChanged: () -> Unit,
) {
    item("header") {
        NexioSettingCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pressableRow(onClick = { onOpenProfile() }, corner = 16.dp)
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 2026-12-28：头像右下角加铅笔圆形角标，点它直接走修改头像流程（与个人主页同一套实现）
                AvatarEditHost(onChanged = onAvatarChanged) { avatarEdit ->
                    Box {
                        LanhangAvatar(url = state.avatarUrl, name = state.name, size = 64.dp)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MiuixTheme.colorScheme.surface)
                                .clickable(enabled = !avatarEdit.busy) { avatarEdit.pick() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = LanhangIcons.Edit,
                                contentDescription = stringResource(R.string.avatar_change),
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.name.ifBlank { stringResource(R.string.mine_guest) },
                        style = MiuixTheme.textStyles.title3.copy(
                            fontWeight = FontWeight.Medium,
                        ),
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (state.staffNo.isBlank()) {
                            stringResource(R.string.mine_profile)
                        } else {
                            stringResource(R.string.profile_label_staff_no) + " " + state.staffNo
                        },
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    if (state.department.isNotBlank()) {
                        Text(
                            text = state.department,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                Icon(
                    imageVector = MiuixIcons.ChevronForward,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onBackgroundVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }

    // 2026-10-26 第六轮：底栏的「成绩」降到这里（底栏那个位置换成「工作」办事大厅）
    item("grades") {
        NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            MineRow(
                icon = MiuixIcons.Notes,
                tint = accentColor(Color(0xFF3B7DD8)),
                title = stringResource(R.string.tab_grades),
                summary = stringResource(R.string.mine_grades_summary),
                onClick = onOpenGrades,
            )
        }
    }

    item("contactsMessages") {
        NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            // 通讯录 / 私信只在部分变体可见；「消息」（工作圈互动）三个版本都保留
            if (ImSupport.CONTACTS_ENABLED) {
                MineRow(
                    icon = LanhangIcons.Contacts,
                    tint = accentColor(Color(0xFF3F8CE8)),
                    title = stringResource(R.string.mine_contacts),
                    summary = stringResource(R.string.mine_contacts_summary),
                    onClick = onOpenContacts,
                )
            }
            MineRow(
                icon = LanhangIcons.Message,
                tint = accentColor(Color(0xFFE2564F)),
                title = stringResource(R.string.mine_messages),
                summary = stringResource(R.string.mine_messages_summary),
                badge = state.unreadCount,
                onClick = onOpenMessages,
            )
            if (ImSupport.ENABLED) {
                MineRow(
                    icon = LanhangIcons.Bolt,
                    tint = accentColor(Color(0xFF3E9C63)),
                    title = stringResource(R.string.mine_im),
                    summary = stringResource(R.string.mine_im_summary),
                    onClick = onOpenIm,
                )
            }
        }
    }

    item("idAlbum") {
        NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            MineRow(
                icon = MiuixIcons.Scan,
                tint = accentColor(Color(0xFF8A63D2)),
                title = stringResource(R.string.mine_idcard),
                summary = stringResource(R.string.mine_idcard_summary),
                onClick = onOpenIdCard,
            )
            MineRow(
                icon = MiuixIcons.Album,
                tint = accentColor(Color(0xFFE8894A)),
                title = stringResource(R.string.mine_album),
                summary = stringResource(R.string.mine_album_summary),
                onClick = onOpenAlbum,
            )
        }
    }

    item("settingsAbout") {
        NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            MineRow(
                icon = MiuixIcons.Settings,
                tint = accentColor(Color(0xFF6E7B8B)),
                title = stringResource(R.string.mine_settings),
                summary = null,
                onClick = onOpenSettings,
            )
            MineRow(
                icon = MiuixIcons.Info,
                tint = accentColor(Color(0xFF2FA39A)),
                title = stringResource(R.string.mine_about),
                summary = stringResource(R.string.settings_about_version, state.version),
                onClick = onOpenAbout,
            )
        }
    }

    item("footer") {
        Text(
            text = stringResource(R.string.settings_footer),
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp, start = 24.dp, end = 24.dp),
        )
    }
}

/** 一行入口：彩色图标片 + 标题（可选副标题）+ 右箭头，行间用缩进分隔线 */
@Composable
private fun MineRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    summary: String?,
    badge: Int = 0,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressableRow(onClick = onClick, corner = 16.dp)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 第 125 轮：图标块与设置页 NexioIconTile 共用 G2 9dp 连续圆角 + 14% 浅彩底 + 19dp 彩色线性图标
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(ContinuousRoundedRectangle(9.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.body1.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (badge > 0) {
            Text(
                text = if (badge > 99) "99+" else badge.toString(),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MiuixTheme.colorScheme.primary)
                    .padding(horizontal = 7.dp, vertical = 1.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Icon(
            imageVector = MiuixIcons.ChevronForward,
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.size(20.dp),
        )
    }
}

// ---------------------------------------------------------------- 设置（二级栈）

private fun androidx.compose.foundation.lazy.LazyListScope.settingsDirectoryItems(
    state: MineUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenMomentsFilter: () -> Unit,
    onOpenClassReminder: () -> Unit,
    onOpenNotifySettings: () -> Unit,
    onOpenAccountSecurity: () -> Unit,
    onOpenPrivacyControl: () -> Unit,
    onLogout: () -> Unit,
) {
    // 第 124 轮：按 Nexio 设置主页复刻 —— 胶囊搜索栏 + 彩色图标块 + 无分隔线分组卡片
    fun hit(vararg texts: String?): Boolean =
        query.isBlank() || texts.any { !it.isNullOrBlank() && it.contains(query, ignoreCase = true) }

    item("search") {
        NexioSettingSearchBar(
            query = query,
            onQueryChange = onQueryChange,
            hint = stringResource(R.string.settings_search_hint),
        )
    }
    item("directory") {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val reminderSummary = com.lanhang.miuix.schedule.ClassReminderStore.summary(ctx)
        val notifySummary = ImSupport.notifySummary(ctx)
        val showAppearance = hit(stringResource(R.string.settings_appearance), state.themeLabel)
        val showTools = hit(stringResource(R.string.settings_schedule_tools), stringResource(R.string.settings_tools_summary))
        val showReminder = hit(stringResource(R.string.class_reminder_title), reminderSummary)
        val showNotify = ImSupport.ENABLED && hit(stringResource(R.string.notify_settings_title), notifySummary)
        if (showAppearance || showTools || showReminder || showNotify) {
            NexioSectionLabel(stringResource(R.string.settings_general_section))
            NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                if (showAppearance) {
                    SettingRow(
                        title = stringResource(R.string.settings_appearance),
                        summary = state.themeLabel,
                        icon = MiuixIcons.Settings,
                        iconTint = Color(0xFF3482FF),
                        onClick = onOpenAppearance,
                    )
                }
                if (showTools) {
                    SettingRow(
                        title = stringResource(R.string.settings_schedule_tools),
                        summary = stringResource(R.string.settings_tools_summary),
                        icon = MiuixIcons.Weeks,
                        iconTint = Color(0xFFFF5A4E),
                        onClick = onOpenTools,
                    )
                }
                if (showReminder) {
                    SettingRow(
                        title = stringResource(R.string.class_reminder_title),
                        summary = reminderSummary,
                        icon = MiuixIcons.Notes,
                        iconTint = Color(0xFF34C759),
                        onClick = onOpenClassReminder,
                    )
                }
                if (showNotify) {
                    SettingRow(
                        title = stringResource(R.string.notify_settings_title),
                        summary = notifySummary,
                        icon = MiuixIcons.Community,
                        iconTint = Color(0xFF8B5CF6),
                        onClick = onOpenNotifySettings,
                    )
                }
            }
        }
    }
    item("directoryMoments") {
        val momentsSummary = com.lanhang.miuix.moments.MomentsFilterStore.summary(
            androidx.compose.ui.platform.LocalContext.current,
        )
        if (hit(stringResource(R.string.moments_filter_title), momentsSummary)) {
            NexioSectionLabel(stringResource(R.string.settings_moments_section))
            NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                SettingRow(
                    title = stringResource(R.string.moments_filter_title),
                    summary = momentsSummary,
                    icon = MiuixIcons.GridView,
                    iconTint = Color(0xFFFF9500),
                    onClick = onOpenMomentsFilter,
                )
            }
        }
    }
    item("directoryAccount") {
        val showAccount = hit(stringResource(R.string.settings_account), state.account)
        val showSecurity = hit(stringResource(R.string.account_security_title), stringResource(R.string.privacy_control_summary))
        val showLogout = hit(stringResource(R.string.action_logout), stringResource(R.string.settings_logout_summary))
        if (showAccount || showSecurity || showLogout) {
            NexioSectionLabel(stringResource(R.string.settings_account_section))
            NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                if (showAccount) {
                    SettingRow(
                        title = stringResource(R.string.settings_account),
                        value = state.account,
                        icon = MiuixIcons.ContactsCircle,
                        iconTint = Color(0xFF3482FF),
                    )
                }
                if (showSecurity) {
                    SettingRow(
                        title = stringResource(R.string.account_security_title),
                        summary = stringResource(R.string.privacy_control_summary),
                        icon = MiuixIcons.Info,
                        iconTint = Color(0xFF5C8DFF),
                        onClick = onOpenAccountSecurity,
                    )
                }
                if (showLogout) {
                    SettingRow(
                        title = stringResource(R.string.action_logout),
                        summary = stringResource(R.string.settings_logout_summary),
                        icon = MiuixIcons.Close,
                        iconTint = Color(0xFFFF5A4E),
                        onClick = onLogout,
                    )
                }
            }
        }
    }
    item("directoryFooter") {
        SettingsFooter()
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.settingsAppearanceItems(
    state: MineUiState,
    onTheme: () -> Unit,
    onThemePreset: (Boolean) -> Unit,
    onMaterial: () -> Unit,
    onLanguage: () -> Unit,
) {
    // 第 124 轮：按 Nexio「应用个性化」复刻 —— 浅/深双预览卡 + 无分隔线分组卡片
    item("appearancePreview") {
        NexioThemePreviewCards(
            dark = com.lanhang.miuix.ui.miuix.ThemeState.isDark,
            onSelect = onThemePreset,
        )
    }
    item("appearance") {
        NexioSectionLabel(stringResource(R.string.settings_appearance))
        NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            SettingRow(
                title = stringResource(R.string.settings_theme_title),
                value = state.themeLabel,
                onClick = onTheme,
            )
            SettingRow(
                title = stringResource(R.string.settings_material_title),
                value = state.materialLabel.ifBlank {
                    stringResource(R.string.settings_material_summary)
                },
                onClick = onMaterial,
            )
            SettingRow(
                title = stringResource(R.string.settings_language),
                value = state.languageLabel,
                onClick = onLanguage,
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.settingsToolsItems(
    onExport: () -> Unit,
    onDebugSchedule: () -> Unit,
) {
    item("tools") {
        NexioSectionLabel(stringResource(R.string.settings_schedule_tools))
        NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            SettingRow(
                title = stringResource(R.string.settings_export_schedule),
                summary = stringResource(R.string.settings_export_schedule_subtitle),
                icon = MiuixIcons.Album,
                iconTint = Color(0xFFFF9500),
                onClick = onExport,
            )
            SettingRow(
                title = stringResource(R.string.menu_debug_schedule),
                summary = stringResource(R.string.settings_debug_summary),
                icon = MiuixIcons.Settings,
                iconTint = Color(0xFF3482FF),
                onClick = onDebugSchedule,
            )
        }
    }
}

/** 本仓库（Miuix 改版后的主仓库） */
private const val OPEN_SOURCE_URL = "https://github.com/Nuclear-Potatoes/lanhang-lite-miuix"

/** 上游原项目：只作致谢，功能与界面已由本项目重写 */
private const val UPSTREAM_URL = "https://github.com/Micheal-Reber/lanhang-lite"

/** 用浏览器打开外链（失败就算了，不弹崩溃） */
private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.settingsAboutItems(
    state: MineUiState,
    onDiagnostics: () -> Unit,
    updateChecking: Boolean,
    updateHint: String?,
    onCheckUpdate: () -> Unit,
) {
    // 第二十四轮：参考 nexio 课程表的「关于」页重排 ——
    // 顶部一块居中的图标 / 名字 / 版本号当封面，下面才是条目；不再是一进来就一列清单。
    item("aboutHero") {
        AboutHero(
            version = state.version,
            updateChecking = updateChecking,
            updateHint = updateHint,
            onCheckUpdate = onCheckUpdate,
        )
    }
    item("aboutApp") {
        NexioSectionLabel(stringResource(R.string.mine_about_section_app))
        NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            SettingRow(
                title = stringResource(R.string.settings_app_version),
                value = state.version,
            )
            SettingRow(
                title = stringResource(R.string.settings_proto),
                value = state.proto,
            )
            SettingRow(
                title = stringResource(R.string.settings_account),
                value = state.account,
            )
            // 2026-11-03 第六十轮（用户第 3 条「参考上游项目，做一下检查更新功能」）：
            // 入口紧挨着「应用版本」—— 想知道自己是什么版本的人，点一下就能知道有没有更新。
            // 正在查的时候把 onClick 置空，避免连点叠出多次请求。
            SettingRow(
                title = stringResource(R.string.settings_check_update),
                summary = when {
                    updateChecking -> stringResource(R.string.settings_check_update_checking)
                    !updateHint.isNullOrBlank() -> updateHint
                    else -> null
                },
                onClick = if (updateChecking) null else onCheckUpdate,
            )
        }
    }
    item("aboutDiagnostics") {
        NexioSectionLabel(stringResource(R.string.mine_support_section))
        NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            SettingRow(
                title = stringResource(R.string.settings_diagnostics),
                summary = stringResource(R.string.settings_diagnostics_subtitle),
                onClick = onDiagnostics,
            )
        }
    }
    item("aboutOpenSource") {
        val context = androidx.compose.ui.platform.LocalContext.current
        NexioSectionLabel(stringResource(R.string.mine_open_source_section))
        NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            SettingRow(
                title = stringResource(R.string.mine_open_source),
                summary = stringResource(R.string.mine_open_source_summary),
                onClick = { openUrl(context, OPEN_SOURCE_URL) },
            )
        }
    }
    item("aboutStack") {
        val context = androidx.compose.ui.platform.LocalContext.current
        NexioSectionLabel(stringResource(R.string.mine_credits_section))
        NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            // 2026-10-27 第二十七轮（用户：「把关于中原项目 lanhanglite 移到致谢一栏中」）：
            // 原项目只作致谢，不再和「开源地址」挤在同一张卡里
            SettingRow(
                title = stringResource(R.string.mine_credits_upstream),
                summary = stringResource(R.string.mine_credits_upstream_summary),
                onClick = { openUrl(context, UPSTREAM_URL) },
            )
            SettingRow(
                title = stringResource(R.string.mine_credits_miuix),
                summary = stringResource(R.string.mine_credits_miuix_summary),
            )
            SettingRow(
                title = stringResource(R.string.mine_credits_coil),
                summary = stringResource(R.string.mine_credits_coil_summary),
            )
            SettingRow(
                title = stringResource(R.string.mine_credits_http),
                summary = stringResource(R.string.mine_credits_http_summary),
            )
        }
    }
    item("footer") {
        SettingsFooter()
    }
}

/** 关于 / 更新页封面：第 124 轮按 Nexio「更新」页复刻（浅蓝网格 + 大版本号 + 检查更新胶囊） */
@Composable
private fun AboutHero(
    version: String,
    updateChecking: Boolean,
    updateHint: String?,
    onCheckUpdate: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // 自适应图标走系统 ApplicationInfo，拿到的就是桌面上那枚（不用另外做一张图）
    val icon = remember(context) {
        runCatching {
            context.packageManager.getApplicationIcon(context.packageName)
                .toBitmap(168, 168)
                .asImageBitmap()
        }.getOrNull()
    }
    NexioUpdateHeroCard(
        appName = stringResource(R.string.app_name),
        version = version,
        dateText = listOfNotNull(
            updateHint?.takeIf { it.isNotBlank() },
            stringResource(R.string.settings_about_tagline),
        ).joinToString(" · "),
        badgeText = if (updateChecking) {
            stringResource(R.string.settings_check_update_checking)
        } else {
            stringResource(R.string.settings_check_update)
        },
        onBadgeClick = if (updateChecking) {{}} else onCheckUpdate,
        onLogClick = if (updateChecking) {{}} else onCheckUpdate,
        appIcon = {
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(ContinuousRoundedRectangle(12.dp)),
                )
            } else {
                Spacer(Modifier.size(44.dp))
            }
        },
    )
}

@Composable
private fun SettingsFooter() {
    Text(
        text = stringResource(R.string.settings_footer),
        style = MiuixTheme.textStyles.footnote2,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp, start = 24.dp, end = 24.dp),
    )
}

