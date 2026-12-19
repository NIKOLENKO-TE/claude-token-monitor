package com.claudemonitor.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.credentialStore.CredentialAttributes
import com.intellij.credentialStore.generateServiceName
import com.intellij.ide.passwordSafe.PasswordSafe
import com.intellij.util.xmlb.annotations.OptionTag
import com.intellij.util.xmlb.annotations.Transient
import java.awt.Color

enum class StatusTextFormat {
    PERCENT, TOKENS, RESET_TIME;
    override fun toString(): String = when (this) {
        PERCENT    -> S.textFormatPercent
        TOKENS     -> S.textFormatTokens
        RESET_TIME -> S.textFormatResetTime
    }
}

enum class ChartTimeInterval {
    SESSION, MIN10, HOUR1, HOUR5;
    override fun toString(): String = when (this) {
        SESSION -> S.chartIntervalSession
        MIN10   -> S.chartInterval10min
        HOUR1   -> S.chartInterval1h
        HOUR5   -> S.chartInterval5h
    }
}

@State(name = "ClaudeSettings", storages = [Storage("claude-token-monitor.xml")])
@Service(Service.Level.APP)
class ClaudeSettings : PersistentStateComponent<ClaudeSettings.State> {

    data class State(
        /** In memory only: the key itself lives in the IDE password store (see [ClaudeSettings.apiKey]). */
        @get:Transient var apiKey: String = "",
        /** Read-only bridge for versions up to 1.0.141, which kept the key in plain XML under "apiKey". */
        @get:OptionTag("apiKey") var legacyApiKey: String = "",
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
        var elementSpacing: Int = 2,
        var logoRotSpeed: Float = 0.06f,
        var logoBreatheAmp: Float = 0.26f,
        var logoBreatheSpeed: Float = 1.15f,
        var logoGlitchFreq: Float = 0.12f,
        var logoNoiseCount: Int = 14,
        var logoParticleCount: Int = 5,
        var logoTrailLen: Int = 5,
        var logoOrbitSpeed: Float = 2.6f,
        var logoMarbleCount: Int = 3,
        var popupHideDelayMs: Int = 3000,
        var chartTimeInterval: String = ChartTimeInterval.SESSION.name,
        var showChart: Boolean = true,
        var chartShow5hUsage: Boolean = true,
        var chartShow5hLeft: Boolean = true,
        var chartShow7dUsage: Boolean = true,
        var chartShow7dLeft: Boolean = true,
        var chartColor5hUsage: Int = 0x22C55E,
        var chartColor5hLeft: Int = 0xA78BFA,
        var chartColor7dUsage: Int = 0x60A5FA,
        var chartColor7dLeft: Int = 0xFB923C,
        var hasDonated: Boolean = false,
        var donorUsername: String = "",
    )

    private var myState = State()

    /** The key or OAuth token. Kept in the IDE password store (Keychain on macOS), never in claude-token-monitor.xml. */
    var apiKey: String
        get() = myState.apiKey
        set(value) {
            if (value == myState.apiKey) return
            myState.apiKey = value
            storeKey(value)
        }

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

    var logoRotSpeed: Float
        get() = myState.logoRotSpeed.coerceIn(0.01f, 0.30f)
        set(value) { myState.logoRotSpeed = value.coerceIn(0.01f, 0.30f) }

    var logoBreatheAmp: Float
        get() = myState.logoBreatheAmp.coerceIn(0.00f, 0.50f)
        set(value) { myState.logoBreatheAmp = value.coerceIn(0.00f, 0.50f) }

    var logoBreatheSpeed: Float
        get() = myState.logoBreatheSpeed.coerceIn(0.10f, 3.00f)
        set(value) { myState.logoBreatheSpeed = value.coerceIn(0.10f, 3.00f) }

    var logoGlitchFreq: Float
        get() = myState.logoGlitchFreq.coerceIn(0.00f, 1.00f)
        set(value) { myState.logoGlitchFreq = value.coerceIn(0.00f, 1.00f) }

    var logoNoiseCount: Int
        get() = myState.logoNoiseCount.coerceIn(0, 50)
        set(value) { myState.logoNoiseCount = value.coerceIn(0, 50) }

    var logoParticleCount: Int
        get() = myState.logoParticleCount.coerceIn(0, 20)
        set(value) { myState.logoParticleCount = value.coerceIn(0, 20) }

