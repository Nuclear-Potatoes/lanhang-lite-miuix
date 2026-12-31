package com.lanhang.miuix.mine

import com.lanhang.miuix.ui.miuix.symbolIcon

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhang.miuix.ui.miuix.NexioSettingCard
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 第 128 轮：按 Nexio「更新日志」截图做的独立二级页面。
 *
 * 一张 20dp G2 白色卡片容纳所有版本，每版顶部为「版本号 + 日期 + 可折叠箭头」，
 * 下方为项目符号列表，版本间细分隔线；点版本行可折叠/展开，默认全部展开。
 */
@Composable
fun UpdateLogScreen() {
    val zh = java.util.Locale.getDefault().language == "zh"
    val entries = if (zh) ChineseEntries else EnglishEntries
    val collapsed = remember { mutableStateMapOf<String, Boolean>() }
    LazyColumn(
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
    ) {
        item("logCard") {
            NexioSettingCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                entries.forEachIndexed { index, entry ->
                    val isCollapsed = collapsed[entry.version] == true
                    val arrow by animateFloatAsState(if (isCollapsed) 0f else 90f)
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    collapsed[entry.version] = !isCollapsed
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = entry.version,
                                style = MiuixTheme.textStyles.body1.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = entry.date,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                            )
                            Spacer(Modifier.size(8.dp))
                            Icon(
                                imageVector = symbolIcon(MiuixIcons.Symbol.ChevronForward),
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .rotate(arrow),
                            )
                        }
                        if (!isCollapsed) {
                            Column(
                                modifier = Modifier.padding(
                                    start = 16.dp, end = 16.dp, bottom = 14.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                entry.items.forEach { line ->
                                    Text(
                                        text = "• $line",
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        lineHeight = 21.sp,
                                    )
                                }
                            }
                        }
                    }
                    if (index < entries.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MiuixTheme.colorScheme.dividerLine,
                        )
                    }
                }
            }
        }
    }
}

private data class LogEntry(val version: String, val date: String, val items: List<String>)

/** 供关于页 Hero 卡背面显示最新一版的完整日志（第 149 轮） */
internal fun latestChangelogItems(): List<String> =
    (if (java.util.Locale.getDefault().language == "zh") ChineseEntries else EnglishEntries)
        .firstOrNull()?.items.orEmpty()

/** 最新一版的日期，供 Hero 卡背面标题展示 */
internal fun latestChangelogDate(): String =
    (if (java.util.Locale.getDefault().language == "zh") ChineseEntries else EnglishEntries)
        .firstOrNull()?.date.orEmpty()

