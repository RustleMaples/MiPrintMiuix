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
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import io.rustlemaples.miprint.ui.components.BentoActionCard
import io.rustlemaples.miprint.ui.components.LocalBottomChromePadding
import io.rustlemaples.miprint.ui.components.LocalRailCenterObstructionStart
import io.rustlemaples.miprint.ui.components.LocalRailTitleAlpha
import io.rustlemaples.miprint.ui.components.SmoothProgressBar
import io.rustlemaples.miprint.ui.components.StatusPill
import io.rustlemaples.miprint.ui.components.miuixPageHorizontalInsets
import io.rustlemaples.miprint.ui.components.miuixPageTopBarInsets
import io.rustlemaples.miprint.ui.components.rememberMiPrintBackdrop
import io.rustlemaples.miprint.viewmodel.MiPrintUiState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTabRow
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Next
import top.yukonga.miuix.kmp.icon.symbol.Photos
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import kotlin.math.roundToInt

@Composable
fun PrintPreviewScreen(
    state: MiPrintUiState,
    isWideLayout: Boolean,
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
    onSelectPreviewPage: (Int) -> Unit,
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
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberMiPrintBackdrop()
    val bottomChrome = LocalBottomChromePadding.current
    val model = state.connectedPrinter?.model ?: PrinterModel.GENERIC_IPP

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = "打印预览",
                subtitle = state.selectedDocument?.let { "${it.sourceFormatLabel} · ${it.pageCount} 页" }
                    ?: "支持 DOC / DOCX / PDF / 图片",
                expandable = !isWideLayout,
                progressiveBlur = true,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                titleAlpha = LocalRailTitleAlpha.current,
                centerObstructionStart = LocalRailCenterObstructionStart.current(),
                contentModifier = Modifier.miuixPageTopBarInsets(),
                defaultWindowInsetsPadding = false,
            )
        },
        popupHost = {},
        contentWindowInsets = miuixPageHorizontalInsets(),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
        ) {
            if (isWideLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .scrollEndHaptic()
                            .overScrollVertical()
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        overscrollEffect = null,
                        contentPadding = PaddingValues(top = 12.dp, bottom = bottomChrome + 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            PreviewCardSection(
                                state = state,
                                backdrop = backdrop,
                                onSelectPreviewPage = onSelectPreviewPage,
                                onSubmitPrint = onSubmitPrint,
                                onCancelJob = onCancelJob,
                            )
                        }
                        item {
                            PickerBentoRow(onPickImage = onPickImage, onPickDocument = onPickDocument)
                        }
                    }
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .scrollEndHaptic()
                            .overScrollVertical()
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        overscrollEffect = null,
                        contentPadding = PaddingValues(top = 12.dp, bottom = bottomChrome + 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            PrintParametersGroup(
                                state = state,
                                model = model,
                                backdrop = backdrop,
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
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollEndHaptic()
                        .overScrollVertical()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    overscrollEffect = null,
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + 12.dp,
                        bottom = bottomChrome + 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Box(Modifier.padding(horizontal = 12.dp)) {
                            PreviewCardSection(
                                state = state,
                                backdrop = backdrop,
                                onSelectPreviewPage = onSelectPreviewPage,
                                onSubmitPrint = onSubmitPrint,
                                onCancelJob = onCancelJob,
                            )
                        }
                    }
                    item {
                        Box(Modifier.padding(horizontal = 12.dp)) {
                            PickerBentoRow(onPickImage = onPickImage, onPickDocument = onPickDocument)
                        }
                    }
                    item {
                        PrintParametersGroup(
                            state = state,
                            model = model,
                            backdrop = backdrop,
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
                }
            }
        }
    }
}

@Composable
private fun PreviewCardSection(
    state: MiPrintUiState,
    backdrop: LayerBackdrop?,
    onSelectPreviewPage: (Int) -> Unit,
    onSubmitPrint: () -> Unit,
    onCancelJob: () -> Unit,
) {
    val doc = state.selectedDocument
    val printerName = state.connectedPrinter?.name ?: "未连接"
    val previewPages = doc?.previewPages.orEmpty()
    val safeIndex = state.previewPageIndex.coerceIn(0, (previewPages.size - 1).coerceAtLeast(0))
    val currentBitmap = previewPages.getOrNull(safeIndex) ?: doc?.previewBitmap

    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(16.dp),
        pressFeedbackType = PressFeedbackType.Tilt,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .squircleBackground(
                        color = MiuixTheme.colorScheme.secondaryContainer,
                        cornerRadius = 16.dp,
                    )
                    .squircleClip(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    state.documentLoading -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            InfiniteProgressIndicator()
                            Text(
                                text = "正在排版并生成预览…",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                    currentBitmap != null -> {
                        Image(
                            bitmap = currentBitmap,
                            contentDescription = doc?.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(8.dp),
                        )
                    }
                    else -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Document,
                                contentDescription = null,
                                modifier = Modifier.size(38.dp),
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Text(
                                text = "支持图片、PDF、DOC、DOCX、XLSX、PPTX",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }

            if (previewPages.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(
                        onClick = { if (safeIndex > 0) onSelectPreviewPage(safeIndex - 1) },
                        backdrop = backdrop,
                    ) {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Back,
                            contentDescription = "上一页",
                            modifier = Modifier.size(18.dp),
                            tint = if (safeIndex > 0) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.disabledOnSurface,
                        )
                    }
                    StatusPill(text = "第 ${safeIndex + 1} / ${doc?.pageCount ?: previewPages.size} 页")
                    GlassIconButton(
                        onClick = { if (safeIndex < previewPages.lastIndex) onSelectPreviewPage(safeIndex + 1) },
                        backdrop = backdrop,
                    ) {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Next,
                            contentDescription = "下一页",
                            modifier = Modifier.size(18.dp),
                            tint = if (safeIndex < previewPages.lastIndex) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.disabledOnSurface,
                        )
                    }
                }
            }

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
                    text = doc?.sourceFormatLabel ?: state.status.runState.label,
                    emphasized = doc != null,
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
                            TextButton(text = "取消任务", onClick = onCancelJob)
                        }
                    }
                }
            }

            TextButton(
                text = if (state.isSubmittingJob) "正在发送…" else "开始打印",
                onClick = onSubmitPrint,
                enabled = state.connectedPrinter != null && doc != null && !state.isSubmittingJob && !state.documentLoading,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
    }
}

