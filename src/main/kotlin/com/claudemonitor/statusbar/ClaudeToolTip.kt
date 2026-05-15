package com.claudemonitor.statusbar

import com.claudemonitor.model.TokenUsageData
import com.claudemonitor.services.ClaudeApiService
import com.claudemonitor.services.HistoryPoint
import com.claudemonitor.settings.ClaudeSettings
import com.claudemonitor.settings.S
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.*
import java.time.Instant
import javax.swing.JButton
import javax.swing.JPanel
import javax.swing.Timer

internal class ClaudePopupContent(private val data: TokenUsageData) : JPanel(BorderLayout()) {

    private val contentPanel = ContentPanel(data)

    init {
        isOpaque = false
        add(contentPanel, BorderLayout.CENTER)

        val refreshBtn = JButton(S.refreshNow).apply {
            isFocusable = false
            addActionListener { ClaudeApiService.getInstance().fetchNow() }
        }
        val btnRow = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 2)).apply {
            isOpaque = false
            border = JBUI.Borders.empty(0, 10, 4, 10)
            add(refreshBtn)
        }
        add(btnRow, BorderLayout.SOUTH)
    }

    private class ContentPanel(private val data: TokenUsageData) : JPanel() {

        companion object {
            private const val RING_D = 38
            private const val RING_STROKE = 8f
            private const val RING_SIDE_W = RING_D + 14
            private const val CONTENT_W = 280
            private const val BARS_W = CONTENT_W - RING_SIDE_W * 2
        }

        private var anim = 0f
        private val ticker = Timer(16) { e ->
            anim = (anim + 0.055f).coerceAtMost(1f)
            repaint()
            if (anim >= 1f) (e.source as Timer).stop()
        }

        init {
            isOpaque = false
            border = JBUI.Borders.empty(10, 14, 12, 14)
        }

        override fun addNotify() {
            super.addNotify()
            anim = 0f
            ticker.restart()
        }

        override fun removeNotify() {
            super.removeNotify()
            ticker.stop()
        }

        override fun getPreferredSize(): Dimension {
            val ins = insets
            val accountLabel = ClaudeSettings.getInstance().accountLabel
            val hasData = data.isUnified || data.tokensRemaining >= 0
            val hasInfo = data.modelId.isNotBlank() || data.connectionType.isNotBlank()
            val h = if (!hasData) 38 else {
                var v = 140
                if (accountLabel.isNotBlank()) v += 18
                if (hasInfo) v += 20
                if (data.isUnified && data.unifiedStatus.isNotBlank()) v += 20
                if (ClaudeApiService.getInstance().history.size >= 3) v += 58
                v
            }
            return Dimension(CONTENT_W + ins.left + ins.right, h + ins.top + ins.bottom)
        }

        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            val g2 = g.create() as Graphics2D
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB)
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

            val ins = insets
            val fg  = UIUtil.getLabelForeground()
            val dim = JBColor(Color(0x787878), Color(0xA0A0A0))
            val sep = JBColor(Color(0xD0D0D0), Color(0x454545))
            val base = UIUtil.getLabelFont()

            val barsLeft  = ins.left + RING_SIDE_W
            val barsRight = width - ins.right - RING_SIDE_W
            val accountLabel = ClaudeSettings.getInstance().accountLabel

            var y = ins.top

            // Title
            g2.font = base.deriveFont(Font.BOLD, 12f)
            val titleFm = g2.fontMetrics
            g2.color = fg
            val title = if (data.isUnified) S.popupTitleOAuth else S.popupTitleApiKey
            g2.drawString(title, ins.left, y + titleFm.ascent)
            y += titleFm.height + 3

            // Account label (if set)
            if (accountLabel.isNotBlank()) {
                g2.font = base.deriveFont(Font.PLAIN, 10f)
                val almFm = g2.fontMetrics
                g2.color = dim
                g2.drawString(accountLabel, ins.left, y + almFm.ascent)
                y += almFm.height + 4
            } else {
                y += 2
            }

            // Separator
            g2.color = sep
            g2.stroke = BasicStroke(1f)
            g2.drawLine(ins.left, y, width - ins.right, y)
            y += 10

            // Model + connection type
            val hasData = data.isUnified || data.tokensRemaining >= 0
            if (hasData && (data.modelId.isNotBlank() || data.connectionType.isNotBlank())) {
                g2.font = base.deriveFont(Font.PLAIN, 10f)
                val fm = g2.fontMetrics
                g2.color = dim
                val parts = listOfNotNull(
                    data.modelId.takeIf { it.isNotBlank() },
                    data.connectionType.takeIf { it.isNotBlank() }
                )
                g2.drawString(parts.joinToString("  ·  "), ins.left, y + fm.ascent)
                y += fm.height + 6
            }

            // Status badge (OAuth only)
            if (data.isUnified && data.unifiedStatus.isNotBlank()) {
                val statusStr = data.unifiedStatus.replace("_", " ")
                val dotColor = when {
                    "hard" in data.unifiedStatus -> Color(0xEF4444)
                    "soft" in data.unifiedStatus || ("limit" in data.unifiedStatus && "within" !in data.unifiedStatus) -> Color(0xF59E0B)
                    else -> Color(0x22C55E)
                }
                g2.color = dotColor
                g2.fillOval(ins.left, y + 2, 8, 8)
                g2.font = base.deriveFont(Font.PLAIN, 10f)
                val fm = g2.fontMetrics
                g2.color = dim
                g2.drawString(statusStr, ins.left + 13, y + fm.ascent)
                y += fm.height + 6
            }

            val barsStartY = y
            val eased = easeOut(anim)

            when {
                data.isUnified -> {
                    val u5h = data.unified5hUtilization.toFloat().coerceIn(0f, 1f)
                    val u7d = data.unified7dUtilization.toFloat().coerceIn(0f, 1f)
                    val r5h = if (data.unified5hReset > 0) formatTimeRemaining(data.unified5hReset) else "—"
                    val r7d = if (data.unified7dReset > 0) formatTimeRemaining(data.unified7dReset) else "—"
                    y = drawSection(g2, base, barsLeft, barsRight, y, S.session5h, u5h, r5h, eased, fg, dim)
                    y += 10
                    y = drawSection(g2, base, barsLeft, barsRight, y, S.weekly7d, u7d, r7d, eased, fg, dim)
                }
                data.tokensRemaining >= 0 -> {
                    val fTok = if (data.tokensLimit > 0)
                        (data.tokensRemaining.toFloat() / data.tokensLimit).coerceIn(0f, 1f) else 0f
                    val fReq = if (data.requestsLimit > 0)
                        (data.requestsRemaining.toFloat() / data.requestsLimit).coerceIn(0f, 1f) else 0f
                    y = drawSection(g2, base, barsLeft, barsRight, y, S.tokens, fTok,
                        "${data.formatCount(data.tokensRemaining)} / ${data.formatCount(data.tokensLimit)}",
                        eased, fg, dim)
                    y += 10
                    y = drawSection(g2, base, barsLeft, barsRight, y, S.requests, fReq,
                        "${data.formatCount(data.requestsRemaining)} / ${data.formatCount(data.requestsLimit)}",
                        eased, fg, dim)
                }
                else -> {
                    g2.font = base.deriveFont(Font.PLAIN, 11f)
                    val fm = g2.fontMetrics
                    g2.color = dim
                    g2.drawString(S.waitingForData, ins.left, y + fm.ascent)
                    y += fm.height
                }
            }

            // Large rings on sides
            if (data.isUnified || data.tokensRemaining >= 0) {
                val barsEndY = y
                val ringCy = (barsStartY + barsEndY) / 2

                val leftFill:  Float
                val rightFill: Float
                val leftUtil:  Float
                val rightUtil: Float

                if (data.isUnified) {
                    val now = System.currentTimeMillis() / 1000
                    leftUtil  = data.unified5hUtilization.toFloat().coerceIn(0f, 1f)
                    rightUtil = data.unified7dUtilization.toFloat().coerceIn(0f, 1f)
                    leftFill  = (if (data.unified5hReset > 0)
                        (data.unified5hReset - now).toFloat() / (5 * 3600)
                    else 1f - leftUtil).coerceIn(0f, 1f)
                    rightFill = (if (data.unified7dReset > 0)
                        (data.unified7dReset - now).toFloat() / (7 * 24 * 3600)
                    else 1f - rightUtil).coerceIn(0f, 1f)
                } else {
                    leftUtil  = if (data.tokensLimit  > 0) 1f - data.tokensRemaining.toFloat()  / data.tokensLimit  else 0f
                    rightUtil = if (data.requestsLimit > 0) 1f - data.requestsRemaining.toFloat() / data.requestsLimit else 0f
                    leftFill  = (1f - leftUtil).coerceIn(0f, 1f)
                    rightFill = (1f - rightUtil).coerceIn(0f, 1f)
                }

                val leftLabel  = if (data.isUnified) S.bar5hLabel else S.tokShort
                val rightLabel = if (data.isUnified) S.bar7dLabel else S.reqShort
                drawLargeRing(g2, ins.left,                    ringCy, leftFill  * eased, utilizationColor(leftUtil),  leftLabel,  base)
                drawLargeRing(g2, width - ins.right - RING_D, ringCy, rightFill * eased, utilizationColor(rightUtil), rightLabel, base)
            }

            // Sparkline
            val hist = ClaudeApiService.getInstance().history
            if ((data.isUnified || data.tokensRemaining >= 0) && hist.size >= 3) {
                val chartH  = 28
                val chartX  = ins.left
                val chartW  = width - ins.left - ins.right
                val marginL = 20
                val marginR = 28

                y += 6
                g2.color = sep
                g2.stroke = BasicStroke(1f)
                g2.drawLine(chartX, y, chartX + chartW, y)
                y += 6

                g2.color = JBColor(Color(0xF2F2F2), Color(0x252525))
                g2.fillRoundRect(chartX, y, chartW, chartH, 4, 4)

                g2.font = base.deriveFont(Font.PLAIN, 8f)
                val fm8 = g2.fontMetrics
                g2.color = dim
                g2.drawString("100%", chartX + 2, y + fm8.ascent)
                g2.drawString("0%",   chartX + 2, y + chartH - 2)

                val pts5h = hist.map { it.util5h }
                val pts7d = hist.map { it.util7d }
                val last5h = pts5h.lastOrNull() ?: 0f
                val last7d = pts7d.lastOrNull() ?: 0f
                val c5h = utilizationColor(last5h)
                val c7d = Color(0x60A5FA)
                val endX = chartX + chartW - marginR + 3
                g2.font = base.deriveFont(Font.BOLD, 8f)
                val fm8b = g2.fontMetrics

                drawSparkline(g2, chartX + marginL, y, chartW - marginL - marginR, chartH, pts5h, c5h)
                val endText5h = if (data.isUnified) "${(last5h * 100).toInt()}%"
                                else data.formatCount(data.tokensRemaining)
                val endY5h = (y + chartH - last5h.coerceIn(0f, 1f) * (chartH - 2))
                    .toInt().coerceIn(y + fm8b.ascent, y + chartH - 1)
                g2.color = c5h
                g2.drawString(endText5h, endX, endY5h)

                if (data.isUnified && hist.any { it.util7d > 0f }) {
                    drawSparkline(g2, chartX + marginL, y, chartW - marginL - marginR, chartH, pts7d, c7d)
                    val endText7d = "${(last7d * 100).toInt()}%"
                    val endY7d = (y + chartH - last7d.coerceIn(0f, 1f) * (chartH - 2))
                        .toInt().coerceIn(y + fm8b.ascent, y + chartH - 1)
                    g2.color = c7d
                    g2.drawString(endText7d, endX, endY7d)
                }

                y += chartH + 4

                g2.font = base.deriveFont(Font.PLAIN, 9f)
                val fm9 = g2.fontMetrics
                g2.color = dim
                val summary = if (data.isUnified)
                    "5h: ${(last5h * 100).toInt()}%  ·  7d: ${(last7d * 100).toInt()}%"
                else
                    "${data.formatCount(data.tokensRemaining)} / ${data.formatCount(data.tokensLimit)} remaining"
                g2.drawString(summary, chartX, y + fm9.ascent)
            }

            g2.dispose()
        }

        private fun drawSparkline(g2: Graphics2D, x: Int, y: Int, w: Int, h: Int, points: List<Float>, color: Color) {
            if (points.size < 2) return
            g2.stroke = BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g2.color = color
            val step = w.toFloat() / (points.size - 1)
            val xPts = IntArray(points.size) { i -> x + (i * step).toInt() }
            val yPts = IntArray(points.size) { i -> y + h - (points[i].coerceIn(0f, 1f) * (h - 2)).toInt() }
            g2.drawPolyline(xPts, yPts, points.size)
        }

        private fun drawLargeRing(g: Graphics2D, cx: Int, cy: Int, fill: Float, color: Color, label: String, font: Font) {
            val inset = (RING_STROKE / 2f + 0.5f).toInt()
            val od = RING_D - inset * 2
            val x  = cx + inset
            val y  = cy - RING_D / 2 + inset
            g.stroke = BasicStroke(RING_STROKE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.color = Color(128, 128, 128, 55)
            g.drawOval(x, y, od, od)
            if (fill > 0.005f) {
                g.color = color
                g.drawArc(x, y, od, od, 90, -(fill * 360).toInt())
            }
            val labelFont = font.deriveFont(Font.BOLD, 9f)
            val fm = g.getFontMetrics(labelFont)
            g.font = labelFont
            g.color = JBColor(Color(0x555555), Color(0xAAAAAA))
            g.drawString(label, cx + (RING_D - fm.stringWidth(label)) / 2, cy + RING_D / 2 + fm.ascent + 2)
        }

        private fun drawSection(
            g2: Graphics2D, base: Font,
            startX: Int, endX: Int, startY: Int,
            label: String, fill: Float, caption: String, anim: Float,
            fg: Color, secondary: Color
        ): Int {
            var y = startY
            val barW = endX - startX

            g2.font = base.deriveFont(Font.BOLD, 11f)
            val boldFm = g2.fontMetrics
            g2.color = fg
            g2.drawString(label, startX, y + boldFm.ascent)

            val pct = "${(fill * 100).toInt()}${S.percentUsed}"
            g2.font = base.deriveFont(Font.PLAIN, 10f)
            val pctFm = g2.fontMetrics
            g2.color = secondary
            g2.drawString(pct, endX - pctFm.stringWidth(pct), y + boldFm.ascent)

            y += boldFm.height + 3

            val barH = 7
            g2.color = JBColor(Color(0xE2E2E2), Color(0x383838))
            g2.fillRoundRect(startX, y, barW, barH, barH, barH)

            val filled = (fill * anim).coerceIn(0f, 1f)
            if (filled > 0.01f) {
                val fw = (barW * filled).toInt().coerceAtLeast(barH)
                g2.color = utilizationColor(fill)
                g2.fillRoundRect(startX, y, fw, barH, barH, barH)
            }
            y += barH + 5

            g2.font = base.deriveFont(Font.PLAIN, 10f)
            val capFm = g2.fontMetrics
            g2.color = secondary
            g2.drawString(caption, startX, y + capFm.ascent)
            y += capFm.height

            return y
        }

        private fun easeOut(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)

        private fun utilizationColor(u: Float): Color {
            val s = ClaudeSettings.getInstance()
            return WidgetRenderer.utilizationColor(u, s.colorLow, s.colorMid, s.colorHigh)
        }

        private fun formatTimeRemaining(epochSeconds: Long): String {
            val diff = epochSeconds - Instant.now().epochSecond
            if (diff <= 0) return S.soon
            val hours = diff / 3600
            val minutes = (diff % 3600) / 60
            return S.resetsIn(hours, minutes)
        }
    }
}
