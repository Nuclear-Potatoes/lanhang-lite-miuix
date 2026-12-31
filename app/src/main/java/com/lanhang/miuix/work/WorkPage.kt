package com.lanhang.miuix.work

import com.lanhang.miuix.ui.miuix.pressableRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhang.miuix.R
import com.lanhang.miuix.net.WorkApp
import com.lanhang.miuix.session.Session
import com.lanhang.miuix.ui.OaWebViewActivity
import com.lanhang.miuix.ui.miuix.LanhangIcons
import com.lanhang.miuix.ui.miuix.rememberStickyListState
import com.lanhang.miuix.ui.miuix.markStickyListLanded
import com.lanhang.miuix.ui.motion.pressable
import com.lanhang.miuix.ui.miuix.stickyListLanded
import com.lanhang.miuix.ui.shell.BottomBarInset
import com.lanhang.miuix.ui.shell.ReportListScroll
import com.lanhang.miuix.ui.shell.ScrollToTop
import com.lanhang.miuix.ui.shell.animateScrollToTopSlow
import com.lanhang.miuix.ui.shell.ShellState
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 每行几个应用。
 *
 * 2026-10-26 第四轮：用户反馈「工作界面中图标太大，改小一点，一行 6 个」，
 * 从 4 列 / 66dp 图形收到 **6 列 / 44dp 图形**（一屏能看到更多分类，卡片也更紧凑）。
 */
private const val GRID_COLUMNS = 6

/**
 * 宫格图标的边长（跟着 [GRID_COLUMNS] 一起定的，改一个记得看另一个）。
 *
 * 2026-10-26 第五轮：44dp 收到 **40dp**，名称从 15.6sp/两行 32dp 收到 **11sp/两行 28dp**，
 * 图与字之间留 6dp——原来字太大、图标太小挤在一起，用户说「标题与图标不太协调」。
 */
private val GLYPH_SIZE = 40.dp

/**
 * 宫格名称字号 / 行高 / 总高（三者要一起改，固定行高才能保证同一行的图标与文字对齐）。
 *
 * 2026-10-26 第九轮（用户第 1 条：「工具一页的名称不要省略号，显示不全就换行」）：
 * 原来只给两行 28dp，「数据中心机房托管设备申请」这类 12 字的名字在 6 列里一行只放得下 5 个字，
 * 两行也塞不进 → 末尾被截成「数据中心…」。现在放到**三行**，字号同时收到 10.5sp，
 * 6 列一格约能放 5 个字/行、三行 15 字，服务端目录里最长的名字也能完整显示。
 */
private val TILE_LABEL_SIZE = 10.5.sp
private val TILE_LABEL_LINE = 13.sp

/**
 * 三行名称的**实测**总高。
 *
 * 10.5sp 的汉字行盒实测约 16dp（13sp 的 lineHeight + 首末行的字形上下留白），
 * 一开始按 3×13sp = 40dp 给高度，结果第三行被裁掉、Compose 在第二行末尾补了「…」，
 * 和用户要求的「换行显示完整」正好相反。48dp = 3×16dp 才真的放得下三行。
 */
private val TILE_LABEL_HEIGHT = 48.dp

/**
 * 顶部「常用功能」：用户 2026-10-26 第五轮点名要提到最前面的五个，一列一个。
 *
 * 每个元素是一组**名称关键词**（按顺序取第一个命中的应用）；目录本身仍来自 `POST /apps/all`，
 * 命中不到就不显示——绝不为了凑数写死假功能。命中过的应用会从下面的分类里摘掉，避免重复出现。
 */
/** 服务端目录里整组不展示的分组（第十二轮：系统应用里只有一个无效的「通知服务」） */
private val HIDDEN_SECTIONS = listOf("系统应用")

/** 无论如何都不展示的应用名（无效功能，点开是空的） */
private val HIDDEN_APPS = listOf("通知服务")

/**
 * 「常用功能」的槽位定义（顺序即展示顺序）。
 *
 * 2026-10-27 第十六轮：用户要求把原项目的校园网一键认证搬进常用功能、并命名为「校园网登录」，
 * 同时用原生页替换掉原来那个 H5 的「座位预约」。所以槽位分成两种：
 *  - [CommonSlot.Server]：从服务端 `/apps/all` 目录里按关键词挑（挑不到就不显示，不造假功能）；
 *  - [CommonSlot.Native]：App 自己实现的原生页（[WorkRoute]），永远在。
 */
