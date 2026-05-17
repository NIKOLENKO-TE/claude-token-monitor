package com.claudemonitor.settings

import com.claudemonitor.services.ClaudeApiService
import com.claudemonitor.statusbar.LogoAnimPreviewPanel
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
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.swing.*

private class ToggleSwitch(initial: Boolean = false) : JComponent() {

    var isSelected: Boolean = initial
        set(value) {
            if (field != value) {
                field = value
                repaint()
            }
        }

    private val changeListeners = mutableListOf<() -> Unit>()

    init {
        preferredSize = Dimension(36, 18)
        maximumSize   = Dimension(36, 18)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                isSelected = !isSelected
                changeListeners.forEach { it() }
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
    private var showTextToggle: ToggleSwitch? = null
    private var showDotToggle: ToggleSwitch? = null
    private var showPopupDotToggle: ToggleSwitch? = null
    private var barsAsRingsToggle: ToggleSwitch? = null

    // Logo animation preview + spinners
    private var logoPreviewPanel: LogoAnimPreviewPanel? = null
    private var logoRotSpeedSpinner: JSpinner? = null
    private var logoBreatheAmpSpinner: JSpinner? = null
    private var logoBreatheSpeedSpinner: JSpinner? = null
    private var logoGlitchFreqSpinner: JSpinner? = null
    private var logoNoiseCountSpinner: JSpinner? = null
    private var logoParticleCountSpinner: JSpinner? = null
    private var logoTrailLenSpinner: JSpinner? = null
    private var logoOrbitSpeedSpinner: JSpinner? = null
    private var logoMarbleCountSpinner: JSpinner? = null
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
        private const val DONATE_URL  = "https://buymeacoffee.com/nikolenkote"
        private const val GITHUB_URL  = "https://github.com/NIKOLENKO-TE/claude-token-monitor"
    }

    override fun getDisplayName() = "Claude Token Monitor"

    override fun createComponent(): JComponent {
        val s = ClaudeSettings.getInstance()
        apiKeyField        = JPasswordField(40).apply { text = s.apiKey }
        accountLabelField  = JTextField(20).apply { text = s.accountLabel; toolTipText = S.accountLabelHint }
        refreshSpinner     = JSpinner(SpinnerNumberModel(s.refreshIntervalSeconds, 10, 3600, 10))
        langCombo          = JComboBox(Language.entries.toTypedArray()).apply { selectedItem = s.language }

        val content = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = JBUI.Borders.empty(4)
            add(buildLinksPanel())
            add(Box.createVerticalStrut(8))
            add(buildAuthSection())
            add(Box.createVerticalStrut(8))
            add(buildOptionsSection())
            add(Box.createVerticalStrut(8))
            add(buildAppearanceSection())
            add(Box.createVerticalStrut(8))
            add(buildLogoAnimSection())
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

    private fun buildOptionsSection(): JPanel {
        val s = ClaudeSettings.getInstance()
        val p = sectionPanel(S.optionsSection)

        p.add(JLabel(S.accountLabelField), gbc(0, 0, top = 6))
        p.add(accountLabelField!!, gbc(1, 0, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 6))

        p.add(JLabel(S.refreshLabel), gbc(0, 1, top = 6))
        val spinRow = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply { isOpaque = false }
        spinRow.add(refreshSpinner!!)
        spinRow.add(JLabel(S.refreshUnit))
        p.add(spinRow, gbc(1, 1, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 6))

        p.add(JLabel(S.languageLabel), gbc(0, 2, top = 6))
        p.add(langCombo!!, gbc(1, 2, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 6))

        p.add(JLabel(S.notifyThreshold5hLabel), gbc(0, 3, top = 6))
        notify5hSpinner = JSpinner(SpinnerNumberModel(s.notifyThreshold5h.coerceIn(0, 100), 0, 100, 5))
        val row5h = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply { isOpaque = false }
        row5h.add(notify5hSpinner!!)
        row5h.add(JLabel("%"))
        p.add(row5h, gbc(1, 3, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 6))

        p.add(JLabel(S.notifyThreshold7dLabel), gbc(0, 4, top = 6))
        notify7dSpinner = JSpinner(SpinnerNumberModel(s.notifyThreshold7d.coerceIn(0, 100), 0, 100, 5))
        val row7d = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply { isOpaque = false }
        row7d.add(notify7dSpinner!!)
        row7d.add(JLabel("%"))
        p.add(row7d, gbc(1, 4, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 6))

        p.add(JLabel(S.popupHideDelayLabel), gbc(0, 5, top = 6))
        popupHideDelaySpinner = JSpinner(SpinnerNumberModel(s.popupHideDelayMs.coerceIn(500, 30000), 500, 30000, 500))
        val rowDelay = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply { isOpaque = false }
        rowDelay.add(popupHideDelaySpinner!!)
        rowDelay.add(JLabel(S.popupHideDelayUnit))
        p.add(rowDelay, gbc(1, 5, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 6))

        return p
    }

    // ─────────────── Appearance section ───────────────

    private fun buildAppearanceSection(): JPanel {
        val s = ClaudeSettings.getInstance()
        showRing5h    = s.showRing5h
        showRing7d    = s.showRing7d
        showBar5h     = s.showBar5h
        showBar7d     = s.showBar7d
        showStatusText = s.showStatusText
        showDot       = s.showDot
        showPopupDot  = s.showPopupDot
        barsAsRings   = s.barsAsRings
        badgeTransparent = s.badgeTransparent
        elementRows   = s.elementOrder.toMutableList()

        val p = JPanel()
        p.layout = BoxLayout(p, BoxLayout.Y_AXIS)
        p.border = BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), S.appearanceSection)
        p.alignmentX = Component.LEFT_ALIGNMENT

