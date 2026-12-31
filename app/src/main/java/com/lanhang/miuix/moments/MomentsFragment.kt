package com.lanhang.miuix.moments

import top.yukonga.miuix.kmp.symbol.toImageVector

import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Search

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.OnBackPressedCallback
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.compose.ui.platform.LocalContext
import com.lanhang.miuix.BuildConfig
import com.lanhang.miuix.R
import com.lanhang.miuix.net.ApiException
import com.lanhang.miuix.im.ImSupport
import com.lanhang.miuix.mine.UserProfilePage
import com.lanhang.miuix.moments.UserInfoCache
import com.lanhang.miuix.net.MomentsApi
import com.lanhang.miuix.net.RceApi
import com.lanhang.miuix.net.cleanOrgName
import com.lanhang.miuix.net.StaffBrief
import com.lanhang.miuix.net.StaffInfo
import com.lanhang.miuix.profile.ProfileStackHost
import com.lanhang.miuix.profile.ProfileStackState
import com.lanhang.miuix.profile.ProfileStore
import com.lanhang.miuix.profile.profileTitle
import com.lanhang.miuix.ui.miuix.MiuiNavStack
import com.lanhang.miuix.ui.miuix.rememberStickyListState
import com.lanhang.miuix.schedule.AppContext
import com.lanhang.miuix.session.Session
import com.lanhang.miuix.ui.MainActivity
import com.lanhang.miuix.settings.Diagnostics
import com.lanhang.miuix.ui.miuix.LanhangMiuixTheme
import com.lanhang.miuix.ui.miuix.isNightMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 动态流列表状态的粘性 key（`StickyStates` 里按它存取，跨 Tab 切换 + 二级页进出都存活） */
private const val TAB_LIST_KEY = "tab_moments"

/**
 * 搜索池上限。
 *
 * 第 184 轮（用户同意「先拉 100 条、滑到底再增量」）：从 500 降到 100。
 * 以前一点搜索就顺序打 10 次 /timeline + 多次 /feed/batch，弱网下进搜索页几秒都没有内容、
 * 还白耗流量。现在首屏只攒 100 条（1~2 次要不了几秒），滑到列表底部由
 * `MomentSearchScreen` 的 atBottom 自动继续往前翻，每次再加 [SEARCH_POOL_STEP] 条。
 */
private const val SEARCH_POOL_LIMIT = 100

/**
 * 滑到底继续搜索时每次追加的条数（第 184 轮：500→100，与首屏同一档，翻得更细）
 */
private const val SEARCH_POOL_STEP = 100

/**
 * 搜索池每页请求条数。
 *
 * [MomentsApi.PAGE_SIZE] 是 10（动态流一屏的量，翻 50 页才能到 500，太慢），
 * 这里明确要 50。若服务端不认这个 size、照样按 10 条返回，下面的循环
 * 靠「本页是否带来新内容」判断，不会空转也不会提前误判到底。
 */
private const val SEARCH_PAGE_SIZE = 50

/**
 * 搜索池拉取详情时 `/feed/batch` 的分片大小（第一百二十轮）。
 *
 * 服务端只要批次里混进一条已被删除/隐藏的 feed，就整批返回业务错
 * `rcq failed to rce`（第 117 轮已定位）。时间线里历史动态难免有删除的，
 * 所以这里和 [com.lanhang.miuix.moments.DeletedFeedGuard] 一样拆成 10 条一片，
 * 坏片跳过、不拖垮整页，避免搜索页反复弹「补充动态失败」。
 */
private const val SEARCH_BATCH_CHUNK = 10

/** 连续多少页/分片失败就暂停本次补充（保留已攒到的池子，不无限刷错误请求） */
private const val SEARCH_FAIL_LIMIT = 2

/**
 * 工作圈宿主。视觉层换成 Compose + Miuix（见 [MomentsScreen]），
 * 这里只保留数据、翻页与增删改动作。
 */
class MomentsFragment : Fragment() {

    private var items by mutableStateOf<List<MomentItem>>(emptyList())
    private var loading by mutableStateOf(false)
    /** 上一次加载是否失败（列表为空时才用来画「加载失败 / 重新加载」，有内容时不打扰） */
    private var loadFailed by mutableStateOf(false)
    private var refreshing by mutableStateOf(false)
    private var ended by mutableStateOf(false)
    private var publishing by mutableStateOf(false)
    private var emptyText by mutableStateOf<String?>(null)

    private var fromFeedId: String? = null

    // ---- 搜索池（第九十四轮）----
    //
    // 以前搜索页直接吃动态流内存里的 `items`：只翻过一页时，搜索范围就只有 10 条。
    // 现在进搜索页就单独往前翻一个池子（最多 [SEARCH_POOL_LIMIT] 条），
    // 边翻边可见 —— 用户不必等 500 条全下完才能搜。
    private var searchPool by mutableStateOf<List<MomentItem>>(emptyList())
    private var searchPoolLoading by mutableStateOf(false)
    private var searchPoolEnded by mutableStateOf(false)
    private var searchPoolFailed by mutableStateOf(false)
    /**
     * 池子是被「上限」截断的（[searchPoolLimit] 条），而不是服务端真的没有更早的动态了。
     *
     * 第一百一十六轮：用户要求「在页面底部或搜不到时显示『点我继续搜索』，
     * 点了往前再多搜 200 条」。只有被上限截断时才给这个入口 —— 真到底了还提示
     * 就是骗点击。
     */
    private var searchPoolFull by mutableStateOf(false)
    /** 当前搜索池的上限：初始 [SEARCH_POOL_LIMIT]，每点一次「继续搜索」加 [SEARCH_POOL_STEP] */
    private var searchPoolLimit by mutableIntStateOf(SEARCH_POOL_LIMIT)

    /**
     * 搜索池翻页用的游标（第一百一十六轮第二版）。
     *
     * 以前「继续搜索」是拿池子里最后一条的 feed_id 反推游标，一旦那条动态在两次请求之间
     * 被删除，服务端会直接报 `rcq failed to ...` 导致整次续搜失败。
     * 现在单独记住上一次 getTimeLine 返回的最后一条 id，续搜时直接用它。
     */
    private var searchPoolCursor: String? = null
    private var searchPoolJob: kotlinx.coroutines.Job? = null

    /** 点赞/评论会改 MomentItem 里的普通可变列表，靠它触发重组 */
    private var revision by mutableStateOf(0)