private sealed interface CommonSlot {
    data class Server(val keys: List<String>) : CommonSlot
    data class Native(val id: String) : CommonSlot
}

private val COMMON_SLOTS = listOf(
    CommonSlot.Server(listOf("查用电")),
    CommonSlot.Server(listOf("缴电费")),
    CommonSlot.Native(NATIVE_CAMPUS_NET_ID),
    // 座位预约：服务端那个应用只用来占位（名字、图标照旧），点开走原生页
    CommonSlot.Server(listOf(SEAT_APP_MARK, "图书馆")),
    CommonSlot.Server(listOf("智慧教务")),
    CommonSlot.Server(listOf("赣青二课")),
)

/**
 * 「工作」二级页：办事大厅应用目录。
 *
 * 2026-10-27 第二十六轮：功能清单**本地化**（[WorkCatalog]），不再联网拉 `POST /apps/all`。
 *
 * 布局照用户要求改成**宫格**（原版蓝航就是一个图标一个名字的宫格），不再是竖排列表：
 * 每个分类一张 Miuix 卡片，卡片内标题 + 宫格（每行 [GRID_COLUMNS] 个），图标沿用 Lite 版自己画的那套
 * （浅粉彩底 + 同色相线性图形），不拉服务端的彩色 logo。
 *
 * 原来的「本科生 / 研究生 / 校领导」标签已整体去掉——服务端目录本身没有适用范围字段，
 * 那三个标签只是按名字关键词猜的，既不准也多余。
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun WorkPage(
    staffNo: String = "",
    userType: Int? = null,
    modifier: Modifier = Modifier,
    /** 打开 App 自己的原生功能页（校园网登录 / 图书馆座位预约），由 [WorkFragment] 的页面栈承载 */
    onOpenNative: (WorkRoute) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var query by rememberSaveable { mutableStateOf("") }
    var sections by remember { mutableStateOf<List<Pair<String?, List<WorkApp>>>>(emptyList()) }
    var portal by remember { mutableStateOf("") }
    // 本地清单没有加载过程，初值就是 false（否则会闪一帧转圈）
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var busyApp by remember { mutableStateOf<String?>(null) }

    // 2026-10-27 第二十六轮（用户：「将工作页面的功能区本地化，不要联网获取工作中的功能列表」）：
    // 清单来自 [WorkCatalog] 的本地表 → 进页面立刻有内容，断网也是同一屏；功能本身（点开后那个 H5）
    // 照旧联网，这里只是不再为「功能列表」发请求。
    // 门户地址只读登录时缓存的配置，不再打 `/configuration/all`（那也是首屏转圈的原因之一）。
    LaunchedEffect(reload) {
        error = ""
        sections = WorkCatalog.sections
        portal = Session.workUrl
        loading = false
    }

    // 课表、成绩是 App 自己的原生 Tab，工作页不再重复列这些应用
    // 第十二轮（用户反馈）：服务端目录里的「系统应用」分组没有可用功能（其中「通知服务」点进去是空的），
    // 整组不展示；同名应用在任何分组里也一并滤掉。
    val usable = sections
        .filterNot { (title, _) -> title != null && HIDDEN_SECTIONS.any { title.contains(it) } }
        .map { (title, apps) ->
            title to apps.filterNot { app ->
                app.isNativeDuplicate() || HIDDEN_APPS.any { app.displayName.trim() == it }
            }
        }

    // 顶部「常用功能」：从目录里按关键词挑出用户点名的五个（挑不到的就不显示，不造假功能）
    val allApps = usable.flatMap { it.second }
    val nativeApps = remember {
        mapOf(
            NATIVE_CAMPUS_NET_ID to WorkApp(
                id = NATIVE_CAMPUS_NET_ID,
                name = context.getString(R.string.work_campus_net_title),
                description = context.getString(R.string.work_campus_net_title),
                // 没有 openUrl = 不会走 OA WebView，点开由 openApp 分派到原生页
                homePageUrl = "",
            ),
        )
    }
    val common = COMMON_SLOTS.mapNotNull { slot ->
        when (slot) {
            is CommonSlot.Native -> nativeApps[slot.id]
            is CommonSlot.Server -> allApps.firstOrNull { app ->
                slot.keys.any { app.displayName.contains(it, true) }
            }
        }
    }
    val commonKeys = common.map { it.key() }.toSet()
    // 撞上常用功能的条目不重复出现在下面的分类里（分类因此变空就整块不画）
    val sectionsBelow = usable
        .map { (title, apps) -> title to apps.filterNot { it.key() in commonKeys } }
        .filter { it.second.isNotEmpty() }

    // 图标色相按「显示顺序」分配（黄金角铺开），不再由应用名 hash 决定：
    // hash 会撞出一片近似色，用户反馈「图标颜色重复率太高」。
    // 同一个应用会在多个分类里出现（南航要闻 / 掌上学工 …），只认**第一次**出现的位置：
    // 若让后面的位置覆盖，前排两个图标就会拿到相邻的色相，又变回一片同色。
    val hueSlots = LinkedHashMap<String, Int>()
    val orderedApps = common + sectionsBelow.flatMap { it.second }
    orderedApps.forEach { app ->
        val key = app.key()
        if (!hueSlots.containsKey(key)) hueSlots[key] = hueSlots.size
    }
    val orderedKeys = orderedApps.map { it.key() }

    // 图标：整页互不重复（用户第九轮第 1 条）。按「常用 + 全部分类」的显示顺序分配，
    // 只依赖应用集合，滚动/搜索都不用重算。
    val glyphIds = remember(orderedKeys) { assignGlyphIds(orderedApps) }

    val keyword = query.trim()
    val visible = sectionsBelow.mapNotNull { (title, apps) ->
        val matched = apps.filter { app ->
            keyword.isEmpty() ||
                app.displayName.contains(keyword, true) ||
                app.description.orEmpty().contains(keyword, true)
        }
        if (matched.isEmpty()) null else title to matched
    }
    val total = sectionsBelow.sumOf { it.second.size }
    val shown = visible.sumOf { it.second.size }
    val openApp: (WorkApp) -> Unit = { app ->
        val openUrl = app.openUrl
        if (app.id == NATIVE_CAMPUS_NET_ID) {
            // 校园网登录：App 自己的原生页（密码存 Keystore，点一次就认证）
            onOpenNative(WorkRoute.CAMPUS_NET)
        } else if (app.displayName.contains(SEAT_APP_MARK)) {
            // 座位预约：接管服务端那个 H5 入口，换成原生选座页
            onOpenNative(WorkRoute.LIBRARY_SEAT)
        } else if (!openUrl.isNullOrBlank()) {
            // 2026-10-27 第十八轮（用户：「学生邮箱、校园网账号设置打开后无响应，原界面卡死，
            // 而且其他应用也打不开」）：
            // 以前这里先跑一遍网关预检（OkHttp 20s connect + 30s read），期间 `busyApp` 把**所有**
            // 应用一起锁死，界面上又没有任何反馈 —— 点下去就是「卡死」。
            // 现在立刻开页，把落地地址的预检搬进 OaWebViewActivity，在它自己的加载态里异步做，
            // 且不再有任何「同时只能开一个」的全局锁。
            OaWebViewActivity.open(
                context = context,
                url = openUrl,
                appToken = null,
                title = app.displayName,
                cookie = null,
                // 赣青二课是校外独立站点，不走学校 OA 网关：给了 preflightUrl 会先跑一遍
                // 20~30s 的网关预检，还会把 12s「白板看门狗」误触发成「页面打不开」
                preflightUrl = if (app.id == GQHW_APP_ID) null else openUrl,
                appId = app.id,
            )
        }
    }

    // 2026-10-26 用户反馈：工作页滑到顶栏收起，切个 Tab 再回来就跳回最顶端、还闪一下。
    // 根因：Tab 切换走 detach/attach，view 重建 → rememberLazyListState() 从 0 开始；
    // 而且下面那段 landed 逻辑也会复位成「首次加载」，再补一枪 scrollToItem(0)。
    // 现在改用进程级粘性状态，并且只在「本来就停在顶部」时才归位。
    val listState = rememberStickyListState("tab_work")
    // 第十一轮：这里原来误传了 TAB_MINE，工作页滚动永远改不动自己那一格进度，
    // 于是「工作」Tab 的顶栏根本不收放（用户：「工作页顶栏缩小动画缺失」）
    ReportListScroll(listState, ShellState.TAB_WORK)

    // 首次落位（每个进程每张表只做一次，见 ui/miuix/PageListStates.kt 的 stickyListLanded）：
    // 数据到位时，若用户**还没亲手拖过**列表、页面却不在顶部，就对齐回顶部（保险）。
    // 真正让页面停在「最近使用」的是上面两个常驻槽位（以前条件插入会把下标顶走）。
    // 为什么不能只用局部 remember 状态：切 Tab 回来时整棵组合重建，局部状态是新的，
    // 会把「已恢复的滚动位置」误当首次加载而抹掉（§18.2 的坑）→ 必须用进程级标记。
    var userDragged by remember { mutableStateOf(false) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { interaction ->
            if (interaction is androidx.compose.foundation.interaction.DragInteraction.Start) {
                userDragged = true
            }
        }
    }
    LaunchedEffect(loading, common.size, portal.isNotBlank()) {
        if (loading || stickyListLanded("tab_work")) return@LaunchedEffect
        markStickyListLanded("tab_work")
        if (!userDragged &&
            (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0)
        ) {
            listState.scrollToItem(0)
        }
    }

    // 双击底栏「工作」回到顶部（原来这里错写成 TAB_MINE，工作 Tab 双击一直没反应）
    com.lanhang.miuix.ui.shell.ScrollToTopEffect(ShellState.TAB_WORK) {
        listState.animateScrollToTopSlow()
    }
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 30.dp + BottomBarInset.extra),
        state = listState,
    ) {
        // 顶部「常用功能」：一列一个（用户 2026-10-26 第五轮要求）。
        // 搜索时让位给结果列表，避免「搜了却看不到搜到的分类」。
        // ★ 槽位常驻（2026-10-26 第十四轮）：以前是「数据到了才插到最前面」，
        // LazyColumn 以当前首个可见项为锚，插入会把下标从 0 顶到 1、2 → 页面看起来
        // 自己往下滚了一屏（停在「最近使用」），ReportListScroll 只看下标（>0 即收起），
        // 顶栏于是立刻收起。槽位常驻、内容为空时高度 0，就没有下标位移。
        item("common") {
            if (common.isNotEmpty() && keyword.isEmpty()) {
                WorkCommonCard(
                    apps = common,
                    hueSlots = hueSlots,
                    glyphIds = glyphIds,
                    busyApp = busyApp,
                    onOpen = openApp,
                )
            }
        }

        // 槽位常驻，理由同上（办事大厅卡片也是异步到位）。
        item("portal") {
            if (portal.isNotBlank()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            // 第十九轮：整行可点要裁成卡片圆角，不然按压是一个直角方块
                            .pressableRow(onClick = {
                                // 同 openApp：预检搬进 WebView 页，点下去立刻有反馈
                                OaWebViewActivity.open(
                                    context = context,
                                    url = portal,
                                    appToken = null,
                                    title = context.getString(R.string.work_portal_title),
                                    cookie = null,
                                    preflightUrl = portal,
                                    appId = null,
                                )
                            })
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = LanhangIcons.Work,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.work_portal_title),
                                style = MiuixTheme.textStyles.body1,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.work_portal_summary),
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        Text(
                            text = "›",
                            style = MiuixTheme.textStyles.title4,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }

        item("search") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            ) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    label = stringResource(R.string.work_search_hint),
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        when {
            loading -> item("loading") { WorkStateBox(stringResource(R.string.work_loading), null) }
            error.isNotEmpty() -> item("error") {
                WorkStateBox(error, stringResource(R.string.work_retry)) { reload++ }
            }
            shown == 0 -> item("empty") {
                WorkStateBox(
                    if (total == 0) stringResource(R.string.work_empty)
                    else stringResource(R.string.work_empty_filter),
                    if (total == 0) stringResource(R.string.work_retry) else null,
                ) { if (total == 0) reload++ }
            }
            else -> {
                visible.forEach { (title, apps) ->
                    item("section-${title ?: "loose"}") {
                        WorkSectionCard(
                            title = title?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.work_section_loose),
                            apps = apps,
                            hueSlots = hueSlots,
                            glyphIds = glyphIds,
                            busyApp = busyApp,
                            onOpen = openApp,
                            // 搜索过滤/分类增删时整块卡片错位滑动，而不是瞬间跳变
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                item("count") {
                    Text(
                        text = stringResource(R.string.work_count, shown, total),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp, start = 24.dp, end = 24.dp),
                    )
                }
            }
        }
    }
}

