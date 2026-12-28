package io.rustlemaples.miprint.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.rustlemaples.miprint.protocol.model.ColorMode
import io.rustlemaples.miprint.protocol.model.PageOrientation
import io.rustlemaples.miprint.protocol.model.PaperSize
import io.rustlemaples.miprint.protocol.model.PrintDensity
import io.rustlemaples.miprint.protocol.model.PrintJobPhase
import io.rustlemaples.miprint.protocol.model.PrintQuality
import io.rustlemaples.miprint.protocol.model.PrintScale
import io.rustlemaples.miprint.protocol.model.PrinterModel
import io.rustlemaples.miprint.ui.components.SmoothProgressBar
import io.rustlemaples.miprint.ui.components.StatusPill
import io.rustlemaples.miprint.viewmodel.MiPrintUiState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Photos
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import kotlin.math.roundToInt

@Composable
fun PrintPreviewScreen(
    state: MiPrintUiState,
    contentPadding: PaddingValues,
    isWideLayout: Boolean,
    onPickImage: () -> Unit,
    onPickPdf: () -> Unit,
    onQualityChange: (PrintQuality) -> Unit,
    onCopiesChange: (Int) -> Unit,
    onPaperSizeChange: (PaperSize) -> Unit,
    onColorModeChange: (ColorMode) -> Unit,
    onOrientationChange: (PageOrientation) -> Unit,
    onScaleChange: (PrintScale) -> Unit,
    onDensityChange: (PrintDensity) -> Unit,
    onDuplexChange: (Boolean) -> Unit,
    onCollateChange: (Boolean) -> Unit,
    onReverseOrderChange: (Boolean) -> Unit,
    onSubmitPrint: () -> Unit,
    onCancelJob: () -> Unit,
) {
    val model = state.connectedPrinter?.model ?: PrinterModel.GENERIC_IPP

    val previewBlock: @Composable () -> Unit = {
        PreviewSummarySection(
            state = state,
            onPickImage = onPickImage,
            onPickPdf = onPickPdf,
            onSubmitPrint = onSubmitPrint,
            onCancelJob = onCancelJob,
        )
    }

    val paramsBlock: @Composable () -> Unit = {
        PrintParametersSection(
            state = state,
            model = model,
            onQualityChange = onQualityChange,
            onCopiesChange = onCopiesChange,
            onPaperSizeChange = onPaperSizeChange,
            onColorModeChange = onColorModeChange,
            onOrientationChange = onOrientationChange,
            onScaleChange = onScaleChange,
            onDensityChange = onDensityChange,
            onDuplexChange = onDuplexChange,
            onCollateChange = onCollateChange,
            onReverseOrderChange = onReverseOrderChange,
        )
    }

    if (isWideLayout) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .overScrollVertical(),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { previewBlock() }
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .overScrollVertical(),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { paramsBlock() }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical(),
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
                start = 12.dp,
                end = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { previewBlock() }
            item { paramsBlock() }
        }
    }
}

