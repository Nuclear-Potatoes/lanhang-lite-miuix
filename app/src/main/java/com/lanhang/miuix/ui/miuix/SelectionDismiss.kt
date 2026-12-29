package com.lanhang.miuix.ui.miuix

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * 第 123 轮：修复长按评论/正文选中文字后，点击页面其他区域选区仍不消失的问题。
 *
 * ## 根因（Compose Foundation 1.11 源码核实）
 *
 * `SelectionContainer` 的清除手势 `onClearSelectionRequested` 挂在**它自己的节点上**，
 * 只有按下事件落在该 SelectionContainer 边界内、且不是拖动时才会调用 `onRelease()`。
 * 点击页面其它区域（空白、别的卡片、顶栏）根本不会触发它，于是蓝色选区与拖动手柄
 * 一直留在屏幕上。
 *
 * 但 `SelectionManager.modifier` 里还有一条释放路径：
 * ```
 * .onFocusChanged { if (!focusState.hasFocus && hasFocus) onRelease() }
 * ```
 * 而 `SelectionManager` 在开始选中时会 `focusRequester.requestFocus()`。
 * 所以只要页面根有一个焦点槽，轻点页面其它区域时把焦点移到根槽，
 * 当前 SelectionContainer 失焦就会自动 `onRelease()`，清空选区、隐藏工具栏与手柄。
 *
 * 用 `PointerEventPass.Initial` **只观察不消费**：不拦截子控件的点击/长按/拖动，
 * 且只把「轻点」（位移 < 8dp、时长 < 500ms）视为取消，不打断长按选中与拖把手选。
 */
@Composable
fun rememberSelectionDismissRequester(): FocusRequester = remember { FocusRequester() }

/**
 * 挂在页面根容器上：让根节点可接收焦点，并在轻点时把焦点从文本选区抢回来。
 */
fun Modifier.dismissTextSelectionOnTap(requester: FocusRequester): Modifier = this
    .focusRequester(requester)
    .focusTarget()
    .pointerInput(requester) {
        val slopPx = 8.dp.toPx()
        var downPos: Offset? = null
        var downTime = 0L
        var moved = false
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                when (event.type) {
                    PointerEventType.Press -> {
                        downPos = event.changes.firstOrNull()?.position
                        downTime = android.os.SystemClock.uptimeMillis()
                        moved = false
                    }
                    PointerEventType.Move -> {
                        val start = downPos
                        if (start != null && event.changes.any { (it.position - start).getDistance() > slopPx }) {
                            moved = true
                        }
                    }
                    PointerEventType.Release -> {
                        if (downPos != null && !moved &&
                            android.os.SystemClock.uptimeMillis() - downTime < 500L
                        ) {
                            requester.requestFocus()
                        }
                        downPos = null
                    }
                    else -> downPos = null
                }
            }
        }
    }
