package com.claudemonitor.statusbar

import com.intellij.ui.JBColor
import java.awt.*
import java.awt.Font
import javax.swing.JPanel

class WidgetPreviewPanel : JPanel() {

    // Live-editable preview state — set by settings panel, not from ClaudeSettings
    var showRing5h = true
    var showRing7d = true
    var showBar5h  = true
    var showBar7d  = true
    var showStatusText = false
    var showDot    = true
    var showBulb   = true
    var elementOrder = mutableListOf("ring5h", "bars", "ring7d")
    var colorLow  = Color(0x22C55E)
    var colorMid  = Color(0xF59E0B)
    var colorHigh = Color(0xEF4444)
    var thresholdLowMid  = 80
    var thresholdMidHigh = 95

    // Fixed demo fill values to show all three color zones
    private val FILL_LOW  = 0.42f
    private val FILL_MID  = 0.87f
    private val FILL_HIGH = 0.97f

    init {
        isOpaque = true
        preferredSize = Dimension(300, 34)
        minimumSize   = Dimension(80, 34)
        maximumSize   = Dimension(Int.MAX_VALUE, 34)
    }

    fun refresh() { repaint() }

    override fun paintComponent(g: Graphics) {
        val bg = JBColor(Color(0xEBEBEB), Color(0x2B2B2B))
        g.color = bg
        g.fillRect(0, 0, width, height)

        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

        val D      = WidgetRenderer.D
        val GAP    = WidgetRenderer.GAP
        val BAR_W  = WidgetRenderer.BAR_W
        val BAR_H  = WidgetRenderer.BAR_H
        val BAR_GAP = WidgetRenderer.BAR_GAP
        val STROKE = WidgetRenderer.STROKE
        val DOT_D  = WidgetRenderer.DOT_D
        val BULB_W = WidgetRenderer.BULB_W

        val thrLow  = thresholdLowMid  / 100f
        val thrHigh = thresholdMidHigh / 100f

        val cy = height / 2
        val onlyOneBar = showBar5h xor showBar7d
        val barH  = if (onlyOneBar) BAR_H * 2 else BAR_H
        val bar1y = if (onlyOneBar) cy - barH / 2 else cy - BAR_H - BAR_GAP / 2
        val bar2y = if (onlyOneBar) cy - barH / 2 else cy + BAR_GAP / 2

        val hasVisibleRing = elementOrder.any {
            (it == "ring5h" && showRing5h) || (it == "ring7d" && showRing7d)
        }

        // Calculate total width for centering
        var totalW = 0
        if (showBulb) totalW += BULB_W + GAP
        if (showDot && !hasVisibleRing) totalW += DOT_D + 4
        for (id in elementOrder) {
            when (id) {
                "ring5h" -> if (showRing5h) totalW += D + GAP
                "ring7d" -> if (showRing7d) totalW += D + GAP
                "bars"   -> if (showBar5h || showBar7d) totalW += BAR_W + GAP
            }
        }
        if (showStatusText) totalW += WidgetRenderer.TEXT_W + GAP
        if (totalW > GAP) totalW -= GAP

        var x = ((width - totalW) / 2).coerceAtLeast(4)
        var dotDrawn = false

        // Bulb (leftmost)
        if (showBulb) {
            val bulbColor = WidgetRenderer.utilizationColor(FILL_LOW, colorLow, colorMid, colorHigh, thrLow, thrHigh)
            drawStaticBulb(g2, x + BULB_W / 2, cy, bulbColor)
            x += BULB_W + GAP
        }

        // Standalone dot (if no rings)
        if (showDot && !hasVisibleRing) {
            val baseR = DOT_D / 2
            val c = WidgetRenderer.utilizationColor(FILL_LOW, colorLow, colorMid, colorHigh, thrLow, thrHigh)
            g2.color = c
            g2.fillOval(x, cy - baseR, baseR * 2, baseR * 2)
            x += DOT_D + 4
            dotDrawn = true
        }

        for (id in elementOrder) {
            when (id) {
                "ring5h" -> if (showRing5h) {
                    val color = WidgetRenderer.utilizationColor(FILL_LOW, colorLow, colorMid, colorHigh, thrLow, thrHigh)
                    WidgetRenderer.drawRing(g2, x, cy, D, STROKE, FILL_LOW, color)
                    if (showDot && !dotDrawn) {
                        val baseR = DOT_D / 2
                        g2.color = color
                        g2.fillOval(x + D / 2 - baseR, cy - baseR, baseR * 2, baseR * 2)
                        dotDrawn = true
                    }
                    x += D + GAP
                }
                "bars" -> if (showBar5h || showBar7d) {
                    if (showBar5h) {
                        val color = WidgetRenderer.utilizationColor(FILL_LOW, colorLow, colorMid, colorHigh, thrLow, thrHigh)
                        WidgetRenderer.drawBar(g2, x, bar1y, BAR_W, barH, FILL_LOW, color)
                    }
                    if (showBar7d) {
                        val color = WidgetRenderer.utilizationColor(FILL_MID, colorLow, colorMid, colorHigh, thrLow, thrHigh)
                        WidgetRenderer.drawBar(g2, x, bar2y, BAR_W, barH, FILL_MID, color)
                    }
                    x += BAR_W + GAP
                }
                "ring7d" -> if (showRing7d) {
                    val color = WidgetRenderer.utilizationColor(FILL_HIGH, colorLow, colorMid, colorHigh, thrLow, thrHigh)
                    WidgetRenderer.drawRing(g2, x, cy, D, STROKE, 1f - FILL_HIGH, color)
                    if (showDot && !dotDrawn) {
                        val baseR = DOT_D / 2
                        g2.color = color
                        g2.fillOval(x + D / 2 - baseR, cy - baseR, baseR * 2, baseR * 2)
                        dotDrawn = true
                    }
                    x += D + GAP
                }
            }
        }

        if (showStatusText) {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB)
            g2.font = font.deriveFont(Font.BOLD, 10f)
            val color = WidgetRenderer.utilizationColor(FILL_LOW, colorLow, colorMid, colorHigh, thrLow, thrHigh)
            g2.color = color
            val fm = g2.fontMetrics
            g2.drawString("42%", x, cy + fm.ascent / 2 - 1)
        }

        g2.dispose()
    }

    private fun drawStaticBulb(g2: Graphics2D, cx: Int, cy: Int, color: Color) {
        val r = 3
        val glassTop = cy - r - 2
        g2.color = Color(color.red, color.green, color.blue, 230)
        g2.fillOval(cx - r, glassTop, r * 2, r * 2)
        val baseY = glassTop + r * 2 + 1
        val savedStroke = g2.stroke
        g2.stroke = BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g2.drawLine(cx - 3, baseY,     cx + 3, baseY)
        g2.drawLine(cx - 2, baseY + 2, cx + 2, baseY + 2)
        g2.stroke = savedStroke
    }
}
