# AGENTS.md — AI assistant context (keep current)

> **Maintenance rule (mandatory):** After any meaningful code or UX change in this repo, update **this file** in the same session. Stale context is worse than none. This file is the single architecture + operations reference (`CLAUDE.md` was removed).

---

## What this project is

**Claude Token Monitor** — IntelliJ Platform plugin (Kotlin, JVM 17, zero extra deps). Shows Claude API / Claude Pro rate limits in the status bar with a rich hover popup.

| Item | Value |
|------|--------|
| Package | `com.claudemonitor` |
| Plugin ID | `com.claudemonitor.claude-token-monitor` |
| IDE target | IC 2024.1.7+ (`sinceBuild` 241, no upper bound) |
| Version | `1.0.<N>` — `N` from `buildnumber.properties`, bumped only on `./gradlew buildPlugin` |
| Settings path | IDE config dir → `claude-token-monitor.xml` |
| User comms | Often Russian; code/comments/commits in English unless asked |

---

## Build & release

```bash
./gradlew buildPlugin   # ZIP → build/distributions/, increments build number
./gradlew compileKotlin # quick compile check
```

- **No unit tests**, no lint task.
- **What's New (Marketplace):** `build.gradle.kts` → `intellijPlatform.pluginConfiguration.changeNotes` → patched into shipped `plugin.xml` on build.
- **Full changelog in repo:** `plugin.xml` `<change-notes>` (overwritten by Gradle patch when building).
- Do **not** hand-edit `buildnumber.properties`.

---

## Architecture (compact)

### Auth modes

| Mode | Key prefix | Signal |
|------|------------|--------|
| OAuth / Pro | `sk-ant-oat…` | `isUnified`, `unified5h/7dUtilization`, resets |
| API key | `sk-ant-api03…` | `tokensRemaining`, `requestsRemaining`, `tokensReset` |

Polling: `ClaudeApiService` (daemon thread) → `TokenUsageData` → listeners repaint widget/popup. OAuth 401 refreshes via `ClaudeCliCredentials` (`~/.claude/.credentials.json`, or on macOS the Keychain item `Claude Code-credentials` read with `/usr/bin/security`).

### Key files

| File | Role |
|------|------|
| `services/ClaudeApiService.kt` | HTTP, history (30 pts), alerts, `notifyListeners()` |
| `model/TokenUsageData.kt` | `isUnified` gates OAuth vs API UI |
| `settings/ClaudeSettings.kt` | Persistent `State`; `apiKey` is `@Transient` in XML and lives in `PasswordSafe` (legacy XML `apiKey` read once via `legacyApiKey` and migrated) |
| `services/ClaudeCliCredentials.kt` | Claude CLI token: file or macOS Keychain |
| `settings/ClaudeSettingsConfigurable.kt` | All settings UI + previews |
| `settings/PreviewSampleData.kt` | Demo/random preview data |
| `settings/Lang.kt` | `S.*` strings EN/UK/DE |
| `statusbar/ClaudeStatusBarWidget.kt` | Status bar widget + hover popup host |
| `statusbar/ClaudeToolTip.kt` | `ClaudePopupContent` / `ContentPanel` (manual paint) |
| `statusbar/WidgetRenderer.kt` | Shared rings/bars/colors |
| `statusbar/WidgetPreviewPanel.kt` | Widget settings preview |
| `statusbar/LogoRenderer.kt` | Logo in popup header (not a separate settings preview) |

Popup fixed width: `POPUP_CONTENT_W=310`, `POPUP_NATURAL_W=338`. Widget element order: `ClaudeSettings.elementOrder` (e.g. `ring5h,bars,ring7d`).

---

## Settings UI (`ClaudeSettingsConfigurable`)

Sections: **Links** → **Authentication** → **Options** → **Appearance** → **Status**.

### Layout

- **Options row 1:** Account label (~200px) | Refresh | Language.
- **Options row 2:** Alert 5h | Alert 7d | Popup hide delay.
- **Appearance row 0:** Elements | Overlays | Logo Animation (spinners only) | **Previews**.
- **Appearance row 1:** Chart + Colors + Size column.
- Previews column `weightx=0` (no horizontal stretch).

### Settings lifecycle (critical)

1. `originalState` snapshot at open; restored on close if `!wasApplied`.
2. `updatePreview()` writes live into `ClaudeSettings` for instant feedback.
3. `isModified()` compares UI to **`originalState`**, not live settings (bug fix: otherwise OK/Apply skipped).
4. User must **OK/Apply** to persist; Cancel reverts.

### Previews

| Control | Behavior |
|---------|----------|
| **Scale 100/150/200%** | Applies to **both** popup and widget via `ScaledPreviewWrapper` |
| **Random example** | `PreviewSampleData.randomizeExample()` — forced random OAuth/API data + history; always shows Example badge |
| **Example badge** | Blue pill when `usesSampleData()` (offline API or after Random example) |
| **Dark / Light toggle** | `PreviewDisplayTheme.lightPreview` — fixed palette for settings previews only (light: `#FAFAFA` bg; live popup still follows IDE LaF) |
| **Reset all to defaults** | Top links row; `ClaudeSettings.defaultState()`; **API key preserved**; clears forced preview sample |

Rendering: child in `ScaledPreviewWrapper` + `super.paintChildren` with `Graphics2D.scale` — never `content.paint(g)` on detached panel.

Default `elementSpacing` = **2** (in `ClaudeSettings.State`).

Logo animation: tuned under **Logo Animation**; visible in **popup preview** header only (`LogoAnimPreviewPanel` under tuning removed).

---

## Popup notes (`ClaudeToolTip.kt`)

- `computeContentHeight()` must match `paintComponent()` row logic.
- ☕ **Buy me a coffee** always bottom-right (`drawCoffeeButton()`), including error/no-data paths.
- Chart when `history.size >= 3` && `showChart`.

---

## Localization

Every new UI string: `Lang.kt` → EN + UK + DE.

---

## Recent changes (keep updating)

| Topic | Change |
|-------|--------|
| Previews | Dark/Light preview toggle; `PreviewDisplayTheme`; default spacing 2 |
| Settings | **Reset all to defaults** (keeps API key); `defaultState()` |
| Previews | Shared scale popup+widget; Random example button; `PreviewSampleData.forcedData` |
| Logo UI | Removed `LogoAnimPreviewPanel` from tuning column |
| Settings | `isModified` vs `originalState`; Options single row |
| Popup | Coffee on error; example preview when offline |
| Key storage | 1.0.142: key in `PasswordSafe`, never in `claude-token-monitor.xml`; Cancel on settings page restores it to the store if changed |
| Alerts | Startup check marks `notified5h/7d`; poll errors no longer reset the marks |
| Widget anim | `animTimer` stops when idle; woken by `addFetchStartListener` / update flash |
| Cleanup | `beforePluginUnload` skips when `PluginManagerCore.isDisabled` (disable ≠ uninstall); uninstall also clears the `PasswordSafe` entry |
| Donate link | `DONATE_URL` (popup + settings), README, `plugin.xml`: `buymeacoffee.com/viewlan` (old `/nikolenkote` page is gone, 404). Worker URL unchanged |

---

## Do not

- Hand-edit `buildnumber.properties`.
- Compare `isModified()` to live settings after `updatePreview()`.
- Stretch previews to full settings width.
- Skip coffee button on popup early-return paths.
- Add UI text without triple `Lang.kt` translation.
- Put secrets into `ClaudeSettings.State` fields that serialize to XML; use `PasswordSafe`.
- Run the status bar `animTimer` permanently.