        // ── Preview ──────────────────────────────────────────────────────────
        previewPanel = WidgetPreviewPanel().apply {
            this.showRing5h       = this@ClaudeSettingsConfigurable.showRing5h
            this.showRing7d       = this@ClaudeSettingsConfigurable.showRing7d
            this.showBar5h        = this@ClaudeSettingsConfigurable.showBar5h
            this.showBar7d        = this@ClaudeSettingsConfigurable.showBar7d
            this.showDot          = this@ClaudeSettingsConfigurable.showDot
            this.elementOrder     = this@ClaudeSettingsConfigurable.elementRows.toMutableList()
            this.colorLow         = s.colorLow
            this.colorMid         = s.colorMid
            this.colorHigh        = s.colorHigh
            this.thresholdLowMid  = s.thresholdLowMid
            this.thresholdMidHigh = s.thresholdMidHigh
            border = BorderFactory.createLineBorder(Color(128, 128, 128, 80), 1, true)
            alignmentX = Component.LEFT_ALIGNMENT
        }
        p.add(JPanel(BorderLayout()).apply {
            isOpaque = false
            border = JBUI.Borders.empty(6, 6, 4, 6)
            add(previewPanel!!, BorderLayout.CENTER)
            alignmentX = Component.LEFT_ALIGNMENT
            maximumSize = Dimension(Int.MAX_VALUE, 50)
        })

        // ── Toggles created once, reused across list rebuilds ────────────────
        val dotToggle = ToggleSwitch(showDot).also { showDotToggle = it }
        dotToggle.addChangeListener { showDot = dotToggle.isSelected; updatePreview() }

        val popupDotToggle = ToggleSwitch(showPopupDot).also { showPopupDotToggle = it }
        popupDotToggle.addChangeListener { showPopupDot = popupDotToggle.isSelected }

        val barsAsRingsT = ToggleSwitch(barsAsRings).also { barsAsRingsToggle = it }
        barsAsRingsT.addChangeListener { barsAsRings = barsAsRingsT.isSelected; updatePreview() }

        val textToggle = ToggleSwitch(showStatusText).also { showTextToggle = it }
        textFormatCombo = JComboBox(StatusTextFormat.entries.toTypedArray()).apply {
            selectedItem = s.textFormat
            isEnabled    = showStatusText
        }
        statusTextFontSizeSpinner = JSpinner(SpinnerNumberModel(s.statusTextFontSize.coerceIn(7, 20), 7, 20, 1)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { updatePreview() }
        }
        showPercentSignCheck = JCheckBox(S.showPercentSignLabel, s.showPercentSign).apply {
            isOpaque = false
            isEnabled = showStatusText
            addActionListener { updatePreview() }
        }
        badgeTransparentCheck = JCheckBox(S.badgeTransparentLabel, s.badgeTransparent).apply {
            isOpaque = false
            isEnabled = showStatusText
            addActionListener { badgeTransparent = isSelected; updatePreview() }
        }
        textToggle.addChangeListener {
            showStatusText = textToggle.isSelected
            textFormatCombo?.isEnabled = showStatusText
            statusTextFontSizeSpinner?.isEnabled = showStatusText
            showPercentSignCheck?.isEnabled = showStatusText
            badgeTransparentCheck?.isEnabled = showStatusText
            updatePreview()
        }
        textFormatCombo!!.addActionListener { updatePreview() }