@Composable
private fun PickerBentoRow(
    onPickImage: () -> Unit,
    onPickDocument: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BentoActionCard(
            symbol = MiuixIcons.Symbol.Photos,
            title = "选择图片",
            summary = "支持多张自动合并 PDF",
            modifier = Modifier.weight(1f),
            accent = true,
            onClick = onPickImage,
        )
        BentoActionCard(
            symbol = MiuixIcons.Symbol.Document,
            title = "选择文档",
            summary = "PDF / DOCX / DOC / 表格",
            modifier = Modifier.weight(1f),
            onClick = onPickDocument,
        )
    }
}

@Composable
private fun PrintParametersGroup(
    state: MiPrintUiState,
    model: PrinterModel,
    backdrop: LayerBackdrop?,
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
    val qualityList = model.supportedQualities
    val selectedQualityIndex = qualityList.indexOf(settings.quality).coerceAtLeast(0)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallTitle("打印质量 (print-quality)")
        Box(modifier = Modifier.padding(horizontal = 12.dp)) {
            GlassTabRow(
                tabs = qualityList.map { it.label },
                selectedIndex = selectedQualityIndex,
                onSelect = { idx -> qualityList.getOrNull(idx)?.let(onQualityChange) },
                backdrop = backdrop,
            )
        }
        Text(
            text = settings.quality.description,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(horizontal = 24.dp),
        )

        SmallTitle("基础参数")
        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            SliderPreference(
                value = settings.copies.toFloat(),
                onValueChange = { onCopiesChange(it.roundToInt()) },
                title = "打印份数",
                valueText = "${settings.copies} 份",
                valueRange = 1f..20f,
                steps = 18,
            )
            GlassDropdownPreference(
                items = paperOptions.map { it.label },
                selectedIndex = paperOptions.indexOf(settings.paperSize).coerceAtLeast(0),
                title = "纸张尺寸",
                backdrop = backdrop,
                onSelectedIndexChange = { idx -> paperOptions.getOrNull(idx)?.let(onPaperSizeChange) },
            )
            GlassDropdownPreference(
                items = colorOptions.map { it.label },
                selectedIndex = colorOptions.indexOf(settings.colorMode).coerceAtLeast(0),
                title = "色彩模式",
                backdrop = backdrop,
                enabled = colorOptions.size > 1,
                onSelectedIndexChange = { idx -> colorOptions.getOrNull(idx)?.let(onColorModeChange) },
            )
            GlassDropdownPreference(
                items = orientationOptions.map { it.label },
                selectedIndex = orientationOptions.indexOf(settings.orientation).coerceAtLeast(0),
                title = "打印方向",
                backdrop = backdrop,
                onSelectedIndexChange = { idx -> orientationOptions.getOrNull(idx)?.let(onOrientationChange) },
            )
            GlassDropdownPreference(
                items = scaleOptions.map { it.label },
                selectedIndex = scaleOptions.indexOf(settings.scale).coerceAtLeast(0),
                title = "页面缩放",
                backdrop = backdrop,
                onSelectedIndexChange = { idx -> scaleOptions.getOrNull(idx)?.let(onScaleChange) },
            )
            GlassDropdownPreference(
                items = densityOptions.map { it.label },
                selectedIndex = densityOptions.indexOf(settings.density).coerceAtLeast(0),
                title = "输出浓度",
                backdrop = backdrop,
                onSelectedIndexChange = { idx -> densityOptions.getOrNull(idx)?.let(onDensityChange) },
            )
        }

        SmallTitle("排版选项")
        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            SwitchPreference(
                checked = settings.duplex,
                onCheckedChange = onDuplexChange,
                title = "双面打印",
                summary = "长边翻转双面输出（需机型支持）",
            )
            CheckboxPreference(
                checked = settings.collate,
                onCheckedChange = onCollateChange,
                title = "逐份打印",
                summary = "多份文档按完整套序输出",
            )
            CheckboxPreference(
                checked = settings.reverseOrder,
                onCheckedChange = onReverseOrderChange,
                title = "逆序打印",
                summary = "从最后一页开始输出",
            )
        }

        if (state.connectedPrinter == null) {
            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                BasicComponent(
                    title = "当前处于离线预览状态",
                    summary = "连接打印机后可校验参数并发送打印任务",
                )
            }
        }
    }
}
