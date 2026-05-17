package com.claudemonitor.statusbar

import com.claudemonitor.model.TokenUsageData
import com.claudemonitor.services.ClaudeApiService
import com.claudemonitor.services.HistoryPoint
import com.claudemonitor.settings.ChartTimeInterval
import com.claudemonitor.settings.ClaudeSettings
import com.claudemonitor.settings.S
import com.intellij.ide.BrowserUtil
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.*
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.time.Instant
import javax.swing.JPanel
import javax.swing.Timer

internal class ClaudePopupContent(private val data: TokenUsageData) : JPanel(BorderLayout()) {

    init {
        isOpaque = false
        add(ContentPanel(data), BorderLayout.CENTER)
    }

    private class ContentPanel(private val data: TokenUsageData) : JPanel() {

        companion object {
            private const val POPUP_RING_D        = 80
            private const val POPUP_RING_4_D       = 60
            private const val RING_STROKE          = 10f
            private const val RING_4_STROKE        = 8f
            private const val POPUP_RING_SIDE_D    = 57
            private const val POPUP_SIDE_RING_STROKE = 10f
            private const val RING_SIDE_W          = POPUP_RING_SIDE_D + 8  // 65
            private const val CONTENT_W            = 310
            private const val LOGO_D               = 32
            private const val LOGO_GAP             = 8
            private const val DONATE_URL           = "https://buymeacoffee.com/nikolenkote"

            private val monoFont: Font by lazy {
                val available = GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames.toSet()
                val family = listOf("Anthropic Mono", "JetBrains Mono", "Fira Code", "Cascadia Code", "Consolas")
                    .firstOrNull { it in available } ?: Font.MONOSPACED
                Font(family, Font.PLAIN, 12)
            }
            // Font that can render emoji (☕) — system dialog font uses composite fallback; 1.5× bigger
            private val emojiFont: Font by lazy { Font(Font.DIALOG, Font.PLAIN, 14) }
        }

        private var anim = 0f
        private var dotPhase = 0f
        private var logoAngle = 0f
        private var noiseFrame = 0
        private var coffeeBounds: Rectangle? = null
        private val ticker = Timer(16) { _ ->
            var dirty = false
            if (anim < 1f) {
                anim = (anim + 0.055f).coerceAtMost(1f)
                dirty = true
            }
            val fetching = ClaudeApiService.getInstance().isFetching
            dotPhase = (dotPhase + if (fetching) 0.08f else 0.02f) % (2f * Math.PI.toFloat())
            dirty = true
            logoAngle = (logoAngle + ClaudeSettings.getInstance().logoRotSpeed) % (2f * Math.PI.toFloat())
            noiseFrame++
            if (dirty) repaint()
        }
        private val dataListener: () -> Unit = {
            javax.swing.SwingUtilities.invokeLater { repaint() }
        }

