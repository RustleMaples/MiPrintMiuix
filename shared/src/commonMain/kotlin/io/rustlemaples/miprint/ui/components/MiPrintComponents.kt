package io.rustlemaples.miprint.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/**
 * Smoothly animated Miuix LinearProgressIndicator so print progress, transfer progress,
 * and consumable levels never snap abruptly between polled values.
 */
@Composable
fun SmoothProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    foregroundColor: Color = MiuixTheme.colorScheme.primary,
    backgroundColor: Color = MiuixTheme.colorScheme.secondaryContainer,
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "smooth_progress",
    )
    LinearProgressIndicator(
        progress = { animated },
        modifier = modifier.fillMaxWidth(),
        height = height,
        colors = ProgressIndicatorDefaults.progressIndicatorColors(
            foregroundColor = foregroundColor,
            backgroundColor = backgroundColor,
        ),
    )
}

/**
 * Calm, neutral status capsule adhering to HyperOS visual restraint.
 * Avoids loud red boxes or alarming iconography for offline/failed states.
 */
@Composable
fun StatusPill(
    text: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
) {
    val bgColor = if (emphasized) {
        MiuixTheme.colorScheme.primaryContainer
    } else {
        MiuixTheme.colorScheme.secondaryContainer
    }
    val fgColor = if (emphasized) {
        MiuixTheme.colorScheme.onPrimaryContainer
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Box(
        modifier = modifier
            .squircleBackground(color = bgColor, cornerRadius = 10.dp)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fgColor,
            style = MiuixTheme.textStyles.footnote1,
            maxLines = 1,
        )
    }
}

/**
 * HyperOS Bento quick-action card modeled after KernelSU / XMillet Miuix dashboards.
 */
@Composable
fun BentoActionCard(
    symbol: VariableSymbol,
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val iconColor = when {
        !enabled -> MiuixTheme.colorScheme.disabledOnSurface
        accent -> MiuixTheme.colorScheme.primary
        else -> MiuixTheme.colorScheme.onSurface
    }
    val titleColor = if (enabled) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.disabledOnSurface
    val summaryColor = if (enabled) MiuixTheme.colorScheme.onSurfaceVariantSummary else MiuixTheme.colorScheme.disabledOnSurface

    Card(
        modifier = modifier,
        insideMargin = PaddingValues(16.dp),
        pressFeedbackType = if (enabled) PressFeedbackType.Tilt else PressFeedbackType.None,
        showIndication = enabled,
        onClick = if (enabled) onClick else null,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .squircleBackground(
                        color = if (accent && enabled) {
                            MiuixTheme.colorScheme.primaryContainer
                        } else {
                            MiuixTheme.colorScheme.secondaryContainer
                        },
                        cornerRadius = 11.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Symbol(
                    symbol = symbol,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    weight = SymbolWeights.Medium,
                    tint = iconColor,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MiuixTheme.textStyles.headline1,
                    color = titleColor,
                    maxLines = 1,
                )
                Text(
                    text = summary,
                    style = MiuixTheme.textStyles.footnote1,
                    color = summaryColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun ConsumableLevelRow(
    label: String,
    levelPercent: Int?,
    stateLabel: String,
    colorKey: String,
    isLowOrEmpty: Boolean,
    modifier: Modifier = Modifier,
) {
    val barColor = when {
        isLowOrEmpty -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        colorKey == "cyanmagentayellow" || colorKey == "cmy" -> MiuixTheme.colorScheme.primary
        colorKey == "opc" -> MiuixTheme.colorScheme.onSurfaceSecondary
        else -> MiuixTheme.colorScheme.onSurface
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MiuixTheme.textStyles.headline1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = if (levelPercent != null) "$levelPercent%" else stateLabel,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        SmoothProgressBar(
            progress = (levelPercent ?: 0) / 100f,
            height = 7.dp,
            foregroundColor = barColor,
        )
        Text(
            text = stateLabel,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}
