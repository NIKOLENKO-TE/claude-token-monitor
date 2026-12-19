package com.claudemonitor.services

import com.claudemonitor.model.TokenUsageData
import com.claudemonitor.settings.ClaudeSettings
import com.claudemonitor.settings.S
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

data class HistoryPoint(val timestamp: Long, val util5h: Float, val util7d: Float, val reset5h: Float = 0f, val reset7d: Float = 0f)

@Service(Service.Level.APP)
class ClaudeApiService : Disposable {

    private val httpClient: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build()

    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "ClaudeTokenMonitor").also { it.isDaemon = true }
    }
    private var scheduledFuture: ScheduledFuture<*>? = null

    @Volatile
    var lastData: TokenUsageData = TokenUsageData(error = S.notInitialized)
        private set

    @Volatile
    var isFetching: Boolean = false
        private set

    @Volatile private var cachedModelId: String? = null
    @Volatile private var cachedModelList: List<String> = emptyList()
    @Volatile private var modelCacheExpiry: Long = 0L

    private val _history = ArrayDeque<HistoryPoint>()
    val history: List<HistoryPoint> get() = synchronized(_history) { _history.toList() }

    private var notified5h = false
    private var notified7d = false
    @Volatile private var isFirstFetch = true
    private var historyLoaded = false

    private val listeners = mutableListOf<() -> Unit>()

    fun addListener(listener: () -> Unit) = synchronized(listeners) { listeners.add(listener) }
    fun removeListener(listener: () -> Unit) = synchronized(listeners) { listeners.remove(listener) }

    /** Called (off the EDT) when a poll starts, so idle animations can wake up for it. */
    private val fetchStartListeners = mutableListOf<() -> Unit>()
    fun addFetchStartListener(listener: () -> Unit) = synchronized(fetchStartListeners) { fetchStartListeners.add(listener) }
    fun removeFetchStartListener(listener: () -> Unit) = synchronized(fetchStartListeners) { fetchStartListeners.remove(listener) }

    /** Notifies listeners on the EDT (e.g. open popups repainting after settings preview changes). */
    fun notifyListeners() {
        val snapshot = synchronized(listeners) { listeners.toList() }
        javax.swing.SwingUtilities.invokeLater { snapshot.forEach { it() } }
    }

    fun startPolling() {
        scheduledFuture?.cancel(false)
        if (!historyLoaded) {
            historyLoaded = true
            loadHistory()
        }
        val interval = ClaudeSettings.getInstance().refreshIntervalSeconds.toLong()
        scheduledFuture = scheduler.scheduleAtFixedRate(::fetch, 0L, interval, TimeUnit.SECONDS)
    }

    fun fetchNow() = scheduler.submit(::fetch)

    private fun fetch() {
        isFetching = true
        synchronized(fetchStartListeners) { fetchStartListeners.toList() }.forEach { it() }
        val apiKey = ClaudeSettings.getInstance().apiKey.trim()
        if (apiKey.isBlank()) {
            update(TokenUsageData(error = S.noApiKey))
            return
        }
        if (apiKey.startsWith("sk-ant-oat")) fetchOAuth(apiKey)
        else fetchApiKey(apiKey)
    }

    private fun fetchApiKey(apiKey: String) {
        try {
            val prefix = apiKey.take(16)

            // Resolve model id — re-discover at most once per hour
            val now = System.currentTimeMillis()
            val modelId: String
            if (cachedModelId != null && now < modelCacheExpiry) {
                modelId = cachedModelId!!
            } else {
                val modelsReq = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.anthropic.com/v1/models"))
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
                    .GET()
                    .timeout(Duration.ofSeconds(15))
                    .build()
                val modelsResp = httpClient.send(modelsReq, HttpResponse.BodyHandlers.ofString())
                if (modelsResp.statusCode() != 200) {
                    update(when (modelsResp.statusCode()) {
                        401  -> TokenUsageData(error = "Invalid API key (401)", connectionType = "API Key", debugInfo = "key: $prefix…")
                        403  -> TokenUsageData(error = "Forbidden (403)", connectionType = "API Key", debugInfo = "key: $prefix…")
                        else -> TokenUsageData(error = "HTTP ${modelsResp.statusCode()}", connectionType = "API Key", debugInfo = "key: $prefix… | ${modelsResp.body().take(120)}")
                    })
                    return
                }
                val availableIds = Regex(""""id"\s*:\s*"([^"]+)"""")
                    .findAll(modelsResp.body()).map { it.groupValues[1] }.toList()
                val preferred = listOf("claude-3-haiku-20240307", "claude-haiku-4-5-20251001", "claude-3-5-haiku-20241022")
                modelId = preferred.firstOrNull { it in availableIds }
                    ?: availableIds.lastOrNull()
                    ?: "claude-3-haiku-20240307"
                cachedModelId = modelId
                cachedModelList = availableIds
                modelCacheExpiry = now + 3_600_000L
            }

            // Send minimal message to get rate-limit headers
            val body = """{"model":"$modelId","max_tokens":1,"messages":[{"role":"user","content":"hi"}]}"""
            val request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.anthropic.com/v1/messages"))
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .timeout(Duration.ofSeconds(15))
                .build()

            val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
            val h = response.headers()

            fun header(name: String): Long =
                h.firstValue(name).map { it.toLongOrNull() ?: -1L }.orElse(-1L)

            update(
                when (response.statusCode()) {
                    200, 429 -> TokenUsageData(
                        tokensRemaining   = header("anthropic-ratelimit-tokens-remaining"),
                        tokensLimit       = header("anthropic-ratelimit-tokens-limit"),
                        requestsRemaining = header("anthropic-ratelimit-requests-remaining"),
                        requestsLimit     = header("anthropic-ratelimit-requests-limit"),
                        tokensReset       = h.firstValue("anthropic-ratelimit-tokens-reset").orElse(""),
                        modelId           = modelId,
                        connectionType    = "API Key",
                        debugInfo         = "API key | HTTP ${response.statusCode()} | model: $modelId | key: $prefix… | models: ${cachedModelList.take(3)}"
                    )
                    400  -> {
                        val respBody = response.body()
                        val msg = if ("credit balance" in respBody) "No credits — top up at console.anthropic.com"
                                  else "HTTP 400"
                        TokenUsageData(error = msg, modelId = modelId, connectionType = "API Key", debugInfo = "model: $modelId | key: $prefix… | ${respBody.take(150)}")
                    }
                    401  -> TokenUsageData(error = "Invalid API key (401)", connectionType = "API Key", debugInfo = "key: $prefix…")
                    403  -> TokenUsageData(error = "Forbidden (403)", connectionType = "API Key", debugInfo = "key: $prefix…")
                    else -> TokenUsageData(error = "HTTP ${response.statusCode()}", modelId = modelId, connectionType = "API Key", debugInfo = "model: $modelId | key: $prefix… | ${response.body().take(150)}")
                }
            )
        } catch (e: Exception) {
            update(TokenUsageData(error = (e.message ?: S.networkError).take(50)))
        }
    }

    private fun fetchOAuth(apiKey: String, isRetry: Boolean = false) {
        try {
            val body = """{"model":"claude-haiku-4-5-20251001","max_tokens":1,"messages":[{"role":"user","content":"hi"}]}"""
            val request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.anthropic.com/v1/messages"))
                .header("Authorization", "Bearer $apiKey")
                .header("anthropic-version", "2023-06-01")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .timeout(Duration.ofSeconds(15))
                .build()

            val response = httpClient.send(request, HttpResponse.BodyHandlers.discarding())
            val h = response.headers()

            fun str(name: String): String = h.firstValue(name).orElse("")
            fun dbl(name: String): Double = h.firstValue(name).map { it.toDoubleOrNull() ?: -1.0 }.orElse(-1.0)
            fun lng(name: String): Long = h.firstValue(name).map { it.toLongOrNull() ?: -1L }.orElse(-1L)

            val prefix = apiKey.take(16)
            val u5h = dbl("anthropic-ratelimit-unified-5h-utilization")
            val u7d = dbl("anthropic-ratelimit-unified-7d-utilization")
            when (response.statusCode()) {
                200, 429 -> update(TokenUsageData(
                    unifiedStatus        = str("anthropic-ratelimit-unified-status"),
                    unified5hUtilization = u5h,
                    unified7dUtilization = u7d,
                    unified5hReset       = lng("anthropic-ratelimit-unified-5h-reset"),
                    unified7dReset       = lng("anthropic-ratelimit-unified-7d-reset"),
                    modelId              = "claude-haiku-4-5-20251001",
                    connectionType       = "Claude.ai Pro",
                    debugInfo            = "OAuth mode | HTTP ${response.statusCode()} | 5h=$u5h 7d=$u7d | key: $prefix…"
                ))
                401 -> {
                    if (!isRetry) {
                        val newToken = tryRefreshOAuthToken(apiKey)
                        if (newToken != null) {
                            ClaudeSettings.getInstance().apiKey = newToken
                            fetchOAuth(newToken, isRetry = true)
                            return
                        }
                    }
                    update(TokenUsageData(error = S.oauthTokenExpired, connectionType = "Claude.ai Pro", debugInfo = "key: $prefix…"))
                }
                403  -> update(TokenUsageData(error = "Forbidden (403)", connectionType = "Claude.ai Pro", debugInfo = "key: $prefix…"))
                else -> update(TokenUsageData(error = "HTTP ${response.statusCode()}", connectionType = "Claude.ai Pro", debugInfo = "key: $prefix…"))
            }
        } catch (e: Exception) {
            update(TokenUsageData(error = (e.message ?: S.networkError).take(50)))
        }
    }

    private fun tryRefreshOAuthToken(currentToken: String): String? = try {
        val token = ClaudeCliCredentials.accessToken()
        if (token.isNullOrBlank() || token == currentToken) null else token
    } catch (_: Exception) { null }

    private fun update(data: TokenUsageData) {
        isFetching = false
        lastData = data
        trackHistory(data)
        val wasFirst = isFirstFetch
        isFirstFetch = false
        if (wasFirst) checkStartupThresholds(data)
        checkThresholds(data)
        val snapshot = synchronized(listeners) { listeners.toList() }
        snapshot.forEach { it() }
    }

    private fun trackHistory(data: TokenUsageData) {
        if (data.error != null) return
        val u5h: Float
        val u7d: Float
        val r5h: Float
        val r7d: Float
        val nowSec = System.currentTimeMillis() / 1000L
        when {
            data.isUnified -> {
                u5h = data.unified5hUtilization.toFloat().coerceIn(0f, 1f)
                u7d = data.unified7dUtilization.toFloat().coerceIn(0f, 1f)
                r5h = if (data.unified5hReset > 0) ((data.unified5hReset - nowSec) / 18000f).coerceIn(0f, 1f) else 0f
                r7d = if (data.unified7dReset > 0) ((data.unified7dReset - nowSec) / 604800f).coerceIn(0f, 1f) else 0f
            }
            data.tokensRemaining >= 0 && data.tokensLimit > 0 -> {
                u5h = (1f - data.tokensRemaining.toFloat() / data.tokensLimit).coerceIn(0f, 1f)
                u7d = 0f
                r5h = 0f
                r7d = 0f
            }
            else -> return
        }
        synchronized(_history) {
            _history.addLast(HistoryPoint(System.currentTimeMillis(), u5h, u7d, r5h, r7d))
            while (_history.size > 30) _history.removeFirst()
        }
        saveHistory()
    }

    private fun loadHistory() {
        val raw = ClaudeSettings.getInstance().historyData
        if (raw.isBlank()) return
        synchronized(_history) {
            _history.clear()
            raw.split("|").forEach { part ->
                val tokens = part.split(",")
                if (tokens.size >= 3) {
                    val ts  = tokens[0].toLongOrNull() ?: return@forEach
                    val u5h = tokens[1].toFloatOrNull() ?: return@forEach
                    val u7d = tokens[2].toFloatOrNull() ?: return@forEach
                    val r5h = tokens.getOrNull(3)?.toFloatOrNull() ?: 0f
                    val r7d = tokens.getOrNull(4)?.toFloatOrNull() ?: 0f
                    _history.addLast(HistoryPoint(ts, u5h, u7d, r5h, r7d))
                }
            }
            while (_history.size > 30) _history.removeFirst()
        }
    }

    private fun saveHistory() {
        val encoded = synchronized(_history) {
            _history.joinToString("|") { "${it.timestamp},${it.util5h},${it.util7d},${it.reset5h},${it.reset7d}" }
        }
        ClaudeSettings.getInstance().historyData = encoded
    }

    private fun checkThresholds(data: TokenUsageData) {
        // A failed poll says nothing about usage: keep the "already notified" marks,
        // otherwise every network hiccup would repeat the same warning.
        if (data.error != null) return
        val s = ClaudeSettings.getInstance()

        val thr5h = if (data.isUnified) s.notifyThreshold5h else s.notifyThreshold5h.takeIf { it > 0 } ?: s.notifyThreshold
        if (thr5h > 0) {
            val u5h = when {
                data.isUnified -> data.unified5hUtilization.toFloat()
                data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                    1f - data.tokensRemaining.toFloat() / data.tokensLimit
                else -> -1f
            }
            if (u5h in 0f..1f) {
                if (u5h >= thr5h / 100f && !notified5h) { notified5h = true; fireNotification(u5h, "5h") }
                else if (u5h < thr5h / 100f) notified5h = false
            }
        }

        val thr7d = s.notifyThreshold7d
        if (thr7d > 0 && data.isUnified) {
            val u7d = data.unified7dUtilization.toFloat()
            if (u7d in 0f..1f) {
                if (u7d >= thr7d / 100f && !notified7d) { notified7d = true; fireNotification(u7d, "7d") }
                else if (u7d < thr7d / 100f) notified7d = false
            }
        }
    }

    private fun checkStartupThresholds(data: TokenUsageData) {
        if (data.error != null) return
        val s = ClaudeSettings.getInstance()

        val thr5h = if (data.isUnified) s.notifyThreshold5h else s.notifyThreshold5h.takeIf { it > 0 } ?: s.notifyThreshold
        if (thr5h > 0) {
            val u5h = when {
                data.isUnified -> data.unified5hUtilization.toFloat()
                data.tokensRemaining >= 0 && data.tokensLimit > 0 ->
                    1f - data.tokensRemaining.toFloat() / data.tokensLimit
                else -> -1f
            }
            if (u5h in 0f..1f && u5h >= thr5h / 100f) {
                notified5h = true  // checkThresholds runs right after this and must not warn twice
                fireNotification(u5h, "5h", startup = true)
            }
        }

        if (data.isUnified) {
            val thr7d = s.notifyThreshold7d
            if (thr7d > 0) {
                val u7d = data.unified7dUtilization.toFloat()
                if (u7d in 0f..1f && u7d >= thr7d / 100f) {
                    notified7d = true
                    fireNotification(u7d, "7d", startup = true)
                }
            }
        }
    }

    private fun fireNotification(util: Float, window: String, startup: Boolean = false) {
        val msg = if (startup) S.startupNotifyMsg((util * 100).toInt(), window)
                  else S.notifyMsg((util * 100).toInt(), window)
        ApplicationManager.getApplication().invokeLater {
            NotificationGroupManager.getInstance()
                .getNotificationGroup("Claude Token Monitor")
                ?.createNotification("Claude Token Monitor", msg, NotificationType.WARNING)
                ?.notify(null)
        }
    }

    override fun dispose() {
        scheduledFuture?.cancel(false)
        scheduler.shutdown()
    }

    companion object {
        fun getInstance(): ClaudeApiService =
            ApplicationManager.getApplication().getService(ClaudeApiService::class.java)
    }
}
