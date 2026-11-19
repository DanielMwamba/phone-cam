package com.phonecam.app.stream

/**
 * Collects latency samples from one thread and hands a summary to another (the UI), then
 * starts over, so each summary covers only the last period.
 */
class LatencyMeter {
    data class Summary(val count: Int, val averageMs: Double, val maxMs: Double)

    private var count = 0
    private var sumUs = 0L
    private var maxUs = 0L

    @Synchronized
    fun record(latencyUs: Long) {
        count++
        sumUs += latencyUs
        if (latencyUs > maxUs) maxUs = latencyUs
    }

    /** Summary of the samples since the last call, or null if there were none. */
    @Synchronized
    fun takeSummary(): Summary? {
        if (count == 0) return null
        val summary = Summary(count, sumUs / count / 1000.0, maxUs / 1000.0)
        count = 0
        sumUs = 0
        maxUs = 0
        return summary
    }
}
