package com.claudemonitor.settings

import com.claudemonitor.model.TokenUsageData

enum class Language(val displayName: String) {
    EN("English"),
    UK("Українська"),
    DE("Deutsch");
    override fun toString() = displayName
}

object S {
    private val l get() = ClaudeSettings.getInstance().language

    // Tooltip — time
    fun resetsIn(hours: Long, minutes: Long): String {
        val days = hours / 24
        val remainHours = hours % 24
        return when (l) {
            Language.EN -> when {
                days > 0 -> "Resets in ${days}d ${remainHours}h"
                hours > 0 -> "Resets in ${hours}h ${minutes}m"
                else -> "Resets in ${minutes}m"
            }
            Language.UK -> when {
                days > 0 -> "Оновлення за ${days}д ${remainHours}г"
                hours > 0 -> "Оновлення за ${hours}г ${minutes}хв"
                else -> "Оновлення за ${minutes}хв"
            }
            Language.DE -> when {
                days > 0 -> "Setzt zurück in ${days}T ${remainHours}h"
                hours > 0 -> "Setzt zurück in ${hours}h ${minutes}m"
                else -> "Setzt zurück in ${minutes}m"
            }
        }
    }
    val soon: String get() = when (l) { Language.EN -> "soon"; Language.UK -> "незабаром"; Language.DE -> "bald" }

    // Tooltip — labels
    val waitingForData: String get() = when (l) {
        Language.EN -> "Waiting for data..."
        Language.UK -> "Очікування даних..."
        Language.DE -> "Warte auf Daten..."
    }
    val percentUsed: String get() = when (l) {
        Language.EN -> "% used"
        Language.UK -> "% вик."
        Language.DE -> "% genutzt"
    }
    val session5h: String get() = when (l) {
        Language.EN -> "5h Session"
        Language.UK -> "5г Сесія"
        Language.DE -> "5h Sitzung"
    }
    val weekly7d: String get() = when (l) {
        Language.EN -> "7d Weekly"
        Language.UK -> "7д Тиждень"
        Language.DE -> "7d Woche"
    }
    val tokens: String get() = when (l) {
        Language.EN -> "Tokens"
        Language.UK -> "Токени"
        Language.DE -> "Token"
    }
    val requests: String get() = when (l) {
        Language.EN -> "Requests"
        Language.UK -> "Запити"
        Language.DE -> "Anfragen"
    }

    // Settings — section titles
    val authSection: String get() = when (l) {
        Language.EN -> "Authentication"
        Language.UK -> "Автентифікація"
        Language.DE -> "Authentifizierung"
    }
    val optionsSection: String get() = when (l) {
        Language.EN -> "Options"
        Language.UK -> "Параметри"
        Language.DE -> "Optionen"
    }
    val statusSection: String get() = when (l) {
        Language.EN -> "Status"
        Language.UK -> "Стан"
        Language.DE -> "Status"
    }

