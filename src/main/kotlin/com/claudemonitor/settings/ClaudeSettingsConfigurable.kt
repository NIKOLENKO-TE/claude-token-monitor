package com.claudemonitor.settings

import com.claudemonitor.services.ClaudeApiService
import com.claudemonitor.statusbar.ClaudePopupContent
import com.claudemonitor.statusbar.ClaudeStatusBarWidget
import com.claudemonitor.statusbar.SettingsPopupPreviewSurface
import com.claudemonitor.statusbar.WidgetPreviewPanel
import com.intellij.ide.BrowserUtil
import javax.swing.SwingUtilities
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.PathManager
import com.intellij.openapi.options.Configurable
import com.intellij.ui.ColorPanel
import com.intellij.util.ui.JBUI
import java.awt.*
import java.awt.datatransfer.StringSelection
import java.awt.event.HierarchyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import java.awt.AlphaComposite
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.swing.*
import javax.swing.text.AttributeSet
import javax.swing.text.PlainDocument

private const val DEFAULT_PREVIEW_SCALE_PERCENT = 150

/** Live / Example badge next to popup preview title — rounded blue pill. */
private class PreviewDataChipLabel(text: String) : JLabel(text) {
    companion object {
        private val BADGE_BG = Color(0x3B, 0x82, 0xF6)
        private const val BADGE_RADIUS = 8f
        private const val BADGE_FONT_PT = 11f
    }

    init {
        font = font.deriveFont(Font.BOLD, BADGE_FONT_PT)
        foreground = Color.WHITE
        isOpaque = false
        border = JBUI.Borders.empty(3, 8, 3, 8)
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = BADGE_BG
        g2.fill(RoundRectangle2D.Float(0f, 0f, width.toFloat(), height.toFloat(), BADGE_RADIUS, BADGE_RADIUS))
        g2.color = foreground
        val fm = g2.fontMetrics
        val x = (width - fm.stringWidth(text)) / 2
        val y = (height - fm.height) / 2 + fm.ascent
        g2.drawString(text, x, y)
        g2.dispose()
    }
}

private class LengthLimitDocument(private val maxLen: Int) : PlainDocument() {
    override fun insertString(offs: Int, str: String?, attr: AttributeSet?) {
        if (str == null) return
        val room = maxLen - length
        if (room <= 0) return
        super.insertString(offs, if (str.length <= room) str else str.take(room), attr)
    }
}

private class ToggleSwitch(initial: Boolean = false) : JComponent() {

    var isSelected: Boolean = initial
        set(value) {
            if (field == value) return
            field = value
            repaint()
            changeListeners.forEach { it() }
        }

    private val changeListeners = mutableListOf<() -> Unit>()

    init {
        preferredSize = Dimension(36, 18)
        maximumSize   = Dimension(36, 18)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                isSelected = !isSelected
            }
        })
    }

    fun addChangeListener(l: () -> Unit) { changeListeners.add(l) }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val w = width
        val h = height
        g2.color = if (isSelected) Color(0x22, 0xC5, 0x5E) else Color(0x88, 0x88, 0x88)
        g2.fillRoundRect(0, 0, w, h, h, h)
        val thumbD = h - 4
        val thumbX = if (isSelected) w - thumbD - 2 else 2
        g2.color = Color.WHITE
        g2.fillOval(thumbX, 2, thumbD, thumbD)
        g2.dispose()
    }
}

/** Rounded frame around a preview bitmap; halo pad keeps a soft glow visible outside the image. */
private class PreviewFramePanel : JPanel(null) {
    companion object {
        const val BASE_RADIUS = 10
        const val HALO_PAD = 5
    }

    var cornerScalePercent: Int = DEFAULT_PREVIEW_SCALE_PERCENT

    init {
        isOpaque = false
    }

    private fun cornerRadius(): Int =
        kotlin.math.round(BASE_RADIUS * cornerScalePercent / 100.0).toInt().coerceAtLeast(4)

    fun mountPreview(comp: JComponent, slotWidth: Int? = null, alignContentRight: Boolean = false) {
        removeAll()
        add(comp)
        val ps = comp.preferredSize
        val cw = ps.width.coerceAtLeast(1)
        val ch = ps.height.coerceAtLeast(1)
        val innerW = cw + HALO_PAD * 2
        val innerH = ch + HALO_PAD * 2
        val fw = slotWidth?.coerceAtLeast(innerW) ?: innerW
        val x = if (alignContentRight && fw > innerW) fw - HALO_PAD - cw else HALO_PAD
        comp.setBounds(x, HALO_PAD, cw, ch)
        lockSize(Dimension(fw, innerH))
    }

    private fun lockSize(dim: Dimension) {
        preferredSize = dim
        minimumSize = dim
        maximumSize = dim
    }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val light = PreviewDisplayTheme.lightPreview
        val pad = HALO_PAD
        val cardW = (w - pad * 2).coerceAtLeast(1)
        val cardH = (h - pad * 2).coerceAtLeast(1)
        val haloLayers = if (light) {
            intArrayOf(14, 10, 6)
        } else {
            intArrayOf(22, 14, 8)
        }
        for (i in haloLayers.indices.reversed()) {
            val spread = i + 1
            val alpha = haloLayers[i]
            g2.color = if (light) Color(0x6B, 0x72, 0x80, alpha) else Color(0xE2, 0xE8, 0xF0, alpha)
            g2.fillRoundRect(
                pad - spread, pad - spread,
                cardW + spread * 2, cardH + spread * 2,
                cornerRadius() + spread, cornerRadius() + spread,
            )
        }
        val r = cornerRadius()
        g2.color = PreviewDisplayTheme.widgetBackground()
        g2.fillRoundRect(pad, pad, cardW, cardH, r, r)
        g2.color = if (light) Color(0, 0, 0, 28) else Color(255, 255, 255, 45)
        g2.drawRoundRect(pad, pad, cardW - 1, cardH - 1, r, r)
        g2.dispose()
        super.paintComponent(g)
    }

    override fun paintChildren(g: Graphics) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val pad = HALO_PAD.toFloat()
        val r = cornerRadius().toFloat()
        g2.clip = RoundRectangle2D.Float(pad, pad, (width - pad * 2).coerceAtLeast(1f), (height - pad * 2).coerceAtLeast(1f), r, r)
        super.paintChildren(g2)
        g2.dispose()
    }
}

/** Shows a pre-rendered preview bitmap only (no live Swing popup in the tree). */
private class PreviewImagePanel : JPanel(null) {
    private var image: BufferedImage? = null

    init {
        isOpaque = false
    }

    fun setImage(image: BufferedImage?) {
        this.image = image
    }

    override fun getPreferredSize(): Dimension {
        val img = image ?: return Dimension(1, 1)
        return Dimension(img.width.coerceAtLeast(1), img.height.coerceAtLeast(1))
    }

    override fun getMaximumSize(): Dimension = preferredSize

    override fun getMinimumSize(): Dimension = preferredSize

    override fun paintComponent(g: Graphics) {
        val img = image ?: return
        val g2 = g.create() as Graphics2D
        applyPreviewRenderHints(g2)
        val dw = width.coerceAtLeast(1)
        val dh = height.coerceAtLeast(1)
        if (img.width == dw && img.height == dh) {
            g2.drawImage(img, 0, 0, null)
        } else {
            g2.drawImage(img, 0, 0, dw, dh, null)
        }
        g2.dispose()
    }
}

private fun applyPreviewRenderHints(g2: Graphics2D) {
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
    g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
    g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
}