/**
 * 顶部「常用功能」卡片：一列一个功能（图标 + 名称 + 说明 + ›）。
 *
 * 用户 2026-10-26 第五轮：「工作中顶部加入一个常用功能，将查用电、缴电费、校园网一键认证、
 * 图书馆座位预约、智慧教务这五个功能提到前面，可以一列一个功能」。
 * 行高 56dp、图标 36dp，跟下面的宫格比更「列表化」，一眼能看出是快捷入口。
 */
@Composable
private fun WorkCommonCard(
    apps: List<WorkApp>,
    hueSlots: Map<String, Int>,
    glyphIds: Map<String, Int>,
    busyApp: String?,
    onOpen: (WorkApp) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
    WorkSectionLabel(stringResource(R.string.work_common_title))
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            apps.forEach { app ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 第十九轮：圆角对齐卡片（16dp），按压高亮才跟卡片边缘一致
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onOpen(app) }
                        .alpha(if (busyApp == app.id) 0.45f else 1f)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppGlyph(
                        app = app,
                        size = COMMON_GLYPH_SIZE,
                        hue = hueOf(app, hueSlots),
                        glyphRes = glyphIds[app.key()],
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = app.label(),
                        style = MiuixTheme.textStyles.body1,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "›",
                        style = MiuixTheme.textStyles.title4,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
    }
}