@Composable
private fun PreviewSummarySection(
    state: MiPrintUiState,
    onPickImage: () -> Unit,
    onPickPdf: () -> Unit,
    onSubmitPrint: () -> Unit,
    onCancelJob: () -> Unit,
) {
    val doc = state.selectedDocument
    val printerName = state.connectedPrinter?.name ?: "未连接"

    SmallTitle("文档预览")
    Card(
        modifier = Modifier.fillMaxWidth(),
        pressFeedbackType = PressFeedbackType.Tilt,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .squircleBackground(
                        color = MiuixTheme.colorScheme.secondaryContainer,
                        cornerRadius = 14.dp,
                    )
                    .squircleClip(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (doc?.previewBitmap != null) {
                    Image(
                        bitmap = doc.previewBitmap,
                        contentDescription = doc.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Document,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Text(
                            text = if (doc == null) "选择图片或 PDF 开始预览" else "已就绪，可直接打印",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }

            // Clean, readable summary row (never raw JSON/stack traces).
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = doc?.displayName ?: "未选择文件",
                        style = MiuixTheme.textStyles.headline1,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = if (doc != null) {
                            "$printerName · ${doc.pageCount * state.printSettings.copies} 页 · ${doc.formattedSize()}"
                        } else {
                            "目标设备：$printerName"
                        },
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                    )
                }
                StatusPill(
                    text = state.activeJob?.phase?.label ?: state.status.runState.label,
                    emphasized = state.activeJob?.phase == PrintJobPhase.PROCESSING ||
                        state.activeJob?.phase == PrintJobPhase.UPLOADING,
                )
            }

            val job = state.activeJob
            if (job != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmoothProgressBar(progress = job.progress)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = job.summary.ifBlank { job.phase.label },
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        if (job.phase in setOf(PrintJobPhase.UPLOADING, PrintJobPhase.PENDING, PrintJobPhase.PROCESSING, PrintJobPhase.PAUSED)) {
                            TextButton(
                                text = "取消任务",
                                onClick = onCancelJob,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onPickImage,
                    modifier = Modifier.weight(1f),
                ) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.Photos,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp).size(18.dp),
                        tint = MiuixTheme.colorScheme.onSecondaryVariant,
                    )
                    Text(
                        text = "选图片",
                        style = MiuixTheme.textStyles.button,
                        color = MiuixTheme.colorScheme.onSecondaryVariant,
                    )
                }
                Button(
                    onClick = onPickPdf,
                    modifier = Modifier.weight(1f),
                ) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.Document,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp).size(18.dp),
                        tint = MiuixTheme.colorScheme.onSecondaryVariant,
                    )
                    Text(
                        text = "选 PDF",
                        style = MiuixTheme.textStyles.button,
                        color = MiuixTheme.colorScheme.onSecondaryVariant,
                    )
                }
            }

            Button(
                onClick = onSubmitPrint,
                enabled = state.connectedPrinter != null && doc != null && !state.isSubmittingJob,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(
                    text = if (state.isSubmittingJob) "正在发送…" else "开始打印",
                    style = MiuixTheme.textStyles.button,
                    color = MiuixTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun PrintParametersSection(
    state: MiPrintUiState,
    model: PrinterModel,
    onQualityChange: (PrintQuality) -> Unit,
    onCopiesChange: (Int) -> Unit,
    onPaperSizeChange: (PaperSize) -> Unit,
    onColorModeChange: (ColorMode) -> Unit,
    onOrientationChange: (PageOrientation) -> Unit,
    onScaleChange: (PrintScale) -> Unit,
    onDensityChange: (PrintDensity) -> Unit,
    onDuplexChange: (Boolean) -> Unit,
    onCollateChange: (Boolean) -> Unit,
    onReverseOrderChange: (Boolean) -> Unit,
) {
    val settings = state.printSettings
    val paperOptions = model.supportedMediaSizes
    val colorOptions = if (model.supportsColor) ColorMode.entries else listOf(ColorMode.MONOCHROME)
    val orientationOptions = PageOrientation.entries
    val scaleOptions = PrintScale.entries
    val densityOptions = PrintDensity.entries

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SmallTitle("打印质量 (print-quality)")
        Card(modifier = Modifier.fillMaxWidth()) {
            model.supportedQualities.forEachIndexed { index, quality ->
                RadioButtonPreference(
                    title = quality.label,
                    summary = quality.description,
                    selected = settings.quality == quality,
                    onClick = { onQualityChange(quality) },
                )
                if (index < model.supportedQualities.lastIndex) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
        }

        SmallTitle("基础参数")
        Card(modifier = Modifier.fillMaxWidth()) {
            SliderPreference(
                value = settings.copies.toFloat(),
                onValueChange = { onCopiesChange(it.roundToInt()) },
                title = "打印份数",
                valueText = "${settings.copies} 份",
                valueRange = 1f..20f,
                steps = 18,
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            OverlayDropdownPreference(
                items = paperOptions.map { it.label },
                selectedIndex = paperOptions.indexOf(settings.paperSize).coerceAtLeast(0),
                title = "纸张尺寸",
                onSelectedIndexChange = { idx ->
                    paperOptions.getOrNull(idx)?.let(onPaperSizeChange)
                },
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            OverlayDropdownPreference(
                items = colorOptions.map { it.label },
                selectedIndex = colorOptions.indexOf(settings.colorMode).coerceAtLeast(0),
                title = "色彩模式",
                enabled = colorOptions.size > 1,
                onSelectedIndexChange = { idx ->
                    colorOptions.getOrNull(idx)?.let(onColorModeChange)
                },
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            OverlayDropdownPreference(
                items = orientationOptions.map { it.label },
                selectedIndex = orientationOptions.indexOf(settings.orientation).coerceAtLeast(0),
                title = "打印方向",
                onSelectedIndexChange = { idx ->
                    orientationOptions.getOrNull(idx)?.let(onOrientationChange)
                },
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            OverlayDropdownPreference(
                items = scaleOptions.map { it.label },
                selectedIndex = scaleOptions.indexOf(settings.scale).coerceAtLeast(0),
                title = "页面缩放",
                onSelectedIndexChange = { idx ->
                    scaleOptions.getOrNull(idx)?.let(onScaleChange)
                },
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            OverlayDropdownPreference(
                items = densityOptions.map { it.label },
                selectedIndex = densityOptions.indexOf(settings.density).coerceAtLeast(0),
                title = "输出浓度",
                onSelectedIndexChange = { idx ->
                    densityOptions.getOrNull(idx)?.let(onDensityChange)
                },
            )
        }

        SmallTitle("排版选项")
        Card(modifier = Modifier.fillMaxWidth()) {
            SwitchPreference(
                checked = settings.duplex,
                onCheckedChange = onDuplexChange,
                title = "双面打印",
                summary = "长边翻转双面输出（需机型硬件支持）",
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            CheckboxPreference(
                checked = settings.collate,
                onCheckedChange = onCollateChange,
                title = "逐份打印",
                summary = "多份文档按完整套序输出",
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            CheckboxPreference(
                checked = settings.reverseOrder,
                onCheckedChange = onReverseOrderChange,
                title = "逆序打印",
                summary = "从最后一页开始输出",
            )
        }

        if (state.connectedPrinter == null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = "当前处于离线预览状态",
                    summary = "连接打印机后可校验参数并发送任务",
                )
            }
        }
    }
}