    // Settings — auth section
    val authInfo: String get() = when (l) {
        Language.EN ->
            "<html><b>Recommended: OAuth token from Claude Code (Pro)</b><br>" +
            "If Claude Code is installed, your token is already on disk. Click below to load it.<br>" +
            "Format: <code>sk-ant-oat01-...</code> - valid for ~20 days, then auto-refreshed.<br><br>" +
            "<b>Alternative: Standard API key (requires credits)</b><br>" +
            "Create a key at <b>console.anthropic.com/settings/keys</b>. " +
            "Format: <code>sk-ant-api03-...</code></html>"
        Language.UK ->
            "<html><b>Рекомендовано: OAuth-токен з Claude Code (Pro)</b><br>" +
            "Якщо Claude Code встановлено — токен вже є на диску. Натисніть нижче для завантаження.<br>" +
            "Формат: <code>sk-ant-oat01-...</code> - дійсний ~20 днів, після чого оновлюється автоматично.<br><br>" +
            "<b>Альтернатива: стандартний API-ключ (потрібні кредити)</b><br>" +
            "Створіть ключ на <b>console.anthropic.com/settings/keys</b>. " +
            "Формат: <code>sk-ant-api03-...</code></html>"
        Language.DE ->
            "<html><b>Empfohlen: OAuth-Token von Claude Code (Pro)</b><br>" +
            "Wenn Claude Code installiert ist, befindet sich Ihr Token bereits auf der Festplatte. Klicken Sie unten, um es zu laden.<br>" +
            "Format: <code>sk-ant-oat01-...</code> - gültig für ~20 Tage, dann automatisch erneuert.<br><br>" +
            "<b>Alternative: Standard-API-Schlüssel (benötigt Guthaben)</b><br>" +
            "Erstellen Sie einen Schlüssel unter <b>console.anthropic.com/settings/keys</b>. " +
            "Format: <code>sk-ant-api03-...</code></html>"
    }
    val autofillBtn: String get() = when (l) {
        Language.EN -> "⚡ Auto-fill OAuth token"
        Language.UK -> "⚡ Завантажити OAuth-токен"
        Language.DE -> "⚡ OAuth-Token automatisch einfügen"
    }
    val openConsoleBtn: String get() = when (l) {
        Language.EN -> "Open Anthropic Console"
        Language.UK -> "Відкрити Anthropic Console"
        Language.DE -> "Anthropic Console öffnen"
    }
    val tokenFieldLabel: String get() = when (l) {
        Language.EN -> "API key / OAuth token:"
        Language.UK -> "API-ключ / OAuth-токен:"
        Language.DE -> "API-Schlüssel / OAuth-Token:"
    }
    val tokenStorageNote: String get() = when (l) {
        Language.EN -> "<html><small>Stored in IDE config (~/.config/JetBrains/...) - never committed to VCS.</small></html>"
        Language.UK -> "<html><small>Зберігається в конфігурації IDE (~/.config/JetBrains/...) - не потрапляє до VCS.</small></html>"
        Language.DE -> "<html><small>Gespeichert in der IDE-Konfiguration (~/.config/JetBrains/...) - niemals ins VCS übernommen.</small></html>"
    }

    // Settings — account label
    val accountLabelField: String get() = when (l) {
        Language.EN -> "Account label:"
        Language.UK -> "Мітка акаунту:"
        Language.DE -> "Konto-Bezeichnung:"
    }
    val accountLabelHint: String get() = when (l) {
        Language.EN -> "e.g. work, personal..."
        Language.UK -> "напр. робота, особисте..."
        Language.DE -> "z.B. Arbeit, privat..."
    }

    // Settings — options section
    val refreshLabel: String get() = when (l) {
        Language.EN -> "Refresh interval:"
        Language.UK -> "Інтервал оновлення:"
        Language.DE -> "Aktualisierungsintervall:"
    }
    val refreshUnit: String get() = when (l) {
        Language.EN -> "seconds"
        Language.UK -> "секунд"
        Language.DE -> "Sekunden"
    }
    val languageLabel: String get() = when (l) {
        Language.EN -> "Language:"
        Language.UK -> "Мова:"
        Language.DE -> "Sprache:"
    }

    // Settings — status section
    val copyDebug: String get() = when (l) {
        Language.EN -> "Copy debug info"
        Language.UK -> "Скопіювати debug-інфо"
        Language.DE -> "Debug-Info kopieren"
    }
    val clearKey: String get() = when (l) {
        Language.EN -> "Clear API key"
        Language.UK -> "Очистити API-ключ"
        Language.DE -> "API-Schlüssel löschen"
    }