/**
 * 分组标题（2026-10-26 第七轮）。
 *
 * 用户反馈「『最近使用』『教学办公』这些标题和页面不太协调」：原来标题是卡片**里面**的
 * `title4`（20sp 加粗、左内距 6dp），而卡片本身只有 8dp 外边距 —— 又大又贴边，
 * 和卡片里的 40dp 图标 + 11sp 名称完全不是一个层级。
 * 现在按 Miuix「分组标题」的规矩来：放在卡片**外面**，`body2` 次要色，
 * 左边与卡片内容对齐（卡片 12dp 外边距 + 16dp 内边距），上下留 12/6dp。
 */
@Composable
private fun WorkSectionLabel(text: String) {
    Text(
        text = text,
        style = MiuixTheme.textStyles.body2,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(start = 28.dp, end = 24.dp, top = 12.dp, bottom = 6.dp),
    )
}

/** 一个分类：标题 + 卡片 + 宫格（每行 [GRID_COLUMNS] 个，末行补占位保持左对齐） */
@Composable
private fun WorkSectionCard(
    title: String,
    apps: List<WorkApp>,
    hueSlots: Map<String, Int>,
    glyphIds: Map<String, Int>,
    busyApp: String?,
    onOpen: (WorkApp) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
    WorkSectionLabel(title)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            apps.chunked(GRID_COLUMNS).forEach { rowApps ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    rowApps.forEach { app ->
                        AppTile(
                            app = app,
                            busy = busyApp == app.id,
                            hue = hueOf(app, hueSlots),
                            glyphRes = glyphIds[app.key()],
                            modifier = Modifier.weight(1f),
                            onClick = { onOpen(app) },
                        )
                    }
                    repeat(GRID_COLUMNS - rowApps.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
    }
}

/**
 * 宫格单元：图标 + 名称。
 *
 * 名称固定占**两行**高度：应用名是各业务处室自己起的，动辄十来个字
 * （「数据中心机房托管设备申请」这类）。6 列时一行约 68dp、能放 6 个字，
 * 12 个字两行刚好放完；行高固定，同一行仍然对得齐。
 */
@Composable
private fun AppTile(
    app: WorkApp,
    busy: Boolean,
    hue: Float,
    glyphRes: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            // Nexio 式按压：图标格按下去缩到 0.92，松手弹簧回位；不带水波纹
            .pressable(onClick = onClick, scale = 0.92f)
            .padding(vertical = 5.dp, horizontal = 2.dp)
            .alpha(if (busy) 0.45f else 1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppGlyph(app = app, hue = hue, glyphRes = glyphRes)
        Spacer(Modifier.height(6.dp))
        Text(
            text = app.label(),
            style = MiuixTheme.textStyles.footnote2,
            fontSize = TILE_LABEL_SIZE,
            lineHeight = TILE_LABEL_LINE,
            color = MiuixTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            // 名字优先换行显示完整；三行都放不下（服务端目录里没有这种）才轮到省略号
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                // 固定行高才能保证同一行的图标 / 名称上下对齐（三行 × 13sp ≈ 40dp）
                .height(TILE_LABEL_HEIGHT),
        )
    }
}

/**
 * 应用图标统一由本地绘制，不再拉服务端的彩色位图——那批 logo 是各厂商自己拼的截图风，
 * 摆在一起跟 Miuix 那张脸完全不搭。
 *
 * 画法跟课表胶囊同一套语言：色相由应用名固定（黄金角散开，同名同色），
 * 底色是低饱和浅色、图形是同色相加深（暗色主题则反过来）；图形本身是
 * **Lucide 图标库**的线条（见下方 [WORK_GLYPHS]，每个应用一枚、整页不重复），
 * 一个都取不到才退回「首字」。
 */
@Composable
private fun AppGlyph(app: WorkApp, size: Dp = GLYPH_SIZE, hue: Float, glyphRes: Int? = null) {
    val dark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val container = Color.hsv(hue, if (dark) 0.34f else 0.26f, if (dark) 0.30f else 0.97f)
    val tint = Color.hsv(hue, if (dark) 0.45f else 0.66f, if (dark) 0.94f else 0.50f)
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.30f))
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        if (glyphRes != null) {
            Icon(
                painter = painterResource(glyphRes),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(size * 0.52f),
            )
        } else {
            Text(
                text = app.displayName.trim().take(1).ifBlank { "·" },
                style = MiuixTheme.textStyles.title4,
                fontSize = (size.value * 0.42f).sp,
                color = tint,
            )
        }
    }
}

