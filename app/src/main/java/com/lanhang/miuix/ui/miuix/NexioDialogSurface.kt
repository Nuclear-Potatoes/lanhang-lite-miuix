package com.lanhang.miuix.ui.miuix

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur as glassBlur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy

/**
 * 第 164 轮：全站弹窗统一三档材质表面。
 *
 * 用户要求「根据三种材质做三种材质对应的弹窗材质，所有弹窗都要有三种材质，根据用户的设置切换」。
 * 三档与 NexioSchedule `AppMaterialSettings` 一一对应，并全部走 `com.kyant.backdrop` 真玻璃：
 *
 * | 档位 | 模糊 | 折射 | 底色 alpha（浅 / 深） | 边光 | 观感 |
 * |------|------|------|----------------------|------|------|
 * | [NexioMaterialLevel.Liquid] 液态玻璃 | 6dp | lens(6dp, 36dp) | 0.66 / 0.54 | 0.26 | 通透、背后内容经折射透出 |
 * | [NexioMaterialLevel.Soft] 柔光玻璃 | 14dp | 无 | 0.84 / 0.88 | 0.16 | 柔和磨砂、背模糊透出 |
 * | [NexioMaterialLevel.Frosted] 清透磨砂 | 24dp | 无 | 0.92 / 0.92 | 0.08 | 高磨砂、低透出 |
 * | [NexioMaterialLevel.None] 实色 | 无 | 无 | 1.0 | 0 | 纯实色 |
 *
 * 与二级菜单（用户认可的真 backdrop 材质）同一套 `vibrancy + blur + lens` 管线；
 * 材质档从 [NexioStyle.level] 实时读取，设置页切换后所有弹窗立即跟着变。
 */
data class NexioDialogMaterial(
    val blurDp: Float,
    val lens: Boolean,
    val surfaceAlpha: Float,
    val edgeLight: Float,
    val solid: Boolean,
)

/** 按当前用户材质档返回弹窗材质参数；[isDark] 决定液态档的底色降幅（深 -0.32 / 浅 -0.20） */
fun dialogMaterial(isDark: Boolean): NexioDialogMaterial {
    val isLight = !isDark
    return when (NexioStyle.level) {
        NexioMaterialLevel.Liquid -> NexioDialogMaterial(
            blurDp = NexioStyle.glassDialogBlurDp, // 6dp：折射接管厚度，模糊只留一点
            lens = true,
            surfaceAlpha = NexioStyle.glassSurfaceAlpha(0.86f, isLight), // 浅 0.66 / 深 0.54
            edgeLight = 0.26f,
            solid = false,
        )
        NexioMaterialLevel.Soft -> NexioDialogMaterial(
            blurDp = 14f,
            lens = false,
            surfaceAlpha = if (isLight) 0.84f else 0.88f,
            edgeLight = 0.16f,
            solid = false,
        )
        NexioMaterialLevel.Frosted -> NexioDialogMaterial(
            blurDp = 24f, // 与 AppMaterialSettings.GLASS_DIALOG_BLUR_MILLED 一致
            lens = false,
            surfaceAlpha = 0.92f,
            edgeLight = 0.08f,
            solid = false,
        )
        NexioMaterialLevel.None -> NexioDialogMaterial(
            blurDp = 0f,
            lens = false,
            surfaceAlpha = 1f,
            edgeLight = 0f,
            solid = true,
        )
    }
}

/** 弹窗宿主画面快照，由 Dialog / Popup 宿主在打开瞬间注入，供真玻璃采样 */
val LocalDialogBackdrop = compositionLocalOf<Backdrop?> { null }

/** 从宿主 View 抓一张当前窗口画面，包成 kyant `CanvasBackdrop` */
@Composable
fun rememberDialogHostBackdrop(source: View?): Backdrop? {
    val bitmap: ImageBitmap? = remember(source) {
        if (source == null || source.width <= 0 || source.height <= 0) return@remember null
        runCatching {
            val raw = Bitmap.createBitmap(
                source.width,
                source.height,
                Bitmap.Config.ARGB_8888,
            )
            source.draw(android.graphics.Canvas(raw))
            raw.asImageBitmap()
        }.getOrNull()
    }
    return if (bitmap != null) {
        rememberCanvasBackdrop {
            drawImage(
                image = bitmap,
                dstSize = IntSize(
                    size.width.toInt().coerceAtLeast(1),
                    size.height.toInt().coerceAtLeast(1),
                ),
            )
        }
    } else null
}

/** 把宿主画面按当前材质档绘制成弹窗表面，并叠 G2 方向光边光 */
fun Modifier.nexioDialogSurface(
    backdrop: Backdrop?,
    shape: Shape,
    baseColor: Color,
    isDark: Boolean,
    material: NexioDialogMaterial = dialogMaterial(isDark),
): Modifier = this
    .then(
        if (backdrop != null && !material.solid) {
            val effects: com.kyant.backdrop.BackdropEffectScope.() -> Unit = {
                vibrancy()
                glassBlur(material.blurDp.dp.toPx())
                if (material.lens) lens(6f.dp.toPx(), 36f.dp.toPx())
            }
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = effects,
                onDrawSurface = { drawRect(baseColor.copy(alpha = material.surfaceAlpha)) },
            )
        } else {
            Modifier.background(baseColor)
        }
    )
    .g2EdgeLight(shape, isDark, material.edgeLight)

/** 从 Compose 的 LocalView 向上找宿主 Activity，用于独立 Dialog 窗口抓背后画面 */
fun Context.findHostActivity(): Activity? {
    var c: Context? = this
    while (c != null) {
        if (c is Activity) return c
        c = (c as? ContextWrapper)?.baseContext
    }
    return null
}