private fun renderPreviewBitmap(comp: JComponent, scalePercent: Int, drawExampleBadge: Boolean): BufferedImage {
    val w = comp.preferredSize.width.coerceAtLeast(1)
    val h = comp.preferredSize.height.coerceAtLeast(1)
    comp.setSize(w, h)
    val scale = scalePercent / 100.0
    val dw = kotlin.math.ceil(w * scale).toInt().coerceAtLeast(1)
    val dh = kotlin.math.ceil(h * scale).toInt().coerceAtLeast(1)
    val img = BufferedImage(dw, dh, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics() as Graphics2D
    applyPreviewRenderHints(g)
    g.composite = AlphaComposite.Clear
    g.fillRect(0, 0, dw, dh)
    g.composite = AlphaComposite.SrcOver
    g.scale(scale, scale)
    comp.paint(g)
    g.dispose()
    if (drawExampleBadge) {
        val g2 = img.createGraphics() as Graphics2D
        applyPreviewRenderHints(g2)
        PreviewSampleData.drawExampleBadge(g2, dw, dh)
        g2.dispose()
    }
    return img
}

/** Widget preview bitmap — tight to panel size (no wide slot / right crop). */
private fun renderWidgetPreviewBitmap(panel: JComponent, scalePercent: Int): BufferedImage =
    renderPreviewBitmap(panel, scalePercent, drawExampleBadge = false)

private fun scaledPreviewSize(logicalW: Int, logicalH: Int, scalePercent: Int): Dimension {
    val scale = scalePercent / 100.0
    return Dimension(
        kotlin.math.ceil(logicalW * scale).toInt().coerceAtLeast(1),
        kotlin.math.ceil(logicalH * scale).toInt().coerceAtLeast(1),
    )
}

class ClaudeSettingsConfigurable : Configurable {

    private var panel: JPanel? = null
    private var apiKeyField: JPasswordField? = null
    private var accountLabelField: JTextField? = null
    private var refreshSpinner: JSpinner? = null
    private var langCombo: JComboBox<Language>? = null
    private var notify5hSpinner: JSpinner? = null
    private var notify7dSpinner: JSpinner? = null
    private var statusLabel: JLabel? = null
    private var statusUpdateListener: (() -> Unit)? = null

    // Appearance section state
    private var previewPanel: WidgetPreviewPanel? = null
    private var colorLowPanel: ColorPanel? = null
    private var colorMidPanel: ColorPanel? = null
    private var colorHighPanel: ColorPanel? = null
    private var thresholdLowMidSpinner: JSpinner? = null
    private var thresholdMidHighSpinner: JSpinner? = null
    private var textFormatCombo: JComboBox<StatusTextFormat>? = null
    private var chartHeightSpinner: JSpinner? = null
    private var ringStrokeSpinner: JSpinner? = null
    private var indicatorStrokeSpinner: JSpinner? = null
    private var barLengthSpinner: JSpinner? = null
    private var barThicknessSpinner: JSpinner? = null
    private var elementSpacingSpinner: JSpinner? = null
    private var statusTextFontSizeSpinner: JSpinner? = null
    private var showPercentSignCheck: JCheckBox? = null
    private var badgeTransparentCheck: JCheckBox? = null
    private var colorErrorPanel: ColorPanel? = null
    private var colorIdlePanel: ColorPanel? = null
    private var elementListContainer: JPanel? = null
    private var overlayListContainer: JPanel? = null
    private var showTextToggle: ToggleSwitch? = null
    private var showDotToggle: ToggleSwitch? = null
    private var showPopupDotToggle: ToggleSwitch? = null
    private var barsAsRingsToggle: ToggleSwitch? = null

    // Logo animation tuning (preset combos)
    private var logoRotSpeedCombo: JComboBox<Float>? = null
    private var logoBreatheAmpCombo: JComboBox<Float>? = null
    private var logoBreatheSpeedCombo: JComboBox<Float>? = null
    private var logoGlitchFreqCombo: JComboBox<Float>? = null
    private var logoNoiseCountCombo: JComboBox<Int>? = null
    private var logoParticleCountCombo: JComboBox<Int>? = null
    private var logoTrailLenCombo: JComboBox<Int>? = null
    private var logoOrbitSpeedCombo: JComboBox<Float>? = null
    private var logoMarbleCountCombo: JComboBox<Int>? = null
    /** Tracks Live vs Example for popup surface recreation on toggle. */
    private var previewSurfaceExampleMode: Boolean? = null
    private var popupHideDelaySpinner: JSpinner? = null
    private var chartTimeIntervalCombo: JComboBox<ChartTimeInterval>? = null
    private var showChartToggle: ToggleSwitch? = null
    private var chartShow5hUsageToggle: ToggleSwitch? = null
    private var chartShow5hLeftToggle: ToggleSwitch? = null
    private var chartShow7dUsageToggle: ToggleSwitch? = null
    private var chartShow7dLeftToggle: ToggleSwitch? = null
    private var chartColor5hUsagePanel: ColorPanel? = null
    private var chartColor5hLeftPanel: ColorPanel? = null
    private var chartColor7dUsagePanel: ColorPanel? = null
    private var chartColor7dLeftPanel: ColorPanel? = null

    private var popupPreviewContainer: PreviewFramePanel? = null
    private var widgetPreviewContainer: PreviewFramePanel? = null
    private var popupPreviewImage: PreviewImagePanel? = null
    private var widgetPreviewImage: PreviewImagePanel? = null
    private var settingsPopupSurface: SettingsPopupPreviewSurface? = null
    private var popupPreviewAnimTimer: Timer? = null
    private var popupPreviewScaleCombo: JComboBox<Int>? = null
    private var previewThemeToggle: ToggleSwitch? = null
    private var previewDataToggle: ToggleSwitch? = null
    private var previewExampleChip: JLabel? = null
    private var originalState: ClaudeSettings.State? = null
    private var wasApplied = false
    private var donorUsernameField: JTextField? = null
    private var donorStatusLabel: JLabel? = null
    private var donorVerifyBtn: JButton? = null
    /** Blocks preview refresh / updatePreview while bulk-syncing UI (reset, restore defaults). */
    private var suppressPreviewUpdates = false

    private var showRing5h = true
    private var showRing7d = true
    private var showBar5h  = true
    private var showBar7d  = true
    private var showStatusText = false
    private var showDot    = true
    private var showPopupDot = true
    private var barsAsRings = false
    private var badgeTransparent = false
    private var elementRows = mutableListOf("ring5h", "bars", "ring7d")

    companion object {
        private const val CONSOLE_URL = "https://console.anthropic.com/settings/keys"
        private const val DONATE_URL  = "https://buymeacoffee.com/viewlan"
        private const val GITHUB_URL  = "https://github.com/NIKOLENKO-TE/claude-token-monitor"
        private const val ACCOUNT_LABEL_COLUMNS = 22
        private const val ACCOUNT_LABEL_MAX_LENGTH = 256
        // Replace with your deployed Cloudflare Worker URL after `wrangler deploy`
        private const val DONOR_VERIFY_URL = "https://claude-token-monitor-verify.nikolenkote.workers.dev/verify"
    }

    override fun getDisplayName() = "Claude Token Monitor"

    override fun createComponent(): JComponent {
        originalState = ClaudeSettings.getInstance().getState().copy()
        wasApplied = false
        val s = ClaudeSettings.getInstance()
        apiKeyField        = JPasswordField(40).apply { text = s.apiKey }
        accountLabelField  = JTextField(ACCOUNT_LABEL_COLUMNS).apply {
            document = LengthLimitDocument(ACCOUNT_LABEL_MAX_LENGTH)
            text = s.accountLabel.take(ACCOUNT_LABEL_MAX_LENGTH)
            toolTipText = S.accountLabelHint
        }
        refreshSpinner     = JSpinner(SpinnerNumberModel(s.refreshIntervalSeconds, 10, 3600, 10))
        langCombo          = JComboBox(Language.entries.toTypedArray()).apply {
            selectedItem = s.language
            prototypeDisplayValue = Language.DE
        }

        val content = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = JBUI.Borders.empty(4)
            add(buildLinksPanel())
            add(Box.createVerticalStrut(8))
            add(buildAuthSection())
            add(Box.createVerticalStrut(8))
            add(buildDonorSection())
            add(Box.createVerticalStrut(8))
            add(buildOptionsSection())
            add(Box.createVerticalStrut(8))
            add(buildAppearanceSection())
            add(Box.createVerticalStrut(8))
            add(buildStatusSection())
        }
        val outer = JPanel(BorderLayout())
        outer.add(content, BorderLayout.NORTH)
        panel = outer
        return outer
    }

    private fun buildLinksPanel(): JPanel {
        val linkPanel = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0))
        linkPanel.isOpaque = false
        linkPanel.alignmentX = Component.LEFT_ALIGNMENT
        linkPanel.add(JButton("☕ Buy me a coffee").apply {
            toolTipText = "Support the author"
            addActionListener { BrowserUtil.browse(DONATE_URL) }
        })
        linkPanel.add(JButton("GitHub").apply {
            toolTipText = "Project on GitHub"
            addActionListener { BrowserUtil.browse(GITHUB_URL) }
        })
        linkPanel.add(JButton(S.resetAllSettingsBtn).apply {
            addActionListener { resetAllSettingsToDefaults() }
        })
        return linkPanel
    }

    private fun buildAuthSection(): JPanel {
        val p = sectionPanel(S.authSection)
        p.add(JLabel(S.authInfo), gbc(0, 0, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, width = 2, top = 6))

        val btnRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0)).apply { isOpaque = false }
        btnRow.add(JButton(S.autofillBtn).apply  { addActionListener { pasteOAuthToken() } })
        btnRow.add(JButton(S.openConsoleBtn).apply { addActionListener { BrowserUtil.browse(CONSOLE_URL) } })
        p.add(btnRow, gbc(0, 1, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, width = 2, top = 6))

        p.add(JLabel(S.tokenFieldLabel), gbc(0, 2, top = 8))
        p.add(apiKeyField!!, gbc(1, 2, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 8))
        p.add(JLabel(S.tokenStorageNote),
            gbc(0, 3, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, width = 2, top = 4))
        return p
    }

    private fun buildDonorSection(): JPanel {
        val s = ClaudeSettings.getInstance()
        val p = sectionPanel(S.donorSection)

        donorUsernameField = JTextField(20).apply {
            text = s.donorUsername
            toolTipText = "Your username on buymeacoffee.com/viewlan"
            isEnabled = !s.hasDonated
        }
        donorStatusLabel = JLabel(
            if (s.hasDonated) S.donorVerifySuccess(s.donorUsername) else ""
        )
        donorVerifyBtn = JButton(if (s.hasDonated) S.donorVerifiedBtn else S.donorVerifyBtn).apply {
            isEnabled = !s.hasDonated
            addActionListener { verifyDonation() }
        }

        val row = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0)).apply { isOpaque = false }
        row.add(JLabel(S.donorUsernameLabel))
        row.add(donorUsernameField!!)
        row.add(donorVerifyBtn!!)
        row.add(donorStatusLabel!!)

        p.add(row, gbc(0, 0, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, width = 2, top = 6))
        return p
    }

    private fun verifyDonation() {
        val username = donorUsernameField?.text?.trim() ?: return
        if (username.isBlank()) {
            donorStatusLabel?.text = S.donorVerifyFail
            return
        }
        donorVerifyBtn?.isEnabled = false
        donorStatusLabel?.text = S.donorVerifying

        Thread {
            try {
                val encoded = java.net.URLEncoder.encode(username, "UTF-8")
                val uri = java.net.URI.create("$DONOR_VERIFY_URL?username=$encoded")
                val request = java.net.http.HttpRequest.newBuilder()
                    .uri(uri)
                    .GET()
                    .timeout(java.time.Duration.ofSeconds(10))
                    .build()
                val client = java.net.http.HttpClient.newBuilder()
                    .connectTimeout(java.time.Duration.ofSeconds(10))
                    .build()
                val response = client.send(request, java.net.http.HttpResponse.BodyHandlers.ofString())
                val verified = response.statusCode() == 200 && response.body().contains("\"verified\":true")

                javax.swing.SwingUtilities.invokeLater {
                    if (verified) {
                        ClaudeSettings.getInstance().hasDonated = true
                        ClaudeSettings.getInstance().donorUsername = username
                        // Update snapshot so disposeUIResources won't revert on close-without-Apply
                        originalState = ClaudeSettings.getInstance().getState().copy()
                        donorStatusLabel?.text = S.donorVerifySuccess(username)
                        donorVerifyBtn?.text = S.donorVerifiedBtn
                        donorVerifyBtn?.isEnabled = false
                        donorUsernameField?.isEnabled = false
                    } else {
                        donorStatusLabel?.text = S.donorVerifyFail
                        donorVerifyBtn?.isEnabled = true
                    }
                }
            } catch (_: Exception) {
                javax.swing.SwingUtilities.invokeLater {
                    donorStatusLabel?.text = S.donorVerifyError
                    donorVerifyBtn?.isEnabled = true
                }
            }
        }.also { it.isDaemon = true }.start()
    }

    private fun optionsRow(vararg parts: JComponent): JPanel = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.X_AXIS)
        isOpaque = false
        alignmentX = Component.LEFT_ALIGNMENT
        parts.forEachIndexed { i, c ->
            if (i > 0) add(Box.createHorizontalStrut(12))
            c.alignmentX = Component.LEFT_ALIGNMENT
            add(c)
        }
        add(Box.createHorizontalGlue())
        val h = preferredSize.height.coerceAtLeast(1)
        maximumSize = Dimension(Int.MAX_VALUE, h)
    }

    private fun buildOptionsSection(): JPanel {
        val s = ClaudeSettings.getInstance()
        val p = sectionPanel(S.optionsSection)

        langCombo!!.preferredSize = langCombo!!.preferredSize
        langCombo!!.maximumSize = Dimension(langCombo!!.preferredSize.width + 8, langCombo!!.preferredSize.height)

        notify5hSpinner = JSpinner(SpinnerNumberModel(s.notifyThreshold5h.coerceIn(0, 100), 0, 100, 5))
        notify7dSpinner = JSpinner(SpinnerNumberModel(s.notifyThreshold7d.coerceIn(0, 100), 0, 100, 5))
        popupHideDelaySpinner = JSpinner(SpinnerNumberModel(s.popupHideDelayMs.coerceIn(500, 30000), 500, 30000, 500))

        val row1 = optionsRow(
            JLabel(S.accountLabelField), accountLabelField!!,
            JLabel(S.refreshLabel), refreshSpinner!!, JLabel(S.refreshUnit),
            JLabel(S.languageLabel), langCombo!!,
        )
        val row2 = optionsRow(
            JLabel(S.notifyThreshold5hLabel), notify5hSpinner!!, JLabel("%"),
            JLabel(S.notifyThreshold7dLabel), notify7dSpinner!!, JLabel("%"),
            JLabel(S.popupHideDelayLabel), popupHideDelaySpinner!!, JLabel(S.popupHideDelayUnit),
        )
        p.add(row1, gbc(0, 0, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, width = 2, top = 6))
        p.add(row2, gbc(0, 1, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, width = 2, top = 4))
        return p
    }

    // ─────────────── Appearance section ───────────────

    private fun buildAppearanceSection(): JPanel {
        val s = ClaudeSettings.getInstance()
        showRing5h       = s.showRing5h
        showRing7d       = s.showRing7d
        showBar5h        = s.showBar5h
        showBar7d        = s.showBar7d
        showStatusText   = s.showStatusText
        showDot          = s.showDot
        showPopupDot     = s.showPopupDot
        barsAsRings      = s.barsAsRings
        badgeTransparent = s.badgeTransparent
        elementRows      = s.elementOrder.toMutableList()

        val outer = JPanel(BorderLayout())
        outer.border = BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), S.appearanceSection)
        outer.alignmentX = Component.LEFT_ALIGNMENT

        // ── Toggles (created once, reused in rebuildElementList) ────────────
        val dotToggle = ToggleSwitch(showDot).also { showDotToggle = it }
        dotToggle.addChangeListener { showDot = dotToggle.isSelected; updatePreview() }

        val popupDotToggle = ToggleSwitch(showPopupDot).also { showPopupDotToggle = it }
        popupDotToggle.addChangeListener { showPopupDot = popupDotToggle.isSelected; updatePreview() }

        val barsAsRingsT = ToggleSwitch(barsAsRings).also { barsAsRingsToggle = it }
        barsAsRingsT.addChangeListener { barsAsRings = barsAsRingsT.isSelected; updatePreview() }

        val textToggle = ToggleSwitch(showStatusText).also { showTextToggle = it }
        textFormatCombo = JComboBox(StatusTextFormat.entries.toTypedArray()).apply {
            selectedItem = s.textFormat; isEnabled = showStatusText
        }
        statusTextFontSizeSpinner = JSpinner(SpinnerNumberModel(s.statusTextFontSize.coerceIn(7, 20), 7, 20, 1)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { updatePreview() }
        }
        showPercentSignCheck = JCheckBox(S.showPercentSignLabel, s.showPercentSign).apply {
            isOpaque = false; isEnabled = showStatusText
            addActionListener { updatePreview() }
        }
        badgeTransparentCheck = JCheckBox(S.badgeTransparentLabel, s.badgeTransparent).apply {
            isOpaque = false; isEnabled = showStatusText
            addActionListener { badgeTransparent = isSelected; updatePreview() }
        }
        textToggle.addChangeListener {
            showStatusText = textToggle.isSelected
            textFormatCombo?.isEnabled = showStatusText
            statusTextFontSizeSpinner?.isEnabled = showStatusText
            badgeTransparentCheck?.isEnabled = showStatusText
            syncShowPercentSignEnabled()
            updatePreview()
        }
        textFormatCombo!!.addActionListener {
            syncShowPercentSignEnabled()
            updatePreview()
        }
        syncShowPercentSignEnabled()

        // ── Element + Overlay containers ─────────────────────────────────────
        elementListContainer = JPanel(GridBagLayout()).apply { isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT }
        overlayListContainer = JPanel(GridBagLayout()).apply { isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT }
        rebuildElementList()

        // ── Col 1: Elements ──────────────────────────────────────────────────
        val col1 = colPanel()
        col1.add(subSectionSep(S.elementsLabel))
        col1.add(elementListContainer!!)

        // ── Col 2: Overlays ──────────────────────────────────────────────────
        val col2 = colPanel()
        col2.add(subSectionSep(S.overlaysLabel))
        col2.add(overlayListContainer!!)

        // ── Col 5: Previews ──────────────────────────────────────────────────
        val col5 = buildPreviewColumn()

        // ── Colors ───────────────────────────────────────────────────────────
        colorLowPanel   = ColorPanel().apply { selectedColor = s.colorLow;   addActionListener { updatePreview() } }
        colorMidPanel   = ColorPanel().apply { selectedColor = s.colorMid;   addActionListener { updatePreview() } }
        colorHighPanel  = ColorPanel().apply { selectedColor = s.colorHigh;  addActionListener { updatePreview() } }
        colorErrorPanel = ColorPanel().apply { selectedColor = s.colorError; addActionListener { updatePreview() } }
        colorIdlePanel  = ColorPanel().apply { selectedColor = s.colorIdle;  addActionListener { updatePreview() } }

        thresholdLowMidSpinner = JSpinner(SpinnerNumberModel(s.thresholdLowMid.coerceIn(1, 99), 1, 99, 5)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { enforceThrOrder(); updatePreview() }
        }
        thresholdMidHighSpinner = JSpinner(SpinnerNumberModel(s.thresholdMidHigh.coerceIn(2, 100), 2, 100, 5)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { enforceThrOrder(); updatePreview() }
        }

        val colorsCol = colPanel()
        colorsCol.add(subSectionSep(S.colorsLabel))
        colorsCol.add(flowRowLeft {
            add(JLabel(S.colorLowShort));  add(colorLowPanel!!)
            add(JLabel("→")); add(thresholdLowMidSpinner!!); add(JLabel("% →"))
            add(JLabel(S.colorMidShort));  add(colorMidPanel!!)
            add(JLabel("→")); add(thresholdMidHighSpinner!!); add(JLabel("% →"))
            add(JLabel(S.colorHighShort)); add(colorHighPanel!!)
        })
        colorsCol.add(flowRowLeft {
            add(JLabel(S.colorErrorLabel)); add(colorErrorPanel!!)
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.colorIdleLabel)); add(colorIdlePanel!!)
        })

        // ── Sizes ────────────────────────────────────────────────────────────
        ringStrokeSpinner = JSpinner(SpinnerNumberModel(s.ringStroke.coerceIn(1, 10), 1, 10, 1)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { updatePreview() }
        }
        indicatorStrokeSpinner = JSpinner(SpinnerNumberModel(s.indicatorStroke.coerceIn(1, 8), 1, 8, 1)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { updatePreview() }
        }
        barLengthSpinner = JSpinner(SpinnerNumberModel(s.barLength.coerceIn(20, 200), 20, 200, 2)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { updatePreview() }
        }
        barThicknessSpinner = JSpinner(SpinnerNumberModel(s.barThickness.coerceIn(2, 30), 2, 30, 1)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { updatePreview() }
        }
        elementSpacingSpinner = JSpinner(SpinnerNumberModel(s.elementSpacing.coerceIn(0, 20), 0, 20, 1)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { updatePreview() }
        }

        val sizesCol = colPanel()
        sizesCol.add(subSectionSep(S.sizeLabel))
        sizesCol.add(flowRowLeft {
            add(JLabel(S.ringStrokeLabel));      add(ringStrokeSpinner!!);      add(JLabel(S.pixelsUnit))
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.indicatorStrokeLabel)); add(indicatorStrokeSpinner!!); add(JLabel(S.pixelsUnit))
        })
        sizesCol.add(flowRowLeft {
            add(JLabel(S.barLengthLabel));      add(barLengthSpinner!!);      add(JLabel(S.pixelsUnit))
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.barThicknessLabel));   add(barThicknessSpinner!!);   add(JLabel(S.pixelsUnit))
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.elementSpacingLabel)); add(elementSpacingSpinner!!); add(JLabel(S.pixelsUnit))
        })
        addLogoAnimBlock(s, sizesCol)

        // ── Col 3: Chart + Colors + Size + Logo Animation ────────────────────
        val col3 = buildChartColumn(s, colorsCol, sizesCol)

        // ── Main grid ────────────────────────────────────────────────────────
        val mainGrid = JPanel(GridBagLayout()).apply { isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT }
        fun colGbc(gx: Int, gy: Int, gw: Int = 1, gh: Int = 1, top: Int = 0) = GridBagConstraints().apply {
            gridx = gx; gridy = gy; gridwidth = gw; gridheight = gh
            weightx = 0.0; weighty = 0.0
            fill = GridBagConstraints.NONE
            anchor = GridBagConstraints.NORTHWEST
            insets = Insets(top, 0, 0, if (gx < 2) 6 else 0)
        }
        mainGrid.add(leftAlignColumn(col1), colGbc(0, 0))
        mainGrid.add(leftAlignColumn(col2), colGbc(1, 0))
        mainGrid.add(leftAlignColumn(col5), colGbc(2, 0, gh = 2))
        mainGrid.add(leftAlignColumn(col3), colGbc(0, 1, gw = 2, top = 4))

        // ── Assemble ─────────────────────────────────────────────────────────
        val content = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            add(mainGrid)
        }
        outer.add(content, BorderLayout.WEST)
        return outer
    }

    private fun colPanel(): JPanel = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        isOpaque = false
        alignmentX = Component.LEFT_ALIGNMENT
    }

    /** Flow row sized to its contents (does not stretch to full column width). */
    private fun flowRowLeft(init: JPanel.() -> Unit): JPanel {
        val row = JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            init()
        }
        val ps = row.preferredSize
        row.maximumSize = Dimension(ps.width.coerceAtLeast(1), ps.height.coerceAtLeast(1))
        return row
    }

    private fun chartFlowRow(init: JPanel.() -> Unit): JPanel = flowRowLeft(init)

    /** Wraps a column so BoxLayout parents do not stretch it horizontally. */
    private fun leftAlignColumn(panel: JPanel): JPanel =
        JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            add(panel)
            val ps = preferredSize
            maximumSize = Dimension(ps.width.coerceAtLeast(1), ps.height.coerceAtLeast(1))
        }

    private fun buildChartColumn(s: ClaudeSettings, colorsCol: JPanel, sizesCol: JPanel): JPanel {
        chartTimeIntervalCombo = JComboBox(ChartTimeInterval.entries.toTypedArray()).apply {
            selectedItem = s.chartTimeInterval
            addActionListener { updatePreview() }
        }
        chartHeightSpinner = JSpinner(SpinnerNumberModel(s.chartHeight.coerceIn(20, 200), 20, 200, 4)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { updatePreview() }
        }

        chartColor5hUsagePanel = ColorPanel().apply { selectedColor = s.chartColor5hUsage; addActionListener { updatePreview() } }
        chartColor5hLeftPanel  = ColorPanel().apply { selectedColor = s.chartColor5hLeft;  addActionListener { updatePreview() } }
        chartColor7dUsagePanel = ColorPanel().apply { selectedColor = s.chartColor7dUsage; addActionListener { updatePreview() } }
        chartColor7dLeftPanel  = ColorPanel().apply { selectedColor = s.chartColor7dLeft;  addActionListener { updatePreview() } }

        val showChartT = ToggleSwitch(s.showChart).also { showChartToggle = it; it.addChangeListener { updatePreview() } }
        val show5hU    = ToggleSwitch(s.chartShow5hUsage).also { chartShow5hUsageToggle = it; it.addChangeListener { updatePreview() } }
        val show5hL    = ToggleSwitch(s.chartShow5hLeft).also  { chartShow5hLeftToggle  = it; it.addChangeListener { updatePreview() } }
        val show7dU    = ToggleSwitch(s.chartShow7dUsage).also { chartShow7dUsageToggle = it; it.addChangeListener { updatePreview() } }
        val show7dL    = ToggleSwitch(s.chartShow7dLeft).also  { chartShow7dLeftToggle  = it; it.addChangeListener { updatePreview() } }

        return colPanel().apply {
            add(subSectionSep(S.chartSection))
            add(chartFlowRow {
                add(showChartT); add(JLabel(S.showChartLabel))
                add(Box.createHorizontalStrut(12))
                add(JLabel(S.chartHeightLabel)); add(chartHeightSpinner!!); add(JLabel(S.pixelsUnit))
                add(Box.createHorizontalStrut(8))
                add(JLabel(S.chartIntervalLabel)); add(chartTimeIntervalCombo!!)
            })
            add(chartFlowRow {
                add(show5hU); add(JLabel(S.chartSeries5hUsage)); add(chartColor5hUsagePanel!!)
                add(Box.createHorizontalStrut(8))
                add(show5hL); add(JLabel(S.chartSeries5hLeft)); add(chartColor5hLeftPanel!!)
            })
            add(chartFlowRow {
                add(show7dU); add(JLabel(S.chartSeries7dUsage)); add(chartColor7dUsagePanel!!)
                add(Box.createHorizontalStrut(8))
                add(show7dL); add(JLabel(S.chartSeries7dLeft)); add(chartColor7dLeftPanel!!)
            })
            add(colorsCol)
            add(sizesCol)
        }
    }

    private fun logoAnimCell(label: String, control: JComponent): JPanel =
        JPanel(FlowLayout(FlowLayout.LEFT, 2, 0)).apply {
            isOpaque = false
            add(JLabel(label))
            add(control)
        }

    private fun logoAnimRow(vararg cells: JComponent): JPanel {
        val row = JPanel(GridBagLayout()).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
        }
        cells.forEachIndexed { i, cell ->
            row.add(cell, GridBagConstraints().apply {
                gridx = i; gridy = 0; weightx = 0.0; fill = GridBagConstraints.NONE
                anchor = GridBagConstraints.WEST
                insets = Insets(2, 0, 2, if (i < cells.lastIndex) 10 else 0)
            })
        }
        val ps = row.preferredSize
        row.maximumSize = Dimension(ps.width.coerceAtLeast(1), ps.height.coerceAtLeast(1))
        return row
    }

    private fun floatPresetCombo(values: FloatArray, current: Float, onChange: () -> Unit): JComboBox<Float> {
        val items = values.toTypedArray()
        return JComboBox(items).apply {
            selectedItem = LogoAnimPresets.nearest(values, current)
            renderer = object : DefaultListCellRenderer() {
                override fun getListCellRendererComponent(
                    list: JList<*>?, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean,
                ): java.awt.Component {
                    val c = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus) as JLabel
                    c.text = if (value is Float) LogoAnimPresets.formatFloat(value) else ""
                    return c
                }
            }
            addActionListener { onChange() }
        }
    }

    private fun intPresetCombo(values: IntArray, current: Int, onChange: () -> Unit): JComboBox<Int> =
        JComboBox(values.toTypedArray()).apply {
            selectedItem = LogoAnimPresets.nearest(values, current)
            addActionListener { onChange() }
        }

    private fun addLogoAnimBlock(s: ClaudeSettings, parent: JPanel) {
        fun onLogoChange() {
            syncLogoSettingsFromCombos()
            if (!suppressPreviewUpdates) refreshAllPreviews()
        }

        logoRotSpeedCombo      = floatPresetCombo(LogoAnimPresets.ROT_SPEED, s.logoRotSpeed, ::onLogoChange)
        logoBreatheAmpCombo    = floatPresetCombo(LogoAnimPresets.BREATHE_AMP, s.logoBreatheAmp, ::onLogoChange)
        logoBreatheSpeedCombo  = floatPresetCombo(LogoAnimPresets.BREATHE_SPEED, s.logoBreatheSpeed, ::onLogoChange)
        logoGlitchFreqCombo    = floatPresetCombo(LogoAnimPresets.GLITCH_FREQ, s.logoGlitchFreq, ::onLogoChange)
        logoNoiseCountCombo    = intPresetCombo(LogoAnimPresets.NOISE_COUNT, s.logoNoiseCount, ::onLogoChange)
        logoParticleCountCombo = intPresetCombo(LogoAnimPresets.PARTICLE_COUNT, s.logoParticleCount, ::onLogoChange)
        logoTrailLenCombo      = intPresetCombo(LogoAnimPresets.TRAIL_LEN, s.logoTrailLen, ::onLogoChange)
        logoOrbitSpeedCombo    = floatPresetCombo(LogoAnimPresets.ORBIT_SPEED, s.logoOrbitSpeed, ::onLogoChange)
        logoMarbleCountCombo   = intPresetCombo(LogoAnimPresets.MARBLE_COUNT, s.logoMarbleCount, ::onLogoChange)

        val resetBtn = JButton(S.logoAnimResetBtn).apply {
            addActionListener { resetLogoAnimToDefaults() }
        }

        parent.add(subSectionSep(S.logoAnimSection))
        val grid = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            add(logoAnimRow(
                logoAnimCell(S.logoRotSpeedLabel, logoRotSpeedCombo!!),
                logoAnimCell(S.logoBreatheAmpLabel, logoBreatheAmpCombo!!),
                logoAnimCell(S.logoBreatheSpeedLabel, logoBreatheSpeedCombo!!),
            ))
            add(logoAnimRow(
                logoAnimCell(S.logoOrbitSpeedLabel, logoOrbitSpeedCombo!!),
                logoAnimCell(S.logoGlitchFreqLabel, logoGlitchFreqCombo!!),
                logoAnimCell(S.logoNoiseCountLabel, logoNoiseCountCombo!!),
            ))
            add(logoAnimRow(
                logoAnimCell(S.logoParticleCountLabel, logoParticleCountCombo!!),
                logoAnimCell(S.logoTrailLenLabel, logoTrailLenCombo!!),
                logoAnimCell(S.logoMarbleCountLabel, logoMarbleCountCombo!!),
            ))
            val ps = preferredSize
            maximumSize = Dimension(ps.width.coerceAtLeast(1), ps.height.coerceAtLeast(1))
        }
        val gridW = grid.preferredSize.width.coerceAtLeast(1)
        val resetRow = JPanel(FlowLayout(FlowLayout.CENTER, 0, 4)).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            add(resetBtn)
            val h = preferredSize.height.coerceAtLeast(1)
            preferredSize = Dimension(gridW, h)
            maximumSize = Dimension(gridW, h)
            minimumSize = Dimension(gridW, h)
        }
        parent.add(JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            add(grid)
            add(resetRow)
        })
    }

    private fun buildPreviewColumn(): JPanel {
        popupPreviewImage = PreviewImagePanel()
        widgetPreviewImage = PreviewImagePanel()
        popupPreviewContainer = PreviewFramePanel().apply {
            alignmentX = Component.LEFT_ALIGNMENT
        }
        popupPreviewScaleCombo = JComboBox(arrayOf(100, 150, 200)).apply {
            selectedItem = DEFAULT_PREVIEW_SCALE_PERCENT
            renderer = object : DefaultListCellRenderer() {
                override fun getListCellRendererComponent(
                    list: JList<*>?, value: Any?, index: Int, isSelected: Boolean, cellHasFocus: Boolean,
                ): java.awt.Component {
                    val c = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus) as JLabel
                    c.text = "$value%"
                    return c
                }
            }
            addActionListener { refreshAllPreviews() }
        }

        previewPanel = WidgetPreviewPanel().apply {
            alignmentX = Component.LEFT_ALIGNMENT
        }
        widgetPreviewContainer = PreviewFramePanel().apply {
            alignmentX = Component.LEFT_ALIGNMENT
        }

        previewThemeToggle = ToggleSwitch(PreviewDisplayTheme.lightPreview).apply {
            addChangeListener {
                PreviewDisplayTheme.lightPreview = isSelected
                refreshAllPreviews()
            }
        }
        previewDataToggle = ToggleSwitch(PreviewSampleData.previewUseExampleData).apply {
            addChangeListener { onPreviewDataToggleChanged() }
        }
        val exampleLabel = JLabel(S.previewDataExample).apply {
            cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    activateRandomExamplePreview()
                }
            })
        }
        val previewRow1 = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4)).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            add(JLabel(S.previewDataLive))
            add(previewDataToggle!!)
            add(exampleLabel)
            add(Box.createHorizontalStrut(12))
            add(JLabel(S.previewThemeDark))
            add(previewThemeToggle!!)
            add(JLabel(S.previewThemeLight))
        }
        val previewRow2 = JPanel(FlowLayout(FlowLayout.LEFT, 8, 4)).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            add(JLabel(S.popupPreviewScaleLabel))
            add(popupPreviewScaleCombo!!)
            add(JButton(S.previewRandomExampleBtn).apply {
                addActionListener { activateRandomExamplePreview() }
            })
        }
        val previewControls = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            add(previewRow1)
            add(previewRow2)
        }

        val column = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            border = JBUI.Borders.empty(0, 10, 0, 0)
            maximumSize = Dimension(Short.MAX_VALUE.toInt(), Int.MAX_VALUE)

            add(JPanel(FlowLayout(FlowLayout.LEFT, 8, 0)).apply {
                isOpaque = false
                alignmentX = Component.LEFT_ALIGNMENT
                border = JBUI.Borders.empty(0, 0, 4, 0)
                add(JLabel(S.popupPreviewLabel).apply {
                    font = font.deriveFont(Font.BOLD, 11f)
                })
                previewExampleChip = PreviewDataChipLabel(S.previewDataLive)
                add(previewExampleChip!!)
            })
            add(previewControls)
            add(popupPreviewContainer!!)
            add(JLabel(S.widgetPreviewLabel).apply {
                font = font.deriveFont(Font.BOLD, 11f)
                alignmentX = Component.LEFT_ALIGNMENT
                border = JBUI.Borders.empty(8, 0, 4, 0)
            })
            add(widgetPreviewContainer!!)
            addHierarchyListener { e ->
                if (e.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L && isShowing) {
                    refreshAllPreviews()
                }
            }
        }
        return column
    }

    private fun previewScalePercent(): Int =
        popupPreviewScaleCombo?.selectedItem as? Int ?: DEFAULT_PREVIEW_SCALE_PERCENT

    /** Example mode ON: new random demo data immediately (toggle, label, or Random example button). */
    private fun activateRandomExamplePreview() {
        if (suppressPreviewUpdates) return
        PreviewSampleData.previewUseExampleData = true
        PreviewSampleData.randomizeExample()
        if (previewDataToggle?.isSelected != true) {
            suppressPreviewUpdates = true
            try {
                previewDataToggle?.isSelected = true
            } finally {
                suppressPreviewUpdates = false
            }
        }
        recreatePopupPreviewSurface()
        refreshAllPreviews()
    }

    private fun onPreviewDataToggleChanged() {
        if (suppressPreviewUpdates) return
        if (previewDataToggle?.isSelected == true) {
            activateRandomExamplePreview()
            return
        }
        PreviewSampleData.previewUseExampleData = false
        PreviewSampleData.clearForcedExample()
        recreatePopupPreviewSurface()
        refreshAllPreviews()
    }

    private fun recreatePopupPreviewSurface() {
        popupPreviewAnimTimer?.stop()
        settingsPopupSurface?.disposePreview()
        settingsPopupSurface = null
        previewSurfaceExampleMode = null
    }

    private fun updatePreviewDataChip() {
        val example = previewDataToggle?.isSelected == true
        previewExampleChip?.text = if (example) S.previewDataExample else S.previewDataLive
    }

    private fun syncShowPercentSignEnabled() {
        val showText = showStatusText
        val fmt = textFormatCombo?.selectedItem as? StatusTextFormat
        val percentNotApplicable = fmt == StatusTextFormat.RESET_TIME || fmt == StatusTextFormat.TOKENS
        showPercentSignCheck?.isEnabled = showText && !percentNotApplicable
    }

    private fun refreshAllPreviews() {
        updatePreviewDataChip()
        refreshPopupPreview()
        refreshWidgetPreview()
    }

    private fun refreshPopupPreview() {
        val data = PreviewSampleData.dataForSettingsPreview()
        val history = PreviewSampleData.historyOverrideForSettingsPreview()
        val light = PreviewDisplayTheme.lightPreview
        val exampleMode = PreviewSampleData.previewUseExampleData
        var surface = settingsPopupSurface
        if (surface == null || previewSurfaceExampleMode != exampleMode) {
            settingsPopupSurface?.disposePreview()
            surface = SettingsPopupPreviewSurface(data, history, light).also {
                settingsPopupSurface = it
            }
            previewSurfaceExampleMode = exampleMode
        }
        surface.setPreviewData(data, history)
        surface.setPreviewTheme(light)
        surface.prepareForAnimation()
        paintPopupPreview(surface)
        restartPopupPreviewAnimation()
    }

    private fun paintPopupPreview(surface: SettingsPopupPreviewSurface) {
        val frame = popupPreviewContainer ?: return
        val imagePanel = popupPreviewImage ?: return
        val data = PreviewSampleData.dataForSettingsPreview()
        val history = PreviewSampleData.historyOverrideForSettingsPreview()
        surface.setPreviewData(data, history)
        surface.setPreviewTheme(PreviewDisplayTheme.lightPreview)
        val scale = previewScalePercent()
        val ps = surface.preferredSize
        surface.setSize(ps.width.coerceAtLeast(1), ps.height.coerceAtLeast(1))
        imagePanel.setImage(renderPreviewBitmap(surface, scale, drawExampleBadge = false))
        frame.cornerScalePercent = scale
        frame.mountPreview(imagePanel)
        frame.revalidate()
        frame.repaint()
    }

    private fun restartPopupPreviewAnimation() {
        popupPreviewAnimTimer?.stop()
        popupPreviewAnimTimer = Timer(16) {
            val surface = settingsPopupSurface ?: return@Timer
            surface.advanceAnimation()
            paintPopupPreview(surface)
        }
        popupPreviewAnimTimer?.start()
    }

    /** Same logical width as the popup preview card (content area, without halo). */
    private fun popupPreviewLogicalWidth(): Int =
        settingsPopupSurface?.preferredSize?.width?.coerceAtLeast(1)
            ?: ClaudePopupContent.POPUP_NATURAL_W

    private fun refreshWidgetPreview() {
        val frame = widgetPreviewContainer ?: return
        val imagePanel = widgetPreviewImage ?: return
        val panel = previewPanel ?: return
        val scale = previewScalePercent()
        val s = ClaudeSettings.getInstance()
        val slotW = popupPreviewLogicalWidth()
        val logicalH = WidgetPreviewPanel.previewHeight(s)
        panel.preferredSize = Dimension(slotW, logicalH)
        panel.minimumSize = Dimension(slotW, logicalH)
        panel.maximumSize = Dimension(slotW, logicalH)
        imagePanel.setImage(renderWidgetPreviewBitmap(panel, scale))
        frame.cornerScalePercent = scale
        frame.mountPreview(imagePanel)
        frame.revalidate()
        frame.repaint()
    }

    private fun syncLogoSettingsFromCombos() {
        val s = ClaudeSettings.getInstance()
        (logoRotSpeedCombo?.selectedItem      as? Float)?.let { s.logoRotSpeed      = it }
        (logoBreatheAmpCombo?.selectedItem    as? Float)?.let { s.logoBreatheAmp    = it }
        (logoBreatheSpeedCombo?.selectedItem  as? Float)?.let { s.logoBreatheSpeed  = it }
        (logoGlitchFreqCombo?.selectedItem    as? Float)?.let { s.logoGlitchFreq    = it }
        (logoNoiseCountCombo?.selectedItem    as? Int)?.let   { s.logoNoiseCount     = it }
        (logoParticleCountCombo?.selectedItem as? Int)?.let   { s.logoParticleCount  = it }
        (logoTrailLenCombo?.selectedItem      as? Int)?.let   { s.logoTrailLen       = it }
        (logoOrbitSpeedCombo?.selectedItem    as? Float)?.let { s.logoOrbitSpeed     = it }
        (logoMarbleCountCombo?.selectedItem   as? Int)?.let   { s.logoMarbleCount    = it }
    }

    private fun selectLogoComboValues(state: ClaudeSettings.State) {
        logoRotSpeedCombo?.selectedItem      = LogoAnimPresets.nearest(LogoAnimPresets.ROT_SPEED, state.logoRotSpeed)
        logoBreatheAmpCombo?.selectedItem    = LogoAnimPresets.nearest(LogoAnimPresets.BREATHE_AMP, state.logoBreatheAmp)
        logoBreatheSpeedCombo?.selectedItem  = LogoAnimPresets.nearest(LogoAnimPresets.BREATHE_SPEED, state.logoBreatheSpeed)
        logoGlitchFreqCombo?.selectedItem    = LogoAnimPresets.nearest(LogoAnimPresets.GLITCH_FREQ, state.logoGlitchFreq)
        logoNoiseCountCombo?.selectedItem    = LogoAnimPresets.nearest(LogoAnimPresets.NOISE_COUNT, state.logoNoiseCount)
        logoParticleCountCombo?.selectedItem = LogoAnimPresets.nearest(LogoAnimPresets.PARTICLE_COUNT, state.logoParticleCount)
        logoTrailLenCombo?.selectedItem      = LogoAnimPresets.nearest(LogoAnimPresets.TRAIL_LEN, state.logoTrailLen)
        logoOrbitSpeedCombo?.selectedItem    = LogoAnimPresets.nearest(LogoAnimPresets.ORBIT_SPEED, state.logoOrbitSpeed)
        logoMarbleCountCombo?.selectedItem   = LogoAnimPresets.nearest(LogoAnimPresets.MARBLE_COUNT, state.logoMarbleCount)
    }

    private fun enforceThrOrder() {
        val low  = (thresholdLowMidSpinner?.value  as? Int) ?: return
        val high = (thresholdMidHighSpinner?.value as? Int) ?: return
        if (low >= high) thresholdMidHighSpinner?.value = low + 1
    }

    private fun rebuildElementList(refreshPreviewAfter: Boolean = true) {
        val c  = elementListContainer ?: return
        val oc = overlayListContainer ?: return
        c.removeAll()
        oc.removeAll()
        var row  = 0
        var orow = 0

        fun reorderBtns(i: Int): JPanel {
            val up = JButton("↑").apply {
                isEnabled = i > 0; preferredSize = Dimension(32, 20)
                addActionListener {
                    val tmp = elementRows[i - 1]; elementRows[i - 1] = elementRows[i]; elementRows[i] = tmp
                    rebuildElementList()
                }
            }
            val dn = JButton("↓").apply {
                isEnabled = i < elementRows.lastIndex; preferredSize = Dimension(32, 20)
                addActionListener {
                    val tmp = elementRows[i + 1]; elementRows[i + 1] = elementRows[i]; elementRows[i] = tmp
                    rebuildElementList()
                }
            }
            return JPanel(FlowLayout(FlowLayout.LEFT, 2, 0)).apply { isOpaque = false; add(up); add(dn) }
        }

        elementRows.forEachIndexed { i, id ->
            when (id) {
                "ring5h" -> {
                    val t = ToggleSwitch(showRing5h)
                    t.addChangeListener { showRing5h = t.isSelected; updatePreview() }
                    addGridRow(c, row++, t, JLabel(S.ring5hLabel), reorderBtns(i))
                }
                "ring7d" -> {
                    val t = ToggleSwitch(showRing7d)
                    t.addChangeListener { showRing7d = t.isSelected; updatePreview() }
                    addGridRow(c, row++, t, JLabel(S.ring7dLabel), reorderBtns(i))
                }
                "bars" -> {
                    val spacer = JPanel().apply { isOpaque = false; preferredSize = Dimension(36, 20) }
                    addGridRow(c, row++, spacer, JLabel(S.barsLabel).apply { font = font.deriveFont(Font.BOLD) }, reorderBtns(i))
                    val t5h = ToggleSwitch(showBar5h); t5h.addChangeListener { showBar5h = t5h.isSelected; updatePreview() }
                    val t7d = ToggleSwitch(showBar7d); t7d.addChangeListener { showBar7d = t7d.isSelected; updatePreview() }
                    addGridRow(c, row++, t5h, JLabel(S.bar5hLabel), null, leftInset = 24)
                    addGridRow(c, row++, t7d, JLabel(S.bar7dLabel), null, leftInset = 24)
                    barsAsRingsToggle?.let { addGridRow(c, row++, it, JLabel(S.barsAsRingsLabel), null, leftInset = 24) }
                }
            }
        }

        // Overlays → overlayListContainer
        showDotToggle?.let      { addGridRow(oc, orow++, it, JLabel(S.showDotLabel),      null) }
        showPopupDotToggle?.let { addGridRow(oc, orow++, it, JLabel(S.showPopupDotLabel), null) }
        showTextToggle?.let { textT ->
            val textContent = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
                isOpaque = false
                add(JLabel(S.showTextLabel))
                textFormatCombo?.let { add(it) }
            }
            addGridRow(oc, orow++, textT, textContent, null)
            val fontRow = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
                isOpaque = false
                add(JLabel(S.statusTextFontSizeLabel))
                statusTextFontSizeSpinner?.also { it.isEnabled = showStatusText; add(it) }
                add(JLabel(S.pixelsUnit))
            }
            val spacer1 = JPanel().apply { isOpaque = false; preferredSize = Dimension(36, 20) }
            addGridRow(oc, orow++, spacer1, fontRow, null, leftInset = 24)
            val badgeRow = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
                isOpaque = false
                showPercentSignCheck?.let { add(it) }
                add(Box.createHorizontalStrut(8))
                badgeTransparentCheck?.let { add(it) }
            }
            val spacer2 = JPanel().apply { isOpaque = false; preferredSize = Dimension(36, 20) }
            addGridRow(oc, orow, spacer2, badgeRow, null, leftInset = 24)
        }

        shrinkGridWidth(c)
        shrinkGridWidth(oc)
        c.revalidate();  c.repaint()
        oc.revalidate(); oc.repaint()
        if (refreshPreviewAfter) updatePreview()
    }

    private fun shrinkGridWidth(grid: JPanel) {
        val ps = grid.preferredSize
        grid.maximumSize = Dimension(ps.width.coerceAtLeast(1), Int.MAX_VALUE)
    }

    private fun addGridRow(c: JPanel, row: Int, col0: JComponent, content: JComponent, buttons: JPanel?, leftInset: Int = 6) {
        c.add(col0, GridBagConstraints().apply {
            gridx = 0; gridy = row; weightx = 0.0; fill = GridBagConstraints.NONE
            anchor = GridBagConstraints.WEST; insets = Insets(2, leftInset, 2, 4)
        })
        c.add(content, GridBagConstraints().apply {
            gridx = 1; gridy = row; weightx = 0.0; fill = GridBagConstraints.NONE
            anchor = GridBagConstraints.WEST; insets = Insets(2, 0, 2, 4)
        })
        val btn: JComponent = buttons ?: JPanel().apply { isOpaque = false; preferredSize = Dimension(68, 20) }
        c.add(btn, GridBagConstraints().apply {
            gridx = 2; gridy = row; weightx = 0.0; fill = GridBagConstraints.NONE
            anchor = GridBagConstraints.WEST; insets = Insets(2, 0, 2, 0)
        })
    }

    private fun subSectionSep(title: String): JComponent {
        val label = JLabel(title)
        label.font = label.font.deriveFont(Font.BOLD, 11f)
        return JPanel(GridBagLayout()).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, 26)
            border = JBUI.Borders.empty(6, 0, 2, 0)
            add(label, GridBagConstraints().apply {
                gridx = 0; gridy = 0; weightx = 0.0
                anchor = GridBagConstraints.WEST; insets = Insets(0, 0, 0, 6)
            })
            add(JSeparator(), GridBagConstraints().apply {
                gridx = 1; gridy = 0; weightx = 1.0; fill = GridBagConstraints.HORIZONTAL
            })
        }
    }

    private fun updatePreview() {
        if (suppressPreviewUpdates) return
        val s = ClaudeSettings.getInstance()
        colorLowPanel?.selectedColor?.let   { s.colorLow   = it }
        colorMidPanel?.selectedColor?.let   { s.colorMid   = it }
        colorHighPanel?.selectedColor?.let  { s.colorHigh  = it }
        colorErrorPanel?.selectedColor?.let { s.colorError = it }
        colorIdlePanel?.selectedColor?.let  { s.colorIdle  = it }
        (thresholdLowMidSpinner?.value  as? Int)?.let { s.thresholdLowMid  = it }
        (thresholdMidHighSpinner?.value as? Int)?.let { s.thresholdMidHigh = it }
        s.barsAsRings    = barsAsRings
        s.showRing5h     = showRing5h
        s.showRing7d     = showRing7d
        s.showBar5h      = showBar5h
        s.showBar7d      = showBar7d
        s.showStatusText = showStatusText
        s.showDot        = showDot
        s.showPopupDot   = showPopupDot
        textFormatCombo?.selectedItem?.let { s.textFormat = it as StatusTextFormat }
        (ringStrokeSpinner?.value      as? Int)?.let { s.ringStroke      = it }
        (indicatorStrokeSpinner?.value as? Int)?.let { s.indicatorStroke = it }
        (barLengthSpinner?.value       as? Int)?.let { s.barLength       = it }
        (barThicknessSpinner?.value    as? Int)?.let { s.barThickness    = it }
        (statusTextFontSizeSpinner?.value as? Int)?.let { s.statusTextFontSize = it }
        (elementSpacingSpinner?.value  as? Int)?.let { s.elementSpacing  = it }
        (chartHeightSpinner?.value     as? Int)?.let { s.chartHeight     = it }
        showPercentSignCheck?.let  { s.showPercentSign  = it.isSelected }
        badgeTransparentCheck?.let { s.badgeTransparent = it.isSelected }
        showChartToggle?.let        { s.showChart        = it.isSelected }
        chartShow5hUsageToggle?.let { s.chartShow5hUsage = it.isSelected }
        chartShow5hLeftToggle?.let  { s.chartShow5hLeft  = it.isSelected }
        chartShow7dUsageToggle?.let { s.chartShow7dUsage = it.isSelected }
        chartShow7dLeftToggle?.let  { s.chartShow7dLeft  = it.isSelected }
        chartColor5hUsagePanel?.selectedColor?.let { s.chartColor5hUsage = it }
        chartColor5hLeftPanel?.selectedColor?.let  { s.chartColor5hLeft  = it }
        chartColor7dUsagePanel?.selectedColor?.let { s.chartColor7dUsage = it }
        chartColor7dLeftPanel?.selectedColor?.let  { s.chartColor7dLeft  = it }
        (chartTimeIntervalCombo?.selectedItem as? ChartTimeInterval)?.let { s.chartTimeInterval = it }

        refreshAllPreviews()
        ClaudeApiService.getInstance().notifyListeners()
    }

    // ─────────────── Logo Animation helpers ───────────────

    private fun resetAllSettingsToDefaults() {
        val preservedKey = String(apiKeyField?.password ?: CharArray(0))
        suppressPreviewUpdates = true
        recreatePopupPreviewSurface()
        try {
            ClaudeSettings.getInstance().loadState(
                ClaudeSettings.defaultState().copy(apiKey = preservedKey),
            )
            PreviewSampleData.clearForcedExample()
            PreviewSampleData.previewUseExampleData = false
            previewDataToggle?.isSelected = false
            resetUiFromSettings()
        } finally {
            suppressPreviewUpdates = false
            refreshAllPreviews()
            ClaudeApiService.getInstance().notifyListeners()
        }
    }

    private fun resetLogoAnimToDefaults() {
        selectLogoComboValues(ClaudeSettings.defaultState())
        syncLogoSettingsFromCombos()
        refreshAllPreviews()
    }

    // ─────────────── Status section ───────────────

    private fun buildStatusSection(): JPanel {
        val p = sectionPanel(S.statusSection)
        statusLabel = JLabel("<html>${S.currentStatus(ClaudeApiService.getInstance().lastData)}</html>")
        statusUpdateListener = {
            SwingUtilities.invokeLater {
                statusLabel?.text = "<html>${S.currentStatus(ClaudeApiService.getInstance().lastData)}</html>"
            }
        }
        ClaudeApiService.getInstance().addListener(statusUpdateListener!!)
        p.add(statusLabel!!, gbc(0, 0, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 6))

        val btnRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0)).apply { isOpaque = false }
        btnRow.add(JButton(S.copyDebug).apply { addActionListener { copyDebugInfo() } })
        btnRow.add(JButton(S.clearKey).apply  { addActionListener { clearAllData()  } })
        p.add(btnRow, gbc(0, 1, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 6))
        return p
    }

    // ─────────────── Helpers ───────────────

    private fun sectionPanel(title: String): JPanel {
        val p = JPanel(GridBagLayout())
        p.border = BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), title)
        p.alignmentX = Component.LEFT_ALIGNMENT
        return p
    }

    private fun gbc(
        x: Int, y: Int, fill: Int = GridBagConstraints.NONE, weightX: Double = 0.0, width: Int = 1, top: Int = 4
    ) = GridBagConstraints().apply {
        gridx = x; gridy = y; gridwidth = width
        this.fill = fill; this.weightx = weightX
        insets = Insets(top, 6, 4, 6)
        anchor = GridBagConstraints.WEST
    }

    // ─────────────── Configurable lifecycle ───────────────

    override fun isModified(): Boolean {
        // Compare UI to the snapshot from when the dialog opened — not to live settings,
        // because updatePreview() writes into settings while the panel is open.
        val base = originalState ?: return false
        return String(apiKeyField!!.password) != base.apiKey
            || accountLabelField!!.text.trim() != base.accountLabel
            || refreshSpinner!!.value != base.refreshIntervalSeconds
            || langCombo!!.selectedItem as Language != Language.entries.find { it.name == base.language }
            || notify5hSpinner!!.value as Int != base.notifyThreshold5h
            || notify7dSpinner!!.value as Int != base.notifyThreshold7d
            || textFormatCombo!!.selectedItem as StatusTextFormat != StatusTextFormat.entries.find { it.name == base.textFormat }
            || (thresholdLowMidSpinner?.value  as? Int) != base.thresholdLowMid
            || (thresholdMidHighSpinner?.value as? Int) != base.thresholdMidHigh
            || showRing5h    != base.showRing5h
            || showRing7d    != base.showRing7d
            || showBar5h     != base.showBar5h
            || showBar7d     != base.showBar7d
            || showStatusText != base.showStatusText
            || showDot       != base.showDot
            || showPopupDot  != base.showPopupDot
            || barsAsRings   != base.barsAsRings
            || elementRows.joinToString(",") != base.elementOrder
            || colorRgb(colorLowPanel)   != base.colorLow
            || colorRgb(colorMidPanel)   != base.colorMid
            || colorRgb(colorHighPanel)  != base.colorHigh
            || (chartHeightSpinner?.value as? Int) != base.chartHeight
            || (ringStrokeSpinner?.value as? Int) != base.ringStroke
            || (indicatorStrokeSpinner?.value as? Int) != base.indicatorStroke
            || colorRgb(colorErrorPanel) != base.colorError
            || colorRgb(colorIdlePanel)  != base.colorIdle
            || (barLengthSpinner?.value as? Int) != base.barLength
            || (barThicknessSpinner?.value as? Int) != base.barThickness
            || (statusTextFontSizeSpinner?.value as? Int) != base.statusTextFontSize
            || showPercentSignCheck?.isSelected != base.showPercentSign
            || badgeTransparentCheck?.isSelected != base.badgeTransparent
            || (elementSpacingSpinner?.value as? Int) != base.elementSpacing
            || (logoRotSpeedCombo?.selectedItem      as? Float) != base.logoRotSpeed
            || (logoBreatheAmpCombo?.selectedItem    as? Float) != base.logoBreatheAmp
            || (logoBreatheSpeedCombo?.selectedItem  as? Float) != base.logoBreatheSpeed
            || (logoGlitchFreqCombo?.selectedItem    as? Float) != base.logoGlitchFreq
            || (logoNoiseCountCombo?.selectedItem    as? Int)   != base.logoNoiseCount
            || (logoParticleCountCombo?.selectedItem as? Int)   != base.logoParticleCount
            || (logoTrailLenCombo?.selectedItem      as? Int)   != base.logoTrailLen
            || (logoOrbitSpeedCombo?.selectedItem    as? Float) != base.logoOrbitSpeed
            || (logoMarbleCountCombo?.selectedItem   as? Int)   != base.logoMarbleCount
            || (popupHideDelaySpinner?.value    as? Int)               != base.popupHideDelayMs
            || chartTimeIntervalCombo?.selectedItem as? ChartTimeInterval != ChartTimeInterval.entries.find { it.name == base.chartTimeInterval }
            || showChartToggle?.isSelected        != base.showChart
            || chartShow5hUsageToggle?.isSelected != base.chartShow5hUsage
            || chartShow5hLeftToggle?.isSelected  != base.chartShow5hLeft
            || chartShow7dUsageToggle?.isSelected != base.chartShow7dUsage
            || chartShow7dLeftToggle?.isSelected  != base.chartShow7dLeft
            || colorRgb(chartColor5hUsagePanel) != base.chartColor5hUsage
            || colorRgb(chartColor5hLeftPanel)  != base.chartColor5hLeft
            || colorRgb(chartColor7dUsagePanel) != base.chartColor7dUsage
            || colorRgb(chartColor7dLeftPanel)  != base.chartColor7dLeft
    }

    private fun colorRgb(panel: ColorPanel?): Int? =
        panel?.selectedColor?.rgb?.and(0xFFFFFF)

    override fun apply() {
        wasApplied = true
        updatePreview()
        val s = ClaudeSettings.getInstance()
        s.apiKey                 = String(apiKeyField!!.password)
        s.accountLabel           = accountLabelField!!.text.trim().take(ACCOUNT_LABEL_MAX_LENGTH)
        s.refreshIntervalSeconds = refreshSpinner!!.value as Int
        s.language               = langCombo!!.selectedItem as Language
        s.notifyThreshold5h      = notify5hSpinner!!.value as Int
        s.notifyThreshold7d      = notify7dSpinner!!.value as Int
        s.textFormat             = textFormatCombo!!.selectedItem as StatusTextFormat
        (thresholdLowMidSpinner?.value  as? Int)?.let { s.thresholdLowMid  = it }
        (thresholdMidHighSpinner?.value as? Int)?.let { s.thresholdMidHigh = it }
        s.showRing5h             = showRing5h
        s.showRing7d             = showRing7d
        s.showBar5h              = showBar5h
        s.showBar7d              = showBar7d
        s.showStatusText         = showStatusText
        s.showDot                = showDot
        s.showPopupDot           = showPopupDot
        s.barsAsRings            = barsAsRings
        s.elementOrder           = elementRows.toList()
        colorLowPanel?.selectedColor?.let  { s.colorLow  = it }
        colorMidPanel?.selectedColor?.let  { s.colorMid  = it }
        colorHighPanel?.selectedColor?.let { s.colorHigh = it }
        (chartHeightSpinner?.value as? Int)?.let { s.chartHeight = it }
        (ringStrokeSpinner?.value as? Int)?.let { s.ringStroke = it }
        (indicatorStrokeSpinner?.value as? Int)?.let { s.indicatorStroke = it }
        colorErrorPanel?.selectedColor?.let { s.colorError = it }
        colorIdlePanel?.selectedColor?.let  { s.colorIdle  = it }
        (barLengthSpinner?.value as? Int)?.let { s.barLength = it }
        (barThicknessSpinner?.value as? Int)?.let { s.barThickness = it }
        (statusTextFontSizeSpinner?.value as? Int)?.let { s.statusTextFontSize = it }
        showPercentSignCheck?.let { s.showPercentSign = it.isSelected }
        badgeTransparentCheck?.let { s.badgeTransparent = it.isSelected }
        (elementSpacingSpinner?.value as? Int)?.let { s.elementSpacing = it }
        syncLogoSettingsFromCombos()
        (popupHideDelaySpinner?.value    as? Int)              ?.let { s.popupHideDelayMs   = it }
        (chartTimeIntervalCombo?.selectedItem as? ChartTimeInterval)?.let { s.chartTimeInterval = it }
        showChartToggle?.let        { s.showChart        = it.isSelected }
        chartShow5hUsageToggle?.let { s.chartShow5hUsage = it.isSelected }
        chartShow5hLeftToggle?.let  { s.chartShow5hLeft  = it.isSelected }
        chartShow7dUsageToggle?.let { s.chartShow7dUsage = it.isSelected }
        chartShow7dLeftToggle?.let  { s.chartShow7dLeft  = it.isSelected }
        chartColor5hUsagePanel?.selectedColor?.let { s.chartColor5hUsage = it }
        chartColor5hLeftPanel?.selectedColor?.let  { s.chartColor5hLeft  = it }
        chartColor7dUsagePanel?.selectedColor?.let { s.chartColor7dUsage = it }
        chartColor7dLeftPanel?.selectedColor?.let  { s.chartColor7dLeft  = it }
        ClaudeApiService.getInstance().startPolling()
        ClaudeStatusBarWidget.dismissHoverPopups()
        ClaudeApiService.getInstance().notifyListeners()
    }

    override fun reset() {
        suppressPreviewUpdates = true
        popupPreviewAnimTimer?.stop()
        try {
            resetUiFromSettings()
        } finally {
            suppressPreviewUpdates = false
            refreshAllPreviews()
        }
    }

    private fun resetUiFromSettings() {
        val s = ClaudeSettings.getInstance()
        apiKeyField?.text             = s.apiKey
        accountLabelField?.text       = s.accountLabel
        refreshSpinner?.value         = s.refreshIntervalSeconds
        langCombo?.selectedItem       = s.language
        notify5hSpinner?.value        = s.notifyThreshold5h
        notify7dSpinner?.value        = s.notifyThreshold7d
        textFormatCombo?.selectedItem = s.textFormat
        thresholdLowMidSpinner?.value  = s.thresholdLowMid
        thresholdMidHighSpinner?.value = s.thresholdMidHigh
        showRing5h                    = s.showRing5h
        showRing7d                    = s.showRing7d
        showBar5h                     = s.showBar5h
        showBar7d                     = s.showBar7d
        showStatusText                = s.showStatusText
        showDot                       = s.showDot
        showPopupDot                  = s.showPopupDot
        barsAsRings                   = s.barsAsRings
        elementRows                   = s.elementOrder.toMutableList()
        colorLowPanel?.selectedColor  = s.colorLow
        colorMidPanel?.selectedColor  = s.colorMid
        colorHighPanel?.selectedColor = s.colorHigh
        chartHeightSpinner?.value      = s.chartHeight
        ringStrokeSpinner?.value       = s.ringStroke
        indicatorStrokeSpinner?.value  = s.indicatorStroke
        colorErrorPanel?.selectedColor = s.colorError
        colorIdlePanel?.selectedColor  = s.colorIdle
        barLengthSpinner?.value            = s.barLength
        barThicknessSpinner?.value         = s.barThickness
        statusTextFontSizeSpinner?.value   = s.statusTextFontSize
        showPercentSignCheck?.isSelected   = s.showPercentSign
        badgeTransparent                   = s.badgeTransparent
        badgeTransparentCheck?.isSelected  = badgeTransparent
        elementSpacingSpinner?.value       = s.elementSpacing
        badgeTransparentCheck?.isEnabled      = showStatusText
        showTextToggle?.isSelected            = showStatusText
        showDotToggle?.isSelected             = showDot
        showPopupDotToggle?.isSelected        = showPopupDot
        barsAsRingsToggle?.isSelected         = barsAsRings
        selectLogoComboValues(s.getState())
        popupHideDelaySpinner?.value          = s.popupHideDelayMs
        chartTimeIntervalCombo?.selectedItem  = s.chartTimeInterval
        showChartToggle?.isSelected        = s.showChart
        chartShow5hUsageToggle?.isSelected = s.chartShow5hUsage
        chartShow5hLeftToggle?.isSelected  = s.chartShow5hLeft
        chartShow7dUsageToggle?.isSelected = s.chartShow7dUsage
        chartShow7dLeftToggle?.isSelected  = s.chartShow7dLeft
        chartColor5hUsagePanel?.selectedColor = s.chartColor5hUsage
        chartColor5hLeftPanel?.selectedColor  = s.chartColor5hLeft
        chartColor7dUsagePanel?.selectedColor = s.chartColor7dUsage
        chartColor7dLeftPanel?.selectedColor  = s.chartColor7dLeft
        rebuildElementList(refreshPreviewAfter = false)
        textFormatCombo?.isEnabled          = showStatusText
        statusTextFontSizeSpinner?.isEnabled = showStatusText
        syncShowPercentSignEnabled()
    }

    override fun disposeUIResources() {
        if (!wasApplied) {
            originalState?.let { ClaudeSettings.getInstance().loadState(it) }
        }
        originalState = null
        statusUpdateListener?.let { ClaudeApiService.getInstance().removeListener(it) }
        statusUpdateListener = null
        popupPreviewAnimTimer?.stop()
        popupPreviewAnimTimer = null
        settingsPopupSurface?.disposePreview()
        settingsPopupSurface = null
        previewSurfaceExampleMode = null
        popupPreviewImage = null
        widgetPreviewImage = null
        popupPreviewContainer = null
        widgetPreviewContainer = null
        popupPreviewScaleCombo = null
        previewThemeToggle = null
        previewDataToggle = null
        previewExampleChip = null
        donorUsernameField = null; donorStatusLabel = null; donorVerifyBtn = null
        panel = null; apiKeyField = null; accountLabelField = null; refreshSpinner = null
        langCombo = null; notify5hSpinner = null; notify7dSpinner = null; statusLabel = null
        previewPanel = null; colorLowPanel = null; colorMidPanel = null; colorHighPanel = null
        thresholdLowMidSpinner = null; thresholdMidHighSpinner = null; textFormatCombo = null
        chartHeightSpinner = null; ringStrokeSpinner = null; indicatorStrokeSpinner = null
        colorErrorPanel = null; colorIdlePanel = null
        elementListContainer = null; overlayListContainer = null
        showTextToggle = null; showDotToggle = null; showPopupDotToggle = null; barsAsRingsToggle = null
        barLengthSpinner = null; barThicknessSpinner = null; statusTextFontSizeSpinner = null
        showPercentSignCheck = null; badgeTransparentCheck = null; elementSpacingSpinner = null
        logoRotSpeedCombo = null; logoBreatheAmpCombo = null; logoBreatheSpeedCombo = null
        logoGlitchFreqCombo = null; logoNoiseCountCombo = null; logoParticleCountCombo = null
        logoTrailLenCombo = null; logoOrbitSpeedCombo = null; logoMarbleCountCombo = null
        previewSurfaceExampleMode = null
        popupHideDelaySpinner = null; chartTimeIntervalCombo = null
        showChartToggle = null; chartShow5hUsageToggle = null; chartShow5hLeftToggle = null
        chartShow7dUsageToggle = null; chartShow7dLeftToggle = null
        chartColor5hUsagePanel = null; chartColor5hLeftPanel = null
        chartColor7dUsagePanel = null; chartColor7dLeftPanel = null
    }

    // ─────────────── Actions ───────────────

    private fun pasteOAuthToken() {
        val json = com.claudemonitor.services.ClaudeCliCredentials.read()
        if (json == null) {
            JOptionPane.showMessageDialog(
                panel, S.credNotFoundMsg(com.claudemonitor.services.ClaudeCliCredentials.locationDescription),
                S.credNotFoundTitle, JOptionPane.WARNING_MESSAGE
            )
            return
        }
        val token = Regex(""""accessToken"\s*:\s*"([^"]+)"""").find(json)?.groupValues?.get(1)
        if (token.isNullOrBlank()) {
            JOptionPane.showMessageDialog(panel, S.tokenNotFound, S.errorTitle, JOptionPane.ERROR_MESSAGE)
            return
        }
        apiKeyField?.text = token
        notify(S.tokenPasted)
    }

    private fun clearAllData() {
        ClaudeSettings.getInstance().apply { apiKey = ""; refreshIntervalSeconds = 30 }
        apiKeyField?.text    = ""
        refreshSpinner?.value = 30
        runCatching { File(PathManager.getOptionsPath(), "claude-token-monitor.xml").delete() }
        notify(S.settingsCleared)
    }

    private fun copyDebugInfo() {
        val d = ClaudeApiService.getInstance().lastData
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        val text = buildString {
            appendLine("=== Claude Token Monitor Debug ===")
            appendLine("Time: ${LocalDateTime.now().format(fmt)}")
            appendLine()
            when {
                d.error != null -> appendLine("Error: ${d.error}")
                d.isUnified -> {
                    appendLine("Mode: OAuth (Claude.ai Pro)")
                    appendLine("Status: ${d.unifiedStatus}")
                    appendLine("5h utilization: ${d.unified5hUtilization}")
                    appendLine("7d utilization: ${d.unified7dUtilization}")
                    appendLine("5h reset epoch: ${d.unified5hReset}")
                    appendLine("7d reset epoch: ${d.unified7dReset}")
                }
                else -> {
                    appendLine("Mode: API Key")
                    appendLine("Tokens remaining: ${d.tokensRemaining}")
                    appendLine("Tokens limit: ${d.tokensLimit}")
                    appendLine("Requests remaining: ${d.requestsRemaining}")
                    appendLine("Requests limit: ${d.requestsLimit}")
                    appendLine("Tokens reset: ${d.tokensReset}")
                }
            }
            if (d.debugInfo.isNotBlank()) { appendLine(); append("Internal: ${d.debugInfo}") }
        }
        val sel = StringSelection(text)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(sel, sel)
        notify(S.debugCopied)
    }

    private fun notify(msg: String) {
        NotificationGroupManager.getInstance()
            .getNotificationGroup("Claude Token Monitor")
            ?.createNotification(msg, NotificationType.INFORMATION)
            ?.notify(null)
    }
}
