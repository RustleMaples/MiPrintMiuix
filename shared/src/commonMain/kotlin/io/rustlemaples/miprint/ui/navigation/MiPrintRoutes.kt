package io.rustlemaples.miprint.ui.navigation

import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavKey

@Serializable
sealed interface MiPrintRoute : NavKey {
    @Serializable
    data object Main : MiPrintRoute

    @Serializable
    data object CalibrationWizard : MiPrintRoute

    @Serializable
    data object ProtocolDiagnostics : MiPrintRoute
}

enum class MainTab(
    val label: String,
    val title: String,
) {
    DEVICES("设备", "设备与连接"),
    PRINT("打印", "打印预览"),
    SETTINGS("设置", "设备与维护"),
}
