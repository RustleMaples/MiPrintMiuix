package io.rustlemaples.miprint.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import io.rustlemaples.miprint.ui.components.SmoothProgressBar
import io.rustlemaples.miprint.ui.components.StatusPill
import io.rustlemaples.miprint.viewmodel.MiPrintUiState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
fun CalibrationWizardScreen(
    state: MiPrintUiState,
    onBack: () -> Unit,
    onStartCalibration: () -> Unit,
    onRefreshStatus: () -> Unit,
    onDismissSession: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val session = state.calibrationSession

    Scaffold(
        topBar = {
            TopAppBar(
                title = "喷头校准",
                subtitle = state.connectedPrinter?.name ?: "未连接",
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Back,
                            contentDescription = "返回",
                            modifier = Modifier.size(22.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .overScrollVertical(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
                start = 12.dp,
                end = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SmallTitle("校准步骤") }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title = "1. 打印校准测试页",
                        summary = "请在进纸盒中装入一张空白 A4 普通纸",
                        startAction = {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Tune,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 12.dp).size(22.dp),
                                tint = MiuixTheme.colorScheme.primary,
                            )
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    BasicComponent(
                        title = "2. 放置到扫描玻璃板",
                        summary = "当设备提示 ScanRequested 时，将打印面朝下放至扫描台并盖好上盖",
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    BasicComponent(
                        title = "3. 自动完成对齐",
                        summary = "轮询 /Calibration/Session 直到返回 CalibrationValid 或 Completed",
                    )
                }
            }

            item { SmallTitle("当前进度") }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = session?.readableStatus ?: "等待开始",
                                style = MiuixTheme.textStyles.headline1,
                                color = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            StatusPill(
                                text = when {
                                    session == null -> "就绪"
                                    session.isError -> "异常"
                                    session.isFinished -> "已完成"
                                    else -> "进行中"
                                },
                                emphasized = session != null && !session.isError,
                            )
                        }
                        SmoothProgressBar(progress = session?.progress ?: 0f)
                        if (session != null) {
                            Text(
                                text = "状态标记：${session.calibrationState.ifBlank { session.jobState.ifBlank { "—" } }}",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Button(
                                onClick = onStartCalibration,
                                enabled = state.connectedPrinter != null && !state.isStartingCalibration,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            ) {
                                Text(
                                    text = if (state.isStartingCalibration) "启动中…" else "开始校准",
                                    style = MiuixTheme.textStyles.button,
                                    color = MiuixTheme.colorScheme.onPrimary,
                                )
                            }
                            if (session != null && !session.isFinished) {
                                Button(
                                    onClick = onRefreshStatus,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = "刷新进度",
                                        style = MiuixTheme.textStyles.button,
                                        color = MiuixTheme.colorScheme.onSecondaryVariant,
                                    )
                                }
                            } else if (session != null) {
                                Button(
                                    onClick = onDismissSession,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = "重置状态",
                                        style = MiuixTheme.textStyles.button,
                                        color = MiuixTheme.colorScheme.onSecondaryVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
