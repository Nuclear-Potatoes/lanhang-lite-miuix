package com.lanhang.miuix.schedule

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.graphics.Bitmap
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.lanhang.miuix.R
import com.lanhang.miuix.ui.MainActivity
import com.lanhang.miuix.ui.miuix.isNightMode
import com.lanhang.miuix.ui.miuix.showMiuixDialog
import com.lanhang.miuix.ui.miuix.MiuixDialogSpec
import com.lanhang.miuix.ui.miuix.showMiuixPicker
import com.lanhang.miuix.ui.shell.ShellScroll
import com.lanhang.miuix.ui.shell.ShellState
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs

class ScheduleFragment : Fragment() {

    /** Miuix 头部（周次胶囊 + 网格/周视图分段控件），2026-10-24 取代四个 ImageButton */
    private lateinit var headerState: ScheduleHeaderState
    private lateinit var contentWeek: View
    private lateinit var contentGrid: View
    private lateinit var dayStrip: LinearLayout
    private lateinit var daySections: LinearLayout
    private lateinit var tvEmpty: TextView
    private lateinit var progress: ProgressBar
    private lateinit var swipeRefresh: SwipeRefreshLayout
    /** 当前配色令牌：只来自应用主题（浅色/深色） */
    private lateinit var style: ScheduleStyle

    private var currentWeek = 1
    private var maxWeek = 20
    private var startWeek = 1
    private var actualCurrentWeek = 1

    /**
     * 学期第 1 周的周一（第五十六轮）。
     *
     * 日期表头原本每帧现算 `LocalDate.now().with(MONDAY) + (currentWeek - actualCurrentWeek)`，
     * 而 `actualCurrentWeek` 会在下拉刷新时被服务器返回的「本学期第几周」改写 ——
     * 于是刷新一下，`currentWeek` 没变、日期表头却整体跳了一周（用户录屏里
     * 「第 14 周」下面挂着第 15 周的 12/7、课程也跟着日期重排，就是这一条）。
     *
     * 现在只在**第一次**拿到 weekInfo 时按当时的本周一往回推一次并固化，
     * 之后一律 `termMonday + (周次 - 1)`：与刷新时机、跨天、跨周都无关。
     */
    private var termMonday: java.time.LocalDate? = null
    private var scheduleData: ScheduleData? = null
    /** 按周缓存的服务端数据（官方 GetSchedule&week=N 每周一份） */
    private val weekData = HashMap<Int, ScheduleData>()
    private var showingGrid = true  // 默认网格视图

    /**
     * 叠加课程的「翻到第几门」记忆（2026-10-30 用户第 2 条）。
     *
     * key = `天索引|课名@起始节|…`，value = 组内下标。同一格叠加了两门课时双击可来回翻，
     * 刷新 / 切周再切回来仍停在用户翻到的那一门（不清空，只在组消失后自然失效）。
     */
    private val overlapFlip = HashMap<String, Int>()

    // 课程配色：HSL 黄金角算法（同课同色）
    private val courseColorMap = mutableMapOf<String, Int>()
    private lateinit var gridScroll: android.view.View
    private var gridRelayoutPending = false

    // 第六十八轮：静止 320ms 后确认下来的可用高度。渲染一律用它，绝不现读 gridScroll.height，
    // 否则会把 Tab 过渡期的中间值（实测 810px，正常约 1900px）当成真实高度排出扁课表。
    private var stableAvailH = 0


    /** 换周/切视图过渡用的「旧内容快照」View 的标记（清理残留时按它识别） */
    private val GHOST_TAG = "schedule_swap_ghost"

    /** 课表内容层的诊断日志 tag（`adb logcat -s ScheduleUi`） */
    private val TAG = "ScheduleUi"

