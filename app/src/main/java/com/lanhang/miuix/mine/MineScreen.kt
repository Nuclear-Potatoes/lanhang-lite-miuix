package com.lanhang.miuix.mine

import com.lanhang.miuix.ui.miuix.symbolIcon

import com.lanhang.miuix.ui.miuix.pressableRow
import com.lanhang.miuix.ui.miuix.accentColor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.rememberUpdatedState
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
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
import com.lanhang.miuix.session.AppLanguage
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
import com.lanhang.miuix.ui.miuix.NexioUpdateHeroCardContent
import com.lanhang.miuix.ui.miuix.InlineMenuItem
import com.lanhang.miuix.ui.miuix.NexioInlineMenu
import com.lanhang.miuix.ui.miuix.NexioMaterialLevel
import com.lanhang.miuix.ui.miuix.NexioMotion
import com.lanhang.miuix.ui.miuix.NexioStyle
import com.lanhang.miuix.ui.miuix.SettingRow
import com.lanhang.miuix.ui.miuix.SettingSwitchRow
import com.lanhang.miuix.ui.miuix.MiuiNavStack
import com.lanhang.miuix.ui.miuix.rememberPageListStates
import com.lanhang.miuix.ui.miuix.showMiuixConfirm
import com.lanhang.miuix.ui.shell.BottomBarInset
import com.lanhang.miuix.ui.shell.BottomBarStyle
import com.lanhang.miuix.ui.shell.BottomBarStyleStore
import com.lanhang.miuix.ui.shell.ReportListScroll
import com.lanhang.miuix.ui.shell.ScrollToTop
import com.lanhang.miuix.ui.shell.animateScrollToTopSlow
import com.lanhang.miuix.ui.shell.ShellState
import com.lanhang.miuix.grades.GradesScreen
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Album
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close
import top.yukonga.miuix.kmp.icon.symbol.Community
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Weeks
import top.yukonga.miuix.kmp.icon.symbol.Scan
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Tasks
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

    /** 第 128 轮：关于 → 更新日志（独立二级页面） */
    const val UPDATE_LOG = 20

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
        FRIEND_REQUESTS, NOTIFY_SETTINGS, ACCOUNT_SECURITY, PRIVACY_CONTROL, UPDATE_LOG -> 2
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
        UPDATE_LOG -> R.string.settings_update_log_title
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
    /** 第 186 轮：底栏形态（贴边 / 悬浮）的当前文案 */
    val bottomBarLabel: String = "",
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

