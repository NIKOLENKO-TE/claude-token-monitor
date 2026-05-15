package com.claudemonitor.statusbar

import com.claudemonitor.model.TokenUsageData
import com.claudemonitor.services.ClaudeApiService
import com.claudemonitor.settings.ClaudeSettings
import com.claudemonitor.settings.ClaudeSettingsConfigurable
import com.claudemonitor.settings.S
import com.claudemonitor.settings.StatusTextFormat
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
import java.time.Instant
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.JPopupMenu
import javax.swing.SwingUtilities
import javax.swing.Timer
import java.awt.Font
import kotlin.math.sin

// Shared drawing utilities used by status bar widget and settings preview
object WidgetRenderer {
    const val D = 20
    const val STROKE = 5f
    const val GAP = 6
    const val BAR_W = 70
    const val BAR_H = 8
    const val BAR_GAP = 3
    const val TEXT_W = 34
    const val DOT_D = 6
    const val BULB_W = 14  // width of bulb element slot (fits glass + spinning arc)

    fun drawRing(g: Graphics2D, cx: Int, cy: Int, d: Int, stroke: Float, fill: Float, color: Color) {
        val inset = (stroke / 2f + 0.5f).toInt()
        val od = d - inset * 2
        val x = cx + inset
        val y = cy - d / 2 + inset
        g.stroke = BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.color = Color(color.red, color.green, color.blue, 38)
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
            val bright = Color(
                (color.red   + (255 - color.red)   * 0.4f).toInt().coerceIn(0, 255),
                (color.green + (255 - color.green) * 0.4f).toInt().coerceIn(0, 255),
                (color.blue  + (255 - color.blue)  * 0.4f).toInt().coerceIn(0, 255)
            )
            g.paint = GradientPaint(x.toFloat(), y.toFloat(), bright, x.toFloat(), (y + h).toFloat(), color)
            g.fillRoundRect(x, y, fw, h, h, h)
            g.paint = color
        }
    }

    // 4-param version — reads thresholds from settings
    fun utilizationColor(u: Float, colorLow: Color, colorMid: Color, colorHigh: Color): Color {
        val s = ClaudeSettings.getInstance()
        return utilizationColor(u, colorLow, colorMid, colorHigh, s.thresholdLowMid / 100f, s.thresholdMidHigh / 100f)
    }

    // 6-param version — explicit thresholds (used by WidgetPreviewPanel for live preview)
    fun utilizationColor(
        u: Float, colorLow: Color, colorMid: Color, colorHigh: Color,
        thrLow: Float, thrHigh: Float
    ): Color {
        val safeHigh = thrHigh.coerceAtLeast(thrLow + 0.01f)
        return when {
            u < thrLow   -> colorLow
            u < safeHigh -> lerp(colorLow, colorMid, (u - thrLow) / (safeHigh - thrLow))
            else         -> lerp(colorMid, colorHigh, ((u - safeHigh) / (1f - safeHigh).coerceAtLeast(0.01f)).coerceIn(0f, 1f))
        }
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
        panel.stopAnimTimer()
    }
}

private class ClaudeStatusPanel(private val project: Project) : JPanel() {

    private var hoverPopup: JBPopup? = null
    private val hideDelay = Timer(200) { hidePopup() }.apply { isRepeats = false }

    // Animation state
    private var animPhase = 0f
    private val animTimer = Timer(40) {
        if (isDisplayable) {
            if (ClaudeApiService.getInstance().isFetching) {
                animPhase = (animPhase + 0.2f) % (2f * Math.PI.toFloat())
                repaint()
            } else if (animPhase != 0f) {
                animPhase = 0f
                repaint()
            }
        } else {
            (it.source as Timer).stop()
        }
    }.apply { isRepeats = true; start() }

    fun stopAnimTimer() { animTimer.stop() }

    // Click target for the refresh bulb
    private var bulbClickRect: Rectangle? = null