    fun currentStatus(d: TokenUsageData): String = when {
        d.error != null -> when (l) {
            Language.EN -> "Error: ${d.error}"
            Language.UK -> "Помилка: ${d.error}"
            Language.DE -> "Fehler: ${d.error}"
        }
        d.isUnified -> when (l) {
            Language.EN -> "OAuth | 5h: ${d.formatUtilization(d.unified5hUtilization)} | 7d: ${d.formatUtilization(d.unified7dUtilization)}"
            Language.UK -> "OAuth | 5г: ${d.formatUtilization(d.unified5hUtilization)} | 7д: ${d.formatUtilization(d.unified7dUtilization)}"
            Language.DE -> "OAuth | 5h: ${d.formatUtilization(d.unified5hUtilization)} | 7d: ${d.formatUtilization(d.unified7dUtilization)}"
        }
        d.tokensRemaining >= 0 -> when (l) {
            Language.EN -> "Tokens: ${d.tokensRemaining}/${d.tokensLimit} | Requests: ${d.requestsRemaining}/${d.requestsLimit}"
            Language.UK -> "Токени: ${d.tokensRemaining}/${d.tokensLimit} | Запити: ${d.requestsRemaining}/${d.requestsLimit}"
            Language.DE -> "Token: ${d.tokensRemaining}/${d.tokensLimit} | Anfragen: ${d.requestsRemaining}/${d.requestsLimit}"
        }
        else -> waitingForData
    }

    // Dialogs
    val credNotFoundTitle: String get() = when (l) {
        Language.EN -> "Claude Code not found"
        Language.UK -> "Claude Code не знайдено"
        Language.DE -> "Claude Code nicht gefunden"
    }
    fun credNotFoundMsg(path: String): String = when (l) {
        Language.EN -> "File not found:\n$path\n\nInstall Claude Code: https://claude.ai/download"
        Language.UK -> "Файл не знайдено:\n$path\n\nВстановіть Claude Code: https://claude.ai/download"
        Language.DE -> "Datei nicht gefunden:\n$path\n\nInstallieren Sie Claude Code: https://claude.ai/download"
    }
    val tokenNotFound: String get() = when (l) {
        Language.EN -> "Token not found in credentials.json"
        Language.UK -> "Токен не знайдено у credentials.json"
        Language.DE -> "Token nicht in credentials.json gefunden"
    }
    val errorTitle: String get() = when (l) {
        Language.EN -> "Error"
        Language.UK -> "Помилка"
        Language.DE -> "Fehler"
    }
    val tokenPasted: String get() = when (l) {
        Language.EN -> "OAuth token loaded. Click Apply to save."
        Language.UK -> "OAuth-токен завантажено. Натисніть Apply для збереження."
        Language.DE -> "OAuth-Token geladen. Klicken Sie auf Übernehmen, um zu speichern."
    }
    val settingsCleared: String get() = when (l) {
        Language.EN -> "API key and settings cleared."
        Language.UK -> "API-ключ та налаштування очищено."
        Language.DE -> "API-Schlüssel und Einstellungen gelöscht."
    }
    val debugCopied: String get() = when (l) {
        Language.EN -> "Debug info copied to clipboard."
        Language.UK -> "Debug-інфо скопійовано в буфер обміну."
        Language.DE -> "Debug-Info in die Zwischenablage kopiert."
    }

