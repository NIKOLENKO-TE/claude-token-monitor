package com.claudemonitor.statusbar

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.StatusBar
import com.intellij.openapi.wm.StatusBarWidget
import com.intellij.openapi.wm.StatusBarWidgetFactory

class ClaudeStatusBarWidgetFactory : StatusBarWidgetFactory {
    override fun getId() = ClaudeStatusBarWidget.WIDGET_ID
    override fun getDisplayName() = "Claude Token Monitor"
    override fun isAvailable(project: Project) = true
    override fun createWidget(project: Project): StatusBarWidget = ClaudeStatusBarWidget(project)
    override fun disposeWidget(widget: StatusBarWidget) = widget.dispose()
    override fun canBeEnabledOn(statusBar: StatusBar) = true
}
