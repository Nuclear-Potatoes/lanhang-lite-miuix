package com.lanhang.miuix.ui.miuix

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector

/**
 * 第 171 轮：miuix 0.9.5 起旧图标库（`miuix-icons`）被删除，图标统一来自
 * `miuix-icons-symbol`，取出来的是可变符号 [VariableSymbol]（带 Light/Regular/Fill 字重），
 * 而 Miuix 的 `Icon(imageVector = …)`、`BasicComponent(icon = …)` 以及本项目自己封装的
 * `SettingRow`、`BottomBarItem`、`NexioIconTile` 等参数类型仍然是 [ImageVector]。
 *
 * 这里统一做一次转换，两点讲究：
 * 1. 用 `remember(symbol)` 缓存——`MiuixIcons.Symbol.X` 是单例（库内 `by lazy` 静态字段），
 *    因此同一符号在多次重组之间复用同一个 ImageVector，不会每帧重建路径；
 * 2. 写成 `@Composable` 而不是普通函数，调用点可以直接放在参数位置，不必额外抬变量。
 */
@Composable
fun symbolIcon(symbol: VariableSymbol): ImageVector = remember(symbol) { symbol.toImageVector() }
