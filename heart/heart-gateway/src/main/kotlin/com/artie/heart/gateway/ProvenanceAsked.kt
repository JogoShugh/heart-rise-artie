package com.artie.heart.gateway

import org.http4k.core.Filter
import org.http4k.core.HttpHandler

/**
 * Serves each request that prefers `provenance` (RFC 7240) with it: a state served in its profile's fields carries
 * the upstream's whole record as well, under `raw_data`, as OCSF keeps it (findings.feature). An answer that did
 * says so in Preference-Applied.
 */
internal object ProvenanceAsked : Filter {
    /** The preference's name. */
    const val PREFERENCE = "provenance"

    private class Asked {
        var applied = false
    }

    private val holder = ThreadLocal<Asked>()

    /** Whether the request being served prefers provenance; if so, the answer will say it applied it. */
    fun asked(): Boolean = holder.get()?.also { it.applied = true } != null

    override fun invoke(next: HttpHandler): HttpHandler = { request ->
        val preferred = request.headerValues("Prefer").filterNotNull().flatMap { it.split(',') }
            .any { it.substringBefore(';').substringBefore('=').trim().equals(PREFERENCE, ignoreCase = true) }
        if (!preferred) {
            next(request)
        } else {
            val asked = Asked()
            val before = holder.get()
            holder.set(asked)
            val answer = try {
                next(request)
            } finally {
                holder.set(before)
            }
            if (asked.applied) answer.header("Preference-Applied", PREFERENCE) else answer
        }
    }
}