    var logoTrailLen: Int
        get() = myState.logoTrailLen.coerceIn(0, 20)
        set(value) { myState.logoTrailLen = value.coerceIn(0, 20) }

    var logoOrbitSpeed: Float
        get() = myState.logoOrbitSpeed.coerceIn(0.50f, 10.00f)
        set(value) { myState.logoOrbitSpeed = value.coerceIn(0.50f, 10.00f) }

    var logoMarbleCount: Int
        get() = myState.logoMarbleCount.coerceIn(0, 10)
        set(value) { myState.logoMarbleCount = value.coerceIn(0, 10) }

    var popupHideDelayMs: Int
        get() = myState.popupHideDelayMs.coerceIn(500, 30000)
        set(value) { myState.popupHideDelayMs = value.coerceIn(500, 30000) }

    var chartTimeInterval: ChartTimeInterval
        get() = ChartTimeInterval.entries.find { it.name == myState.chartTimeInterval } ?: ChartTimeInterval.SESSION
        set(value) { myState.chartTimeInterval = value.name }

    var showChart: Boolean
        get() = myState.showChart
        set(value) { myState.showChart = value }

    var chartShow5hUsage: Boolean
        get() = myState.chartShow5hUsage
        set(value) { myState.chartShow5hUsage = value }

    var chartShow5hLeft: Boolean
        get() = myState.chartShow5hLeft
        set(value) { myState.chartShow5hLeft = value }

    var chartShow7dUsage: Boolean
        get() = myState.chartShow7dUsage
        set(value) { myState.chartShow7dUsage = value }

    var chartShow7dLeft: Boolean
        get() = myState.chartShow7dLeft
        set(value) { myState.chartShow7dLeft = value }

    var chartColor5hUsage: Color
        get() = Color(myState.chartColor5hUsage)
        set(value) { myState.chartColor5hUsage = value.rgb and 0xFFFFFF }

    var chartColor5hLeft: Color
        get() = Color(myState.chartColor5hLeft)
        set(value) { myState.chartColor5hLeft = value.rgb and 0xFFFFFF }

    var chartColor7dUsage: Color
        get() = Color(myState.chartColor7dUsage)
        set(value) { myState.chartColor7dUsage = value.rgb and 0xFFFFFF }

    var chartColor7dLeft: Color
        get() = Color(myState.chartColor7dLeft)
        set(value) { myState.chartColor7dLeft = value.rgb and 0xFFFFFF }

    var hasDonated: Boolean
        get() = myState.hasDonated
        set(value) { myState.hasDonated = value }

    var donorUsername: String
        get() = myState.donorUsername
        set(value) { myState.donorUsername = value }

    override fun getState(): State = myState
    override fun loadState(state: State) {
        val previousKey = myState.apiKey
        myState = state
        when {
            // a settings snapshot restored by the settings page (Cancel) already carries the key in memory;
            // put it back in the store if something on the page had changed or cleared it
            myState.apiKey.isNotEmpty() -> {
                myState.legacyApiKey = ""
                if (myState.apiKey != previousKey) storeKey(myState.apiKey)
            }
            // first start after 1.0.141: move the plain-text key into the password store
            myState.legacyApiKey.isNotEmpty() -> {
                myState.apiKey = myState.legacyApiKey
                myState.legacyApiKey = ""
                storeKey(myState.apiKey)
            }
            else -> myState.apiKey = readKey()
        }
        // Migrate legacy single threshold to the new per-window fields
        if (myState.notifyThreshold5h == 0 && myState.notifyThreshold > 0) {
            myState.notifyThreshold5h = myState.notifyThreshold
        }
    }

    override fun noStateLoaded() {
        myState.apiKey = readKey()
    }

    companion object {
        private val keyAttributes = CredentialAttributes(generateServiceName("Claude Token Monitor", "apiKey"))

        private fun readKey(): String =
            runCatching { PasswordSafe.instance.getPassword(keyAttributes) }.getOrNull().orEmpty()

        private fun storeKey(value: String) {
            runCatching { PasswordSafe.instance.setPassword(keyAttributes, value.ifEmpty { null }) }
        }

        /** Removes the stored key; used when the plugin is uninstalled. */
        fun forgetKey() = storeKey("")

        fun getInstance(): ClaudeSettings =
            ApplicationManager.getApplication().getService(ClaudeSettings::class.java)

        fun defaultState(): State = State()
    }
}
