package io.rustlemaples.miprint.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import io.rustlemaples.miprint.protocol.model.ProtocolLogEntry
import io.rustlemaples.miprint.ui.components.StatusPill
import io.rustlemaples.miprint.ui.components.rememberMiPrintBackdrop
import io.rustlemaples.miprint.viewmodel.MiPrintUiState
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/**
 * Secondary diagnostics route: keeps raw IPP/LEDM/MIoT XML/JSON payloads cleanly separated
 * from the primary user-facing screens.
 */
@Composable
fun ProtocolDiagnosticsScreen(
    state: MiPrintUiState,
    onBack: () -> Unit,
    onClearLogs: () -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberMiPrintBackdrop()

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = "协议交互日志",
                subtitle = "${state.protocolLogs.size} 条记录",
                progressiveBlur = true,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    GlassIconButton(onClick = onBack, backdrop = backdrop) {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Back,
                            contentDescription = "返回",
                            modifier = Modifier.size(20.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
                actions = {
                    GlassIconButton(onClick = onClearLogs, backdrop = backdrop) {
                        Symbol(
                            symbol = MiuixIcons.Symbol.Delete,
                            contentDescription = "清空",
                            modifier = Modifier.size(20.dp),
                            tint = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
        popupHost = {},
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEndHaptic()
                    .overScrollVertical()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                overscrollEffect = null,
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 12.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.protocolLogs.isEmpty()) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                            BasicComponent(
                                title = "暂无日志",
                                summary = "连接设备或执行打印、安静模式、校准操作后将记录通信摘要",
                            )
                        }
                    }
                } else {
                    item { SmallTitle("点击单条可展开报文详情") }
                    items(state.protocolLogs, key = { it.id }) { entry ->
                        Box(Modifier.padding(horizontal = 12.dp)) {
                            LogEntryCard(entry = entry)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogEntryCard(entry: ProtocolLogEntry) {
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = if (entry.detail.isNotBlank()) ({ expanded = !expanded }) else null,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(
                title = entry.summary,
                summary = if (entry.detail.isNotBlank() && !expanded) "点击展开详情" else null,
                endActions = {
                    StatusPill(text = "${entry.channel} · ${entry.direction.name}")
                },
            )
            if (expanded && entry.detail.isNotBlank()) {
                Text(
                    text = entry.detail,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                )
            }
        }
    }
}