    // Settings — appearance section
    val appearanceSection: String get() = when (l) {
        Language.EN -> "Widget Appearance"
        Language.UK -> "Вигляд віджету"
        Language.DE -> "Widget-Erscheinungsbild"
    }
    val elementsLabel: String get() = when (l) {
        Language.EN -> "Elements:"
        Language.UK -> "Елементи:"
        Language.DE -> "Elemente:"
    }
    val colorLowLabel: String get() = when (l) {
        Language.EN -> "Low color:"
        Language.UK -> "Колір низького:"
        Language.DE -> "Niedrig-Farbe:"
    }
    val colorMidLabel: String get() = when (l) {
        Language.EN -> "Mid color:"
        Language.UK -> "Колір середнього:"
        Language.DE -> "Mittel-Farbe:"
    }
    val colorHighLabel: String get() = when (l) {
        Language.EN -> "High color:"
        Language.UK -> "Колір високого:"
        Language.DE -> "Hoch-Farbe:"
    }
    val colorLowShort:  String get() = when (l) { Language.EN -> "Low:";  Language.UK -> "Низьк.:"; Language.DE -> "Niedrig:" }
    val colorMidShort:  String get() = when (l) { Language.EN -> "Mid:";  Language.UK -> "Серед.:"; Language.DE -> "Mittel:"  }
    val colorHighShort: String get() = when (l) { Language.EN -> "High:"; Language.UK -> "Висок.:"; Language.DE -> "Hoch:"    }
    val colorsLabel: String get() = when (l) {
        Language.EN -> "Colors"; Language.UK -> "Кольори"; Language.DE -> "Farben"
    }
    val sizeLabel: String get() = when (l) {
        Language.EN -> "Size"; Language.UK -> "Розміри"; Language.DE -> "Größen"
    }
    val overlaysLabel: String get() = when (l) {
        Language.EN -> "Overlays"; Language.UK -> "Накладки"; Language.DE -> "Überlagerungen"
    }
    val ring5hLabel: String get() = when (l) {
        Language.EN -> "Ring (5h)"; Language.UK -> "Кільце (5г)"; Language.DE -> "Ring (5h)"
    }
    val ring7dLabel: String get() = when (l) {
        Language.EN -> "Ring (7d)"; Language.UK -> "Кільце (7д)"; Language.DE -> "Ring (7d)"
    }
    val ring5hShort: String get() = when (l) {
        Language.EN -> "5h left"; Language.UK -> "5г зал."; Language.DE -> "5h frei"
    }
    val ring7dShort: String get() = when (l) {
        Language.EN -> "7d left"; Language.UK -> "7д зал."; Language.DE -> "7d frei"
    }
    val barsLabel: String get() = when (l) {
        Language.EN -> "Bars"; Language.UK -> "Панелі"; Language.DE -> "Balken"
    }
    val barsAsRingsLabel: String get() = when (l) {
        Language.EN -> "Bars as rings"
        Language.UK -> "Панелі як кільця"
        Language.DE -> "Balken als Ringe"
    }
    val bar5hLabel: String get() = when (l) {
        Language.EN -> "5h"; Language.UK -> "5г"; Language.DE -> "5h"
    }
    val bar7dLabel: String get() = when (l) {
        Language.EN -> "7d"; Language.UK -> "7д"; Language.DE -> "7d"
    }
    val tokShort: String get() = when (l) {
        Language.EN -> "Tok"; Language.UK -> "Tok"; Language.DE -> "Tok"
    }
    val reqShort: String get() = when (l) {
        Language.EN -> "Req"; Language.UK -> "Req"; Language.DE -> "Anf"
    }

    // Feature 3 — text label in status bar
    val showTextLabel: String get() = when (l) {
        Language.EN -> "Show token text"
        Language.UK -> "Показати текст токенів"
        Language.DE -> "Token-Text anzeigen"
    }
    val showDotLabel: String get() = when (l) {
        Language.EN -> "Show ring indicator (click to refresh)"
        Language.UK -> "Показати кільце-індикатор (клік — оновити)"
        Language.DE -> "Ring-Indikator anzeigen (klicken zum Aktualisieren)"
    }
    val showPopupDotLabel: String get() = when (l) {
        Language.EN -> "Show dot in popup ring"
        Language.UK -> "Показати точку в кільці попапу"
        Language.DE -> "Punkt im Popup-Ring anzeigen"
    }

    // Feature 7 — text format options
    val textFormatPercent: String get() = when (l) {
        Language.EN -> "Percent"; Language.UK -> "Відсоток"; Language.DE -> "Prozent"
    }
    val textFormatTokens: String get() = when (l) {
        Language.EN -> "Tokens"; Language.UK -> "Токени"; Language.DE -> "Token"
    }
    val textFormatResetTime: String get() = when (l) {
        Language.EN -> "Reset time"; Language.UK -> "Час скидання"; Language.DE -> "Reset-Zeit"
    }