    /** 已选图片（Compose 状态，选图回调直接改它） */
    private val pickedImages = mutableStateListOf<Uri>()

    /** 当前页：列表 / 发表页 / 某个人的主页（都是本 Tab 内的二级页） */
    private var page by mutableStateOf(MomentPage.LIST)

    // ---- 动态流的滚动位置存档（2026-10-30）----
    //
    // 用户：「工作圈内双击 Tab 回顶一次，再次下滑，点头像进主页再返回，依旧回到顶部」。
    //
    // 原来只在 Compose 的 `LaunchedEffect(page)` 里存位置，可那一刻列表页可能已经被
    // `MiuiNavStack` 移出组合，`feedListState.firstVisibleItemIndex` 读到的是 0 ——
    // 存下来的「原位置」就是顶部，返回自然回到顶部。（双击回顶后位置基线变成 0，
    // 才让这个时序问题稳定暴露出来。）
    //
    // 改法：位置存在 Fragment 字段上，并且**在所有跳转前同步存一次**
    // （见 [saveFeedScroll]，那时列表一定还活着），Compose 侧只负责「数据回来后再补回」。
    private var feedRestoreIndex = 0
    private var feedRestoreOffset = 0
    private var feedRestorePending = false

    /** 动态流列表状态（进程级粘性，和 Compose 里那份是同一个对象） */
    private val feedListState: androidx.compose.foundation.lazy.LazyListState
        get() = com.lanhang.miuix.ui.miuix.stickyListStateFor(TAB_LIST_KEY)

    /** 离开动态流之前调一次：同步记下当前滚到第几条 + 偏移 */
    private fun saveFeedScroll() {
        if (page != MomentPage.LIST) return
        feedRestoreIndex = feedListState.firstVisibleItemIndex
        feedRestoreOffset = feedListState.firstVisibleItemScrollOffset
        feedRestorePending = true
    }

    // ---- 他人主页：整块交给 profile/ProfileHost.kt（「我的」里也是同一份）----
    /** 主页栈：A → B → … 任意层，返回正好弹回上一个人 */
    private val profileStack = ProfileStackState()

    /** 主页数据（资料 + 动态分页 + 点赞评论），按 uid 缓存 */
    private lateinit var profileStore: ProfileStore

    /** 发表页正文 */
    private var publishText by mutableStateOf("")

    /** 「消息」里点帖子时要定位的 feed_id（滚动到就清空） */
    private var focusFeedId by mutableStateOf<String?>(null)

    // ---- 单条动态页（第一百一十一轮）----
    //
    // 用户：「消息页点某人赞了我的动态，要能看到原动态」。
    // 原实现只在已加载的列表里滚动查找，找不到就连续翻页，翻满 12 页或已到底就静默放弃 ——
    // 旧动态几乎必然看不到。现在本地没有这条时直接用 /feed/batch 单条拉取，开二级页展示。
    private var singleFeedId by mutableStateOf<String?>(null)
    private var singleFeed by mutableStateOf<MomentItem?>(null)
    private var singleLoading by mutableStateOf(false)
    private var singleFailed by mutableStateOf<String?>(null)

    /**
     * 本次这条动态是不是从「我的 → 消息」点进来的（2026-12-29 第 1 条）。
     * 是的话，工作圈里按返回直接回消息页，而不是退回工作圈列表。
     */
    private var returnToMessages = false

