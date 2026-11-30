package heart.script

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Where each value a step sent came from (spec/PLAN-LINE-BY-LINE-REPORT.md, "One capture, two uses"), so a
 * script generator can tell an input from a value read from an earlier answer, and both from a constant.
 * Every source that fits is named, in this order: an input with that value; a member of an earlier step's
 * state, the nearest step first, by JSON Pointer; the reason step's words. A value no whole source fits names
 * its parts that do; one with none is a constant (or, on a reason step, the reasoner's own choice).
 */
internal object Sources {
    /** The members of a step's values that name what was selected, not what was sent. */
    private val SELECTION = setOf("relation", "entry", "address", "facts")

    fun values(step: TraceStep, run: Run, earlier: List<TraceStep>): JsonObject = buildJsonObject {
        val words = step.asked.say.takeIf { step.asked.mode == "intent" }
        val cited = Citations(step, run)
        step.asked.params.filterKeys { it !in SELECTION }.forEach { (name, value) ->
            put(
                name,
                buildJsonObject {
                    put("value", element(value))
                    // Its type, as the form's schema says: a generator writes "91" sent for an integer as 91.
                    step.used?.types?.get(name)?.let { put("type", it) }
                    val named = Named.of(step.asked.cited[name], text(value), states(earlier), cited)
                    put("from", JsonArray(cited.whole(text(value)) + of(text(value), run, earlier, words, named)))
                    cited.members(text(value)).takeIf { it.isNotEmpty() }?.let { put("cited", JsonObject(it)) }
                }
            )
        }
    }

    /**
     * A reason step's template, the `act(intent = …)` literal on its [line] of [source] as the script wrote it,
     * and each slot's value, read by matching the template against the [words], with its source.
     */
    fun reason(source: String?, line: Int?, words: String, run: Run, earlier: List<TraceStep>): JsonObject? {
        val written = line?.let { source?.lines()?.getOrNull(it - 1) }
        val template = written?.let(Template::of) ?: return null
        val values = template.match(words) ?: emptyMap()
        return buildJsonObject {
            put("template", template.text)
            put(
                "slots",
                buildJsonObject {
                    values.forEach { (slot, value) ->
                        put(
                            slot,
                            buildJsonObject {
                                put("value", value)
                                val input = slot.takeIf { name -> run.declared.any { it.name == name } }
                                val from = input?.let { listOf(input(it)) } ?: of(value, run, earlier, words = null)
                                put("from", JsonArray(from))
                            }
                        )
                    }
                }
            )
        }
    }

    /**
     * Every source of [value]: inputs, earlier states, the [words]; else its parts; else a constant or a choice. In
     * a goal run a step's words are the planner's, not the person's: the person's are the goal's. What the model
     * [named] the value of, as it cited it (ModelCited), comes first: the member it is, or its parts.
     */
    private fun of(
        value: String,
        run: Run,
        earlier: List<TraceStep>,
        words: String?,
        named: Named = Named.NONE,
    ): List<JsonElement> {
        val built = named.parts
        val none = listOf(JsonPrimitive(if (words != null) "chosen" else "constant"))
        val said = if (run.place != null) words?.let { run.goal } else words
        val whole = listOfNotNull(built[value]) + inputs(run).filter { it.second == value }.map { input(it.first) } +
            states(earlier).filter { it.value == value }.map { it.source } +
            listOfNotNull(JsonPrimitive("words").takeIf { said != null && Words.whole(value).containsMatchIn(said) })
        // A model's value names the parts it took from what it held itself; any other earlier value it happens to
        // hold is chance, not a source. A script's value is the script's own text, so its parts are.
        val held = if (words == null) states(earlier).map { it.value to it.source } else emptyList()
        val parts = (built.toList() + inputs(run).map { it.second to input(it.first) } + held)
            .filter { (part, _) -> part.isNotEmpty() && part != value && Words.whole(part).containsMatchIn(value) }
            .distinctBy { it.first }
        return when {
            value.isEmpty() -> none
            whole.isNotEmpty() -> whole.distinct()
            said != null && Words.paraphrases(value, said) -> listOf(JsonPrimitive("paraphrase"))
            parts.isNotEmpty() -> listOf(named.source(parts.toMap()))
            else -> none
        }
    }

    private fun inputs(run: Run): List<Pair<String, String>> = run.inputsUsed.map { (name, used) -> name to used.first }

    private fun input(name: String): JsonObject = buildJsonObject { put("input", name) }

    /** Each scalar of each earlier step's state, the nearest step first, with where it is. */
    /**
     * Each scalar a selection brought into the run, the earliest step first, with where it is: its state, and the
     * state of each resource it embeds, by pointer into `_embedded`. A check, an until or a block end's re-read
     * of what was already held brings nothing in (spec/PLAN-SCRIPT-GENERATOR.md).
     */
    internal fun states(earlier: List<TraceStep>): List<Held> =
        earlier.withIndex().filter { (_, step) -> step.used != null || step.asked.say.startsWith("enter") }
            .flatMap { (i, step) ->
                val now = step.now ?: return@flatMap emptyList()
                val own = scalars(now.state, "")
                val embedded = now.embedded.flatMap { (rel, resources) ->
                    resources.flatMapIndexed { at, resource ->
                        scalars(resource.state, "/_embedded/${escape(rel)}/$at")
                    }
                }
                (own + embedded).map { (pointer, value) -> Held(value, i + 1, pointer) }
            }

    private fun scalars(node: JsonElement, at: String): List<Pair<String, String>> = when (node) {
        is JsonObject -> node.entries.flatMap { (name, value) -> scalars(value, "$at/${escape(name)}") }
        is JsonArray -> node.flatMapIndexed { i, value -> scalars(value, "$at/$i") }
        is JsonPrimitive -> listOf(at to node.content)
    }

    private fun escape(name: String) = name.replace("~", "~0").replace("/", "~1")

    /** [part] as a whole word: not inside a longer word or number. */

    private fun text(value: Any?): String = when (value) {
        null -> ""
        is JsonPrimitive -> value.content
        else -> value.toString()
    }

    /** One scalar an earlier step held, and where: that step, by JSON Pointer. */
    internal class Held(val value: String, step: Int, val pointer: String) {
        val source: JsonObject = buildJsonObject {
            put("step", step)
            put("pointer", pointer)
        }
    }
}

/**
 * The words of an `act(intent = …)` call as the script wrote them, before Kotlin filled them in: plain text and slots,
 * `$name` or `${expression}`. Matching it against the words the run said gives each slot's value.
 */
internal class Template private constructor(val text: String, private val parts: List<Pair<Boolean, String>>) {

    /** Each slot's value in [words], by its name or expression; null when the words don't fit the template. */
    fun match(words: String): Map<String, String>? {
        val pattern = parts.joinToString("") { (slot, piece) -> if (slot) "(.+?)" else Regex.escape(piece) }
        val found = Regex("^$pattern$").matchEntire(words) ?: return null
        val slots = parts.filter { it.first }.map { it.second }
        return slots.zip(found.groupValues.drop(1)).toMap()
    }

    companion object {
        private const val CALL = "intent = \""
        private const val RAW = "\"\"\""
        private const val DOLLAR = "\${'$'}"

        /**
         * The template of the `act(intent = …)` call on [line], or null when it has none. A raw string, `"""…"""`,
         * has no escapes: its quotes are words as written, and `${'$'}` is a dollar.
         */
        fun of(line: String): Template? {
            val opened = line.indexOf(CALL).takeIf { it >= 0 }?.plus(CALL.length) ?: return null
            val raw = line.startsWith(RAW, opened - 1)
            val start = if (raw) opened + 2 else opened
            val parts = mutableListOf<Pair<Boolean, String>>()
            val plain = StringBuilder()
            var i = start
            while (i < line.length && !closes(line, i, raw)) {
                val slot = slot(line, i)
                when {
                    !raw && line[i] == '\\' && i + 1 < line.length -> {
                        plain.append(line[i + 1])
                        i += 2
                    }
                    line.startsWith(DOLLAR, i) -> {
                        plain.append('$')
                        i += DOLLAR.length
                    }
                    slot != null -> {
                        parts.flush(plain)
                        parts += true to slot.first
                        i = slot.second
                    }
                    else -> {
                        plain.append(line[i])
                        i++
                    }
                }
            }
            parts.flush(plain)
            val written = line.substring(start, i)
            return Template(if (raw) written else written.replace("\\\"", "\"").replace("\\\\", "\\"), parts)
        }

        /** The slot that begins at [i], `${expression}` or `$name`, and where it ends; null when none does. */
        private fun slot(line: String, i: Int): Pair<String, Int>? = when {
            line.startsWith("\${", i) -> closing(line, i + 2).let { end -> line.substring(i + 2, end) to end + 1 }
            line[i] == '$' && i + 1 < line.length && line[i + 1].isJavaIdentifierStart() -> {
                var j = i + 1
                while (j < line.length && line[j].isJavaIdentifierPart()) j++
                line.substring(i + 1, j) to j
            }
            else -> null
        }

        /** Whether the literal ends at [i]: a plain one at its quote; a raw one at the last three of its quotes. */
        private fun closes(line: String, i: Int, raw: Boolean): Boolean =
            if (raw) line.startsWith(RAW, i) && !line.startsWith(RAW + "\"", i) else line[i] == '"'

        private fun MutableList<Pair<Boolean, String>>.flush(plain: StringBuilder) {
            if (plain.isNotEmpty()) add(false to plain.toString())
            plain.clear()
        }

        /** Where the `${` expression that begins at [from] ends: its matching `}`, strings inside it skipped. */
        private fun closing(line: String, from: Int): Int {
            var depth = 1
            var i = from
            var quoted = false
            while (i < line.length) {
                val c = line[i]
                when {
                    quoted && c == '\\' -> i++
                    c == '"' -> quoted = !quoted
                    !quoted && c == '{' -> depth++
                    !quoted && c == '}' -> if (--depth == 0) return i
                }
                i++
            }
            return line.length
        }
    }
}