    // Feature 8 — configurable color thresholds
    val colorThresholdsLabel: String get() = when (l) {
        Language.EN -> "Color boundaries:"
        Language.UK -> "Межі кольорів:"
        Language.DE -> "Farbgrenzen:"
    }
    val thresholdLowMidLabel: String get() = when (l) {
        Language.EN -> "Low→Mid:"; Language.UK -> "Низьке→Середнє:"; Language.DE -> "Niedrig→Mittel:"
    }
    val thresholdMidHighLabel: String get() = when (l) {
        Language.EN -> "Mid→High:"; Language.UK -> "Середнє→Висок.:"; Language.DE -> "Mittel→Hoch:"
    }
    val thresholdUnit: String get() = when (l) {
        Language.EN -> "%"; Language.UK -> "%"; Language.DE -> "%"
    }

    // Feature 6 — separate thresholds per window
    val notifyThreshold5hLabel: String get() = when (l) {
        Language.EN -> "Alert 5h % (0 = off):"
        Language.UK -> "Поріг 5г % (0 = вимк.):"
        Language.DE -> "Alarm 5h % (0 = aus):"
    }
    val notifyThreshold7dLabel: String get() = when (l) {
        Language.EN -> "Alert 7d % (0 = off):"
        Language.UK -> "Поріг 7д % (0 = вимк.):"
        Language.DE -> "Alarm 7d % (0 = aus):"
    }

    // Feature 5 — manual refresh
    val refreshNow: String get() = when (l) {
        Language.EN -> "⟳ Refresh"; Language.UK -> "⟳ Оновити"; Language.DE -> "⟳ Aktualisieren"
    }
    val refreshNowMenuItem: String get() = when (l) {
        Language.EN -> "Refresh Now"; Language.UK -> "Оновити зараз"; Language.DE -> "Jetzt aktualisieren"
    }
    val openSettings: String get() = when (l) {
        Language.EN -> "Settings…"; Language.UK -> "Налаштування…"; Language.DE -> "Einstellungen…"
    }

    // Feature 10 — keyboard shortcut action
    val showStatsAction: String get() = when (l) {
        Language.EN -> "Show Claude Token Stats"
        Language.UK -> "Показати статистику токенів Claude"
        Language.DE -> "Claude Token-Statistik anzeigen"
    }

    // Feature 12 — startup notification
    fun startupNotifyMsg(pct: Int, window: String): String = when (l) {
        Language.EN -> "IDE started: $pct% of $window limit already used"
        Language.UK -> "IDE запущено: $pct% ліміту $window вже використано"
        Language.DE -> "IDE gestartet: $pct% des $window-Limits bereits verbraucht"
    }

    // Error messages (ClaudeApiService)
    val notInitialized: String get() = when (l) {
        Language.EN -> "Not initialized"
        Language.UK -> "Не ініціалізовано"
        Language.DE -> "Nicht initialisiert"
    }
    val noApiKey: String get() = when (l) {
        Language.EN -> "No API key"
        Language.UK -> "Немає API-ключа"
        Language.DE -> "Kein API-Schlüssel"
    }
    val networkError: String get() = when (l) {
        Language.EN -> "Network error"
        Language.UK -> "Помилка мережі"
        Language.DE -> "Netzwerkfehler"
    }

    fun notifyMsg(pct: Int, window: String): String = when (l) {
        Language.EN -> "$pct% of $window limit used"
        Language.UK -> "$pct% ліміту $window вичерпано"
        Language.DE -> "$pct% des $window-Limits verbraucht"
    }

    // Popup titles
    val popupTitleOAuth: String get() = when (l) {
        Language.EN -> "Claude.ai Pro — Usage Limits"
        Language.UK -> "Claude.ai Pro — Ліміти використання"
        Language.DE -> "Claude.ai Pro — Nutzungslimits"
    }
    val popupTitleApiKey: String get() = when (l) {
        Language.EN -> "Active Claude Pro subscription required"
        Language.UK -> "Потрібна активна підписка Claude Pro"
        Language.DE -> "Aktives Claude-Pro-Abonnement erforderlich"
    }

