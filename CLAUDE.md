# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Install

```bash
./gradlew buildPlugin        # Build plugin ZIP (auto-increments build number in buildnumber.properties)
./gradlew clean              # Clean build artifacts
```

Output ZIP is in `build/distributions/`. Install via `Settings → Plugins → Install Plugin from Disk...`.

There are no unit tests and no lint commands. The build target is IntelliJ IDEA Community 2024.1.7+ (since build `241`, no upper bound).

## Architecture

This is a zero-dependency IntelliJ Platform plugin (Kotlin, JVM 17) that displays Claude API rate-limit usage in the IDE status bar.

**Two auth modes drive all conditional logic:**
- **API key** (`sk-ant-api03-*`): polls `/v1/models` (cached 1h) to pick cheapest Haiku model, then `POST /v1/messages` and reads response headers (`anthropic-ratelimit-tokens-remaining`, etc.)
- **OAuth** (`sk-ant-oat01-*`): sends a Bearer token request to `/v1/messages` and reads unified headers (`anthropic-ratelimit-unified-5h-utilization`, etc.); refreshes from `~/.claude/.credentials.json` on 401

**Data flow:**

```
Widget install → ClaudeApiService.startPolling()
    → ScheduledExecutorService fires every N seconds
    → fetch() → HTTP request → parse headers → TokenUsageData
    → trackHistory() (max 30 points, persisted in settings)
    → checkThresholds() (notifications, once per crossing)
    → notify all DataUpdateListener (widget repaint, settings status label)
```

**Key source files** (all in `src/main/kotlin/com/claudemonitor/`):

| File | Role |
|------|------|
| `services/ClaudeApiService.kt` | Polling engine, HTTP, OAuth refresh, history, threshold alerts |
| `model/TokenUsageData.kt` | Data class for all parsed API header values |
| `settings/ClaudeSettings.kt` | Persistent app-level config (`claude-token-monitor.xml`) |
| `settings/ClaudeSettingsConfigurable.kt` | Settings UI (5 sections, live preview, validation) |
| `statusbar/ClaudeStatusBarWidget.kt` | Per-project widget: custom rendering, click handling |
| `statusbar/ClaudeToolTip.kt` | Hover popup with sparkline chart and animated progress bars |
| `settings/Lang.kt` | All UI strings, 3 languages (EN, UK, DE), via `S.<property>` |

**Settings** are application-scoped (shared across projects), persisted as `claude-token-monitor.xml` in the IDE config directory. Access via `ClaudeSettings.getInstance()`.

**Widget appearance** is fully configurable: rings, bars, text overlays, element order (reorderable list), and three color thresholds (`colorLow/Mid/High`). The `WidgetPreviewPanel` in settings renders a live preview using demo fill values.

## Localization

All user-visible strings live in `Lang.kt` as properties on object `S`. When adding any UI text, add it to all three language branches (EN, UK, DE). The active language is read from `ClaudeSettings.getInstance().language` at access time—no caching.

## Plugin entry points (`plugin.xml`)

- `ClaudeSettings` — `applicationService` (persistent state)
- `ClaudeStatusBarWidgetFactory` — `statusBarWidgetFactory` (one widget per project)
- `ClaudeSettingsConfigurable` — `applicationConfigurable` under Tools menu
- `ClaudePluginCleanupListener` — `DynamicPluginListener` (clears API key on uninstall, not update)
- `ClaudeShowPopupAction` — keyboard action to show the hover popup

## Versioning

Version is `1.0.<N>` where `N` is auto-incremented in `buildnumber.properties` only when `buildPlugin` is run. Do not manually edit `buildnumber.properties`.
