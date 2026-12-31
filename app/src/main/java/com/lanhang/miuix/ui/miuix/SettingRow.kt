package com.lanhang.miuix.ui.miuix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 设置 / 列表类页面的**唯一**行规范。
 *
 * 第 124 轮：按 Nexio 课程表设置页样式复刻 ——
 * - 可选 [icon] + [iconTint] 的 36dp 彩色圆角方块（G2 连续圆角 10dp），白图标；
 * - 第 125 轮：标题统一为 17sp Medium（对齐 Nexio 参考图，不是 16sp Regular），
 *   副标题 13sp Regular 灰、右侧值 14sp Regular 灰、20dp 灰箭头；
 * - 图标块与「我的」页 MineRow 完全同款（30dp 浅彩底 + 19dp 彩色线性图标）；
 * - 上下 15dp、左右 16dp，图标后 16dp，与 MineRow 逐像素一致；
 * - 可点行按压高亮走 G2 16dp + COUI 淡色指示器。
 */
@Composable
internal fun SettingRow(
    title: String,
    summary: String? = null,
    value: String? = null,
    valueColor: Color? = null,
    icon: ImageVector? = null,
    iconTint: Color = MiuixTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.pressableRow(onClick = onClick, corner = 16.dp)
                else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            NexioIconTile(icon = icon, tint = iconTint)
            Spacer(Modifier.width(16.dp))
        }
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Text(
                text = value,
                style = MiuixTheme.textStyles.body2,
                color = valueColor ?: MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        when {
            trailing != null -> {
                Spacer(Modifier.width(10.dp))
                trailing()
            }
            onClick != null -> {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = symbolIcon(MiuixIcons.Symbol.ChevronForward),
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * 设置行里的「标题 + 说明 + 开关」。[enabled] 为 false 时整行与开关一起压暗，
 * 字号 / 间距与 [SettingRow] 完全相同。
 */
@Composable
internal fun SettingSwitchRow(
    title: String,
    summary: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    iconTint: Color = MiuixTheme.colorScheme.primary,
    onCheckedChange: (Boolean) -> Unit,
) {
    val dim = if (enabled) 1f else 0.45f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            NexioIconTile(icon = icon, tint = iconTint.copy(alpha = dim))
            Spacer(Modifier.width(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MiuixTheme.textStyles.body1.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = MiuixTheme.colorScheme.onSurface.copy(alpha = dim),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!summary.isNullOrBlank()) {
                Text(
                    text = summary,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = dim),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
    }
}
