package com.claudemonitor.settings

import com.claudemonitor.model.TokenUsageData

enum class Language(val displayName: String) {
    EN("English"),
    UK("Українська");
    override fun toString() = displayName
}

object S {
    private val l get() = ClaudeSettings.getInstance().language

    // Tooltip — time
    fun resetsIn(hours: Long, minutes: Long): String = when (l) {
        Language.EN -> if (hours > 0) "Resets in ${hours}h ${minutes}m" else "Resets in ${minutes}m"
        Language.UK -> if (hours > 0) "Скидання через ${hours}г ${minutes}хв" else "Скидання через ${minutes}хв"
    }
    val soon: String get() = when (l) { Language.EN -> "soon"; Language.UK -> "незабаром" }

    // Tooltip — labels
    val waitingForData: String get() = when (l) { Language.EN -> "Waiting for data..."; Language.UK -> "Очікування даних..." }
    val percentUsed: String get() = when (l) { Language.EN -> "% used"; Language.UK -> "% вик." }
    val session5h: String get() = when (l) { Language.EN -> "5h Session"; Language.UK -> "5г Сесія" }
    val weekly7d: String get() = when (l) { Language.EN -> "7d Weekly"; Language.UK -> "7д Тиждень" }
    val tokens: String get() = when (l) { Language.EN -> "Tokens"; Language.UK -> "Токени" }
    val requests: String get() = when (l) { Language.EN -> "Requests"; Language.UK -> "Запити" }

    // Settings — section titles
    val authSection: String get() = when (l) { Language.EN -> "Authentication"; Language.UK -> "Автентифікація" }
    val optionsSection: String get() = when (l) { Language.EN -> "Options"; Language.UK -> "Параметри" }
    val statusSection: String get() = when (l) { Language.EN -> "Status"; Language.UK -> "Стан" }

    // Settings — auth section
    val authInfo: String get() = when (l) {
        Language.EN ->
            "<html><b>Recommended: OAuth token from Claude Code (Pro)</b><br>" +
            "If Claude Code is installed, your token is already on disk. Click below to load it.<br>" +
            "Format: <code>sk-ant-oat01-...</code> — valid for ~20 days, then auto-refreshed.<br><br>" +
            "<b>Alternative: Standard API key (requires credits)</b><br>" +
            "Create a key at <b>console.anthropic.com/settings/keys</b>. " +
            "Format: <code>sk-ant-api03-...</code></html>"
        Language.UK ->
            "<html><b>Рекомендовано: OAuth-токен з Claude Code (Pro)</b><br>" +
            "Якщо Claude Code встановлено — токен вже є на диску. Натисніть нижче для завантаження.<br>" +
            "Формат: <code>sk-ant-oat01-...</code> — дійсний ~20 днів, після чого оновлюється автоматично.<br><br>" +
            "<b>Альтернатива: стандартний API-ключ (потрібні кредити)</b><br>" +
            "Створіть ключ на <b>console.anthropic.com/settings/keys</b>. " +
            "Формат: <code>sk-ant-api03-...</code></html>"
    }
    val autofillBtn: String get() = when (l) { Language.EN -> "⚡ Auto-fill OAuth token"; Language.UK -> "⚡ Завантажити OAuth-токен" }
    val openConsoleBtn: String get() = when (l) { Language.EN -> "Open Anthropic Console"; Language.UK -> "Відкрити Anthropic Console" }
    val tokenFieldLabel: String get() = when (l) { Language.EN -> "API key / OAuth token:"; Language.UK -> "API-ключ / OAuth-токен:" }
    val tokenStorageNote: String get() = when (l) {
        Language.EN -> "<html><small>Stored in IDE config (~/.config/JetBrains/...) — never committed to VCS.</small></html>"
        Language.UK -> "<html><small>Зберігається в конфігурації IDE (~/.config/JetBrains/...) — не потрапляє до VCS.</small></html>"
    }

    // Settings — options section
    val refreshLabel: String get() = when (l) { Language.EN -> "Refresh interval:"; Language.UK -> "Інтервал оновлення:" }
    val refreshUnit: String get() = when (l) { Language.EN -> "seconds"; Language.UK -> "секунд" }
    val languageLabel: String get() = when (l) { Language.EN -> "Language:"; Language.UK -> "Мова:" }

    // Settings — status section
    val copyDebug: String get() = when (l) { Language.EN -> "Copy debug info"; Language.UK -> "Скопіювати debug-інфо" }
    val clearKey: String get() = when (l) { Language.EN -> "Clear API key"; Language.UK -> "Очистити API-ключ" }

    fun currentStatus(d: TokenUsageData): String = when {
        d.error != null -> when (l) {
            Language.EN -> "Error: ${d.error}"
            Language.UK -> "Помилка: ${d.error}"
        }
        d.isUnified ->
            "OAuth | 5h: ${d.formatUtilization(d.unified5hUtilization)} | 7d: ${d.formatUtilization(d.unified7dUtilization)}"
        d.tokensRemaining >= 0 -> when (l) {
            Language.EN -> "Tokens: ${d.tokensRemaining}/${d.tokensLimit} | Requests: ${d.requestsRemaining}/${d.requestsLimit}"
            Language.UK -> "Токени: ${d.tokensRemaining}/${d.tokensLimit} | Запити: ${d.requestsRemaining}/${d.requestsLimit}"
        }
        else -> waitingForData
    }

    // Dialogs
    val credNotFoundTitle: String get() = when (l) { Language.EN -> "Claude Code not found"; Language.UK -> "Claude Code не знайдено" }
    fun credNotFoundMsg(path: String): String = when (l) {
        Language.EN -> "File not found:\n$path\n\nInstall Claude Code: https://claude.ai/download"
        Language.UK -> "Файл не знайдено:\n$path\n\nВстановіть Claude Code: https://claude.ai/download"
    }
    val tokenNotFound: String get() = when (l) { Language.EN -> "Token not found in credentials.json"; Language.UK -> "Токен не знайдено у credentials.json" }
    val errorTitle: String get() = when (l) { Language.EN -> "Error"; Language.UK -> "Помилка" }
    val tokenPasted: String get() = when (l) { Language.EN -> "OAuth token loaded. Click Apply to save."; Language.UK -> "OAuth-токен завантажено. Натисніть Apply для збереження." }
    val settingsCleared: String get() = when (l) { Language.EN -> "API key and settings cleared."; Language.UK -> "API-ключ та налаштування очищено." }
    val debugCopied: String get() = when (l) { Language.EN -> "Debug info copied to clipboard."; Language.UK -> "Debug-інфо скопійовано в буфер обміну." }
}