/** 与 VERSION.md 同步的最近若干版本要点（中文） */
private val ChineseEntries = listOf(
    LogEntry(
        version = "v2.0.0 (98)",
        date = "2026-12-31",
        items = listOf(
            "祝大家2027年新年快乐！",
            "新增悬浮底栏：四个图标等宽排在同一块胶囊里，四档材质完全同步，外观页可切换",
            "液态玻璃底栏做成真折射：内容实时录入胶囊，滑块与底栏图标都参与折射",
            "课表页整体抬升，非周视图不再被悬浮底栏挡住最后一节课",
            "外观页二级菜单为液态玻璃浮层，展开与收起参数对齐 Nexio 课程表",
        ),
    ),
    LogEntry(
        version = "v1.7.0 (94)",
        date = "2026-12-29",
        items = listOf(
            "UI 规范升级：G2 连续圆角、四档界面材质、COUI 淡色按压反馈",
            "设置页按 Nexio 样式复刻，「我的」与「设置」两页字号、图标统一",
            "修评论选区残留、成绩页默认学期、工作圈搜索间歇报错、办事应用偶发鉴权失败",
            "新增独立「更新日志」页面，检查更新与更新日志均为真实入口",
        ),
    ),
    LogEntry(
        version = "v1.6.1 (93)",
        date = "2026-12-29",
        items = listOf(
            "消息页 → 动态详情后按返回切回消息页",
            "评论删除改为自己评论旁的垃圾桶图标，长按只留正文选中复制",
            "修搜索工作圈无法刷新：续搜游标独立记录并重置状态",
            "工作圈防删除改为可开关，服务端报错降级",
        ),
    ),
    LogEntry(
        version = "v1.6.0 (92)",
        date = "2026-12-29",
        items = listOf(
            "修「检查更新串包」：只认当前变体的附件，不再误装演示版",
            "工作圈搜索底部常驻「继续上滑搜索更早的动态」",
            "消息页文案区分：别人的帖子不再写「赞了你的动态」",
            "工作圈搜索池支持继续往前搜，每次 +200 条",
        ),
    ),
    LogEntry(
        version = "v1.5.1 (91)",
        date = "2026-12-13",
        items = listOf(
            "补「头像被学校同步改回」的主动自愈，30 分钟节流回读校验",
        ),
    ),
    LogEntry(
        version = "v1.5.0 (90)",
        date = "2026-12-13",
        items = listOf(
            "「我的」页头像右下角加铅笔角标，点击直接改头像",
            "本地头像落盘改为带时间戳，避开 Coil 缓存导致改图不生效",
            "抽取共享 AvatarEditHost，个人主页与「我的」页共用选图流程",
        ),
    ),
    LogEntry(
        version = "v1.4.0 (89)",
        date = "2026-12-13",
        items = listOf(
            "新增「修改蓝航头像」：选图裁方、两档上传、PUT 后回读确认",
            "新增 MyAvatarGuard 防学校同步改回，失败半写回滚",
            "本人资料页新增「修改头像 / 恢复原版头像」入口",
        ),
    ),
)

private val EnglishEntries = listOf(
    LogEntry(
        version = "v2.0.0 (98)",
        date = "2026-12-31",
        items = listOf(
            "Happy New Year 2027!",
            "New floating bottom bar: four tabs share one capsule with all four materials in sync, switchable in Appearance",
            "Real refraction for the liquid glass bar: content is captured live and both the thumb and tab icons refract",
            "The schedule page is lifted so the floating bar no longer covers the last period",
            "Appearance submenus are liquid glass overlays with expand and collapse tuned to Nexio",
        ),
    ),
    LogEntry(
        version = "v1.7.0 (94)",
        date = "2026-12-29",
        items = listOf(
            "UI upgrade: G2 continuous corners, four surface materials, COUI press feedback",
            "Settings revamped in Nexio style; unified typography and icons across Mine and Settings",
            "Fixed comment selection lingering, default semester by date, search retries, intermittent auth failures",
            "Added a dedicated Release notes page; check for updates and release notes are both functional",
        ),
    ),
    LogEntry(
        version = "v1.6.1 (93)",
        date = "2026-12-29",
        items = listOf(
            "Back from a post opened from Messages now returns to Messages",
            "Comment deletion moved to a trash icon; long-press is for text selection only",
            "Fixed search refresh with an independent continuation cursor",
            "Deleted-post retention became optional with graceful error handling",
        ),
    ),
    LogEntry(
        version = "v1.6.0 (92)",
        date = "2026-12-29",
        items = listOf(
            "Fixed wrong update package being matched to the current flavor",
            "Added continuous upward search for older posts (+200 per batch)",
            "Refined interaction message wording on other people's posts",
        ),
    ),
    LogEntry(
        version = "v1.5.1 (91)",
        date = "2026-12-13",
        items = listOf("Proactive avatar guard against school directory sync reverting your avatar"),
    ),
    LogEntry(
        version = "v1.5.0 (90)",
        date = "2026-12-13",
        items = listOf(
            "Added a pencil badge on the Mine avatar for direct editing",
            "Timestamped local avatar files to avoid stale Coil cache",
        ),
    ),
    LogEntry(
        version = "v1.4.0 (89)",
        date = "2026-12-13",
        items = listOf(
            "Added avatar changing with crop preview, two-tier upload and rollback",
            "Added MyAvatarGuard to detect and revert server-side avatar resets",
        ),
    ),
)
