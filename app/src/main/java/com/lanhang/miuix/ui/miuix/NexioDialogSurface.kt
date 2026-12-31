package com.lanhang.miuix.ui.miuix

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

/** 按当前用户材质档返回弹窗材质参数；[isDark] 决定液态档底色 alpha（深 0.84 / 浅 0.74） */
fun dialogMaterial(isDark: Boolean): NexioDialogMaterial {
    val isLight = !isDark
    return when (NexioStyle.level) {
        NexioMaterialLevel.Liquid -> NexioDialogMaterial(
            blurDp = NexioStyle.glassDialogBlurDp, // 6dp：折射接管厚度，模糊只留一点
            lens = true,
            // 第 170 轮：对齐 Nexio `DialogContentLayout` 的 0.78 / 0.87 只读保护，
            // 同时保留三档递增的 alpha 梯度（Liquid 0.74 < Soft 0.84 < Frosted 0.92），
            // 深色下不再因 0.54 过透导致滚轮数字被背后课程块盖住。
            surfaceAlpha = if (isDark) 0.84f else 0.74f,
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

/**
 * 从宿主 View 抓一张当前窗口画面，包成 kyant `CanvasBackdrop`。
 *
 * 第 170 轮修「节次/时间/删除全部弹窗没有三材质」：Compose 的宿主 View 带硬件加速图层，
 * 直接 `source.draw(Canvas(softwareBitmap))` 会抛异常并被旧代码静默吞掉，backdrop 恒为 null，
 * 于是 `nexioDialogSurface` 全部退回纯色 `background(baseColor)`。现在先尝试直接绘制，
 * 失败则改用 `PixelCopy` 异步抓窗口真实像素；拿到位图后重组出 CanvasBackdrop，
 * 所有独立 Dialog 窗口都能随材质档呈现液态玻璃 / 柔光 / 清透磨砂 / 实色。
 */
@Composable
fun rememberDialogHostBackdrop(source: View?, host: Activity? = null): Backdrop? {
    var bitmap by remember(source) { mutableStateOf<ImageBitmap?>(null) }
    DisposableEffect(source) {
        if (source == null || source.width <= 0 || source.height <= 0) {
            bitmap = null
            return@DisposableEffect onDispose { }
        }
        // 第 181 轮：整张快照统一按 1/2 分辨率。
        // 全屏 ARGB_8888 在这台机器上是 1220×2656×4 ≈ 13MB 一张，连着开关几个弹窗
        // （确认框 / 滚轮 / 审核）就会短时间内堆几十 MB，低端机有 OOM 风险；
        // 而玻璃只做 6~24dp 模糊 + 折射，半分辨率在 `drawImage` 拉伸回来后看不出差别。
        val shotW = (source.width / 2).coerceAtLeast(1)
        val shotH = (source.height / 2).coerceAtLeast(1)
        val shot = Bitmap.createBitmap(shotW, shotH, Bitmap.Config.ARGB_8888)
        val drew = runCatching {
            val canvas = android.graphics.Canvas(shot)
            // 按比例缩放到半尺寸画布，等价于「整屏截一张再缩小」
            canvas.scale(shotW.toFloat() / source.width, shotH.toFloat() / source.height)
            source.draw(canvas)
            true
        }.getOrElse {
            android.util.Log.w("NexioDialogSurface", "direct host draw failed: ${it.message}")
            false
        }
        if (drew) {
            bitmap = shot.asImageBitmap()
        } else {
            // 第 179 轮：优先用调用方明确给出的宿主 Activity。
            // 弹窗里的 View 是 Dialog 自己的 DecorView，它的 context 链上找不到 Activity，
            // 从 context 反推会一直失败（logcat 里就是 `no host window for PixelCopy`），
            // 于是材质永远退回实色。这里直接吃显式传进来的宿主，不再依赖反推。
            val hostWindow = host?.window ?: source.context.findHostActivity()?.window
            if (hostWindow == null) {
                android.util.Log.w("NexioDialogSurface", "no host window for PixelCopy")
            } else {
                try {
                    // PixelCopy 会把窗口内容缩放着画进这张半尺寸位图，只分配一块内存
                    android.view.PixelCopy.request(
                        hostWindow,
                        shot,
                        android.view.PixelCopy.OnPixelCopyFinishedListener { result ->
                            if (result == android.view.PixelCopy.SUCCESS) {
                                bitmap = shot.asImageBitmap()
                            } else {
                                android.util.Log.w("NexioDialogSurface", "PixelCopy result=$result")
                            }
                        },
                        android.os.Handler(android.os.Looper.getMainLooper()),
                    )
                } catch (t: Throwable) {
                    android.util.Log.w("NexioDialogSurface", "PixelCopy failed: ${t.message}")
                }
            }
        }
        onDispose { bitmap = null }
    }
    val current = bitmap ?: return null
    return rememberCanvasBackdrop {
        drawImage(
            image = current,
            dstSize = IntSize(
                size.width.toInt().coerceAtLeast(1),
                size.height.toInt().coerceAtLeast(1),
            ),
        )
    }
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
