package com.claudemonitor.statusbar

import com.claudemonitor.model.TokenUsageData
import com.claudemonitor.services.ClaudeApiService
import com.claudemonitor.services.HistoryPoint
import com.claudemonitor.settings.ChartTimeInterval
import com.claudemonitor.settings.ClaudeSettings
import com.claudemonitor.settings.PreviewDisplayTheme
import com.claudemonitor.settings.S
import com.claudemonitor.settings.previewLabelForeground
import com.claudemonitor.settings.previewThemeColor
import com.intellij.ide.BrowserUtil
import com.intellij.ui.JBColor
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.*
import java.awt.font.TextLayout
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.time.Instant
import javax.swing.JPanel
import javax.swing.Timer

internal class ClaudePopupContent(
    data: TokenUsageData,
    historyOverride: List<HistoryPoint>? = null,
    /** Non-null in settings preview: fixed light (true) or dark (false) palette. */
    private var settingsPreviewLight: Boolean? = null,
    /** Repaints settings preview wrapper (logo animation); must not paint this panel on-screen. */
    private val onPreviewFrame: (() -> Unit)? = null,
) : JPanel(BorderLayout()) {

    companion object {
        /** Fixed content width (rings/bars); horizontal insets are 14+14. */
        const val POPUP_CONTENT_W = 310
        const val POPUP_NATURAL_W = POPUP_CONTENT_W + 28
    }

    private val contentPanel = ContentPanel(data, historyOverride, settingsPreviewLight, onPreviewFrame)

    init {
        isOpaque = false
        add(contentPanel, BorderLayout.CENTER)
    }

    /** Updates settings preview without recreating the panel (Live ↔ Example). */
    fun updatePreviewData(data: TokenUsageData, historyOverride: List<HistoryPoint>?) {
        contentPanel.updatePreviewData(data, historyOverride)
    }

    fun updatePreviewTheme(light: Boolean) {
        settingsPreviewLight = light
        contentPanel.updatePreviewTheme(light)
    }

    /** Starts logo animation for off-screen settings preview (no component hierarchy). */
    fun prepareForSettingsPreview() = contentPanel.prepareForSettingsPreview()

    fun disposeSettingsPreview() = contentPanel.disposeSettingsPreview()

    internal class ContentPanel(
        private var data: TokenUsageData,
        private var historyOverride: List<HistoryPoint>?,
        private var settingsPreviewLight: Boolean? = null,
        private val onPreviewFrame: (() -> Unit)? = null,
    ) : JPanel() {

        private fun chartHistory(): List<HistoryPoint> =
            historyOverride ?: ClaudeApiService.getInstance().history

        fun setPreviewData(data: TokenUsageData, historyOverride: List<HistoryPoint>?) {
            this.data = data
            this.historyOverride = historyOverride
            revalidate()
        }

        fun updatePreviewData(data: TokenUsageData, historyOverride: List<HistoryPoint>?) {
            setPreviewData(data, historyOverride)
            if (onPreviewFrame != null) {
                onPreviewFrame.invoke()
            } else if (isDisplayable) {
                revalidate()
                repaint()
            }
        }

        fun updatePreviewTheme(light: Boolean) {
            settingsPreviewLight = light
            if (onPreviewFrame != null) {
                onPreviewFrame.invoke()
            } else if (isDisplayable) {
                repaint()
            }
        }

        fun prepareForSettingsPreview() {
            if (settingsPreviewLight == null) return
            anim = 1f
            dotPhase = 0f
            logoAngle = 0f
            noiseFrame = 0
            // Settings preview animates via ClaudeSettingsConfigurable's timer only (advanceSettingsPreviewAnimation).
            ticker.stop()
        }

        fun disposeSettingsPreview() {
            if (settingsPreviewLight != null) ticker.stop()
        }

        fun advanceSettingsPreviewAnimation() {
            if (settingsPreviewLight == null) return
            anim = 1f
            logoAngle = (logoAngle + ClaudeSettings.getInstance().logoRotSpeed) % (2f * Math.PI.toFloat())
            noiseFrame++
        }

        companion object {
            private const val POPUP_RING_D        = 80
            private const val POPUP_RING_4_D       = 60
            private const val RING_STROKE          = 10f
            private const val RING_4_STROKE        = 8f
            private const val POPUP_RING_SIDE_D    = 57
            private const val POPUP_SIDE_RING_STROKE = 10f
            private const val RING_SIDE_W          = POPUP_RING_SIDE_D + 8  // 65
            private const val CONTENT_W            = ClaudePopupContent.POPUP_CONTENT_W
            private const val LOGO_D               = 32
            private const val LOGO_GAP             = 8
            private const val DONATE_URL           = "https://buymeacoffee.com/nikolenkote"
            private const val WINDOW_5H_SEC          = 5L * 3600
            private const val WINDOW_7D_SEC          = 7L * 24 * 3600
            /** Gap between % and countdown inside time-left rings (px). */
            private const val RING_PCT_COUNTDOWN_GAP = 0f

            private const val THANKS_MINI_D   = 15   // size of the custom-drawn emoji in the thanks widget
            private const val THANKS_MINI_GAP = 4    // gap between emoji and text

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
            val fetching = settingsPreviewLight == null && ClaudeApiService.getInstance().isFetching
            dotPhase = (dotPhase + if (fetching) 0.08f else 0.02f) % (2f * Math.PI.toFloat())
            dirty = true
            logoAngle = (logoAngle + ClaudeSettings.getInstance().logoRotSpeed) % (2f * Math.PI.toFloat())
            noiseFrame++
            if (dirty) {
                if (onPreviewFrame != null) onPreviewFrame.invoke()
                else repaint()
            }
        }
        private val dataListener: () -> Unit = {
            javax.swing.SwingUtilities.invokeLater {
                revalidate()
                repaint()
            }
        }

        init {
            isOpaque = false
            border = JBUI.Borders.empty(10, 14, 12, 14)
            val mouseAdapter = object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    coffeeBounds?.let { b ->
                        if (b.contains(e.point)) BrowserUtil.browse(DONATE_URL)
                    }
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
            if (settingsPreviewLight != null) {
                anim = 1f
                dotPhase = 0f
                logoAngle = 0f
                noiseFrame = 0
                ticker.restart()
                return
            }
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
            if (settingsPreviewLight == null) {
                ClaudeApiService.getInstance().removeListener(dataListener)
            }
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
                h += coffeeRowHeight(fm(base.deriveFont(Font.BOLD, 11f)), fm(emojiFont))
                if (data.connectionType == "Claude.ai Pro")
                    h += fm(base.deriveFont(Font.PLAIN, 10f)).height + 4
                return h
            }

            // No data yet
            if (!hasData) {
                h += coffeeRowHeight(fm(base.deriveFont(Font.PLAIN, 11f)), fm(emojiFont))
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
            val hist = filterHistByInterval(chartHistory(), s)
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
            coffeeBounds = null
            settingsPreviewLight?.let { light ->
                g2.color = if (light) PreviewDisplayTheme.popupBackground() else Color(0x2B2B2B)
                g2.fillRect(0, 0, width, height)
            }
            val fg   = previewLabelForeground(settingsPreviewLight)
            val dim  = previewThemeColor(settingsPreviewLight, Color(0x787878), Color(0xA0A0A0))
            val sep  = previewThemeColor(settingsPreviewLight, Color(0xD0D0D0), Color(0x454545))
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
            g2.color = previewThemeColor(settingsPreviewLight, Color(0x2D2D2D), Color(0xCCCCCC))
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
                val errorText = if (isOAuth) S.popupOAuthExpiredError else (data.error ?: "")
                y = drawCoffeeRow(
                    g2, ins, width, y, errorText,
                    base.deriveFont(Font.BOLD, 11f), Color(0xEF4444),
                )
                if (isOAuth) {
                    g2.font = base.deriveFont(Font.PLAIN, 10f)
                    val hintFm = g2.fontMetrics
                    g2.color = dim
                    g2.drawString(S.popupLoginHint, ins.left, y + 4 + hintFm.ascent)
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
                        val cd5h = if (data.unified5hReset > 0) formatCountdown5h(data.unified5hReset) else ""
                        val cd7d = if (data.unified7dReset > 0) formatCountdown7d(data.unified7dReset) else ""
                        // Labels match bars layout: session + weekly bars, 5h/7d time on the sides.
                        y = drawFourRingRow(g2, base, ins.left, y, eased, fg, dim,
                            r5h, r5h, utilizationColor(1f - r5h), S.ring5hShort, cd5h,
                            u5h, u5h, utilizationColor(u5h), S.session5h, "",
                            u7d, u7d, utilizationColor(u7d), S.weekly7d, "",
                            r7d, r7d, utilizationColor(1f - r7d), S.bar7dLabel, cd7d)
                    } else {
                        val r5h = WidgetRenderer.ring5hFill(data)
                        val r7d = WidgetRenderer.ring7dFill(data)
                        val cd5h = if (data.unified5hReset > 0) formatCountdown5h(data.unified5hReset) else ""
                        val cd7d = if (data.unified7dReset > 0) formatCountdown7d(data.unified7dReset) else ""
                        val barsLeft  = ins.left + RING_SIDE_W
                        val barsRight = width - ins.right - RING_SIDE_W
                        val barsStartY = y
                        y = drawSection(g2, base, barsLeft, barsRight, y, S.session5h, u5h, "", eased, fg, dim)
                        y += 10
                        y = drawSection(g2, base, barsLeft, barsRight, y, S.weekly7d, u7d, "", eased, fg, dim)
                        val ringCy = (barsStartY + y) / 2
                        drawSideRing(g2, ins.left, ringCy, (r5h * eased).coerceIn(0f, 1f), r5h, utilizationColor(1f - r5h), S.ring5hShort, base, cd5h)
                        drawSideRing(g2, width - ins.right - POPUP_RING_SIDE_D, ringCy, (r7d * eased).coerceIn(0f, 1f), r7d, utilizationColor(1f - r7d), S.bar7dLabel, base, cd7d)
                    }
                }
                data.tokensRemaining >= 0 -> {
                    val fTok = if (data.tokensLimit  > 0) (data.tokensRemaining.toFloat()  / data.tokensLimit ).coerceIn(0f, 1f) else 0f
                    val fReq = if (data.requestsLimit > 0) (data.requestsRemaining.toFloat() / data.requestsLimit).coerceIn(0f, 1f) else 0f
                    if (s.barsAsRings) {
                        y = drawRingRow(g2, base, ins.left, y, eased, fg, dim,
                            fTok, fTok, utilizationColor(fTok), S.tokens, "",
                            fReq, fReq, utilizationColor(fReq), S.requests, "")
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
                        drawSideRing(g2, ins.left, ringCy, (fTok * eased).coerceIn(0f, 1f), fTok, utilizationColor(fTok), S.tokShort, base, "")
                        drawSideRing(g2, width - ins.right - POPUP_RING_SIDE_D, ringCy, (fReq * eased).coerceIn(0f, 1f), fReq, utilizationColor(fReq), S.reqShort, base, "")
                    }
                }
                else -> {
                    y = drawCoffeeRow(
                        g2, ins, width, y, S.waitingForData,
                        base.deriveFont(Font.PLAIN, 11f), dim,
                    )
                }
            }

            // Sparkline chart
            val hist = filterHistByInterval(chartHistory(), s)

            if ((data.isUnified || data.tokensRemaining >= 0) && hist.size >= 3 && s.showChart) {
                val btnText = S.coffeeLink
                val btnPadX = 8
                val btnPadY = 3
                val btnEFm  = g2.getFontMetrics(emojiFont)
                val btnW    = btnEFm.stringWidth(btnText) + btnPadX * 2
                val btnH    = btnEFm.height + btnPadY * 2
                val chartH  = s.chartHeight
                val chartX  = ins.left
                val chartW  = width - ins.left - ins.right
                val marginL = 20
                // Settings preview: symmetric chart padding (live popup keeps wider right margin for % labels)
                val marginR = if (settingsPreviewLight != null) 20 else 32

                y += 6
                g2.color = sep
                g2.stroke = BasicStroke(1f)
                g2.drawLine(chartX, y, chartX + chartW, y)
                y += 6

                g2.color = previewThemeColor(
                    settingsPreviewLight,
                    Color(0xF5F5F5),
                    Color(0x252525),
                )
                g2.fillRoundRect(chartX, y, chartW, chartH, 4, 4)

                val chartPlotX = chartX + marginL
                val chartPlotW = chartW - marginL - marginR
                val gridStroke = BasicStroke(0.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL,
                    0f, floatArrayOf(3f, 3f), 0f)
                g2.stroke = gridStroke
                // Horizontal grid lines
                g2.color = previewThemeColor(settingsPreviewLight, Color(0, 0, 0, 35), Color(255, 255, 255, 40))
                for (pct in listOf(0.25f, 0.5f, 0.75f)) {
                    val gy = y + chartH - (pct * (chartH - 2)).toInt()
                    g2.drawLine(chartPlotX, gy, chartPlotX + chartPlotW, gy)
                }
                // Vertical grid lines
                g2.color = previewThemeColor(settingsPreviewLight, Color(0, 0, 0, 25), Color(255, 255, 255, 30))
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

                // Donate button or thanks widget — right side of legend row, vertically centered
                if (ClaudeSettings.getInstance().hasDonated) {
                    g2.font = monoFont
                    val tbW = g2.fontMetrics.stringWidth(S.thanksForSupport) + btnPadX * 2 + THANKS_MINI_D + THANKS_MINI_GAP
                    drawThanksWidget(g2, chartX + chartW - tbW, y + (legendRowH - btnH) / 2, tbW, btnH)
                } else {
                    val btnX    = chartX + chartW - btnW
                    val btnYTop = y + (legendRowH - btnH) / 2
                    g2.color = previewThemeColor(settingsPreviewLight, Color(0xFEF3C7), Color(0x2D1F00))
                    g2.fillRoundRect(btnX, btnYTop, btnW, btnH, 6, 6)
                    g2.font  = emojiFont
                    g2.color = previewThemeColor(settingsPreviewLight, Color(0xD97706), Color(0xF59E0B))
                    g2.drawString(btnText, btnX + btnPadX, btnYTop + btnPadY + btnEFm.ascent)
                    coffeeBounds = Rectangle(btnX, btnYTop, btnW, btnH)
                }
            } else if (coffeeBounds == null) {
                drawCoffeeButton(g2, ins, width, y)
            }

            g2.dispose()
        }

        /** Animated "THANKS" wave + custom-drawn 🥹 — shown instead of the donate button when hasDonated=true. */
        private fun drawThanksWidget(g2: Graphics2D, btnX: Int, btnYTop: Int, btnW: Int, btnH: Int) {
            val text = S.thanksForSupport
            g2.color = previewThemeColor(settingsPreviewLight, Color(0xFEF3C7), Color(0x2D1F00))
            g2.fillRoundRect(btnX, btnYTop, btnW, btnH, btnH, btnH)

            // Centre emoji + text as a unit inside the button
            g2.font = monoFont
            val fm = g2.fontMetrics
            val totalContentW = THANKS_MINI_D + THANKS_MINI_GAP + fm.stringWidth(text)
            val contentStartX = btnX + (btnW - totalContentW) / 2

            // Animated 🥹 face
            val emojiCx = contentStartX + THANKS_MINI_D / 2
            val emojiCy = btnYTop + btnH / 2
            drawThanksEmoji(g2, emojiCx, emojiCy, THANKS_MINI_D)

            // Wave-animated text
            val baseColor = previewThemeColor(settingsPreviewLight, Color(0x92400E), Color(0xD97706))
            val peakColor = previewThemeColor(settingsPreviewLight, Color(0xF59E0B), Color(0xFDE68A))
            var cx = contentStartX + THANKS_MINI_D + THANKS_MINI_GAP
            val cy = btnYTop + (btnH - fm.height) / 2 + fm.ascent
            for (i in text.indices) {
                val t = (Math.sin((dotPhase - i * 0.4f).toDouble()) * 0.5 + 0.5).toFloat()
                val r  = (baseColor.red   + (peakColor.red   - baseColor.red  ) * t).toInt().coerceIn(0, 255)
                val gv = (baseColor.green + (peakColor.green - baseColor.green) * t).toInt().coerceIn(0, 255)
                val b  = (baseColor.blue  + (peakColor.blue  - baseColor.blue ) * t).toInt().coerceIn(0, 255)
                g2.color = Color(r, gv, b)
                val ch = text[i].toString()
                g2.drawString(ch, cx, cy)
                cx += fm.stringWidth(ch)
            }
        }

        /**
         * Custom-drawn 🥹 emoji: big blue eyes that slowly fill with tears, then a teardrop falls.
         * Driven by [noiseFrame] so it animates at the same 60 fps tick as the rest of the popup.
         */
        /**
         * Custom-drawn 🥹 styled to match the top-left logo animation:
         *  • same amber colour cycling (lrc/lgc/lbc from LogoRenderer formula)
         *  • same breathe pulse driven by logoAngle
         *  • 2 orbiting particles with trails (identical maths to LogoRenderer)
         *  • 6 noise pixels scattered around the face
         *  • big blue eyes whose water level rises/falls on a sine wave
         *  • 3 continuously-falling tear drops per eye, staggered in time
         *  • mouth quivers when tear level is high
         */
        private fun drawThanksEmoji(g2: Graphics2D, cx: Int, cy: Int, size: Int) {
            val r           = size / 2f
            val TWO_PI      = (2 * Math.PI).toFloat()
            val savedClip   = g2.clip
            val savedStroke = g2.stroke
            val savedPaint  = g2.paint

            // ── Logo colour (same formula as LogoRenderer) ───────────────────
            val ct  = (Math.sin(logoAngle * 0.45) * 0.5 + 0.5).toFloat()
            val lrc = (0xE8 + (0xFF - 0xE8) * ct * 0.55f).toInt()
            val lgc = (0x70 + (0xA8 - 0x70) * ct).toInt()
            val lbc = (0x4A + (0x60 - 0x4A) * ct).toInt()

            // ── Breathe (same formula as LogoRenderer) ───────────────────────
            val s       = ClaudeSettings.getInstance()
            val breathe = (1f - s.logoBreatheAmp) + s.logoBreatheAmp *
                          Math.sin(logoAngle * s.logoBreatheSpeed.toDouble()).toFloat()
            val fr      = r * breathe   // breathing face radius

            // ── Noise pixels (logo style) ────────────────────────────────────
            val noiseRng = java.util.Random(noiseFrame.toLong() / 6)
            repeat(6) {
                val dist  = (0.30f + noiseRng.nextFloat() * 0.85f) * r
                val theta = noiseRng.nextFloat() * TWO_PI
                val nx    = cx + dist * Math.cos(theta.toDouble()).toFloat()
                val ny    = cy + dist * Math.sin(theta.toDouble()).toFloat()
                val alpha = (12 + noiseRng.nextFloat() * 85).toInt()
                g2.color  = Color(lrc, lgc, lbc, alpha)
                g2.fillRect(nx.toInt(), ny.toInt(), 1, 1)
            }

            // ── Orbiting particles with trails (logo style, 2 particles) ─────
            for (i in 0 until 2) {
                val basePhase = logoAngle * s.logoOrbitSpeed + i * Math.PI.toFloat()
                val orbitR    = fr * 1.10f
                for (t in 4 downTo 0) {
                    val tp       = basePhase - t * 0.15f
                    val px       = cx + orbitR * Math.cos(tp.toDouble()).toFloat()
                    val py       = cy + orbitR * Math.sin(tp.toDouble()).toFloat()
                    val progress = 1f - t / 4f
                    val pSize    = (fr * 0.11f * progress).coerceAtLeast(0.5f)
                    val alpha    = (155 * progress * progress).toInt()
                    g2.color     = Color(lrc, lgc, lbc, alpha)
                    val d        = (pSize * 2).toInt().coerceAtLeast(1)
                    g2.fillOval((px - pSize).toInt(), (py - pSize).toInt(), d, d)
                }
            }

            // ── Face ─────────────────────────────────────────────────────────
            g2.paint = RadialGradientPaint(
                cx - fr * 0.15f, cy - fr * 0.22f, fr,
                floatArrayOf(0f, 0.78f, 1f),
                arrayOf(Color(0xFFE566), Color(0xFFB700), Color(0xDD9900))
            )
            val fd = (fr * 2).toInt().coerceAtLeast(1)
            g2.fillOval((cx - fr).toInt(), (cy - fr).toInt(), fd, fd)
            g2.paint  = savedPaint
            g2.stroke = BasicStroke(fr * 0.07f)
            g2.color  = Color(lrc, lgc, lbc)   // outline follows logo colour
            g2.drawOval((cx - fr).toInt(), (cy - fr).toInt(), fd, fd)

            // ── Rosy cheeks ───────────────────────────────────────────────────
            val ckR = (fr * 0.22f).toInt().coerceAtLeast(1)
            g2.color = Color(255, 115, 115, 55)
            g2.fillOval((cx - fr * 0.74f).toInt() - ckR, (cy + fr * 0.06f).toInt(), ckR * 2, ckR * 2)
            g2.fillOval((cx + fr * 0.74f).toInt() - ckR, (cy + fr * 0.06f).toInt(), ckR * 2, ckR * 2)

            // ── Eyes (2× bigger: eyeR = r*0.40 vs ~0.20 standard) ────────────
            val eyeR  = fr * 0.40f
            val eyeLx = cx - fr * 0.37f
            val eyeRx = cx + fr * 0.37f
            val eyeY  = cy - fr * 0.08f

            // tear fill: smooth sine ~4 s cycle
            val tearFill = (Math.sin(noiseFrame * 0.016) * 0.5 + 0.5).toFloat()

            for (ex in listOf(eyeLx, eyeRx)) {
                val eDiam = (eyeR * 2).toInt().coerceAtLeast(2)

                // Sclera
                g2.color = Color(255, 255, 255)
                g2.fillOval((ex - eyeR).toInt(), (eyeY - eyeR).toInt(), eDiam, eDiam)

                // Tear water level (clipped to eye oval)
                val eyeClip = java.awt.geom.Ellipse2D.Float(ex - eyeR, eyeY - eyeR, eyeR * 2, eyeR * 2)
                g2.clip = eyeClip
                val fillH   = eyeR * 1.65f * tearFill
                val fillTop = eyeY + eyeR - fillH
                if (fillH > 0.4f) {
                    g2.color = Color(72, 148, 255, 155)
                    g2.fillRect((ex - eyeR - 1).toInt(), fillTop.toInt(),
                        (eyeR * 2 + 2).toInt(), (fillH + 1).toInt())
                }
                g2.clip = savedClip

                // Iris
                val irisR = eyeR * 0.58f
                g2.color = Color(22, 72, 200)
                g2.fillOval((ex - irisR).toInt(), (eyeY - irisR).toInt(),
                    (irisR * 2).toInt().coerceAtLeast(1), (irisR * 2).toInt().coerceAtLeast(1))

                // Pupil
                val pupilR = eyeR * 0.30f
                g2.color = Color(8, 8, 18)
                g2.fillOval((ex - pupilR).toInt(), (eyeY - pupilR).toInt(),
                    (pupilR * 2).toInt().coerceAtLeast(1), (pupilR * 2).toInt().coerceAtLeast(1))

                // Highlights
                g2.color = Color(255, 255, 255, 238)
                val h1 = (eyeR * 0.17f).coerceAtLeast(1f)
                g2.fillOval((ex - irisR * 0.38f - h1).toInt(), (eyeY - irisR * 0.52f - h1).toInt(),
                    (h1 * 2).toInt().coerceAtLeast(1), (h1 * 2).toInt().coerceAtLeast(1))
                val h2 = (eyeR * 0.10f).coerceAtLeast(0.5f)
                g2.fillOval((ex + irisR * 0.22f - h2).toInt(), (eyeY - irisR * 0.18f - h2).toInt(),
                    (h2 * 2).toInt().coerceAtLeast(1), (h2 * 2).toInt().coerceAtLeast(1))

                // Eye outline
                g2.stroke = BasicStroke(fr * 0.09f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                g2.color  = Color(32, 16, 4)
                g2.drawOval((ex - eyeR).toInt(), (eyeY - eyeR).toInt(), eDiam, eDiam)
            }

            // ── Flowing tears: 3 drops per eye, staggered, clipped to face ───
            val dropCycle = 72    // frames ≈ 1.2 s per drop
            val numDrops  = 3
            val faceClip  = java.awt.geom.Ellipse2D.Float(cx - fr, cy - fr, fr * 2, fr * 2)
            g2.clip = faceClip
            for (di in 0 until numDrops) {
                val fallProgress = ((noiseFrame + di * (dropCycle / numDrops)) % dropCycle).toFloat() / dropCycle
                val baseAlpha    = (tearFill * 215f * (1f - fallProgress * 0.60f)).toInt().coerceIn(0, 215)
                if (baseAlpha < 8) continue
                val dropY = eyeY + eyeR * 0.85f + fallProgress * fr * 0.80f
                val dR    = eyeR * 0.19f * (1f - fallProgress * 0.30f)
                val dH    = dR * 1.75f
                g2.color  = Color(72, 148, 255, baseAlpha)
                for (ex in listOf(eyeLx, eyeRx)) {
                    g2.fillOval((ex - dR).toInt(), (dropY - dH).toInt(),
                        (dR * 2).toInt().coerceAtLeast(1), (dH * 2).toInt().coerceAtLeast(1))
                }
            }
            g2.clip = savedClip

            // ── Mouth — slight quiver when tearFill is high ───────────────────
            val quiver = (Math.sin(noiseFrame * 0.14) * fr * 0.028f * tearFill).toFloat()
            g2.stroke  = BasicStroke(fr * 0.12f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g2.color   = Color(0x773300)
            val mouthY = cy + fr * 0.53f + quiver
            val mouth  = java.awt.geom.GeneralPath()
            mouth.moveTo(cx - fr * 0.27f, mouthY)
            mouth.curveTo(cx - fr * 0.09f, mouthY + fr * 0.085f,
                          cx + fr * 0.09f, mouthY + fr * 0.085f,
                          cx + fr * 0.27f, mouthY)
            g2.draw(mouth)

            g2.stroke = savedStroke
            g2.paint  = savedPaint
            g2.clip   = savedClip
        }

        private fun coffeeRowHeight(leftFm: java.awt.FontMetrics, emojiFm: java.awt.FontMetrics): Int {
            val btnH = emojiFm.height + 6
            return maxOf(leftFm.height, btnH)
        }

        /** Left label + coffee button on one row; returns y below the row. */
        private fun drawCoffeeRow(
            g2: Graphics2D,
            ins: java.awt.Insets,
            panelWidth: Int,
            y: Int,
            leftText: String,
            leftFont: Font,
            leftColor: Color,
        ): Int {
            val chartX = ins.left
            val chartW = panelWidth - ins.left - ins.right
            val btnText = S.coffeeLink
            val btnPadX = 8
            val btnPadY = 3
            g2.font = emojiFont
            val btnEFm = g2.fontMetrics
            val btnW = btnEFm.stringWidth(btnText) + btnPadX * 2
            val btnH = btnEFm.height + btnPadY * 2
            g2.font = leftFont
            val textFm = g2.fontMetrics
            val rowH = maxOf(textFm.height, btnH)
            val rowTop = y
            val btnX = chartX + chartW - btnW
            val btnY = rowTop + (rowH - btnH) / 2
            g2.font = leftFont
            g2.color = leftColor
            val textY = rowTop + (rowH - textFm.height) / 2 + textFm.ascent
            g2.drawString(leftText, ins.left, textY)
            if (ClaudeSettings.getInstance().hasDonated) {
                g2.font = monoFont
                val tbW = g2.fontMetrics.stringWidth(S.thanksForSupport) + btnPadX * 2 + THANKS_MINI_D + THANKS_MINI_GAP
                drawThanksWidget(g2, chartX + chartW - tbW, btnY, tbW, btnH)
            } else {
                g2.color = previewThemeColor(settingsPreviewLight, Color(0xFEF3C7), Color(0x2D1F00))
                g2.fillRoundRect(btnX, btnY, btnW, btnH, 6, 6)
                g2.font = emojiFont
                g2.color = previewThemeColor(settingsPreviewLight, Color(0xD97706), Color(0xF59E0B))
                g2.drawString(btnText, btnX + btnPadX, btnY + btnPadY + btnEFm.ascent)
                coffeeBounds = Rectangle(btnX, btnY, btnW, btnH)
            }
            return rowTop + rowH
        }

        /** Coffee button (or thanks widget) bottom-right (used when there is no chart row). */
        private fun drawCoffeeButton(g2: Graphics2D, ins: java.awt.Insets, panelWidth: Int, y: Int) {
            val chartX = ins.left
            val chartW = panelWidth - ins.left - ins.right
            val btnPadX = 8
            val btnPadY = 3
            g2.font = emojiFont
            val btnEFm = g2.fontMetrics
            val btnH = btnEFm.height + btnPadY * 2
            if (ClaudeSettings.getInstance().hasDonated) {
                g2.font = monoFont
                val tbW = g2.fontMetrics.stringWidth(S.thanksForSupport) + btnPadX * 2 + THANKS_MINI_D + THANKS_MINI_GAP
                drawThanksWidget(g2, chartX + chartW - tbW, y + 6, tbW, btnH)
            } else {
                val btnText = S.coffeeLink
                val btnW = btnEFm.stringWidth(btnText) + btnPadX * 2
                val btnX = chartX + chartW - btnW
                val btnY = y + 6
                g2.color = previewThemeColor(settingsPreviewLight, Color(0xFEF3C7), Color(0x2D1F00))
                g2.fillRoundRect(btnX, btnY, btnW, btnH, 6, 6)
                g2.color = previewThemeColor(settingsPreviewLight, Color(0xD97706), Color(0xF59E0B))
                g2.drawString(btnText, btnX + btnPadX, btnY + btnPadY + btnEFm.ascent)
                coffeeBounds = Rectangle(btnX, btnY, btnW, btnH)
            }
        }

        private fun drawRingRow(
            g2: Graphics2D, base: Font, insLeft: Int,
            startY: Int, eased: Float, fg: Color, dim: Color,
            arc1: Float, pct1: Float, color1: Color, label1: String, countdown1: String,
            arc2: Float, pct2: Float, color2: Color, label2: String, countdown2: String
        ): Int {
            val d = POPUP_RING_D
            val gap = 20
            val leftPad = (CONTENT_W - d * 2 - gap) / 2
            val x1 = insLeft + leftPad
            val x2 = x1 + d + gap
            val cx1 = x1 + d / 2
            val cx2 = x2 + d / 2
            val cy = startY + d / 2

            WidgetRenderer.drawRing(g2, x1, cy, d, RING_STROKE, (arc1 * eased).coerceIn(0f, 1f), color1)
            WidgetRenderer.drawRing(g2, x2, cy, d, RING_STROKE, (arc2 * eased).coerceIn(0f, 1f), color2)

            drawRingCenter(g2, cx1, cy, pct1, countdown1, color1, base, dim, 13f, 8f)
            drawRingCenter(g2, cx2, cy, pct2, countdown2, color2, base, dim, 13f, 8f)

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
            arc1: Float, pct1: Float, color1: Color, label1: String, countdown1: String,
            arc2: Float, pct2: Float, color2: Color, label2: String, countdown2: String,
            arc3: Float, pct3: Float, color3: Color, label3: String, countdown3: String,
            arc4: Float, pct4: Float, color4: Color, label4: String, countdown4: String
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

            val arcs = floatArrayOf(arc1, arc2, arc3, arc4)
            val pcts = floatArrayOf(pct1, pct2, pct3, pct4)
            val colors = arrayOf(color1, color2, color3, color4)
            val countdowns = arrayOf(countdown1, countdown2, countdown3, countdown4)

            arcs.forEachIndexed { i, arc ->
                WidgetRenderer.drawRing(g2, xs[i], cy, d, RING_4_STROKE, (arc * eased).coerceIn(0f, 1f), colors[i])
            }

            pcts.forEachIndexed { i, pct ->
                drawRingCenter(g2, cxs[i], cy, pct, countdowns[i], colors[i], base, dim, 11f, 6.5f)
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

        /**
         * Percent anchored at the ring center (identical Y for all four rings).
         * Countdown is drawn below the percent glyph box without shifting the percent up.
         */
        private fun drawRingCenter(
            g2: Graphics2D, cx: Int, cy: Int, pctFill: Float, countdown: String,
            color: Color, base: Font, dim: Color, pctSize: Float, cdSize: Float
        ) {
            g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
            val frc = g2.fontRenderContext
            val pctStr = "${(pctFill * 100).toInt()}%"
            val pctLayout = TextLayout(pctStr, base.deriveFont(Font.BOLD, pctSize), frc)
            val pctX = cx - pctLayout.advance / 2f
            val pctY = cy + (pctLayout.ascent - pctLayout.descent) / 2f
            g2.color = color
            pctLayout.draw(g2, pctX, pctY)

            if (countdown.isNotBlank()) {
                val cdLayout = TextLayout(countdown, monoFont.deriveFont(Font.PLAIN, cdSize), frc)
                val cdX = cx - cdLayout.advance / 2f
                val cdY = pctY + pctLayout.descent + RING_PCT_COUNTDOWN_GAP + cdLayout.ascent
                g2.color = dim
                cdLayout.draw(g2, cdX, cdY)
            }
        }

        private fun drawSideRing(
            g: Graphics2D, cx: Int, cy: Int,
            arcFill: Float, pctFill: Float, color: Color,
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
            if (arcFill > 0.005f) {
                g.color = color
                g.drawArc(rx, ry, od, od, 90, -(arcFill * 360).toInt())
            }

            val ringCx = cx + d / 2
            val dim = previewThemeColor(settingsPreviewLight, Color(0x666666), Color(0x999999))
            drawRingCenter(g, ringCx, cy, pctFill, countdown, color, font, dim, 9f, 7f)

            val labelFont = font.deriveFont(Font.BOLD, 9f)
            val fm = g.getFontMetrics(labelFont)
            g.font = labelFont
            g.color = previewThemeColor(settingsPreviewLight, Color(0x555555), Color(0xAAAAAA))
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
            g2.color = previewThemeColor(settingsPreviewLight, Color(0xE2E2E2), Color(0x383838))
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

        private fun formatCountdown5h(epochSeconds: Long) = formatCountdownWindow(epochSeconds, WINDOW_5H_SEC)
        private fun formatCountdown7d(epochSeconds: Long) = formatCountdownWindow(epochSeconds, WINDOW_7D_SEC)

        /** Countdown capped to the limit window (5h or 7d) so display never exceeds e.g. 7:00:00. */
        private fun formatCountdownWindow(epochSeconds: Long, windowSec: Long): String {
            val diff = (epochSeconds - Instant.now().epochSecond).coerceIn(0L, windowSec)
            if (diff <= 0) return S.soon
            return if (windowSec >= WINDOW_7D_SEC) {
                val days = diff / 86400
                val remH = (diff % 86400) / 3600
                val remM = ((diff % 86400) % 3600) / 60
                "${days}:${remH.toString().padStart(2, '0')}:${remM.toString().padStart(2, '0')}"
            } else {
                val hours = diff / 3600
                val minutes = (diff % 3600) / 60
                val seconds = diff % 60
                "${hours}:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
            }
        }
    }
}

/**
 * Off-screen settings popup preview. Does not add [ContentPanel] to the Swing tree (avoids ghost paint at 0,0).
 * No animation timer — logo is static in settings.
 */
internal class SettingsPopupPreviewSurface(
    data: TokenUsageData,
    historyOverride: List<HistoryPoint>?,
    light: Boolean,
) : JPanel() {

    private val contentPanel = ClaudePopupContent.ContentPanel(
        data,
        historyOverride,
        light,
        onPreviewFrame = null,
    )

    init {
        isOpaque = false
        contentPanel.border = JBUI.Borders.empty(10, 14, 6, 14)
    }

    fun setPreviewData(data: TokenUsageData, historyOverride: List<HistoryPoint>?) {
        contentPanel.setPreviewData(data, historyOverride)
    }

    fun setPreviewTheme(light: Boolean) {
        contentPanel.updatePreviewTheme(light)
    }

    fun advanceAnimation() {
        contentPanel.advanceSettingsPreviewAnimation()
    }

    fun prepareForAnimation() {
        contentPanel.prepareForSettingsPreview()
    }

    fun disposePreview() {
        contentPanel.disposeSettingsPreview()
    }

    override fun getPreferredSize(): Dimension = contentPanel.preferredSize

    override fun paintComponent(g: Graphics) {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        contentPanel.setSize(w, h)
        contentPanel.paint(g)
    }
}
