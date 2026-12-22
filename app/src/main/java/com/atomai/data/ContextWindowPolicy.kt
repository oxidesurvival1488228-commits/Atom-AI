package com.atomai.data

/**
 * Pure context-window calculations shared by inference setup and rollover.
 * Kept independent of Android so the rules can be verified with JVM unit tests.
 */
object ContextWindowPolicy {
    fun effectiveContextLength(requestedTokens: Int, modelLimitTokens: Int): Int =
        minOf(requestedTokens.coerceAtLeast(1), modelLimitTokens.coerceAtLeast(1))

    /**
     * Conservative fallback estimate used only for rollover decisions.
     * The model tokenizer is not exposed by the current runtime; three characters
     * per token (rounded up) reduces under-counting for Cyrillic and mixed-language
     * conversations compared with the common English-oriented 4-char heuristic.
     */
    fun estimateTokens(text: String): Int =
        if (text.isEmpty()) 0 else (text.length + 2) / 3

    fun continuityChunkCharacters(contextLength: Int): Int =
        (contextLength.coerceAtLeast(1) * 3 / 2).coerceIn(1_200, 9_000)

    /**
     * Splits a transcript without losing or reordering characters. Prefer newline
     * boundaries so chat messages and paragraphs remain intact; exceptionally long
     * lines are split at the hard limit to keep every model request bounded.
     */
    fun splitContinuityText(text: String, maxCharacters: Int): List<String> {
        if (text.isEmpty()) return emptyList()
        val limit = maxCharacters.coerceAtLeast(1)
        val chunks = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            val hardEnd = minOf(start + limit, text.length)
            if (hardEnd == text.length) {
                chunks += text.substring(start)
                break
            }
            val newline = text.lastIndexOf('\\n', hardEnd - 1, start + 1)
            val end = if (newline >= start) newline + 1 else hardEnd
            chunks += text.substring(start, end)
            start = end
        }
        return chunks
    }

    fun rolloverThreshold(
        contextLength: Int,
        reservedResponseTokens: Int = 512,
        thresholdPercent: Int = 80
    ): Int {
        val availableTokens = (contextLength - reservedResponseTokens).coerceAtLeast(1)
        return (availableTokens * thresholdPercent.coerceIn(50, 95) / 100).coerceAtLeast(1)
    }
}
