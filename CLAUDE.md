# claude-token-monitor

JetBrains IDE plugin that shows Claude API rate-limit usage (tokens/requests remaining) in the status bar.

## Architecture

- `ClaudeApiService` — polls `GET https://api.anthropic.com/v1/models`, reads rate-limit headers, notifies listeners
- `ClaudeSettings` — persists `apiKey` and `refreshIntervalSeconds` via IntelliJ's PersistentStateComponent
- `ClaudeStatusBarWidgetFactory` — renders the status bar widget

## Getting the API key

### Option 1: Anthropic Console (recommended)

Create a standard API key at https://console.anthropic.com/settings/keys
Format: `sk-ant-api03-...`
Used with header: `x-api-key: <key>`

### Option 2: Extract OAuth token from Claude Code credentials

Claude Code stores an OAuth access token locally:

```
C:\Users\<username>\.claude\.credentials.json
```

Structure:
```json
{
  "claudeAiOauth": {
    "accessToken": "sk-ant-oat01-...",
    "refreshToken": "sk-ant-ort01-...",
    "expiresAt": 1234567890000
  }
}
```

**Important differences:**
- OAuth tokens (`sk-ant-oat01-`) expire (see `expiresAt` — Unix ms timestamp)
- Standard API keys (`sk-ant-api03-`) do not expire until revoked
- The plugin currently sends `x-api-key` header — OAuth tokens may need `Authorization: Bearer` instead

#### PowerShell command to extract the current access token

```powershell
(Get-Content "$env:USERPROFILE\.claude\.credentials.json" | ConvertFrom-Json).claudeAiOauth.accessToken
```

#### Check token expiry

```powershell
$creds = Get-Content "$env:USERPROFILE\.claude\.credentials.json" | ConvertFrom-Json
$exp = [DateTimeOffset]::FromUnixTimeMilliseconds($creds.claudeAiOauth.expiresAt)
Write-Host "Token expires: $($exp.LocalDateTime)"
```

#### One-liner: show token and expiry

```powershell
$c = (Get-Content "$env:USERPROFILE\.claude\.credentials.json" | ConvertFrom-Json).claudeAiOauth; Write-Host "Token: $($c.accessToken)`nExpires: $([DateTimeOffset]::FromUnixTimeMilliseconds($c.expiresAt).LocalDateTime)"
```

## Build & run

```bash
./gradlew runIde       # launch sandbox IDE with plugin loaded
./gradlew buildPlugin  # produce distributable ZIP
```

## Settings

Plugin settings: **Settings → Tools → Claude Token Monitor**
- **API Key** — paste key here (stored in `claude-token-monitor.xml` in IDE config dir)
- **Refresh interval** — polling interval in seconds (default: 60)