/** 「常用功能」卡里的图标边长（比宫格略小，配合 56dp 行高） */
private val COMMON_GLYPH_SIZE = 36.dp

/**
 * 图标色相：按**显示顺序**用黄金角铺开（相邻图标差 ~137°，全表不重复）。
 *
 * 2026-10-26 第五轮：原来色相由应用名 hash × 137.5 决定，hash 一撞就出现一片近似色，
 * 用户反馈「图标与图标颜色重复率太高」。改成按顺序取，同一行 6 个必然两两不同。
 */
private fun hueOf(app: WorkApp, hueSlots: Map<String, Int>): Float {
    val index = hueSlots[app.key()] ?: 0
    return (18f + index * 137.508f).mod(360f)
}

/** 去重 / 取色相用的稳定键：有 id 用 id，没有就退回名称 */
/**
 * 展示给用户的名称。
 *
 * 第十九轮用户要求「工作里所有功能的名字和点进去之后顶栏的内容一致」：
 * 座位预约已经被我们换成了原生页，顶栏写的是「图书馆座位预约」，
 * 所以这里也按同一个 string 显示，避免出现「名字叫座位预约、进去叫别的」。
 */
@Composable
private fun WorkApp.label(): String =
    if (displayName.contains(SEAT_APP_MARK)) stringResource(R.string.library_seat_title)
    else displayName.ifBlank { "--" }

