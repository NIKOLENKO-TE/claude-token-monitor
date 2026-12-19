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
    const val GAP = 6
    const val BAR_W = 70
    const val BAR_H = 8
    const val BAR_GAP = 3
    const val TEXT_PAD_H = 8
    const val DOT_D = 8
    const val INDICATOR_D = 14

    /** Badge height matches ring bounding box (rings render 1px shorter due to stroke inset). */
    fun statusBadgeHeight(): Int = D - 1

    /** Badge width; at least [statusBadgeHeight] so short text (e.g. "!") stays circular. */
    fun statusBadgeWidth(textWidth: Int): Int = (textWidth + TEXT_PAD_H).coerceAtLeast(statusBadgeHeight())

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

    fun drawStatusIndicator(g2: Graphics2D, cx: Int, cy: Int, color: Color, phase: Float, isFetching: Boolean, stroke: Float = 1.5f, flashProgress: Float = 0f) {
        val r = INDICATOR_D / 2
        g2.stroke = BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g2.color = Color(color.red, color.green, color.blue, 80)
        g2.drawOval(cx - r, cy - r, r * 2, r * 2)
        drawDot(g2, cx, cy, color, phase, isFetching, flashProgress)
    }

    fun drawDot(g2: Graphics2D, cx: Int, cy: Int, color: Color, phase: Float, isFetching: Boolean, flashProgress: Float = 0f) {
        val baseR = DOT_D / 2
        when {
            flashProgress > 0f -> {
                val r = (baseR * (1f + 0.4f * flashProgress)).toInt().coerceAtLeast(1)
                val alpha = (180 + 75 * flashProgress).toInt().coerceIn(0, 255)
                g2.color = Color(color.red, color.green, color.blue, alpha)
                g2.fillOval(cx - r, cy - r, r * 2, r * 2)
            }
            else -> {
                val s = kotlin.math.sin(phase.toDouble()).toFloat()
                val amp        = if (isFetching) 0.35f else 0.15f
                val alphaBase  = if (isFetching) 185    else 210
                val alphaRange = if (isFetching) 70     else 25
                val r     = (baseR * (1f + amp * s)).toInt().coerceAtLeast(1)
                val alpha = (alphaBase + (alphaRange * s).toInt()).coerceIn(0, 255)
                g2.color = Color(color.red, color.green, color.blue, alpha)
                g2.fillOval(cx - r, cy - r, r * 2, r * 2)
            }
        }
    }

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

    /** OAuth 7d ring arc: time until [unified7dReset] (full ring = 7 days left). Falls back to usage only without reset epoch. */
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
        private val panels = mutableSetOf<ClaudeStatusPanel>()

        fun dismissHoverPopups() = synchronized(panels) { panels.toList().forEach { it.dismissHoverPopup() } }
    }

    private val panel = ClaudeStatusPanel(project).also { synchronized(panels) { panels.add(it) } }
    private val fetchStartListener: () -> Unit = { SwingUtilities.invokeLater { panel.wakeAnimation() } }
    private val updateListener: () -> Unit = {
        SwingUtilities.invokeLater {
            panel.triggerUpdateFlash()
            panel.invalidate()
            panel.repaint()
        }
    }

    override fun ID() = WIDGET_ID
    override fun getComponent(): JComponent = panel

    override fun install(statusBar: StatusBar) {
        ClaudeApiService.getInstance().addListener(updateListener)
        ClaudeApiService.getInstance().addFetchStartListener(fetchStartListener)
        ClaudeApiService.getInstance().startPolling()
    }

    override fun dispose() {
        synchronized(panels) { panels.remove(panel) }
        ClaudeApiService.getInstance().removeListener(updateListener)
        ClaudeApiService.getInstance().removeFetchStartListener(fetchStartListener)
        panel.stopAnimTimer()
    }
}

private class ClaudeStatusPanel(private val project: Project) : JPanel() {

    private var hoverPopup: JBPopup? = null
    private val hideDelay = Timer(3000) { hidePopup() }.apply { isRepeats = false }

