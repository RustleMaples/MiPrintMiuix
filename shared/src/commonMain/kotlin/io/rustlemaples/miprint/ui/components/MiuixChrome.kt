package io.rustlemaples.miprint.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

val LocalEnableGlassBlur = compositionLocalOf { true }
val LocalRailTitleAlpha = compositionLocalOf<() -> Float> { { 1f } }
val LocalRailCenterObstructionStart = compositionLocalOf<() -> Dp> { { Dp.Unspecified } }
val LocalRailInsets = compositionLocalOf<WindowInsets?> { null }
val LocalBottomChromePadding = compositionLocalOf { 0.dp }

class DynamicRailInsets(private val start: () -> Dp) : WindowInsets {
    override fun getLeft(density: Density, layoutDirection: LayoutDirection): Int =
        if (layoutDirection == LayoutDirection.Ltr) with(density) { start().roundToPx() } else 0

    override fun getRight(density: Density, layoutDirection: LayoutDirection): Int =
        if (layoutDirection == LayoutDirection.Rtl) with(density) { start().roundToPx() } else 0

    override fun getTop(density: Density): Int = 0
    override fun getBottom(density: Density): Int = 0
}

@Composable
fun rememberMiPrintBackdrop(enableBlur: Boolean = LocalEnableGlassBlur.current): LayerBackdrop? {
    val surface = MiuixTheme.colorScheme.surface
    return if (enableBlur && isRuntimeShaderSupported()) {
        rememberLayerBackdrop(backgroundColor = surface)
    } else {
        null
    }
}

@Composable
fun miuixSafeInsets(): WindowInsets =
    WindowInsets.systemBars.union(WindowInsets.captionBar).union(WindowInsets.displayCutout)

@Composable
fun miuixPageHorizontalInsets(): WindowInsets {
    val safeHorizontal = miuixSafeInsets().only(WindowInsetsSides.Horizontal)
    return LocalRailInsets.current?.let { safeHorizontal.add(it) } ?: safeHorizontal
}

@Composable
fun Modifier.miuixPageTopBarInsets(): Modifier =
    windowInsetsPadding(miuixPageHorizontalInsets())
        .windowInsetsPadding(miuixSafeInsets().only(WindowInsetsSides.Top))

@Composable
fun rememberStableRailCallback(block: () -> Float): () -> Float = remember(block) { block }
