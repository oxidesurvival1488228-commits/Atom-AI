package com.atomai.data

/**
 * Pure context-window calculations shared by inference setup and rollover.
 * Kept independent of Android so the rules can be verified with JVM unit tests.
 */
object ContextWindowPolicy {
    fun effectiveContextLength(requestedTokens: Int, modelLimitTokens: Int): Int =
        minOf(requestedTokens.coerceAtLeast(1), modelLimitTokens.coerceAtLeast(1))

    fun estimateTokens(text: String): Int =
        (text.length / 4.0).toInt().coerceAtLeast(0)

    fun rolloverThreshold(
        contextLength: Int,
        reservedResponseTokens: Int = 512,
        thresholdPercent: Int = 80
    ): Int {
        val availableTokens = (contextLength - reservedResponseTokens).coerceAtLeast(1)
        return (availableTokens * thresholdPercent.coerceIn(50, 95) / 100).coerceAtLeast(1)
    }
}
