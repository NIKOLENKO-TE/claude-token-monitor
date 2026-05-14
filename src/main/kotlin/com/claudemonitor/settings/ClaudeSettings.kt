package com.claudemonitor.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.claudemonitor.settings.Language

@State(name = "ClaudeSettings", storages = [Storage("claude-token-monitor.xml")])
@Service(Service.Level.APP)
class ClaudeSettings : PersistentStateComponent<ClaudeSettings.State> {

    data class State(
        var apiKey: String = "",
        var refreshIntervalSeconds: Int = 30, // default changed from 60 to 30
        var language: String = Language.EN.name
    )

    private var myState = State()

    var apiKey: String
        get() = myState.apiKey
        set(value) { myState.apiKey = value }

    var refreshIntervalSeconds: Int
        get() = myState.refreshIntervalSeconds
        set(value) { myState.refreshIntervalSeconds = value }

    var language: Language
        get() = Language.entries.find { it.name == myState.language } ?: Language.EN
        set(value) { myState.language = value.name }

    // slotOrder удалён, порядок элементов фиксирован

    override fun getState(): State = myState
    override fun loadState(state: State) { myState = state }

    companion object {
        fun getInstance(): ClaudeSettings =
            ApplicationManager.getApplication().getService(ClaudeSettings::class.java)
    }
}
