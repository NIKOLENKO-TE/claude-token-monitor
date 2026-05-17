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

Zero-dependency IntelliJ Platform plugin (Kotlin, JVM 17) that displays Claude API rate-limit usage in the IDE status bar.

### Two auth modes drive all conditional logic

- **API key** (`sk-ant-api03-*`): `GET /v1/models` (result cached 1h, parsed via regex to select cheapest Haiku) → `POST /v1/messages` → reads headers `anthropic-ratelimit-tokens-remaining/limit/requests-remaining/requests-limit/tokens-reset`
- **OAuth** (`sk-ant-oat01-*`): `POST /v1/messages` with Bearer token → reads `anthropic-ratelimit-unified-5h-utilization`, `unified-7d-utilization`, `unified-5h-reset`, `unified-7d-reset`, `unified-status`. On 401 auto-refreshes token from `~/.claude/.credentials.json` via regex, retries once. `data.isUnified = true` flags OAuth mode throughout the codebase.

### Data flow

```
ClaudeStatusBarWidgetFactory.install()
  → ClaudeApiService.startPolling()          (APP-level singleton)
  → ScheduledExecutorService (daemon thread "ClaudeTokenMonitor")
  → fetch() every N seconds (default 30)
  → HTTP → parse headers → TokenUsageData
  → trackHistory()   max 30 HistoryPoints, serialized to settings as
                     pipe-delimited CSV "timestamp,util5h,util7d|..."
  → checkThresholds() fires balloon notification once per threshold crossing
                      (notified5h / notified7d flags reset when usage drops)
  → notify DataUpdateListeners → SwingUtilities.invokeLater → widget repaint
```

### Key source files (all in `src/main/kotlin/com/claudemonitor/`)

| File | Role |
|------|------|
| `services/ClaudeApiService.kt` | Polling engine, HTTP, OAuth refresh, history, threshold alerts |
| `model/TokenUsageData.kt` | Data class; `isUnified` bool gates all API-key vs OAuth branching |
| `settings/ClaudeSettings.kt` | Persistent app-level config (`claude-token-monitor.xml`) |
| `settings/ClaudeSettingsConfigurable.kt` | Settings UI (5 sections, live preview) |
| `statusbar/ClaudeStatusBarWidget.kt` | Per-project widget: sizing, paint, click/hover handling |
| `statusbar/WidgetRenderer.kt` | Stateless drawing primitives shared by widget and settings preview |
| `statusbar/ClaudeToolTip.kt` | Hover popup: animated rings/bars, sparkline chart |
| `settings/Lang.kt` | All UI strings via `S.<property>`, 3 languages (EN, UK, DE) |

### Widget rendering

`ClaudeStatusBarWidget` owns a `ClaudeStatusPanel` (custom JPanel). Width is computed from visible elements: dot indicator (~18 px), each ring (~26 px), bars (`barLength` px), status text (~40 px). Elements are rendered in the order stored in `ClaudeSettings.elementOrder` (comma-delimited string, e.g. `"ring5h,bars,ring7d"`).

`WidgetRenderer` is a stateless object with shared draw primitives:
- `drawRing()` — circular arc with semi-transparent background track
- `drawBar()` — horizontal rounded-rect bar with gradient fill
- `utilizationColor()` — interpolates Low→Mid→High color based on `thresholdLowMid` / `thresholdMidHigh` settings (defaults 80% / 95%)
- `ring5hFill()` / `bar5hFill()` etc. — normalise either token counts or OAuth utilization to 0–1

**Bars-as-rings mode** (`barsAsRings = true`): the same fill values are rendered as circular arcs instead of linear bars. This changes both the widget layout and the popup layout significantly.

### Popup (ClaudeToolTip.kt)

`ClaudePopupContent` → `ContentPanel` (custom JPanel, full manual paint). Opens on hover (3 s auto-hide timer) or via `ClaudeShowPopupAction` (Alt+Shift+C).

`getPreferredSize()` delegates to `computeContentHeight()` which mirrors the `paintComponent` y-tracking logic exactly — always keep these two in sync when adding content rows.

Paint branches by `(isUnified × barsAsRings)`:
1. OAuth + barsAsRings → `drawFourRingRow` (4 × 60 px rings)
2. OAuth + bars → `drawSection` × 2 + side rings at margins
3. API key + barsAsRings → `drawRingRow` (2 × 80 px rings)
4. API key + bars → `drawSection` × 2 + side rings at margins

Sparkline appended when `history.size >= 3` (up to 2 lines for OAuth, 1 for API key).

### Settings

Application-scoped (`claude-token-monitor.xml` in IDE config dir). Access via `ClaudeSettings.getInstance()`.

Notable non-obvious fields:
- `elementOrder` — comma string controlling widget render order and the reorderable list in settings UI
- `historyData` — pipe-delimited CSV of up to 30 `timestamp,util5h,util7d` points
- `notifyThreshold5h` / `notifyThreshold7d` — 0 disables alert; legacy field `notifyThreshold` migrated on load
- Color fields (`colorLow/Mid/High/Error/Idle`) stored as RGB int without alpha

`WidgetPreviewPanel` in settings renders a live preview with demo fills (0.42 / 0.87 / 0.97) to show all three color zones.

## Localization

All user-visible strings live in `Lang.kt` as properties on object `S`. When adding any UI text, add it to all three language branches (EN, UK, DE). The active language is read from `ClaudeSettings.getInstance().language` at access time — no caching.

## Plugin entry points (`plugin.xml`)

- `ClaudeSettings` — `applicationService` (persistent state)
- `ClaudeStatusBarWidgetFactory` — `statusBarWidgetFactory` (one widget per project)
- `ClaudeSettingsConfigurable` — `applicationConfigurable` under Tools menu
- `ClaudePluginCleanupListener` — `DynamicPluginListener` (clears API key on uninstall, not on update)
- `ClaudeShowPopupAction` — keyboard action Alt+Shift+C to show popup

## Versioning

Version is `1.0.<N>` where `N` is auto-incremented in `buildnumber.properties` only when `buildPlugin` is run. Do not manually edit `buildnumber.properties`.
