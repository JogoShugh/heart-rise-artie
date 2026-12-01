package heart.cli.generate

/**
 * [steps], as data, as two members' steps are compared: with no words, which say what a step serves, not what it does
 * (one garden's search may carry the goal's words and the other's not); and with no loop, over a list an answer holds
 * or over the members an answer links, which runs nothing where that list is empty (one bed's search found cells to
 * water, another's none).
 */
internal fun compared(steps: Any?): Any? = when (steps) {
    is Map<*, *> -> steps.filterKeys { it !in WORDS }.mapValues { compared(it.value) }
    is List<*> -> steps.filterNot { it is Map<*, *> && LOOP in it }.map(::compared)
    is Noted -> compared(steps.value)
    else -> steps
}

/** [steps] with no words, loops and all. */
private fun unworded(steps: Any?): Any? = when (steps) {
    is Map<*, *> -> steps.filterKeys { it !in WORDS }.mapValues { unworded(it.value) }
    is List<*> -> steps.map(::unworded)
    is Noted -> unworded(steps.value)
    else -> steps
}

/** Whether [steps] act anywhere: a loop that acts nowhere did what an empty one does. */
private fun acts(steps: Any?): Boolean = when (steps) {
    is Map<*, *> -> "act" in steps || steps.values.any(::acts)
    is List<*> -> steps.any(::acts)
    is Noted -> acts(steps.value)
    else -> false
}

/**
 * [lines], Kotlin, compared as [compared] compares data: each `intent = …`, `inferred = …` and `fromIntent = …`
 * taken out, a line left with nothing but its comma with it, each `// review:` note taken out (the words the model
 * was asked differ from garden to garden; what it chose doesn't), each loop, `eachIn` over a list or `each` over
 * members, taken out, and a block left empty written as one.
 */
internal fun compared(lines: List<String>): List<String> {
    val out = mutableListOf<String>()
    var skipping: String? = null
    lines.map { REVIEWED.replace(WORDED.replace(it, ""), "") }.filter { it.trim() !in setOf("", ",") }.forEach { line ->
        val indent = line.takeWhile { it == ' ' }
        when {
            skipping != null -> if (line == "$skipping}") skipping = null
            looping(line) -> skipping = indent
            line.trim() == "}" && out.lastOrNull()?.endsWith("{") == true -> out[out.lastIndex] = out.last() + "}"
            else -> out += line
        }
    }
    return out
}

/**
 * The loops in [steps] that act, as data, with no words: each `for-each … in` over a list an answer holds, and each
 * `for-each` over members, a member wrote. A member with none ran nothing there, its list empty, or its members
 * offering nothing to do; two that wrote one must have written the same.
 */
internal fun loopsIn(steps: Any?): List<Any?> = when (steps) {
    is Map<*, *> -> when {
        "in" in steps -> listOf(compared(steps.filterKeys { it != "in" } + ("over" to steps["in"])))
        LOOP in steps -> if (acts(steps)) listOf(unworded(steps)) else emptyList()
        else -> steps.values.flatMap(::loopsIn)
    }
    is List<*> -> steps.flatMap(::loopsIn)
    is Noted -> loopsIn(steps.value)
    else -> emptyList()
}

/** The same of [lines], Kotlin: each `eachIn` block, and each `each` block that acts, its lines with no words. */
internal fun loopsInLines(lines: List<String>): List<Any?> {
    // As [compared] reads lines: no words, no review notes, no line left with nothing but its comma.
    val plain = lines.map { REVIEWED.replace(WORDED.replace(it, ""), "") }.filter { it.trim() !in setOf("", ",") }
    val loops = mutableListOf<Any?>()
    var at = 0
    while (at < plain.size) {
        val end = if (looping(plain[at]) && !plain[at].endsWith("{}")) closing(plain, at) else at
        // A loop over a list an answer holds counts, and one over members that acts.
        val loop = plain.subList(at, end + 1)
        val counts = loop.first().trimStart().startsWith(LIST_LOOP) || loop.any { ACT in it }
        if (end > at && counts) loops.add(loop.toList())
        at = end + 1
    }
    return loops
}

/** Where the block [lines] open at [from] closes: the next line that is its indent and a brace. */
private fun closing(lines: List<String>, from: Int): Int {
    val close = lines[from].takeWhile { it == ' ' } + "}"
    return (from + 1 until lines.size).firstOrNull { lines[it] == close } ?: lines.lastIndex
}

/** Whether [line] opens a loop: `eachIn(` over a list an answer holds, or `each(` over members. */
private fun looping(line: String): Boolean = line.trimStart().let { it.startsWith(LIST_LOOP) || it.startsWith(EACH) }

private const val LOOP = "for-each"
private const val LIST_LOOP = "eachIn("
private const val EACH = "each("
private const val ACT = "act("

/**
 * Whether any act at [members], however deep, sends a value read from a member the loop is at ([scope], the steps
 * that visited them) through an entry of a list by its place, the second run of hoops: the run's choice of entry,
 * which at a member listing fewer, or more, would be another entry, or none. A value an input gave is read from the
 * input, whatever else it matched: 2 L of water is the volume asked for, not a bed's count of hoops.
 */
internal fun byPlace(members: List<Walked.Selection>, scope: Set<Int>): Boolean = members.any { visit ->
    // A follow's title names the link, which a loop goes through by its relation: no value a script sends.
    visit.step.values.filterKeys { !(visit.step.follows && it == "title") }.values.any { info ->
        val from = info.map()["from"].list()
        from.none { it.map().containsKey("input") } && from.any { source ->
            // Only a member a script reads again counts: never an embedded resource's, which it doesn't (Sources.kt).
            val pointer = source.map()["pointer"]?.toString().orEmpty()
            (source.map()["step"] as? Number)?.toInt() in scope && PLACED.containsMatchIn(pointer) &&
                UNREAD.none { pointer.startsWith(it) }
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
    loops: (T) -> List<Any?>,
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
    // Alike but for loops over lists some answers held empty; where two wrote such a loop, the same one.
    val most = written?.takeIf { all -> all.map { same(it.second) }.distinct().size == 1 }
        ?.takeIf { all -> all.map { loops(it.second) }.filter { it.isNotEmpty() }.distinct().size <= 1 }
        ?.maxBy { it.second.toString().length }?.first
    return if (loop != null && most != null) loop to most else null
}

/** A pointer through an entry of a list by its place: `/hoops/1/run`. */
private val PLACED = Regex("""/\d+(/|$)""")

/** Members a script doesn't read with state: the address's own, and embedded resources'. */
private val UNREAD = listOf("/hr:", "/_embedded/")

/** A note a Kotlin script carries on a value the reasoner chose: `// review: …, asked "…"`. */
private val REVIEWED = Regex("""\s*// review: .*$""")

private val WORDS = setOf("intent", "inferred", "from-intent")
private val WORDED = Regex("""(,\s*)?\b(?:intent|inferred|fromIntent) = (?:"(?:\\.|[^"\\])*"|""${'"'}.*?""${'"'})""")