/** 第 163 轮：设置页搜索态的返回拦截钩子（由 [MineFragment] 在 goBack() 里先问一句） */
object MineSettingsSearchNav {
    var backOnce: (() -> Boolean)? = null
    /** 搜索态开关：让 Fragment 在搜索时关掉 MiuiNavStack 的预测性返回动画，交给 BackHandler 清关键词 */
    val searching = androidx.compose.runtime.mutableStateOf(false)
}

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
    /** 第 132 轮：预测性返回的真正 pop（根页传 null，避免吞掉退出返回） */
    onBack: (() -> Unit)? = null,
    /** 外观就地二级菜单的选中回调 */
    onThemeMode: (String) -> Unit = {},
    onMaterialLevel: (com.lanhang.miuix.ui.miuix.NexioMaterialLevel) -> Unit = {},
    /** 第 186 轮：外观页切换底栏形态（贴边 / 悬浮） */
    onBottomBarStyle: (com.lanhang.miuix.ui.shell.BottomBarStyle) -> Unit = {},
    onLanguageMode: (String) -> Unit = {},
    onExport: () -> Unit,
    onDebugSchedule: () -> Unit,
    onDiagnostics: () -> Unit,
    onOpenUpdateLog: () -> Unit = {},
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
    val settingsQuery = remember { mutableStateOf("") }
    // 第 163 轮（用户：「在搜索设置项中，如果触发返回应该取消搜索状态，而不是回到上一级」）：
    // 与通讯录 ContactsUiState.backOnce() 同一口径 —— 物理返回、顶栏返回箭头、预测性返回手势
    // 一律先问这里；有关键词就清空搜索留在设置页，没关键词才真正退一级。
    // state 是 data class，每次进页面都是新实例；backOnce 只注册一次，
    // 必须通过 rememberUpdatedState 读最新 state，否则捕获的永远是首次组合的 MinePage.ROOT。
    val latestState by rememberUpdatedState(state)
    DisposableEffect(Unit) {
        MineSettingsSearchNav.backOnce = {
            if (latestState.page == MinePage.SETTINGS && settingsQuery.value.isNotEmpty()) {
                settingsQuery.value = ""
                true
            } else {
                false
            }
        }
        onDispose {
            MineSettingsSearchNav.backOnce = null
            MineSettingsSearchNav.searching.value = false
        }
    }
    DisposableEffect(state.page, settingsQuery.value) {
        MineSettingsSearchNav.searching.value =
            state.page == MinePage.SETTINGS && settingsQuery.value.isNotEmpty()
        onDispose { }
    }
    BackHandler(enabled = MineSettingsSearchNav.searching.value) {
        settingsQuery.value = ""
    }

    // 2026-11-03 第六十轮（用户第 3 条）：检查更新的状态放在这一层，**不放进「关于」页的 item**。
    // LazyColumn 的 item 滚出屏幕就会被回收，正在查的时候滑下去再滑回来，
    // 「正在检查…」和上次的结果都会不见；放在 MineScreen 里则跨页往返都还在。
    val checkUpdateContext = androidx.compose.ui.platform.LocalContext.current
    var updateChecking by remember { mutableStateOf(false) }
    var updateHint by remember { mutableStateOf<String?>(null) }

    // 第 129 轮：大版本号浮现只在「新进入关于页」时播一次；
    // 「关于 ↔ 更新日志」往返时直接显示完整版本号，不重播（与参考录屏一致）。
    var lastMinePage by remember { mutableStateOf(state.page) }
    var animateVersionHero by remember { mutableStateOf(true) }
    if (lastMinePage != state.page) {
        animateVersionHero = state.page == MinePage.ABOUT && lastMinePage != MinePage.UPDATE_LOG
        lastMinePage = state.page
    }

    // 第 147 轮：按 Nexio UpdateSettingsScreen.HeroOpenCard 重做「更新日志翻动」——
    // 关于页 Hero 版本卡原地 180° 翻面（背面是日志摘要 + 查看全部入口）；
    // 完整更新日志页走常规横向推入，不再叠加整页翻转（移除 FlipPageStack）。
    // Nexio HeroRectRef：普通引用，滚动时 onGloballyPositioned 逐帧写也不触发重组
    val heroRectRef = remember { arrayOf<androidx.compose.ui.geometry.Rect?>(null) }
    var heroOpen by remember { mutableStateOf(false) }
    var heroMounted by remember { mutableStateOf(false) }
    val heroClosing = remember { mutableStateOf(false) }
    var heroSettled by remember { mutableStateOf(false) }
    val heroProgress = remember { Animatable(0f) }
    val heroRootView = androidx.compose.ui.platform.LocalView.current
    LaunchedEffect(heroOpen) {
        if (heroOpen) {
            heroMounted = true
            heroClosing.value = false
            heroSettled = false
            // 第 158 轮：外层走线性时钟，翻面/长高两段曲线在 HeroFlipCard 内部各自整形
            heroProgress.animateTo(
                1f,
                tween(NexioMotion.HERO_FLIP_OPEN_MS, easing = LinearEasing),
            )
            heroSettled = true
        } else if (heroMounted) {
            heroSettled = false
            heroClosing.value = true
            heroProgress.animateTo(
                0f,
                tween(NexioMotion.HERO_FLIP_CLOSE_MS, easing = LinearEasing),
            )
            heroMounted = false
            heroClosing.value = false
        }
    }
    // 第 152 轮：进入完整更新日志、以及从它返回关于页时，都保持卡片翻开态（背面），
    // 不再 snapTo(0f) 复位；只有用户在关于页主动点遮罩/按返回键时才翻回正面。
    // 卡片翻开态优先消费系统返回，不直接退出关于页（Nexio NavigationBackHandlerFor）
    BackHandler(enabled = heroOpen && state.page == MinePage.ABOUT) {
        heroOpen = false
    }
    MiuiNavStack(
        key = state.page,
        forward = state.forward,
        pageBackground = colorResource(R.color.page_bg),
        // 仅在关于页且卡片翻开时暂停页面栈预测性返回（交给 BackHandler 合卡）；
        // 在完整更新日志页仍开启预测性返回，保证手势返回正常跟手
        // 第 182 轮：根页也不要接管。MineFragment#goBack 在 `stack.size <= 1` 时直接 return，
        // 无条件传 onBack 会让根页的返回手势：播完一段「页面没变」的假转场、然后什么都不发生，
        // 连「退出应用」都被吞掉。根页传 null，交回系统。
        onBack = when {
            heroOpen && state.page == MinePage.ABOUT -> null
            state.page == MinePage.ROOT -> null
            else -> onBack
        },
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

            // 第 128 轮：更新日志独立二级页面
            MinePage.UPDATE_LOG -> Box(pageModifier) { UpdateLogScreen() }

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

            // 第 149 轮：Hero 翻面浮层挂在「关于」页内部 —— 点「查看全部更新日志」时
            // 卡片保持翻开态随关于页一起被横向推入的新页盖住，绝不叠加关卡翻转动画。
            MinePage.ABOUT -> Box(pageModifier) {
                val aboutListState = pageLists.of(MinePage.ABOUT)
                ReportListScroll(aboutListState, ShellState.TAB_MINE)
                com.lanhang.miuix.ui.shell.ScrollToTopEffect(ShellState.TAB_MINE) {
                    aboutListState.animateScrollToTopSlow()
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // 一次性开关：只在浮层挂载/卸载时重建 RenderEffect，不逐帧重算模糊
                            renderEffect = if (
                                heroMounted && android.os.Build.VERSION.SDK_INT >= 31
                            ) {
                                androidx.compose.ui.graphics.BlurEffect(
                                    null, 12f, 12f, androidx.compose.ui.graphics.TileMode.Clamp,
                                )
                            } else null
                        },
                    state = aboutListState,
                    contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp + BottomBarInset.extra),
                ) {
                    settingsAboutItems(
                        state = state,
                        animateVersion = animateVersionHero,
                        onDiagnostics = onDiagnostics,
                        onFlip = { if (heroRectRef[0] != null) heroOpen = true },
                        updateChecking = updateChecking,
                        updateHint = updateHint,
                        heroAlpha = { if (heroMounted) 0f else 1f },
                        onHeroBounds = { heroRectRef[0] = it },
                        heroInteractive = !heroMounted,
                        onCheckUpdate = {
                            val ctx = checkUpdateContext
                            if (!state.version.any { it.isDigit() }) {
                                updateHint = ctx.getString(R.string.settings_check_update_no_version)
                            } else {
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
                }
                val heroBounds = heroRectRef[0]
                if (heroMounted && heroBounds != null) {
                    HeroFlipOverlay(
                        rect = heroBounds,
                        rootHeightPx = heroRootView.height.toFloat(),
                        progress = heroProgress.asState(),
                        closing = heroClosing,
                        interactive = heroSettled,
                        onClose = { heroOpen = false },
                        front = {
                            NexioUpdateHeroCardContent(
                                appName = stringResource(R.string.app_name),
                                version = state.version,
                                dateText = listOfNotNull(
                                    updateHint?.takeIf { it.isNotBlank() },
                                    stringResource(R.string.settings_about_tagline),
                                ).joinToString(" · "),
                                badgeText = if (updateChecking) {
                                    stringResource(R.string.settings_check_update_checking)
                                } else {
                                    stringResource(R.string.settings_check_update)
                                },
                                onBadgeClick = {},
                                onFlip = {},
                                animateVersion = false,
                                appIcon = {
                                    val context = androidx.compose.ui.platform.LocalContext.current
                                    val icon = remember(context) {
                                        runCatching {
                                            context.packageManager.getApplicationIcon(context.packageName)
                                                .toBitmap(168, 168)
                                                .asImageBitmap()
                                        }.getOrNull()
                                    }
                                    if (icon != null) {
                                        androidx.compose.foundation.Image(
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
                        },
                        back = {
                            HeroChangelogBackContent(
                                version = state.version,
                                dateText = latestChangelogDate(),
                                items = latestChangelogItems(),
                                interactive = heroSettled,
                                // 不关卡片：保留翻开态，只走新页横向推入（避免翻转+推入叠加）
                                onOpenFullChangelog = { onOpenUpdateLog() },
                            )
                        },
                    )
                }
            }

            else -> {
                val mineListState = pageLists.of(page)
                // 第 161 轮：二级菜单按 Nexio 液态玻璃菜单（com.kyant.backdrop）原样移植 ——
                // 页面内容层挂 layerBackdrop 供菜单玻璃实时采样，菜单浮层作为兄弟节点画在最上层
                val glassBackdrop = rememberLayerBackdrop()
                var inlineMenuKey by remember { mutableStateOf<String?>(null) }
                var inlineMenuAnchor by remember { mutableStateOf<Rect?>(null) }
                ReportListScroll(mineListState, ShellState.TAB_MINE)
                // 双击底栏「我的」回到顶部（用 ScrollToTopEffect：从二级页/他人主页返回时
                // 本页组合会重建，普通 LaunchedEffect 会拿旧 tick 再滚一次顶）
                com.lanhang.miuix.ui.shell.ScrollToTopEffect(ShellState.TAB_MINE) {
                    mineListState.animateScrollToTopSlow()
                }
                LazyColumn(
                    modifier = pageModifier.layerBackdrop(glassBackdrop),
                    state = mineListState,
                    contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp + BottomBarInset.extra),
                ) {
                    when (page) {
                        MinePage.SETTINGS -> settingsDirectoryItems(
                            state = state,
                            queryState = settingsQuery,
                            onQueryChange = { settingsQuery.value = it },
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
                            onOpenMenu = { key, rect ->
                                inlineMenuKey = key
                                inlineMenuAnchor = rect
                            },
                            onTheme = onTheme,
                            onThemePreset = onThemePreset,
                            onMaterial = onMaterial,
                            onLanguage = onLanguage,
                            onThemeMode = onThemeMode,
                            onMaterialLevel = onMaterialLevel,
                            onBottomBarStyle = onBottomBarStyle,
                            onLanguageMode = onLanguageMode,
                        )

                        MinePage.TOOLS -> settingsToolsItems(
                            onExport = onExport,
                            onDebugSchedule = onDebugSchedule,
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

                // 第 198 轮（用户纠正：「我要求你仿照nexio课程表做文字动画的呼应，为什么直接把二级菜单改没了」）：
                // 二级菜单**必须仍是浮层液态玻璃菜单**，第 197 轮改成就地展开是错的方向。
                // 第 200 轮（用户：「撤销改动 恢复到二级菜单正常的状态，不要试图修改摘要文字」）：
                // 行内文字一律不动，这里只保留浮层菜单本身。
                val mk = inlineMenuKey
                val ma = inlineMenuAnchor
                var lastMenuKey by remember { mutableStateOf<String?>(null) }
                var lastMenuAnchor by remember { mutableStateOf<Rect?>(null) }
                // 收起动画期间 visible 已为 false，靠这两个「最后值」把面板内容画完
                LaunchedEffect(mk, ma) {
                    if (mk != null && ma != null) {
                        lastMenuKey = mk
                        lastMenuAnchor = ma
                    }
                }
                val menuKey = mk ?: lastMenuKey
                val menuAnchor = ma ?: lastMenuAnchor
                if (menuKey != null && menuAnchor != null) {
                    val zhMenu = java.util.Locale.getDefault().language == "zh"
                    val inlineItems = when (menuKey) {
                        "theme" -> listOf(
                            InlineMenuItem("system", stringResource(R.string.settings_theme_system)),
                            InlineMenuItem("light", stringResource(R.string.settings_theme_light)),
                            InlineMenuItem("dark", stringResource(R.string.settings_theme_dark)),
                        )
                        "material" -> NexioMaterialLevel.entries.map {
                            InlineMenuItem(it.name, if (zhMenu) it.labelZh else it.labelEn)
                        }
                        "bottomBar" -> BottomBarStyle.entries.map {
                            InlineMenuItem(it.name, if (zhMenu) it.labelZh else it.labelEn)
                        }
                        "language" -> AppLanguage.options.map {
                            InlineMenuItem(it, stringResource(AppLanguage.labelRes(it)))
                        }
                        else -> emptyList()
                    }
                    val menuSelected = when (menuKey) {
                        "theme" -> Session.themeMode
                        "material" -> NexioStyle.level.name
                        "bottomBar" -> BottomBarStyleStore.style.name
                        "language" -> Session.language
                        else -> ""
                    }
                    NexioInlineMenu(
                        visible = mk != null && ma != null,
                        items = inlineItems,
                        selectedKey = menuSelected,
                        backdrop = glassBackdrop,
                        anchorRect = menuAnchor,
                        onSelect = { key ->
                            when (menuKey) {
                                "theme" -> onThemeMode(key)
                                "material" -> runCatching {
                                    onMaterialLevel(NexioMaterialLevel.valueOf(key))
                                }
                                "bottomBar" -> runCatching {
                                    onBottomBarStyle(BottomBarStyle.valueOf(key))
                                }
                                "language" -> onLanguageMode(key)
                            }
                        },
                        onDismiss = { inlineMenuKey = null },
                    )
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
                    imageVector = symbolIcon(MiuixIcons.Symbol.ChevronForward),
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
                icon = symbolIcon(MiuixIcons.Symbol.Notes),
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
                icon = symbolIcon(MiuixIcons.Symbol.Scan),
                tint = accentColor(Color(0xFF8A63D2)),
                title = stringResource(R.string.mine_idcard),
                summary = stringResource(R.string.mine_idcard_summary),
                onClick = onOpenIdCard,
            )
            MineRow(
                icon = symbolIcon(MiuixIcons.Symbol.Album),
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
                icon = symbolIcon(MiuixIcons.Symbol.Settings),
                tint = accentColor(Color(0xFF6E7B8B)),
                title = stringResource(R.string.mine_settings),
                summary = null,
                onClick = onOpenSettings,
            )
            MineRow(
                icon = symbolIcon(MiuixIcons.Symbol.Info),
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
            imageVector = symbolIcon(MiuixIcons.Symbol.ChevronForward),
            contentDescription = null,
            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.size(20.dp),
        )
    }
}

// ---------------------------------------------------------------- 设置（二级栈）

private fun androidx.compose.foundation.lazy.LazyListScope.settingsDirectoryItems(
    state: MineUiState,
    queryState: androidx.compose.runtime.State<String>,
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
    // 第 162 轮：搜索原先只在 LazyColumn DSL 外层读 query、状态变更不会重算 → 像装饰；
    // 改为在 item 组合内读 queryState.value，并补上关键词别名与空结果提示，真正可过滤。
    fun hit(vararg texts: String?): Boolean {
        val q = queryState.value.trim()
        return q.isEmpty() || texts.any { !it.isNullOrBlank() && it.contains(q, ignoreCase = true) }
    }

    item("search") {
        val q = queryState.value
        NexioSettingSearchBar(
            query = q,
            onQueryChange = onQueryChange,
            hint = stringResource(R.string.settings_search_hint),
        )
    }
    item("directory") {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val reminderSummary = com.lanhang.miuix.schedule.ClassReminderStore.summary(ctx)
        val notifySummary = ImSupport.notifySummary(ctx)
        val showAppearance = hit(
            stringResource(R.string.settings_appearance), state.themeLabel,
            "主题", "材质", "语言", "深色", "浅色", "外观", "底栏", "悬浮", "theme", "material", "language", "bottom",
        )
        val showTools = hit(
            stringResource(R.string.settings_schedule_tools), stringResource(R.string.settings_tools_summary),
            "导出", "ics", "csv", "调试", "课表", "export",
        )
        val showReminder = hit(
            stringResource(R.string.class_reminder_title), reminderSummary,
            "提醒", "上课", "通知", "reminder",
        )
        val showNotify = ImSupport.ENABLED && hit(
            stringResource(R.string.notify_settings_title), notifySummary,
            "通知", "私信", "消息", "notify",
        )
        if (showAppearance || showTools || showReminder || showNotify) {
            NexioSectionLabel(stringResource(R.string.settings_general_section))
            NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                if (showAppearance) {
                    SettingRow(
                        title = stringResource(R.string.settings_appearance),
                        summary = state.themeLabel,
                        icon = symbolIcon(MiuixIcons.Symbol.Settings),
                        iconTint = Color(0xFF3482FF),
                        onClick = onOpenAppearance,
                    )
                }
                if (showTools) {
                    SettingRow(
                        title = stringResource(R.string.settings_schedule_tools),
                        summary = stringResource(R.string.settings_tools_summary),
                        icon = symbolIcon(MiuixIcons.Symbol.Weeks),
                        iconTint = Color(0xFFFF5A4E),
                        onClick = onOpenTools,
                    )
                }
                if (showReminder) {
                    SettingRow(
                        title = stringResource(R.string.class_reminder_title),
                        summary = reminderSummary,
                        icon = symbolIcon(MiuixIcons.Symbol.Notes),
                        iconTint = Color(0xFF34C759),
                        onClick = onOpenClassReminder,
                    )
                }
                if (showNotify) {
                    SettingRow(
                        title = stringResource(R.string.notify_settings_title),
                        summary = notifySummary,
                        icon = symbolIcon(MiuixIcons.Symbol.Community),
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
        if (hit(stringResource(R.string.moments_filter_title), momentsSummary, "关键词", "过滤", "工作圈", "filter")) {
            NexioSectionLabel(stringResource(R.string.settings_moments_section))
            NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                SettingRow(
                    title = stringResource(R.string.moments_filter_title),
                    summary = momentsSummary,
                    icon = symbolIcon(MiuixIcons.Symbol.GridView),
                    iconTint = Color(0xFFFF9500),
                    onClick = onOpenMomentsFilter,
                )
            }
        }
    }
    item("directoryAccount") {
        val showAccount = hit(stringResource(R.string.settings_account), state.account, "账号", "学号", "account")
        val showSecurity = hit(
            stringResource(R.string.account_security_title), stringResource(R.string.privacy_control_summary),
            "安全", "隐私", "密码", "手机号", "security", "privacy",
        )
        val showLogout = hit(stringResource(R.string.action_logout), stringResource(R.string.settings_logout_summary), "退出", "登出", "logout")
        if (showAccount || showSecurity || showLogout) {
            NexioSectionLabel(stringResource(R.string.settings_account_section))
            NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                if (showAccount) {
                    SettingRow(
                        title = stringResource(R.string.settings_account),
                        value = state.account,
                        icon = symbolIcon(MiuixIcons.Symbol.ContactsCircle),
                        iconTint = Color(0xFF3482FF),
                    )
                }
                if (showSecurity) {
                    SettingRow(
                        title = stringResource(R.string.account_security_title),
                        summary = stringResource(R.string.privacy_control_summary),
                        icon = symbolIcon(MiuixIcons.Symbol.Info),
                        iconTint = Color(0xFF5C8DFF),
                        onClick = onOpenAccountSecurity,
                    )
                }
                if (showLogout) {
                    SettingRow(
                        title = stringResource(R.string.action_logout),
                        summary = stringResource(R.string.settings_logout_summary),
                        icon = symbolIcon(MiuixIcons.Symbol.Close),
                        iconTint = Color(0xFFFF5A4E),
                        onClick = onLogout,
                    )
                }
            }
        }
    }
    item("searchEmpty") {
        val q = queryState.value.trim()
        if (q.isNotEmpty()) {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val reminderSummary = com.lanhang.miuix.schedule.ClassReminderStore.summary(ctx)
            val notifySummary = ImSupport.notifySummary(ctx)
            val any = hit(
                stringResource(R.string.settings_appearance), state.themeLabel,
                "主题", "材质", "语言", "深色", "浅色", "外观", "底栏", "悬浮", "theme", "material", "language", "bottom",
            ) || hit(
                stringResource(R.string.settings_schedule_tools), stringResource(R.string.settings_tools_summary),
                "导出", "ics", "csv", "调试", "课表", "export",
            ) || hit(
                stringResource(R.string.class_reminder_title), reminderSummary,
                "提醒", "上课", "通知", "reminder",
            ) || (ImSupport.ENABLED && hit(
                stringResource(R.string.notify_settings_title), notifySummary,
                "通知", "私信", "消息", "notify",
            )) || hit(
                stringResource(R.string.moments_filter_title),
                "关键词", "过滤", "工作圈", "filter",
            ) || hit(
                stringResource(R.string.settings_account), state.account, "账号", "学号", "account",
            ) || hit(
                stringResource(R.string.account_security_title), stringResource(R.string.privacy_control_summary),
                "安全", "隐私", "密码", "手机号", "security", "privacy",
            ) || hit(
                stringResource(R.string.action_logout), stringResource(R.string.settings_logout_summary),
                "退出", "登出", "logout",
            )
            if (!any) {
                NexioSectionLabel("搜索结果")
                com.lanhang.miuix.ui.miuix.NexioSettingCard(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    SettingRow(title = "未找到与「$q」相关的设置项", summary = "试试搜索：外观、提醒、通知、账号、退出")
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
    /** 二级菜单触发区上报（key + 触发区矩形），浮层由 MineScreen 顶层渲染 */
    onOpenMenu: (String, Rect) -> Unit,
    onTheme: () -> Unit,
    onThemePreset: (Boolean) -> Unit,
    onMaterial: () -> Unit,
    onLanguage: () -> Unit,
    onThemeMode: (String) -> Unit,
    onMaterialLevel: (com.lanhang.miuix.ui.miuix.NexioMaterialLevel) -> Unit,
    /** 第 186 轮：底栏形态（贴边 / 悬浮），与材质一样走就地二级菜单 */
    onBottomBarStyle: (com.lanhang.miuix.ui.shell.BottomBarStyle) -> Unit,
    onLanguageMode: (String) -> Unit,
) {
    // 第 124 轮：按 Nexio「应用个性化」复刻 —— 浅/深双预览卡 + 无分隔线分组卡片
    item("appearancePreview") {
        NexioThemePreviewCards(
            dark = com.lanhang.miuix.ui.miuix.ThemeState.isDark,
            onSelect = onThemePreset,
        )
    }
    // 第 161 轮：二级菜单为 Nexio 液态玻璃菜单原样移植（浮层在页面顶层，这里只上报触发区矩形）。
    // 第 200 轮（用户：「撤销改动 恢复到二级菜单正常的状态，不要试图修改摘要文字」）：
    // 行内文字一律不动，只保留浮层菜单本身。
    item("appearance") {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val bounds = remember { androidx.compose.runtime.mutableStateMapOf<String, Rect>() }
        fun rowMod(key: String) = Modifier.onGloballyPositioned { bounds[key] = it.boundsInRoot() }
        fun openMenu(key: String) {
            val b = bounds[key] ?: return
            val h = with(density) { 34.dp.toPx() }
            val w = with(density) { 104.dp.toPx() }
            val padEnd = with(density) { 16.dp.toPx() }
            onOpenMenu(
                key,
                Rect(
                    left = b.right - padEnd - w,
                    top = b.center.y - h / 2f,
                    right = b.right - padEnd,
                    bottom = b.center.y + h / 2f,
                ),
            )
        }

        NexioSectionLabel(stringResource(R.string.settings_appearance))
        NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            SettingRow(
                title = stringResource(R.string.settings_theme_title),
                value = state.themeLabel,
                onClick = { openMenu("theme") },
                modifier = rowMod("theme"),
            )
            SettingRow(
                title = stringResource(R.string.settings_material_title),
                value = state.materialLabel.ifBlank {
                    stringResource(R.string.settings_material_summary)
                },
                onClick = { openMenu("material") },
                modifier = rowMod("material"),
            )
            // 第 186 轮：底栏形态（贴边 / 悬浮），与材质同一种浮层二级菜单
            SettingRow(
                title = stringResource(R.string.settings_bottom_bar_title),
                value = state.bottomBarLabel.ifBlank {
                    stringResource(R.string.settings_bottom_bar_summary)
                },
                onClick = { openMenu("bottomBar") },
                modifier = rowMod("bottomBar"),
            )
            SettingRow(
                title = stringResource(R.string.settings_language),
                value = state.languageLabel,
                onClick = { openMenu("language") },
                modifier = rowMod("language"),
            )
            // 第 155 轮：只有「开启 / 关闭」两个状态的功能不再展开二级菜单，
            // 按用户要求直接用 MIUI 样式开关（Nexio 外观页同款）。
            SettingSwitchRow(
                title = stringResource(R.string.settings_predictive_back),
                summary = stringResource(R.string.settings_predictive_back_summary),
                checked = com.lanhang.miuix.ui.miuix.PredictiveBack.enabled,
                enabled = com.lanhang.miuix.ui.miuix.PredictiveBack.supported,
                onCheckedChange = {
                    com.lanhang.miuix.ui.miuix.PredictiveBack.setPredictiveBackEnabled(it)
                },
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
                icon = symbolIcon(MiuixIcons.Symbol.Album),
                iconTint = Color(0xFFFF9500),
                onClick = onExport,
            )
            SettingRow(
                title = stringResource(R.string.menu_debug_schedule),
                summary = stringResource(R.string.settings_debug_summary),
                icon = symbolIcon(MiuixIcons.Symbol.Settings),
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
    animateVersion: Boolean,
    onDiagnostics: () -> Unit,
    onFlip: () -> Unit,
    updateChecking: Boolean,
    updateHint: String?,
    onCheckUpdate: () -> Unit,
    heroAlpha: () -> Float = { 1f },
    onHeroBounds: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    heroInteractive: Boolean = true,
) {
    // 第二十四轮：参考 nexio 课程表的「关于」页重排 ——
    // 顶部一块居中的图标 / 名字 / 版本号当封面，下面才是条目；不再是一进来就一列清单。
    item("aboutHero") {
        AboutHero(
            version = state.version,
            animateVersion = animateVersion,
            updateChecking = updateChecking,
            updateHint = updateHint,
            onCheckUpdate = onCheckUpdate,
            onFlip = onFlip,
            alpha = heroAlpha,
            onBoundsChanged = onHeroBounds,
            interactive = heroInteractive,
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
            // 第 127 轮：检查更新入口已放到顶部 Hero 卡的蓝色胶囊，删除这里重复的检查更新行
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
    animateVersion: Boolean,
    updateChecking: Boolean,
    updateHint: String?,
    onCheckUpdate: () -> Unit,
    onFlip: () -> Unit,
    alpha: () -> Float,
    onBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit,
    interactive: Boolean,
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
        // 第 141 轮：点卡片 / 更新日志入口触发 180° 翻面，背面再进独立二级页
        onFlip = onFlip,
        animateVersion = animateVersion,
        alpha = alpha,
        onBoundsChanged = onBoundsChanged,
        interactive = interactive,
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

