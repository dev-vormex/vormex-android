package com.kyant.backdrop.catalog.linkedin

import com.google.firebase.perf.FirebasePerformance
import com.google.firebase.perf.metrics.Trace

/** Small, failure-safe wrapper around Firebase custom traces for Find and Profile SLIs. */
internal object FindProfileTrace {
    fun start(name: String, attributes: Map<String, String> = emptyMap()): Span {
        val trace = runCatching {
            FirebasePerformance.getInstance().newTrace(name).also { value ->
                attributes.entries.take(4).forEach { (key, attributeValue) ->
                    value.putAttribute(key.take(40), attributeValue.take(100))
                }
                value.start()
            }
        }.getOrNull()
        return Span(trace)
    }

    internal class Span(private val trace: Trace?) {
        private var stopped = false

        fun stop(outcome: String, cacheOutcome: String? = null, itemCount: Int? = null) {
            if (stopped) return
            stopped = true
            runCatching {
                trace?.putAttribute("outcome", outcome.take(100))
                cacheOutcome?.let { trace?.putAttribute("cache", it.take(100)) }
                itemCount?.let { trace?.putMetric("item_count", it.toLong()) }
                trace?.stop()
            }
        }
    }
}
