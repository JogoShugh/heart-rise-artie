package com.artie.heart.gateway

import com.artie.heart.StatePointer
import com.fasterxml.jackson.core.JsonPointer
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.databind.node.TextNode
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder

/**
 * How a resource's state is said in its profile's fields, from a resource file's `mapping`: each field made from
 * the upstream's own members. A served state holds the profile's fields, then, under `unmapped`, every upstream
 * member no field is made from, as OCSF keeps them (findings.feature).
 */
class Mapping(val fields: Map<String, FieldMapping>) {
    /** The upstream members the fields are made from, which `unmapped` leaves out. */
    private val used: List<JsonPointer> = fields.values.flatMap { it.members }

    /** [body], the upstream's state as served so far, said in the profile's fields; [upstream] as the tool said it. */
    fun served(upstream: JsonNode, body: Map<String, Any?>, mapper: ObjectMapper): Map<String, Any?> {
        val said = fields.mapNotNull { (field, mapping) ->
            mapping.of(upstream)?.let { field to mapper.convertValue(it, Any::class.java) }
        }.toMap()
        val rest = mapper.valueToTree<ObjectNode>(body)
        used.forEach { remove(rest, it) }
        val whole = mapper.convertValue(upstream, Any::class.java)
        val raw = if (ProvenanceAsked.asked()) mapOf(RAW_DATA to whole) else emptyMap()
        return said + (UNMAPPED to mapper.convertValue(rest, Any::class.java)) + raw
    }

    /**
     * Where in the served state each variable of the read's path is, by [pointers], where it is in the upstream's:
     * the field made from that member alone, or else the member, under `unmapped`.
     */
    fun served(pointers: Map<String, StatePointer>): Map<String, StatePointer> = pointers.mapValues { (_, pointer) ->
        fields.entries.firstOrNull { it.value.from == pointer }?.let { "/${it.key}" } ?: "/$UNMAPPED$pointer"
    }

    /** [node] without the member at [at], and without any object that leaves empty. */
    private fun remove(node: ObjectNode, at: JsonPointer) {
        val parent = node.at(at.head()) as? ObjectNode ?: return
        parent.remove(at.last().matchingProperty)
        val above = at.head()
        if (parent.isEmpty && above.matches().not()) remove(node, above)
    }

    companion object {
        /** Where a served state keeps the upstream's members no field is made from. */
        const val UNMAPPED = "unmapped"

        /** Where a served state keeps the upstream's whole record, when the request prefers provenance. */
        const val RAW_DATA = "raw_data"

        val NONE = Mapping(emptyMap())

        /** The mapping in [node], a resource file's `mapping`, from the file [label]. */
        fun of(label: String, node: JsonNode): Mapping = Mapping(
            node.properties().associate { (field, said) -> field to FieldMapping.of("$label: mapping $field", said) },
        )
    }
}

/**
 * One profile field, made from the upstream's member at [from], or from several, each by its pointer in braces in a
 * template: Veracode's rule is `CWE-{/finding_details/cwe/id}`. A field whose every finding has the same [value] says
 * so instead. Its [values] table says each of the upstream's values as the profile does; a value the table lacks
 * makes no field. A [type] of `date-time` writes a time as RFC 3339 does, in UTC. [dropPrefix], a template too, is
 * taken off the front: SonarQube's file is its component, less its project's key. [absent] says why the upstream has
 * nothing for the field.
 */
class FieldMapping(
    val from: StatePointer?,
    val value: JsonNode? = null,
    val values: Map<String, JsonNode>? = null,
    val type: String? = null,
    val dropPrefix: String? = null,
    val absent: String? = null,
) {
    /** The upstream members the field is made from. */
    val members: List<JsonPointer> = when {
        from == null -> emptyList()
        '{' in from -> FactDeclaration.MEMBER.findAll(from).map { JsonPointer.compile(it.groupValues[1]) }.toList()
        else -> listOf(JsonPointer.compile(from))
    }

    /** The upstream fields it is made from, each named as OpenLineage names a nested field: `finding_status.status`. */
    val sources: List<String> = members.map { it.toString().removePrefix("/").replace('/', '.') }

    /** Whether the field is its one upstream field's value unchanged (OpenLineage's IDENTITY), not made from it. */
    val identity: Boolean = members.size == 1 && from == members.single().toString() && values == null &&
        type == null && dropPrefix == null

    /** How the field is made from its upstream fields, in words; none when it is one of them, unchanged. */
    val how: String?
        get() = listOfNotNull(
            from?.takeIf { '{' in it }?.let { "Made from the template $it." },
            values?.entries?.joinToString(", ", "Each value as the profile says it: ", ".") { (k, v) ->
                "$k as ${v.asText()}"
            },
            dropPrefix?.let { "Less the prefix $it." },
            type?.let { "Written as an RFC 3339 $it, in UTC." },
        ).joinToString(" ").ifEmpty { null }

    /** The field, from [state], the upstream's; null when the upstream has nothing for it. */
    fun of(state: JsonNode): JsonNode? {
        val upstream = from?.let { Normal(it, null).of(state) } ?: return value
        val said = if (values == null) upstream else values[upstream.asText()]
        return said?.let { written(it, state) }
    }

    /** [said] as the field writes it: its prefix dropped, a time in RFC 3339. */
    private fun written(said: JsonNode, state: JsonNode): JsonNode? {
        val trimmed = dropPrefix?.let { prefix -> TextNode(said.asText().removePrefix(filled(prefix, state))) } ?: said
        return if (type == DATE_TIME) dateTime(trimmed.asText()) else trimmed
    }

    private fun filled(template: String, state: JsonNode): String =
        FactDeclaration.MEMBER.replace(template) { state.at(it.groupValues[1]).asText() }

    companion object {
        private const val DATE_TIME = "date-time"

        /** ISO 8601's date and time, its offset written `Z`, `+00:00` or `+0000`, as SonarQube writes it. */
        private val ISO_TIME: DateTimeFormatter = DateTimeFormatterBuilder()
            .append(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            .optionalStart().appendPattern("XXX").optionalEnd()
            .optionalStart().appendPattern("XX").optionalEnd()
            .toFormatter()

        /** [text] as an RFC 3339 time in UTC, or nothing when it is no time. */
        private fun dateTime(text: String): JsonNode? = runCatching {
            TextNode(OffsetDateTime.parse(text, ISO_TIME).toInstant().toString())
        }.getOrNull()

        /** The field's mapping in [node], from [label]: one of its fields, as a resource file's `mapping` says it. */
        fun of(label: String, node: JsonNode): FieldMapping {
            val from = node.path("from").asText(null)
            val value = node.get("value")
            val absent = node.path("absent").asText(null)
            check(from != null || value != null || absent != null) { "$label: no from, value or absent" }
            return FieldMapping(
                from = from,
                value = value,
                values = node.path("values").takeIf { it.isObject }?.properties()?.associate { (k, v) -> k to v },
                type = node.path("type").asText(null),
                dropPrefix = node.path("drop-prefix").asText(null),
                absent = absent,
            )
        }
    }
}