    /** 双击回顶的滚动动画；再次触发时先取消上一个 */
    private var scrollAnimator: android.animation.ValueAnimator? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_schedule, container, false)
    }

    override fun onDestroyView() {
        // 覆盖层挂在视图树上。视图销毁时必须把引用也清掉，
        // 否则下次 show() 会以为「已经开着」直接 return，点了加号没反应。
        // 传 animated = false：这时视图正在被拆，不该再播退场动画。
        hideManualCourseEditor(animated = false)
        hideCourseDetailOverlay(animated = false)
        // 第 176 轮：视图销毁时把详情背景的复用缓冲一起丢掉（一整屏 ARGB_8888 ≈ 13MB）
        courseDetailBackdropBuffer = null
        scrollAnimator?.cancel()
        scrollAnimator = null
        super.onDestroyView()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        headerState = ScheduleHeaderState()
        contentWeek = view.findViewById(R.id.contentWeek)
        contentGrid = view.findViewById(R.id.contentGrid)
        dayStrip = view.findViewById(R.id.dayStrip)
        daySections = view.findViewById(R.id.daySections)
        tvEmpty = view.findViewById(R.id.tvEmpty)
        // 覆盖层空态已废弃：空态改画在列表流里（renderWeekView 会在没有课程时补一个居中文案）。
        // 这个 TextView 是 contentWeek 里居中的覆盖层，一旦被点亮就会压在日程卡中间
        // （第四十六轮实测：第 6/7 周明明有 4 天课，「本周无课」却浮在周一日程卡上）。
        // 直接从视图树移除，之后任何路径都点不亮它。
        (tvEmpty.parent as? android.view.ViewGroup)?.removeView(tvEmpty)
        progress = view.findViewById(R.id.progress)
        swipeRefresh = view.findViewById(R.id.swipeRefresh)
        // 刷新圆环的位置默认贴着内容顶端，会正好压在「第 N 周」胶囊上；
        // 往下挪到表头之下，出现时不挡住周次
        val dens = resources.displayMetrics.density
        swipeRefresh.setProgressViewOffset(false, (96 * dens).toInt(), (150 * dens).toInt())

        style = ScheduleStyle.fromTheme(requireContext())
        applyChromeStyle()

        val header = view.findViewById<androidx.compose.ui.platform.ComposeView>(R.id.scheduleHeader)
        header.setViewCompositionStrategy(
            androidx.compose.ui.platform.ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
        )
        header.setContent {
            com.lanhang.miuix.ui.miuix.LanhangMiuixTheme(
                darkTheme = com.lanhang.miuix.ui.miuix.ThemeState.isDark
            ) {
                ScheduleHeader(
                    state = headerState,
                    onPrev = { switchWeek(currentWeek - 1) },
                    onNext = { switchWeek(currentWeek + 1) },
                    onPickWeek = { showWeekPicker(header) },
                    onSelectView = { grid -> if (grid != showingGrid) switchView(grid) },
                    onToday = { switchWeek(actualCurrentWeek) },
                    onAddCourse = { showManualCourseEditor() },
                )
            }
        }
        swipeRefresh.setOnRefreshListener { refresh() }
        // 添加课程页打开时让返回键先关页面（覆盖层是普通 View，不在返回栈里，必须自己接管）
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, manualCourseBack)
        val weekScroll = view.findViewById<androidx.core.widget.NestedScrollView>(R.id.weekScroll)
        installWeekSwipe(view.findViewById(R.id.contentWeek))
        gridScroll = view.findViewById(R.id.gridScroll)
        // 第六十三轮第 1 条（用户：「从工作圈页下滑一段位置后，切换回课表页，课表页依旧会被异常截断」）：
        // 课表顶栏会随滚动收起/展开（ShellScroll → rememberBarCollapse），容器高度因此是变的。
        // 切回课表时 onTabSelected 里那次 root.post 贴得太早 —— 拿到的是**上一页滚动状态**下的旧高度，
        // 与 lastLayoutHeight 相等就跳过了重画；随后布局才真正变矮，网格仍按旧行高画，底部就被裁掉。
        // 这里直接盯住 gridScroll 自身的布局变化：高度真的变了就重画一次，与切 Tab 的时序无关。
        // 用 postDelayed 防抖 —— 顶栏收起/展开是 300ms 的连续动画，中途每一帧都会改高度，
        // 逐帧 renderGrid 会卡；等它停下来再判一次就够了。
        gridScroll.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) {
                gridScroll.removeCallbacks(gridRelayoutTask)
                val now = android.os.SystemClock.uptimeMillis()
                // 第六十五轮二次修复：切回课表后的过渡窗口内，顶栏还在收放，高度每帧都在变。
                // 这时绝不能重排 —— 按中间值算出来的行高就是用户看到的「被拉长」，
                // 等动画停下再纠正一次就是「弹一下」。把任务一路推到窗口结束，只排一次。
                // 第六十八轮：320ms 内没有新的布局变化，就认为高度已经静止、可以采信。
                // 顶栏收放是 300ms 的连续动画，160ms 太短，会采到动画中途的中间值。
                // 冷启动首次（还没建立过稳定高度）用 80ms，别让首屏白等。
                val wait = when {
                    tabSettleUntil > now -> (tabSettleUntil - now) + 40L
                    stableAvailH == 0 -> 80L
                    else -> 320L
                }
                gridScroll.postDelayed(gridRelayoutTask, wait)
            }
        }
        installWeekSwipe(view.findViewById(R.id.contentGrid))

        // 2026-10-25 用户要求：课表也要像工作圈那样，往下滚时顶栏跟着收起/展开。
        // 工作圈/成绩/设置是 Compose 列表，用 ReportListScroll 上报；课表是自绘网格 +
        // NestedScrollView，所以这里直接从 View 的滚动位置上报同一套进度。
        weekScroll.setOnScrollChangeListener { _, _, y, _, _ ->
            ShellScroll.report(ShellState.TAB_SCHEDULE, y / BAR_COLLAPSE_SPAN_PX)
        }
        (gridScroll as? androidx.core.widget.NestedScrollView)?.setOnScrollChangeListener { _, _, y, _, _ ->
            ShellScroll.report(ShellState.TAB_SCHEDULE, y / BAR_COLLAPSE_SPAN_PX)
        }

        // 先读缓存再上样式：反过来的话首帧会拿「currentWeek 还是默认 1、数据还没进来」去渲染，
        // 屏幕闪一下空态提示（第十一轮排查时在 logcat 里看到的那次 renderGrid: 无数据）
        loadCacheOrRefresh()
        applyThemeStyle()
        applyBottomBarInset()
    }

    /**
     * 第 187 轮（用户：「把课表页向上抬升，防止悬浮底栏遮挡课表」；随后补充
     * 「周视图等可以通过滚动展示内容的页面可以不做抬升处理，但是非周视图课表必须做抬升处理」）。
     *
     * 悬浮底栏下内容铺到屏幕底（液态玻璃要折射背后的内容），胶囊会压住课表最下面一截。
     * 两种视图分开处理：
     *
     * · **网格视图**（非周视图）：自绘网格行高按可用高度均分、不能靠滚动躲开，
     *   所以直接把容器整体上抬 —— 加等高的底部外边距，可用高度变矮，
     *   网格按新高度排行高，最后一节课自然落在胶囊之上；
     * · **周视图**：本身就是可滚动的列表，不抬升；只给滚动容器补等高的底部 padding
     *   （并放开 `clipToPadding`），最后一天可以再往下滚这一截，完整露出来。
     *
     * 贴边底栏时 [com.lanhang.miuix.ui.shell.BottomBarInset.extra] 为 0，两处都回到原状。
     */
    fun applyBottomBarInset() {
        val v = view ?: return
        val density = resources.displayMetrics.density
        val extraPx = (com.lanhang.miuix.ui.shell.BottomBarInset.extra.value * density).toInt()

        // ① 网格视图：抬升（layout 里原有 2dp 下外边距，保留）
        v.findViewById<View>(R.id.contentGrid)?.let { pager ->
            val lp = pager.layoutParams as? android.view.ViewGroup.MarginLayoutParams
            if (lp != null) {
                val want = (2 * density).toInt() + extraPx
                if (lp.bottomMargin != want) {
                    lp.bottomMargin = want
                    pager.layoutParams = lp
                }
            }
        }

        // ② 周视图：不抬升，只补滚动余量
        v.findViewById<androidx.core.widget.NestedScrollView>(R.id.weekScroll)?.let { scroll ->
            scroll.clipToPadding = false
            if (scroll.paddingBottom != extraPx) {
                scroll.setPadding(
                    scroll.paddingLeft,
                    scroll.paddingTop,
                    scroll.paddingRight,
                    extraPx,
                )
            }
        }
    }

    /**
     * 双击底栏「课表」：网格与周视图都滚回顶部。
     *
     * 课表不是 Compose 列表，所以不走 [com.lanhang.miuix.ui.shell.ScrollToTop] 信号，
     * 由 MainActivity 直接调用（见 `onTabDoubleTap`）。
     */
    fun scrollToTop() {
        scrollSlowly(gridScroll as? androidx.core.widget.NestedScrollView)
        scrollSlowly(view?.findViewById(R.id.weekScroll))
    }

    /**
     * 用 ValueAnimator 自己跑一条缓出曲线。
     *
     * `NestedScrollView.smoothScrollTo` 的时长由内部的 OverScroller 决定，
     * 距离一大就是「唰」一下到底（用户反馈太快），也调不了速度；
     * 自己插值就能按距离给 0.4~0.8 秒，跟 Compose 那几页的节奏对齐。
     */
    private fun scrollSlowly(sv: androidx.core.widget.NestedScrollView?) {
        if (sv == null) return
        val from = sv.scrollY
        if (from <= 0) return
        scrollAnimator?.cancel()
        val animator = android.animation.ValueAnimator.ofInt(from, 0)
        animator.duration = (380L + from / 4L).coerceIn(380L, 820L)
        animator.interpolator = android.view.animation.DecelerateInterpolator(1.7f)
        animator.addUpdateListener { sv.scrollTo(0, it.animatedValue as Int) }
        scrollAnimator = animator
        animator.start()
    }

    override fun onResume() {
        super.onResume()
        // 从「课表背景」设置返回后，背景/配色可能已变化
        applyThemeStyle()
        // 2026-11-15 第八十三轮（用户：「每次打开课表页都刷新一次课表，不要等我手动刷新」）
        autoRefresh()
    }

    /**
     * 刷新课表配色令牌：**只跟随应用主题**（浅色/深色），没有自定义背景这个概念。
     *
     * 历史：旧版本支持「课表背景」（图片/纯色/渐变），会按背景明暗推导正文色；
     * 推导出的正文色与底色接近时整页就是白字白底 —— 表现为「课表一片空白」。
     * 该功能已整体移除（见 README「已移除」一节），配色只有主题一个来源。
     */
    private fun applyThemeStyle() {
        val ctx = context ?: return
        style = ScheduleStyle.fromTheme(ctx)
        applyChromeStyle()
        renderAll()
    }

    /**
     * 亮 / 暗主题切换后由 MainActivity 调一次。
     *
     * 2026-10-30：Compose 部分（页头 / 其它 Tab）读 `ThemeState` 会自己重组，但课表这张网格是
     * **自绘 View**，不会因为配置变化自动重画；不喊这一声，系统切深浅色后课块颜色还是旧的。
     * `ScheduleStyle.fromTheme` 内部也已经改成读 `ThemeState`（不吃被冻结的 configuration）。
     */
    fun onThemeChanged() {
        if (!isAdded) return
        applyThemeStyle()
    }

    /**
     * 「添加课程」全屏页的覆盖层（null = 未打开）。
     *
     * 2026-10-30（用户：「点击即进入，不需要二次确认」）：以前点「+」弹的是一个卡片弹窗，
     * 用户要的是**整页**添加界面（照参考图那种 ✕/标题/✓ 的 sheet 布局）。
     * 这里直接把 [ManualCoursePage] 铺在课表根 FrameLayout 上，等价于进了一个子页面，
     * 又不用为它单开 Fragment / 路由 —— 课表底下的数据和滚动位置都还在。
     *
     * 保存或删除后回调 `renderAll()`：手动课是通过 `getCoursesForDay` 混进同一份数据的，
     * 重画一次网格就生效（列表视图 / 组件走同一个函数，也一起吃上）。
     */
    private var manualCourseOverlay: android.view.View? = null
    /** 覆盖层下面的 18% 压暗层（进出场动画时一起淡入淡出） */
    private var manualCourseScrim: android.view.View? = null
    /** 退出动画进行中：期间不允许再打开（否则两个覆盖层会叠在一起） */
    private var manualCourseClosing = false

    // 第 146 轮：课程详情按 Nexio §3.4 单一时钟驱动，卡片形变 / 背景模糊 / 压暗同拍
    private var courseDetailOverlay: android.view.View? = null
    private var courseDetailScrim: android.view.View? = null
    /** 单一形变进度（0=源课程块，1=详情卡）；只在绘制期读，零重组 */
    private var courseDetailProgress: androidx.compose.runtime.MutableState<Float>? = null
    /** 绘制期读取的收起标志：收起走首末零导数曲线，与展开曲线分离 */
    private var courseDetailClosingState: androidx.compose.runtime.MutableState<Boolean>? = null
    /** 收起起点快照：打断展开时从当前形变续播、零跳变 */
    private var courseDetailCloseBase: androidx.compose.runtime.MutableState<CourseDetailCloseBase>? = null
    /** 展开瞬间量到的合法源矩形，收起时若 anchor 已重建则用它与原位置交接 */
    private var courseDetailOpenSrcRect: androidx.compose.ui.geometry.Rect? = null
    private var courseDetailAnchor: View? = null
    /** 文档 §3.4 liveSourceAnchor：收起前用实时 anchor 矩形回查落点，避免滚动后收错位置 */
    private var courseDetailSrcRect: androidx.compose.runtime.MutableState<androidx.compose.ui.geometry.Rect>? = null
    /**
     * 第 173 轮：背景层改成「清晰快照 + 逐帧 RenderEffect 模糊」，对齐 Nexio
     * `CourseScheduleAppMainContent.kt:268-311`（半径 0 → 16dp 真在长，不是淡入一张糊死的图）。
     * [courseDetailBackdropLayer] 是不透明容器（快照缩小后四周缝隙用自己的底色兜住），
     * [courseDetailBackdropImage] 才是承载快照、逐帧改模糊半径与缩放的那一层。
     */
    private var courseDetailBackdropLayer: android.view.View? = null
    private var courseDetailBackdropImage: android.widget.ImageView? = null
    /**
     * 第 176 轮：详情背景快照的复用缓冲。
     * 每次打开都新分配一整屏 ARGB_8888（1220×2656 ≈ 13MB）会造成内存抖动、也把 GC 压力
     * 压在动画起手那一帧上；这里按尺寸复用同一张位图，尺寸变了才重建。
     * 旧图**不主动 recycle** —— 硬件纹理可能还在引用它，交给 GC 更安全。
     * 视图销毁时（onDestroyView）置空释放。
     */
    private var courseDetailBackdropBuffer: android.graphics.Bitmap? = null
    private var courseDetailAnim: android.animation.ValueAnimator? = null
    private var courseDetailClosing = false

    /**
     * 添加页打开时接管返回键。否则按返回会直接退到桌面 ——
     * 覆盖层是加在同一个 Fragment 上的普通 View，系统返回栈根本不知道它存在。
     */
    /**
     * 上一次绘制网格时 Fragment 根视图的高度（2026-10-31 用户第 5 条）。
     * 详见 onTabSelected 里的说明：底栏隐藏/恢复会让容器高度跳变，网格必须跟着重算。
     */
    private var lastLayoutHeight = 0

    /**
     * 切回课表后的「顶栏还在动」过渡窗口截止时刻（uptimeMillis）。
     *
     * 第六十五轮第 2 条（用户：「在工作圈下滑一段距离后点击课表页依然会出现异常拉伸后又回弹」）：
     * 从上一页切回来的这几百毫秒里，顶栏正从「上一页的收起态」往课表的展开态过渡，
     * gridScroll 测到的高度是**偏大的中间值**。按它算行高就会先把网格拉长，
     * 等动画结束再按真实高度画一遍，就成了「弹一下」。
     */
    private var tabSettleUntil = 0L

    /**
     * 第六十三轮第 1 条：[gridScroll] 的高度变了之后（防抖 160ms）重画一次网格。
     *
     * 为什么需要它：课表顶栏跟着滚动收起/展开，`fragmentContainer` 的高度随之变化。
     * 切 Tab 回到课表时，`onTabSelected()` 里那次 `root.post {}` 常常贴着上一页的旧布局执行，
     * 拿到的旧高度与 [lastLayoutHeight] 相等 → 跳过重画；紧接着布局才真正变矮，
     * 于是整张网格比可视区高，最后一行（第 10 节）被 ScrollView 静默裁掉。
     * 盯住 [gridScroll] 的实际布局变化，就与「谁在什么时候切 Tab」彻底解耦。
     */
    // 显式标注类型：任务体内部会 postDelayed 它自己，不标就会触发 Kotlin 的类型递归推断错误。
    private val gridRelayoutTask: Runnable = Runnable {
        if (!isAdded || view == null || !::gridScroll.isInitialized) return@Runnable
        val h = gridScroll.height
        if (h <= 0 || !showingGrid) return@Runnable
        val now = android.os.SystemClock.uptimeMillis()
        // 第六十五轮二次修复：过渡窗口内高度还在变，这一趟画下去必然是中间值 —— 继续等。
        if (tabSettleUntil > now) {
            gridScroll.removeCallbacks(gridRelayoutTask)
            gridScroll.postDelayed(gridRelayoutTask, (tabSettleUntil - now) + 40L)
            return@Runnable
        }
        // 走到这里说明顶栏已经稳定，h 就是最终可用高度。这时不论变大变小都要对齐：
        //  · 变小不重排 → 网格比可用区高，最后一行被 ScrollView 静默裁掉（第 62 轮的病）；
        //  · 变大不重排 → 底部留一大片空白。
        // 因为只在「稳定之后」比较一次，所以不会出现「先拉长再弹回」的抖动。
        // 第六十八轮：这里是 stableAvailH 唯一的写入点 —— 只有「布局静止 320ms 之后」量到的高度
        // 才算可信。renderGrid() 只读 stableAvailH，过渡中间值因此进不了排布。
        if (lastLayoutHeight <= 0 || h != lastLayoutHeight || stableAvailH != h) {
            lastLayoutHeight = h
            stableAvailH = h
            renderGrid()
        }
    }

    private val manualCourseBack = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            // 用户第 4 条（2026-10-31）：「编辑课程应视为添加课程的二级页面，返回时不应回到课表主页
            // 而应回到添加课程页」。覆盖层内部的层级只有 Compose 知道，先问它一句。
            if (com.lanhang.miuix.schedule.ManualCourseNav.onBack?.invoke() == true) return
            if (hideCourseDetailOverlay()) return
            hideManualCourseEditor()
        }
    }

    private fun showManualCourseEditor() {
        if (manualCourseOverlay != null || manualCourseClosing) return
        // 第 177 轮：详情浮层的「编辑 / +」是用 view.post 再调进这里的，
        // 两帧内 Fragment 可能已 detach，requireActivity() 会抛 IllegalStateException
        if (!isAdded) return
        // 第 131 轮：挂到 Activity 内容根，覆盖层连同全局底栏一起盖住，不再被底栏压在表单上
        val host = requireActivity().findViewById<android.view.ViewGroup>(android.R.id.content)
            ?: (view as? android.view.ViewGroup) ?: return
        val overlay = androidx.compose.ui.platform.ComposeView(requireContext())
        overlay.setViewCompositionStrategy(
            androidx.compose.ui.platform.ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
        )
        // 第 164 轮：在挂压暗层与覆盖层之前抓一张背后课表的真实画面，
        // 作为 CanvasBackdrop 供添加课程页做与二级菜单同款真液态玻璃（vibrancy + 低模糊 + lens 折射）。
        val backdropImage = captureSnapshot(host)?.asImageBitmap()
        overlay.setContent {
            val backdrop = if (backdropImage != null) {
                com.kyant.backdrop.backdrops.rememberCanvasBackdrop {
                    drawImage(
                        image = backdropImage,
                        dstSize = androidx.compose.ui.unit.IntSize(
                            size.width.toInt().coerceAtLeast(1),
                            size.height.toInt().coerceAtLeast(1),
                        ),
                    )
                }
            } else null
            com.lanhang.miuix.ui.miuix.LanhangMiuixTheme(
                darkTheme = com.lanhang.miuix.ui.miuix.ThemeState.isDark
            ) {
                ManualCoursePage(
                    onClose = { hideManualCourseEditor() },
                    onChanged = {
                        // 手动课名会并入配色表（整学期均分色相），分配结果一变，
                        // 缓存的「课名 -> 颜色」就必须清掉重算，否则新加的课还是旧色。
                        courseColorMap.clear()
                        renderAll()
                    },
                    backdrop = backdrop,
                )
            }
        }
        // 压暗层：与 NavMotion.PARENT_DIM 同一个 18%，夹在课表与覆盖层之间
        val scrim = android.view.View(requireContext()).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            alpha = 0f
        }
        host.addView(
            scrim,
            android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        host.addView(
            overlay,
            android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        manualCourseOverlay = overlay
        manualCourseScrim = scrim
        com.lanhang.miuix.schedule.ManualCourseNav.closing.value = false
        manualCourseBack.isEnabled = true
        // 进场：与二级页（ui/miuix/NavPush.kt 的 NavMotion）完全同一套几何/时长/曲线 ——
        // 覆盖层从右侧整幅滑入，下面的课表向左让出 24% 屏宽并压暗 18%。
        // 用户 2026-10-30：「课程添加页面进入与退出页面缺失动画，参考进入二级菜单的动画」。
        // 第 163/164 轮：背景只 0.20 压暗，不再对课表做 RenderEffect 模糊；
        // 弹层本体的液态玻璃改由 CanvasBackdrop + kyant backdrop（低模糊 + lens 折射）实现。
        animateManualCourseOverlay(host, overlay, scrim, enter = true)
    }

    private fun hideManualCourseEditor(animated: Boolean = true) {
        val overlay = manualCourseOverlay ?: return
        manualCourseBack.isEnabled = false
        val host = overlay.parent as? android.view.ViewGroup
        if (host == null || !animated) {
            (overlay.parent as? android.view.ViewGroup)?.removeView(overlay)
            manualCourseScrim?.let { s -> (s.parent as? android.view.ViewGroup)?.removeView(s) }
            manualCourseScrim = null
            manualCourseOverlay = null
            if (::swipeRefresh.isInitialized) swipeRefresh.translationX = 0f
            jumpToSavedEventDate()
            return
        }
        // 退出：整段动画跑完再摘引用，期间不允许重复打开（manualCourseClosing 挡住 show）
        manualCourseClosing = true
        // 第 162 轮：通知页内卡片开始渐隐（Nexio CardReveal EXIT 200ms），与下滑同步
        com.lanhang.miuix.schedule.ManualCourseNav.closing.value = true
        val scrim = manualCourseScrim
        animateManualCourseOverlay(host, overlay, scrim, enter = false) {
            (overlay.parent as? android.view.ViewGroup)?.removeView(overlay)
            scrim?.let { s -> (s.parent as? android.view.ViewGroup)?.removeView(s) }
            if (manualCourseOverlay === overlay) manualCourseOverlay = null
            if (manualCourseScrim === scrim) manualCourseScrim = null
            manualCourseClosing = false
            jumpToSavedEventDate()
        }
    }

    /** 第 165 轮：保存日程后自动跳到该日程所在教学周，让用户立刻能看到刚保存的内容 */
    private fun jumpToSavedEventDate() {
        val target = com.lanhang.miuix.schedule.ScheduleEventNav.jumpToDate ?: return
        com.lanhang.miuix.schedule.ScheduleEventNav.jumpToDate = null
        val monday = termMonday ?: return
        val week = java.time.temporal.ChronoUnit.WEEKS
            .between(monday, target.with(java.time.DayOfWeek.MONDAY)).toInt() + 1
        if (week in startWeek..maxWeek) switchWeek(week)
    }

    /**
     * 第 130 轮：添加/编辑课程覆盖层改为「从底部升起的圆角卡片」。
     * 第 162 轮：按 Nexio `BlurBottomSheet` 源码对齐动画参数 ——
     * 进场 480ms `CubicBezierEasing(0.34, 1.12, 0.3, 1)`（带轻微过冲，不再用开局就冲完的 QuartOut），
     * 退场 320ms `CubicBezierEasing(0.34, 1, 0.3, 1)`；背景压暗取 Nexio `dimBackground` 的 0.2，
     * 与位移共用同一条进度（页内卡片另由 CardReveal 渐显/渐隐，见 ManualCourseScreen）。
     */
    private fun animateManualCourseOverlay(
        host: android.view.ViewGroup,
        overlay: android.view.View,
        scrim: android.view.View?,
        enter: Boolean,
        onEnd: (() -> Unit)? = null,
    ) {
        val h = host.height.coerceAtLeast(1).toFloat()
        val enterEase = android.view.animation.PathInterpolator(0.34f, 1.12f, 0.3f, 1f)
        val exitEase = android.view.animation.PathInterpolator(0.34f, 1f, 0.3f, 1f)
        val anim = android.animation.ValueAnimator.ofFloat(0f, 1f)
        anim.duration = if (enter) 480L else 320L
        anim.interpolator = if (enter) enterEase else exitEase
        anim.addUpdateListener { a ->
            val raw = a.animatedValue as Float
            val e = if (enter) raw else 1f - raw
            overlay.translationY = (1f - e) * h
            scrim?.alpha = 0.20f * e
        }
        anim.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                if (enter) {
                    overlay.translationY = 0f
                    scrim?.alpha = 0.20f
                } else {
                    if (::swipeRefresh.isInitialized) swipeRefresh.translationX = 0f
                }
                onEnd?.invoke()
            }
        })
        anim.start()
    }

    /** 面板与头部配色随令牌刷新（头部是 Compose，靠 headerState 上的颜色覆盖） */
    private fun applyChromeStyle() {
        val density = resources.displayMetrics.density
        // 页面底色也手工刷一遍：XML 里的 `@color/page_bg` 依赖 resources.configuration，
        // 而通知栏快捷开关那种切法可能根本没派发 config change（此时它还是旧色）。
        // 深浅两档与 ui/miuix/LanhangMiuix.kt 的 background 保持一致。
        view?.setBackgroundColor(
            if (com.lanhang.miuix.ui.miuix.ThemeState.isDark) 0xFF000000.toInt() else 0xFFF5F5F5.toInt()
        )
        // 网格面板底色：**默认透明**（参照 NexioSchedule 主课表——网格直接铺在页面底色上，
        // 只有课程胶囊本身是实心块，没有大白色卡片框着）。设了自定义课表背景（图片/纯色）时
        // 才重新铺一层半透明面板，否则壁纸会透进课程网格里、字看不清。
        // 「课表背景」功能已移除：网格永远直接铺在页面底色上，不铺自定义半透明面板
        contentGrid.background = null
        tvEmpty.setTextColor(style.onBackgroundVariant)
        if (::headerState.isInitialized) {
            // 页头高亮文字/图标要用**可见**的主色：accentFill 是 colorSecondaryContainer（近白），
            // 用在「第 N 周」上会和页面底色融为一体（用户 2026-10-24 指出第 9 周看不见）
            headerState.accent = androidx.compose.ui.graphics.Color(style.accent)
            headerState.onAccent = androidx.compose.ui.graphics.Color(style.onAccentFill)
            headerState.container = androidx.compose.ui.graphics.Color(style.chipFill)
            headerState.onContainer = androidx.compose.ui.graphics.Color(style.onBackground)
        }
        updateWeekPill()
    }

    /**
     * 第三十六轮（用户录屏反馈「依旧严重闪动、拖影，两周的课表叠成一个反复切换」）。
     *
     * 把录屏逐帧拆开看出来的真凶有两个：
     *  1. **横向拖动时 SwipeRefreshLayout 被拉起来了** —— 圆环指示器正好出现在「第 N 周」胶囊上，
     *     它一边转圈一边触发刷新重绘，内容既被手指平移、又被刷新反复重画，就是「两周叠着乱闪」；
     *  2. `ACTION_CANCEL`（父控件把手势抢走时发的）被当成正常松手处理，`event.x` 归零后
     *     算出巨大位移，直接判成切周 —— 于是内容停在半路，周次和内容对不上。
     *
     * 现在三条硬改动：
     *  1. DOWN 就 `requestDisallowInterceptTouchEvent(true)` 占住手势，只有判定为**竖向**
     *     才交还给父控件（下拉刷新照旧可用）；判定为横向时顺手把 `swipeRefresh` 关掉；
     *  2. 整个手势期间只跟**两张静态位图**（旧周 + 新周）走，内容层子 View 全程 INVISIBLE：
     *     任何重绘都插不进动画中间，结构上不可能再叠影/闪动；
     *  3. `ACTION_CANCEL` 一律回弹、绝不切周；判过不过阈值只用最后一帧 MOVE 的位移。
     */

    /** 跟手切周的现场 */
    /** 网格视图的时间轴宽度（renderGrid 里算出来的 timeW + gapW） */
    private var gridAxisW = 0
    /*
     * 第六十六轮第 1 条：泳道动画只允许位移「课程列」。
     * 时间轴在 gridContent -> body 的 0 号子 View 里，这两个字段指向表头行与课程块区，
     * slideSwap() 只动它们，时间轴因此天然静止（用户反馈的「左侧时间栏重叠」就是它跟着动导致的）。
     */
    private var courseHeaderRow: View? = null
    private var courseBlockArea: View? = null

    /*
     * 第六十九轮第 1 条（用户：「课表的另一个视图即周视图的过渡动画切换异常」）。
     *
     * slideSwap() 原来只位移 courseHeaderRow / courseBlockArea，而这两个都属于网格视图。
     * 周视图的两个滚动内容容器是 dayStrip（顶部日期摘要条）与 daySections（每天的日程卡），
     * 从来没有登记给动画用过。于是在周视图里翻周时 movers 要么为空、要么指向网格那边
     * 已被 removeAllViews 摘掉的孤儿 View —— 「动的那一下」根本没发生，屏幕上只剩
     * 一张旧快照横着扫过去，看起来就是硬切 + 一道莫名的横移。
     *
     * 这里把周视图的两个容器也登记进来，让两种视图都能走同一条泳道动画。
     */
    private var weekMovers: List<View> = emptyList()

    private var pagerGhost: ImageView? = null
    private var pagerNew: ImageView? = null
    private var pagerAxis: ImageView? = null
    private var pagerBase = -1
    private var pagerTarget = -1
    private var pagerDx = 0f
    private var pagerChromeOff = false
    /** 正在跑的收尾动画（第四十五轮：快速连滑时必须能就地取消，否则多条动画互相踩状态） */
    private var pagerAnim: android.animation.ValueAnimator? = null
    /** 手势序号：只有「当前这一段」的动画结果允许写状态，过期的结果一律作废 */
    private var pagerSeq = 0

    private fun installWeekSwipe(target: SwipePagerLayout) {
        val touchSlop = ViewConfiguration.get(requireContext()).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var horizontal = false

        target.pagerTouch = { event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    // 上一段还在收尾动画里：**同步**收干净再起手（第四十五轮）。
                    // 以前这里调 finishPager(false)，那只是又起一条 210ms 动画，
                    // 字段要等它的 onAnimationEnd 才复位 —— 新手势就从「currentWeek 已改、
                    // pagerBase 还是旧值甚至已被复位成 -1」的状态起手（「第 -1 周」就是这么来的）。
                    if (pagerTarget >= 0) abortPager()
                    downX = event.x
                    downY = event.y
                    horizontal = false
                    pagerDx = 0f
                    activeContentLayer().parent?.requestDisallowInterceptTouchEvent(true)
                    false
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - downX
                    val dy = event.y - downY
                    if (!horizontal) {
                        if (abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                            horizontal = true
                            activeContentLayer().parent?.requestDisallowInterceptTouchEvent(true)
                            if (swipeRefresh.isEnabled) {
                                swipeRefresh.isEnabled = false
                                pagerChromeOff = true
                            }
                            val want = if (dx < 0f) currentWeek + 1 else currentWeek - 1
                            if (want in startWeek..maxWeek) startPager(want)
                        } else if (abs(dy) > touchSlop && abs(dy) > abs(dx)) {
                            activeContentLayer().parent?.requestDisallowInterceptTouchEvent(false)
                        }
                    }
                    if (horizontal) {
                        pagerDx = dx
                        if (pagerTarget >= 0) applyPagerDrag(dx) else applyPagerDamp(dx)
                    }
                    horizontal
                }

                MotionEvent.ACTION_UP -> {
                    val wasHorizontal = horizontal
                    horizontal = false
                    if (pagerTarget >= 0) {
                        val width = (activeContentLayer().width.takeIf { it > 0 } ?: 1).toFloat()
                        val dx = if (pagerDx != 0f) pagerDx else event.x - downX
                        val dy = event.y - downY
                        val pass = abs(dx) > width * 0.2f && abs(dx) > abs(dy) * 1.2f
                        val forward =
                            if (dx < 0f) pagerTarget > pagerBase else pagerTarget < pagerBase
                        finishPager(pass && forward)
                        true
                    } else {
                        if (wasHorizontal) applyPagerDamp(0f)
                        restorePagerChrome()
                        wasHorizontal
                    }
                }

                MotionEvent.ACTION_CANCEL -> {
                    horizontal = false
                    if (pagerTarget >= 0) finishPager(false) else applyPagerDamp(0f)
                    restorePagerChrome()
                    true
                }

                else -> false
            }
        }
    }

    /**
     * 左侧时间轴（节次 + 上下课时间）的像素宽度。
     *
     * 两种视图各有自己的轴：列表视图是 [daySections]，网格视图是 `gridContent` 里
     * `body` 的第一个子 View（`timeCol`）。切周时这一列**不该跟着滑**——它每周都一样，
     * 滑出去再滑回来看着就像坏了。
     */
    private fun axisWidthPx(): Int {
        val active = runCatching { activeContentLayer() }.getOrNull()
        val gridW = if (gridAxisW > 0) gridAxisW else dp(40)
        /*
         * 第六十九轮第 1 条补：周视图没有左侧时间轴，轴线宽度必须是 0。
         *
         * 这里原来是 `daySections.left + daySections.width`，而 daySections 是
         * match_parent —— 算出来就是整屏宽，随后被 startPager 里的
         * `coerceIn(0, layer.width / 2)` 夹到**半屏**。于是左右滑动切周时：
         * 0..半屏 被当成「钉住的时间轴」原地不动，只有右半边在滑，界面直接裂成两半。
         * 用户 2026-11-14 原话：「左半边的内容不会移动，只有右半边的内容在移动」。
         *
         * 网格视图仍然返回 gridAxisW（timeW + gapW），保证时间轴不进入快照、也不跟着滑。
         */
        return if (active === contentGrid) gridW else 0
    }

    /**
     * 开始拖动。
     *
     * 这一版的硬约束（第三十八轮，用户第三次反馈闪动/拖影/颤动）：
     *  - **绝不在手势期间重绘**：拖动一开始就把内容层的子 View 全部 `INVISIBLE`，
     *    整个手势只跟三张静态位图走（钉住的时间轴 + 旧周日期列 + 新周日期列）；
     *  - **绝不手动 measure/layout**（上一轮就是被 `EXACTLY` 重新量了一次，画面被压扁）；
     *  - 新周的内容要等系统布局完才能拍，所以拍照放在 `post` 的下一帧里 ——
     *    在那之前旧周位图已经在跟手，用户感觉不到延迟；
     *  - 新周位图**从轴线右侧裁起**，这样滑进来的那一页不会把自己的时间轴也带进来
     *    （「两个时间轴一闪一闪」就是这么来的）。
     */
    private fun startPager(target: Int) {
        val layer = activeContentLayer()
        if (layer.width <= 0 || layer.height <= 0) return
        val content = activeContentScroll() ?: return
        val oldBmp = capturePagerBase(layer, content) ?: return
        pagerAnim?.cancel()
        pagerAnim = null
        pagerSeq++
        pagerBase = currentWeek
        pagerTarget = target
        pagerDx = 0f
        currentWeek = target
        renderAll() // 新周进内容层，交给系统正常布局；下一帧再拍照

        val ghost = ImageView(requireContext()).apply {
            setImageBitmap(oldBmp)
            scaleType = ImageView.ScaleType.FIT_XY
            isClickable = false
            isFocusable = false
        }
        layer.addView(ghost, overlayParams(layer, layer.width, layer.height))
        pagerGhost = ghost

        val axisW = (content.left + axisWidthPx()).coerceIn(0, layer.width / 2)
        runCatching {
            if (axisW > 0) {
                val strip = Bitmap.createBitmap(oldBmp, 0, 0, axisW, oldBmp.height)
                val axis = ImageView(requireContext()).apply {
                    setImageBitmap(strip)
                    scaleType = ImageView.ScaleType.FIT_XY
                    isClickable = false
                    isFocusable = false
                }
                layer.addView(axis, overlayParams(layer, axisW, layer.height))
                pagerAxis = axis
            }
        }

        // 第四十五轮（用户：「课表页面左滑时，时间列会出现一个极短时间的拖影」）：
        // 以前要等 post 里拍完「新周」才把真实内容藏起来，于是**第一帧**就是
        // 「没动的真实内容（自带一条时间列）+ 已经跟手的旧周位图（也自带一条时间列）」两份叠着，
        // 一闪而过就是那条拖影。ghost 已经拍好了，这里立刻藏，拍新周时再临时放出来。
        hideContentChildren(layer)

        val seq = pagerSeq
        layer.post {
            if (seq != pagerSeq || pagerTarget < 0) return@post
            val w = layer.width
            val h = layer.height
            if (w <= 0 || h <= 0) return@post
            val ghostVis = pagerGhost?.visibility
            val axisVis = pagerAxis?.visibility
            pagerGhost?.visibility = View.INVISIBLE
            pagerAxis?.visibility = View.INVISIBLE
            showContentChildren(layer)   // 拍「新周」必须是真的内容在场
            val newBmp = capturePagerBase(layer, content)
            hideContentChildren(layer)   // 拍完立刻藏回去：之后任何重绘都插不进手势里
            pagerGhost?.visibility = ghostVis ?: View.VISIBLE
            pagerAxis?.visibility = axisVis ?: View.VISIBLE
            if (newBmp == null) return@post
            runCatching {
                val colsW = (w - axisW).coerceAtLeast(1)
                val view = ImageView(requireContext()).apply {
                    setImageBitmap(Bitmap.createBitmap(newBmp, minOf(axisW, newBmp.width - 1), 0, minOf(colsW, newBmp.width - axisW), newBmp.height))
                    scaleType = ImageView.ScaleType.FIT_XY
                    isClickable = false
                    isFocusable = false
                }
                layer.addView(view, overlayParams(layer, colsW, h))
                pagerNew = view
                pagerAxis?.bringToFront() // 新图后加，默认会盖住时间轴，提上来
                applyPagerDrag(pagerDx)
            }
        }
    }

    /** 跟手：旧周整页跟着手指走，新周（已裁掉时间轴）从隔壁屏走进来 */
    private fun applyPagerDrag(dx: Float) {
        val layer = activeContentLayer()
        val ghost = pagerGhost ?: return
        val dir = if (pagerTarget > pagerBase) 1f else -1f
        val w = layer.width.toFloat()
        val axisW = pagerAxis?.layoutParams?.width ?: 0
        val colsW = w - axisW
        ghost.translationX = dx
        pagerAxis?.translationX = 0f
        pagerNew?.translationX = axisW + dx + dir * colsW
    }

    /** 到头：只给一点阻尼，明确告诉用户「没有下一周了」 */
    private fun applyPagerDamp(dx: Float) {
        val layer = activeContentLayer()
        val ghost = pagerGhost
        if (ghost != null) {
            val dir = if (pagerTarget > pagerBase) 1f else -1f
            val w = layer.width.toFloat()
            val axisW = pagerAxis?.layoutParams?.width ?: 0
            ghost.translationX = dx * 0.35f
            pagerNew?.translationX = axisW + dx * 0.35f + dir * (w - axisW)
        } else {
            for (i in 0 until layer.childCount) {
                layer.getChildAt(i).translationX = dx * 0.35f
            }
        }
    }

    /**
     * 松手：完成或回弹。
     *
     * 第四十五轮：**把「这一次手势」的目标/基准/序号先快照下来**。
     * 以前 `onAnimationEnd` 里直接读 `pagerTarget` / `pagerBase`，而这两个字段可能已经被
     * 下一段手势改写、或者已经被 `cleanupPager` 复位成哨兵值 -1 —— 快速连滑两次就会出现
     * `currentWeek = -1`，即用户看到的「第 -1 周」。现在只有「当前这一段」的动画能写状态。
     */
    private fun finishPager(commit: Boolean) {
        val layer = activeContentLayer()
        val ghost = pagerGhost
        if (ghost == null) {
            cleanupPager()
            restorePagerChrome()
            pagerTarget = -1
            pagerBase = -1
            return
        }
        pagerAnim?.cancel()
        pagerAnim = null
        pagerSeq++
        val seq = pagerSeq
        val myTarget = pagerTarget
        val myBase = pagerBase
        val w = (layer.width.takeIf { it > 0 } ?: 1).toFloat()
        val axisW = (pagerAxis?.layoutParams?.width ?: 0).toFloat()
        val colsW = w - axisW
        val dir = if (myTarget > myBase) 1f else -1f
        val ghostFrom = ghost.translationX
        val ghostTo = if (commit) -dir * w else 0f
        val newFrom = axisW + ghostFrom + dir * colsW
        val newTo = if (commit) axisW else axisW + dir * colsW
        val anim = android.animation.ValueAnimator.ofFloat(0f, 1f)
        anim.duration = if (commit) 190L else 210L
        anim.interpolator = android.view.animation.DecelerateInterpolator(1.7f)
        anim.addUpdateListener { va ->
            val f = va.animatedValue as Float
            ghost.translationX = ghostFrom + (ghostTo - ghostFrom) * f
            pagerNew?.translationX = newFrom + (newTo - newFrom) * f
        }
        anim.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                // 有更新的手势接管了：这次的结果作废，一个字段都不许写
                if (seq != pagerSeq) return
                cleanupPager()
                if (commit) {
                    updateWeekPill()
                    if (myTarget in startWeek..maxWeek) ensureWeekData(myTarget)
                } else {
                    if (myBase in startWeek..maxWeek) currentWeek = myBase
                    renderAll()
                    updateWeekPill()
                }
                pagerTarget = -1
                pagerBase = -1
                pagerDx = 0f
                pagerAnim = null
                restorePagerChrome()
            }
        })
        pagerAnim = anim
        anim.start()
    }

    /**
     * 同步收掉还没走完的切周（第四十五轮）。
     *
     * 与 [finishPager] 的区别：这里**不等动画**，当场清场、把 currentWeek 复原到手势开始的那一周。
     * 快速连滑时 ACTION_DOWN 撞上上一段收尾，必须走这一条。
     */
    private fun abortPager() {
        pagerAnim?.cancel()
        pagerAnim = null
        pagerSeq++
        val base = pagerBase
        cleanupPager()
        restorePagerChrome()
        pagerTarget = -1
        pagerBase = -1
        pagerDx = 0f
        if (base in startWeek..maxWeek && base != currentWeek) currentWeek = base
        renderAll()
        updateWeekPill()
    }

    /** 手势期间把真实内容藏起来（只留三张位图）；[showContentChildren] 成对恢复 */
    private fun hideContentChildren(layer: FrameLayout) {
        for (i in 0 until layer.childCount) {
            val child = layer.getChildAt(i)
            if (child === pagerGhost || child === pagerAxis || child === pagerNew) continue
            child.visibility = View.INVISIBLE
        }
    }

    private fun showContentChildren(layer: FrameLayout) {
        for (i in 0 until layer.childCount) {
            val child = layer.getChildAt(i)
            if (child === pagerGhost || child === pagerAxis || child === pagerNew) continue
            child.visibility = View.VISIBLE
        }
    }

    /** 清场：去掉所有位图，位移归零、内容层恢复显示 */
    private fun cleanupPager() {
        val layer = activeContentLayer()
        pagerGhost?.let { runCatching { layer.removeView(it) } }
        pagerGhost = null
        pagerNew?.let { runCatching { layer.removeView(it) } }
        pagerNew = null
        pagerAxis?.let { runCatching { layer.removeView(it) } }
        pagerAxis = null
        for (i in 0 until layer.childCount) {
            val child = layer.getChildAt(i)
            child.translationX = 0f
            child.visibility = View.VISIBLE
        }
    }

    /** 把临时关掉的下拉刷新 / 父控件拦截开关恢复 */
    private fun restorePagerChrome() {
        if (pagerChromeOff) {
            swipeRefresh.isEnabled = true
            pagerChromeOff = false
        }
        activeContentLayer().parent?.requestDisallowInterceptTouchEvent(false)
    }

    /** 数据固定在本地：有缓存直接显示，不自动联网；只有手动下拉刷新才重新拉取覆盖 */
    private fun loadCacheOrRefresh() {
        val cached = ScheduleRepository.loadCached()
        if (cached?.data != null) {
            scheduleData = cached.data
            applyWeekInfo(cached.data)
            ScheduleRepository.loadCachedWeek(actualCurrentWeek)?.data?.let {
                weekData[actualCurrentWeek] = it
            }
            renderAll()
            // 有缓存直接进页面：后台补齐提醒窗口所需的下一周（缺失才拉），再重排
            viewLifecycleOwner.lifecycleScope.launch {
                val lastWeek = minOf(actualCurrentWeek + 1, maxWeek)
                for (w in actualCurrentWeek..lastWeek) {
                    withContext(Dispatchers.IO) { ScheduleRepository.ensureWeekCached(w) }
                }
                context?.let { ClassReminder.rearm(it) }
            }
        } else {
            progress.visibility = View.VISIBLE
            // 还没有缓存：这一趟刷新已经在对网络了，把节流时间占上，
            // 免得紧接着的 onResume 自动刷新再发一次（首次冷启动会连着来两次）
            lastAutoRefreshAt = android.os.SystemClock.elapsedRealtime()
            refresh()
        }
    }

    /**
     * @param keepBrowseWeek true = 只更新「本学期第几周」这条信息，**不动用户正在看的周**。
     *
     * 第四十五轮（用户：「下拉刷新时如果展示的不是本周，周次栏会短时间闪到本周又跳回来」）：
     * 以前这里无条件 `currentWeek = it` 并顺手 `updateWeekPill()`，于是刷新的第一帧周次栏
     * 先被改成本周（用户看到闪一下），后面 `refresh()` 再复原 —— 闪动就是这么来的。
     */
    private fun applyWeekInfo(data: ScheduleData, keepBrowseWeek: Boolean = false) {
        data.weekInfo?.let { info ->
            info.currentWeek?.toIntOrNull()?.let {
                actualCurrentWeek = it
                if (termMonday == null) {
                    // 只确定一次学期基准日：本周一往回推 (当前周 - 1) 周
                    termMonday = LocalDate.now().with(DayOfWeek.MONDAY)
                        .minusWeeks((it - 1).toLong().coerceAtLeast(0L))
                }
                if (!keepBrowseWeek) currentWeek = it
            }
            info.endWeek?.toIntOrNull()?.let { maxWeek = it }
            info.startWeek?.toIntOrNull()?.let { startWeek = it }
        }
        if (!keepBrowseWeek) updateWeekPill()
    }

    /**
     * 进入课表页（切 Tab / 从二级页返回）时静默刷新一次课表。
     *
     * 2026-11-15 第八十三轮，用户原话：「每次打开课表页都刷新一次课表，不要等我手动刷新」。
     * 以前数据只在本机：有缓存就显示、要新数据必须下拉 —— 换教室/调课之后看到的还是旧课表。
     *
     * 三个细节：
     *  · **节流 8 秒**：`onResume` 与 `onTabSelected` 常常在几百毫秒内先后触发（切 Tab 也会走 resume），
     *    不节流就是一次进入发两个请求，教务接口那边没必要；
     *  · **静默**：不走下拉圈、失败不弹 Toast —— 用户没主动要求刷新，网络差时不该被弹窗追着；
     *  · 浏览周保持不变（复用 [refresh] 里已有的 `keepBrowseWeek` 逻辑），刷新不会把周次栏打回本周。
     */
    private fun autoRefresh() {
        if (!isAdded || view == null) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastAutoRefreshAt < AUTO_REFRESH_GAP_MS) return
        lastAutoRefreshAt = now
        android.util.Log.i("Schedule", "进入课表页，自动刷新一次")
        refresh(quiet = true)
    }

    /** 进入课表自动刷新的节流窗口（见 [autoRefresh]） */
    private var lastAutoRefreshAt = 0L

    /** 自动刷新的最小间隔：够挡掉 onResume + onTabSelected 的双触发，又不影响「每次进来都更新」 */
    private val AUTO_REFRESH_GAP_MS = 8_000L

    /** 手动下拉刷新：从教务系统重新拉取并覆盖本地缓存；刷新期间保持当前浏览周不变 */
    private fun refresh(quiet: Boolean = false) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val browseWeek = currentWeek
                val first = withContext(Dispatchers.IO) { ScheduleRepository.refresh(null) }
                scheduleData = first.data
                // 只更新「本学期第几周」，绝不把浏览周打回本周（否则周次栏会闪一下再跳回来）
                first.data?.let { applyWeekInfo(it, keepBrowseWeek = true) }
                currentWeek = browseWeek
                if (browseWeek == actualCurrentWeek) {
                    first.data?.let { weekData[browseWeek] = it }
                } else {
                    // 浏览的不是当前实际周：再拉一次浏览周数据覆盖该周缓存
                    try {
                        val byWeek = withContext(Dispatchers.IO) { ScheduleRepository.refresh(browseWeek) }
                        byWeek.data?.let { weekData[browseWeek] = it }
                    } catch (_: Exception) {
                    }
                }
                updateWeekPill()
                // 第 178 轮：刷新可能带回新课名（新学期 / 补选课）。配色表是按「名字排序均分色相」
                // 一次算好的，不重建的话新课只能走 CourseColors.fallback 的 hash 兜底色相，
                // 既可能跟既有课程撞色，也会出现「同一屏里两套配色规则」。这里连同本地的
                // 「课名 -> 颜色」缓存一起清掉再重画。
                CourseColors.invalidate()
                courseColorMap.clear()
                renderAll()
                // 上课提醒窗口是「今天起 7 天」，跨周那一段只认 schedule_w{N}.json。
                // 把本周和下一周补齐（缺哪周拉哪周），再重排一次闹钟 ——
                // 否则新拿到的课表要等到下次冷启动或次日 00:05 才进入提醒计划。
                val lastWeek = minOf(actualCurrentWeek + 1, maxWeek)
                for (w in actualCurrentWeek..lastWeek) {
                    withContext(Dispatchers.IO) { ScheduleRepository.ensureWeekCached(w) }
                }
                ClassReminder.rearm(requireContext())
            } catch (e: Exception) {
                // 自动刷新的失败一律静默：用户没点任何东西，不该被一条 Toast 追着；
                // 页面下方已经有「暂无数据」的提示兜底。
                if (!quiet) {
                    Toast.makeText(
                        requireContext(),
                        getString(R.string.schedule_refresh_failed, e.message.orEmpty()),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                // 拉取失败且本来就没数据：重画一次，让**当前可见层**里出现「暂无数据」提示
                // （以前只把 tvEmpty 点亮，而 tvEmpty 住在周视图层里，网格模式下根本看不见
                //  → 用户看到的就是「课表一片空白」，2026-10-26 第十一轮）
                if (scheduleData == null) renderAll()
            } finally {
                progress.visibility = View.GONE
                swipeRefresh.isRefreshing = false
            }
        }
    }

    private fun switchWeek(week: Int) {
        if (week < startWeek || week > maxWeek) return
        if (week == currentWeek) {
            // 已经在这一周：再点左上角「回到本周」不应该再播一次切换动画（用户反馈）
            ensureWeekData(week)
            return
        }
        val direction = if (week > currentWeek) 1 else -1
        val layer = activeContentLayer()
        val snapshot = captureSnapshot(layer)
        currentWeek = week
        updateWeekPill()
        renderAll()
        slideSwap(layer, snapshot, direction)
        ensureWeekData(week)
    }

    /** 当前可见的内容层（网格或周视图），两者都是 FrameLayout */
    private fun activeContentLayer(): FrameLayout =
        (if (showingGrid) contentGrid else contentWeek) as FrameLayout

    /**
     * 当前视图真正装课表的滚动容器。
     *
     * 切周的位图**必须只拍它**：拍外层 FrameLayout 会把「盖在上面的旧周位图」和
     * 「钉住的时间轴」一起拍进去，新周那张图里就混进旧周的像素和多出来的一条时间轴。
     */
    private fun activeContentScroll(): View? = runCatching {
        requireView().findViewById<View>(if (showingGrid) R.id.gridScroll else R.id.weekScroll)
    }.getOrNull()

    /**
     * 给位图垫一层不透明底色（`page_bg`）。
     *
     * `View.draw()` 画出来的位图背景是透明的，两张透明位图叠在一起会互相透出来，
     * 屏幕上就是「两周课表叠加」。铺垫底色后每张图都是实心的。
     */
    /**
     * 按**内容层**尺寸拍一张不透明的整页位图。
     *
     * 关键：位图尺寸必须等于 `layer.width x layer.height`，并且把滚动容器按它自己的
     * 偏移（padding）画进去。以前按滚动容器尺寸拍、再用 `FIT_XY` 塞进内容层，
     * 两者高度差 2%，于是整页被拉伸 —— 用户看到「按住切周时课表放大一下，松手缩回去」。
     */
    private fun capturePagerBase(layer: FrameLayout, content: View): Bitmap? {
        if (layer.width <= 0 || layer.height <= 0) return null
        return try {
            val bmp = Bitmap.createBitmap(layer.width, layer.height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            canvas.drawColor(
                androidx.core.content.ContextCompat.getColor(requireContext(), R.color.page_bg)
            )
            canvas.save()
            canvas.translate(content.left.toFloat(), content.top.toFloat())
            content.draw(canvas)
            canvas.restore()
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * 叠加层（幽灵位图 / 时间轴条 / 新页位图）的 LayoutParams。
     *
     * 内容层是有 padding 的 FrameLayout（左 4dp、上 3dp），子 View 会被放在 padding 之内；
     * 而这三个位图是**在屏幕坐标里整层拍的**，再被 padding 推一下就会整体右移 11px、下移 8px ——
     * 用户看到的就是「切周时左侧时间轴往右伸展、日期行往下伸展」。用负 margin 抵掉。
     */
    private fun overlayParams(layer: FrameLayout, w: Int, h: Int): FrameLayout.LayoutParams =
        FrameLayout.LayoutParams(w, h).apply {
            leftMargin = -layer.paddingLeft
            topMargin = -layer.paddingTop
        }

    private fun opaqueCopy(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        canvas.drawColor(
            androidx.core.content.ContextCompat.getColor(requireContext(), R.color.page_bg)
        )
        canvas.drawBitmap(src, 0f, 0f, null)
        return out
    }

    /** 把当前内容画进位图，做「旧内容滑出」的那一层 */
    private fun captureSnapshot(view: View): Bitmap? {
        if (view.width <= 0 || view.height <= 0) return null
        return try {
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bmp))
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    /** 渲染优先用该周专属数据；无则回退主缓存全量+本地周次过滤 */
    private fun dataForWeek(week: Int): ScheduleData? =
        weekData[week]
            ?: ScheduleRepository.loadCachedWeek(week)?.data?.also { weekData[week] = it }
            ?: scheduleData

    /** 该周无数据时按官方方式 GetSchedule&week=N 补拉 */
    private fun ensureWeekData(week: Int) {
        if (weekData.containsKey(week)) return
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val resp = withContext(Dispatchers.IO) { ScheduleRepository.refresh(week) }
                resp.data?.let { weekData[week] = it }
                if (currentWeek == week) {
                    // 第 178 轮：补拉到的这一周可能带着没见过的课程名，配色表同样要重建
                    CourseColors.invalidate()
                    courseColorMap.clear()
                    renderAll()
                }
                // 补拉到的这一周可能正是提醒窗口要用的（当前周 / 下一周），立刻对一次账
                context?.let { ClassReminder.rearm(it) }
            } catch (_: Exception) {
            }
        }
    }

    private fun updateWeekPill() {
        if (!::headerState.isInitialized) return
        headerState.weekLabel = getString(R.string.schedule_week_format, currentWeek)
        headerState.isCurrentWeek = currentWeek == actualCurrentWeek
    }

    /** 跳周：Miuix 对话框列表（原来是 Material PopupMenu） */
    private fun showWeekPicker(anchor: View?) {
        val weeks = (startWeek..maxWeek).toList()
        showMiuixPicker(
            context = requireContext(),
            title = getString(R.string.schedule_jump_week),
            items = weeks.map { getString(R.string.schedule_week_format, it) },
            selectedIndex = weeks.indexOf(currentWeek),
            cancelText = getString(R.string.common_cancel),
            onPick = { index -> weeks.getOrNull(index)?.let { switchWeek(it) } },
        )
    }

    /** 网格 / 周视图切换（顶部 TabRow 触发），带淡入 + 横向位移的过渡 */
    private fun switchView(grid: Boolean) {
        val layer = activeContentLayer()
        val snapshot = captureSnapshot(layer)
        // 2026-10-30 用户第 5 条：「点击课表切换按钮时，课表会异常向下动一下再恢复」。
        // 真因是切换瞬间两层内容高度不同，外面的 SwipeRefreshLayout 跟着重新测量，
        // 顺手把「下拉刷新」的下拉位移抖了一下（overscroll 一帧）；自绘 View 不吃 Compose 的
        // 布局缓存，于是整块内容看起来往下沉了一下又弹回来。
        // 修法：切换窗口内先关掉下拉刷新与 overscroll，动画结束再恢复，并显式把竖向位移归零。
        swipeRefresh.isEnabled = false
        (gridScroll as? View)?.overScrollMode = View.OVER_SCROLL_NEVER
        (view?.findViewById<View>(R.id.weekScroll))?.overScrollMode = View.OVER_SCROLL_NEVER
        showingGrid = grid
        headerState.showingGrid = grid
        contentWeek.visibility = if (grid) View.GONE else View.VISIBLE
        contentGrid.visibility = if (grid) View.VISIBLE else View.GONE
        if (grid) {
            contentGrid.translationY = 0f
            renderGrid()
        } else {
            contentWeek.translationY = 0f
            renderWeekView()
        }
        // 第六十九轮：视图互切时两张快照形状不同，用整宽滑出（axisOverride = 0），
        // 不再用当前视图的轴宽去裁旧快照。
        slideSwap(activeContentLayer(), snapshot, if (grid) 1 else -1, axisOverride = 0)
        layer.postDelayed({
            if (isAdded) {
                swipeRefresh.isEnabled = true
                contentGrid.translationY = 0f
                contentWeek.translationY = 0f
            }
        }, MainActivity.TAB_SWAP_MS.toLong() + 60L)
    }

    /**
     * 换周 / 切视图的过渡：新内容从侧向 26dp 落下并淡入。
     *
     * 网格是自绘 View，做不了 Compose 的共享元素转场，这里用最朴素的位移+透明度动画，
     * 但足以让「翻周」不再是一帧硬切（用户反馈「翻课程表时没有过渡动画」）。
     */
    private fun slideSwap(
        layer: FrameLayout,
        snapshot: Bitmap?,
        direction: Int,
        axisOverride: Int? = null,
    ) {
        val width = layer.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val layerH = layer.height
        /*
         * 第六十六轮第 1 条（用户：「泳道动画被改坏了，快速点击会重影」）。
         *
         * 第六十五轮把这里改成「旧快照原地淡出、新内容完全不动」，方向感没了，观感比原来的
         * 泳道差；连点时几份半透明残影同时叠在一起，正是用户说的重影。现在恢复泳道：
         * 旧的一列整列滑出、新的一列整列从另一侧滑入。
         *
         * 与最早那版唯一的不同是**时间轴彻底不参与**：时间轴在 gridContent -> body 的
         * 0 号子 View（timeCol）里，而本函数只位移 courseHeaderRow 与 courseBlockArea
         * 这两个课程列容器；ghost 的 leftMargin = gridAxisW，正好从时间轴右边缘起画，
         * 也不会盖住它。所以无论连点多快，屏幕上永远只有一份时间轴。
         */
        clearTransitionLeftovers(layer)
        // 第六十九轮：周视图没有左侧时间轴，整宽都是内容，快照不必裁掉左边；
        // 网格视图仍按 timeW + gapW 裁，保证时间轴不进入快照。
        // 第六十九轮：网格 ↔ 周视图互切时，两张快照的形状压根不同（一个有左侧时间轴、
        // 一个没有），绝不能拿当前视图的轴宽去裁另一张快照 —— 那会把旧画面的左边一截
        // 削掉，看起来像「先少一块再补齐」。互切一律整宽滑出，由调用方传 axisOverride = 0。
        val axisW = axisOverride ?: if (showingGrid) gridAxisW.coerceIn(0, width / 2) else 0
        val ghostW = (width - axisW).coerceAtLeast(1)
        // direction >= 0 表示「往后翻」（下一周）：旧列向左滑出，新列从右侧滑入
        val ghostShift = if (direction >= 0) -ghostW.toFloat() else ghostW.toFloat()
        // 第六十九轮：两种视图各有自己的内容容器，按当前视图取，
        // 不要拿网格的字段去动画一个看不见的层。
        val movers = if (showingGrid) {
            listOfNotNull(courseHeaderRow, courseBlockArea)
        } else {
            weekMovers
        }
        if (movers.isEmpty() || snapshot == null || axisW >= snapshot.width || layerH <= 0) {
            movers.forEach {
                it.animate().cancel()
                it.translationX = -ghostShift
                it.alpha = 1f
                it.animate().translationX(0f)
                    .setDuration(MainActivity.TAB_SWAP_MS)
                    .setInterpolator(MainActivity.TAB_INTERPOLATOR)
                    .start()
            }
            return
        }
        val part = runCatching {
            Bitmap.createBitmap(
                snapshot,
                axisW,
                0,
                ghostW.coerceAtMost(snapshot.width - axisW),
                snapshot.height,
            )
        }.getOrNull()
        if (part != null) {
            val ghost = ImageView(requireContext()).apply {
                tag = GHOST_TAG
                setImageBitmap(part)
                scaleType = ImageView.ScaleType.FIT_XY
            }
            /*
             * ghost 也放进一个同宽的裁剪盒：它要整列滑出，位移过程中右边缘会扫过
             * 时间轴所在的左侧区域，不裁的话就把时间轴压住了（这正是用户反复看到的
             * 「左侧时间栏重叠」的最后一条来源）。
             */
            val ghostBox = FrameLayout(requireContext()).apply {
                tag = GHOST_TAG
                clipChildren = true
            }
            ghostBox.addView(ghost, FrameLayout.LayoutParams(ghostW, layerH))
            layer.addView(ghostBox, FrameLayout.LayoutParams(ghostW, layerH).apply { leftMargin = axisW })
            ghost.animate().cancel()
            ghost.animate().translationX(ghostShift).alpha(1f)
                .setDuration(MainActivity.TAB_SWAP_MS)
                .setInterpolator(MainActivity.TAB_INTERPOLATOR)
                .start()
            // 兜底：连点时下一段动画会 cancel 这一段，动画结束回调可能不执行，ghost 会永久留下
            val dropGhost = Runnable { runCatching { layer.removeView(ghostBox) } }
            layer.postDelayed(dropGhost, MainActivity.TAB_SWAP_MS + 80L)
        }
        movers.forEach {
            it.animate().cancel()
            it.translationX = -ghostShift
            it.alpha = 1f
            it.animate().translationX(0f)
                .setDuration(MainActivity.TAB_SWAP_MS)
                .setInterpolator(MainActivity.TAB_INTERPOLATOR)
                .start()
        }
    }
    private fun renderAll() {
        if (showingGrid) renderGrid() else renderWeekView()
    }

    /**
     * 切回本 Tab 时调用（MainActivity.switchTab）。
     *
     * 用户 2026-10-25 反馈：从工作圈切回课表，课表一片空白。原因是切走时若正好有
     * 换周/切视图的位移动画在跑，层里的子 View 会停在 translationX = ±整屏宽 的位置，
     * 而 Fragment 是 detach/attach（视图复用），回来后没人把位移复位，看起来就是空的。
     * 这里把残留（位移动画、幽灵快照）清干净再重画一遍。
     */
    fun onTabSelected() {
        if (!isAdded || view == null || !::contentGrid.isInitialized) return
        // 底栏形态可能在别处被改过（设置 → 外观），切回课表时对齐一次底部留白
        applyBottomBarInset()
        // 每次切回课表都悄悄拉一次最新课表（用户 2026-11-15 第八十三轮要求）
        autoRefresh()
        // 第六十五轮第 2 条：从现在起 500ms 内算「顶栏还在动」的过渡窗口，
        // renderGrid() 在这个窗口里不会采用比上次稳定值更大的可用高度。
        tabSettleUntil = android.os.SystemClock.uptimeMillis() + 900L
        clearTransitionLeftovers(contentGrid as android.view.ViewGroup)
        clearTransitionLeftovers(contentWeek as android.view.ViewGroup)
        // 视图是 detach/attach **复用**的：把「当前模式」和实际可见层重新对齐一遍。
        // 第十一轮彻底排查：只要这两者不同步（例如切换/动画被打断后状态回到默认），
        // 就会出现「标题栏正常、下面一片空白」——因为内容画在了看不见的那一层里。
        contentWeek.visibility = if (showingGrid) View.GONE else View.VISIBLE
        contentGrid.visibility = if (showingGrid) View.VISIBLE else View.GONE
        headerState.showingGrid = showingGrid
        swipeRefresh.isRefreshing = false
        // 2026-10-28 第三十三轮（用户：「从小组件进来课表会闪动一下」）：
        // 原来是**无条件** renderAll()，于是每次切回课表（包括从桌面小组件进来）
        // 都把整张网格 removeAllViews 再重建 —— 中间那一帧是空的，深浅色都能看见「闪一下」。
        // 现在只在内容层真的空了才重画；有内容就原样复用，只做一次自检。
        if (contentFilled() == 0) renderAll()
        // 用户第 5 条（2026-10-31）：「从课表页点进我的页，再随便点进一个二级页面退出后再进入课表页，
        // 课表会被异常拉伸到屏幕下侧，无法显示完全」。
        // 根因：二级页打开期间底栏隐藏 → fragmentContainer 变高，网格按那一刻的高度算出的行高偏大；
        // 底栏恢复后容器变矮，而这里以前只在「内容为空」时才重画，于是整张网格比可用空间还高，
        // 底部被裁掉。补一条：容器高度和上次绘制时不一致，就重画一次网格。
        //
        // 2026-11-01 第五十八轮第 2 条（用户：「如果在课表页点击工作圈后再返回，课表会伸长到屏幕之外」）：
        // 这条自检以前**只挂在 `contentFilled() != 0` 那个 else 分支里**。
        // 只要上一次离开本页时内容层是空的（renderAll() 那条路），lastLayoutHeight 就一次都没更新，
        // 于是回来时「高度 != lastLayoutHeight」要么恒假、要么拿到的是很早以前的旧值，
        // 网格就继续用错误的高度画 —— 表现正是「课表伸长到屏幕之外」。
        // 现在两条路都走这个自检；renderGrid() 结尾也会回写 lastLayoutHeight（见那里），
        // 所以刚画完不会被自己再判一次「高度变了」而反复重画。
        val root = view
        root?.post { ensureContentNotEmpty() }
        /*
         * 第六十五轮二次修复（用户：「工作/工作圈内下滑一段距离后，返回课表页依旧会异常回弹一下」）。
         *
         * 前几版都是「切回这一帧立刻判一次高度、该重画就重画」。但切回的那一瞬间顶栏正在
         * 从上一页的状态往课表紧凑形态过渡，`gridScroll.height` 会在几百毫秒里连续变化：
         * 先按中间值画一遍（被拉长），等动画结束再按最终值画一遍（弹回）。判据怎么改都绕不开这一点 ——
         * 因为**在过渡窗口内做任何重排，用的都是错的高度**。
         *
         * 所以现在窗口期内一次都不排：只把重排任务推到窗口结束之后（tabSettleUntil + 40ms）。
         * 到那时顶栏已静止，h 就是最终可用高度，第一张画出来的就是对的，
         * 网格全程保持上一次的正确布局，用户看不到任何跳动。
         */
        if (::gridScroll.isInitialized) {
            gridScroll.removeCallbacks(gridRelayoutTask)
            val now = android.os.SystemClock.uptimeMillis()
            gridScroll.postDelayed(gridRelayoutTask, (tabSettleUntil - now).coerceAtLeast(0L) + 40L)
        }
        view?.post { ensureContentNotEmpty() }
    }

    /**
     * 自检：当前内容层到底有没有东西。
     *
     * 「切走再回来课表一片空白」这类问题不该靠用户反馈才发现，所以这里每次切回本页都查一遍，
     * 并把当时的真实状态打进 logcat（tag [TAG]），下次再有线索直接看日志即可。
     */
    /** 当前可见内容层里有多少个子 View（0 = 空的，需要重画） */
    private fun contentFilled(): Int {
        if (!isAdded || view == null) return 0
        return if (showingGrid) {
            view?.findViewById<LinearLayout>(R.id.gridContent)?.childCount ?: 0
        } else {
            dayStrip.childCount + daySections.childCount
        }
    }

    private fun ensureContentNotEmpty() {
        if (!isAdded || view == null) return
        val filled = if (showingGrid) {
            view?.findViewById<LinearLayout>(R.id.gridContent)?.childCount ?: 0
        } else {
            dayStrip.childCount + daySections.childCount
        }
        if (filled > 0) {
            if (tvEmpty.visibility == View.VISIBLE && !showingGrid) tvEmpty.visibility = View.GONE
            return
        }
        // 真的空了：重画一次（数据还在的话这一步就能恢复），并明确亮出提示
        renderAll()
        val refilled = if (showingGrid) {
            view?.findViewById<LinearLayout>(R.id.gridContent)?.childCount ?: 0
        } else {
            dayStrip.childCount + daySections.childCount
        }
        if (refilled == 0) {
            android.util.Log.w(TAG, "课表内容层两次渲染后仍为空（数据=${scheduleData != null}）")
            progress.visibility = View.GONE
            swipeRefresh.isRefreshing = false
            // 空态统一由 renderWeekView 负责（画在列表流里），这里不再点亮覆盖层 tvEmpty，
            // 否则它会压在已经画出来的日程卡上（第四十六轮踩过的坑）
        }
    }

    /** 数据没加载出来时的提示（绝不留一张纯白屏） */
    private fun noDataHint(textRes: Int = R.string.schedule_no_data_hint): View {
        val ctx = requireContext()
        return TextView(ctx).apply {
            text = getString(textRes)
            setTextColor(style.onBackgroundVariant)
            gravity = Gravity.CENTER
            setPadding(0, dp(56), 0, dp(56))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
    }

    /** 清掉 slideSwap 留下的位移与幽灵快照 */
    private fun clearTransitionLeftovers(layer: ViewGroup) {
        for (i in layer.childCount - 1 downTo 0) {
            val c = layer.getChildAt(i)
            if (c.tag == GHOST_TAG) {
                layer.removeViewAt(i)
                continue
            }
            c.animate().cancel()
            c.translationX = 0f
            c.translationY = 0f
            c.alpha = 1f
        }
    }

    // ==================== 周视图 ====================

    private fun renderWeekView() {
        val week = currentWeek
        val data = dataForWeek(week)
        dayStrip.removeAllViews()
        daySections.removeAllViews()
        if (data == null) {
            android.util.Log.w(
                TAG,
                "renderWeekView: 无数据 week=$week scheduleData=${scheduleData != null} weekKeys=${weekData.keys}"
            )
            daySections.addView(noDataHint())
            tvEmpty.visibility = View.GONE   // noDataHint 自己有文案，空态不要再叠一层
            // 第六十九轮：空周也要登记动画对象，否则下一周翻回来时 movers 还是空的
            weekMovers = listOf(dayStrip, daySections)
            return
        }

        val density = resources.displayMetrics.density
        val s = style

        val today = LocalDate.now()
        val dayNames = resources.getStringArray(R.array.schedule_day_names)
        val monday = today.with(DayOfWeek.MONDAY)
        // 第五十六轮：与 renderGrid 同一口径，避免刷新后日期跳周
        val weekMonday = termMonday?.plusWeeks((week - 1).toLong())
            ?: monday.plusWeeks((week - actualCurrentWeek).toLong())

        // 相邻的同名同教室连续节次（如高等数学B1 连上 1-2 节）算**一门课**：
        // 统计与预览都必须用合并后的列表，否则周一 3 门课会显示成「6 门」
        // （用户 2026-10-25 反馈：一二节都是高等数学B1，应视为一节课）
        //
        // 2026-10-28 用户：列表视图同样隐藏「整天没课」的那一天（与网格视图隐藏空列一致）。
        // 所以先一次性算好 7 天合并后的课程，再决定渲染哪几天。
        val mergedByDay = (0 until 7).map { d -> mergeCourses(getCoursesForDay(data, d, week)) }
        val totalCourses = mergedByDay.count { it.isNotEmpty() }
        // 先收掉上一次留下的空态文案，避免它压在新画出来的内容上
        tvEmpty.visibility = View.GONE

        for (dayIdx in 0 until 7) {  // 周一~周日
            val merged = mergedByDay[dayIdx]
            if (merged.isEmpty()) continue   // 空日：摘要卡 + 课程卡整块不画
            val date = weekMonday.plusDays(dayIdx.toLong())
            val isToday = date == today

            // 摘要格
            val summary = LayoutInflater.from(context).inflate(R.layout.item_day_summary, dayStrip, false)
            scaleXmlText(summary)
            summary.background = s.rounded(density, 12f, if (isToday) s.accentFill else s.chipFill)
            summary.findViewById<TextView>(R.id.tvDayName).apply {
                text = dayNames[dayIdx]
                setTextColor(if (isToday) s.onAccentFill else s.onBackground)
            }
            summary.findViewById<TextView>(R.id.tvCount).apply {
                // 2026-10-25 用户反馈：「第 8 周周四显示 0 而非 0 门」——plurals 在窄卡里被
                // 父容器量成窄宽度后直接裁掉了量词。改成固定格式串 + 单行 + 卡片内满宽居中，
                // 保证「0 门 / 4 门」这种短文本永远完整。
                text = resources.getString(R.string.schedule_day_count_format, merged.size)
                setSingleLine(true)
                ellipsize = null
                textSize = ts(9.5f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).also { it.topMargin = dp(6) }
                background = s.rounded(density, 50f, s.badgeFill(isToday))
                setTextColor(if (isToday) s.onAccentFill else s.onBackgroundVariant)
            }

            val preview = summary.findViewById<LinearLayout>(R.id.coursePreview)
            // 只放合并后的课名，且**单行省略**：摘要卡固定 132dp，课程名换行会把最后一行
            // 顶到卡片边缘截断（用户看到的就是「文字异常换行」）
            merged.take(4).forEach { ci ->
                val tv = TextView(context).apply {
                    text = ci.course.name ?: ""
                    textSize = ts(8.5f)
                    setTextColor(if (isToday) s.onAccentFill else s.onBackgroundVariant)
                    // 2026-10-25 用户反馈：窄卡里课名被省略号吃掉了。
                    // 改成最多 2 行自动换行，常见课名（高等数学B1、大学计算机基础训练）能完整显示
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(0, 1, 0, 1)
                    // 2026-10-25 用户反馈：课名右侧留了空白就变成「高等数…」。
                    // 显式给 MATCH_PARENT，省略号才会落在卡片右边缘。
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    )
                }
                preview.addView(tv)
            }
            dayStrip.addView(summary)

            // 课程区
            val section = LayoutInflater.from(requireContext()).inflate(R.layout.item_day_section, daySections, false)
            scaleXmlText(section)
            section.background = s.rounded(density, 16f, s.cardFill)
            val header = section.findViewById<TextView>(R.id.tvDayHeader)
            header.text = if (isToday) {
                getString(R.string.schedule_day_today, dayNames[dayIdx])
            } else {
                dayNames[dayIdx]
            }
            header.setTextColor(if (isToday) s.accent else s.onBackground)
            val container = section.findViewById<LinearLayout>(R.id.lessonContainer)

            merged.forEach { ci ->
                addLessonRow(container, ci)
            }
            daySections.addView(section)
        }

        // 空态**画在列表流里**，不再用 XML 那个覆盖层 tvEmpty：
        // 覆盖层是叠在 daySections 之上的，一旦被点亮就会压在日程卡中间
        // （第四十六轮实测：第 6/7 周明明有 4 天课，「本周无课」却浮在周一日程卡上）。
        // 现在覆盖层永远 GONE，有课就啥都不加，没课就补一个居中文案，路径只有一条。
        tvEmpty.visibility = View.GONE
        if (totalCourses == 0) {
            daySections.addView(noDataHint(R.string.schedule_week_no_course))
        }
        // 第六十九轮：把周视图的两个内容容器登记给 slideSwap 使用
        weekMovers = listOf(dayStrip, daySections)
    }

    /** 课程备注统一读取入口：手动课按 id、日程按 id、教务课按课名，三处共用同一份本机存储 */
    private fun courseNoteOf(ci: CourseItem): String = when {
        ci.eventId != null -> ScheduleEventStore.byId(ci.eventId!!)?.note.orEmpty()
        ci.manualId != null -> ManualCourseStore.noteOf(ci.course.name.orEmpty(), ci.manualId)
        else -> ManualCourseStore.noteOf(ci.course.name.orEmpty(), null)
    }

    private fun addLessonRow(parent: LinearLayout, ci: CourseItem) {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_lesson_row, parent, false)
        val color = courseColor(ci.course.name ?: "?")
        val density = resources.displayMetrics.density
        view.background = style.rounded(density, 12f, style.courseFill(color))
        view.findViewById<View>(R.id.vAccent).background = style.rounded(density, 1.5f, color)
        val textColor = style.onCourseTint(color)

        val periodLabel = if (ci.periodStart == ci.periodEnd) {
            getString(R.string.schedule_period_single, ci.periodStart)
        } else {
            getString(R.string.schedule_period_range, ci.periodStart, ci.periodEnd)
        }
        view.findViewById<TextView>(R.id.tvTimeLabel).apply {
            text = periodLabel
            setTextColor(textColor)
        }
        view.findViewById<TextView>(R.id.tvName).apply {
            text = ci.course.name ?: ""
            setTextColor(textColor)
        }
        view.findViewById<TextView>(R.id.tvMeta).apply {
            text = "${ci.course.teacher ?: ""} · ${ci.course.room ?: ""}"
            setTextColor(textColor)
            alpha = 0.78f
        }
        // 第 154 轮：备注加在课程信息之下，有备注就直接显示在课表行里
        view.findViewById<TextView>(R.id.tvNote).apply {
            val note = courseNoteOf(ci)
            text = if (note.isBlank()) "" else "备注 · $note"
            setTextColor(textColor)
            alpha = 0.9f
            visibility = if (note.isBlank()) View.GONE else View.VISIBLE
        }

        view.setOnClickListener { showCourseDetailOverlay(ci, view, anchorRadiusDp = 12f) }
        parent.addView(view)
    }

    /**
     * 第 130 轮：课程详情「共享元素原地放大展开」浮层（取代原 Miuix 对话框）。
     *
     * 拿到被点课程块在 Fragment 根视图里的矩形，交给 [CourseDetailOverlay] 从该位置
     * 插值到居中详情卡；同一条 ValueAnimator 同步驱动背景模糊 + 灰遮罩，保证不脱拍。
     * 教务课不能改（下次同步会被覆盖），「编辑」仅对手动课显示。
     */
    /**
     * 量取源课程块在 host 中的矩形；若切 Tab / renderGrid 重建期间 anchor 尚未排版或已脱离窗口，
     * 返回 null，绝不让 (0,0,0,0) 左上角零矩形进入形变（第 151 轮彻查）。
     */
    private fun courseDetailAnchorRect(
        anchor: View,
        host: View,
    ): androidx.compose.ui.geometry.Rect? {
        if (!anchor.isAttachedToWindow || anchor.width <= 0 || anchor.height <= 0) return null
        val hostLoc = IntArray(2).also { host.getLocationInWindow(it) }
        val loc = IntArray(2).also { anchor.getLocationInWindow(it) }
        val left = (loc[0] - hostLoc[0]).toFloat()
        val top = (loc[1] - hostLoc[1]).toFloat()
        val right = left + anchor.width
        val bottom = top + anchor.height
        if (left < -host.width * 0.1f || top < -host.height * 0.1f ||
            right > host.width * 1.1f || bottom > host.height * 1.1f) return null
        return androidx.compose.ui.geometry.Rect(left, top, right, bottom)
    }

    private fun showCourseDetailOverlay(
        ci: CourseItem,
        anchor: View,
        anchorRadiusDp: Float = 14f,
        retry: Boolean = true,
    ) {
        if (courseDetailOverlay != null || courseDetailClosing || manualCourseOverlay != null) return
        // 第 177 轮：`requireActivity()` 在 Fragment 已 detach 时会抛 IllegalStateException，
        // 而本方法有「32ms 后重试」「host.post 两帧后起播」两条延迟入口，必须自己判一次
        if (!isAdded) return
        val host = requireActivity().findViewById<android.view.ViewGroup>(android.R.id.content)
            ?: (view as? android.view.ViewGroup) ?: return
        // 与 overlay 的 containerSize 同为 px，不能除以 density（否则起点被算到右上角）
        val src = courseDetailAnchorRect(anchor, host)
        if (src == null) {
            if (retry) {
                anchor.postDelayed({
                    if (isAdded) showCourseDetailOverlay(ci, anchor, anchorRadiusDp, retry = false)
                }, 32L)
            }
            return
        }
        val name = ci.course.name.orEmpty()
        val color = courseColor(name)
        val fill = androidx.compose.ui.graphics.Color(style.courseFill(color))
        val tint = androidx.compose.ui.graphics.Color(style.onCourseTint(color))
        val odd = when (ci.course.oddEven) {
            "1" -> getString(R.string.course_odd_suffix)
            "2" -> getString(R.string.course_even_suffix)
            else -> ""
        }
        val weekText = ci.course.weekRange?.takeIf { it.isNotBlank() }
            ?.let { getString(R.string.course_week_value, it, odd) } ?: ""
        val periodText = if (ci.periodStart == ci.periodEnd) {
            getString(R.string.course_period_single, ci.periodStart)
        } else {
            getString(R.string.course_period_range, ci.periodStart, ci.periodEnd)
        }
        // 文档 §3.4 MorphIn：点按瞬间截取源卡（含课程名文字）作为形变前段承接，
        // 避免整个放大/缩小过程只剩一块纯色矩形滑动
        val sourceShot = captureAnchorBitmap(anchor)
        // 先藏源卡再截模糊背景：否则模糊快照里会残留一张粉色源卡鬼影，
        // 卡片放大离开后原地仍能看到模糊粉块（旧版「异常闪动」来源之一）。
        // 浮层首帧在 srcRect 处以 sourceShot 精确还原源卡，视觉上完全无缝。
        anchor.visibility = View.INVISIBLE
        val progress = androidx.compose.runtime.mutableFloatStateOf(0f)
        // 第 154 轮：备注必须由 Compose state 驱动才能即时回显；保存落到对应课程本机存储
        val noteState = androidx.compose.runtime.mutableStateOf(courseNoteOf(ci))
        val closingState = androidx.compose.runtime.mutableStateOf(false)
        val closeBaseState = androidx.compose.runtime.mutableStateOf(CourseDetailCloseBase(1f, 1f, 1f))
        val srcState = androidx.compose.runtime.mutableStateOf(src)
        courseDetailProgress = progress
        courseDetailClosingState = closingState
        courseDetailCloseBase = closeBaseState
        courseDetailSrcRect = srcState
        courseDetailOpenSrcRect = src
        courseDetailAnchor = anchor
        // 第 173 轮：背景处理对齐 Nexio `CourseScheduleAppMainContent.kt:268-311` ——
        // 不再淡入一张预先糊死的静态图，而是**清晰快照 + 逐帧 RenderEffect 模糊半径**：
        // 0 → 16dp（`HostNavigationState.DETAIL_BACKDROP_BLUR_DP`），展开 QuartOut / 收起 CubicOut，
        // 时长 540 / 320ms，与卡片几何共用同一条时钟。另按用户口述补一层整体缩放（1 → 0.96）。
        // API 31 以下没有 RenderEffect，退回旧的「静态模糊图 + alpha 渐入」。
        val blurSupported = android.os.Build.VERSION.SDK_INT >= 31
        // API 31+ 走「复用缓冲 + 逐帧 RenderEffect」，低版本仍用一次性预糊快照
        val backdropBitmap = if (blurSupported) captureBackdropSnapshot(host) else captureBlurredSchedule(host)
        val backdropImage = if (backdropBitmap != null) {
            android.widget.ImageView(requireContext()).apply {
                scaleType = android.widget.ImageView.ScaleType.FIT_XY
                setImageBitmap(backdropBitmap)
            }
        } else null
        // 快照缩到 0.96 后四周会露出底层，垫一层不透明页面底色：
        // 缝隙里看到的是底色（配合压暗遮罩），而不是一圈清晰的课表边缘
        val backdropLayer = android.widget.FrameLayout(requireContext()).apply {
            setBackgroundColor(
                androidx.core.content.ContextCompat.getColor(requireContext(), R.color.page_bg)
            )
            // 高版本靠半径从 0 起，常驻不透明；低版本只能做整层 alpha 渐入
            alpha = if (blurSupported) 1f else 0f
            if (backdropImage != null) {
                addView(backdropImage, FrameLayout.LayoutParams(-1, -1))
            }
        }
        val scrim = View(requireContext()).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            alpha = 0f
        }
        courseDetailBackdropLayer = backdropLayer
        courseDetailBackdropImage = backdropImage
        courseDetailScrim = scrim

        val overlay = androidx.compose.ui.platform.ComposeView(requireContext())
        overlay.setViewCompositionStrategy(
            androidx.compose.ui.platform.ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
        )
        overlay.setContent {
            com.lanhang.miuix.ui.miuix.LanhangMiuixTheme(
                darkTheme = com.lanhang.miuix.ui.miuix.ThemeState.isDark
            ) {
                CourseDetailOverlay(
                    progress = progress,
                    closing = closingState,
                    closeBase = closeBaseState,
                    srcRect = srcState.value,
                    sourceShot = sourceShot,
                    containerSize = androidx.compose.ui.unit.IntSize(host.width, host.height),
                    fill = fill,
                    tint = tint,
                    title = name,
                    weekText = weekText,
                    periodText = periodText,
                    location = ci.course.room.orEmpty(),
                    teacher = ci.course.teacher.orEmpty(),
                    canEdit = ci.manualId != null || ci.eventId != null,
                    note = noteState.value,
                    onNoteChange = { text ->
                        noteState.value = text
                        when {
                            ci.eventId != null -> {
                                ScheduleEventStore.byId(ci.eventId!!)?.let { e ->
                                    ScheduleEventStore.upsert(e.copy(note = text))
                                }
                            }
                            ci.manualId != null -> ManualCourseStore.setNote(name, ci.manualId, text)
                            else -> ManualCourseStore.setNote(name, null, text)
                        }
                    },
                    onEdit = {
                        hideCourseDetailOverlay(animated = false)
                        // 等当前触摸事件完全结束再升起编辑页，否则同一次 tap 的 UP
                        // 会落到新页面的周次网格上造成误选（第 130 轮实机复现）
                        view?.post {
                            ManualCourseNav.pendingEditId = ci.manualId
                            ManualCourseNav.pendingEventId = ci.eventId
                            showManualCourseEditor()
                        }
                    },
                    onAdd = {
                        hideCourseDetailOverlay(animated = false)
                        view?.post { showManualCourseEditor() }
                    },
                    onDismiss = { hideCourseDetailOverlay() },
                    anchorRadiusDp = anchorRadiusDp,
                )
            }
        }
        val lp = android.view.ViewGroup.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
        )
        host.addView(backdropLayer, lp)
        host.addView(scrim, lp)
        host.addView(overlay, lp)
        courseDetailOverlay = overlay
        manualCourseBack.isEnabled = true
        // 文档 §3.4 启动延迟：open() 前留两帧给测量 / 快照 / 首帧落定。
        // 首帧只有源卡位图 + 清晰课表（progress=0, blur=0, scrim=0），
        // 再从这一帧起跑单一时钟，杜绝点击瞬间整页闪一下。
        host.post {
            host.post {
                // 第 177 轮：两帧内 Activity 可能已经重建（旋转 / 系统回收），
                // 这时 startCourseDetailClock 里的 resources 访问会抛 IllegalStateException
                if (isAdded && courseDetailOverlay === overlay && !courseDetailClosing) {
                    startCourseDetailClock(overlay, progress, toOpen = true)
                }
            }
        }
    }

    /**
     * 课程详情唯一时钟（文档 §3.4 ExpandClock）：
     * 一条线性 ValueAnimator 同时驱动卡片形变、背景模糊快照、压暗遮罩与源卡恢复，
     * 缓动在绘制期按 Nexio 曲线施加；打断时从当前进度续播，绝不跳帧。
     */
    private fun startCourseDetailClock(
        overlay: android.view.View,
        progress: androidx.compose.runtime.MutableState<Float>,
        toOpen: Boolean,
    ) {
        courseDetailAnim?.cancel()
        val from = progress.value
        val target = if (toOpen) 1f else 0f
        val span = kotlin.math.abs(target - from)
        val motion = com.lanhang.miuix.ui.miuix.NexioMotion
        // 第 173 轮：展开 540ms / 收起 320ms（Nexio MORPH_OPEN_MILLIS / MORPH_EXIT_MILLIS）；
        // 打断时按剩余行程等比缩短
        val baseMs = if (toOpen) motion.COURSE_MORPH_OPEN_MS else motion.COURSE_MORPH_CLOSE_MS
        val duration = (baseMs * span).toLong().coerceAtLeast(60L)
        val anim = android.animation.ValueAnimator.ofFloat(from, target)
        anim.duration = duration
        anim.interpolator = android.view.animation.Interpolator { it }
        anim.addUpdateListener { a ->
            val t = a.animatedValue as Float
            progress.value = t
            val base = courseDetailCloseBase?.value ?: CourseDetailCloseBase(1f, 1f, 1f)
            // 背景模糊半径 / 缩放 / 压暗与卡片几何共用同一条进度：
            // 展开 QuartOut、收起 CubicOut，杜绝「卡片还悬着、背景先亮了」的割裂感
            applyCourseDetailBackdrop(
                courseDetailBackdropProgress(t, closing = !toOpen, base = base)
            )
            if (!toOpen) {
                // 仅在卡片几何落回源矩形 7% 以内才恢复源卡，与浮层同色交接
                val p = courseDetailCardProgress(t, closing = true, base = base)
                if (p <= COURSE_DETAIL_HANDOFF) {
                    courseDetailAnchor?.visibility = View.VISIBLE
                    // 此时半径已经回落到 1dp 上下、缩放也基本复位，把快照层摘掉，
                    // 否则刚恢复的源卡会被这张静态快照盖住（低速机上会看到「卡片晚一拍出现」）
                    courseDetailBackdropLayer?.alpha = 0f
                }
            }
        }
        anim.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                if (courseDetailOverlay !== overlay) return
                // 只认「当前这条时钟」：被新时钟 cancel 掉的旧动画器不许再动背景
                if (animation !== courseDetailAnim) return
                // `cancel()` 同样会回调 onAnimationEnd。展开还没播完就点空白收起时，
                // 上一条（展开）动画器被 cancel，如果不判「是否真的走到终点」，
                // 这里会把背景瞬间拉到满糊一帧，再被收起时钟拉回去 —— 表现为「闪一下」。
                val reached = if (toOpen) progress.value >= 1f else progress.value <= 0f
                if (toOpen) {
                    if (reached) applyCourseDetailBackdrop(1f)
                } else if (reached) {
                    cleanupCourseDetailOverlay(overlay)
                }
            }
        })
        courseDetailAnim = anim
        anim.start()
    }

    /**
     * 第 173 轮：背景逐帧状态，口径与 Nexio 一致。
     *
     * - API 31+：`courseDetailBackdropImage` 的 RenderEffect 模糊半径 = 16dp × bg
     *   （Nexio 是 `BlurEffect(null, blurDp.toPx(), blurDp.toPx(), TileMode.Clamp)`），
     *   同一进度再叠一层整体缩放 1 → 0.96；
     * - 低版本：只能给整张预糊快照做 alpha 渐入；
     * - 压暗遮罩两条路径共用。
     */
    private fun applyCourseDetailBackdrop(bg: Float) {
        val motion = com.lanhang.miuix.ui.miuix.NexioMotion
        courseDetailScrim?.alpha = motion.COURSE_SCRIM_MAX * bg
        val image = courseDetailBackdropImage
        if (image != null && android.os.Build.VERSION.SDK_INT >= 31) {
            val radius = motion.COURSE_BLUR_DP * resources.displayMetrics.density * bg
            image.setRenderEffect(
                if (radius > 0.05f) {
                    android.graphics.RenderEffect.createBlurEffect(
                        radius, radius, android.graphics.Shader.TileMode.CLAMP
                    )
                } else {
                    null
                }
            )
            val scale = 1f - (1f - motion.COURSE_BACKDROP_SCALE) * bg
            image.scaleX = scale
            image.scaleY = scale
        } else {
            courseDetailBackdropLayer?.alpha = bg
        }
    }

    /**
     * 第 176 轮：详情背景的**复用**快照。
     *
     * 与 [captureSnapshot] 的区别只有两点：位图按尺寸复用（避免每次打开新分配 13MB），
     * 以及复用前先用页面底色擦一遍（同尺寸复用时不能残留上一屏的像素）。
     * 绘制内容与 [captureSnapshot] 完全一致，都是 `host.draw`。
     */
    private fun captureBackdropSnapshot(host: View): android.graphics.Bitmap? {
        val w = host.width
        val h = host.height
        if (w <= 0 || h <= 0) return null
        return try {
            val cached = courseDetailBackdropBuffer
            val bmp = if (cached != null && !cached.isRecycled &&
                cached.width == w && cached.height == h
            ) {
                cached
            } else {
                android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                    .also { courseDetailBackdropBuffer = it }
            }
            val canvas = android.graphics.Canvas(bmp)
            canvas.drawColor(
                androidx.core.content.ContextCompat.getColor(requireContext(), R.color.page_bg)
            )
            host.draw(canvas)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * API 31 以下的退路：一次性截取课表并模糊成静态快照（0.5 降采样 + BlurMaskFilter），
     * 动画全程只改这张快照的 alpha。高版本走 [captureBackdropSnapshot] + RenderEffect。
     */
    private fun captureBlurredSchedule(host: View): android.graphics.Bitmap? {
        val w = host.width
        val h = host.height
        if (w <= 0 || h <= 0) return null
        return runCatching {
            val scale = 0.5f
            val pad = 24
            val ow = (w * scale).toInt().coerceAtLeast(1)
            val oh = (h * scale).toInt().coerceAtLeast(1)
            // 采样位图四周多留 pad 像素：BlurMaskFilter 在源边界外采样会得到透明，
            // 直接按屏宽画会让四条边半透明、露出底层清晰课表并叠上黑遮罩，形成「异常压暗闪动」
            val small = android.graphics.Bitmap.createBitmap(
                ow + pad * 2, oh + pad * 2, android.graphics.Bitmap.Config.ARGB_8888
            )
            val c = android.graphics.Canvas(small)
            c.translate(pad.toFloat(), pad.toFloat())
            c.scale(scale, scale)
            host.draw(c)
            val out = android.graphics.Bitmap.createBitmap(ow, oh, android.graphics.Bitmap.Config.ARGB_8888)
            val outCanvas = android.graphics.Canvas(out)
            outCanvas.drawColor(
                androidx.core.content.ContextCompat.getColor(requireContext(), R.color.page_bg)
            )
            val paint = android.graphics.Paint().apply {
                maskFilter = android.graphics.BlurMaskFilter(12f, android.graphics.BlurMaskFilter.Blur.NORMAL)
            }
            outCanvas.drawBitmap(small, -pad.toFloat(), -pad.toFloat(), paint)
            small.recycle()
            out
        }.getOrNull()
    }

    /** 截取被点课程块本身（含课程名），用于展开前段 / 收起末段的视觉承接 */
    private fun captureAnchorBitmap(anchor: View): android.graphics.Bitmap? {
        val w = anchor.width
        val h = anchor.height
        if (w <= 0 || h <= 0) return null
        return runCatching {
            // 3 倍超采样：源块放大到详情卡近 10 倍时，等效只放大约 3 倍，文字仍可读
            val scale = 3f
            val bmp = android.graphics.Bitmap.createBitmap(
                (w * scale).toInt(), (h * scale).toInt(), android.graphics.Bitmap.Config.ARGB_8888,
            )
            val c = android.graphics.Canvas(bmp)
            c.scale(scale, scale)
            anchor.draw(c)
            bmp
        }.getOrNull()
    }

    /** 退出形变结束后摘除浮层并恢复背景 */
    private fun cleanupCourseDetailOverlay(overlay: android.view.View) {
        // 先把字段摘空再 cancel：cancel() 会同步回调 onAnimationEnd，
        // 监听器里的 `animation===courseDetailAnim` 判据据此不再命中，避免清理过程自我递归
        val anim = courseDetailAnim
        courseDetailAnim = null
        anim?.cancel()
        (overlay.parent as? android.view.ViewGroup)?.removeView(overlay)
        courseDetailBackdropLayer?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        courseDetailScrim?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        courseDetailBackdropLayer = null
        // 注意：View.setRenderEffect 是 API 31 才有的方法，低版本调用会 NoSuchMethodError，
        // 所以这里不主动清 RenderEffect —— 图片层整棵被摘掉即可
        courseDetailBackdropImage = null
        courseDetailScrim = null
        if (courseDetailOverlay === overlay) courseDetailOverlay = null
        courseDetailProgress = null
        courseDetailClosingState = null
        courseDetailCloseBase = null
        courseDetailSrcRect = null
        courseDetailOpenSrcRect = null
        courseDetailClosing = false
        courseDetailAnchor?.visibility = View.VISIBLE
        courseDetailAnchor = null
        if (::swipeRefresh.isInitialized) swipeRefresh.translationX = 0f
        if (manualCourseOverlay == null) manualCourseBack.isEnabled = false
        // 第 154 轮：备注保存后回到列表视图时立刻刷新课程行下方的备注
        if (!showingGrid && ::daySections.isInitialized) view?.post { renderWeekView() }
    }

    /** 关闭课程详情浮层，返回是否真的关掉了（给返回键用）；收起走同一个时钟反向播放 */
    private fun hideCourseDetailOverlay(animated: Boolean = true, onEnd: (() -> Unit)? = null): Boolean {
        val overlay = courseDetailOverlay ?: return false
        if (!animated) {
            cleanupCourseDetailOverlay(overlay)
            onEnd?.invoke()
            return true
        }
        if (courseDetailClosing) return true
        courseDetailClosing = true
        val progress = courseDetailProgress
        if (progress == null) {
            cleanupCourseDetailOverlay(overlay)
            onEnd?.invoke()
        } else {
            // 文档 §3.4 liveSourceAnchor：收起瞬间按实时 anchor 回查落点；
            // 若切 Tab 导致 anchor 已重建/脱离窗口，回退到展开瞬间量到的合法源矩形，
            // 绝不把 (0,0,0,0) 送进形变造成「从左上角退出」
            val anchor = courseDetailAnchor
            val srcState = courseDetailSrcRect
            // 第 177 轮：detach 后 requireActivity() 会抛异常；这里只是量落点，取不到就退回展开时的源矩形
            val host = if (isAdded) {
                requireActivity().findViewById<android.view.ViewGroup>(android.R.id.content)
            } else null
            val live = if (anchor != null && host != null) courseDetailAnchorRect(anchor, host) else null
            if (srcState != null) {
                srcState.value = live ?: courseDetailOpenSrcRect ?: srcState.value
            }
            val t0 = progress.value
            courseDetailCloseBase?.value = CourseDetailCloseBase(
                t0, courseDetailOpenProgressX(t0), courseDetailOpenProgressY(t0),
            )
            courseDetailClosingState?.value = true
            startCourseDetailClock(overlay, progress, toOpen = false)
        }
        return true
    }

    // ==================== 网格视图 ====================

    private fun renderGrid() {
        /*
         * 第六十六轮第 2 条（用户：「工作圈内下滑一段距离后，返回课表页依旧会异常回弹一下」）。
         *
         * 只要在「切换 Tab 后的过渡窗口」里排一次版，用到的就一定是错的高度：顶栏还没停稳，
         * gridScroll 的高度正从上一页的值线性过渡到课表的值。先按中间值排一遍（屏幕上表现为
         * 被拉长），过渡结束再按最终值排一遍（表现为弹一下）。前几轮分别改过比较方向、改过
         * 采样时机，都绕不开这一点 —— 问题不在判据，而在于「窗口内根本不该排」。
         *
         * 现在把守卫提到 renderGrid() 最前面：窗口内任何调用（切 Tab、ensureContentNotEmpty、
         * 数据刷新……）一律不排，只把 gridRelayoutTask 推到窗口结束后统一排一次。
         */
        if (tabSettleUntil > android.os.SystemClock.uptimeMillis()) {
            /*
             * 第六十八轮：这个守卫不许再加「内容非空」之类的放行条件。
             *
             * 上一版写成 `&& contentFilled() > 0`，本意是别让首次进入白屏，结果恰好放走了
             * 唯一会出事的那条路径 —— 从别的页面切回来时，Fragment 的 view 可能刚 attach、
             * gridContent 还没挂上子 View，contentFilled() 返回 0，守卫放行，
             * 于是按「第一帧还没量完的高度」排了一整张网格：行高被算得极小，
             * 整张课表被挤压得又扁又密，等布局结算完再排一次才恢复正常 ——
             * 这正是用户反复反馈的「切回课表时被挤压到很扁又恢复」。
             *
             * 冷启动首次进入课表不经过 onTabSelected，tabSettleUntil 是 0，不会被拦，
             * 所以去掉放行条件不会造成白屏。
             */
            if (::gridScroll.isInitialized) {
                gridScroll.removeCallbacks(gridRelayoutTask)
                gridScroll.postDelayed(
                    gridRelayoutTask,
                    (tabSettleUntil - android.os.SystemClock.uptimeMillis()) + 40L,
                )
            }
            return
        }
        val container = requireView().findViewById<LinearLayout>(R.id.gridContent)
        container.removeAllViews()
        val data = dataForWeek(currentWeek)
        if (data == null) {
            // 以前这里直接 return：容器已经被清空，屏幕上就是一片空白，连句提示都没有
            android.util.Log.w(
                TAG,
                "renderGrid: 无数据 week=$currentWeek scheduleData=${scheduleData != null} weekKeys=${weekData.keys}"
            )
            container.addView(noDataHint())
            return
        }

        val ctx = requireContext()
        val density = resources.displayMetrics.density
        val s = style
        val today = LocalDate.now()
        val dayNames = resources.getStringArray(R.array.schedule_day_names)
        val monday = today.with(DayOfWeek.MONDAY)
        // 第五十六轮：优先用固化的学期基准日，刷新不会再把日期表头整体挪一周
        val weekMonday = termMonday?.plusWeeks((currentWeek - 1).toLong())
            ?: monday.plusWeeks((currentWeek - actualCurrentWeek).toLong())

        // 每天：收集并合并连续节次的同一课程（跨节大块）
        val dayCourses = Array(7) { d -> mergeCourses(getCoursesForDay(data, d, currentWeek)) }
        val maxPeriod = dayCourses.maxOf { list -> list.maxOfOrNull { it.periodEnd } ?: 0 }
        if (maxPeriod == 0) {
            container.addView(TextView(ctx).apply {
                text = getString(R.string.schedule_week_no_course)
                setTextColor(s.onBackgroundVariant)
                gravity = Gravity.CENTER
                setPadding(0, 64, 0, 0)
            })
            return
        }

        // ===== 自适应行列（用户 2026-10-28）：空行/空列自动隐藏，剩余行列重新分配空间 =====
        //
        // 以前「一律画满 11 节」，只要后半段没课下半屏就是空气；周末没课也照样占 2 列。
        // 现在只画「真的被课程覆盖到的节次」与「真的有课的星期」，行高/列宽按数量反推：
        //   rowOrder：节次（升序）。连堂块覆盖到的节次全部在内，所以块仍然连续；
        //   colOrder：星期（升序）。
        // 切周动画（三张位图跟手）拍的是「整个内容层」，而行列自适应只改内部排布、
        // 不改内容层尺寸，所以泳道动画的位图尺寸假设不受影响。
        //
        // 2026-10-29 用户要求（改自「只画有课的行列」）：至少要保证**表头完整**——
        //   节次行至少画满 1~10 节（即使某节没课），星期列至少画满周一~周五（即使某天没课）；
        //   只有第 11/12 节、周六/周日真的有课时才追加进来，再重新分配行高/列宽。
        // 于是「上半学期没早八」「周末没课」不再凭空砍掉整行/整列导致表头缺失，
        // 真的排到 11/12 节、真的排到周末课，才把它们画出来。
        val rowOrder = (1..PeriodClock.count).filter { p ->
            p <= 10 || dayCourses.any { list -> list.any { ci -> ci.periodStart <= p && p <= ci.periodEnd } }
        }
        val colOrder = (0 until 7).filter { d -> d < 5 || dayCourses[d].isNotEmpty() }
        val rowCount = rowOrder.size
        val colCount = colOrder.size
        if (rowCount == 0 || colCount == 0) {
            container.addView(TextView(ctx).apply {
                text = getString(R.string.schedule_week_no_course)
                setTextColor(s.onBackgroundVariant)
                gravity = Gravity.CENTER
                setPadding(0, 64, 0, 0)
            })
            return
        }
        val rowIdx = IntArray(PeriodClock.count + 2) { -1 }.also { m ->
            rowOrder.forEachIndexed { i, p -> if (p in m.indices) m[p] = i }
        }
        val colIdx = IntArray(7) { -1 }.also { m -> colOrder.forEachIndexed { i, d -> m[d] = i } }
        fun rowIndexOf(p: Int): Int = if (p in 1..PeriodClock.count) rowIdx[p] else -1
        fun colIndexOf(d: Int): Int = if (d in 0..6) colIdx[d] else -1

        // 尺寸
        //
        // 2026-10-24 用户要求「尽量能在一个屏幕范围内容纳」：行高不再写死 56dp，
        // 而是用网格滚动区的实际高度反推（11 节 + 10 个间隙 + 2 个休息带 + 表头），
        // 并夹在 32~56dp 之间——高屏一屏装完，矮屏才允许滑动。
        // 2026-10-25 十次改版（用户：节次没到屏幕最左端、右侧出现裁切）：
        // 宽度不再用「屏幕宽 - 常量」估算，直接量 contentGrid 的**内宽**。
        // 之前少减了面板左右 padding，colW 偏大 12dp，最后一列被父容器裁掉。
        // 午休/晚休的位置（键必须与下面 breaksAfter 一致）
        val breakPeriods = listOf(4, 8)
        // 只有「上方有可见行、下方也有可见行」的休息带才画，否则就是一个孤立胶囊
        val visibleBreaks = breakPeriods.filter { k -> rowOrder.any { it <= k } && rowOrder.any { it > k } }
        val gapH = dp(5)    // 第五十九轮：对齐参考截图的块间留白（原来 3dp 太挤）
        val availW = contentGrid.let { it.width - it.paddingLeft - it.paddingRight }
            .takeIf { it > 0 }
            ?: (resources.displayMetrics.widthPixels - dp(2 * 2 + 2 * 4))
        val bandH = dp(18)
        val headerRowH = dp(46)
        val panelPad = dp(9)    // 面板上下内边距（3dp×2）+ 表头下方 2px 的真实预留
        /*
         * 第六十八轮第 3 版（参考 NexioSchedule 的做法）。
         *
         * 那边的课表几何是**预先算好再传进去**的（ScheduleGridGeometry），绘制时绝不回头去问容器
         * 此刻多高；我们这里反过来，每次都现读 gridScroll.height —— 于是在 Tab 过渡的那一帧读到
         * 810px 这种中间值，就排出一张扁课表。
         *
         * 现在改成同一个思路：可用高度只认 stableAvailH，它由「尺寸静止 320ms 后」才更新，
         * 过渡期的中间值根本进不来。stableAvailH 还没建立时（冷启动首帧）直接不画，
         * 由 gridRelayoutTask 在 80ms 后用真实高度补上，不会出现扁课表。
         */
        val availH = stableAvailH
        if (availH <= 0) {
            if (!gridRelayoutPending) {
                gridRelayoutPending = true
                gridScroll.postDelayed({
                    gridRelayoutPending = false
                    if (isAdded && view != null) renderAll()
                }, 80L)
            }
            return
        }

        val usable = availH - panelPad - headerRowH - bandH * visibleBreaks.size -
            gapH * (rowCount - 1).coerceAtLeast(0)
        // 行高上限随屏幕放大（平板可用高度更多，卡在 96dp 会留一大片空白）。
        // 160dp 只是极端保护（竖着看 4:3 平板别把每行撑成一块广场），正常平板上
        // usable/11 就已经小于它，所以课表会真正铺满到 tab 栏。
        // 2026-11-01 第五十七轮（用户第 5 条：「如果设置的课程时间超出课表界限，
        // 课表应重新计算合适的大小并自适应显示在一个屏幕内」）：
        // 以前行高有 32dp 下限，一旦课程排到 11/12 节（或自定义时间跨到 22:30），
        // 12 行 × 32dp + 间隙 + 两条休息带就顶出一屏，网格被迫变成可滚动。
        // 现在下限降到 12dp：极端情况下整体缩小也要保证「整周一眼看完」，
        // 字号那套逐档收敛（节次 17→11sp、时间 11→7sp）会跟着一起降，不会糊成一团。
        val rowH = (usable / rowCount).coerceIn(dp(12), (dp(160) * textScale).toInt())

        // ===== 宽度自适应（2026-10-27 第二十轮用户反馈：窄屏上「最左侧的时间被挡住」）=====
        // 以前的写法是「时间列固定 44dp + 列宽夹到至少 30dp」，窄屏里两者一起把总宽顶出容器，
        // 左边的节次时间就被裁掉。现在改成「先量字宽、再用剩下的宽度分 7 列」：
        //   1. 间隙窄屏收窄（4dp → 3dp → 2dp）；
        //   2. 时间列宽度 = 「08:45」在当前字号下的实际宽度 + 内边距（不再写死 44dp）；
        //   3. 列宽永远等于「剩下的宽度 / 7」，不给下限，靠字号自适应保证可读。
        val scaledDensity = resources.displayMetrics.scaledDensity
        val measure = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        fun textPx(text: String, sizeSp: Float): Float {
            measure.textSize = sizeSp * scaledDensity
            return measure.measureText(text)
        }
        fun fontH(sizeSp: Float): Float {
            measure.textSize = sizeSp * scaledDensity
            val fm = measure.fontMetrics
            return fm.descent - fm.ascent
        }
        // 第五十九轮：参考截图里课块之间有明显留白，列间隙整体加宽一档
        val gapW = when {
            availW < dp(300) -> dp(3)
            availW < dp(340) -> dp(4)
            else -> dp(6)
        }
        // 一格要塞「节次号 + 起 + 止」三行字。矮屏 rowH 只有 32dp，三行放不下就会被裁掉
        // （用户反馈的「最左侧的时间被挡住」就是这个）。这里按实际字高挑一档能放下的组合：
        // 三行 → 「节次号 + 起始时间」两行 → 只有节次号，永远不会裁字。
        // 2026-10-31 第五十六轮：候选档从「13/12/11」扩到最大 17sp，时间列最大 11sp。
        // 下面是「从大往小试、第一个放得下的就用」，所以行高越大字号自动越大；
        // 矮屏仍会一路降到 11sp / 7sp —— 窄屏行为不变，大屏不再一律小字。
        val numSizeCandidates = floatArrayOf(17f, 16f, 15f, 14f, 13f, 12f, 11f).map { ts(it) }.toFloatArray()
        val timeSizeCandidates = floatArrayOf(11f, 10.5f, 10f, 9f, 8f, 7.5f, 7f).map { ts(it) }.toFloatArray()
        var numSize = numSizeCandidates.last()
        var timeSize = timeSizeCandidates.last()
        var timeLines = 0
        loopPick@ for (ls in intArrayOf(2, 1, 0)) {
            for (ns in numSizeCandidates) {
                for (cand in timeSizeCandidates) {
                    val need = fontH(ns) + (if (ls > 0) ls * fontH(cand) else 0f) + dp(2)
                    if (need <= rowH) {
                        numSize = ns
                        timeSize = cand
                        timeLines = ls
                        break@loopPick
                    }
                }
            }
        }
        // 2026-11-03 第五十九轮补（用户：「08:45 中的 5 显示不全」）：
        // 以前 timeW 固定按 8sp 量，可行高够大时实际选中的时间字号会到 11sp，
        // 于是「08:45」比格子宽出三分之一，被 setSingleLine 从右边直接裁掉。
        // 现在先定字号档位、再按**真实字号**量时间列宽度，最右边那个数字不会再缺角。
        val timeW = (textPx("08:45", timeSize) + dp(6)).toInt()
            .coerceIn(dp(26), dp(64))
        val colW = ((availW - timeW - gapW * colCount - dp(1)) / colCount.toFloat()).toInt()
            .coerceAtLeast(dp(20))
        gridAxisW = timeW + gapW // 切周时要把这一列钉住
        val breaksAfter = mapOf(
            4 to getString(R.string.schedule_break_noon),
            8 to getString(R.string.schedule_break_evening)
        )
        // 可见行序号 i 上方叠了几个休息带
        fun bandsAbove(i: Int): Int = visibleBreaks.count { k -> k < rowOrder[i] }
        fun yOfRow(i: Int): Int = i * (rowH + gapH) + bandsAbove(i) * bandH

        // ===== 分钟轴 -> 像素（2026-10-30 用户第 4 条）=====
        // 「自定义时间」的课不是整节对齐的：08:20-09:10 这种要落在两节之间。
        // 这里用每个可见节次的「起 -> 顶边 / 止 -> 底边」当锚点做分段线性插值，
        // 于是块的高度天然等于「课上时长 / 课表时长」的比例，休息带也一并算进去。
        val minuteAnchors = ArrayList<Pair<Int, Int>>(rowOrder.size * 2)
        for (i2 in rowOrder.indices) {
            val p2 = rowOrder[i2]
            minuteAnchors.add(PeriodClock.startMinute(p2) to yOfRow(i2))
            minuteAnchors.add(PeriodClock.endMinute(p2) to (yOfRow(i2) + rowH))
        }
        fun yOfMinute(m: Int): Int {
            if (minuteAnchors.isEmpty()) return 0
            if (m <= minuteAnchors.first().first) return minuteAnchors.first().second
            for (k in 0 until minuteAnchors.size - 1) {
                val (m0, y0) = minuteAnchors[k]
                val (m1, y1) = minuteAnchors[k + 1]
                if (m in m0..m1) {
                    return if (m1 <= m0) y0
                    else (y0 + (m - m0).toFloat() / (m1 - m0) * (y1 - y0)).toInt()
                }
            }
            return minuteAnchors.last().second
        }

        /** 一个课块的纵向位置与高度：开了自定义时间按分钟比例，否则按节次对齐 */
        fun blockRect(ci: CourseItem): Pair<Int, Int> {
            if (ci.byClock) {
                val top = yOfMinute(ci.startMinute)
                val bottom = yOfMinute(ci.endMinute).coerceAtLeast(top + dp(20))
                return top to (bottom - top)
            }
            val sIdx = rowIndexOf(ci.periodStart).coerceAtLeast(0)
            val eIdx = rowIndexOf(ci.periodEnd).let { if (it >= 0) it else sIdx }
            return yOfRow(sIdx) to ((eIdx - sIdx + 1) * (rowH + gapH) - gapH)
        }

        // ===== 表头行：左占位 + 7 天头（小爱风格：无底色，星期+日期） =====
        val headerRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        headerRow.addView(View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(timeW + gapW, headerRowH)
        })
        for (ci2 in colOrder.indices) {
            val d = colOrder[ci2]
            val date = weekMonday.plusDays(d.toLong())
            val isToday = date == today
            val head = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(colW, headerRowH).apply {
                    if (ci2 < colCount - 1) marginEnd = gapW
                }
                if (isToday) {
                    background = s.rounded(density, 10f, s.accentFill)
                }
            }
            // 表头字号同样跟着列宽走（第五十六轮）：窄列 11sp 起步，宽列自动放大
            val headSp = (colW.toFloat() / scaledDensity / 3.0f).coerceIn(ts(11f), ts(16f))
            val dateSp = (headSp * 0.7f).coerceAtLeast(ts(8f))
            head.addView(TextView(ctx).apply {
                text = dayNames[d]
                textSize = headSp
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(if (isToday) s.onAccentFill else s.onBackground)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })
            head.addView(TextView(ctx).apply {
                text = String.format("%d/%d", date.monthValue, date.dayOfMonth)
                textSize = dateSp
                setTextColor(if (isToday) s.onAccentFill else s.onBackgroundVariant)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })
            headerRow.addView(head)
        }
        container.addView(headerRow)
        courseHeaderRow = headerRow
        container.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(2)) })

        // ===== 主体：左时间列 + 块区 =====
        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // 左侧节次列（小爱风格：节次号 + 起止时间，无底色）
        val timeCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(timeW + gapW, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        // （字号档位的挑选已上移到 timeW 计算之前：时间列宽度要按真实字号来量）
        for (p in rowOrder) {
            val cell = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(timeW, rowH).apply {
                    // 第六十二轮：最后一行不再带尾部间隙 —— 块区高度按「行数 × 行高」
                    // 收尾，这多出来的一个 gapH 会把第 10 节顶出可视区被 ScrollView 裁掉。
                    if (p != rowOrder.last()) bottomMargin = gapH
                }
            }
            cell.addView(TextView(ctx).apply {
                text = "$p"
                textSize = numSize
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(s.onBackground)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setSingleLine(true)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })
            val times = PeriodClock.rangeText(p, p).split("-")
            times.take(timeLines).forEach { t ->
                cell.addView(TextView(ctx).apply {
                    text = t
                    textSize = timeSize
                    setTextColor(s.onBackgroundVariant)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setSingleLine(true)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                })
            }
            timeCol.addView(cell)
            // 午休/晚休：时间列只留同高占位（文案统一由块区的全宽胶囊显示，
            // 否则「午休」会在时间列和胶囊里各出现一次）
            breaksAfter[p]?.let {
                timeCol.addView(View(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(timeW + gapW, bandH)
                })
            }
        }
        body.addView(timeCol)

        // 课程块区（FrameLayout 绝对定位）
        // 第六十二轮：原来这里多加了一个 gapH（最后一行下方的空隙），
            // 导致整块内容比可用高度高出一个间隙，最后一行被裁。
            val gridH = yOfRow(rowCount - 1) + rowH
        // 第六十六轮第 1 条：课程列的总宽度，外层裁剪盒与块区共用
        val colTotalW = colCount * colW + (colCount - 1) * gapW
        val blockArea = FrameLayout(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(colTotalW, gridH)
        }

        // 横向网格线（有休息带的行不画）
        for (i in 0 until rowCount - 1) {
            if (visibleBreaks.contains(rowOrder[i])) continue
            val divider = View(ctx)
            divider.setBackgroundColor(s.divider)
            divider.alpha = 0.5f
            val dlp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(1))
            dlp.topMargin = yOfRow(i) + rowH + gapH / 2
            blockArea.addView(divider, dlp)
        }

        // 纵向网格线：参照 NexioSchedule 主课表 —— **不画**。
        // 以前每列都有一条 1px 竖线，整块看起来像 Excel 表格，满屏线条抢课程块的视觉重心；
        // 去掉后课程胶囊成为唯一主体，页面底色（page_bg）直接透出来，观感轻盈很多。
        // 横向线保留但压得很淡（见上），仍然能看出「第几节」的节奏。

        // 午休/晚休分隔带
        for ((k, label) in breaksAfter) {
            if (!visibleBreaks.contains(k)) continue
            // 2026-10-25 用户要求：午休/晚休不要叠一层灰底（看着像阴影），正常显示文字即可
            val band = TextView(ctx).apply {
                text = label
                textSize = ts(10f)
                setTextColor(s.onBackgroundVariant)
                alpha = 0.7f
                gravity = Gravity.CENTER
            }
            val blp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, bandH)
            // 休息带落在「k 之后第一个可见行」的上方；k 本身可能因为没课被隐藏
            val firstBelow = rowOrder.indexOfFirst { it > k }
            blp.topMargin = if (firstBelow >= 0) yOfRow(firstBelow) - bandH else 0
            blockArea.addView(band, blp)
        }

        // 课程块（2026-10-30 用户第 2 条：叠加不再分栏）
        //
        // 旧做法：同一时段有多门课 → 横向劈成两/多栏并排，每栏宽 = (colW-gapW)/lanes。
        // 用户明确否掉：「课程叠加时，应在右下角显示一个与课程颜色对应的点，双击这节课程之后
        // 翻转这节课程，显示出与这节课程叠加的课程，而不是分两列展示课程」。
        //
        // 新做法：先按**真实绘制几何**（[blockRect] 的 top/height）把当天课程分成「纵向连通」组
        // （[overlapGroups]），每一组只画**一个**块，块占满整列；组里不止一门课时，右下角画一个
        // **该课颜色**的小圆点作为「这里叠着课」的标记，双击在组内的几门课之间循环翻转
        // （文字 / 底色 / 圆点颜色 / 块的位置与高度一起换），单击仍然是看详情。
        //
        // 第 169 轮：以前用 `periodStart <= currentEnd`（节次编号）判重叠，带自定义时间的手工课
        // 和日程走分钟轴定位，节次号与实际画面完全错位 —— 点画在不相干的卡上、真正压在一起的
        // 两张卡却没有点。改成按像素区间判交叠后，节次课 / 自定义时间课 / 日程三种来源一视同仁。
        for (d0 in 0 until 7) {
            // 按实际顶边排序，保证组内顺序与画面从上到下一致
            val dayBlocks = dayCourses[d0].sortedWith(
                compareBy<CourseItem> { blockRect(it).first }.thenBy { it.periodStart }
            )
            val dayRects = dayBlocks.map { blockRect(it) }
            for (group in overlapGroups(dayRects)) {
                // 翻转记忆：同一周同一组刷新后仍停在用户翻到的那一门上。
                // 用课程身份（手动课 id / 日程 id / 课名@节次）而不是组内序号做键，增删课程后不错位。
                val groupKey = "$d0|" + group.sorted().joinToString("/") { idx ->
                    val ci = dayBlocks[idx]
                    ci.manualId?.let { "m:$it" }
                        ?: ci.eventId?.let { "e:$it" }
                        ?: "c:${ci.course.name}@${ci.periodStart}"
                }
                var flipIdx = (overlapFlip[groupKey] ?: 0).coerceIn(0, group.size - 1)
                // 参考截图的观感：整块浅色胶囊 + 同色系深字，块内居中，不加色条
                // 窄屏列宽只有 20~30dp，字号再按老值就会把课名挤成竖排；这里一并按列宽降档
                // 2026-10-31 第五十六轮（用户：「课表中文字要根据屏幕分辨率自动变大或变小，
                // 不应该固定在一个大小」）：以前只有 7.5 / 8.5 / 9.5 三档死值，
                // 格子再宽再高也停在 9.5sp，高分屏上课名小到几乎看不清。
                // 现在按「格子实际像素尺寸」连续换算：
                //   宽度按「一行排 4.2 个字」、高度按「块内要塞 3.2 行」
                //   （课名最多 2 行 + 房间号 1 行），取较小值后夹在 7.5~19sp。
                val nameSize = run {
                    val availWSp = (colW - dp(6)).toFloat() / scaledDensity
                    val availHSp = (rowH - dp(10)).toFloat() / scaledDensity
                    // 2026-11-01 第五十八轮（用户第 1 条：「没有铺满整个课程格子」）：
                    // 旧值 4.2 是「一行排 4.2 个字」，等于给四个汉字留了 5% 余量 ——
                    // 文字只占格子宽度九成半，左右各空一条缝，看着就是没铺满。
                    // 改成 4.0：四个汉字正好等于可用宽度，横向顶到格子两侧。
                    //
                    // 2026-11-01 第五十八轮补（用户：「你只是将字平铺了，但是字号并没有变大，
                    // 要将平铺开的文字一并放大」）：只改行距确实只是把行拉开，字号一点没动。
                    // 这里把基准抬上去 —— 宽度按「一行排 3.5 个字」（4 个字仍然放得下，
                    // 但不再给那么多富余）、高度按「块内 2.9 行」，上下限从 7.5~19 放到 8~24，
                    // 高分屏上大格子能真正吃到 24sp。
                    minOf(availWSp / 3.5f, availHSp / 2.9f).coerceIn(ts(8f), ts(24f))
                }
                // 外层 FrameLayout：底色胶囊 + 内容 + 右下角色点
                val block = FrameLayout(ctx)
                val blockInner = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    // 2026-11-03 第五十九轮补（用户：「不要左对齐，居中对齐」）：
                    // 课名、地点、教师三行一律水平居中，整块内容在块内水平居中。
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    setPadding(dp(5), dp(4), dp(5), dp(4))
                }
                block.addView(blockInner, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
                ))
                // 右下角色点 = 「这一格叠着好几门课」的标记；不叠的块不画点
                val dot = View(ctx)
                if (group.size > 1) {
                    block.addView(dot, FrameLayout.LayoutParams(dp(6), dp(6)).apply {
                        gravity = Gravity.BOTTOM or Gravity.END
                        rightMargin = dp(5)
                        bottomMargin = dp(4)
                    })
                }
                // 2026-11-01 第五十七轮（用户第 1 条：「课程文字设为四字一行，超过自动换行，
                // 如果有课程的名字过于长导致无法正确显示（比如超出课程边界），则显示省略」）：
                // 以前是 MATCH_PARENT 铺满整格，字数多了会把关键字挤到很窄的一行里、
                // 或者干脆撑出块边界。现在把名字框收成「正好 4 个字」宽并居中 ——
                // 4 字以内一行放下，超过的自动折行；行数由块高决定，再放不下就省略。
                val nameView = TextView(ctx).apply {
                    textSize = nameSize
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    // 第五十九轮补（用户：「居中对齐」）：课名水平居中
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    maxLines = if (rowH < dp(40)) 4 else 8
                    // 高度改成 wrap_content：以前是 weight=1f 撑满剩余空间，
                    // 配合居中的 gravity 就把文字压在块中央了。
                    layoutParams = LinearLayout.LayoutParams(
                        (textPx("国国国国", nameSize).toInt() + dp(3)).coerceAtMost(colW - dp(2)),
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    )
                }
                blockInner.addView(nameView)
                // 2026-11-03 第五十九轮补（用户：「置底居中展示教室名与教师名」）：
                // 课名贴顶、地点+教师贴底，中间放 weight=1f 的空占位把两边顶开。
                // 块高不够的极端情况由 render() 里的字号收敛兜住（先降字号再谈布局），
                // 所以这里不会再出现「教师行被顶出块底」。
                //
                // 第 155 轮：备注就放在这段空白的**正中间**（用户截图圈出的位置：
                // 课名之下、地点/教师之上），上下各一个等权占位把它夹在中央。
                // 备注为空时 noteView 置 GONE，两个占位均分，块内几何与以前一模一样。
                blockInner.addView(View(ctx), LinearLayout.LayoutParams(1, 0, 1f))
                val noteView = TextView(ctx).apply {
                    textSize = nameSize - ts(2f)
                    alpha = 0.72f
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    // 块内只放一行摘要（详情里能看全文）：多行会把课名挤成省略号
                    maxLines = 1
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }
                blockInner.addView(noteView)
                blockInner.addView(View(ctx), LinearLayout.LayoutParams(1, 0, 1f))
                // 地点行：直接显示教室名（用户：「不要用at」）
                val roomView = TextView(ctx).apply {
                    textSize = nameSize - ts(1f)
                    alpha = 0.8f
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    maxLines = 2
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }
                blockInner.addView(roomView)
                // 2026-11-03 第五十九轮：参考截图的块内是「课名 / @地点 / 教师」三行，
                // 教师单独一行、同样弱化（alpha 0.8），跟在地点后面贴底。
                val teacherView = TextView(ctx).apply {
                    textSize = nameSize - ts(1f)
                    alpha = 0.8f
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    maxLines = 1
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }
                blockInner.addView(teacherView)

                // 块的尺寸先按「组里第一门课」摆好，翻转时整体换成当前那门课的几何
                val (firstTop, firstH) = blockRect(dayBlocks[group[0]])
                val lp = FrameLayout.LayoutParams(colW, firstH)
                lp.leftMargin = colIndexOf(d0).coerceAtLeast(0) * (colW + gapW)
                lp.topMargin = firstTop

                // 把「组内第 i 门课」画到这个块上
                fun render(index: Int) {
                    val ci = dayBlocks[group[index]]
                    val color = courseColor(ci.course.name ?: "?")
                    val tint = style.onCourseTint(color)
                    // 第五十九轮：参考截图的块圆角更大（约 14dp），10dp 看着偏方
                    block.background = s.rounded(density, 14f, style.courseFill(color))
                    val nameText = ci.course.name ?: ""
                    val room = ci.course.room ?: ""
                    val teacher = ci.course.teacher ?: ""
                    // 第 155 轮：块内备注与「课程详情 / 课程列表」共用同一个取数口径，
                    // 手工课、日程、按课名兜底三路都能对上；翻转叠加课时随 render() 一起换。
                    val note = courseNoteOf(ci)
                    // 块的几何先算出来：下面的字号收敛要用到块高 h
                    val (top, h) = blockRect(ci)
                    val limit = (colW - dp(12)).toFloat()
                    // 课名长的自动降字号：从基准档往下试到这一行放得下（不低于 7sp），
                    // 短名（如「体育」）吃满基准档，大屏上能到 19sp。
                    var fitNameSize = nameSize
                    // 2026-11-01 第五十八轮补（用户：「字号并没有变大」）：
                    // 旧条件量的是**整串课名**的宽度，于是「焊接技术与工程导论」这种 10 字长名
                    // 会被一路压到 7sp —— 明明它是折成好几行显示的，根本不需要整串塞进一行。
                    // 结果就是长课名的字比短课名小一大截。现在只保证「一行放得下 4 个字」，
                    // 总长度交给折行处理，长名短名字号一致。
                    while (fitNameSize > ts(8f) && textPx("国国国国", fitNameSize) > limit) {
                        fitNameSize -= 0.5f
                    }
                    // 房间号同样要收敛：字号大起来后「综合楼中305」会被折成两行，很难看
                    var fitRoomSize = (fitNameSize - ts(1f)).coerceAtLeast(ts(6f))
                    while (fitRoomSize > ts(6f) && room.isNotEmpty() && textPx(room, fitRoomSize) > limit) {
                        fitRoomSize -= 0.5f
                    }
                    // 2026-11-03 第五十九轮补（用户：「第十节课被截断了」）：
                    // 只跨 2 个节次的块（第 9-10 节实测 231px）装不下
                    // 「课名 2 行 + 地点 1 行 + 教师 1 行 + 上下内边距」，
                    // 超出的部分被 FrameLayout 直接裁掉 —— 截图上教师名整行消失、地点只剩半行。
                    // 这里按块高逐档回落字号，直到三行确实塞得下为止（下限 7sp）。
                    run {
                        val padV = dp(10)
                        var guard = 0
                        while (fitNameSize > ts(7f) && guard < 80) {
                            guard++
                            val nameLines = kotlin.math.ceil(textPx(nameText, fitNameSize) / limit)
                                .toInt().coerceIn(1, 8)
                            val sub = (fitNameSize - ts(1f)).coerceAtLeast(ts(6f))
                            val roomH = if (room.isEmpty()) 0f else
                                kotlin.math.ceil(textPx(room, sub) / limit).toInt().coerceIn(1, 2) * fontH(sub)
                            val teachH = if (teacher.isEmpty()) 0f else fontH(sub)
                            // 备注只占一行小字，否则长备注会把课名/教师挤出块底
                            val noteH = if (note.isEmpty()) 0f else fontH(sub)
                            val need = nameLines * fontH(fitNameSize) + noteH + roomH + teachH + padV
                            if (need <= h) break
                            fitNameSize -= 0.5f
                        }
                        fitRoomSize = (fitNameSize - ts(1f)).coerceAtLeast(ts(6f))
                        while (fitRoomSize > ts(6f) && room.isNotEmpty() && textPx(room, fitRoomSize) > limit) {
                            fitRoomSize -= 0.5f
                        }
                    }
                    nameView.textSize = fitNameSize
                    roomView.textSize = fitRoomSize
                    teacherView.textSize = fitRoomSize
                    // 备注比地点/教师再小半档，单行摘要不抢课名的高度
                    val fitNoteSize = (fitRoomSize - ts(0.5f)).coerceAtLeast(ts(6f))
                    noteView.textSize = fitNoteSize
                    nameView.text = nameText
                    nameView.setTextColor(tint)
                    // 第 155 轮：备注落在块内中段（课名下、地点上），空备注整行隐藏
                    noteView.text = note
                    noteView.setTextColor(tint)
                    noteView.visibility = if (note.isEmpty()) View.GONE else View.VISIBLE
                    // 第五十九轮：参考截图的地点带「@」前缀，独立成行、弱化显示
                    roomView.text = room
                    roomView.setTextColor(tint)
                    roomView.visibility = if (room.isEmpty()) View.GONE else View.VISIBLE
                    // 教师单独一行，与地点同样弱化，贴在最底部
                    teacherView.text = teacher
                    teacherView.setTextColor(tint)
                    teacherView.visibility = if (teacher.isEmpty()) View.GONE else View.VISIBLE
                    if (group.size > 1) dot.background = s.rounded(density, 3f, color)
                    // 2026-10-30 用户第 1 条：叠加块翻转时的高度/位置必须跟着「当前这门课」走。
                    // 以前块高取的是整组的最大跨度（1-3 节），翻到只占 1-2 节的那门课时仍占满 3 节，
                    // 看起来就像节次没生效。现在每翻一次都按当前这门课重算 top/height；
                    // 开了自定义时间的课按分钟比例（见 blockRect / yOfMinute）。
                    // （top / h 已在 render() 开头算好，字号收敛要用到块高）
                    lp.topMargin = top
                    lp.height = h
                    block.layoutParams = lp
                    // 第五十七轮第 1 条：名字框固定「4 字宽」，能塞几行由块高决定，
                    // 塞不下的部分交给 ellipsize 显示省略号（不再撑出块边界）。
                    val nameW = (textPx("国国国国", fitNameSize).toInt() + dp(3))
                        .coerceAtMost(colW - dp(12))
                    val nameLp = nameView.layoutParams as LinearLayout.LayoutParams
                    if (nameLp.width != nameW) {
                        nameLp.width = nameW
                        nameView.layoutParams = nameLp
                    }
                    val lineH = fontH(fitNameSize).coerceAtLeast(1f)
                    // 2026-11-01 第五十八轮补：房间号也可能折行（「综合楼南310」放不进一行），
                    // 以前这里只按 1 行估算，导致课名多算一行出来 —— 实际渲染时那行被房间号挤掉，
                    // 出现在截图上就是「大学计算机基础训练」少了最后一个「练」。
                    // 第五十九轮：地点行带 @ 前缀，按前缀后的长度估算折行
                    val roomLines = if (room.isEmpty()) 0 else
                        kotlin.math.ceil(textPx(room, fitRoomSize) / limit).toInt().coerceIn(1, 2)
                    val roomBlockH = roomLines * fontH(fitRoomSize)
                    // 教师固定一行（maxLines = 1），同样要占掉一块高度
                    val teacherBlockH = if (teacher.isEmpty()) 0f else fontH(fitRoomSize)
                    // 备注固定一行，按实际字号扣掉，课名可用高度才不会被高估
                    val noteBlockH = if (note.isEmpty()) 0f else fontH(fitNoteSize)
                    // 上下内边距各 6dp（见 blockInner.setPadding）
                    val nameAvailH = (h - dp(14) - noteBlockH - roomBlockH - teacherBlockH)
                        .coerceAtLeast(lineH)
                    val maxLinesByH = (nameAvailH / lineH).toInt().coerceIn(1, 8)
                    nameView.maxLines = maxLinesByH
                    // 2026-11-01 第五十八轮（用户第 1 条：「导致所有文字都挤在一个小范围里，
                    // 要将文字在课程范围内均匀铺开」）：
                    // 横向由上面 nameSize 顶到两侧；竖向的问题在这里 ——
                    // 一个占 2 节的块高约 305px，而「高等数学/B1/E302」三行文字才 150px，
                    // 外层 blockInner 又是 gravity=CENTER，于是文字整团挤在块正中，
                    // 上下各留一大片空白，看着就是「挤在一个小范围里」。
                    // 按「实际会用到的行数」反算行距，把这几行均匀摊到整个 nameAvailH 上。
                    // 2026-11-01 第五十八轮补（用户：「取消过大的行间距，所有文字向上对齐」）：
                    // 上一版用 setLineSpacing 把几行字硬摊到整个块高，2 节的块里行距被拉到 2 倍多，
                    // 行与行之间空得能塞下一行字，反而更难看，而且最后一行常被框底裁掉。
                    // 现在恢复紧凑行距，靠 blockInner 的 TOP 对齐让文字从顶部排下来。
                    nameView.setLineSpacing(0f, 1f)
                }
                render(flipIdx)
                // 单击看详情；双击在叠加的课之间翻转。
                // 用 onSingleTapConfirmed（等双击窗口过去再确认）而不是 onSingleTapUp，
                // 否则双击的第一下就会先把详情弹出来（§多次踩过的坑）。
                val detector = android.view.GestureDetector(
                    ctx,
                    object : android.view.GestureDetector.SimpleOnGestureListener() {
                        // 必须显式返回 true：SimpleOnGestureListener 的 onDown 默认是 false，
                        // 一返回 false，GestureDetector 就认为这次触摸不归它管，后续 UP / 第二次 DOWN
                        // 全部不再处理 —— 表现就是「点课程块毫无反应」（单击详情、双击翻转一起失效）。
                        override fun onDown(e: android.view.MotionEvent): Boolean = true

                        override fun onSingleTapConfirmed(e: android.view.MotionEvent): Boolean {
                            showCourseDetailOverlay(dayBlocks[group[flipIdx]], block, anchorRadiusDp = 14f)
                            return true
                        }

                        override fun onDoubleTap(e: android.view.MotionEvent): Boolean {
                            if (group.size <= 1) return false
                            // 2026-10-30 用户第 5 条：「给课表中的叠加课程增加翻转动画，
                            // 动效参考 lanhang-lite」。上游是绕 Y 轴翻面：先转到 90°（此时块侧对屏幕、
                            // 几乎看不见），换掉内容，再从 -90° 转回 0° —— 观感就是这张卡片翻了个面。
                            // 翻转途中再双击直接忽略，否则两条动画会同时写 rotationY，块会停在半路。
                            if (block.rotationY != 0f) return true
                            block.pivotX = block.width / 2f
                            block.pivotY = block.height / 2f
                            block.animate()
                                .rotationY(90f)
                                .setDuration(130L)
                                .setInterpolator(android.view.animation.DecelerateInterpolator())
                                .withEndAction {
                                    flipIdx = (flipIdx + 1) % group.size
                                    overlapFlip[groupKey] = flipIdx
                                    render(flipIdx)
                                    block.rotationY = -90f
                                    block.animate()
                                        .rotationY(0f)
                                        .setDuration(130L)
                                        .setInterpolator(
                                            android.view.animation.AccelerateDecelerateInterpolator()
                                        )
                                        .start()
                                }
                                .start()
                            return true
                        }
                    }
                )
                block.setOnTouchListener { _, e -> detector.onTouchEvent(e) }
                blockArea.addView(block, lp)
            }
        }
        /*
         * 第六十六轮第 1 条（用户：「快速点击翻页键时，左侧时间栏 UI 依旧会发生重叠」）。
         *
         * 翻周时只位移课程列，但位移是绘制阶段的事，不改变布局占位：块区左移时会滑过
         * 并**盖住左侧时间轴**（它在同一个横向 LinearLayout 里，且后添加所以画在上面）。
         * 这里给课程列套一个同样宽高的裁剪盒，clipChildren = true，块区滑出盒子边界的
         * 部分直接被裁掉，时间轴因此永远不可能被压到。
         */
        val blockClip = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(colTotalW, gridH)
            clipChildren = true
        }
        blockClip.addView(blockArea)
        body.addView(blockClip)
        courseBlockArea = blockArea
        container.addView(body)
        // 2026-11-01 第五十八轮第 2 条：把「这次画网格时容器有多高」记下来，
        // 供 onTabSelected 里那条「高度变了就重画」的自检比对。
        // 不记的话自检永远认为高度变了 → 每次切回本页都重画一遍，白白闪一下。
        // 第六十三轮第 1 条：这里记的必须是**决定 rowH 的那个高度**，也就是 gridScroll 的高度。
        // 以前记的是 Fragment 根视图高度，它和 gridScroll 的高度在「顶栏收起」时并不同步，
        // 于是自检拿两个不同基准的值互相比，永远判不出「该重画」。
        lastLayoutHeight = if (gridScroll.height > 0) gridScroll.height else (view?.height ?: lastLayoutHeight)
    }

    // ==================== 数据处理 ====================

    private fun getCoursesForDay(data: ScheduleData, dayIdx: Int, week: Int): List<CourseItem> {
        val dayNames = listOf("星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日")
        // 2026-10-30 用户第 3 条（手动添加课程）：服务端那天没数据也要把手动课吐出来，
        // 所以这里的 `?: return emptyList()` 改成回退到手动课程，而不是直接空手回去
        val targetName = dayNames.getOrNull(dayIdx) ?: return ManualCourseStore.forDay(dayIdx, week)
        val day = data.schedule?.find { it.dayName == targetName }

        val result = mutableListOf<CourseItem>()
        day?.periods?.forEach { period ->
            val periodNum = period.periodName?.trim()?.toIntOrNull() ?: return@forEach
            period.courses?.forEach { course ->
                if (course.isWeekValid(week) && course.isOddEvenValid(week)) {
                    result.add(CourseItem(course, periodNum, periodNum))
                }
            }
        }
        // 自己加的课混进同一份列表：网格 / 列表视图 / 导出 / 桌面组件因此全部自动包含，
        // 不用在每一处再写一遍「还要不要看手动课」
        result.addAll(ManualCourseStore.forDay(dayIdx, week))
        // 第 131 轮：日程按日期（含重复规则）混入同一份课表数据，自动参与网格 / 周视图渲染
        val dayDate = termMonday?.plusWeeks((week - 1).toLong())?.plusDays(dayIdx.toLong())
        if (dayDate != null) result.addAll(ScheduleEventStore.eventsOn(dayDate))
        return result.sortedBy { it.periodStart }
    }

    /**
     * 把「同一门课的连续节次」合成一个 [CourseItem]（1-2 节连堂 = 一块）。
     *
     * 2026-10-30 修：原来是「按 periodStart 排序后只看**相邻两条**」。
     * 一旦中间插进别的课（手动添加的课正好落在连堂的第一节），连堂就被拆成两块，
     * 线上表现为周一 1-2 节从一整块裂成「第 1 节」+「第 2 节」两小块。
     * 现在先按（课名 + 教室）**分组**，各自组内合并，再统一按起始节排序 ——
     * 中间夹了谁都不影响同一门课自己连续。
     */
    private fun mergeCourses(courses: List<CourseItem>): List<CourseItem> {
        if (courses.size <= 1) return courses
        val result = mutableListOf<CourseItem>()
        courses
            .groupBy { (it.course.name ?: "") to (it.course.room ?: "") }
            .forEach { (_, sameCourse) ->
                val sorted = sameCourse.sortedBy { it.periodStart }
                var cur = sorted[0]
                for (i in 1 until sorted.size) {
                    val next = sorted[i]
                    // 连续节次且不跨越午休/晚休（4→5、8→9）
                    if (next.periodStart == cur.periodEnd + 1 && cur.periodEnd != 4 && cur.periodEnd != 8) {
                        cur = cur.copy(periodEnd = next.periodEnd)
                    } else {
                        result.add(cur)
                        cur = next
                    }
                }
                result.add(cur)
            }
        return result.sortedBy { it.periodStart }
    }

    // ==================== 配色 ====================

    // 第二十八轮：色相改由 [CourseColors] 统一分配 —— 本学期每门课均分 360°，互不重复，
    // 并且和桌面小组件用的是同一个色相（用户：「高数B 和 航空航天概论不能同色」）。
    private fun courseColor(courseName: String): Int {
        courseColorMap[courseName]?.let { return it }
        val hue = CourseColors.hueOf(courseName)
        val color = android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.72f, 0.82f))
        courseColorMap[courseName] = color
        return color
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /**
     * 界面放大系数（第四十五轮，用户第 6 条）。平板上字号与行高上限一起放大，
     * 见 [com.lanhang.miuix.ui.UiScale]；手机上恒为 1，行为与之前完全一致。
     */
    private val textScale: Float by lazy { com.lanhang.miuix.ui.UiScale.factor(requireContext()) }

    /** 静态字号统一过这里：手机上原样返回，平板上按比例放大 */
    private fun ts(v: Float): Float = if (textScale == 1f) v else v * textScale

    /**
     * 把一段 inflate 出来的布局里所有 TextView 的字号按 [textScale] 放大。
     *
     * xml 里的 sp 是写死的（`item_day_summary` 13sp / 10sp、`item_day_section` 14sp…），
     * 大屏上不动就显得小。只在 textScale > 1 时生效；**必须在设置代码字号之前调用**，
     * 否则会把后面显式设定的字号覆盖回去。
     */
    private fun scaleXmlText(root: android.view.View) {
        if (textScale == 1f) return
        val densityScaled = resources.displayMetrics.scaledDensity
        val stack = ArrayDeque<android.view.View>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val v = stack.removeLast()
            if (v is TextView) v.textSize = v.textSize / densityScaled * textScale
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) stack.addLast(v.getChildAt(i))
        }
    }

    /**
     * 把一天里的课按「实际绘制区间互相连通」分组（第 169 轮改为几何判据）。
     *
     * [rects] 是每门课在块区里的 `(top, height)`，与 [blockRect] 同源。
     * 返回每组在 [rects] 里的下标列表：像素区间有交叠的课进同一组（传递闭包），
     * 不重叠的课各自成组（`size == 1`）。调用方每组只画一个块，
     * 组内多门课时右下角显示同色圆点、双击翻转 —— 不再横向劈成两栏。
     *
     * 严格用 `top < currentBottom` 判交叠：刚好首尾相接的两块不算重叠。
     */
    private fun overlapGroups(rects: List<Pair<Int, Int>>): List<List<Int>> {
        if (rects.isEmpty()) return emptyList()
        val order = rects.indices.sortedWith(compareBy<Int> { rects[it].first }.thenBy { it })
        val groups = mutableListOf<List<Int>>()
        var current = mutableListOf(order[0])
        var currentBottom = rects[order[0]].let { it.first + it.second }
        for (k in 1 until order.size) {
            val i = order[k]
            val (top, h) = rects[i]
            if (top < currentBottom) {
                current.add(i)
                currentBottom = maxOf(currentBottom, top + h)
            } else {
                groups.add(current.sorted())
                current = mutableListOf(i)
                currentBottom = top + h
            }
        }
        groups.add(current.sorted())
        return groups
    }

}

/** 向下滚多少像素后顶栏完全收起（和工作圈 ReportListScroll 的 320px 对齐） */
private const val BAR_COLLAPSE_SPAN_PX = 320f
