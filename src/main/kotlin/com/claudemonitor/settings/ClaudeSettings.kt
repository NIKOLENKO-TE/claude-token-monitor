package com.claudemonitor.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import java.awt.Color

enum class StatusTextFormat {
    PERCENT, TOKENS, RESET_TIME;
    override fun toString(): String = when (this) {
        PERCENT    -> S.textFormatPercent
        TOKENS     -> S.textFormatTokens
        RESET_TIME -> S.textFormatResetTime
    }
}

@State(name = "ClaudeSettings", storages = [Storage("claude-token-monitor.xml")])
@Service(Service.Level.APP)
class ClaudeSettings : PersistentStateComponent<ClaudeSettings.State> {

    data class State(
        var apiKey: String = "",
        var accountLabel: String = "",
        var refreshIntervalSeconds: Int = 30,
        var language: String = Language.EN.name,
        var showRing5h: Boolean = true,
        var showRing7d: Boolean = true,
        var showBar5h: Boolean = true,
        var showBar7d: Boolean = true,
        var elementOrder: String = "ring5h,bars,ring7d",
        var colorLow: Int = 0x22C55E,
        var colorMid: Int = 0xF59E0B,
        var colorHigh: Int = 0xEF4444,
        var showStatusText: Boolean = true,
        var notifyThreshold: Int = 0,
        var notifyThreshold5h: Int = 0,
        var notifyThreshold7d: Int = 0,
        var textFormat: String = StatusTextFormat.RESET_TIME.name,
        var thresholdLowMid: Int = 80,
        var thresholdMidHigh: Int = 95,
        var historyData: String = "",
        var chartHeight: Int = 80,
        var showDot: Boolean = true,
        var showPopupDot: Boolean = true,
        var barsAsRings: Boolean = false,
        var ringStroke: Int = 5,
        var indicatorStroke: Int = 5,
        var colorError: Int = 0xEF4444,
        var colorIdle: Int = 0x646464,
        var barLength: Int = 70,
        var barThickness: Int = 20,
        var statusTextFontSize: Int = 11,
        var showPercentSign: Boolean = true,
        var badgeTransparent: Boolean = false,
        var elementSpacing: Int = 6,
    )

    private var myState = State()

    var apiKey: String
        get() = myState.apiKey
        set(value) { myState.apiKey = value }

    var accountLabel: String
        get() = myState.accountLabel
        set(value) { myState.accountLabel = value }

    var refreshIntervalSeconds: Int
        get() = myState.refreshIntervalSeconds
        set(value) { myState.refreshIntervalSeconds = value }

    var language: Language
        get() = Language.entries.find { it.name == myState.language } ?: Language.EN
        set(value) { myState.language = value.name }

    var showRing5h: Boolean
        get() = myState.showRing5h
        set(value) { myState.showRing5h = value }

    var showRing7d: Boolean
        get() = myState.showRing7d
        set(value) { myState.showRing7d = value }

    var showBar5h: Boolean
        get() = myState.showBar5h
        set(value) { myState.showBar5h = value }

    var showBar7d: Boolean
        get() = myState.showBar7d
        set(value) { myState.showBar7d = value }

    var elementOrder: List<String>
        get() = myState.elementOrder.split(",").filter { it.isNotBlank() }
        set(value) { myState.elementOrder = value.joinToString(",") }

    var colorLow: Color
        get() = Color(myState.colorLow)
        set(value) { myState.colorLow = value.rgb and 0xFFFFFF }

    var colorMid: Color
        get() = Color(myState.colorMid)
        set(value) { myState.colorMid = value.rgb and 0xFFFFFF }

    var colorHigh: Color
        get() = Color(myState.colorHigh)
        set(value) { myState.colorHigh = value.rgb and 0xFFFFFF }

    var showStatusText: Boolean
        get() = myState.showStatusText
        set(value) { myState.showStatusText = value }

    var notifyThreshold: Int
        get() = myState.notifyThreshold
        set(value) { myState.notifyThreshold = value }

    var notifyThreshold5h: Int
        get() = myState.notifyThreshold5h
        set(value) { myState.notifyThreshold5h = value }

    var notifyThreshold7d: Int
        get() = myState.notifyThreshold7d
        set(value) { myState.notifyThreshold7d = value }

    var textFormat: StatusTextFormat
        get() = StatusTextFormat.entries.find { it.name == myState.textFormat } ?: StatusTextFormat.PERCENT
        set(value) { myState.textFormat = value.name }

    var thresholdLowMid: Int
        get() = myState.thresholdLowMid
        set(value) { myState.thresholdLowMid = value }

    var thresholdMidHigh: Int
        get() = myState.thresholdMidHigh
        set(value) { myState.thresholdMidHigh = value }

    var historyData: String
        get() = myState.historyData
        set(value) { myState.historyData = value }

    var chartHeight: Int
        get() = myState.chartHeight
        set(value) { myState.chartHeight = value }

    var showDot: Boolean
        get() = myState.showDot
        set(value) { myState.showDot = value }

    var showPopupDot: Boolean
        get() = myState.showPopupDot
        set(value) { myState.showPopupDot = value }

    var barsAsRings: Boolean
        get() = myState.barsAsRings
        set(value) { myState.barsAsRings = value }

    var ringStroke: Int
        get() = myState.ringStroke.coerceIn(1, 10)
        set(value) { myState.ringStroke = value.coerceIn(1, 10) }

    var indicatorStroke: Int
        get() = myState.indicatorStroke.coerceIn(1, 8)
        set(value) { myState.indicatorStroke = value.coerceIn(1, 8) }

    var colorError: Color
        get() = Color(myState.colorError)
        set(value) { myState.colorError = value.rgb and 0xFFFFFF }

    var colorIdle: Color
        get() = Color(myState.colorIdle)
        set(value) { myState.colorIdle = value.rgb and 0xFFFFFF }

    var barLength: Int
        get() = myState.barLength.coerceIn(20, 200)
        set(value) { myState.barLength = value.coerceIn(20, 200) }

    var barThickness: Int
        get() = myState.barThickness.coerceIn(2, 30)
        set(value) { myState.barThickness = value.coerceIn(2, 30) }

    var statusTextFontSize: Int
        get() = myState.statusTextFontSize.coerceIn(7, 20)
        set(value) { myState.statusTextFontSize = value.coerceIn(7, 20) }

    var showPercentSign: Boolean
        get() = myState.showPercentSign
        set(value) { myState.showPercentSign = value }

    var badgeTransparent: Boolean
        get() = myState.badgeTransparent
        set(value) { myState.badgeTransparent = value }

    var elementSpacing: Int
        get() = myState.elementSpacing.coerceIn(0, 20)
        set(value) { myState.elementSpacing = value.coerceIn(0, 20) }

    override fun getState(): State = myState
    override fun loadState(state: State) {
        myState = state
        // Migrate legacy single threshold to the new per-window fields
        if (myState.notifyThreshold5h == 0 && myState.notifyThreshold > 0) {
            myState.notifyThreshold5h = myState.notifyThreshold
        }
    }

    companion object {
        fun getInstance(): ClaudeSettings =
            ApplicationManager.getApplication().getService(ClaudeSettings::class.java)
    }
}
