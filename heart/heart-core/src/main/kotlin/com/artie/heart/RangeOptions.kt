package com.artie.heart

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.math.BigDecimal

/**
 * Choices that are every number between [bounds] (HAL-SCHEMA-FORMS-HR Rule 8, "Ranges"): each a JSON Schema bound
 * keyword with a JSON Pointer into the owning resource's state, which may name other fields as `{name}`, or with
 * `{name}` alone, the value of the form's field `name`. A field not filled leaves its bound out; a pointer that gives
 * no number leaves no choices. A range lists nothing: the server checks a sent value against its bounds now.
 */
class RangeOptions(val bounds: Map<String, String>) : Options(Pick()) {
    init {
        require(bounds.keys.all { it in WORDS }) { "a range's bounds are ${WORDS.keys}, not ${bounds.keys}" }
    }

    override fun json(): Map<String, Any?> = mapOf("range" to bounds)

    override fun prose(property: String): String =
        "$property: a number " + bounds.entries.joinToString(" and ") { (keyword, at) ->
            val bound = NAMED.matchEntire(at)?.groupValues?.get(1) ?: "the value at $at in its state"
            "${WORDS.getValue(keyword)} $bound"
        }

    override fun items(state: Any?, body: JsonNode, fields: JsonNode): List<JsonNode> = emptyList()

    override fun outside(sent: JsonNode, state: Any?, body: JsonNode, fields: JsonNode): JsonNode? {
        val numbers = resolved(body, fields)
        val values = if (sent.isArray) sent.toList() else listOf(sent)
        return values.firstOrNull { value ->
            numbers == null || !value.isNumber || numbers.any { (keyword, bound) -> !meets(keyword, value, bound) }
        }
    }

    /** HAL-FORMS's `min` and `max` on a resource whose JSON body is [body]: the inclusive bounds that point into it. */
    fun halForms(body: JsonNode): Map<String, Any> = buildMap {
        mapOf("minimum" to "min", "maximum" to "max").forEach { (keyword, name) ->
            val at = bounds[keyword]?.takeUnless { NAMED.matches(it) } ?: return@forEach
            body.at(at).takeIf { it.isNumber }?.let { put(name, it.numberValue()) }
        }
    }

    /** Each bound as a number now, a field not filled left out; null when a bound gives no number. */
    private fun resolved(body: JsonNode, fields: JsonNode): Map<String, BigDecimal>? {
        val numbers = mutableMapOf<String, BigDecimal>()
        for ((keyword, at) in bounds) {
            val field = NAMED.matchEntire(at)?.groupValues?.get(1)
            val node = if (field == null) body.at(pointerFilled(at, fields)) else fields.path(field)
            if (field != null && (node.isMissingNode || node.isNull)) continue
            numbers[keyword] = node.takeIf { it.isNumber }?.decimalValue() ?: return null
        }
        return numbers
    }

    private companion object {
        val NAMED = Regex("""^\{([^}]+)}$""")
        val WORDS = mapOf(
            "minimum" to "at least",
            "exclusiveMinimum" to "more than",
            "maximum" to "at most",
            "exclusiveMaximum" to "less than",
        )

        fun meets(keyword: String, value: JsonNode, bound: BigDecimal): Boolean {
            val number = value.decimalValue()
            return when (keyword) {
                "minimum" -> number >= bound
                "exclusiveMinimum" -> number > bound
                "maximum" -> number <= bound
                else -> number < bound
            }
        }
    }
}

private val TREES = ObjectMapper()

/** Choices that are every number between [bounds]: each a JSON Schema bound keyword with a pointer or `{field}`. */
fun Options.Companion.fromRange(bounds: Map<String, String>): Options = RangeOptions(bounds)

/** The HAL-FORMS `min` and `max` of each of [act]'s ranges, for a resource whose body is [body]. */
fun Options.Companion.halFormsBounds(act: Act, body: Map<String, Any?>): Map<String, Map<String, Any>> {
    val ranges = act.options.filterValues { it is RangeOptions }
    if (ranges.isEmpty()) return emptyMap()
    val tree = TREES.valueToTree<JsonNode>(body)
    return ranges.mapValues { (_, range) -> (range as RangeOptions).halForms(tree) }
}
