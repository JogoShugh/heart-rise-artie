package heart.script

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * A value a model built from the state it held, as it said it did ([Choice.sources]): its words with each part it
 * copied a JSON Pointer in braces, `{/label}, retired`. Each pointer is read from the nearest earlier step that holds
 * it, and the citation counts only when what it reads, put back, is the value sent: a model can't name a source its
 * value doesn't have.
 */
internal object ModelCited {
    private val POINTER = Regex("""\{(/[^{}]*)}""")

    /**
     * The parts of [value] [built] names, each with where the model took it; empty when there is no citation, or it
     * doesn't give [value]. A value built of one pointer alone is that member, whole.
     */
    fun parts(built: String?, value: String, held: List<Sources.Held>): Map<String, JsonElement> {
        val found = built?.let { POINTER.findAll(it).toList() }.orEmpty()
        val read = found.mapNotNull { match -> held.lastOrNull { it.pointer == match.groupValues[1] } }
        var at = 0
        val filled = StringBuilder()
        found.zip(read).forEach { (match, part) ->
            filled.append(built, at, match.range.first).append(part.value)
            at = match.range.last + 1
        }
        built?.let { filled.append(it, at, it.length) }
        val fits = built != null && found.isNotEmpty() && read.size == found.size && filled.toString() == value
        val parts = read.filter { it.value.isNotEmpty() }
        return if (fits) parts.associate { it.value to earliest(it, held) } else emptyMap()
    }

    /**
     * Where [part] came into the run: the earliest step that held the same value at the same member, as a script
     * reads a value from the step that brought it in, not from a later re-read of it.
     */
    fun earliest(part: Sources.Held, held: List<Sources.Held>): JsonElement =
        held.first { it.pointer == part.pointer && it.value == part.value }.source
}

/**
 * The parts of a value a source named, each with where it came from, and [by] whom: the model, as it cited them
 * (ModelCited), or the goal's words. Only a named part is a source of a model's value; any other earlier value it
 * holds is chance.
 */
internal class Named(val parts: Map<String, JsonElement>, private val by: String?) {
    /** [all] the parts of a value, as a source, marked by whoever named them. */
    fun source(all: Map<String, JsonElement>): JsonObject = buildJsonObject {
        put("parts", JsonObject(all))
        by?.let { put("by", it) }
    }

    companion object {
        val NONE = Named(emptyMap(), null)

        /**
         * The parts of [value] named: by the model, as it [built] the value from the state it [held]; else by the
         * goal's words, each outcome member they [cited] that the value holds, read where the run held it.
         */
        fun of(built: String?, value: String, held: List<Sources.Held>, cited: Citations): Named {
            val model = ModelCited.parts(built, value, held)
            val goal = held.filter { it.pointer in cited.pointers && it.value.isNotEmpty() && it.value != value }
                .filter { Words.whole(it.value).containsMatchIn(value) }.distinctBy { it.value }
                .associate { it.value to it.source }
            return when {
                model.isNotEmpty() -> Named(model, "model")
                goal.isNotEmpty() -> Named(goal, "goal")
                else -> NONE
            }
        }
    }
}
