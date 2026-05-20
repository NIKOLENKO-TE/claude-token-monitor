package com.claudemonitor.settings

import com.claudemonitor.model.TokenUsageData
import com.claudemonitor.services.ClaudeApiService
import com.claudemonitor.services.HistoryPoint
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.geom.RoundRectangle2D
import java.time.Instant
import kotlin.random.Random

/** Demo usage + history for settings previews when live API data is unavailable. */
object PreviewSampleData {

    private var forcedData: TokenUsageData? = null
    private var forcedHistory: List<HistoryPoint>? = null

    /** When true, settings previews use demo data even if the API returned live usage. */
    var previewUseExampleData: Boolean = false

    fun isLiveDataUsable(data: TokenUsageData): Boolean =
        data.error == null && (data.isUnified || data.tokensRemaining >= 0)

    fun usesSampleData(): Boolean =
        forcedData != null || previewUseExampleData

    fun dataForSettingsPreview(): TokenUsageData {
        forcedData?.let { return it }
        if (!previewUseExampleData) {
            // Live: always mirror API state, including errors (no API key, 401, etc.)
            return ClaudeApiService.getInstance().lastData
        }
        return tokenUsageForPreview(ClaudeSettings.getInstance().apiKey)
    }

    /** Non-null when settings preview should use synthetic chart history. */
    fun historyOverrideForSettingsPreview(): List<HistoryPoint>? {
        forcedHistory?.let { return it }
        if (!previewUseExampleData) return null
        return syntheticHistory()
    }

    /** Fills previews with new random example usage (shows Example badge even if API data is live). */
    fun randomizeExample() {
        val apiKey = ClaudeSettings.getInstance().apiKey
        val data = randomTokenUsage(apiKey)
        forcedData = data
        forcedHistory = coherentHistoryFor(data)
    }

    fun clearForcedExample() {
        forcedData = null
        forcedHistory = null
    }

    fun tokenUsageForPreview(apiKey: String): TokenUsageData {
        val nowSec = System.currentTimeMillis() / 1000L
        return if (apiKey.startsWith("sk-ant-api03")) {
            TokenUsageData(
                tokensRemaining = 420_000,
                tokensLimit = 1_000_000,
                requestsRemaining = 850,
                requestsLimit = 1000,
                tokensReset = Instant.now().plusSeconds(3600).toString(),
                connectionType = "API Key",
                modelId = "claude-3-5-haiku-20241022",
            )
        } else {
            TokenUsageData(
                unifiedStatus = "allowed",
                unified5hUtilization = 0.42,
                unified7dUtilization = 0.87,
                unified5hReset = nowSec + 2 * 3600,
                unified7dReset = nowSec + 5 * 24 * 3600,
                connectionType = "Claude.ai Pro",
                modelId = "claude-sonnet-4",
            )
        }
    }

    private fun randomTokenUsage(apiKey: String): TokenUsageData {
        val nowSec = System.currentTimeMillis() / 1000L
        val r = Random.Default
        return if (apiKey.startsWith("sk-ant-api03")) {
            val limit = r.nextLong(500_000, 2_000_000)
            val remaining = r.nextLong(0, limit + 1)
            val reqLimit = r.nextLong(500, 2000)
            TokenUsageData(
                tokensRemaining = remaining,
                tokensLimit = limit,
                requestsRemaining = r.nextLong(0, reqLimit + 1),
                requestsLimit = reqLimit,
                tokensReset = Instant.now().plusSeconds(r.nextLong(600, 7200)).toString(),
                connectionType = "API Key",
                modelId = "claude-3-5-haiku-20241022",
            )
        } else {
            val statuses = listOf("allowed", "allowed_warning", "rejected", "rejected_blocked")
            TokenUsageData(
                unifiedStatus = statuses[r.nextInt(statuses.size)],
                unified5hUtilization = r.nextDouble(0.08, 0.96),
                unified7dUtilization = r.nextDouble(0.15, 0.99),
                unified5hReset = nowSec + r.nextLong(600, 6 * 3600),
                unified7dReset = nowSec + r.nextLong(3600, 7 * 24 * 3600),
                connectionType = "Claude.ai Pro",
                modelId = "claude-sonnet-4",
            )
        }
    }

