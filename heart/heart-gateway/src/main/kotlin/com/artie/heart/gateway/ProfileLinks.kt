package com.artie.heart.gateway

import com.artie.heart.Hypermedia
import com.artie.heart.Profile

/**
 * The links of a state served in its profile's fields (findings.feature), named as the IANA registry names them:
 * its [profile] (RFC 6906), its type there (RFC 6903), and the upstream's answer it was read from, under
 * [upstreamUrl] (via, RFC 4287). Each is in the answer's Link header too, so a client knows them before the body.
 */
internal class ProfileLinks(private val profile: Profile, private val upstreamUrl: String) {
    /** [lifted], the state's other links, with these, its source the upstream's answer at [source]. */
    fun of(lifted: Hypermedia, source: String): Hypermedia {
        // A shared profile says its type; the gateway then serves the mapping too, as OpenLineage (Lineage).
        val type = profile.semantics?.let {
            mapOf(
                "type" to mapOf("href" to "${profile.path}#${it.type}"),
                "describedby" to mapOf("href" to "/mappings/${profile.name}", "type" to "application/json"),
            )
        }
        val said = mapOf(
            "profile" to mapOf("href" to profile.path),
            "via" to mapOf("href" to upstreamUrl.trimEnd('/') + source),
        ) + type.orEmpty()
        return Hypermedia(lifted.links + said, lifted.embedded, lifted.inHeader + said.keys)
    }
}
