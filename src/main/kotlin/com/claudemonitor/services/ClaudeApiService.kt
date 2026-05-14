package com.claudemonitor.services

import com.claudemonitor.model.TokenUsageData
import com.claudemonitor.settings.ClaudeSettings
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
    var lastData: TokenUsageData = TokenUsageData(error = "Not initialized")
        private set

    private val listeners = mutableListOf<() -> Unit>()

    fun addListener(listener: () -> Unit) = synchronized(listeners) { listeners.add(listener) }
    fun removeListener(listener: () -> Unit) = synchronized(listeners) { listeners.remove(listener) }

    fun startPolling() {
        scheduledFuture?.cancel(false)
        val interval = ClaudeSettings.getInstance().refreshIntervalSeconds.toLong()
        scheduledFuture = scheduler.scheduleAtFixedRate(::fetch, 0L, interval, TimeUnit.SECONDS)
    }

    fun fetchNow() = scheduler.submit(::fetch)

    private fun fetch() {
        val apiKey = ClaudeSettings.getInstance().apiKey.trim()
        if (apiKey.isBlank()) {
            update(TokenUsageData(error = "No API key — click to set"))
            return
        }
        if (apiKey.startsWith("sk-ant-oat")) fetchOAuth(apiKey)
        else fetchApiKey(apiKey)
    }

    private fun fetchApiKey(apiKey: String) {
        try {
            val prefix = apiKey.take(16)

            // Discover available models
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
                    401  -> TokenUsageData(error = "Invalid API key (401)", debugInfo = "key: $prefix…")
                    403  -> TokenUsageData(error = "Forbidden (403)", debugInfo = "key: $prefix…")
                    else -> TokenUsageData(error = "HTTP ${modelsResp.statusCode()}", debugInfo = "key: $prefix… | ${modelsResp.body().take(120)}")
                })
                return
            }

            // Prefer cheapest (haiku) model; fall back to last in list (oldest)
            val availableIds = Regex(""""id"\s*:\s*"([^"]+)"""")
                .findAll(modelsResp.body()).map { it.groupValues[1] }.toList()
            val preferred = listOf("claude-3-haiku-20240307", "claude-haiku-4-5-20251001", "claude-3-5-haiku-20241022")
            val modelId = preferred.firstOrNull { it in availableIds }
                ?: availableIds.lastOrNull()
                ?: "claude-3-haiku-20240307"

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
                        debugInfo         = "API key | HTTP ${response.statusCode()} | model: $modelId | key: $prefix… | models: ${availableIds.take(3)}"
                    )
                    400  -> {
                        val body = response.body()
                        val msg = if ("credit balance" in body) "No credits — top up at console.anthropic.com"
                                  else "HTTP 400"
                        TokenUsageData(error = msg, debugInfo = "model: $modelId | key: $prefix… | ${body.take(150)}")
                    }
                    401  -> TokenUsageData(error = "Invalid API key (401)", debugInfo = "key: $prefix…")
                    403  -> TokenUsageData(error = "Forbidden (403)", debugInfo = "key: $prefix…")
                    else -> TokenUsageData(error = "HTTP ${response.statusCode()}", debugInfo = "model: $modelId | key: $prefix… | ${response.body().take(150)}")
                }
            )
        } catch (e: Exception) {
            update(TokenUsageData(error = (e.message ?: "Network error").take(50)))
        }
    }

    private fun fetchOAuth(apiKey: String) {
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
            update(
                when (response.statusCode()) {
                    200, 429 -> TokenUsageData(
                        unifiedStatus        = str("anthropic-ratelimit-unified-status"),
                        unified5hUtilization = u5h,
                        unified7dUtilization = u7d,
                        unified5hReset       = lng("anthropic-ratelimit-unified-5h-reset"),
                        unified7dReset       = lng("anthropic-ratelimit-unified-7d-reset"),
                        debugInfo            = "OAuth mode | HTTP ${response.statusCode()} | 5h=$u5h 7d=$u7d | key: $prefix…"
                    )
                    401  -> TokenUsageData(error = "OAuth token expired (401)", debugInfo = "key: $prefix…")
                    403  -> TokenUsageData(error = "Forbidden (403)", debugInfo = "key: $prefix…")
                    else -> TokenUsageData(error = "HTTP ${response.statusCode()}", debugInfo = "key: $prefix…")
                }
            )
        } catch (e: Exception) {
            update(TokenUsageData(error = (e.message ?: "Network error").take(50)))
        }
    }

    private fun update(data: TokenUsageData) {
        lastData = data
        val snapshot = synchronized(listeners) { listeners.toList() }
        snapshot.forEach { it() }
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