        init {
            isOpaque = false
            border = JBUI.Borders.empty(10, 14, 12, 14)
            val mouseAdapter = object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    coffeeBounds?.let { b -> if (b.contains(e.point)) BrowserUtil.browse(DONATE_URL) }
                }
                override fun mouseMoved(e: MouseEvent) {
                    cursor = if (coffeeBounds?.contains(e.point) == true)
                        Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                    else
                        Cursor.getDefaultCursor()
                }
            }
            addMouseListener(mouseAdapter)
            addMouseMotionListener(mouseAdapter)
        }

        override fun addNotify() {
            super.addNotify()
            anim = 0f
            dotPhase = 0f
            logoAngle = 0f
            noiseFrame = 0
            ticker.restart()
            ClaudeApiService.getInstance().addListener(dataListener)
        }

        override fun removeNotify() {
            super.removeNotify()
            ticker.stop()
            ClaudeApiService.getInstance().removeListener(dataListener)
        }

        override fun getPreferredSize(): Dimension {
            val ins = insets
            return Dimension(CONTENT_W + ins.left + ins.right, computeContentHeight() + ins.top + ins.bottom)
        }

        private fun computeContentHeight(): Int {
            val base = monoFont
            val s = ClaudeSettings.getInstance()
            val accountLabel = s.accountLabel
            val hasData = data.isUnified || data.tokensRemaining >= 0

            fun fm(f: Font) = getFontMetrics(f)

            var h = 0

            // Animated Claude logo
            h += LOGO_D + LOGO_GAP

            // Title
            val titleIsComposite = data.isUnified &&
                (data.connectionType.isNotBlank() || data.modelId.isNotBlank())
            h += fm(base.deriveFont(Font.BOLD, if (titleIsComposite) 10f else 12f)).height + 3

            // Account label or small gap
            h += if (accountLabel.isNotBlank()) fm(base.deriveFont(Font.PLAIN, 10f)).height + 4 else 2

            // Separator
            h += 10

            // Error state
            if (data.error != null) {
                h += fm(base.deriveFont(Font.BOLD, 11f)).height + 8
                if (data.connectionType == "Claude.ai Pro")
                    h += fm(base.deriveFont(Font.PLAIN, 10f)).height
                return h
            }

            // No data yet
            if (!hasData) {
                h += fm(base.deriveFont(Font.PLAIN, 11f)).height
                return h
            }

            // Status badge (OAuth unified only)
            if (data.isUnified && data.unifiedStatus.isNotBlank())
                h += fm(base.deriveFont(Font.PLAIN, 10f)).height + 6

            // Main content: mirrors the when-block in paintComponent
            when {
                data.isUnified && s.barsAsRings -> {
                    // drawFourRingRow: 4 × POPUP_RING_4_D rings + label below
                    val lbFm = fm(base.deriveFont(Font.BOLD, 9f))
                    h += POPUP_RING_4_D + lbFm.ascent + 4 + lbFm.descent + 6
                }
                data.isUnified -> {
                    // 2 × drawSection (no caption) + gap between them
                    val boldH = fm(base.deriveFont(Font.BOLD, 11f)).height
                    h += 2 * (boldH + 3 + POPUP_SIDE_RING_STROKE.toInt() + 5) + 10
                }
                s.barsAsRings -> {
                    // drawRingRow: 2 × POPUP_RING_D rings + label below
                    val lbFm = fm(base.deriveFont(Font.BOLD, 10f))
                    h += POPUP_RING_D + lbFm.ascent + 4 + lbFm.descent + 6
                }
                else -> {
                    // 2 × drawSection (with caption) + gap between them
                    val boldH = fm(base.deriveFont(Font.BOLD, 11f)).height
                    val capH  = fm(base.deriveFont(Font.PLAIN, 10f)).height
                    h += 2 * (boldH + 3 + POPUP_SIDE_RING_STROKE.toInt() + 5 + capH) + 10
                }
            }

            // Sparkline chart + always-visible coffee button
            val allHist = ClaudeApiService.getInstance().history
            val hist = filterHistByInterval(allHist, s)
            val emojiFm = fm(emojiFont)
            val coffeeH = emojiFm.height + 6
            if ((data.isUnified || data.tokensRemaining >= 0) && hist.size >= 3 && s.showChart) {
                val fm9h = fm(base.deriveFont(Font.PLAIN, 9f)).height
                // gap + separator + gap + chart + gap-after + legend row (coffee button in legend row)
                val legendRowH = maxOf(fm9h, coffeeH)
                h += 6 + 6 + s.chartHeight + 8 + legendRowH
            } else {
                // No chart — coffee button standalone at bottom
                h += 6 + coffeeH
            }

            return h
        }

        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            val g2 = g.create() as Graphics2D
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB)
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)

            val ins  = insets
            val fg   = UIUtil.getLabelForeground()
            val dim  = JBColor(Color(0x787878), Color(0xA0A0A0))
            val sep  = JBColor(Color(0xD0D0D0), Color(0x454545))
            val base = monoFont
            val s    = ClaudeSettings.getInstance()

            val accountLabel = s.accountLabel

            var y = ins.top

            // Animated Claude logo (left) + "Claude Token Monitor" title (right)
            LogoRenderer.drawClaudeLogo(
                g2, ins.left + LOGO_D / 2, y + LOGO_D / 2, LOGO_D / 2f,
                logoAngle, noiseFrame,
                s.logoBreatheAmp, s.logoBreatheSpeed, s.logoGlitchFreq, s.logoNoiseCount,
                s.logoParticleCount, s.logoTrailLen, s.logoOrbitSpeed, s.logoMarbleCount
            )
            g2.font = monoFont
            val monoFm = g2.fontMetrics
            g2.color = JBColor(Color(0x2D2D2D), Color(0xCCCCCC))
            val pluginTitle = "Claude Token Monitor"
            val titleTx = ins.left + LOGO_D + 10
            val titleTy = y + (LOGO_D - monoFm.height) / 2 + monoFm.ascent
            g2.drawString(pluginTitle, titleTx, titleTy)
            y += LOGO_D + LOGO_GAP

            // Title
            val titleIsComposite = data.isUnified &&
                (data.connectionType.isNotBlank() || data.modelId.isNotBlank())
            g2.font = base.deriveFont(Font.BOLD, if (titleIsComposite) 10f else 12f)
            val titleFm = g2.fontMetrics
            g2.color = fg
            val title = if (titleIsComposite) {
                listOfNotNull(
                    data.connectionType.takeIf { it.isNotBlank() },
                    data.modelId.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
            } else if (data.isUnified || data.connectionType == "Claude.ai Pro") S.popupTitleOAuth else S.popupTitleApiKey
            g2.drawString(title, ins.left, y + titleFm.ascent)
            y += titleFm.height + 3

            // Account label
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

            // Error state
            if (data.error != null) {
                val isOAuth = data.connectionType == "Claude.ai Pro"
                val errorText = if (isOAuth) S.popupOAuthExpiredError else data.error
                g2.font = base.deriveFont(Font.BOLD, 11f)
                val errFm = g2.fontMetrics
                g2.color = Color(0xEF4444)
                g2.drawString(errorText, ins.left, y + errFm.ascent)
                y += errFm.height + 8
                if (isOAuth) {
                    g2.font = base.deriveFont(Font.PLAIN, 10f)
                    val hintFm = g2.fontMetrics
                    g2.color = dim
                    g2.drawString(S.popupLoginHint, ins.left, y + hintFm.ascent)
                }
                g2.dispose()
                return
            }

            // Status badge (OAuth only)
            if (data.isUnified && data.unifiedStatus.isNotBlank()) {
                val statusStr = data.unifiedStatus.replace("_", " ")
                val dotColor = when {
                    "hard"  in data.unifiedStatus -> Color(0xEF4444)
                    "soft"  in data.unifiedStatus ||
                    ("limit" in data.unifiedStatus && "within" !in data.unifiedStatus) -> Color(0xF59E0B)
                    else -> Color(0x22C55E)
                }
                val animD = WidgetRenderer.DOT_D
                val animColor = utilizationColor(data.unified5hUtilization.toFloat())
                WidgetRenderer.drawDot(g2, ins.left + animD / 2, y + 6, animColor, dotPhase,
                    ClaudeApiService.getInstance().isFetching)
                g2.font = base.deriveFont(Font.PLAIN, 10f)
                val animFm = g2.fontMetrics
                val animLabel = "${(data.unified5hUtilization * 100).toInt()}%"
                g2.color = animColor
                g2.drawString(animLabel, ins.left + animD + 3, y + animFm.ascent)
                val statusX = ins.left + animD + 5 + animFm.stringWidth(animLabel) + 8
                g2.color = dotColor
                g2.fillOval(statusX, y + 2, 8, 8)
                g2.font = base.deriveFont(Font.PLAIN, 10f)
                val fm = g2.fontMetrics
                g2.color = dim
                g2.drawString(statusStr, statusX + 13, y + fm.ascent)
                y += fm.height + 6
            }

            val eased = easeOut(anim)

            when {
                data.isUnified -> {
                    val u5h = data.unified5hUtilization.toFloat().coerceIn(0f, 1f)
                    val u7d = data.unified7dUtilization.toFloat().coerceIn(0f, 1f)
                    if (s.barsAsRings) {
                        val r5h = WidgetRenderer.ring5hFill(data)
                        val r7d = WidgetRenderer.ring7dFill(data)
                        val cd5h = if (data.unified5hReset > 0) formatCountdown(data.unified5hReset) else ""
                        val cd7d = if (data.unified7dReset > 0) formatCountdown(data.unified7dReset) else ""
                        y = drawFourRingRow(g2, base, ins.left, y, eased, fg, dim,
                            r5h, utilizationColor(u5h), S.ring5hShort, cd5h,
                            u5h, utilizationColor(u5h), S.session5h,
                            r7d, utilizationColor(u7d), S.ring7dShort,
                            u7d, utilizationColor(u7d), S.weekly7d, cd7d)
                    } else {
                        val r5h = WidgetRenderer.ring5hFill(data)
                        val r7d = WidgetRenderer.ring7dFill(data)
                        val cd5h = if (data.unified5hReset > 0) formatCountdown(data.unified5hReset) else ""
                        val cd7d = if (data.unified7dReset > 0) formatCountdown(data.unified7dReset) else ""
                        val barsLeft  = ins.left + RING_SIDE_W
                        val barsRight = width - ins.right - RING_SIDE_W
                        val barsStartY = y
                        y = drawSection(g2, base, barsLeft, barsRight, y, S.session5h, u5h, "", eased, fg, dim)
                        y += 10
                        y = drawSection(g2, base, barsLeft, barsRight, y, S.weekly7d, u7d, "", eased, fg, dim)
                        val ringCy = (barsStartY + y) / 2
                        drawSideRing(g2, ins.left, ringCy, (r5h * eased).coerceIn(0f, 1f), utilizationColor(u5h), S.bar5hLabel, base, cd5h)
                        drawSideRing(g2, width - ins.right - POPUP_RING_SIDE_D, ringCy, (r7d * eased).coerceIn(0f, 1f), utilizationColor(u7d), S.bar7dLabel, base, cd7d)
                    }
                }
                data.tokensRemaining >= 0 -> {
                    val fTok = if (data.tokensLimit  > 0) (data.tokensRemaining.toFloat()  / data.tokensLimit ).coerceIn(0f, 1f) else 0f
                    val fReq = if (data.requestsLimit > 0) (data.requestsRemaining.toFloat() / data.requestsLimit).coerceIn(0f, 1f) else 0f
                    if (s.barsAsRings) {
                        y = drawRingRow(g2, base, ins.left, y, eased, fg, dim,
                            fTok, utilizationColor(fTok), S.tokens, "",
                            fReq, utilizationColor(fReq), S.requests, "")
                    } else {
                        val barsLeft  = ins.left + RING_SIDE_W
                        val barsRight = width - ins.right - RING_SIDE_W
                        val barsStartY = y
                        y = drawSection(g2, base, barsLeft, barsRight, y, S.tokens, fTok,
                            "${data.formatCount(data.tokensRemaining)} / ${data.formatCount(data.tokensLimit)}",
                            eased, fg, dim)
                        y += 10
                        y = drawSection(g2, base, barsLeft, barsRight, y, S.requests, fReq,
                            "${data.formatCount(data.requestsRemaining)} / ${data.formatCount(data.requestsLimit)}",
                            eased, fg, dim)
                        val ringCy = (barsStartY + y) / 2
                        drawSideRing(g2, ins.left, ringCy, (fTok * eased).coerceIn(0f, 1f), utilizationColor(fTok), S.tokShort, base, "")
                        drawSideRing(g2, width - ins.right - POPUP_RING_SIDE_D, ringCy, (fReq * eased).coerceIn(0f, 1f), utilizationColor(fReq), S.reqShort, base, "")
                    }
                }
                else -> {
                    g2.font = base.deriveFont(Font.PLAIN, 11f)
                    val fm = g2.fontMetrics
                    g2.color = dim
                    g2.drawString(S.waitingForData, ins.left, y + fm.ascent)
                    y += fm.height
                }
            }

            // Sparkline chart
            val allHist = ClaudeApiService.getInstance().history
            val hist = filterHistByInterval(allHist, s)

            // Coffee button metrics — hoisted so button is always visible regardless of chart state
            val btnText = S.coffeeLink
            val btnPadX = 8
            val btnPadY = 3
            val btnEFm  = g2.getFontMetrics(emojiFont)
            val btnW    = btnEFm.stringWidth(btnText) + btnPadX * 2
            val btnH    = btnEFm.height + btnPadY * 2

            if ((data.isUnified || data.tokensRemaining >= 0) && hist.size >= 3 && s.showChart) {
                val chartH  = s.chartHeight
                val chartX  = ins.left
                val chartW  = width - ins.left - ins.right
                val marginL = 20
                val marginR = 32

                y += 6
                g2.color = sep
                g2.stroke = BasicStroke(1f)
                g2.drawLine(chartX, y, chartX + chartW, y)
                y += 6

                g2.color = JBColor(Color(0xF2F2F2), Color(0x252525))
                g2.fillRoundRect(chartX, y, chartW, chartH, 4, 4)

                val chartPlotX = chartX + marginL
                val chartPlotW = chartW - marginL - marginR
                val gridStroke = BasicStroke(0.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL,
                    0f, floatArrayOf(3f, 3f), 0f)
                g2.stroke = gridStroke
                // Horizontal grid lines
                g2.color = JBColor(Color(0, 0, 0, 35), Color(255, 255, 255, 40))
                for (pct in listOf(0.25f, 0.5f, 0.75f)) {
                    val gy = y + chartH - (pct * (chartH - 2)).toInt()
                    g2.drawLine(chartPlotX, gy, chartPlotX + chartPlotW, gy)
                }
                // Vertical grid lines
                g2.color = JBColor(Color(0, 0, 0, 25), Color(255, 255, 255, 30))
                for (pct in listOf(0.25f, 0.5f, 0.75f)) {
                    val gx = chartPlotX + (pct * chartPlotW).toInt()
                    g2.drawLine(gx, y, gx, y + chartH)
                }

                g2.font = base.deriveFont(Font.PLAIN, 8f)
                val fm8 = g2.fontMetrics
                g2.color = dim
                g2.drawString("100%", chartX + 2, y + fm8.ascent)
                g2.drawString("0%",   chartX + 2, y + chartH - 2)

                val pts5h = hist.map { it.util5h }
                val pts7d = hist.map { it.util7d }
                val ptsR5h = hist.map { it.reset5h }
                val ptsR7d = hist.map { it.reset7d }
                val last5h = pts5h.lastOrNull() ?: 0f
                val last7d = pts7d.lastOrNull() ?: 0f
                val lastR5h = ptsR5h.lastOrNull() ?: 0f
                val lastR7d = ptsR7d.lastOrNull() ?: 0f
                val c5h  = s.chartColor5hUsage
                val c7d  = s.chartColor7dUsage
                val cR5h = s.chartColor5hLeft
                val cR7d = s.chartColor7dLeft
                val endX = chartPlotX + chartPlotW + 3

                g2.font = base.deriveFont(Font.BOLD, 8f)
                val fm8b = g2.fontMetrics

                // Draw sparklines and right-side percentage labels
                if (s.chartShow5hUsage) {
                    drawSparkline(g2, chartPlotX, y, chartPlotW, chartH, pts5h, c5h)
                    val endText5h = if (data.isUnified) "${(last5h * 100).toInt()}%" else data.formatCount(data.tokensRemaining)
                    val endY5h = (y + chartH - last5h.coerceIn(0f, 1f) * (chartH - 2))
                        .toInt().coerceIn(y + fm8b.ascent, y + chartH - 1)
                    g2.color = c5h
                    g2.drawString(endText5h, endX, endY5h)
                }

                val has7d  = data.isUnified && hist.any { it.util7d  > 0f } && s.chartShow7dUsage
                if (has7d) {
                    drawSparkline(g2, chartPlotX, y, chartPlotW, chartH, pts7d, c7d)
                    val endText7d = "${(last7d * 100).toInt()}%"
                    val endY7d = (y + chartH - last7d.coerceIn(0f, 1f) * (chartH - 2))
                        .toInt().coerceIn(y + fm8b.ascent, y + chartH - 1)
                    g2.color = c7d
                    g2.drawString(endText7d, endX, endY7d)
                }

                val hasR5h = data.isUnified && hist.any { it.reset5h > 0f } && s.chartShow5hLeft
                val hasR7d = data.isUnified && hist.any { it.reset7d > 0f } && s.chartShow7dLeft
                if (hasR5h) {
                    drawSparkline(g2, chartPlotX, y, chartPlotW, chartH, ptsR5h, cR5h)
                    val endTextR5h = "${(lastR5h * 100).toInt()}%"
                    val endYR5h = (y + chartH - lastR5h.coerceIn(0f, 1f) * (chartH - 2))
                        .toInt().coerceIn(y + fm8b.ascent, y + chartH - 1)
                    g2.color = cR5h
                    g2.drawString(endTextR5h, endX, endYR5h)
                }
                if (hasR7d) {
                    drawSparkline(g2, chartPlotX, y, chartPlotW, chartH, ptsR7d, cR7d)
                    val endTextR7d = "${(lastR7d * 100).toInt()}%"
                    val endYR7d = (y + chartH - lastR7d.coerceIn(0f, 1f) * (chartH - 2))
                        .toInt().coerceIn(y + fm8b.ascent, y + chartH - 1)
                    g2.color = cR7d
                    g2.drawString(endTextR7d, endX, endYR7d)
                }

                y += chartH + 8

                // Single legend row: 5h_u, 5h_l, 7d_u, 7d_l + coffee button on right
                g2.font = base.deriveFont(Font.PLAIN, 9f)
                val fm9   = g2.fontMetrics
                val dotSz = 8

                val legendRowH = maxOf(fm9.height, btnH)
                val dotY  = y + (legendRowH - dotSz) / 2
                var lx    = chartX

                if (s.chartShow5hUsage) {
                    val name5h = if (data.isUnified) "5h_u" else "Tokens"
                    g2.color = c5h
                    g2.fillRoundRect(lx, dotY, dotSz, dotSz, 3, 3)
                    g2.drawString(name5h, lx + dotSz + 3, y + (legendRowH - fm9.height) / 2 + fm9.ascent)
                    lx += dotSz + 3 + fm9.stringWidth(name5h) + 10
                }

                if (hasR5h) {
                    g2.color = cR5h
                    g2.fillRoundRect(lx, dotY, dotSz, dotSz, 3, 3)
                    g2.drawString("5h_l", lx + dotSz + 3, y + (legendRowH - fm9.height) / 2 + fm9.ascent)
                    lx += dotSz + 3 + fm9.stringWidth("5h_l") + 10
                }

                if (has7d) {
                    g2.color = c7d
                    g2.fillRoundRect(lx, dotY, dotSz, dotSz, 3, 3)
                    g2.drawString("7d_u", lx + dotSz + 3, y + (legendRowH - fm9.height) / 2 + fm9.ascent)
                    lx += dotSz + 3 + fm9.stringWidth("7d_u") + 10
                }

                if (hasR7d) {
                    g2.color = cR7d
                    g2.fillRoundRect(lx, dotY, dotSz, dotSz, 3, 3)
                    g2.drawString("7d_l", lx + dotSz + 3, y + (legendRowH - fm9.height) / 2 + fm9.ascent)
                }

                // Donate button — right side of legend row, vertically centered
                val btnX    = chartX + chartW - btnW
                val btnYTop = y + (legendRowH - btnH) / 2
                g2.color = JBColor(Color(0xFEF3C7), Color(0x2D1F00))
                g2.fillRoundRect(btnX, btnYTop, btnW, btnH, 6, 6)
                g2.font  = emojiFont
                g2.color = JBColor(Color(0xD97706), Color(0xF59E0B))
                g2.drawString(btnText, btnX + btnPadX, btnYTop + btnPadY + btnEFm.ascent)
                coffeeBounds = Rectangle(btnX, btnYTop, btnW, btnH)
            } else {
                // No chart — coffee button standalone at bottom
                y += 6
                val chartX = ins.left
                val chartW = width - ins.left - ins.right
                val btnX   = chartX + chartW - btnW
                g2.color = JBColor(Color(0xFEF3C7), Color(0x2D1F00))
                g2.fillRoundRect(btnX, y, btnW, btnH, 6, 6)
                g2.font  = emojiFont
                g2.color = JBColor(Color(0xD97706), Color(0xF59E0B))
                g2.drawString(btnText, btnX + btnPadX, y + btnPadY + btnEFm.ascent)
                coffeeBounds = Rectangle(btnX, y, btnW, btnH)
            }

            g2.dispose()
        }

        private fun drawRingRow(
            g2: Graphics2D, base: Font, insLeft: Int,
            startY: Int, eased: Float, fg: Color, dim: Color,
            fill1: Float, color1: Color, label1: String, countdown1: String,
            fill2: Float, color2: Color, label2: String, countdown2: String
        ): Int {
            val d = POPUP_RING_D
            val gap = 20
            val leftPad = (CONTENT_W - d * 2 - gap) / 2
            val x1 = insLeft + leftPad
            val x2 = x1 + d + gap
            val cx1 = x1 + d / 2
            val cx2 = x2 + d / 2
            val cy = startY + d / 2

            WidgetRenderer.drawRing(g2, x1, cy, d, RING_STROKE, (fill1 * eased).coerceIn(0f, 1f), color1)
            WidgetRenderer.drawRing(g2, x2, cy, d, RING_STROKE, (fill2 * eased).coerceIn(0f, 1f), color2)

            // Percentage inside rings
            g2.font = base.deriveFont(Font.BOLD, 13f)
            val pctFm = g2.fontMetrics
            val pct1 = "${(fill1 * 100).toInt()}%"
            val pct2 = "${(fill2 * 100).toInt()}%"
            val hasCountdown = (countdown1.isNotBlank() && countdown1 != S.soon) ||
                               (countdown2.isNotBlank() && countdown2 != S.soon)
            val pctY = if (hasCountdown) cy - pctFm.height / 2 + pctFm.ascent
                       else             cy + pctFm.ascent / 2

            g2.color = color1
            g2.drawString(pct1, cx1 - pctFm.stringWidth(pct1) / 2, pctY)
            g2.color = color2
            g2.drawString(pct2, cx2 - pctFm.stringWidth(pct2) / 2, pctY)

            // Countdown inside ring (small, below percentage)
            if (hasCountdown) {
                g2.font = base.deriveFont(Font.PLAIN, 8f)
                val cdFm = g2.fontMetrics
                g2.color = dim
                fun drawCd(cx: Int, cd: String) {
                    if (cd.isBlank() || cd == S.soon) return
                    g2.drawString(cd, cx - cdFm.stringWidth(cd) / 2, pctY + cdFm.height)
                }
                drawCd(cx1, countdown1)
                drawCd(cx2, countdown2)
            }

            // Labels below rings
            g2.font = base.deriveFont(Font.BOLD, 10f)
            val lbFm = g2.fontMetrics
            g2.color = fg
            val labelY = startY + d + lbFm.ascent + 4
            g2.drawString(label1, cx1 - lbFm.stringWidth(label1) / 2, labelY)
            g2.drawString(label2, cx2 - lbFm.stringWidth(label2) / 2, labelY)

            return labelY + lbFm.descent + 6
        }

        private fun drawFourRingRow(
            g2: Graphics2D, base: Font, insLeft: Int,
            startY: Int, eased: Float, fg: Color, dim: Color,
            fill1: Float, color1: Color, label1: String, countdown1: String,
            fill2: Float, color2: Color, label2: String,
            fill3: Float, color3: Color, label3: String,
            fill4: Float, color4: Color, label4: String, countdown4: String
        ): Int {
            val d = POPUP_RING_4_D
            val gap = 10
            val totalW = 4 * d + 3 * gap
            val leftPad = (CONTENT_W - totalW) / 2
            val xs = intArrayOf(
                insLeft + leftPad,
                insLeft + leftPad + d + gap,
                insLeft + leftPad + 2 * (d + gap),
                insLeft + leftPad + 3 * (d + gap)
            )
            val cxs = IntArray(4) { i -> xs[i] + d / 2 }
            val cy = startY + d / 2

            val fills = floatArrayOf(fill1, fill2, fill3, fill4)
            val colors = arrayOf(color1, color2, color3, color4)

            fills.forEachIndexed { i, fill ->
                WidgetRenderer.drawRing(g2, xs[i], cy, d, RING_4_STROKE, (fill * eased).coerceIn(0f, 1f), colors[i])
            }

            g2.font = base.deriveFont(Font.BOLD, 11f)
            val pctFm = g2.fontMetrics
            val hasCountdown = (countdown1.isNotBlank() && countdown1 != S.soon) ||
                               (countdown4.isNotBlank() && countdown4 != S.soon)
            val pctY = if (hasCountdown) cy - pctFm.height / 2 + pctFm.ascent
                       else             cy + pctFm.ascent / 2

            fills.forEachIndexed { i, fill ->
                val pct = "${(fill * 100).toInt()}%"
                g2.color = colors[i]
                g2.drawString(pct, cxs[i] - pctFm.stringWidth(pct) / 2, pctY)
            }

            if (hasCountdown) {
                g2.font = base.deriveFont(Font.PLAIN, 7f)
                val cdFm = g2.fontMetrics
                g2.color = dim
                fun drawCd(cx: Int, cd: String) {
                    if (cd.isBlank() || cd == S.soon) return
                    g2.drawString(cd, cx - cdFm.stringWidth(cd) / 2, pctY + cdFm.height)
                }
                drawCd(cxs[0], countdown1)
                drawCd(cxs[3], countdown4)
            }

            val labels = arrayOf(label1, label2, label3, label4)
            g2.font = base.deriveFont(Font.BOLD, 9f)
            val lbFm = g2.fontMetrics
            g2.color = fg
            val labelY = startY + d + lbFm.ascent + 4
            labels.forEachIndexed { i, label ->
                g2.drawString(label, cxs[i] - lbFm.stringWidth(label) / 2, labelY)
            }

            return labelY + lbFm.descent + 6
        }

        private fun drawSideRing(
            g: Graphics2D, cx: Int, cy: Int,
            fill: Float, color: Color,
            label: String, font: Font, countdown: String = ""
        ) {
            val d = POPUP_RING_SIDE_D
            val inset = (POPUP_SIDE_RING_STROKE / 2f + 0.5f).toInt()
            val od = d - inset * 2
            val rx = cx + inset
            val ry = cy - d / 2 + inset
            g.stroke = BasicStroke(POPUP_SIDE_RING_STROKE, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.color = Color(128, 128, 128, 55)
            g.drawOval(rx, ry, od, od)
            if (fill > 0.005f) {
                g.color = color
                g.drawArc(rx, ry, od, od, 90, -(fill * 360).toInt())
            }

            val ringCx = cx + d / 2
            if (countdown.isNotBlank() && countdown != S.soon) {
                val cf = font.deriveFont(Font.BOLD, 8f)
                val cfm = g.getFontMetrics(cf)
                g.font = cf
                g.color = JBColor(Color(0x333333), Color(0xDDDDDD))
                g.drawString(countdown, ringCx - cfm.stringWidth(countdown) / 2, cy + cfm.ascent / 2)
            }

            val labelFont = font.deriveFont(Font.BOLD, 9f)
            val fm = g.getFontMetrics(labelFont)
            g.font = labelFont
            g.color = JBColor(Color(0x555555), Color(0xAAAAAA))
            g.drawString(label, cx + (d - fm.stringWidth(label)) / 2, cy + d / 2 + fm.ascent + 2)
        }

        private fun filterHistByInterval(hist: List<HistoryPoint>, s: ClaudeSettings): List<HistoryPoint> {
            val cutoffMs = when (s.chartTimeInterval) {
                ChartTimeInterval.SESSION -> 0L
                ChartTimeInterval.MIN10   -> System.currentTimeMillis() - 10 * 60 * 1000L
                ChartTimeInterval.HOUR1   -> System.currentTimeMillis() - 60 * 60 * 1000L
                ChartTimeInterval.HOUR5   -> System.currentTimeMillis() - 5 * 60 * 60 * 1000L
            }
            return if (cutoffMs == 0L) hist else hist.filter { it.timestamp >= cutoffMs }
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

        private fun drawSection(
            g2: Graphics2D, base: Font,
            startX: Int, endX: Int, startY: Int,
            label: String, fill: Float, caption: String, anim: Float,
            fg: Color, secondary: Color
        ): Int {
            var y    = startY
            val barW = endX - startX

            g2.font  = base.deriveFont(Font.BOLD, 11f)
            val boldFm = g2.fontMetrics
            g2.color = fg
            g2.drawString(label, startX, y + boldFm.ascent)

            val pct   = "${(fill * 100).toInt()}${S.percentUsed}"
            g2.font   = base.deriveFont(Font.PLAIN, 10f)
            val pctFm = g2.fontMetrics
            g2.color  = secondary
            g2.drawString(pct, endX - pctFm.stringWidth(pct), y + boldFm.ascent)

            y += boldFm.height + 3

            val barH   = POPUP_SIDE_RING_STROKE.toInt()
            val filled = (fill * anim).coerceIn(0f, 1f)
            g2.color = JBColor(Color(0xE2E2E2), Color(0x383838))
            g2.fillRoundRect(startX, y, barW, barH, barH, barH)
            if (filled > 0.01f) {
                val fw = (barW * filled).toInt().coerceAtLeast(barH)
                g2.color = utilizationColor(fill)
                g2.fillRoundRect(startX, y, fw, barH, barH, barH)
            }
            y += barH + 5

            if (caption.isNotBlank()) {
                g2.font  = base.deriveFont(Font.PLAIN, 10f)
                val capFm = g2.fontMetrics
                g2.color  = secondary
                g2.drawString(caption, startX, y + capFm.ascent)
                y += capFm.height
            }

            return y
        }

        private fun easeOut(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)

        private fun utilizationColor(u: Float): Color {
            val s = ClaudeSettings.getInstance()
            return WidgetRenderer.utilizationColor(u, s.colorLow, s.colorMid, s.colorHigh)
        }

        private fun formatCountdown(epochSeconds: Long): String {
            val diff = epochSeconds - Instant.now().epochSecond
            if (diff <= 0) return S.soon
            val hours   = diff / 3600
            val minutes = (diff % 3600) / 60
            val days    = hours / 24
            val remH    = hours % 24
            return when {
                days  > 0  -> "${days}:${remH.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}"
                hours > 0  -> "${hours}:${minutes.toString().padStart(2, '0')}"
                diff  < 60 -> ":${diff.toString().padStart(2, '0')}"
                else       -> "0:${minutes.toString().padStart(2, '0')}"
            }
        }
    }
}
