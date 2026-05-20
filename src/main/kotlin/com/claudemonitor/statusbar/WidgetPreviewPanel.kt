package com.claudemonitor.statusbar

import com.claudemonitor.model.TokenUsageData
import com.claudemonitor.settings.ClaudeSettings
import com.claudemonitor.settings.PreviewDisplayTheme
import com.claudemonitor.settings.PreviewSampleData
import com.claudemonitor.settings.StatusTextFormat
import java.awt.*
import java.time.Instant
import javax.swing.JPanel

class WidgetPreviewPanel : JPanel() {

    companion object {
        const val PREVIEW_PAD = 6

        fun contentHeight(s: ClaudeSettings): Int {
            val onlyOneBar = s.showBar5h xor s.showBar7d
            val barsH = when {
                !s.showBar5h && !s.showBar7d -> 0
                s.barsAsRings -> WidgetRenderer.D
                onlyOneBar -> s.barThickness
                else -> WidgetRenderer.BAR_H * 2 + WidgetRenderer.BAR_GAP
            }
            var h = WidgetRenderer.D
            if (s.showDot) h = maxOf(h, WidgetRenderer.INDICATOR_D)
            if (barsH > 0) h = maxOf(h, barsH)
            if (s.showStatusText) h = maxOf(h, WidgetRenderer.statusBadgeHeight())
            return h
        }

        fun previewHeight(s: ClaudeSettings): Int = contentHeight(s) + PREVIEW_PAD * 2

        /** Painted width: elements + equal padding left/right (panel is only as wide as content). */
        fun previewWidth(s: ClaudeSettings, fm: FontMetrics): Int {
            val gap = s.elementSpacing
            var totalW = 0
            if (s.showDot) totalW += WidgetRenderer.INDICATOR_D + 4
            for (id in s.elementOrder) {
                when (id) {
                    "ring5h" -> if (s.showRing5h) totalW += WidgetRenderer.D + gap
                    "ring7d" -> if (s.showRing7d) totalW += WidgetRenderer.D + gap
                    "bars"   -> if (s.barsAsRings) {
                        if (s.showBar5h) totalW += WidgetRenderer.D + gap
                        if (s.showBar7d) totalW += WidgetRenderer.D + gap
                    } else {
                        if (s.showBar5h || s.showBar7d) totalW += s.barLength + gap
                    }
                }
            }
            if (s.showStatusText) {
                val badgeFM = fm
                val sample = when (s.textFormat) {
                    StatusTextFormat.PERCENT    -> if (s.showPercentSign) "100%" else "100"
                    StatusTextFormat.TOKENS     -> "999k"
                    StatusTextFormat.RESET_TIME -> "5:59"
                }
                totalW += WidgetRenderer.statusBadgeWidth(badgeFM.stringWidth(sample)) + gap
            }
            if (totalW > gap) totalW -= gap
            return (totalW + PREVIEW_PAD * 2).coerceAtLeast(80)
        }
    }

    init {
        isOpaque = true
        val s = ClaudeSettings.getInstance()
        val h = previewHeight(s)
        val w = ClaudePopupContent.POPUP_NATURAL_W
        preferredSize = Dimension(w, h)
        minimumSize   = Dimension(w, h)
        maximumSize   = Dimension(w, h)
    }

    fun refresh() { repaint() }

