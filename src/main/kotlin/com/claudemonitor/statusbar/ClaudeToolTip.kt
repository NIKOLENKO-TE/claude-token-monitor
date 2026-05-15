package com.claudemonitor.statusbar

import com.claudemonitor.model.TokenUsageData
import com.claudemonitor.settings.S
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.*
import java.time.Instant
import javax.swing.JPanel
import javax.swing.Timer

internal class ClaudePopupContent(private val data: TokenUsageData) : JPanel() {

    companion object {
        private const val RING_D = 38
        private const val RING_STROKE = 8f
        private const val RING_SIDE_W = RING_D + 14  // ring diameter + gap to bar area
        private const val CONTENT_W = 280            // total content width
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
        val h = if (data.isUnified || data.tokensRemaining >= 0) 150 else 38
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

        var y = ins.top

        // Title — spans full width
        g2.font = base.deriveFont(Font.BOLD, 12f)
        val titleFm = g2.fontMetrics
        g2.color = fg
        g2.drawString("Claude AI Pro Usage Limits", ins.left, y + titleFm.ascent)
        y += titleFm.height + 5

        // Separator
        g2.color = sep
        g2.stroke = BasicStroke(1f)
        g2.drawLine(ins.left, y, width - ins.right, y)
        y += 10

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

        // Draw large rings on sides, centered in bars area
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

        g2.dispose()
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

    private fun utilizationColor(u: Float): Color = when {
        u < 0.8f  -> Color(0x22C55E)
        u < 0.95f -> lerp(Color(0x22C55E), Color(0xF59E0B), (u - 0.8f) / 0.15f)
        else      -> lerp(Color(0xF59E0B), Color(0xEF4444), ((u - 0.95f) / 0.05f).coerceIn(0f, 1f))
    }

    private fun lerp(a: Color, b: Color, t: Float) = Color(
        (a.red   + (b.red   - a.red)   * t).toInt().coerceIn(0, 255),
        (a.green + (b.green - a.green) * t).toInt().coerceIn(0, 255),
        (a.blue  + (b.blue  - a.blue)  * t).toInt().coerceIn(0, 255)
    )

    private fun formatTimeRemaining(epochSeconds: Long): String {
        val diff = epochSeconds - Instant.now().epochSecond
        if (diff <= 0) return S.soon
        val hours = diff / 3600
        val minutes = (diff % 3600) / 60
        return S.resetsIn(hours, minutes)
    }
}
