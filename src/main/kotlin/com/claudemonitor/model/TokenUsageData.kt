package com.claudemonitor.model

data class TokenUsageData(
    // Standard API key rate limits
    val tokensRemaining: Long = -1,
    val tokensLimit: Long = -1,
    val requestsRemaining: Long = -1,
    val requestsLimit: Long = -1,
    val tokensReset: String = "",
    val error: String? = null,
    // OAuth (Claude.ai Pro) unified rate limits
    val unifiedStatus: String = "",
    val unified5hUtilization: Double = -1.0,
    val unified7dUtilization: Double = -1.0,
    val unified5hReset: Long = -1,
    val unified7dReset: Long = -1,
    // Connection info
    val modelId: String = "",
    val connectionType: String = "",
    val debugInfo: String = ""
) {
    val isUnified: Boolean get() = unified5hUtilization >= 0

    fun formatCount(value: Long): String = when {
        value < 0          -> "?"
        value >= 1_000_000 -> "${value / 1_000_000}M"
        value >= 1_000     -> "${value / 1_000}k"
        else               -> value.toString()
    }

    fun formatUtilization(value: Double): String =
        if (value < 0) "?" else "${(value * 100).toInt()}%"
}
