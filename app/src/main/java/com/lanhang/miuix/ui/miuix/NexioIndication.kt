package com.lanhang.miuix.ui.miuix

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

/**
 * 第 122 轮：按 NexioUI 规范统一按压反馈（COUI 整块淡色指示器 + 轻量高光）。
 *
 * NexioUI 的 `NexioTheme` 一并下发 `LocalIndication`：淡色按压指示器，不使用 Material
 * 水波纹。这里用 Compose 1.11 的 [IndicationNodeFactory] 实现，在 [LanhangMiuixTheme]
 * 全局下发；容器侧的 G2 裁剪（[pressableRow] / [Modifier.continuousClip]）保证高亮边角
 * 与卡片一致。
 */
object NexioIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        NexioPressNode(interactionSource)

    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = System.identityHashCode(this)
}

private class NexioPressNode(
    private val interactionSource: InteractionSource,
) : Modifier.Node(), DrawModifierNode {
    private var pressed = false

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                val next = when (interaction) {
                    is PressInteraction.Press -> true
                    is PressInteraction.Release, is PressInteraction.Cancel -> false
                    else -> pressed
                }
                if (next != pressed) {
                    pressed = next
                    invalidateDraw()
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!pressed) return
        val alpha = NexioStyle.pressAlpha
        if (alpha > 0f) drawRect(color = NexioStyle.pressTint.copy(alpha = alpha), size = size)
        val light = NexioStyle.pressLightAlpha
        if (light > 0f) drawRect(color = NexioStyle.highlightColor.copy(alpha = light), size = size)
    }
}