    /**
     * Builds chart history that ends at [terminal] snapshot.
     * 5h_u may vary (session); 7d_u drifts slowly. 5h_l / 7d_l follow fixed reset epochs (smooth countdown).
     */
    private fun coherentHistoryFor(terminal: TokenUsageData): List<HistoryPoint> {
        val now = System.currentTimeMillis()
        val nowSec = now / 1000L
        val r = Random.Default
        val n = r.nextInt(8, 13)
        val intervalMs = r.nextLong(3 * 60_000, 6 * 60_000)

        if (!terminal.isUnified) {
            val endU5h = if (terminal.tokensLimit > 0) {
                (1f - terminal.tokensRemaining.toFloat() / terminal.tokensLimit).coerceIn(0f, 1f)
            } else 0f
            val u5hSeries = session5hChartSeries(n, endU5h, r)
            return (0 until n).map { i ->
                HistoryPoint(
                    timestamp = now - (n - 1 - i) * intervalMs,
                    util5h = u5hSeries[i],
                    util7d = 0f,
                    reset5h = 0f,
                    reset7d = 0f,
                )
            }
        }

        val endU5h = terminal.unified5hUtilization.toFloat().coerceIn(0f, 1f)
        val endU7d = terminal.unified7dUtilization.toFloat().coerceIn(0f, 1f)
        val u5hSeries = session5hChartSeries(n, endU5h, r)
        val reset5hEpoch = terminal.unified5hReset
        val reset7dEpoch = terminal.unified7dReset

        // 7d usage: small drift over a short preview session (not independent random jumps)
        val spanU7d = r.nextDouble(0.02, 0.10).toFloat()
        val startU7d = (endU7d - spanU7d).coerceIn(0f, endU7d)

        return (0 until n).map { i ->
            val t = i.toFloat() / (n - 1).coerceAtLeast(1)
            val ts = now - (n - 1 - i) * intervalMs
            val u7d = startU7d + (endU7d - startU7d) * t
            HistoryPoint(
                timestamp = ts,
                util5h = u5hSeries[i],
                util7d = u7d.coerceIn(0f, 1f),
                reset5h = timeLeftFraction(reset5hEpoch, ts, WINDOW_5H_SEC),
                reset7d = timeLeftFraction(reset7dEpoch, ts, WINDOW_7D_SEC),
            )
        }
    }

    /** Remaining window fraction at [atMs]; decreases linearly with wall clock (5h_l / 7d_l). */
    private fun timeLeftFraction(resetEpochSec: Long, atMs: Long, windowSec: Long): Float {
        if (resetEpochSec <= 0 || windowSec <= 0) return 0f
        val atSec = atMs / 1000L
        return if (resetEpochSec > atSec) {
            ((resetEpochSec - atSec).toFloat() / windowSec).coerceIn(0f, 1f)
        } else 0f
    }

    private const val WINDOW_5H_SEC = 5 * 3600L
    private const val WINDOW_7D_SEC = 7 * 24 * 3600L

