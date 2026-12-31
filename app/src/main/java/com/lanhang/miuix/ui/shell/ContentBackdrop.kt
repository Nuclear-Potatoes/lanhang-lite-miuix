package com.lanhang.miuix.ui.shell

import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalView
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.lanhang.miuix.ui.miuix.NexioMaterialLevel
import com.lanhang.miuix.ui.miuix.NexioStyle

/**
 * 第 187 轮（用户：「光晕机制在材质为柔光玻璃或轻透磨砂时才启用，如果在液态玻璃材质，
 * 则参考 nexio 课程表的液态玻璃样式，完全复刻一块玻璃的折射等材质」）。
 *
 * **内容层的实时录制器**——液态玻璃能折射的前提。
 *
 * 为什么不是直接把内容搬进 Compose 再用 `Modifier.layerBackdrop`：
 * 内容区是普通 `FrameLayout`（`R.id.fragmentContainer`），Fragment 的视图创建发生在
 * `onCreate → dispatchActivityCreated` 这一小段时间里，那时窗口还没 attach、ComposeView 还没组合。
 * 一旦把它换成 Compose 里的 `AndroidView`，系统恢复（进程被杀后重建）时 FragmentManager
 * 会找不到容器，页面全空。所以**层级一动不动**，改为在这一侧主动把它的画面录下来：
 *
 *  · `rememberLayerBackdrop(onDraw = …)` 拿到的图层，本质上就是一张离屏 RenderNode；
 *  · 库的录制节点每帧先正常绘制自己的内容，再把 `onDraw` 里的指令录进这张离屏层；
 *  · `onDraw` 里我们把 `fragmentContainer` 用 `View.draw()` 重放到这张层的画布上，
 *    并按「两者在窗口里的位置差」平移 —— 于是图层坐标和屏幕坐标严丝合缝，
 *    悬浮胶囊采样到的就是**它正下方真实的内容**（滚动、切页都跟着动，不是快照）；
 *  · 只有**液态玻璃**档才真的录：柔光 / 磨砂 / 实色底栏用自己的自绘光晕与实色，
 *    不需要这一层，直接跳过，省掉每帧一次内容重绘。
 *
 * 节点本身是空 Box（不画像素、不收触摸），唯一作用是给录制提供一个覆盖全屏的绘制区域。
 */
@Composable
fun ContentBackdropRecorder(
    host: View?,
    onBackdrop: (Backdrop?) -> Unit,
) {
    // LocalView 是 Compose 的根（AndroidComposeView），它的窗口坐标就是这层画布的原点
    val overlayView = LocalView.current
    val hostLocation = remember { IntArray(2) }
    val overlayLocation = remember { IntArray(2) }

    val backdrop = rememberLayerBackdrop(
        onDraw = drawLayer@ {
            // 绘制阶段读 NexioStyle.level：切到液态玻璃时这一层会被自动标脏重录，
            // 切回柔光/磨砂则停止录制（下一帧起就是空的，不会再有人去采样）
            if (NexioStyle.level != NexioMaterialLevel.Liquid) return@drawLayer
            val target = host ?: return@drawLayer
            if (!target.isAttachedToWindow || target.width <= 0 || target.height <= 0) {
                return@drawLayer
            }
            target.getLocationInWindow(hostLocation)
            overlayView.getLocationInWindow(overlayLocation)
            val dx = (hostLocation[0] - overlayLocation[0]).toFloat()
            val dy = (hostLocation[1] - overlayLocation[1]).toFloat()
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                val save = native.save()
                native.translate(dx, dy)
                target.draw(native)
                native.restoreToCount(save)
            }
        },
    )

    SideEffect { onBackdrop(backdrop) }

    // 第 195 轮（用户：「要图标折射，你再做一下重录」）：**按需重录**。
    //
    // 原来这里每帧推进计数 → 每帧把整页内容重画进离屏层（+ 一次全屏合成）。
    // 液态档下 GPU 与主线程一直满负荷，再叠一层图标捕获层就直接 ANR（187.13 实测过两次）。
    //
    // 现在只有「内容可能真的变了」才重录：
    //  · 内容区滚动 —— `ViewTreeObserver.OnScrollChanged` 会在整棵子树分发，覆盖所有滚动容器；
    //  · 布局变化（切 Tab、列表刷新、入场动画首帧）—— `OnGlobalLayout`；
    //  · 底栏正在按压 / 拖动 —— [GlassInteraction.active]，这时折射最需要跟手；
    //  · 其余静止时刻降到 1/4 频率，兜住那些既不滚动也不布局的动画。
    val lastActivityAt = remember { longArrayOf(0L) }
    DisposableEffect(host) {
        val target = host ?: return@DisposableEffect onDispose { }
        val observer = target.viewTreeObserver
        val onScroll = ViewTreeObserver.OnScrollChangedListener {
            lastActivityAt[0] = SystemClock.uptimeMillis()
        }
        val onLayout = ViewTreeObserver.OnGlobalLayoutListener {
            lastActivityAt[0] = SystemClock.uptimeMillis()
        }
        observer.addOnScrollChangedListener(onScroll)
        observer.addOnGlobalLayoutListener(onLayout)
        onDispose {
            if (observer.isAlive) {
                observer.removeOnScrollChangedListener(onScroll)
                observer.removeOnGlobalLayoutListener(onLayout)
            }
        }
    }

    val liquid = NexioStyle.level == NexioMaterialLevel.Liquid
    var frameTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(liquid) {
        if (!liquid) return@LaunchedEffect
        var frame = 0L
        while (true) {
            withFrameNanos {
                frame++
                val moving = SystemClock.uptimeMillis() - lastActivityAt[0] < 600L
                if (moving || GlassInteraction.active || frame % 4L == 0L) frameTick++
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                // 读一下 frameTick：这一帧的绘制会注册观察，值一变本节点就重新绘制，
                // 进而触发下方 layerBackdrop 的录制
                if (frameTick >= 0) drawContent()
            }
            .layerBackdrop(backdrop),
    )
}

/**
 * 底栏要用到的录制层。液态档之外一律返回 null，底栏据此走各自的实色 / 自绘路径。
 */
fun backdropForBar(backdrop: Backdrop?): Backdrop? =
    if (NexioStyle.level == NexioMaterialLevel.Liquid) backdrop else null

/**
 * 底栏是否正在被按住 / 拖动。
 *
 * 内容层重录是「按需」的（见 [ContentBackdropRecorder] 里的说明），凡是不滚动、不布局的
 * 短暂动画本来会降到 1/4 频率；但按压滑块时折射必须在每一帧都跟手，所以这里给一个
 * 进程级的轻量标记，让录制器在交互期间保持全速。
 */
object GlassInteraction {
    @Volatile
    var active: Boolean = false
}