    // Ring stroke setting
    val ringStrokeLabel: String get() = when (l) {
        Language.EN -> "Ring stroke:"
        Language.UK -> "Товщина кільця:"
        Language.DE -> "Ringbreite:"
    }
    val indicatorStrokeLabel: String get() = when (l) {
        Language.EN -> "Indicator ring stroke:"
        Language.UK -> "Товщина кільця-індикатора:"
        Language.DE -> "Indikator-Ringbreite:"
    }
    val colorErrorLabel: String get() = when (l) {
        Language.EN -> "Error color:"
        Language.UK -> "Колір помилки:"
        Language.DE -> "Fehler-Farbe:"
    }
    val colorIdleLabel: String get() = when (l) {
        Language.EN -> "Idle color:"
        Language.UK -> "Колір очікування:"
        Language.DE -> "Warte-Farbe:"
    }

    // Chart height setting
    val chartHeightLabel: String get() = when (l) {
        Language.EN -> "Sparkline height:"
        Language.UK -> "Висота графіку:"
        Language.DE -> "Sparkline-Höhe:"
    }
    val barLengthLabel: String get() = when (l) {
        Language.EN -> "Bar length:"
        Language.UK -> "Довжина панелі:"
        Language.DE -> "Balkenlänge:"
    }
    val barThicknessLabel: String get() = when (l) {
        Language.EN -> "Bar thickness (1 bar):"
        Language.UK -> "Товщина панелі (1 панель):"
        Language.DE -> "Balkendicke (1 Balken):"
    }
    val statusTextFontSizeLabel: String get() = when (l) {
        Language.EN -> "Text size:"
        Language.UK -> "Розмір тексту:"
        Language.DE -> "Textgröße:"
    }
    val showPercentSignLabel: String get() = when (l) {
        Language.EN -> "Show %"
        Language.UK -> "Показувати %"
        Language.DE -> "% anzeigen"
    }
    val badgeTransparentLabel: String get() = when (l) {
        Language.EN -> "Transparent badge"
        Language.UK -> "Прозорий бейдж"
        Language.DE -> "Transparentes Badge"
    }
    val pixelsUnit: String get() = when (l) {
        Language.EN -> "px"; Language.UK -> "пкс"; Language.DE -> "px"
    }
    val elementSpacingLabel: String get() = when (l) {
        Language.EN -> "Element spacing:"
        Language.UK -> "Відступ між елементами:"
        Language.DE -> "Elementabstand:"
    }

    // Coffee footer in popup
    val coffeeLink: String get() = when (l) {
        Language.EN -> "☕ Buy me a coffee"
        Language.UK -> "☕ Пригости кавою"
        Language.DE -> "☕ Kauf mir einen Kaffee"
    }
    val thanksForSupport: String get() = "THANKS"

    // Donor verification (settings)
    val donorSection: String get() = when (l) {
        Language.EN -> "Supporter Verification"
        Language.UK -> "Верифікація донатора"
        Language.DE -> "Unterstützer-Verifizierung"
    }
    val donorUsernameLabel: String get() = when (l) {
        Language.EN -> "BMC username:"
        Language.UK -> "Нікнейм на BMC:"
        Language.DE -> "BMC-Benutzername:"
    }
    val donorVerifyBtn: String get() = when (l) {
        Language.EN -> "Verify donation"
        Language.UK -> "Перевірити донат"
        Language.DE -> "Spende prüfen"
    }
    val donorVerifiedBtn: String get() = when (l) {
        Language.EN -> "✓ Verified"
        Language.UK -> "✓ Підтверджено"
        Language.DE -> "✓ Verifiziert"
    }
    val donorVerifying: String get() = when (l) {
        Language.EN -> "Checking…"
        Language.UK -> "Перевірка…"
        Language.DE -> "Prüfe…"
    }
    fun donorVerifySuccess(name: String): String = when (l) {
        Language.EN -> "✓ Thank you, $name!"
        Language.UK -> "✓ Дякую, $name!"
        Language.DE -> "✓ Danke, $name!"
    }
    val donorVerifyFail: String get() = when (l) {
        Language.EN -> "Not found in supporters list"
        Language.UK -> "Не знайдено у списку донаторів"
        Language.DE -> "Nicht in Unterstützerliste gefunden"
    }
    val donorVerifyError: String get() = when (l) {
        Language.EN -> "Network error — try again"
        Language.UK -> "Помилка мережі — спробуйте ще"
        Language.DE -> "Netzwerkfehler — erneut versuchen"
    }

