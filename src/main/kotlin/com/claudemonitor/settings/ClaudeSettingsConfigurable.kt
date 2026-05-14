package com.claudemonitor.settings

import com.claudemonitor.services.ClaudeApiService
import com.intellij.ide.BrowserUtil
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.PathManager
import com.intellij.openapi.options.Configurable
import com.intellij.util.ui.JBUI
import java.awt.*
import java.awt.datatransfer.StringSelection
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.swing.*

class ClaudeSettingsConfigurable : Configurable {

    private var panel: JPanel? = null
    private var apiKeyField: JPasswordField? = null
    private var refreshSpinner: JSpinner? = null
    private var langCombo: JComboBox<Language>? = null
    private var statusLabel: JLabel? = null
    // ...existing code...

    companion object {
        private const val CONSOLE_URL = "https://console.anthropic.com/settings/keys"
        private const val DONATE_URL = "https://buymeacoffee.com/nikolenkote"
        private const val GITHUB_URL = "https://github.com/NIKOLENKO-TE/claude-token-monitor"
    }

    override fun getDisplayName() = "Claude Token Monitor"

    override fun createComponent(): JComponent {
        val s = ClaudeSettings.getInstance()
        apiKeyField = JPasswordField(40).apply { text = s.apiKey }
        refreshSpinner = JSpinner(SpinnerNumberModel(s.refreshIntervalSeconds, 10, 3600, 10))
        langCombo = JComboBox(Language.entries.toTypedArray()).apply { selectedItem = s.language }
        val content = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = JBUI.Borders.empty(4)
            // --- Add support/donate/github links at the very top ---
            add(buildLinksPanel())
            add(Box.createVerticalStrut(8))
            add(buildAuthSection())
            add(Box.createVerticalStrut(8))
            add(buildOptionsSection())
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
        val donateBtn = JButton("\u2615 Buy me a coffee").apply {
            toolTipText = "Support the author"
            addActionListener { BrowserUtil.browse(DONATE_URL) }
        }
        val githubBtn = JButton("GitHub").apply {
            toolTipText = "Project on GitHub"
            addActionListener { BrowserUtil.browse(GITHUB_URL) }
        }
        linkPanel.add(donateBtn)
        linkPanel.add(githubBtn)
        return linkPanel
    }

    private fun buildAuthSection(): JPanel {
        val p = sectionPanel(S.authSection)

        p.add(JLabel(S.authInfo), gbc(0, 0, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, width = 2, top = 6))

        val btnRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0))
        btnRow.isOpaque = false
        btnRow.add(JButton(S.autofillBtn).apply { addActionListener { pasteOAuthToken() } })
        btnRow.add(JButton(S.openConsoleBtn).apply { addActionListener { BrowserUtil.browse(CONSOLE_URL) } })
        p.add(btnRow, gbc(0, 1, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, width = 2, top = 6))

        p.add(JLabel(S.tokenFieldLabel), gbc(0, 2, top = 8))
        p.add(apiKeyField!!, gbc(1, 2, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 8))

        p.add(
            JLabel(S.tokenStorageNote),
            gbc(0, 3, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, width = 2, top = 4)
        )

        return p
    }

    private fun buildOptionsSection(): JPanel {
        val p = sectionPanel(S.optionsSection)

        // Refresh interval
        p.add(JLabel(S.refreshLabel), gbc(0, 0, top = 6))
        val spinRow = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0))
        spinRow.isOpaque = false
        spinRow.add(refreshSpinner!!)
        spinRow.add(JLabel(S.refreshUnit))
        p.add(spinRow, gbc(1, 0, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 6))

        // Language selection
        p.add(JLabel("Language:"), gbc(0, 1, top = 6))
        p.add(langCombo!!, gbc(1, 1, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 6))

        // --- Add support/donate/github links ---
        // --- Already added in buildLinksPanel() ---
        // ---

        return p
    }

    private fun buildStatusSection(): JPanel {
        val p = sectionPanel(S.statusSection)

        val d = ClaudeApiService.getInstance().lastData
        statusLabel = JLabel("<html>${S.currentStatus(d)}</html>")
        p.add(statusLabel!!, gbc(0, 0, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 6))

        val btnRow = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0))
        btnRow.isOpaque = false
        btnRow.add(JButton(S.copyDebug).apply { addActionListener { copyDebugInfo() } })
        btnRow.add(JButton(S.clearKey).apply { addActionListener { clearAllData() } })
        p.add(btnRow, gbc(0, 1, fill = GridBagConstraints.HORIZONTAL, weightX = 1.0, top = 6))

        return p
    }

    private fun sectionPanel(title: String): JPanel {
        val p = JPanel(GridBagLayout())
        p.border = BorderFactory.createTitledBorder(BorderFactory.createEtchedBorder(), title)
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

    override fun isModified(): Boolean {
        val s = ClaudeSettings.getInstance()
        return String(apiKeyField!!.password) != s.apiKey || refreshSpinner!!.value != s.refreshIntervalSeconds || langCombo!!.selectedItem as Language != s.language
    }

    override fun apply() {
        val s = ClaudeSettings.getInstance()
        s.apiKey = String(apiKeyField!!.password)
        s.refreshIntervalSeconds = refreshSpinner!!.value as Int
        s.language = langCombo!!.selectedItem as Language
        ClaudeApiService.getInstance().startPolling()
    }

    override fun reset() {
        val s = ClaudeSettings.getInstance()
        apiKeyField?.text = s.apiKey
        refreshSpinner?.value = s.refreshIntervalSeconds
        langCombo?.selectedItem = s.language
    }

    override fun disposeUIResources() {
        panel = null; apiKeyField = null; refreshSpinner = null
        langCombo = null; statusLabel = null
    }

    private fun pasteOAuthToken() {
        val credFile = File(System.getProperty("user.home"), ".claude/.credentials.json")
        if (!credFile.exists()) {
            JOptionPane.showMessageDialog(
                panel, S.credNotFoundMsg(credFile.absolutePath), S.credNotFoundTitle, JOptionPane.WARNING_MESSAGE
            )
            return
        }
        val token = Regex(""""accessToken"\s*:\s*"([^"]+)"""").find(credFile.readText())?.groupValues?.get(1)
        if (token.isNullOrBlank()) {
            JOptionPane.showMessageDialog(panel, S.tokenNotFound, S.errorTitle, JOptionPane.ERROR_MESSAGE)
            return
        }
        apiKeyField?.text = token
        notify(S.tokenPasted)
    }

    private fun clearAllData() {
        ClaudeSettings.getInstance().apply { apiKey = ""; refreshIntervalSeconds = 60 }
        apiKeyField?.text = ""
        refreshSpinner?.value = 60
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
            if (d.debugInfo.isNotBlank()) {
                appendLine(); append("Internal: ${d.debugInfo}")
            }
        }
        val sel = StringSelection(text)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(sel, sel)
        notify(S.debugCopied)
    }

    private fun notify(msg: String) {
        NotificationGroupManager.getInstance().getNotificationGroup("Claude Token Monitor")
            ?.createNotification(msg, NotificationType.INFORMATION)?.notify(null)
    }
}
