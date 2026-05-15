package com.claudemonitor.actions

import com.claudemonitor.services.ClaudeApiService
import com.claudemonitor.statusbar.ClaudePopupContent
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.wm.WindowManager

class ClaudeShowPopupAction : AnAction() {
    override fun actionPerformed(e: AnActionEvent) {
        val content = ClaudePopupContent(ClaudeApiService.getInstance().lastData)
        val popup = JBPopupFactory.getInstance()
            .createComponentPopupBuilder(content, null)
            .setResizable(false)
            .setRequestFocus(true)
            .createPopup()

        val project = e.project
        val frame = if (project != null) WindowManager.getInstance().getFrame(project) else null
        if (frame != null) {
            popup.showInCenterOf(frame.rootPane)
        } else {
            popup.showInFocusCenter()
        }
    }
}
