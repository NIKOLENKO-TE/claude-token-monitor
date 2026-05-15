package com.claudemonitor.statusbar

import com.claudemonitor.model.TokenUsageData
import com.claudemonitor.services.ClaudeApiService
import com.claudemonitor.settings.ClaudeSettings
import com.claudemonitor.settings.ClaudeSettingsConfigurable
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.wm.CustomStatusBarWidget
import com.intellij.openapi.wm.StatusBar
import com.intellij.ui.awt.RelativePoint
import com.intellij.util.ui.JBUI
import java.awt.*
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.SwingUtilities
import javax.swing.Timer
import java.awt.Font

// Shared drawing utilities used by status bar widget and settings preview
object WidgetRenderer {
    const val D = 20
    const val STROKE = 5f
    const val GAP = 6
    const val BAR_W = 70
    const val BAR_H = 8
    const val BAR_GAP = 3
    const val TEXT_W = 34

    fun drawRing(g: Graphics2D, cx: Int, cy: Int, d: Int, stroke: Float, fill: Float, color: Color) {
        val inset = (stroke / 2f + 0.5f).toInt()
        val od = d - inset * 2
        val x = cx + inset
        val y = cy - d / 2 + inset
        g.stroke = BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.color = Color(128, 128, 128, 55)
        g.drawOval(x, y, od, od)
        if (fill > 0.005f) {
            g.color = color
            g.drawArc(x, y, od, od, 90, -(fill * 360).toInt())
        }
    }

    fun drawBar(g: Graphics2D, x: Int, y: Int, w: Int, h: Int, fill: Float, color: Color) {
        g.color = Color(128, 128, 128, 55)
        g.fillRoundRect(x, y, w, h, h, h)
        if (fill > 0.01f) {
            val fw = (w * fill).toInt().coerceAtLeast(h)
            g.color = color
            g.fillRoundRect(x, y, fw, h, h, h)
        }
    }

    fun utilizationColor(u: Float, colorLow: Color, colorMid: Color, colorHigh: Color): Color = when {
        u < 0.8f  -> colorLow
        u < 0.95f -> lerp(colorLow, colorMid, (u - 0.8f) / 0.15f)
        else      -> lerp(colorMid, colorHigh, ((u - 0.95f) / 0.05f).coerceIn(0f, 1f))
    }

    fun lerp(a: Color, b: Color, t: Float) = Color(
        (a.red   + (b.red   - a.red)   * t).toInt().coerceIn(0, 255),
        (a.green + (b.green - a.green) * t).toInt().coerceIn(0, 255),
        (a.blue  + (b.blue  - a.blue)  * t).toInt().coerceIn(0, 255)
    )

    fun ring5hFill(data: TokenUsageData): Float = when {
        data.error != null -> 0f
        data.isUnified -> {
            val now = System.currentTimeMillis() / 1000
            if (data.unified5hReset > 0) ((data.unified5hReset - now).toFloat() / (5 * 3600)).coerceIn(0f, 1f)
            else (1f - data.unified5hUtilization.toFloat()).coerceIn(0f, 1f)
        }
        data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
            (data.tokensRemaining.toFloat() / data.tokensLimit).coerceIn(0f, 1f)
        else -> 0f
    }

    fun ring7dFill(data: TokenUsageData): Float = when {
        data.error != null -> 0f
        data.isUnified -> {
            val now = System.currentTimeMillis() / 1000
            if (data.unified7dReset > 0) ((data.unified7dReset - now).toFloat() / (7 * 24 * 3600)).coerceIn(0f, 1f)
            else (1f - data.unified7dUtilization.toFloat()).coerceIn(0f, 1f)
        }
        else -> 0f
    }

    fun bar5hFill(data: TokenUsageData): Float = when {
        data.error != null -> 0f
        data.isUnified -> data.unified5hUtilization.toFloat().coerceIn(0f, 1f)
        data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
            (1f - data.tokensRemaining.toFloat() / data.tokensLimit).coerceIn(0f, 1f)
        else -> 0f
    }

    fun bar7dFill(data: TokenUsageData): Float = when {
        data.error != null -> 0f
        data.isUnified -> data.unified7dUtilization.toFloat().coerceIn(0f, 1f)
        else -> 0f
    }
}

class ClaudeStatusBarWidget(private val project: Project) : CustomStatusBarWidget {

    companion object {
        const val WIDGET_ID = "ClaudeTokenMonitor"
    }

    private val panel = ClaudeStatusPanel(project)
    private val updateListener: () -> Unit = {
        SwingUtilities.invokeLater {
            panel.invalidate()
            panel.repaint()
        }
    }

    override fun ID() = WIDGET_ID
    override fun getComponent(): JComponent = panel

    override fun install(statusBar: StatusBar) {
        ClaudeApiService.getInstance().addListener(updateListener)
        ClaudeApiService.getInstance().startPolling()
    }

    override fun dispose() {
        ClaudeApiService.getInstance().removeListener(updateListener)
    }
}

private class ClaudeStatusPanel(private val project: Project) : JPanel() {

    private var hoverPopup: JBPopup? = null
    private val hideDelay = Timer(200) { hidePopup() }.apply { isRepeats = false }