    /** 物理返回键：发表页里先退页面 */
    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            when (page) {
                MomentPage.PUBLISH -> closePublish()
                MomentPage.PROFILE -> closeProfile()
                MomentPage.SEARCH -> closeSearch()
                MomentPage.SINGLE -> if (returnToMessages) backToMessages() else closeSingle()
                else -> if (returnToMessages) backToMessages()
            }
        }
    }

    /** 从消息页跳来的那条动态看完，按返回直接回「我的 → 消息」 */
    private fun backToMessages() {
        returnToMessages = false
        backCallback.isEnabled = false
        (activity as? com.lanhang.miuix.ui.MainActivity)?.returnToMessagesPage()
    }

    /**
     * 选图入口：**每次点「+」都按剩余名额限制**（2026-10-25 用户要求）。
     *
     * `PickMultipleVisualMedia(maxItems)` 只能在注册时固定上限，做不到「已选 8 张时
     * 只允许再选 1 张」，所以这里自己发 Intent：
     *  · Android 13+：`ACTION_PICK_IMAGES` + `EXTRA_PICK_IMAGES_MAX = 剩余名额`
     *  · 更低版本：`ACTION_OPEN_DOCUMENT`（多选），回来后仍按剩余名额截断
     */
    private val imagePicker = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK) return@registerForActivityResult
        val data = result.data ?: return@registerForActivityResult
        val uris = buildList {
            data.clipData?.let { clip ->
                for (i in 0 until clip.itemCount) add(clip.getItemAt(i).uri)
            }
            if (isEmpty()) data.data?.let { add(it) }
        }
        appendPickedImages(uris)
    }

    /** 剩余可选名额 */
    private fun remainingImageSlots(): Int = (MAX_MOMENT_IMAGES - pickedImages.size).coerceAtLeast(0)

    private fun launchImagePicker() {
        val remaining = remainingImageSlots()
        if (remaining <= 0) {
            toast(getString(R.string.moments_images_full, MAX_MOMENT_IMAGES))
            return
        }
        val intent = if (android.os.Build.VERSION.SDK_INT >= 33) {
            android.content.Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).apply {
                type = "image/*"
                putExtra(android.provider.MediaStore.EXTRA_PICK_IMAGES_MAX, remaining)
            }
        } else {
            android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(android.content.Intent.CATEGORY_OPENABLE)
                type = "image/*"
                putExtra(android.content.Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
        runCatching { imagePicker.launch(intent) }
            .onFailure { toast(getString(R.string.moments_action_failed, it.message.orEmpty())) }
    }

    private fun appendPickedImages(uris: List<Uri>) {
        if (uris.isNotEmpty()) {
            // 2026-10-25 用户反馈：已经加过图后再点「+」选图，应该是**追加**到已有图片后面，
            // 而不是把之前选的图全清掉、换成这一批。这里做追加 + 去重 + 仍以 9 张为上限。
            uris.forEach { uri ->
                if (pickedImages.size < 9 && pickedImages.none { it == uri }) {
                    pickedImages.add(uri)
                }
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            LanhangMiuixTheme(darkTheme = com.lanhang.miuix.ui.miuix.ThemeState.isDark) {
                // 发表动态是「新页面」：左右滑动切页（往左进新页，退回时反过来）
                val publishCurve = spring<IntOffset>(dampingRatio = 1f, stiffness = 146f)
                // 动态流的滚动位置提到 AnimatedContent **外面**：进个人主页会把列表页的组合整个销毁，
                // 状态放在里面就跟着没了，返回时会跳回顶部（用户 2026-10-25 两次反馈）
                // 跨 Tab 切换存活（第十三轮）：Tab 切页 detach/attach 会重建 view，
                // 普通 rememberLazyListState() 会丢掉滚动位置，回来时跳回顶部、顶栏也跟着闪。
                // 2026-10-30：state 与「存档」都挪到 Fragment 上（feedListState / saveFeedScroll），
                // 因为存档必须在跳转**之前**同步做，那时列表还活着；Compose 这边只负责补回。
                LaunchedEffect(page, items.size) {
                    // 从「消息」点名要看某条动态时，别让「返回原位置」把列表拽回顶部
                    if (focusFeedId != null) return@LaunchedEffect
                    if (page == MomentPage.LIST && feedRestorePending && items.isNotEmpty()) {
                        feedListState.scrollToItem(feedRestoreIndex, feedRestoreOffset)
                        feedRestorePending = false
                    }
                }
                // 统一转场：和「我的」二级页、通讯录下钻完全同一套几何/时长/曲线
                // （第十轮重写：发表页以前还用 600ms 弹簧 + 视差淡入，观感和别处不一致）
                // 工作圈关键词过滤（第三十一轮）：命中规则的动态**只在本机藏起来**，
                // 自己发的、寻物/招领帖由 MomentsFilterStore.match 内部豁免。
                val feedVisible = remember(items, revision) {
                    if (!MomentsFilterStore.enabled) {
                        items
                    } else {
                        items.filter {
                            MomentsFilterStore.match(it.content.text.orEmpty(), it.feed.user_id) == null
                        }
                    }
                }
                val feedHidden = if (feedVisible.size == items.size) 0 else items.size - feedVisible.size
                MiuiNavStack(
                    key = page,
                    forward = pageForward,
                    pageBackground = MiuixTheme.colorScheme.background,
                    // 第 182 轮：发表页 / 个人主页 / 搜索页 / 单条动态这些二级页接预测性返回。
                    // 手势松手时统一走 backCallback.handleOnBackPressed()（内部按当前页决定
                    // 关哪一层、从消息页进来的还要回消息页），保证「手势回放到哪，就真的退到哪」。
                    onBack = if (page != MomentPage.LIST) {
                        ({ backCallback.handleOnBackPressed() })
                    } else {
                        null
                    },
                ) { currentKey: Any ->
                    val current = currentKey as MomentPage
                    when (current) {
                        MomentPage.PUBLISH -> {
                            PublishMomentScreen(
                            text = publishText,
                            onTextChange = { publishText = it },
                            images = pickedImages,
                            onPickImages = { launchImagePicker() },
                            onRemoveImage = { index ->
                                if (index in pickedImages.indices) pickedImages.removeAt(index)
                            },
                                onPreviewImage = { index ->
                                    ImagePreviewActivity.start(
                                        requireContext(),
                                        pickedImages.map { it.toString() },
                                        index,
                                    )
                                },
                                // 长按拖拽排序：就地换位（九宫格自己做让位动画）
                                onMoveImage = { from, to ->
                                    if (from in pickedImages.indices &&
                                        to in pickedImages.indices && from != to
                                    ) {
                                        pickedImages.add(to, pickedImages.removeAt(from))
                                    }
                                },
                            )
                        }

                        MomentPage.PROFILE -> ProfileStackHost(
                            stack = profileStack,
                            store = profileStore,
                            // 主页退场动画里它还在组合里，只在「当前是主页」时才改顶栏
                            onTitle = { if (page == MomentPage.PROFILE) syncToolbar() },
                            onOpenProfile = { openProfile(it) },
                            onMessage = if (ImSupport.ENABLED) {
                                { uid, _ ->
                                    (activity as? com.lanhang.miuix.ui.MainActivity)
                                        ?.openDirectChat(uid)
                                }
                            } else {
                                null
                            },
                            onImage = { urls, thumbs, index, rect ->
                                ImagePreviewActivity.start(requireContext(), urls, index, rect, thumbs)
                            },
                            emptyText = getString(R.string.profile_empty_other),
                        )

                        MomentPage.SEARCH -> MomentSearchScreen(
                            // 搜索池还在下载时先拿动态流已有的顶上，界面不会空
                            items = searchPool.ifEmpty { items },
                            poolLoading = searchPoolLoading,
                            poolEnded = searchPoolEnded,
                            poolFailed = searchPoolFailed,
                            poolLimit = searchPoolLimit,
                            /** 还有更早的动态可搜：底部提示常驻，滑到底自动往前搜 */
                            canSearchMore = !searchPoolEnded || searchPoolFull,
                            searchingMore = searchPoolLoading,
                            onSearchMore = { continueSearch() },
                            onRetryPool = {
                                searchPoolFailed = false
                                // 已有池子时从上次游标续搜，别从头再撞同一批坏片
                                ensureSearchPool(continueFrom = searchPool.isNotEmpty())
                            },
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onOpenProfile = { openProfile(it) },
                            // 第三十二轮：搜索结果展示的是完整动态。点卡片本体 → 回动态流并定位到这条，
                            // 赞和评论都在动态流里做（搜索页不摆假按钮）。
                            onOpenPost = { item ->
                                val id = item.feed.feed_id
                                searchQuery = ""
                                if (id != null) focusFeedId = id
                                closeSearch()
                            },
                            // 搜索结果里的图片照样能点开全屏预览
                            onImage = { urls, thumbs, index, rect ->
                                ImagePreviewActivity.start(requireContext(), urls, index, rect, thumbs)
                            },
                        )

                        MomentPage.SINGLE -> MomentsScreen(
                            items = listOfNotNull(singleFeed),
                            loading = singleLoading,
                            refreshing = false,
                            pullRefresh = false,
                            ended = true,
                            emptyText = singleFailed,
                            loadFailed = singleFailed != null,
                            onRetry = { singleFeedId?.let { loadSingle(it) } },
                            revision = revision,
                            onRefresh = { singleFeedId?.let { loadSingle(it) } },
                            onLoadMore = {},
                            onLike = { toggleLike(it) },
                            onPostComment = { item, replyTo, text -> postComment(item, replyTo, text) },
                            onDeleteComment = { item, comment -> deleteComment(item, comment) },
                            onDeletePost = { item -> deletePost(item) },
                            onImage = { urls, thumbs, index, rect ->
                                ImagePreviewActivity.start(requireContext(), urls, index, rect, thumbs)
                            },
                            onOpenPublish = { openPublish() },
                            onOpenProfile = { openProfile(it) },
                            showFab = false,
                        )

                        else -> MomentsScreen(
                            filteredCount = feedHidden,
                            listState = feedListState,
                            focusFeedId = focusFeedId,
                            onFocusConsumed = { focusFeedId = null },
                            // 第一百一十六轮：本地缓存里被删除/隐藏的动态按下发时间插回来，
                            // 卡片上读 DeletedFeedGuard.deletedIds 打 [已删除]；未开启时原样返回
                            items = DeletedFeedGuard.merge(feedVisible),
                            loading = loading,
                loadFailed = loadFailed,
                onRetry = { load(reset = true) },
                            refreshing = refreshing,
                            ended = ended,
                            emptyText = emptyText,
                            revision = revision,
                            onRefresh = { load(reset = true) },
                            onLoadMore = { load(reset = false) },
                            onLike = { toggleLike(it) },
                            onPostComment = { item, replyTo, text -> postComment(item, replyTo, text) },
                            onDeleteComment = { item, comment -> deleteComment(item, comment) },
                            onDeletePost = { item -> deletePost(item) },
                            onImage = { urls, thumbs, index, rect ->
                                // rect = 缩略图在窗口里的位置，预览页据此做「从缩略图放大 / 缩回原位」
                                ImagePreviewActivity.start(requireContext(), urls, index, rect, thumbs)
                            },
                            onOpenPublish = { openPublish() },
                            onOpenProfile = { openProfile(it) },
                        )
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        profileStore = ProfileStore(lifecycleScope) { bumpLists() }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)
        // 视图重建（进程恢复/主题切换）后列表必为空，不能因 savedInstanceState 跳过加载
        if (items.isEmpty()) load(reset = true)
    }

    override fun onResume() {
        super.onResume()
        syncToolbar()
    }

    /** 这次换页是「往里推」还是「往回退」，交给 MiuiNavStack 决定动画方向（第十轮） */
    private var pageForward = true

    /** 搜索页的查询串（放在 Fragment 上：切页、返回都不该丢） */
    private var searchQuery by mutableStateOf("")

    /** 发表页 = 二级页（返回箭头 + 右上角「发表」）；列表页 = 主 Tab。 */
    fun syncToolbar() {
        val act = activity as? MainActivity ?: return
        if (isHidden || !isAdded) return
        // 不是当前 Tab 就不要动顶栏（见 MainActivity.activeTab 的注释：抢写会造成标题叠加）
        if (act.activeTab != com.lanhang.miuix.ui.shell.ShellState.TAB_MOMENTS) return
        when (page) {
            MomentPage.PUBLISH -> act.showToolbarSub(
                getString(R.string.moments_publish_title),
                { closePublish() },
                if (publishing) null else getString(R.string.moments_publish),
                { publish(publishText) },
            )

            MomentPage.PROFILE -> act.showToolbarSub(
                // 「X 的个人主页」；姓名还没回来时退回通用的「个人主页」
                run {
                    val uid = profileStack.current.orEmpty()
                    val name = profileStore.peek(uid)?.name ?: UserInfoCache.get(uid)?.name
                    profileTitle(requireContext(), name)
                },
                { closeProfile() },
            )

            MomentPage.SEARCH -> act.showToolbarSub(
                getString(R.string.moments_search_title),
                { closeSearch() },
            )

            MomentPage.SINGLE -> act.showToolbarSub(
                getString(R.string.moments_feed_detail_title),
                { closeSingle() },
            )

            // 列表页：右上角一颗搜索按钮（用户第三十一轮要求「工作圈搜索在顶栏加一个搜索按钮」）
            else -> act.showToolbarMain(
                getString(R.string.tab_moments),
                MiuixIcons.Symbol.Search.toImageVector(),
                { openSearch() },
            )
        }
    }

    /** 外部入口（通讯录 / 消息）打开某个人的主页；自己则忽略 */
    fun openProfileForUser(userId: String) {
        if (!isAdded || view == null) return
        openProfile(userId)
    }

    /** 「消息」里点帖子内容：本地列表里有就滚过去；没有就单独拉这一条（见 [openSingleFeed]） */
    fun openFeed(feedId: String, fromMessages: Boolean = false) {
        if (!isAdded || view == null || feedId.isBlank()) return
        returnToMessages = fromMessages
        val local = items.indexOfFirst { it.feed.feed_id == feedId }
        if (local < 0) {
            openSingleFeed(feedId)
            // 单条页里也要能按返回回消息页
            if (fromMessages) backCallback.isEnabled = true
            return
        }
        if (page != MomentPage.LIST) {
            page = MomentPage.LIST
            backCallback.isEnabled = false
        }
        focusFeedId = feedId
        // 列表里定位到那条：返回键也要拦下来，才能回消息页
        if (fromMessages) backCallback.isEnabled = true
        syncToolbar()
        if (items.isEmpty()) load(reset = true)
    }

    /** 单条拉取并展示（动态不在本地列表里时） */
    private fun openSingleFeed(feedId: String) {
        if (!isAdded || view == null) return
        saveFeedScroll()
        singleFeedId = feedId
        singleFeed = null
        singleFailed = null
        pageForward = true
        page = MomentPage.SINGLE
        backCallback.isEnabled = true
        syncToolbar()
        loadSingle(feedId)
    }

    private fun loadSingle(feedId: String) {
        singleLoading = true
        singleFailed = null
        // 第 183 轮：单条动态详情是「点开二级页」才有的请求，结果回来时列表页可能已经退出。
        // 挂在 Fragment 的 lifecycleScope 上会继续写 singleFeed / 弹 toast，甚至去开二级页；
        // 改成 viewLifecycleOwner 后 View 销毁即取消，行为与其它加载路径一致。
        viewLifecycleOwner.lifecycleScope.launch {
            val item = withContext(Dispatchers.IO) {
                // 直接用单条接口 /feed/{id}；拿不到有效数据再退回 /feed/batch。
                // 真机上遇到过 /feed/batch 返回空壳 feed（字段全是 null）的情况，
                // 不校验有效性就会渲染成一张「用户 · 赞 0 · 评论 0」的空白卡片。
                var feed = runCatching { MomentsApi.getFeed(feedId) }.getOrNull()
                if (!isUsableFeed(feed)) {
                    feed = runCatching { MomentsApi.getFeeds(listOf(feedId)).firstOrNull() }.getOrNull()
                }
                if (!isUsableFeed(feed)) {
                    null
                } else {
                    val uid = feed?.user_id
                    if (!uid.isNullOrBlank()) {
                        runCatching { UserInfoCache.resolve(listOf(uid)) }
                    }
                    MomentItem(feed!!)
                }
            }
            if (!isAdded) return@launch
            singleLoading = false
            if (item != null) {
                singleFeed = item
            } else {
                singleFailed = getString(R.string.moments_feed_unavailable)
            }
        }
    }

    /** 一条 feed 至少要有 id / 作者 / 内容之一，否则视为空壳（已删或不可见的动态） */
    private fun isUsableFeed(feed: MomentFeed?): Boolean {
        if (feed == null) return false
        return !feed.feed_id.isNullOrBlank() || !feed.user_id.isNullOrBlank() || !feed.content.isNullOrBlank()
    }

    private fun closeSingle() {
        if (page != MomentPage.SINGLE) return
        pageForward = false
        page = MomentPage.LIST
        backCallback.isEnabled = false
        singleFeed = null
        singleFeedId = null
        singleFailed = null
        syncToolbar()
    }

    private fun openPublish() {
        // 第四十五轮（用户第 8 条）：上次点了「保存草稿」的内容在这里回填，
        // 图片 Uri 逐条 parse，失效的直接跳过（系统可能已收回图片权限）
        val draft = PublishDraftStore.load()
        publishText = draft?.text.orEmpty()
        pickedImages.clear()
        draft?.images?.forEach { raw ->
            val uri = runCatching { android.net.Uri.parse(raw) }.getOrNull() ?: return@forEach
            if (pickedImages.size < MAX_MOMENT_IMAGES && pickedImages.none { it == uri }) {
                pickedImages.add(uri)
            }
        }
        emptyText = null
        saveFeedScroll()
        pageForward = true
        page = MomentPage.PUBLISH
        backCallback.isEnabled = true
        syncToolbar()
    }

    /** 顶栏搜索按钮：进搜索页（推入动画；搜索页是普通二级页，返回箭头/返回键都能退） */
    private fun openSearch() {
        if (page == MomentPage.SEARCH) return
        saveFeedScroll()
        pageForward = true
        page = MomentPage.SEARCH
        backCallback.isEnabled = true
        syncToolbar()
        // 每次进搜索页都重新从最新开始翻：游标、上限、结束标记一起复位，
        // 免得沿用上一次的游标导致「无法刷新」
        searchPoolCursor = null
        searchPoolLimit = SEARCH_POOL_LIMIT
        searchPoolEnded = false
        searchPoolFull = false
        // 第九十四轮：进页面就开始补搜索池，用户边打字边往下翻
        ensureSearchPool()
    }

    private fun closeSearch() {
        if (page != MomentPage.SEARCH) return
        pageForward = false
        page = MomentPage.LIST
        backCallback.isEnabled = false
        syncToolbar()
    }

    private fun closePublish() {
        if (page != MomentPage.PUBLISH) return
        // 第四十五轮（用户第 8 条）：写了字或选了图就**先问**一句再走，
        // 别让一次误触把整篇内容丢掉
        if (publishText.isNotBlank() || pickedImages.isNotEmpty()) {
            val ctx = context ?: return
            // 注意：不能用 showMiuixConfirm —— 它的 dismiss 按钮绑定的是空动作，
            // 点「不保存」只会关掉弹窗、留在发布页。这里两个按钮都要有自己的行为：
            // 保存 = 落盘后离开；不保存 = 销毁后离开；点弹窗外 = 什么都不做（内容还在，最安全）。
            com.lanhang.miuix.ui.miuix.showMiuixDialog(
                ctx,
                com.lanhang.miuix.ui.miuix.MiuixDialogSpec(
                    title = getString(R.string.moments_draft_title),
                    summary = getString(R.string.moments_draft_message),
                    actions = listOf(
                        getString(R.string.moments_draft_discard) to {
                            PublishDraftStore.clear()
                            leavePublish()
                        },
                        getString(R.string.moments_draft_save) to {
                            PublishDraftStore.save(publishText, pickedImages.map { it.toString() })
                            leavePublish()
                        },
                    ),
                ),
            )
            return
        }
        leavePublish()
    }

    /** 真正离开发布页（已经问过、或者本来就没内容） */
    private fun leavePublish() {
        pageForward = false
        page = MomentPage.LIST
        backCallback.isEnabled = false
        publishText = ""
        pickedImages.clear()
        syncToolbar()
    }

    /**
     * 点头像/姓名 → 这个人的主页（帖子列表按 /timeline/{user_id} 拉）。
     *
     * 已经在主页层时**往主页栈里压一层**（A → B），返回会正好弹回 A
     * —— 和「我的」里那份实现完全同一套（profile/ProfileHost.kt）。
     */
    private fun openProfile(userId: String) {
        if (userId.isBlank() || userId == Session.userId) {
            // 自己：交给「我的」Tab（那边才有我的资料与相册）
            return
        }
        if (page == MomentPage.PROFILE) {
            profileStack.push(userId)
            syncToolbar()
            return
        }
        profileStack.reset(userId)
        // 离开动态流之前先记下滚动位置：此刻列表还活着，等 Compose 的 LaunchedEffect 再存
        // 可能列表已被移出组合、index 读成 0（见 saveFeedScroll 注释）
        saveFeedScroll()
        pageForward = true
        page = MomentPage.PROFILE
        backCallback.isEnabled = true
        syncToolbar()
    }

    /** 返回：主页栈里还有人（A 上面压了 B）就只弹一层，没人了才退回动态流 */
    private fun closeProfile() {
        if (page != MomentPage.PROFILE) return
        if (profileStack.pop()) {
            syncToolbar()
            return
        }
        pageForward = false
        page = MomentPage.LIST
        backCallback.isEnabled = false
        syncToolbar()
    }

    /** 底栏选中「工作圈」时回调：列表为空则自动刷新（兜底全黑） */
    fun onTabSelected() {
        if (view == null) return
        // 用户主动点「工作圈」= 正常浏览，不再保留「返回到消息页」的意图
        returnToMessages = false
        // 已经在列表页时再点「工作圈」= 从发表页 / 他人主页退回（微信同款手势心智）
        if (page != MomentPage.LIST) {
            page = MomentPage.LIST
            backCallback.isEnabled = false
        }
        syncToolbar()
        if (loading || items.isNotEmpty()) return
        load(reset = true)
    }

    private fun load(reset: Boolean) {
        if (loading) return
        if (!reset && ended) return
        loading = true
        if (reset) {
            ended = false
            fromFeedId = null
            refreshing = true
        }
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // 第 179 轮：翻页「到底」的判定改由 IO 段给出 —— 见下方 reachedEnd
                var reachedEnd = false
                val page = withContext(Dispatchers.IO) {
                    // 演示版：直接给本地测试帖子，不请求 /timeline 与 /feed/batch
                    if (BuildConfig.DEMO) {
                        return@withContext com.lanhang.miuix.demo.DemoData.feedPage(
                            null, if (reset) null else fromFeedId,
                        ).also { reachedEnd = it.size < MomentsApi.PAGE_SIZE }
                    }
                    val ids = MomentsApi.getTimeLine(if (reset) null else fromFeedId)
                    // 第 179 轮修「下拉刷新仍偶发 rcq failed to rce 旁边的翻页也乱」：
                    // 判定「到底」要看**时间线给回几个 id**，不能看「取回几条详情」。
                    // 时间线里混进已删除的动态时，坏 id 会被 /feed/batch 跳过（服务端整批报错，
                    // 客户端二分降级后丢掉坏的那几条），详情条数天然少于 PAGE_SIZE；
                    // 若按详情条数判到底，一次刷新就会误判「没有更早的动态了」，后面再也翻不出来。
                    reachedEnd = ids.size < MomentsApi.PAGE_SIZE
                    // 第 180 轮：tolerateAllBad = true —— 时间线里混着已删除动态时，
                    // 详情取不到的就当没有，绝不让一条坏 id 把整页刷新变成「加载失败：rcq failed to rce」
                    val feeds = MomentsApi.getFeeds(ids, tolerateAllBad = true)
                    // 整页详情全被跳过（全是坏 id）：同样当成到底，避免滚动到底反复空转请求
                    if (feeds.isEmpty()) reachedEnd = true
                    val userIds = feeds.flatMap { f ->
                        listOfNotNull(f.user_id) +
                            (f.likes?.mapNotNull { it.user_id } ?: emptyList()) +
                            (f.comments?.mapNotNull { it.user_id } ?: emptyList())
                    }
                    UserInfoCache.resolve(userIds)
                    feeds
                }
                val newItems = page.map { MomentItem(it) }
                items = if (reset) newItems else items + newItems
                // 第一百一十六轮：把这一页的原文收进本地缓存，
                // 刷新第一页时顺带核对「上次有、这次没了」的帖子是不是真被删了
                if (DeletedFeedGuard.ENABLED && DeletedFeedGuard.enabled && page.isNotEmpty()) {
                    withContext(Dispatchers.IO) { DeletedFeedGuard.onLoaded(page) }
                    if (reset) {
                        // 第 132 轮：传当前已加载的全部动态 id（不只是第一页），
                        // 否则后续页的正常动态会被误当成「缓存里有、这次没了」拿去核对
                        val liveIds = items.mapNotNull { it.feed.feed_id }.toSet() +
                            page.mapNotNull { it.feed_id }.toSet()
                        launch {
                            withContext(Dispatchers.IO) { DeletedFeedGuard.verify(liveIds) }
                        }
                    }
                }
                if (reachedEnd) ended = true
                fromFeedId = page.lastOrNull()?.feed_id ?: fromFeedId
                loadFailed = false
                emptyText = if (items.isEmpty()) AppContext.instance.getString(R.string.moments_empty) else null
            } catch (e: kotlinx.coroutines.CancellationException) {
                // 页面已经销毁（切 Tab / 退到后台）：这不是网络失败，别写进界面状态
                throw e
            } catch (e: ApiException) {
                Diagnostics.record(AppContext.instance, AppContext.instance.getString(R.string.moments_tag_load), e)
                handleLoadError(AppContext.instance.getString(R.string.moments_load_failed, e.message.orEmpty()))
            } catch (e: Exception) {
                Diagnostics.record(AppContext.instance, AppContext.instance.getString(R.string.moments_tag_load), e)
                handleLoadError(AppContext.instance.getString(R.string.moments_network_error))
            } catch (t: Throwable) {
                // 第二十四轮：兜底。只接 Exception 的话，任何 Error（类加载失败、OOM 之类）
                // 会让协程直接死掉，下面两行永远不会跑 —— 界面就永久停在「转圈」或一片空白，
                // 连「加载失败 / 重新加载」都出不来。凡是没拉成就必须复位并允许重试。
                Diagnostics.record(AppContext.instance, AppContext.instance.getString(R.string.moments_tag_load), t)
                handleLoadError(AppContext.instance.getString(R.string.moments_network_error))
            } finally {
                loading = false
                refreshing = false
            }
        }
    }

    private fun handleLoadError(message: String) {
        // 有内容时照旧只 toast（别把已经看到的东西盖掉）；一片空白时露出「加载失败 / 重新加载」
        loadFailed = items.isEmpty()
        if (items.isEmpty()) emptyText = message else toast(message)
    }

    /**
     * 把搜索池补到 [SEARCH_POOL_LIMIT] 条（第九十四轮）。
     *
     * 做法：从最早一条起按 [SEARCH_PAGE_SIZE] 一页往下翻，攒进 `LinkedHashMap` 去重，
     * 每拿到一页就刷新 [searchPool] —— 搜得到的东西是**逐步变多**的，不是等到底才出现。
     *
     * 三个停止条件：
     *  1. 攒够 [SEARCH_POOL_LIMIT] 条；
     *  2. 服务端返回空页（真的翻到底了）；
     *  3. 本页没有任何新动态（服务端没再给东西 / 游标没往前走）—— 防死循环空转。
     *
     * 幂等：已经在跑、或者已经到底且有内容，就直接返回（反复进出搜索页不会重复请求）。
     */
    private fun ensureSearchPool(continueFrom: Boolean = false) {
        // 演示版：搜索池直接取当前列表，不往前翻页
        if (BuildConfig.DEMO) {
            searchPool = items
            searchPoolEnded = true
            searchPoolLoading = false
            return
        }
        if (searchPoolJob?.isActive == true) return
        if (!continueFrom && searchPoolEnded && searchPool.isNotEmpty()) return
        searchPoolLoading = true
        searchPoolFailed = false
        searchPoolJob = viewLifecycleOwner.lifecycleScope.launch {
            val acc = LinkedHashMap<String, MomentItem>()
            // 「继续搜索」要从已有池子接着往前翻，不能从头再拉一遍
            if (continueFrom) {
                searchPool.forEach { it.feed.feed_id?.let { id -> acc[id] = it } }
            }
            // 动态流已经拿到过的先入池：一进搜索页就立刻能搜出结果
            items.forEach { it.feed.feed_id?.let { id -> acc[id] = it } }
            if (acc.isNotEmpty()) searchPool = acc.values.toList()
            var cursor: String? = if (continueFrom) searchPoolCursor else null
            var consecutiveFailures = 0
            var lastError: Throwable? = null
            try {
                while (acc.size < searchPoolLimit) {
                    // 时间线 id 与详情分批请求：任何一批单独失败都不再让整页/整池崩掉
                    val ids = withContext(Dispatchers.IO) {
                        runCatching { MomentsApi.getTimeLine(cursor, SEARCH_PAGE_SIZE) }
                    }
                    val idList = ids.getOrNull()
                    if (ids.isFailure) {
                        lastError = ids.exceptionOrNull()
                        consecutiveFailures++
                        Diagnostics.record(
                            AppContext.instance,
                            AppContext.instance.getString(R.string.moments_tag_load),
                            lastError!!,
                        )
                        if (consecutiveFailures >= SEARCH_FAIL_LIMIT) break
                        continue
                    }
                    if (idList.isNullOrEmpty()) {
                        searchPoolEnded = true
                        searchPoolFull = false
                        break
                    }
                    // 游标立即推进：即使详情里有坏片，重试也不会反复撞同一批 id
                    cursor = idList.lastOrNull() ?: cursor
                    searchPoolCursor = cursor
                    var added = 0
                    var chunkFailed = false
                    idList.chunked(SEARCH_BATCH_CHUNK).forEach { chunk ->
                        val fetched = withContext(Dispatchers.IO) {
                            // 第 180 轮：整片都取不到时返回空表而不是抛错，搜索照样能翻页
                            runCatching { MomentsApi.getFeeds(chunk, tolerateAllBad = true) }
                        }
                        val feeds = fetched.getOrNull()
                        if (fetched.isFailure) {
                            // 这一片里有已删除的动态导致服务端整批报错：跳过它，继续下一片
                            chunkFailed = true
                            lastError = fetched.exceptionOrNull()
                            return@forEach
                        }
                        if (feeds.isNullOrEmpty()) return@forEach
                        val userIds = feeds.flatMap { f ->
                            listOfNotNull(f.user_id) +
                                (f.likes?.mapNotNull { it.user_id } ?: emptyList()) +
                                (f.comments?.mapNotNull { it.user_id } ?: emptyList())
                        }
                        runCatching {
                            withContext(Dispatchers.IO) { UserInfoCache.resolve(userIds) }
                        }
                        feeds.forEach { f ->
                            val id = f.feed_id
                            if (id != null && acc.put(id, MomentItem(f)) == null) added++
                        }
                    }
                    searchPool = acc.values.toList()
                    if (chunkFailed) {
                        consecutiveFailures++
                        lastError?.let {
                            Diagnostics.record(
                                AppContext.instance,
                                AppContext.instance.getString(R.string.moments_tag_load),
                                it,
                            )
                        }
                        if (consecutiveFailures >= SEARCH_FAIL_LIMIT) break
                    } else {
                        consecutiveFailures = 0
                    }
                    if (added == 0) {
                        searchPoolEnded = true
                        searchPoolFull = false
                        break
                    }
                }
                if (acc.size >= searchPoolLimit) {
                    searchPoolEnded = true
                    // 这里是「被上限截断」，不是真到底：给「点我继续搜索」留入口
                    searchPoolFull = true
                }
                // 第一百二十轮：只有一条都没补到时才弹重试提示。已经攒到内容就不打扰用户，
                // 坏片只是让搜索范围少几条，而不是整个搜索页报「补充动态失败」。
                if (acc.isEmpty() && lastError != null) {
                    searchPoolFailed = true
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                Diagnostics.record(AppContext.instance, AppContext.instance.getString(R.string.moments_tag_load), t)
                if (acc.isEmpty()) searchPoolFailed = true
            } finally {
                searchPoolLoading = false
            }
        }
    }

    /**
     * 「点我继续搜索」（第一百一十六轮）：上限再加 [SEARCH_POOL_STEP] 条，接着已有池子往前翻。
     * 一动就把 `searchPoolFull` 撤掉，避免用户连点又从头拉一遍。
     */
    private fun continueSearch() {
        if (searchPoolLoading) return
        searchPoolLimit += SEARCH_POOL_STEP
        searchPoolFull = false
        ensureSearchPool(continueFrom = true)
    }


    /**
     * 点赞 / 取消点赞。
     *
     * 2026-10-25 用户反馈「点赞后再点应该取消点赞，而不是又点一次赞」：
     * 之前是「先请求、成功后才改本地状态」，请求期间（或请求失败、或服务端返回的
     * 点赞列表里 user_id 对不上）本地 `likedByMe` 一直还是 false，于是第二次点击
     * 又走了一遍「点赞」。现在改成**先乐观改本地状态再请求**，失败回滚，
     * 这样第二次点击一定是取消。
     */
    private fun toggleLike(item: MomentItem) {
        val feedId = item.feed.feed_id ?: return
        val liked = item.likedByMe
        val meId = Session.userId.ifBlank { "local_me" }
        fun markLiked(on: Boolean) {
            if (on) {
                item.likes.add(
                    LikeEntry(
                        like_id = "local_${System.currentTimeMillis()}",
                        feed_id = feedId,
                        user_id = meId,
                        create_dt = System.currentTimeMillis(),
                    )
                )
            } else {
                item.likes.removeAll { it.user_id == meId || (it.like_id ?: "").startsWith("local_") }
            }
            bumpLists()
        }
        // 乐观更新：手指抬起来 UI 立刻变
        markLiked(!liked)
        viewLifecycleOwner.lifecycleScope.launch {
            // 演示版：只翻转本地状态
            if (BuildConfig.DEMO) return@launch
            try {
                withContext(Dispatchers.IO) {
                    if (liked) MomentsApi.cancelLike(feedId) else MomentsApi.like(feedId)
                }
            } catch (e: Exception) {
                markLiked(liked)   // 请求失败：把乐观更新回滚回去
                toast(AppContext.instance.getString(R.string.moments_action_failed, e.message.orEmpty()))
            }
        }
    }

    private fun publish(text: String) {
        if (publishing) return
        val images = pickedImages.toList()
        if (text.isEmpty() && images.isEmpty()) {
            toast(AppContext.instance.getString(R.string.moments_publish_empty))
            return
        }
        if (text.length > 2000) {
            toast(AppContext.instance.getString(R.string.moments_publish_too_long))
            return
        }
        // 演示版：不联网，直接在本地插入一条动态
        if (BuildConfig.DEMO) {
            val feed = com.lanhang.miuix.demo.DemoData.publishLocal(text)
            items = listOf(MomentItem(feed)) + items
            pickedImages.clear()
            publishText = ""
            PublishDraftStore.clear()
            toast(AppContext.instance.getString(R.string.moments_publish_done))
            closePublish()
            return
        }
        publishing = true
        syncToolbar()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val appContext = AppContext.instance
                withContext(Dispatchers.IO) {
                    val media = images.map { MomentImageUploader.upload(appContext, it) }
                    check(MomentsApi.publishFeed(text, media) != null) {
                        AppContext.instance.getString(R.string.moments_server_no_id)
                    }
                }
                pickedImages.clear()
                publishText = ""
                // 发布成功 = 草稿已经用掉了，必须销毁（否则下次打开发布页又冒出上次的内容）
                PublishDraftStore.clear()
                toast(AppContext.instance.getString(R.string.moments_publish_done))
                closePublish()
                load(reset = true)
            } catch (e: Exception) {
                Diagnostics.record(AppContext.instance, AppContext.instance.getString(R.string.moments_tag_publish), e)
                toast(AppContext.instance.getString(R.string.moments_publish_failed, e.message.orEmpty()))
            } finally {
                publishing = false
                syncToolbar()
            }
        }
    }

    private fun postComment(item: MomentItem, replyToUserId: String?, text: String) {
        val feedId = item.feed.feed_id ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            // 演示版：只在本机追加评论
            if (BuildConfig.DEMO) {
                item.comments.add(MomentsApi.localComment(feedId, text))
                bumpLists()
                toast(AppContext.instance.getString(R.string.moments_sent))
                return@launch
            }
            try {
                val fresh = withContext(Dispatchers.IO) {
                    MomentsApi.postComment(feedId, text, replyToUserId)
                    runCatching { MomentsApi.getFeed(feedId) }.getOrNull()
                }
                if (fresh != null) {
                    item.comments.clear()
                    item.comments.addAll(fresh.comments.orEmpty())
                    item.likes.clear()
                    item.likes.addAll(fresh.likes.orEmpty())
                } else {
                    item.comments.add(MomentsApi.localComment(feedId, text))
                }
                bumpLists()
                toast(AppContext.instance.getString(R.string.moments_sent))
            } catch (e: Exception) {
                toast(AppContext.instance.getString(R.string.moments_send_failed, e.message.orEmpty()))
            }
        }
    }

    private fun deleteComment(item: MomentItem, comment: CommentEntry) {
        val feedId = item.feed.feed_id ?: return
        val commentId = comment.comment_id ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            // 演示版：只从本机列表移除
            if (BuildConfig.DEMO) {
                item.comments.removeIf { it.comment_id == commentId }
                bumpLists()
                toast(AppContext.instance.getString(R.string.moments_deleted))
                return@launch
            }
            try {
                withContext(Dispatchers.IO) { MomentsApi.deleteComment(feedId, commentId) }
                item.comments.removeIf { it.comment_id == commentId }
                bumpLists()
                toast(AppContext.instance.getString(R.string.moments_deleted))
            } catch (e: Exception) {
                toast(AppContext.instance.getString(R.string.moments_delete_failed, e.message.orEmpty()))
            }
        }
    }

    /** 删除自己发布的动态：服务端成功后才从列表里摘掉，失败给出提示 */
    private fun deletePost(item: MomentItem) {
        val feedId = item.feed.feed_id ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            // 演示版：只从本机列表移除
            if (BuildConfig.DEMO) {
                items = items.filterNot { it.feed.feed_id == feedId }
                if (singleFeed?.feed?.feed_id == feedId) closeSingle()
                bumpLists()
                toast(AppContext.instance.getString(R.string.moments_deleted))
                return@launch
            }
            try {
                withContext(Dispatchers.IO) { MomentsApi.deleteFeed(feedId) }
                items = items.filterNot { it.feed.feed_id == feedId }
                if (singleFeed?.feed?.feed_id == feedId) closeSingle()
                bumpLists()
                toast(AppContext.instance.getString(R.string.moments_deleted))
            } catch (e: Exception) {
                toast(AppContext.instance.getString(R.string.moments_delete_failed, e.message.orEmpty()))
            }
        }
    }

    /**
     * 点赞/评论会直接改 MomentItem 里的可变列表，Compose 看不到变化，
     * 统一在这里把「公共流」和「他人主页」「我的相册」三份列表都推一个新实例。
     */
    private fun bumpLists() {
        revision++
        items = items.toList()
    }

    /**
     * 提示。Fragment 已经 detach（切走了 tab / 页面已销毁）时 `context` 是 null，
     * 这时退到 Application context —— 2026-10-26 第六轮崩溃
     * `IllegalStateException: … not attached to a context` 就是这里和 Diagnostic 一路 requireContext() 打的。
     */
    private fun toast(msg: String) {
        val ctx = context ?: AppContext.instance
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }
}

/** 工作圈这一栈的页面（枚举顺序 = 层级深度，用来定推入/返回方向） */
internal enum class MomentPage { LIST, PUBLISH, PROFILE, SEARCH, SINGLE }

/** 一条动态最多 9 张图 */
private const val MAX_MOMENT_IMAGES = 9
