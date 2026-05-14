package com.claudemonitor.statusbar

import com.claudemonitor.services.ClaudeApiService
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

class ClaudeStatusBarWidget(private val project: Project) : CustomStatusBarWidget {

    companion object {
        const val WIDGET_ID = "ClaudeTokenMonitor"
    }

    private val panel = ClaudeStatusPanel(project)
    private val updateListener: () -> Unit = {
        SwingUtilities.invokeLater { panel.repaint() }
    }

    override fun ID() = WIDGET_ID
    override fun getComponent(): JComponent = panel

    override fun install(statusBar: StatusBar) {
        ClaudeApiService.getInstance().addListener(updateListener)
        ClaudeApiService.getInstance().startPolling()
    }

    override fun dispose() {
        ClaudeApiService.getInstance().removeListener(updateListener)
        // Нет явной отписки от настроек, если будет messageBus — добавить
    }
}

private class ClaudeStatusPanel(private val project: Project) : JPanel() {

    companion object {
        private const val D = 20
        private const val STROKE = 6f
        private const val GAP = 6
        private const val BAR_W = 70 //76
        private const val BAR_H = 9 //5
        private const val BAR_GAP = 3
    }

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

    override fun getPreferredSize(): Dimension =
        Dimension(D + GAP + BAR_W + GAP + D + insets.left + insets.right, super.getPreferredSize().height)

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

        val fixedOrder = listOf("ring5h", "bars", "ring7d")
        val showRing5h = true
        val showRing7d = true
        val showBar5h = true
        val showBar7d = true
        val colorLow = Color(0x22C55E)
        val colorMid = Color(0xF59E0B)
        val colorHigh = Color(0xEF4444)

        val data = com.claudemonitor.services.ClaudeApiService.getInstance().lastData
        val cy = height / 2
        val xStart = insets.left
        val gap = GAP
        var x = xStart
        val bar1y = cy - BAR_H - BAR_GAP / 2
        val bar2y = cy + BAR_GAP / 2
        val dim = Color(100, 100, 100)

        for (id in fixedOrder) {
            when (id) {
                "ring5h" -> if (showRing5h) {
                    val fill = when {
                        data.error != null -> 0f
                        data.isUnified -> {
                            val now = System.currentTimeMillis() / 1000
                            if (data.unified5hReset > 0)
                                ((data.unified5hReset - now).toFloat() / (5 * 3600)).coerceIn(0f, 1f)
                            else (1f - data.unified5hUtilization.toFloat()).coerceIn(0f, 1f)
                        }
                        data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                            (data.tokensRemaining.toFloat() / data.tokensLimit).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    val color = when {
                        data.error != null -> Color(0xEF4444)
                        data.isUnified -> utilizationColor(data.unified5hUtilization.toFloat(), colorLow, colorMid, colorHigh)
                        data.tokensRemaining >= 0 && data.tokensLimit > 0 -> utilizationColor(1f - (data.tokensRemaining.toFloat() / data.tokensLimit), colorLow, colorMid, colorHigh)
                        else -> dim
                    }
                    drawRing(g2, x, cy, fill, color)
                    x += D + gap
                }
                "bars" -> if (showBar5h || showBar7d) {
                    // 5h bar
                    if (showBar5h) {
                        val fill = when {
                            data.error != null -> 0f
                            data.isUnified -> data.unified5hUtilization.toFloat().coerceIn(0f, 1f)
                            data.tokensRemaining >= 0 && data.tokensLimit > 0 -> (1f - data.tokensRemaining.toFloat() / data.tokensLimit).coerceIn(0f, 1f)
                            else -> 0f
                        }
                        val color = when {
                            data.error != null -> Color(0xEF4444)
                            data.isUnified -> utilizationColor(data.unified5hUtilization.toFloat(), colorLow, colorMid, colorHigh)
                            data.tokensRemaining >= 0 && data.tokensLimit > 0 -> utilizationColor(1f - (data.tokensRemaining.toFloat() / data.tokensLimit), colorLow, colorMid, colorHigh)
                            else -> dim
                        }
                        drawBar(g2, x, bar1y, fill, color)
                    }
                    // 7d bar
                    if (showBar7d) {
                        val fill = when {
                            data.error != null -> 0f
                            data.isUnified -> data.unified7dUtilization.toFloat().coerceIn(0f, 1f)
                            else -> 0f
                        }
                        val color = when {
                            data.error != null -> Color(0xEF4444)
                            data.isUnified -> utilizationColor(data.unified7dUtilization.toFloat(), colorLow, colorMid, colorHigh)
                            else -> dim
                        }
                        drawBar(g2, x, bar2y, fill, color)
                    }
                    x += BAR_W + gap
                }
                "ring7d" -> if (showRing7d) {
                    val fill = when {
                        data.error != null -> 0f
                        data.isUnified -> {
                            val now = System.currentTimeMillis() / 1000
                            if (data.unified7dReset > 0)
                                ((data.unified7dReset - now).toFloat() / (7 * 24 * 3600)).coerceIn(0f, 1f)
                            else (1f - data.unified7dUtilization.toFloat()).coerceIn(0f, 1f)
                        }
                        else -> 0f
                    }
                    val color = when {
                        data.error != null -> Color(0xEF4444)
                        data.isUnified -> utilizationColor(data.unified7dUtilization.toFloat(), colorLow, colorMid, colorHigh)
                        else -> dim
                    }
                    drawRing(g2, x, cy, fill, color)
                    x += D + gap
                }
            }
        }

        g2.dispose()
    }

    private fun utilizationColor(utilization: Float, colorLow: Color, colorMid: Color, colorHigh: Color): Color = when {
        utilization < 0.8f  -> colorLow
        utilization < 0.95f -> lerp(colorLow, colorMid, (utilization - 0.8f) / 0.15f)
        else                -> lerp(colorMid, colorHigh, ((utilization - 0.95f) / 0.05f).coerceIn(0f, 1f))
    }

    private fun drawRing(g: Graphics2D, cx: Int, cy: Int, fill: Float, color: Color) {
        val inset = (STROKE / 2f + 0.5f).toInt()
        val od = D - inset * 2
        val x = cx + inset
        val y = cy - D / 2 + inset

        g.color = Color(128, 128, 128, 55)
        g.stroke = BasicStroke(STROKE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.drawOval(x, y, od, od)

        if (fill > 0.005f) {
            g.color = color
            g.drawArc(x, y, od, od, 90, -(fill * 360).toInt())
        }
    }

    private fun drawBar(g: Graphics2D, x: Int, y: Int, fill: Float, color: Color) {
        val arc = BAR_H
        g.color = Color(128, 128, 128, 55)
        g.fillRoundRect(x, y, BAR_W, BAR_H, arc, arc)
        if (fill > 0.01f) {
            val filledW = (BAR_W * fill).toInt().coerceAtLeast(arc)
            g.color = color
            g.fillRoundRect(x, y, filledW, BAR_H, arc, arc)
        }
    }


    private fun lerp(a: Color, b: Color, t: Float) = Color(
        (a.red   + (b.red   - a.red)   * t).toInt().coerceIn(0, 255),
        (a.green + (b.green - a.green) * t).toInt().coerceIn(0, 255),
        (a.blue  + (b.blue  - a.blue)  * t).toInt().coerceIn(0, 255)
    )
}