private fun WorkApp.key(): String = id.orEmpty().ifBlank { displayName }

private fun String.hitsAny(vararg words: String): Boolean =
    words.any { this.contains(it, ignoreCase = true) }

/**
 * 工作页图标（2026-11-28 第九十七轮）。
 *
 * 用户要求「根据工作应用名称，从网上的 SVG 图标库换一遍图标，且整页不得重复」。
 * 原先那套是照学校原图手绘（SchoolIcons）+ Miuix 备用池，同义图标还允许复用；
 * 现在全部换成 **Lucide**（https://lucide.dev ，ISC 许可，24×24 / stroke 2 / 圆头圆角）
 * 的几何，逐个应用点对点映射，不再有复用例外。
 *
 * 图标本体在 `res/drawable/ic_work_*.xml`（每个文件头写明来源 URL），
 * 这里只负责「应用 id → drawable」。用 id 而不是名字：本地 [WorkCatalog] 里
 * 「室外摊点活动申请」有两条同名不同 id 的条目，靠 id 才能给出两枚不同图标。
 *
 * 取不到的（将来清单新增的应用）按名字关键词兜底，再取不到就用首字。
 */
private val WORK_GLYPHS: Map<String, Int> = mapOf(
    // —— 常用功能 ——
    "iFhV-7jCRjUgY8UZzdO0wE" to R.drawable.ic_work_zap,                // 查用电
    "7eHpgOZnRxMlQFnUaPaKjM" to R.drawable.ic_work_circle_dollar_sign, // 缴电费
    NATIVE_CAMPUS_NET_ID to R.drawable.ic_work_wifi,                   // 校园网登录（原生页）
    "hpAuzSFQRasvPhqwaDcrvo" to R.drawable.ic_work_armchair,           // 座位预约
    "T3rwRtF_SrMp27ZALKT78g" to R.drawable.ic_work_school,             // 智慧教务（本科生）
    GQHW_APP_ID to R.drawable.ic_work_trophy,                          // 赣青二课
    // —— 教学办公 ——
    "15em3jfgTGwt_Za7eZufsQ" to R.drawable.ic_work_newspaper,          // 南航要闻
    "xEBpkP_NSPogmsCQ31VTQ0" to R.drawable.ic_work_users,              // 掌上学工
    "0TM-Vhi1RcUij_qOvYj-k0" to R.drawable.ic_work_scan_face,          // 宿舍门禁
    "z3SbZ9E3TCkljD3riqTyjE" to R.drawable.ic_work_camera,             // 门禁照片更新
    "bPmf2EoLQlQv8D4BXiJPZY" to R.drawable.ic_work_monitor,            // 校公共机房上机预约
    "5lgJhazkTyAko4J0D3Kn9M" to R.drawable.ic_work_flask_conical,      // 实验室安全
    "4Flx17CUQuEtGDMQzjHDt8" to R.drawable.ic_work_clipboard_check,    // 教学质量管理平台
    // —— 校园服务 ——
    "r9hjpgK7Tq8pjy9lcecYIQ" to R.drawable.ic_work_door_open,          // 校门进出报备
    "iwC1GteMTfsm6ed9bvi0XY" to R.drawable.ic_work_credit_card,        // 校园一卡通
    "hddkh6kPRIksS_z_Hd12c4" to R.drawable.ic_work_tv,                 // 校园直播
    "s17AMagnSLErAH_CIeVUdo" to R.drawable.ic_work_mail,               // 学生邮箱
    "p3GdGNp0QMQgbe7xnJtiuQ" to R.drawable.ic_work_book_open,          // 文档库
    "jHeiuPCvRMEo7oVMm5Uce0" to R.drawable.ic_work_microscope,         // 大型仪器共享平台
    "TWh2_7wzQ3Ul0kpm3Cao8g" to R.drawable.ic_work_wrench,             // 后勤报修
    "zyQkP1-QTiAqvKGPabay1Q" to R.drawable.ic_work_mailbox,            // 书记校长信箱
    "g209SU78R1MlXrCMyonIRk" to R.drawable.ic_work_dumbbell,           // 体育场馆预约
    "6lPdnVkUQeIssgVQ5HQtRA" to R.drawable.ic_work_bot,                // 航小导
    // —— 网上办事 ——
    "hOVPVnZOQekiRl9lGADNqw" to R.drawable.ic_work_building_2,         // 网上办事大厅
    "wG0di5DIRzonP1UQ767mz4" to R.drawable.ic_work_file_check,         // 新闻稿件报审
    "pKl9toyhS5QoJ-14VPkYrg" to R.drawable.ic_work_flag,               // 室外摊点活动申请（保卫处）
    "dQV2uiBRR1QuACV9cCrfOk" to R.drawable.ic_work_key,                // 教学楼门禁卡申请
    "dK_51v66RH0o1D0qcJ1i7M" to R.drawable.ic_work_tent,               // 室外摊点活动申请（另一入口）
    "LXZiZfqORF4nFM-43sKEp8" to R.drawable.ic_work_plane,              // 出差申请审批
    "zM1c0Z66R9Ylcw2ZzJGe6U" to R.drawable.ic_work_user_x,             // 研究生休学审批
    "tzU1_RA_SgsiSx2ADReOcU" to R.drawable.ic_work_award,              // 创新创业奖学金申报
    "sx-ZgQpXQyIqnvZeWlx55c" to R.drawable.ic_work_scroll_text,        // 法人证书使用申请
    "qLW3JrnBThYrrZvFZpBQCw" to R.drawable.ic_work_siren,              // 安全一键通
    "qGyuslWIR-osigJItPNQpU" to R.drawable.ic_work_user_check,         // 研究生复学审批
    "g04-XVNmR9ku65Aqwouoiw" to R.drawable.ic_work_hand_coins,         // 研究生临时困难补助
    "afYcRIrLQr4lm9DjhMd1ig" to R.drawable.ic_work_id_card,            // 本科生门禁卡申请
    "Ty0DtNKFQ3Qop5FWIwA1M8" to R.drawable.ic_work_lock_open,          // 专项学术资源访问开通
    "Ouq-a_oeRyAgt43b7fUN0A" to R.drawable.ic_work_calendar_check,     // 研究生请销假
    "Hfb6uPy7RuUjhaqoSCqpt8" to R.drawable.ic_work_server,             // 数据中心机房托管设备申请
    "Fl7-xntcSJ0kri7XWFMjRg" to R.drawable.ic_work_cpu,                // 高性能计算账户申请
    "B6rwE43QQ_In-3tnItbvrE" to R.drawable.ic_work_badge_check,        // 研究生开通门禁卡申请
    "7K1_A1vPSt4p9pMtBcM-G4" to R.drawable.ic_work_megaphone,          // 校园宣传品布置申请表
    "3paHHXdmSIwnvlLud8flao" to R.drawable.ic_work_hard_hat,           // 校内施工许可证审批
    // —— 网络服务 ——
    "8K67Pc8VR-YhPP7clrJ66A" to R.drawable.ic_work_file_code,          // 高性能计算平台文档
    "LTghTxJWR-grqgwNoEcOOM" to R.drawable.ic_work_gauge,              // 校园网测速
    "h1W8qN_GQp4gXwME-uEoIA" to R.drawable.ic_work_router,             // 网络故障报修
    "I6NLT2QhS_4m1ytlN8thiI" to R.drawable.ic_work_globe,              // 显示我的IP地址
    // —— 图书馆 ——
    "I5ofivvBTr8tZtowP1HiQo" to R.drawable.ic_work_library,            // 掌上图书馆
    "DY2nZJ84TWokD39ySDA0fg" to R.drawable.ic_work_presentation,       // 研讨室预约
)