    // Logo animation tuning section
    val logoAnimSection: String get() = when (l) {
        Language.EN -> "Logo Animation (Tuning)"
        Language.UK -> "Анімація логотипу (налаштування)"
        Language.DE -> "Logo-Animation (Feinabstimmung)"
    }
    val logoRotSpeedLabel: String get() = when (l) {
        Language.EN -> "Rotation speed:"; Language.UK -> "Швидкість обертання:"; Language.DE -> "Rotationsgeschw.:"
    }
    val logoBreatheAmpLabel: String get() = when (l) {
        Language.EN -> "Breathe amplitude:"; Language.UK -> "Амплітуда дихання:"; Language.DE -> "Atemamplitude:"
    }
    val logoBreatheSpeedLabel: String get() = when (l) {
        Language.EN -> "Breathe speed:"; Language.UK -> "Швидкість дихання:"; Language.DE -> "Atemgeschw.:"
    }
    val logoGlitchFreqLabel: String get() = when (l) {
        Language.EN -> "Glitch freq:"; Language.UK -> "Частота глітчу:"; Language.DE -> "Glitch-Freq.:"
    }
    val logoNoiseCountLabel: String get() = when (l) {
        Language.EN -> "Noise pixels:"; Language.UK -> "Пікселі шуму:"; Language.DE -> "Rauschpixel:"
    }
    val logoParticleCountLabel: String get() = when (l) {
        Language.EN -> "Particles:"; Language.UK -> "Частинки:"; Language.DE -> "Partikel:"
    }
    val logoTrailLenLabel: String get() = when (l) {
        Language.EN -> "Trail length:"; Language.UK -> "Довжина шлейфу:"; Language.DE -> "Schweif-Länge:"
    }
    val logoOrbitSpeedLabel: String get() = when (l) {
        Language.EN -> "Orbit speed:"; Language.UK -> "Швидкість орбіти:"; Language.DE -> "Orbitgeschw.:"
    }
    val logoMarbleCountLabel: String get() = when (l) {
        Language.EN -> "Glass marbles:"; Language.UK -> "Скляні кульки:"; Language.DE -> "Glasmurmeln:"
    }
    val logoAnimResetBtn: String get() = when (l) {
        Language.EN -> "Reset to defaults"; Language.UK -> "Скинути за замовч."; Language.DE -> "Standard wiederherstellen"
    }
    val popupHideDelayLabel: String get() = when (l) {
        Language.EN -> "Popup hide delay:"
        Language.UK -> "Затримка закриття popup:"
        Language.DE -> "Popup-Verzögerung:"
    }
    val popupHideDelayUnit: String get() = when (l) {
        Language.EN -> "ms"; Language.UK -> "мс"; Language.DE -> "ms"
    }

    // Chart time interval setting
    val chartIntervalLabel: String get() = when (l) {
        Language.EN -> "Chart interval:"; Language.UK -> "Інтервал графіку:"; Language.DE -> "Diagramm-Intervall:"
    }
    val chartIntervalSession: String get() = when (l) {
        Language.EN -> "Session"; Language.UK -> "Сесія"; Language.DE -> "Sitzung"
    }
    val chartInterval10min: String get() = when (l) {
        Language.EN -> "10 min"; Language.UK -> "10 хв"; Language.DE -> "10 Min"
    }
    val chartInterval1h: String get() = when (l) {
        Language.EN -> "1 hour"; Language.UK -> "1 год"; Language.DE -> "1 Std"
    }
    val chartInterval5h: String get() = when (l) {
        Language.EN -> "5 hours"; Language.UK -> "5 год"; Language.DE -> "5 Std"
    }

