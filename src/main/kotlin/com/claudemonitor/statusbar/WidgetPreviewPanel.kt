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
    var barsAsRings = false
    var elementOrder = mutableListOf("ring5h", "bars", "ring7d")
    var colorLow  = Color(0x22C55E)
    var colorMid  = Color(0xF59E0B)
    var colorHigh = Color(0xEF4444)
    var thresholdLowMid  = 80
    var thresholdMidHigh = 95
    var ringStroke = 5
    var indicatorStroke = 2
    var colorError = Color(0xEF4444)
    var colorIdle  = Color(0x646464)
    var barLength = 70
    var barThickness = 20
    var statusTextFontSize = 11
    var badgeTransparent = false
    var showPercentSign = true
    var elementSpacing = 6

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

        val D           = WidgetRenderer.D
        val GAP         = elementSpacing
        val BAR_H       = WidgetRenderer.BAR_H
        val BAR_GAP     = WidgetRenderer.BAR_GAP
        val STROKE      = ringStroke.toFloat()
        val DOT_D       = WidgetRenderer.DOT_D
        val INDICATOR_D = WidgetRenderer.INDICATOR_D

        val thrLow  = thresholdLowMid  / 100f
        val thrHigh = thresholdMidHigh / 100f

        val cy = height / 2
        val onlyOneBar = showBar5h xor showBar7d
        val barH  = if (onlyOneBar) barThickness else BAR_H
        val bar1y = if (onlyOneBar) cy - barThickness / 2 else cy - BAR_H - BAR_GAP / 2
        val bar2y = cy + BAR_GAP / 2

        // Calculate total width for centering
        var totalW = 0
        if (showDot) totalW += INDICATOR_D + 4
        for (id in elementOrder) {
            when (id) {
                "ring5h" -> if (showRing5h) totalW += D + GAP
                "ring7d" -> if (showRing7d) totalW += D + GAP
                "bars"   -> if (barsAsRings) {
                    if (showBar5h) totalW += D + GAP
                    if (showBar7d) totalW += D + GAP
                } else {
                    if (showBar5h || showBar7d) totalW += barLength + GAP
                }
            }
        }
        if (showStatusText) {
            val badgeFM = getFontMetrics(font.deriveFont(Font.BOLD, statusTextFontSize.toFloat()))
            totalW += badgeFM.stringWidth("99%") + WidgetRenderer.TEXT_PAD_H + GAP
        }
        if (totalW > GAP) totalW -= GAP

        var x = ((width - totalW) / 2).coerceAtLeast(4)

        // Status ring indicator (always shown when enabled)
        if (showDot) {
            val c = WidgetRenderer.utilizationColor(FILL_LOW, colorLow, colorMid, colorHigh, thrLow, thrHigh)
            WidgetRenderer.drawStatusIndicator(g2, x + INDICATOR_D / 2, cy, c, 0f, false, indicatorStroke.toFloat())
            x += INDICATOR_D + 4
        }

        for (id in elementOrder) {
            when (id) {
                "ring5h" -> if (showRing5h) {
                    val color = WidgetRenderer.utilizationColor(FILL_LOW, colorLow, colorMid, colorHigh, thrLow, thrHigh)
                    WidgetRenderer.drawRing(g2, x, cy, D, STROKE, FILL_LOW, color)
                    x += D + GAP
                }
                "bars" -> if (barsAsRings) {
                    if (showBar5h) {
                        val color = WidgetRenderer.utilizationColor(FILL_LOW, colorLow, colorMid, colorHigh, thrLow, thrHigh)
                        WidgetRenderer.drawRing(g2, x, cy, D, STROKE, FILL_LOW, color)
                        x += D + GAP
                    }
                    if (showBar7d) {
                        val color = WidgetRenderer.utilizationColor(FILL_MID, colorLow, colorMid, colorHigh, thrLow, thrHigh)
                        WidgetRenderer.drawRing(g2, x, cy, D, STROKE, FILL_MID, color)
                        x += D + GAP
                    }
                } else if (showBar5h || showBar7d) {
                    if (showBar5h) {
                        val color = WidgetRenderer.utilizationColor(FILL_LOW, colorLow, colorMid, colorHigh, thrLow, thrHigh)
                        WidgetRenderer.drawBar(g2, x, bar1y, barLength, barH, FILL_LOW, color)
                    }
                    if (showBar7d) {
                        val color = WidgetRenderer.utilizationColor(FILL_MID, colorLow, colorMid, colorHigh, thrLow, thrHigh)
                        WidgetRenderer.drawBar(g2, x, bar2y, barLength, barH, FILL_MID, color)
                    }
                    x += barLength + GAP
                }
                "ring7d" -> if (showRing7d) {
                    val color = WidgetRenderer.utilizationColor(FILL_HIGH, colorLow, colorMid, colorHigh, thrLow, thrHigh)
                    WidgetRenderer.drawRing(g2, x, cy, D, STROKE, 1f - FILL_HIGH, color)
                    x += D + GAP
                }
            }
        }

        if (showStatusText) {
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB)
            g2.font = font.deriveFont(Font.BOLD, statusTextFontSize.toFloat())
            val fm = g2.fontMetrics
            val text = if (showPercentSign) "42%" else "42"
            val bw = fm.stringWidth(text) + WidgetRenderer.TEXT_PAD_H
            val bh = WidgetRenderer.D
            val by = cy - bh / 2
            val baseColor = WidgetRenderer.utilizationColor(FILL_LOW, colorLow, colorMid, colorHigh, thrLow, thrHigh)
            val tx = x + (bw - fm.stringWidth(text)) / 2
            val ty = by + (bh - fm.height) / 2 + fm.ascent
            if (badgeTransparent) {
                g2.paint = baseColor
            } else {
                val badgeBot = Color(baseColor.red, baseColor.green, baseColor.blue, 220)
                val badgeTop = Color(
                    (baseColor.red   + (255 - baseColor.red)   * 0.4f).toInt().coerceIn(0, 255),
                    (baseColor.green + (255 - baseColor.green) * 0.4f).toInt().coerceIn(0, 255),
                    (baseColor.blue  + (255 - baseColor.blue)  * 0.4f).toInt().coerceIn(0, 255),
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

}