    // Animation state
    private var animPhase = 0f
    @Volatile private var updateFlashProgress = 0f
    // Runs only while a poll is in flight or the update flash fades; idle, the widget does not repaint at all.
    private val animTimer = Timer(40) {
        if (isDisplayable) {
            val fetching = ClaudeApiService.getInstance().isFetching
            animPhase = (animPhase + if (fetching) 0.2f else 0.05f) % (2f * Math.PI.toFloat())
            if (updateFlashProgress > 0f) {
                updateFlashProgress = (updateFlashProgress - 0.04f).coerceAtLeast(0f)
            }
            repaint()
            if (!fetching && updateFlashProgress == 0f) (it.source as Timer).stop()
        } else {
            (it.source as Timer).stop()
        }
    }.apply { isRepeats = true; start() }

    fun stopAnimTimer() { animTimer.stop() }
    fun wakeAnimation() { if (isDisplayable && !animTimer.isRunning) animTimer.start() }
    fun triggerUpdateFlash() { updateFlashProgress = 1f; wakeAnimation() }

    // Click target for the refresh dot
    private var dotClickRect: Rectangle? = null

    init {
        isOpaque = false
        border = JBUI.Borders.empty(0, 4, 0, 1)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)

        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    showContextMenu(e)
                } else {
                    val dr = dotClickRect
                    if (dr != null && dr.contains(e.point)) {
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
                hideDelay.delay = ClaudeSettings.getInstance().popupHideDelayMs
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

    fun dismissHoverPopup() = hidePopup()

    private fun hidePopup() {
        hoverPopup?.cancel()
        hoverPopup = null
    }

    override fun getPreferredSize(): Dimension {
        val s = ClaudeSettings.getInstance()
        val gap = s.elementSpacing
        var w = insets.left + insets.right
        if (s.showDot) w += WidgetRenderer.INDICATOR_D + 4 + 5
        var trailingGap = 0
        for (id in s.elementOrder) {
            when (id) {
                "ring5h" -> if (s.showRing5h) { w += WidgetRenderer.D + gap; trailingGap = gap }
                "ring7d" -> if (s.showRing7d) { w += WidgetRenderer.D + gap; trailingGap = gap }
                "bars"   -> if (s.barsAsRings) {
                    if (s.showBar5h) { w += WidgetRenderer.D + gap; trailingGap = gap }
                    if (s.showBar7d) { w += WidgetRenderer.D + gap; trailingGap = gap }
                } else {
                    if (s.showBar5h || s.showBar7d) { w += s.barLength + gap; trailingGap = gap }
                }
            }
        }
        if (s.showStatusText) {
            val badgeFM = getFontMetrics(font.deriveFont(Font.BOLD, s.statusTextFontSize.toFloat()))
            val sample = when (s.textFormat) {
                StatusTextFormat.PERCENT    -> if (s.showPercentSign) "100%" else "100"
                StatusTextFormat.TOKENS     -> "999k"
                StatusTextFormat.RESET_TIME -> "5:59"
            }
            val bw = WidgetRenderer.statusBadgeWidth(badgeFM.stringWidth(sample))
            w += bw + gap
            trailingGap = gap
        }
        w -= trailingGap
        return Dimension(w, super.getPreferredSize().height)
    }

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        val s = ClaudeSettings.getInstance()
        val g2 = g.create() as Graphics2D
        g2.clipRect(0, 1, width, height - 2)
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

        val colorLow  = s.colorLow
        val colorMid  = s.colorMid
        val colorHigh = s.colorHigh
        val gap   = s.elementSpacing
        val data  = ClaudeApiService.getInstance().lastData
        val cy    = height / 2
        var x     = insets.left
        val colorError = s.colorError
        val dim        = s.colorIdle
        dotClickRect = null

        val statusColor = when {
            data.error != null -> colorError
            data.isUnified -> WidgetRenderer.utilizationColor(data.unified5hUtilization.toFloat(), colorLow, colorMid, colorHigh)
            data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                WidgetRenderer.utilizationColor(1f - data.tokensRemaining.toFloat() / data.tokensLimit, colorLow, colorMid, colorHigh)
            else -> dim
        }

        // ── Status ring indicator ──
        if (s.showDot) {
            dotClickRect = Rectangle(x, 0, WidgetRenderer.INDICATOR_D + 4 + 5, height)
            x += 5
            val indicCx = x + WidgetRenderer.INDICATOR_D / 2
            if (updateFlashProgress > 0f) {
                val expand = WidgetRenderer.INDICATOR_D * 0.9f * (1f - updateFlashProgress)
                val flashR = (WidgetRenderer.INDICATOR_D / 2f + expand).toInt()
                val flashAlpha = (130 * updateFlashProgress * updateFlashProgress).toInt().coerceIn(0, 130)
                g2.color = Color(statusColor.red, statusColor.green, statusColor.blue, flashAlpha)
                g2.stroke = BasicStroke(1.5f)
                g2.drawOval(indicCx - flashR, cy - flashR, flashR * 2, flashR * 2)
            }
            WidgetRenderer.drawStatusIndicator(g2, indicCx, cy, statusColor, animPhase, ClaudeApiService.getInstance().isFetching, s.indicatorStroke.toFloat(), updateFlashProgress)
            x += WidgetRenderer.INDICATOR_D + 4
        }

        val onlyOneBar = s.showBar5h xor s.showBar7d
        val barH  = if (onlyOneBar) s.barThickness else WidgetRenderer.BAR_H
        val bar1y = if (onlyOneBar) cy - s.barThickness / 2 else cy - WidgetRenderer.BAR_H - WidgetRenderer.BAR_GAP / 2
        val bar2y = cy + WidgetRenderer.BAR_GAP / 2

        for (id in s.elementOrder) {
            when (id) {
                "ring5h" -> if (s.showRing5h) {
                    val color = when {
                        data.error != null -> colorError
                        data.isUnified -> WidgetRenderer.utilizationColor(data.unified5hUtilization.toFloat(), colorLow, colorMid, colorHigh)
                        data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                            WidgetRenderer.utilizationColor(1f - data.tokensRemaining.toFloat() / data.tokensLimit, colorLow, colorMid, colorHigh)
                        else -> dim
                    }
                    WidgetRenderer.drawRing(g2, x, cy, WidgetRenderer.D, s.ringStroke.toFloat(), WidgetRenderer.ring5hFill(data), color)
                    x += WidgetRenderer.D + gap
                }
                "bars" -> if (s.barsAsRings) {
                    if (s.showBar5h) {
                        val color = when {
                            data.error != null -> colorError
                            data.isUnified -> WidgetRenderer.utilizationColor(data.unified5hUtilization.toFloat(), colorLow, colorMid, colorHigh)
                            data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                                WidgetRenderer.utilizationColor(1f - data.tokensRemaining.toFloat() / data.tokensLimit, colorLow, colorMid, colorHigh)
                            else -> dim
                        }
                        WidgetRenderer.drawRing(g2, x, cy, WidgetRenderer.D, s.ringStroke.toFloat(), WidgetRenderer.bar5hFill(data), color)
                        x += WidgetRenderer.D + gap
                    }
                    if (s.showBar7d) {
                        val color = when {
                            data.error != null -> colorError
                            data.isUnified -> WidgetRenderer.utilizationColor(data.unified7dUtilization.toFloat(), colorLow, colorMid, colorHigh)
                            else -> dim
                        }
                        WidgetRenderer.drawRing(g2, x, cy, WidgetRenderer.D, s.ringStroke.toFloat(), WidgetRenderer.bar7dFill(data), color)
                        x += WidgetRenderer.D + gap
                    }
                } else if (s.showBar5h || s.showBar7d) {
                    if (s.showBar5h) {
                        val color = when {
                            data.error != null -> colorError
                            data.isUnified -> WidgetRenderer.utilizationColor(data.unified5hUtilization.toFloat(), colorLow, colorMid, colorHigh)
                            data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                                WidgetRenderer.utilizationColor(1f - data.tokensRemaining.toFloat() / data.tokensLimit, colorLow, colorMid, colorHigh)
                            else -> dim
                        }
                        WidgetRenderer.drawBar(g2, x, bar1y, s.barLength, barH, WidgetRenderer.bar5hFill(data), color)
                    }
                    if (s.showBar7d) {
                        val color = when {
                            data.error != null -> colorError
                            data.isUnified -> WidgetRenderer.utilizationColor(data.unified7dUtilization.toFloat(), colorLow, colorMid, colorHigh)
                            else -> dim
                        }
                        WidgetRenderer.drawBar(g2, x, if (onlyOneBar) bar1y else bar2y, s.barLength, barH, WidgetRenderer.bar7dFill(data), color)
                    }
                    x += s.barLength + gap
                }
                "ring7d" -> if (s.showRing7d) {
                    val color = when {
                        data.error != null -> colorError
                        data.isUnified -> WidgetRenderer.utilizationColor(data.unified7dUtilization.toFloat(), colorLow, colorMid, colorHigh)
                        else -> dim
                    }
                    WidgetRenderer.drawRing(g2, x, cy, WidgetRenderer.D, s.ringStroke.toFloat(), WidgetRenderer.ring7dFill(data), color)
                    x += WidgetRenderer.D + gap
                }
            }
        }

        if (s.showStatusText) {
            val text = formatStatusText(data, s.textFormat)
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB)
            g2.font = font.deriveFont(Font.BOLD, s.statusTextFontSize.toFloat())
            val fm = g2.fontMetrics
            val bw = WidgetRenderer.statusBadgeWidth(fm.stringWidth(text))
            val bh = WidgetRenderer.statusBadgeHeight()
            val by = cy - WidgetRenderer.D / 2  // top stays at same position as ring bounding box
            val tx = x + (bw - fm.stringWidth(text)) / 2
            val ty = by + (bh - fm.height) / 2 + fm.ascent
            if (s.badgeTransparent) {
                g2.paint = statusColor
            } else {
                val badgeBot = Color(statusColor.red, statusColor.green, statusColor.blue, 220)
                val badgeTop = Color(
                    (statusColor.red   + (255 - statusColor.red)   * 0.4f).toInt().coerceIn(0, 255),
                    (statusColor.green + (255 - statusColor.green) * 0.4f).toInt().coerceIn(0, 255),
                    (statusColor.blue  + (255 - statusColor.blue)  * 0.4f).toInt().coerceIn(0, 255),
                    220
                )
                g2.paint = GradientPaint(x.toFloat(), by.toFloat(), badgeTop, x.toFloat(), (by + bh).toFloat(), badgeBot)
                g2.fillRoundRect(x, by, bw, bh, bh, bh)
                g2.paint = Color(0, 0, 0, 90)
                g2.drawString(text, tx + 1, ty + 1)
                g2.paint = Color.WHITE
            }
            g2.drawString(text, tx, ty)
        }

        g2.dispose()
    }

    private fun formatStatusText(data: TokenUsageData, fmt: StatusTextFormat): String {
        if (data.error != null) return "!"
        val s = ClaudeSettings.getInstance()
        val pct = if (s.showPercentSign) "%" else ""
        return when (fmt) {
            StatusTextFormat.PERCENT -> when {
                data.isUnified -> "${(data.unified5hUtilization * 100).toInt()}$pct"
                data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                    "${((1f - data.tokensRemaining.toFloat() / data.tokensLimit) * 100).toInt()}$pct"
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
                        when {
                            h > 0      -> "${h}:${m.toString().padStart(2, '0')}"
                            diff < 60  -> ":${diff.toString().padStart(2, '0')}"
                            else       -> "0:${m.toString().padStart(2, '0')}"
                        }
                    } else "—"
                } else "…"
            }
        }
    }

    private fun parseIsoEpoch(iso: String): Long = try {
        Instant.parse(iso).epochSecond
    } catch (_: Exception) { -1L }
}
