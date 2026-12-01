package heart

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal

/**
 * Ranges from state (HAL-SCHEMA-FORMS-HR Rule 8): a property whose choices are every number between its bounds.
 * Each bound is a JSON Pointer into the owning resource's state, which may name other fields as `{name}`, or
 * `{name}` alone, the value of the form's field `name`. A `{name}` bound whose field is not filled is left out; a
 * pointer bound that gives no number leaves no choices, and so do bounds no number can meet.
 */
internal object Ranges {
    const val RANGE = "range"
    private val named = Regex("""^\{([^}]+)}$""")
    private val lower = setOf("minimum", "exclusiveMinimum")
    private val words = mapOf(
        "minimum" to "at least",
        "exclusiveMinimum" to "more than",
        "maximum" to "at most",
        "exclusiveMaximum" to "less than",
    )

    /** The sentence for [property] when its sent value is outside [range], or a required one has no choices now. */
    fun violation(
        property: String,
        range: JsonObject,
        state: JsonElement,
        fields: JsonObject,
        required: Boolean,
    ): String? {
        val bounds = bounds(range, state, fields)?.takeIf(::meetable)
        val sent = fields[property] ?: return "$property has no choices now".takeIf { required && bounds == null }
        val values = if (sent is JsonArray) sent.toList() else listOf(sent)
        return values.firstOrNull { bounds == null || !within(it, bounds) }
            ?.let { "$property: ${(it as? JsonPrimitive)?.content ?: it} is not one of the choices" }
    }

    /**
     * [original] as the reasoner is shown it: the bounds that point into [state] as JSON Schema's own, and every
     * bound said in its description, a field's as "the value of" it.
     */
    fun shown(original: JsonObject, range: JsonObject, state: JsonElement): JsonObject {
        val pointed = range.filterValues { !named.matches(text(it)) }.mapValues { (_, at) -> number(state, text(at)) }
        val said = when {
            pointed.values.any { it == null } -> "none now"
            range.isEmpty() -> "any number"
            else -> range.entries.joinToString(", ") { (keyword, at) ->
                val bound = named.matchEntire(text(at))?.let { "the value of ${it.groupValues[1]}" } ?: pointed[keyword]
                "${words[keyword] ?: keyword} $bound"
            }
        }
        val description = listOfNotNull((original["description"] as? JsonPrimitive)?.content, "Choices: $said")
        val resolved = pointed.mapNotNull { (keyword, bound) -> bound?.let { keyword to it } }.toMap()
        return JsonObject(
            original - Choices.KEYWORD + resolved + ("description" to JsonPrimitive(description.joinToString(" "))),
        )
    }

    /** Each bound of [range] as a number now, a field not filled left out; null when one gives no number. */
    private fun bounds(range: JsonObject, state: JsonElement, fields: JsonObject): Map<String, BigDecimal>? {
        val bounds = mutableMapOf<String, BigDecimal>()
        for ((keyword, at) in range) {
            val field = named.matchEntire(text(at))?.groupValues?.get(1)
            val value = if (field != null) fields[field] ?: continue else number(state, text(at), fields)
            bounds[keyword] = decimal(value) ?: return null
        }
        return bounds
    }

    private fun number(state: JsonElement, pointer: String, fields: JsonObject = JsonObject(emptyMap())) =
        (JsonPointer.resolve(state, Choices.fill(pointer, fields)) as? JsonPrimitive)?.takeIf { decimal(it) != null }

    private fun decimal(value: JsonElement?): BigDecimal? =
        (value as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toBigDecimalOrNull()

    private fun text(at: JsonElement): String = (at as? JsonPrimitive)?.content.orEmpty()

    /** Whether some number meets every bound: no lower bound above an upper one, nor at it when either is open. */
    private fun meetable(bounds: Map<String, BigDecimal>): Boolean =
        bounds.filterKeys { it in lower }.all { (low, least) ->
            bounds.filterKeys { it !in lower }.all { (high, most) ->
                least < most || least.compareTo(most) == 0 && low == "minimum" && high == "maximum"
            }
        }

    private fun within(value: JsonElement, bounds: Map<String, BigDecimal>): Boolean {
        val number = decimal(value) ?: return false
        return bounds.all { (keyword, bound) ->
            when (keyword) {
                "minimum" -> number >= bound
                "exclusiveMinimum" -> number > bound
                "maximum" -> number <= bound
                "exclusiveMaximum" -> number < bound
                else -> true
            }
        }
    }
}