/** 整页图标全集（按上面声明的顺序）；某个应用的首选被先来的占用时从这里补位。 */
private val WORK_GLYPH_ORDER: List<Int> = WORK_GLYPHS.values.distinct()

/** 名称兜底：只给「清单里新冒出来的应用」用；已登记的一律以 [WORK_GLYPHS] 为准。 */
private fun WorkApp.fallbackGlyph(): Int? {
    val n = displayName
    return when {
        n.hitsAny("教务") -> R.drawable.ic_work_school
        n.hitsAny("课表", "课程", "选课") -> R.drawable.ic_work_calendar_check
        n.hitsAny("成绩", "绩点") -> R.drawable.ic_work_clipboard_check
        n.hitsAny("邮箱", "邮件") -> R.drawable.ic_work_mail
        n.hitsAny("门禁", "闸机", "通行", "进出", "校门") -> R.drawable.ic_work_key
        n.hitsAny("报修", "维修", "故障") -> R.drawable.ic_work_wrench
        n.hitsAny("新闻", "稿件", "要闻", "公告") -> R.drawable.ic_work_newspaper
        n.hitsAny("直播", "视频", "电视") -> R.drawable.ic_work_tv
        n.hitsAny("图书馆", "借阅", "书香") -> R.drawable.ic_work_book_open
        n.hitsAny("用电", "电量", "水电") -> R.drawable.ic_work_zap
        n.hitsAny("缴费", "电费") -> R.drawable.ic_work_circle_dollar_sign
        n.hitsAny("上网", "校园网", "wifi", "WiFi") -> R.drawable.ic_work_wifi
        n.hitsAny("安全", "应急", "一键通") -> R.drawable.ic_work_siren
        n.hitsAny("申请", "审批", "申报", "报审", "报备", "许可", "证书", "请假") ->
            R.drawable.ic_work_file_check
        else -> null
    }
}

