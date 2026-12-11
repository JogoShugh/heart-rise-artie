package com.artie.heart.gateway

import com.fasterxml.jackson.databind.ObjectMapper
import org.http4k.core.Method
import org.http4k.core.Response
import org.http4k.core.Status
import org.http4k.routing.RoutingHttpHandler
import org.http4k.routing.bind
import java.net.URI
import java.time.Instant

/**
 * A connector's mapping as OpenLineage says lineage known by design (spec 2-0-2, findings.feature): a JobEvent, with
 * no run. Its job is the connector, in the namespace `heart-gateway`; its input, the upstream's records the
 * resource is read from ([input], a namespace and a name); its output, the shared [profile]. The output's schema is
 * the profile's fields, and its column lineage names, for each field the [mapping] makes from the upstream's, those
 * fields and how: DIRECT, as IDENTITY when one is taken unchanged, else as a TRANSFORMATION. Lineage tools such as
 * Marquez read it; the gateway serves it at `/mappings/{profile}`, where a finding's `describedby` link points.
 */
internal class Lineage(
    private val job: String,
    private val mapping: Mapping,
    private val profile: SharedProfile,
    private val input: Pair<String, String>,
    private val time: Instant = Instant.now(),
) {
    private val output = profile.id.substringBeforeLast('/') to profile.id.substringAfterLast('/')

    /** Every upstream field a profile field is made from, once each. */
    private val sources: List<String> = mapping.fields.values.flatMap { it.sources }.distinct()

    /** The JobEvent. */
    val event: Map<String, Any?>
        get() {
            val docs = profile.semantics.fields.associate { it.id to it.doc }
            val fields = profile.ranges.map { (field, range) ->
                mapOf("name" to field, "type" to range) + docs[field].orEmpty().let { doc ->
                    if (doc.isEmpty()) emptyMap() else mapOf("description" to doc)
                }
            }
            val lineage = facet(COLUMN_LINEAGE) + ("fields" to columns())
            val made = mapOf("schema" to schema(fields), "columnLineage" to lineage)
            return mapOf(
                "eventTime" to time.toString(),
                "producer" to PRODUCER,
                "schemaURL" to SPEC,
                "job" to mapOf("namespace" to NAMESPACE, "name" to job),
                "inputs" to listOf(dataset(input, mapOf("schema" to schema(sources.map { mapOf("name" to it) })))),
                "outputs" to listOf(dataset(output, made)),
            )
        }

    /** Each profile field made from upstream fields, in the profile's order: those fields, and how. */
    private fun columns(): Map<String, Any?> = profile.ranges.keys.mapNotNull { field ->
        mapping.fields[field]?.takeIf { it.sources.isNotEmpty() }?.let { made ->
            val how = buildMap {
                put("type", "DIRECT")
                put("subtype", if (made.identity) "IDENTITY" else "TRANSFORMATION")
                made.how?.let { put("description", it) }
                put("masking", false)
            }
            val from = made.sources.map { source ->
                mapOf("namespace" to input.first, "name" to input.second, "field" to source) +
                    ("transformations" to listOf(how))
            }
            field to mapOf("inputFields" to from)
        }
    }.toMap()

    /** A route serving the event, as JSON, at `/mappings/{profile}`. */
    fun route(profileName: String, mapper: ObjectMapper): RoutingHttpHandler = "/mappings/$profileName" bind
        Method.GET to { Response(Status.OK).header("Content-Type", JSON).body(mapper.writeValueAsString(event)) }

    companion object {
        /**
         * OpenLineage's specification, and in it the JobEvent's definition, as OpenLineage's own clients name it:
         * lineage servers such as Marquez tell a JobEvent from a RunEvent by it, and refuse a run-less event without.
         */
        const val SPEC = "https://openlineage.io/spec/2-0-2/OpenLineage.json#/\$defs/JobEvent"

        /** Who makes the events: the gateway. */
        const val PRODUCER = "https://w3id.org/heart-rise/heart-gateway"

        /** The namespace of every gateway's job. */
        const val NAMESPACE = "heart-gateway"

        private const val SCHEMA = "https://openlineage.io/spec/facets/1-1-1/SchemaDatasetFacet.json"
        private const val COLUMN_LINEAGE = "https://openlineage.io/spec/facets/1-2-0/ColumnLineageDatasetFacet.json"
        private const val JSON = "application/json"

        /**
         * The lineage of [connector]'s resource served in its shared profile's fields, if it has one: read from the
         * upstream at [upstreamUrl], by the operation [spec] describes for it.
         */
        fun of(connector: Connector?, spec: GatewaySpec, upstreamUrl: String): Lineage? {
            val shared = connector?.shared ?: return null
            return connector.resources.firstOrNull { it.mapping.fields.isNotEmpty() }?.let { file ->
                val upstream = URI(upstreamUrl)
                val path = spec.route(file.readBy?.operation ?: file.search ?: file.read).path
                val name = (upstream.rawPath.orEmpty().trimEnd('/') + path).removePrefix("/")
                val namespace = "${upstream.scheme}://${upstream.rawAuthority}"
                Lineage(connector.name, file.mapping, shared, namespace to name)
            }
        }

        private fun dataset(named: Pair<String, String>, facets: Map<String, Any?>) =
            mapOf("namespace" to named.first, "name" to named.second, "facets" to facets)

        private fun schema(fields: List<Map<String, String>>) = facet(SCHEMA) + ("fields" to fields)

        private fun facet(schemaUrl: String): Map<String, Any?> =
            mapOf("_producer" to PRODUCER, "_schemaURL" to schemaUrl)
    }
}