    override fun paintComponent(g: Graphics) {
        g.color = PreviewDisplayTheme.widgetBackground()
        g.fillRect(0, 0, width, height)

        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

        val s = ClaudeSettings.getInstance()
        val data = PreviewSampleData.dataForSettingsPreview()

        val colorLow   = s.colorLow
        val colorMid   = s.colorMid
        val colorHigh  = s.colorHigh
        val colorError = s.colorError
        val dim        = s.colorIdle
        val gap        = s.elementSpacing

        val D           = WidgetRenderer.D
        val BAR_H       = WidgetRenderer.BAR_H
        val BAR_GAP     = WidgetRenderer.BAR_GAP
        val STROKE      = s.ringStroke.toFloat()
        val INDICATOR_D = WidgetRenderer.INDICATOR_D

        val pad = PREVIEW_PAD
        val contentH = contentHeight(s)
        val cy = height / 2
        val onlyOneBar = s.showBar5h xor s.showBar7d
        val barH  = if (onlyOneBar) s.barThickness else BAR_H
        val bar1y = if (onlyOneBar) cy - s.barThickness / 2 else cy - BAR_H - BAR_GAP / 2
        val bar2y = cy + BAR_GAP / 2

        val statusColor = when {
            data.error != null -> colorError
            data.isUnified -> WidgetRenderer.utilizationColor(data.unified5hUtilization.toFloat(), colorLow, colorMid, colorHigh)
            data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                WidgetRenderer.utilizationColor(1f - data.tokensRemaining.toFloat() / data.tokensLimit, colorLow, colorMid, colorHigh)
            else -> dim
        }

        var totalW = 0
        if (s.showDot) totalW += INDICATOR_D + 4
        for (id in s.elementOrder) {
            when (id) {
                "ring5h" -> if (s.showRing5h) totalW += D + gap
                "ring7d" -> if (s.showRing7d) totalW += D + gap
                "bars"   -> if (s.barsAsRings) {
                    if (s.showBar5h) totalW += D + gap
                    if (s.showBar7d) totalW += D + gap
                } else {
                    if (s.showBar5h || s.showBar7d) totalW += s.barLength + gap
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
            totalW += WidgetRenderer.statusBadgeWidth(badgeFM.stringWidth(sample)) + gap
        }
        if (totalW > gap) totalW -= gap

        var x = (width - totalW - pad).coerceAtLeast(pad)

        if (s.showDot) {
            WidgetRenderer.drawStatusIndicator(g2, x + INDICATOR_D / 2, cy, statusColor, 0f, false, s.indicatorStroke.toFloat())
            x += INDICATOR_D + 4
        }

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
                    WidgetRenderer.drawRing(g2, x, cy, D, STROKE, WidgetRenderer.ring5hFill(data), color)
                    x += D + gap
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
                        WidgetRenderer.drawRing(g2, x, cy, D, STROKE, WidgetRenderer.bar5hFill(data), color)
                        x += D + gap
                    }
                    if (s.showBar7d) {
                        val color = when {
                            data.error != null -> colorError
                            data.isUnified -> WidgetRenderer.utilizationColor(data.unified7dUtilization.toFloat(), colorLow, colorMid, colorHigh)
                            else -> dim
                        }
                        WidgetRenderer.drawRing(g2, x, cy, D, STROKE, WidgetRenderer.bar7dFill(data), color)
                        x += D + gap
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
                    WidgetRenderer.drawRing(g2, x, cy, D, STROKE, WidgetRenderer.ring7dFill(data), color)
                    x += D + gap
                }
            }
        }

        if (s.showStatusText) {
            val text = formatStatusText(data, s)
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB)
            g2.font = font.deriveFont(Font.BOLD, s.statusTextFontSize.toFloat())
            val fm = g2.fontMetrics
            val bw = WidgetRenderer.statusBadgeWidth(fm.stringWidth(text))
            val bh = WidgetRenderer.statusBadgeHeight()
            val by = cy - WidgetRenderer.D / 2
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

    private fun formatStatusText(data: TokenUsageData, s: ClaudeSettings): String {
        if (data.error != null) return "!"
        val pct = if (s.showPercentSign) "%" else ""
        return when (s.textFormat) {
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
                            h > 0     -> "${h}:${m.toString().padStart(2, '0')}"
                            diff < 60 -> ":${diff.toString().padStart(2, '0')}"
                            else      -> "0:${m.toString().padStart(2, '0')}"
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