/**
 * 给「常用 + 全部分类」每个应用分配一枚图标，同一页内**不重复**。
 *
 * 优先用 [WORK_GLYPHS] 里登记的那枚；万一两个应用撞上同一枚（只有兜底路径才可能），
 * 后到的从 [WORK_GLYPH_ORDER] 里拿一个还空着的，保证用户看到的图标两两不同。
 */
private fun assignGlyphIds(apps: List<WorkApp>): Map<String, Int> {
    val free = WORK_GLYPH_ORDER.toMutableSet()
    val out = LinkedHashMap<String, Int>()
    apps.forEach { app ->
        val key = app.key()
        if (out.containsKey(key)) return@forEach
        val preferred = app.id?.let { WORK_GLYPHS[it] } ?: app.fallbackGlyph()
        val chosen = preferred?.takeIf { free.remove(it) }
            ?: WORK_GLYPH_ORDER.firstOrNull { free.remove(it) }
        if (chosen != null) out[key] = chosen
    }
    return out
}

/** 课表、成绩这些 App 里已经有原生 Tab 的应用，工作页不必再列一遍 */
private val NATIVE_DUPLICATE_WORDS = listOf("课表", "课程", "成绩")

private fun WorkApp.isNativeDuplicate(): Boolean =
    NATIVE_DUPLICATE_WORDS.any { name.orEmpty().contains(it) }

@Composable
private fun WorkStateBox(text: String, action: String?, onAction: () -> Unit = {}) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = text,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            if (action != null) {
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .clickable { onAction() }
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = action,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
