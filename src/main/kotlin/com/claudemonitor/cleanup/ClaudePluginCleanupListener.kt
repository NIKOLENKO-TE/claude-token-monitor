package com.claudemonitor.cleanup

import com.claudemonitor.settings.ClaudeSettings
import com.intellij.ide.plugins.DynamicPluginListener
import com.intellij.ide.plugins.IdeaPluginDescriptor
import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.application.PathManager
import java.io.File

class ClaudePluginCleanupListener : DynamicPluginListener {

    override fun beforePluginUnload(pluginDescriptor: IdeaPluginDescriptor, isUpdate: Boolean) {
        if (pluginDescriptor.pluginId.idString != "com.claudemonitor.claude-token-monitor") return
        if (isUpdate) return
        // Disabling also unloads the plugin, but the IDE marks it disabled first (DynamicPluginEnabler):
        // keep the user's settings and key then, wipe them only on a real uninstall.
        if (PluginManagerCore.isDisabled(pluginDescriptor.pluginId)) return

        // Remove the key from the IDE password store
        runCatching { ClaudeSettings.forgetKey() }

        // Clear in-memory settings
        runCatching {
            ClaudeSettings.getInstance().apply {
                apiKey = ""
                refreshIntervalSeconds = 60
            }
        }

        // Delete the persisted settings file
        runCatching {
            File(PathManager.getOptionsPath(), "claude-token-monitor.xml").delete()
        }
    }
}
