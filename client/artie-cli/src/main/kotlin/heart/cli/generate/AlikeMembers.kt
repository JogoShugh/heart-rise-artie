package heart.cli.generate

/**
 * The list [block] went through, every member it links opened by that link, when each member's steps, written by
 * [write] at whichever member the loop is at, come out the same as every other's ([same] tells): each garden a plan
 * links searched for its own beds, and each bed found watered. The loop, and the steps once, as the first member's;
 * null when [block] is anything else, a member was chosen by an input's title ([chosen]), or one member's steps differ.
 */
/**
 * [steps], as data, with no words: what each step does, not what it was said to serve. One garden's search may carry
 * the goal's words and the other's not, and they are still the same search.
 */
internal fun unworded(steps: Any?): Any? = when (steps) {
    is Map<*, *> -> steps.filterKeys { it !in WORDS }.mapValues { unworded(it.value) }
    is List<*> -> steps.map(::unworded)
    is Noted -> unworded(steps.value)
    else -> steps
}

/**
 * [lines], Kotlin, with no words: each `intent = …`, `inferred = …` and `fromIntent = …` taken out, and a line left
 * with nothing but its comma with it.
 */
internal fun unworded(lines: List<String>): List<String> =
    lines.map { WORDED.replace(it, "") }.filter { it.trim() !in setOf("", ",") }

/**
 * Whether any act at [members], however deep, sends a value read from a member the loop is at ([scope], the steps
 * that visited them) through an entry of a list by its place, the second run of hoops: the run's choice of entry,
 * which at a member listing fewer, or more, would be another entry, or none.
 */
internal fun byPlace(members: List<Walked.Selection>, scope: Set<Int>): Boolean = members.any { visit ->
    visit.step.values.values.any { info ->
        info.map()["from"].list().any { source ->
            (source.map()["step"] as? Number)?.toInt() in scope &&
                PLACED.containsMatchIn(source.map()["pointer"]?.toString().orEmpty())
        }
    } || byPlace(visit.block.statements.filterIsInstance<Walked.Selection>(), scope)
}

/** A pointer through an entry of a list by its place: `/hoops/1/run`. */
private val PLACED = Regex("""/\d+(/|$)""")

private val WORDS = setOf("intent", "inferred", "from-intent")
private val WORDED = Regex("""(,\s*)?\b(?:intent|inferred|fromIntent) = (?:"(?:\\.|[^"\\])*"|""${'"'}.*?""${'"'})""")

internal fun <T> alikeMembers(
    block: Block,
    chosen: (String) -> Boolean,
    same: (T) -> Any?,
    write: (Loop, Walked.Selection) -> T,
): Pair<Loop, T>? {
    val members = pages(block)?.takeUnless { all -> all.any { chosen(title(it)) } }
        ?.takeIf { all -> all.all { it.block.statements.isNotEmpty() } }
    // Each member kept by the loop's name alone, as the loop keeps whichever member it is at, and nothing else.
    val loop = members?.let { Loop(it, null, block.opener) }?.takeIf { loop ->
        loop.members.all { member ->
            member.call == Call.Follow && member.step.opens && member.block.keeps.all { it.keptAs == loop.name }
        }
    }
    val written = loop?.takeUnless { byPlace(it.members, it.scope.keys) }
        ?.let { found -> found.members.map { member -> write(found, member) } }
    return written?.takeIf { all -> all.map(same).distinct().size == 1 }?.let { loop to it.first() }
}
