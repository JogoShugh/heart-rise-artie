package heart.cli.generate

/**
 * [steps], as data, as two members' steps are compared: with no words, which say what a step serves, not what it does
 * (one garden's search may carry the goal's words and the other's not); and with no loop over a list an answer holds,
 * which runs nothing where that list is empty (one bed's search found cells to water, another's none).
 */
internal fun compared(steps: Any?): Any? = when (steps) {
    is Map<*, *> -> steps.filterKeys { it !in WORDS }.mapValues { compared(it.value) }
    is List<*> -> steps.filterNot { it is Map<*, *> && "in" in it }.map(::compared)
    is Noted -> compared(steps.value)
    else -> steps
}

/**
 * [lines], Kotlin, compared as [compared] compares data: each `intent = …`, `inferred = …` and `fromIntent = …`
 * taken out, a line left with nothing but its comma with it, each `eachIn` over a list taken out, and a block left
 * empty written as one.
 */
internal fun compared(lines: List<String>): List<String> {
    val out = mutableListOf<String>()
    var skipping: String? = null
    lines.map { WORDED.replace(it, "") }.filter { it.trim() !in setOf("", ",") }.forEach { line ->
        val indent = line.takeWhile { it == ' ' }
        when {
            skipping != null -> if (line == "$skipping}") skipping = null
            line.trimStart().startsWith("eachIn(") -> skipping = indent
            line.trim() == "}" && out.lastOrNull()?.endsWith("{") == true -> out[out.lastIndex] = out.last() + "}"
            else -> out += line
        }
    }
    return out
}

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

/**
 * The list [block] went through, every member it links opened by that link, when each member's steps, written by
 * [write] at whichever member the loop is at, come out the same as every other's ([same] tells): each garden a plan
 * links searched for its own beds, and each bed found watered. The loop, and the member whose steps say the most, as
 * the steps to write once: a bed whose search found cells to water, not one whose found none. Null when [block] is
 * anything else, a member was chosen by an input's title ([chosen]), or one member's steps differ.
 */
internal fun <T> alikeMembers(
    block: Block,
    chosen: (String) -> Boolean,
    same: (T) -> Any?,
    write: (Loop, Walked.Selection) -> T,
): Pair<Loop, Walked.Selection>? {
    val members = pages(block)?.takeUnless { all -> all.any { chosen(title(it)) } }
        ?.takeIf { all -> all.all { it.block.statements.isNotEmpty() } }
    // Each member kept by the loop's name alone, as the loop keeps whichever member it is at, and nothing else.
    val loop = members?.let { Loop(it, null, block.opener) }?.takeIf { loop ->
        loop.members.all { member ->
            member.call == Call.Follow && member.step.opens && member.block.keeps.all { it.keptAs == loop.name }
        }
    }
    val written = loop?.takeUnless { byPlace(it.members, it.scope.keys) }
        ?.let { found -> found.members.map { member -> member to write(found, member) } }
    val most = written?.takeIf { all -> all.map { same(it.second) }.distinct().size == 1 }
        ?.maxBy { it.second.toString().length }?.first
    return if (loop != null && most != null) loop to most else null
}

/** A pointer through an entry of a list by its place: `/hoops/1/run`. */
private val PLACED = Regex("""/\d+(/|$)""")

private val WORDS = setOf("intent", "inferred", "from-intent")
private val WORDED = Regex("""(,\s*)?\b(?:intent|inferred|fromIntent) = (?:"(?:\\.|[^"\\])*"|""${'"'}.*?""${'"'})""")