    init {
        isOpaque = false
        border = JBUI.Borders.empty(0, 4)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)

        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                ShowSettingsUtil.getInstance()
                    .showSettingsDialog(project, ClaudeSettingsConfigurable::class.java)
            }
            override fun mouseEntered(e: MouseEvent) {
                hideDelay.stop()
                showHoverPopup()
            }
            override fun mouseExited(e: MouseEvent) {
                hideDelay.restart()
            }
        })
    }

    private fun showHoverPopup() {
        hoverPopup?.cancel()
        val content = ClaudePopupContent(ClaudeApiService.getInstance().lastData)
        val popSize = content.preferredSize
        hoverPopup = JBPopupFactory.getInstance()
            .createComponentPopupBuilder(content, null)
            .setResizable(false)
            .setRequestFocus(false)
            .setFocusable(false)
            .createPopup()
        hoverPopup!!.show(RelativePoint(this, Point(0, -popSize.height - 4)))
    }

    private fun hidePopup() {
        hoverPopup?.cancel()
        hoverPopup = null
    }

    override fun getPreferredSize(): Dimension {
        val s = ClaudeSettings.getInstance()
        var w = insets.left + insets.right
        for (id in s.elementOrder) {
            when (id) {
                "ring5h" -> if (s.showRing5h) w += WidgetRenderer.D + WidgetRenderer.GAP
                "ring7d" -> if (s.showRing7d) w += WidgetRenderer.D + WidgetRenderer.GAP
                "bars"   -> if (s.showBar5h || s.showBar7d) w += WidgetRenderer.BAR_W + WidgetRenderer.GAP
            }
        }
        if (s.showStatusText) w += WidgetRenderer.TEXT_W + WidgetRenderer.GAP
        return Dimension(w, super.getPreferredSize().height)
    }

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        val s = ClaudeSettings.getInstance()
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

        val colorLow  = s.colorLow
        val colorMid  = s.colorMid
        val colorHigh = s.colorHigh
        val data  = ClaudeApiService.getInstance().lastData
        val cy    = height / 2
        var x     = insets.left
        val onlyOneBar = s.showBar5h xor s.showBar7d
        val barH  = if (onlyOneBar) WidgetRenderer.BAR_H * 2 else WidgetRenderer.BAR_H
        val bar1y = if (onlyOneBar) cy - barH / 2 else cy - WidgetRenderer.BAR_H - WidgetRenderer.BAR_GAP / 2
        val bar2y = if (onlyOneBar) cy - barH / 2 else cy + WidgetRenderer.BAR_GAP / 2
        val dim   = Color(100, 100, 100)

        for (id in s.elementOrder) {
            when (id) {
                "ring5h" -> if (s.showRing5h) {
                    val color = when {
                        data.error != null -> Color(0xEF4444)
                        data.isUnified -> WidgetRenderer.utilizationColor(data.unified5hUtilization.toFloat(), colorLow, colorMid, colorHigh)
                        data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                            WidgetRenderer.utilizationColor(1f - data.tokensRemaining.toFloat() / data.tokensLimit, colorLow, colorMid, colorHigh)
                        else -> dim
                    }
                    WidgetRenderer.drawRing(g2, x, cy, WidgetRenderer.D, WidgetRenderer.STROKE, WidgetRenderer.ring5hFill(data), color)
                    x += WidgetRenderer.D + WidgetRenderer.GAP
                }
                "bars" -> if (s.showBar5h || s.showBar7d) {
                    if (s.showBar5h) {
                        val color = when {
                            data.error != null -> Color(0xEF4444)
                            data.isUnified -> WidgetRenderer.utilizationColor(data.unified5hUtilization.toFloat(), colorLow, colorMid, colorHigh)
                            data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                                WidgetRenderer.utilizationColor(1f - data.tokensRemaining.toFloat() / data.tokensLimit, colorLow, colorMid, colorHigh)
                            else -> dim
                        }
                        WidgetRenderer.drawBar(g2, x, bar1y, WidgetRenderer.BAR_W, barH, WidgetRenderer.bar5hFill(data), color)
                    }
                    if (s.showBar7d) {
                        val color = when {
                            data.error != null -> Color(0xEF4444)
                            data.isUnified -> WidgetRenderer.utilizationColor(data.unified7dUtilization.toFloat(), colorLow, colorMid, colorHigh)
                            else -> dim
                        }
                        WidgetRenderer.drawBar(g2, x, bar2y, WidgetRenderer.BAR_W, barH, WidgetRenderer.bar7dFill(data), color)
                    }
                    x += WidgetRenderer.BAR_W + WidgetRenderer.GAP
                }
                "ring7d" -> if (s.showRing7d) {
                    val color = when {
                        data.error != null -> Color(0xEF4444)
                        data.isUnified -> WidgetRenderer.utilizationColor(data.unified7dUtilization.toFloat(), colorLow, colorMid, colorHigh)
                        else -> dim
                    }
                    WidgetRenderer.drawRing(g2, x, cy, WidgetRenderer.D, WidgetRenderer.STROKE, WidgetRenderer.ring7dFill(data), color)
                    x += WidgetRenderer.D + WidgetRenderer.GAP
                }
            }
        }

        if (s.showStatusText) {
            val text = when {
                data.error != null -> "!"
                data.isUnified -> "${(data.unified5hUtilization * 100).toInt()}%"
                data.tokensRemaining >= 0 -> data.formatCount(data.tokensRemaining)
                else -> "…"
            }
            val color = when {
                data.error != null -> Color(0xEF4444)
                data.isUnified -> WidgetRenderer.utilizationColor(data.unified5hUtilization.toFloat(), colorLow, colorMid, colorHigh)
                data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                    WidgetRenderer.utilizationColor(1f - data.tokensRemaining.toFloat() / data.tokensLimit, colorLow, colorMid, colorHigh)
                else -> dim
            }
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB)
            g2.font = font.deriveFont(Font.BOLD, 10f)
            g2.color = color
            val fm = g2.fontMetrics
            g2.drawString(text, x, cy + fm.ascent / 2 - 1)
        }

        g2.dispose()
    }
}