    init {
        isOpaque = false
        border = JBUI.Borders.empty(0, 4)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)

        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    showContextMenu(e)
                } else {
                    val br = bulbClickRect
                    if (br != null && br.contains(e.point)) {
                        ClaudeApiService.getInstance().fetchNow()
                    } else {
                        ShowSettingsUtil.getInstance()
                            .showSettingsDialog(project, ClaudeSettingsConfigurable::class.java)
                    }
                }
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

    private fun showContextMenu(e: MouseEvent) {
        val menu = JPopupMenu()
        val refreshItem = javax.swing.JMenuItem(S.refreshNowMenuItem)
        refreshItem.addActionListener { ClaudeApiService.getInstance().fetchNow() }
        menu.add(refreshItem)
        menu.addSeparator()
        val settingsItem = javax.swing.JMenuItem(S.openSettings)
        settingsItem.addActionListener {
            ShowSettingsUtil.getInstance()
                .showSettingsDialog(project, ClaudeSettingsConfigurable::class.java)
        }
        menu.add(settingsItem)
        menu.show(this, e.x, e.y)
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
        if (s.showBulb) w += WidgetRenderer.BULB_W + WidgetRenderer.GAP
        val hasVisibleRing = s.elementOrder.any {
            (it == "ring5h" && s.showRing5h) || (it == "ring7d" && s.showRing7d)
        }
        if (s.showDot && !hasVisibleRing) w += WidgetRenderer.DOT_D + 4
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
        val dim   = Color(100, 100, 100)

        val statusColor = when {
            data.error != null -> Color(0xEF4444)
            data.isUnified -> WidgetRenderer.utilizationColor(data.unified5hUtilization.toFloat(), colorLow, colorMid, colorHigh)
            data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                WidgetRenderer.utilizationColor(1f - data.tokensRemaining.toFloat() / data.tokensLimit, colorLow, colorMid, colorHigh)
            else -> dim
        }

        // ── Refresh bulb (leftmost, clickable) ──────────────────────────────
        if (s.showBulb) {
            val bulbCx = x + WidgetRenderer.BULB_W / 2
            bulbClickRect = Rectangle(x, 0, WidgetRenderer.BULB_W, height)
            drawBulbIcon(g2, bulbCx, cy, statusColor)
            x += WidgetRenderer.BULB_W + WidgetRenderer.GAP
        } else {
            bulbClickRect = null
        }

        // ── Standalone dot (only if no ring visible) ─────────────────────────
        val hasVisibleRing = s.elementOrder.any {
            (it == "ring5h" && s.showRing5h) || (it == "ring7d" && s.showRing7d)
        }
        var dotDrawn = false
        if (s.showDot && !hasVisibleRing) {
            drawAnimatedDot(g2, x + WidgetRenderer.DOT_D / 2, cy, statusColor)
            x += WidgetRenderer.DOT_D + 4
            dotDrawn = true
        }

        val onlyOneBar = s.showBar5h xor s.showBar7d
        val barH  = if (onlyOneBar) WidgetRenderer.BAR_H * 2 else WidgetRenderer.BAR_H
        val bar1y = if (onlyOneBar) cy - barH / 2 else cy - WidgetRenderer.BAR_H - WidgetRenderer.BAR_GAP / 2
        val bar2y = if (onlyOneBar) cy - barH / 2 else cy + WidgetRenderer.BAR_GAP / 2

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
                    if (s.showDot && !dotDrawn) {
                        drawAnimatedDot(g2, x + WidgetRenderer.D / 2, cy, statusColor)
                        dotDrawn = true
                    }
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
                    if (s.showDot && !dotDrawn) {
                        drawAnimatedDot(g2, x + WidgetRenderer.D / 2, cy, statusColor)
                        dotDrawn = true
                    }
                    x += WidgetRenderer.D + WidgetRenderer.GAP
                }
            }
        }

        if (s.showStatusText) {
            val text = formatStatusText(data, s.textFormat)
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

    // ── Bulb icon: glass circle + base lines + spinning arc during fetch ─────
    private fun drawBulbIcon(g2: Graphics2D, cx: Int, cy: Int, color: Color) {
        val svc = ClaudeApiService.getInstance()
        val fetching = svc.isFetching
        val s = sin(animPhase.toDouble()).toFloat()

        val alpha = if (fetching) (190 + 65 * s).toInt().coerceIn(0, 255) else 230
        val r = 3        // glass radius
        val glassTop = cy - r - 2

        // Spinning outer arc while fetching (drawn first, behind the glass)
        if (fetching) {
            val arcR = r + 4
            val startAngle = (90 - Math.toDegrees(animPhase.toDouble()) * 2.5).toInt()
            val arcAlpha = (90 + 60 * s).toInt().coerceIn(0, 255)
            g2.color = Color(color.red, color.green, color.blue, arcAlpha)
            g2.stroke = BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g2.drawArc(cx - arcR, cy - arcR - 1, arcR * 2, arcR * 2, startAngle, -260)
        }

        // Glass (filled circle)
        g2.color = Color(color.red, color.green, color.blue, alpha)
        g2.fillOval(cx - r, glassTop, r * 2, r * 2)

        // Base lines (2 shrinking horizontal bars below the glass)
        val baseY = glassTop + r * 2 + 1
        val savedStroke = g2.stroke
        g2.stroke = BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g2.drawLine(cx - 3, baseY,     cx + 3, baseY)
        g2.drawLine(cx - 2, baseY + 2, cx + 2, baseY + 2)
        g2.stroke = savedStroke
    }

    // ── Dot inside ring: pulses when fetching ────────────────────────────────
    private fun drawAnimatedDot(g2: Graphics2D, cx: Int, cy: Int, color: Color) {
        val baseR = WidgetRenderer.DOT_D / 2
        if (ClaudeApiService.getInstance().isFetching) {
            val s = sin(animPhase.toDouble()).toFloat()
            val r = (baseR * (1f + 0.35f * s)).toInt().coerceAtLeast(1)
            val alpha = (185 + 70 * s).toInt().coerceIn(0, 255)
            g2.color = Color(color.red, color.green, color.blue, alpha)
            g2.fillOval(cx - r, cy - r, r * 2, r * 2)
        } else {
            g2.color = color
            g2.fillOval(cx - baseR, cy - baseR, baseR * 2, baseR * 2)
        }
    }

    private fun formatStatusText(data: TokenUsageData, fmt: StatusTextFormat): String {
        if (data.error != null) return "!"
        return when (fmt) {
            StatusTextFormat.PERCENT -> when {
                data.isUnified -> "${(data.unified5hUtilization * 100).toInt()}%"
                data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                    "${((1f - data.tokensRemaining.toFloat() / data.tokensLimit) * 100).toInt()}%"
                else -> "…"
            }
            StatusTextFormat.TOKENS -> when {
                data.isUnified -> "—"
                data.tokensRemaining >= 0 -> data.formatCount(data.tokensRemaining)
                else -> "…"
            }
            StatusTextFormat.RESET_TIME -> {
                val epoch = when {
                    data.isUnified && data.unified5hReset > 0 -> data.unified5hReset
                    data.tokensReset.isNotBlank() -> parseIsoEpoch(data.tokensReset)
                    else -> -1L
                }
                if (epoch > 0) {
                    val diff = epoch - System.currentTimeMillis() / 1000
                    if (diff > 0) {
                        val h = diff / 3600
                        val m = (diff % 3600) / 60
                        if (h > 0) "${h}h" else "${m}m"
                    } else "—"
                } else "…"
            }
        }
    }

    private fun parseIsoEpoch(iso: String): Long = try {
        Instant.parse(iso).epochSecond
    } catch (_: Exception) { -1L }
}