        // ── Elements sub-section ─────────────────────────────────────────────
        p.add(subSectionSep(S.elementsLabel))
        elementListContainer = JPanel(GridBagLayout()).apply {
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
        }
        rebuildElementList()
        p.add(elementListContainer!!)

        // ── Colors sub-section ───────────────────────────────────────────────
        p.add(subSectionSep(S.colorsLabel))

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

        // Gradient flow row: Low [■] → 80% → Mid [■] → 95% → High [■]
        p.add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
            add(JLabel(S.colorLowShort));  add(colorLowPanel!!)
            add(JLabel("→")); add(thresholdLowMidSpinner!!);  add(JLabel("% →"))
            add(JLabel(S.colorMidShort));  add(colorMidPanel!!)
            add(JLabel("→")); add(thresholdMidHighSpinner!!); add(JLabel("% →"))
            add(JLabel(S.colorHighShort)); add(colorHighPanel!!)
        })

        p.add(JPanel(FlowLayout(FlowLayout.LEFT, 6, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
            add(JLabel(S.colorErrorLabel)); add(colorErrorPanel!!)
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.colorIdleLabel));  add(colorIdlePanel!!)
        })

        // ── Size sub-section ─────────────────────────────────────────────────
        p.add(subSectionSep(S.sizeLabel))

        chartTimeIntervalCombo = JComboBox(ChartTimeInterval.entries.toTypedArray()).apply {
            selectedItem = s.chartTimeInterval
        }

        ringStrokeSpinner = JSpinner(SpinnerNumberModel(s.ringStroke.coerceIn(1, 10), 1, 10, 1)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { updatePreview() }
        }
        indicatorStrokeSpinner = JSpinner(SpinnerNumberModel(s.indicatorStroke.coerceIn(1, 8), 1, 8, 1)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { updatePreview() }
        }
        chartHeightSpinner = JSpinner(SpinnerNumberModel(s.chartHeight.coerceIn(20, 200), 20, 200, 4)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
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

        p.add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
            add(JLabel(S.ringStrokeLabel));      add(ringStrokeSpinner!!);      add(JLabel(S.pixelsUnit))
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.indicatorStrokeLabel)); add(indicatorStrokeSpinner!!); add(JLabel(S.pixelsUnit))
        })
        p.add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
            add(JLabel(S.barLengthLabel));    add(barLengthSpinner!!);    add(JLabel(S.pixelsUnit))
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.barThicknessLabel)); add(barThicknessSpinner!!); add(JLabel(S.pixelsUnit))
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.elementSpacingLabel)); add(elementSpacingSpinner!!); add(JLabel(S.pixelsUnit))
        })

        // ── Chart sub-section ─────────────────────────────────────────────
        p.add(subSectionSep(S.chartSection))

        val showChartT = ToggleSwitch(s.showChart).also { showChartToggle = it }
        p.add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
            add(showChartT); add(JLabel(S.showChartLabel))
            add(Box.createHorizontalStrut(12))
            add(JLabel(S.chartHeightLabel)); add(chartHeightSpinner!!); add(JLabel(S.pixelsUnit))
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.chartIntervalLabel)); add(chartTimeIntervalCombo!!)
        })

        chartColor5hUsagePanel = ColorPanel().apply { selectedColor = s.chartColor5hUsage }
        chartColor5hLeftPanel  = ColorPanel().apply { selectedColor = s.chartColor5hLeft  }
        chartColor7dUsagePanel = ColorPanel().apply { selectedColor = s.chartColor7dUsage }
        chartColor7dLeftPanel  = ColorPanel().apply { selectedColor = s.chartColor7dLeft  }

        val show5hU = ToggleSwitch(s.chartShow5hUsage).also { chartShow5hUsageToggle = it }
        val show5hL = ToggleSwitch(s.chartShow5hLeft).also  { chartShow5hLeftToggle  = it }
        val show7dU = ToggleSwitch(s.chartShow7dUsage).also { chartShow7dUsageToggle = it }
        val show7dL = ToggleSwitch(s.chartShow7dLeft).also  { chartShow7dLeftToggle  = it }

        p.add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
            add(show5hU); add(JLabel(S.chartSeries5hUsage)); add(chartColor5hUsagePanel!!)
        })
        p.add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
            add(show5hL); add(JLabel(S.chartSeries5hLeft)); add(chartColor5hLeftPanel!!)
        })
        p.add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
            add(show7dU); add(JLabel(S.chartSeries7dUsage)); add(chartColor7dUsagePanel!!)
        })
        p.add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
            add(show7dL); add(JLabel(S.chartSeries7dLeft)); add(chartColor7dLeftPanel!!)
        })

        return p
    }

    private fun enforceThrOrder() {
        val low  = (thresholdLowMidSpinner?.value  as? Int) ?: return
        val high = (thresholdMidHighSpinner?.value as? Int) ?: return
        if (low >= high) thresholdMidHighSpinner?.value = low + 1
    }

    private fun rebuildElementList() {
        val c = elementListContainer ?: return
        c.removeAll()
        var gridRow = 0

        for (i in elementRows.indices) {
            val total = elementRows.size
            val upBtn = JButton("↑").apply {
                isEnabled = i > 0; preferredSize = Dimension(32, 20)
                addActionListener {
                    elementRows[i - 1] = elementRows[i].also { elementRows[i] = elementRows[i - 1] }
                    rebuildElementList()
                }
            }
            val downBtn = JButton("↓").apply {
                isEnabled = i < total - 1; preferredSize = Dimension(32, 20)
                addActionListener {
                    elementRows[i + 1] = elementRows[i].also { elementRows[i] = elementRows[i + 1] }
                    rebuildElementList()
                }
            }
            val btnPanel = JPanel(FlowLayout(FlowLayout.LEFT, 2, 0)).apply { isOpaque = false; add(upBtn); add(downBtn) }

            when (elementRows[i]) {
                "ring5h" -> {
                    val toggle = ToggleSwitch(showRing5h)
                    toggle.addChangeListener { showRing5h = toggle.isSelected; updatePreview() }
                    addGridRow(c, gridRow++, toggle, JLabel(S.ring5hLabel), btnPanel)
                }
                "ring7d" -> {
                    val toggle = ToggleSwitch(showRing7d)
                    toggle.addChangeListener { showRing7d = toggle.isSelected; updatePreview() }
                    addGridRow(c, gridRow++, toggle, JLabel(S.ring7dLabel), btnPanel)
                }
                "bars" -> {
                    // Group header row — bold label, reorder buttons, no toggle
                    val spacer = JPanel().apply { isOpaque = false; preferredSize = Dimension(36, 20) }
                    addGridRow(c, gridRow++, spacer, JLabel(S.barsLabel).apply { font = font.deriveFont(Font.BOLD) }, btnPanel)
                    // Sub-items indented
                    val t5h = ToggleSwitch(showBar5h)
                    val t7d = ToggleSwitch(showBar7d)
                    t5h.addChangeListener { showBar5h = t5h.isSelected; updatePreview() }
                    t7d.addChangeListener { showBar7d = t7d.isSelected; updatePreview() }
                    addGridRow(c, gridRow++, t5h, JLabel(S.bar5hLabel), null, leftInset = 24)
                    addGridRow(c, gridRow++, t7d, JLabel(S.bar7dLabel), null, leftInset = 24)
                    val brT = barsAsRingsToggle ?: return
                    addGridRow(c, gridRow++, brT, JLabel(S.barsAsRingsLabel), null, leftInset = 24)
                }
            }
        }

        // Overlays separator
        c.add(JPanel(GridBagLayout()).apply {
            isOpaque = false
            add(JLabel(S.overlaysLabel).apply { font = font.deriveFont(Font.BOLD, 11f) }, GridBagConstraints().apply {
                gridx = 0; gridy = 0; weightx = 0.0; anchor = GridBagConstraints.WEST; insets = Insets(0, 0, 0, 6)
            })
            add(JSeparator(), GridBagConstraints().apply {
                gridx = 1; gridy = 0; weightx = 1.0; fill = GridBagConstraints.HORIZONTAL
            })
        }, GridBagConstraints().apply {
            gridx = 0; gridy = gridRow++; gridwidth = 3; weightx = 1.0; fill = GridBagConstraints.HORIZONTAL
            insets = Insets(6, 6, 2, 6)
        })

        // Fixed overlay rows: dot, popup dot, text
        val dotT = showDotToggle ?: return
        addGridRow(c, gridRow++, dotT, JLabel(S.showDotLabel), null)

        val popupDotT = showPopupDotToggle ?: return
        addGridRow(c, gridRow++, popupDotT, JLabel(S.showPopupDotLabel), null)

        val textT = showTextToggle ?: return
        val textContent = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply {
            isOpaque = false
            add(JLabel(S.showTextLabel))
            textFormatCombo?.let { add(it) }
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.statusTextFontSizeLabel))
            statusTextFontSizeSpinner?.also {
                it.isEnabled = showStatusText
                add(it)
            }
            add(JLabel(S.pixelsUnit))
            add(Box.createHorizontalStrut(8))
            showPercentSignCheck?.let { add(it) }
            add(Box.createHorizontalStrut(8))
            badgeTransparentCheck?.let { add(it) }
        }
        addGridRow(c, gridRow, textT, textContent, null)

        c.revalidate()
        c.repaint()
        updatePreview()
    }

    private fun addGridRow(c: JPanel, row: Int, col0: JComponent, content: JComponent, buttons: JPanel?, leftInset: Int = 6) {
        c.add(col0, GridBagConstraints().apply {
            gridx = 0; gridy = row; weightx = 0.0; fill = GridBagConstraints.NONE
            anchor = GridBagConstraints.WEST; insets = Insets(2, leftInset, 2, 4)
        })
        c.add(content, GridBagConstraints().apply {
            gridx = 1; gridy = row; weightx = 1.0; fill = GridBagConstraints.HORIZONTAL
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
            border = JBUI.Borders.empty(6, 6, 2, 6)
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
        val p = previewPanel ?: return
        p.showRing5h       = showRing5h
        p.showRing7d       = showRing7d
        p.showBar5h        = showBar5h
        p.showBar7d        = showBar7d
        p.showStatusText   = showStatusText
        p.showDot          = showDot
        p.barsAsRings      = barsAsRings
        p.elementOrder     = elementRows.toMutableList()
        p.colorLow         = colorLowPanel?.selectedColor  ?: Color(0x22C55E)
        p.colorMid         = colorMidPanel?.selectedColor  ?: Color(0xF59E0B)
        p.colorHigh        = colorHighPanel?.selectedColor ?: Color(0xEF4444)
        p.thresholdLowMid  = (thresholdLowMidSpinner?.value  as? Int) ?: 80
        p.thresholdMidHigh = (thresholdMidHighSpinner?.value as? Int) ?: 95
        p.ringStroke       = (ringStrokeSpinner?.value as? Int) ?: 5
        p.indicatorStroke  = (indicatorStrokeSpinner?.value as? Int) ?: 2
        p.colorError       = colorErrorPanel?.selectedColor ?: Color(0xEF4444)
        p.colorIdle        = colorIdlePanel?.selectedColor  ?: Color(0x646464)
        p.barLength            = (barLengthSpinner?.value as? Int) ?: 70
        p.barThickness         = (barThicknessSpinner?.value as? Int) ?: 20
        p.statusTextFontSize   = (statusTextFontSizeSpinner?.value as? Int) ?: 10
        p.badgeTransparent     = badgeTransparentCheck?.isSelected ?: false
        p.showPercentSign      = showPercentSignCheck?.isSelected ?: true
        p.elementSpacing       = (elementSpacingSpinner?.value as? Int) ?: 6
        p.refresh()
    }

    // ─────────────── Logo Animation section ───────────────

    private fun buildLogoAnimSection(): JPanel {
        val s = ClaudeSettings.getInstance()
        val p = sectionPanel(S.logoAnimSection)

        fun dblSpinner(v: Double, min: Double, max: Double, step: Double, cols: Int = 5): JSpinner =
            JSpinner(SpinnerNumberModel(v, min, max, step)).also {
                (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = cols
            }

        logoRotSpeedSpinner      = dblSpinner(s.logoRotSpeed.toDouble(),       0.01, 0.30, 0.01).also { it.addChangeListener { updateLogoPreview() } }
        logoBreatheAmpSpinner    = dblSpinner(s.logoBreatheAmp.toDouble(),     0.00, 0.50, 0.02).also { it.addChangeListener { updateLogoPreview() } }
        logoBreatheSpeedSpinner  = dblSpinner(s.logoBreatheSpeed.toDouble(),   0.10, 3.00, 0.05).also { it.addChangeListener { updateLogoPreview() } }
        logoGlitchFreqSpinner    = dblSpinner(s.logoGlitchFreq.toDouble(),     0.00, 1.00, 0.05).also { it.addChangeListener { updateLogoPreview() } }
        logoNoiseCountSpinner    = JSpinner(SpinnerNumberModel(s.logoNoiseCount,    0, 50, 1)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 4
            it.addChangeListener { updateLogoPreview() }
        }
        logoParticleCountSpinner = JSpinner(SpinnerNumberModel(s.logoParticleCount, 0, 20, 1)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 4
            it.addChangeListener { updateLogoPreview() }
        }
        logoTrailLenSpinner      = JSpinner(SpinnerNumberModel(s.logoTrailLen,      0, 20, 1)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 4
            it.addChangeListener { updateLogoPreview() }
        }
        logoOrbitSpeedSpinner    = dblSpinner(s.logoOrbitSpeed.toDouble(),     0.50, 10.00, 0.10).also { it.addChangeListener { updateLogoPreview() } }
        logoMarbleCountSpinner   = JSpinner(SpinnerNumberModel(s.logoMarbleCount, 0, 10, 1)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 4
            it.addChangeListener { updateLogoPreview() }
        }

        // Animated logo preview — right column, spans all spinner rows
        logoPreviewPanel = LogoAnimPreviewPanel().apply {
            rotSpeed      = s.logoRotSpeed
            breatheAmp    = s.logoBreatheAmp
            breatheSpeed  = s.logoBreatheSpeed
            glitchFreq    = s.logoGlitchFreq
            noiseCount    = s.logoNoiseCount
            particleCount = s.logoParticleCount
            trailLen      = s.logoTrailLen
            orbitSpeed    = s.logoOrbitSpeed
            marbleCount   = s.logoMarbleCount
        }
        p.add(logoPreviewPanel!!, GridBagConstraints().apply {
            gridx = 2; gridy = 0; gridheight = 9; gridwidth = 1
            weightx = 0.0; weighty = 0.0
            fill = GridBagConstraints.NONE
            anchor = GridBagConstraints.NORTH
            insets = Insets(6, 12, 6, 6)
        })

        var row = 0
        fun addRow(label: String, spinner: JSpinner, r: Int) {
            p.add(JLabel(label), gbc(0, r, top = 6))
            p.add(spinner, gbc(1, r, fill = GridBagConstraints.NONE, weightX = 0.0, top = 6))
        }
        addRow(S.logoRotSpeedLabel,      logoRotSpeedSpinner!!,      row++)
        addRow(S.logoBreatheAmpLabel,    logoBreatheAmpSpinner!!,    row++)
        addRow(S.logoBreatheSpeedLabel,  logoBreatheSpeedSpinner!!,  row++)
        addRow(S.logoOrbitSpeedLabel,    logoOrbitSpeedSpinner!!,    row++)
        addRow(S.logoGlitchFreqLabel,    logoGlitchFreqSpinner!!,    row++)
        addRow(S.logoNoiseCountLabel,    logoNoiseCountSpinner!!,    row++)
        addRow(S.logoParticleCountLabel, logoParticleCountSpinner!!, row++)
        addRow(S.logoTrailLenLabel,      logoTrailLenSpinner!!,      row++)
        addRow(S.logoMarbleCountLabel,   logoMarbleCountSpinner!!,   row++)

        // Reset to defaults button
        val resetBtn = JButton(S.logoAnimResetBtn).apply {
            addActionListener { resetLogoAnimToDefaults() }
        }
        p.add(resetBtn, GridBagConstraints().apply {
            gridx = 0; gridy = row; gridwidth = 2
            anchor = GridBagConstraints.WEST; insets = Insets(8, 6, 4, 6)
        })

        return p
    }

    private fun resetLogoAnimToDefaults() {
        logoRotSpeedSpinner?.value      = 0.06
        logoBreatheAmpSpinner?.value    = 0.26
        logoBreatheSpeedSpinner?.value  = 1.15
        logoOrbitSpeedSpinner?.value    = 2.6
        logoGlitchFreqSpinner?.value    = 0.12
        logoNoiseCountSpinner?.value    = 14
        logoParticleCountSpinner?.value = 5
        logoTrailLenSpinner?.value      = 5
        logoMarbleCountSpinner?.value   = 3
        updateLogoPreview()
    }

    private fun updateLogoPreview() {
        val lp = logoPreviewPanel ?: return
        lp.rotSpeed      = (logoRotSpeedSpinner?.value      as? Double)?.toFloat() ?: lp.rotSpeed
        lp.breatheAmp    = (logoBreatheAmpSpinner?.value    as? Double)?.toFloat() ?: lp.breatheAmp
        lp.breatheSpeed  = (logoBreatheSpeedSpinner?.value  as? Double)?.toFloat() ?: lp.breatheSpeed
        lp.glitchFreq    = (logoGlitchFreqSpinner?.value    as? Double)?.toFloat() ?: lp.glitchFreq
        lp.noiseCount    = (logoNoiseCountSpinner?.value    as? Int)               ?: lp.noiseCount
        lp.particleCount = (logoParticleCountSpinner?.value as? Int)               ?: lp.particleCount
        lp.trailLen      = (logoTrailLenSpinner?.value      as? Int)               ?: lp.trailLen
        lp.orbitSpeed    = (logoOrbitSpeedSpinner?.value    as? Double)?.toFloat() ?: lp.orbitSpeed
        lp.marbleCount   = (logoMarbleCountSpinner?.value   as? Int)               ?: lp.marbleCount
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
        val s = ClaudeSettings.getInstance()
        return String(apiKeyField!!.password) != s.apiKey
            || accountLabelField!!.text != s.accountLabel
            || refreshSpinner!!.value != s.refreshIntervalSeconds
            || langCombo!!.selectedItem as Language != s.language
            || notify5hSpinner!!.value as Int != s.notifyThreshold5h
            || notify7dSpinner!!.value as Int != s.notifyThreshold7d
            || textFormatCombo!!.selectedItem as StatusTextFormat != s.textFormat
            || (thresholdLowMidSpinner?.value  as? Int) != s.thresholdLowMid
            || (thresholdMidHighSpinner?.value as? Int) != s.thresholdMidHigh
            || showRing5h    != s.showRing5h
            || showRing7d    != s.showRing7d
            || showBar5h     != s.showBar5h
            || showBar7d     != s.showBar7d
            || showStatusText != s.showStatusText
            || showDot       != s.showDot
            || showPopupDot  != s.showPopupDot
            || barsAsRings   != s.barsAsRings
            || elementRows   != s.elementOrder
            || colorLowPanel?.selectedColor  != s.colorLow
            || colorMidPanel?.selectedColor  != s.colorMid
            || colorHighPanel?.selectedColor != s.colorHigh
            || (chartHeightSpinner?.value as? Int) != s.chartHeight
            || (ringStrokeSpinner?.value as? Int) != s.ringStroke
            || (indicatorStrokeSpinner?.value as? Int) != s.indicatorStroke
            || colorErrorPanel?.selectedColor != s.colorError
            || colorIdlePanel?.selectedColor  != s.colorIdle
            || (barLengthSpinner?.value as? Int) != s.barLength
            || (barThicknessSpinner?.value as? Int) != s.barThickness
            || (statusTextFontSizeSpinner?.value as? Int) != s.statusTextFontSize
            || showPercentSignCheck?.isSelected != s.showPercentSign
            || badgeTransparentCheck?.isSelected != s.badgeTransparent
            || (elementSpacingSpinner?.value as? Int) != s.elementSpacing
            || (logoRotSpeedSpinner?.value      as? Double)?.toFloat() != s.logoRotSpeed
            || (logoBreatheAmpSpinner?.value    as? Double)?.toFloat() != s.logoBreatheAmp
            || (logoBreatheSpeedSpinner?.value  as? Double)?.toFloat() != s.logoBreatheSpeed
            || (logoGlitchFreqSpinner?.value    as? Double)?.toFloat() != s.logoGlitchFreq
            || (logoNoiseCountSpinner?.value    as? Int)               != s.logoNoiseCount
            || (logoParticleCountSpinner?.value as? Int)               != s.logoParticleCount
            || (logoTrailLenSpinner?.value      as? Int)               != s.logoTrailLen
            || (logoOrbitSpeedSpinner?.value    as? Double)?.toFloat() != s.logoOrbitSpeed
            || (logoMarbleCountSpinner?.value   as? Int)               != s.logoMarbleCount
            || (popupHideDelaySpinner?.value    as? Int)               != s.popupHideDelayMs
            || chartTimeIntervalCombo?.selectedItem as? ChartTimeInterval != s.chartTimeInterval
            || showChartToggle?.isSelected        != s.showChart
            || chartShow5hUsageToggle?.isSelected != s.chartShow5hUsage
            || chartShow5hLeftToggle?.isSelected  != s.chartShow5hLeft
            || chartShow7dUsageToggle?.isSelected != s.chartShow7dUsage
            || chartShow7dLeftToggle?.isSelected  != s.chartShow7dLeft
            || chartColor5hUsagePanel?.selectedColor != s.chartColor5hUsage
            || chartColor5hLeftPanel?.selectedColor  != s.chartColor5hLeft
            || chartColor7dUsagePanel?.selectedColor != s.chartColor7dUsage
            || chartColor7dLeftPanel?.selectedColor  != s.chartColor7dLeft
    }

    override fun apply() {
        val s = ClaudeSettings.getInstance()
        s.apiKey                 = String(apiKeyField!!.password)
        s.accountLabel           = accountLabelField!!.text.trim()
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
        (logoRotSpeedSpinner?.value      as? Double)?.toFloat()?.let { s.logoRotSpeed      = it }
        (logoBreatheAmpSpinner?.value    as? Double)?.toFloat()?.let { s.logoBreatheAmp    = it }
        (logoBreatheSpeedSpinner?.value  as? Double)?.toFloat()?.let { s.logoBreatheSpeed  = it }
        (logoGlitchFreqSpinner?.value    as? Double)?.toFloat()?.let { s.logoGlitchFreq    = it }
        (logoNoiseCountSpinner?.value    as? Int)              ?.let { s.logoNoiseCount     = it }
        (logoParticleCountSpinner?.value as? Int)              ?.let { s.logoParticleCount  = it }
        (logoTrailLenSpinner?.value      as? Int)              ?.let { s.logoTrailLen       = it }
        (logoOrbitSpeedSpinner?.value    as? Double)?.toFloat()?.let { s.logoOrbitSpeed     = it }
        (logoMarbleCountSpinner?.value   as? Int)              ?.let { s.logoMarbleCount    = it }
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
    }

    override fun reset() {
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
        logoRotSpeedSpinner?.value            = s.logoRotSpeed.toDouble()
        logoBreatheAmpSpinner?.value          = s.logoBreatheAmp.toDouble()
        logoBreatheSpeedSpinner?.value        = s.logoBreatheSpeed.toDouble()
        logoGlitchFreqSpinner?.value          = s.logoGlitchFreq.toDouble()
        logoNoiseCountSpinner?.value          = s.logoNoiseCount
        logoParticleCountSpinner?.value       = s.logoParticleCount
        logoTrailLenSpinner?.value            = s.logoTrailLen
        logoOrbitSpeedSpinner?.value          = s.logoOrbitSpeed.toDouble()
        logoMarbleCountSpinner?.value         = s.logoMarbleCount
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
        rebuildElementList()
        textFormatCombo?.isEnabled          = showStatusText
        statusTextFontSizeSpinner?.isEnabled = showStatusText
        showPercentSignCheck?.isEnabled      = showStatusText
        updateLogoPreview()
    }

    override fun disposeUIResources() {
        statusUpdateListener?.let { ClaudeApiService.getInstance().removeListener(it) }
        statusUpdateListener = null
        panel = null; apiKeyField = null; accountLabelField = null; refreshSpinner = null
        langCombo = null; notify5hSpinner = null; notify7dSpinner = null; statusLabel = null
        previewPanel = null; colorLowPanel = null; colorMidPanel = null; colorHighPanel = null
        thresholdLowMidSpinner = null; thresholdMidHighSpinner = null; textFormatCombo = null
        chartHeightSpinner = null; ringStrokeSpinner = null; indicatorStrokeSpinner = null
        colorErrorPanel = null; colorIdlePanel = null; elementListContainer = null
        showTextToggle = null; showDotToggle = null; showPopupDotToggle = null; barsAsRingsToggle = null
        barLengthSpinner = null; barThicknessSpinner = null; statusTextFontSizeSpinner = null; showPercentSignCheck = null; badgeTransparentCheck = null; elementSpacingSpinner = null
        logoRotSpeedSpinner = null; logoBreatheAmpSpinner = null; logoBreatheSpeedSpinner = null
        logoGlitchFreqSpinner = null; logoNoiseCountSpinner = null; logoParticleCountSpinner = null
        logoTrailLenSpinner = null; logoOrbitSpeedSpinner = null; logoPreviewPanel = null
        logoMarbleCountSpinner = null; popupHideDelaySpinner = null; chartTimeIntervalCombo = null
        showChartToggle = null; chartShow5hUsageToggle = null; chartShow5hLeftToggle = null
        chartShow7dUsageToggle = null; chartShow7dLeftToggle = null
        chartColor5hUsagePanel = null; chartColor5hLeftPanel = null
        chartColor7dUsagePanel = null; chartColor7dLeftPanel = null
    }

    // ─────────────── Actions ───────────────

    private fun pasteOAuthToken() {
        val credFile = File(System.getProperty("user.home"), ".claude/.credentials.json")
        if (!credFile.exists()) {
            JOptionPane.showMessageDialog(
                panel, S.credNotFoundMsg(credFile.absolutePath), S.credNotFoundTitle, JOptionPane.WARNING_MESSAGE
            )
            return
        }
        val token = Regex(""""accessToken"\s*:\s*"([^"]+)"""")
            .find(credFile.readText())?.groupValues?.get(1)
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