    /**
     * 5h session chart: low plateau (app open, quota left) → ramp (working) → upper plateau (pause/coffee).
     */
    private fun session5hChartSeries(pointCount: Int, terminal: Float, r: Random): FloatArray {
        val n = pointCount.coerceAtLeast(3)
        val end = terminal.coerceIn(0f, 1f)
        val spanTotal = r.nextDouble(0.28, 0.48).toFloat()
        val start = (end - spanTotal).coerceIn(0.06f, end - 0.10f)
        val workLevel = (end - r.nextDouble(0.02, 0.07).toFloat()).coerceIn(start + 0.12f, end)

        val plateau1End = (n * r.nextDouble(0.28, 0.40)).toInt().coerceIn(1, n - 2)
        val rampEnd = (n * r.nextDouble(0.58, 0.72)).toInt().coerceIn(plateau1End + 1, n - 1)

        val values = FloatArray(n) { i ->
            when {
                i <= plateau1End -> start + chartWiggle(r, 0.018f)
                i <= rampEnd -> {
                    val t = (i - plateau1End).toFloat() / (rampEnd - plateau1End)
                    val eased = t * t * (3f - 2f * t)
                    chartLerp(start, workLevel, eased) + chartWiggle(r, 0.012f)
                }
                else -> {
                    val t = (i - rampEnd).toFloat() / (n - 1 - rampEnd).coerceAtLeast(1)
                    chartLerp(workLevel, end, t * 0.65f) + chartWiggle(r, 0.015f)
                }
            }.coerceIn(0f, 1f)
        }
        values[n - 1] = end
        polishSession5hSeries(values, plateau1End, rampEnd)
        return values
    }

    private fun chartWiggle(r: Random, amp: Float): Float =
        r.nextDouble(-amp.toDouble(), amp.toDouble()).toFloat()

    private fun chartLerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun polishSession5hSeries(values: FloatArray, plateau1End: Int, rampEnd: Int) {
        for (i in 1..rampEnd) {
            values[i] = if (i <= plateau1End) {
                values[i].coerceAtLeast(values[i - 1] - 0.008f)
            } else {
                values[i].coerceAtLeast(values[i - 1])
            }
        }
        var peak = values[rampEnd]
        for (i in rampEnd + 1 until values.size) {
            values[i] = values[i].coerceIn(peak - 0.025f, 1f)
            peak = maxOf(peak, values[i])
        }
    }

    fun syntheticHistory(): List<HistoryPoint> {
        val now = System.currentTimeMillis()
        val nowSec = now / 1000L
        val reset5hEpoch = nowSec + 2 * 3600L
        val reset7dEpoch = nowSec + 5 * 24 * 3600L
        val intervalMs = 3L * 60 * 1000
        // idle plateau → work ramp → coffee plateau (matches default demo 0.42)
        val u5h = floatArrayOf(
            0.22f, 0.24f, 0.23f, 0.25f,
            0.30f, 0.34f, 0.38f,
            0.40f, 0.41f, 0.42f, 0.42f,
        )
        val u7d = floatArrayOf(0.72f, 0.75f, 0.78f, 0.80f, 0.82f, 0.84f, 0.85f, 0.86f, 0.87f, 0.87f)
        return u5h.indices.map { i ->
            val ts = now - (u5h.size - 1 - i) * intervalMs
            HistoryPoint(
                timestamp = ts,
                util5h = u5h[i],
                util7d = u7d[i],
                reset5h = timeLeftFraction(reset5hEpoch, ts, WINDOW_5H_SEC),
                reset7d = timeLeftFraction(reset7dEpoch, ts, WINDOW_7D_SEC),
            )
        }
    }

    fun drawExampleBadge(g2: Graphics2D, w: Int, h: Int) {
        val text = S.previewExampleBadge
        g2.font = g2.font.deriveFont(Font.BOLD, 9f)
        val fm = g2.fontMetrics
        val padX = 6
        val padY = 2
        val bw = fm.stringWidth(text) + padX * 2
        val bh = fm.height + padY * 2
        val x = (w - bw - 4).coerceAtLeast(2)
        val y = 3
        g2.color = Color(0, 0, 0, 45)
        g2.fill(RoundRectangle2D.Float(x.toFloat(), (y + 1).toFloat(), bw.toFloat(), bh.toFloat(), 6f, 6f))
        g2.color = Color(0x3B, 0x82, 0xF6, 210)
        g2.fill(RoundRectangle2D.Float(x.toFloat(), y.toFloat(), bw.toFloat(), bh.toFloat(), 6f, 6f))
        g2.color = Color.WHITE
        g2.drawString(text, x + padX, y + padY + fm.ascent)
    }
}