    // Chart section
    val chartSection: String get() = when (l) {
        Language.EN -> "Chart"; Language.UK -> "Графік"; Language.DE -> "Diagramm"
    }
    val showChartLabel: String get() = when (l) {
        Language.EN -> "Show chart"; Language.UK -> "Показати графік"; Language.DE -> "Diagramm anzeigen"
    }
    val chartSeries5hUsage: String get() = when (l) {
        Language.EN -> "5h usage (5h_u)"; Language.UK -> "5г використання (5h_u)"; Language.DE -> "5h-Nutzung (5h_u)"
    }
    val chartSeries5hLeft: String get() = when (l) {
        Language.EN -> "5h time left (5h_l)"; Language.UK -> "5г залишок часу (5h_l)"; Language.DE -> "5h verbleibend (5h_l)"
    }
    val chartSeries7dUsage: String get() = when (l) {
        Language.EN -> "7d usage (7d_u)"; Language.UK -> "7д використання (7d_u)"; Language.DE -> "7d-Nutzung (7d_u)"
    }
    val chartSeries7dLeft: String get() = when (l) {
        Language.EN -> "7d time left (7d_l)"; Language.UK -> "7д залишок часу (7d_l)"; Language.DE -> "7d verbleibend (7d_l)"
    }

    val popupPreviewLabel: String get() = when (l) {
        Language.EN -> "Popup Preview"; Language.UK -> "Попередній перегляд popup"; Language.DE -> "Popup-Vorschau"
    }
    val widgetPreviewLabel: String get() = when (l) {
        Language.EN -> "Widget Preview"; Language.UK -> "Попередній перегляд віджета"; Language.DE -> "Widget-Vorschau"
    }
    val popupPreviewScaleLabel: String get() = when (l) {
        Language.EN -> "Scale:"; Language.UK -> "Масштаб:"; Language.DE -> "Maßstab:"
    }
    val previewExampleBadge: String get() = when (l) {
        Language.EN -> "Example"; Language.UK -> "Приклад"; Language.DE -> "Beispiel"
    }
    val previewRandomExampleBtn: String get() = when (l) {
        Language.EN -> "Random example"
        Language.UK -> "Випадковий приклад"
        Language.DE -> "Zufallsbeispiel"
    }
    val resetAllSettingsBtn: String get() = when (l) {
        Language.EN -> "Reset all to defaults"
        Language.UK -> "Скинути всі налаштування"
        Language.DE -> "Alle Einstellungen zurücksetzen"
    }
    val previewThemeDark: String get() = when (l) {
        Language.EN -> "Dark"; Language.UK -> "Темна"; Language.DE -> "Dunkel"
    }
    val previewThemeLight: String get() = when (l) {
        Language.EN -> "Light"; Language.UK -> "Світла"; Language.DE -> "Hell"
    }
    val previewDataLive: String get() = when (l) {
        Language.EN -> "Live"; Language.UK -> "Реальні"; Language.DE -> "Live"
    }
    val previewDataExample: String get() = when (l) {
        Language.EN -> "Example"; Language.UK -> "Приклад"; Language.DE -> "Beispiel"
    }

    // OAuth token expiry
    val oauthTokenExpired: String get() = when (l) {
        Language.EN -> "OAuth token expired — use ⚡ Auto-fill to refresh"
        Language.UK -> "OAuth-токен прострочено — оновіть через ⚡ Автозаповнення"
        Language.DE -> "OAuth-Token abgelaufen — ⚡ Auto-Ausfüllen zum Erneuern"
    }
    val popupOAuthExpiredError: String get() = when (l) {
        Language.EN -> "Session token expired"
        Language.UK -> "Сесійний токен прострочено"
        Language.DE -> "Sitzungstoken abgelaufen"
    }
    val popupLoginHint: String get() = when (l) {
        Language.EN -> "Run /login in Claude terminal to restore"
        Language.UK -> "Запустіть /login у терміналі Claude"
        Language.DE -> "/login im Claude-Terminal ausführen"
    }
}
