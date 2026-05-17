package com.claudemonitor.settings

import com.claudemonitor.services.ClaudeApiService
import com.claudemonitor.statusbar.ClaudePopupContent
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
    private var overlayListContainer: JPanel? = null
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

    private var popupPreviewContainer: JPanel? = null
    private var originalState: ClaudeSettings.State? = null
    private var wasApplied = false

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
        private const val CONSOLE_URL   = "https://console.anthropic.com/settings/keys"
        private const val DONATE_URL    = "https://buymeacoffee.com/nikolenkote"
        private const val GITHUB_URL    = "https://github.com/NIKOLENKO-TE/claude-token-monitor"
        private const val PREVIEW_COL_W = 342
    }

    override fun getDisplayName() = "Claude Token Monitor"

    override fun createComponent(): JComponent {
        originalState = ClaudeSettings.getInstance().getState().copy()
        wasApplied = false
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
            showPercentSignCheck?.isEnabled = showStatusText
            badgeTransparentCheck?.isEnabled = showStatusText
            updatePreview()
        }
        textFormatCombo!!.addActionListener { updatePreview() }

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

        // ── Col 3: Chart ─────────────────────────────────────────────────────
        val col3 = buildChartColumn(s)

        // ── Col 4: Logo Animation (Tuning) ───────────────────────────────────
        val col4 = buildLogoAnimColumn(s)

        // ── Col 5: Previews ──────────────────────────────────────────────────
        val col5 = buildPreviewColumn()

        // ── Top row: 5 columns ───────────────────────────────────────────────
        val topRow = JPanel(GridBagLayout()).apply { isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT }
        listOf(col1, col2, col3, col4).forEachIndexed { i, col ->
            topRow.add(col, GridBagConstraints().apply {
                gridx = i; gridy = 0; weightx = 0.0; weighty = 1.0
                fill = GridBagConstraints.BOTH; anchor = GridBagConstraints.NORTHWEST
                insets = Insets(0, if (i == 0) 0 else 6, 0, 0)
            })
        }
        topRow.add(col5, GridBagConstraints().apply {
            gridx = 4; gridy = 0; weightx = 1.0; weighty = 1.0
            fill = GridBagConstraints.BOTH; anchor = GridBagConstraints.NORTHWEST
            insets = Insets(0, 6, 0, 0)
        })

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
        colorsCol.add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
            add(JLabel(S.colorLowShort));  add(colorLowPanel!!)
            add(JLabel("→")); add(thresholdLowMidSpinner!!); add(JLabel("% →"))
            add(JLabel(S.colorMidShort));  add(colorMidPanel!!)
            add(JLabel("→")); add(thresholdMidHighSpinner!!); add(JLabel("% →"))
            add(JLabel(S.colorHighShort)); add(colorHighPanel!!)
        })
        colorsCol.add(JPanel(FlowLayout(FlowLayout.LEFT, 6, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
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
        sizesCol.add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
            add(JLabel(S.ringStrokeLabel));      add(ringStrokeSpinner!!);      add(JLabel(S.pixelsUnit))
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.indicatorStrokeLabel)); add(indicatorStrokeSpinner!!); add(JLabel(S.pixelsUnit))
        })
        sizesCol.add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
            isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
            add(JLabel(S.barLengthLabel));      add(barLengthSpinner!!);      add(JLabel(S.pixelsUnit))
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.barThicknessLabel));   add(barThicknessSpinner!!);   add(JLabel(S.pixelsUnit))
            add(Box.createHorizontalStrut(8))
            add(JLabel(S.elementSpacingLabel)); add(elementSpacingSpinner!!); add(JLabel(S.pixelsUnit))
        })

        // ── Bottom row: Colors + Size ─────────────────────────────────────────
        val bottomRow = JPanel(GridBagLayout()).apply { isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT }
        bottomRow.add(colorsCol, GridBagConstraints().apply {
            gridx = 0; gridy = 0; weightx = 1.0; weighty = 0.0
            fill = GridBagConstraints.HORIZONTAL; anchor = GridBagConstraints.NORTHWEST
            insets = Insets(0, 0, 0, 6)
        })
        bottomRow.add(sizesCol, GridBagConstraints().apply {
            gridx = 1; gridy = 0; weightx = 1.0; weighty = 0.0
            fill = GridBagConstraints.HORIZONTAL; anchor = GridBagConstraints.NORTHWEST
            insets = Insets(0, 6, 0, 0)
        })

        // ── Assemble ─────────────────────────────────────────────────────────
        val content = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            add(topRow)
            add(Box.createVerticalStrut(4))
            add(bottomRow)
        }
        outer.add(content, BorderLayout.CENTER)
        return outer
    }

    private fun colPanel(): JPanel = JPanel().apply {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        isOpaque = false
        alignmentX = Component.LEFT_ALIGNMENT
    }

    private fun buildChartColumn(s: ClaudeSettings): JPanel {
        chartTimeIntervalCombo = JComboBox(ChartTimeInterval.entries.toTypedArray()).apply {
            selectedItem = s.chartTimeInterval
        }
        chartHeightSpinner = JSpinner(SpinnerNumberModel(s.chartHeight.coerceIn(20, 200), 20, 200, 4)).also {
            (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = 3
            it.addChangeListener { updatePreview() }
        }

        chartColor5hUsagePanel = ColorPanel().apply { selectedColor = s.chartColor5hUsage; addActionListener { updatePreview() } }
        chartColor5hLeftPanel  = ColorPanel().apply { selectedColor = s.chartColor5hLeft;  addActionListener { updatePreview() } }
        chartColor7dUsagePanel = ColorPanel().apply { selectedColor = s.chartColor7dUsage; addActionListener { updatePreview() } }
        chartColor7dLeftPanel  = ColorPanel().apply { selectedColor = s.chartColor7dLeft;  addActionListener { updatePreview() } }

        val showChartT = ToggleSwitch(s.showChart).also { showChartToggle = it;        it.addChangeListener { updatePreview() } }
        val show5hU    = ToggleSwitch(s.chartShow5hUsage).also { chartShow5hUsageToggle = it; it.addChangeListener { updatePreview() } }
        val show5hL    = ToggleSwitch(s.chartShow5hLeft).also  { chartShow5hLeftToggle  = it; it.addChangeListener { updatePreview() } }
        val show7dU    = ToggleSwitch(s.chartShow7dUsage).also { chartShow7dUsageToggle = it; it.addChangeListener { updatePreview() } }
        val show7dL    = ToggleSwitch(s.chartShow7dLeft).also  { chartShow7dLeftToggle  = it; it.addChangeListener { updatePreview() } }

        return colPanel().apply {
            add(subSectionSep(S.chartSection))
            add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
                isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
                add(showChartT); add(JLabel(S.showChartLabel))
                add(Box.createHorizontalStrut(12))
                add(JLabel(S.chartHeightLabel)); add(chartHeightSpinner!!); add(JLabel(S.pixelsUnit))
                add(Box.createHorizontalStrut(8))
                add(JLabel(S.chartIntervalLabel)); add(chartTimeIntervalCombo!!)
            })
            add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
                isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
                add(show5hU); add(JLabel(S.chartSeries5hUsage)); add(chartColor5hUsagePanel!!)
                add(Box.createHorizontalStrut(8))
                add(show5hL); add(JLabel(S.chartSeries5hLeft));  add(chartColor5hLeftPanel!!)
            })
            add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
                isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
                add(show7dU); add(JLabel(S.chartSeries7dUsage)); add(chartColor7dUsagePanel!!)
                add(Box.createHorizontalStrut(8))
                add(show7dL); add(JLabel(S.chartSeries7dLeft));  add(chartColor7dLeftPanel!!)
            })
        }
    }

    private fun buildLogoAnimColumn(s: ClaudeSettings): JPanel {
        fun dblSpinner(v: Double, min: Double, max: Double, step: Double, cols: Int = 5): JSpinner =
            JSpinner(SpinnerNumberModel(v, min, max, step)).also {
                (it.editor as? JSpinner.DefaultEditor)?.textField?.columns = cols
            }

        logoRotSpeedSpinner      = dblSpinner(s.logoRotSpeed.toDouble(),       0.01, 0.30,  0.01).also { it.addChangeListener { updateLogoPreview() } }
        logoBreatheAmpSpinner    = dblSpinner(s.logoBreatheAmp.toDouble(),     0.00, 0.50,  0.02).also { it.addChangeListener { updateLogoPreview() } }
        logoBreatheSpeedSpinner  = dblSpinner(s.logoBreatheSpeed.toDouble(),   0.10, 3.00,  0.05).also { it.addChangeListener { updateLogoPreview() } }
        logoGlitchFreqSpinner    = dblSpinner(s.logoGlitchFreq.toDouble(),     0.00, 1.00,  0.05).also { it.addChangeListener { updateLogoPreview() } }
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

        val spinGrid = JPanel(GridBagLayout()).apply { isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT }
        var r = 0
        fun addRow(label: String, spinner: JSpinner) {
            spinGrid.add(JLabel(label), GridBagConstraints().apply {
                gridx = 0; gridy = r; weightx = 0.0; anchor = GridBagConstraints.WEST
                insets = Insets(2, 4, 2, 4)
            })
            spinGrid.add(spinner, GridBagConstraints().apply {
                gridx = 1; gridy = r++; weightx = 0.0; anchor = GridBagConstraints.WEST
                insets = Insets(2, 0, 2, 4)
            })
        }
        addRow(S.logoRotSpeedLabel,      logoRotSpeedSpinner!!)
        addRow(S.logoBreatheAmpLabel,    logoBreatheAmpSpinner!!)
        addRow(S.logoBreatheSpeedLabel,  logoBreatheSpeedSpinner!!)
        addRow(S.logoOrbitSpeedLabel,    logoOrbitSpeedSpinner!!)
        addRow(S.logoGlitchFreqLabel,    logoGlitchFreqSpinner!!)
        addRow(S.logoNoiseCountLabel,    logoNoiseCountSpinner!!)
        addRow(S.logoParticleCountLabel, logoParticleCountSpinner!!)
        addRow(S.logoTrailLenLabel,      logoTrailLenSpinner!!)
        addRow(S.logoMarbleCountLabel,   logoMarbleCountSpinner!!)

        return colPanel().apply {
            add(subSectionSep(S.logoAnimSection))
            add(spinGrid)
            add(JPanel(FlowLayout(FlowLayout.LEFT, 4, 2)).apply {
                isOpaque = false; alignmentX = Component.LEFT_ALIGNMENT
                add(JButton(S.logoAnimResetBtn).apply { addActionListener { resetLogoAnimToDefaults() } })
            })
            add(logoPreviewPanel!!.apply { alignmentX = Component.LEFT_ALIGNMENT })
        }
    }

    private fun buildPreviewColumn(): JPanel {
        popupPreviewContainer = object : JPanel(BorderLayout()) {
            override fun getMaximumSize() = Dimension(super.getMaximumSize().width, preferredSize.height)
        }.also {
            it.isOpaque = false
            it.alignmentX = Component.LEFT_ALIGNMENT
            it.border = BorderFactory.createLineBorder(Color(128, 128, 128, 80), 1, true)
            it.add(ClaudePopupContent(ClaudeApiService.getInstance().lastData), BorderLayout.CENTER)
        }

        previewPanel = WidgetPreviewPanel().also {
            it.alignmentX  = Component.LEFT_ALIGNMENT
            it.border      = BorderFactory.createLineBorder(Color(128, 128, 128, 80), 1, true)
            it.maximumSize = Dimension(PREVIEW_COL_W, 34)
        }

        return JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            alignmentX = Component.LEFT_ALIGNMENT
            border = JBUI.Borders.empty(0, 10, 0, 0)
            preferredSize = Dimension(PREVIEW_COL_W, 0)
            minimumSize   = Dimension(PREVIEW_COL_W, 0)
            maximumSize   = Dimension(PREVIEW_COL_W, Int.MAX_VALUE)

            add(JLabel("Popup Preview").apply {
                font = font.deriveFont(Font.BOLD, 11f)
                alignmentX = Component.LEFT_ALIGNMENT
                border = JBUI.Borders.empty(2, 0, 3, 0)
            })
            add(popupPreviewContainer!!)
            add(Box.createVerticalStrut(8))
            add(JLabel("Widget Preview").apply {
                font = font.deriveFont(Font.BOLD, 11f)
                alignmentX = Component.LEFT_ALIGNMENT
                border = JBUI.Borders.empty(2, 0, 3, 0)
            })
            add(previewPanel!!)
        }
    }

    private fun enforceThrOrder() {
        val low  = (thresholdLowMidSpinner?.value  as? Int) ?: return
        val high = (thresholdMidHighSpinner?.value as? Int) ?: return
        if (low >= high) thresholdMidHighSpinner?.value = low + 1
    }

    private fun rebuildElementList() {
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
                add(Box.createHorizontalStrut(8))
                add(JLabel(S.statusTextFontSizeLabel))
                statusTextFontSizeSpinner?.also { it.isEnabled = showStatusText; add(it) }
                add(JLabel(S.pixelsUnit))
                add(Box.createHorizontalStrut(8))
                showPercentSignCheck?.let { add(it) }
                add(Box.createHorizontalStrut(8))
                badgeTransparentCheck?.let { add(it) }
            }
            addGridRow(oc, orow, textT, textContent, null)
        }

        c.revalidate();  c.repaint()
        oc.revalidate(); oc.repaint()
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

        popupPreviewContainer?.revalidate()
        previewPanel?.refresh()
    }

    // ─────────────── Logo Animation helpers ───────────────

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
        wasApplied = true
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
        if (!wasApplied) {
            originalState?.let { ClaudeSettings.getInstance().loadState(it) }
        }
        originalState = null
        statusUpdateListener?.let { ClaudeApiService.getInstance().removeListener(it) }
        statusUpdateListener = null
        popupPreviewContainer = null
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
