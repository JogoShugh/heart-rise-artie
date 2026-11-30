package heart.cli.generate

/*
 * The acts a run made at one resource, one for each entry of a list it holds (each-in-list.feature): a bed covered
 * once for each run of hoops it lists, each cover's place read from that run. Written as a loop over the list, a
 * script makes as many acts as the resource lists when it runs, with no model to work out how many or where.
 */

/**
 * A loop over the list a resource holds as [list], each entry kept as [name]: its [act] made once for each, each of
 * [fields] read from the entry's member it names (`location` from `run`), the act's other values as the run sent.
 */
internal class Entries(
    val list: String,
    val name: String,
    val fields: Map<String, String>,
    val act: Walked.Selection,
    /** The act whose last answer holds the list, read back where it was made (Answered.kt); null for the resource's. */
    val of: String? = null,
) {
    /** What a script held as data sends as [field], read from the entry the loop is at: `${hoop.run}`. */
    fun reference(field: String): String = "\${$name.${fields.getValue(field).replace('/', '.')}}"

    /** What a Kotlin script sends as [field], read from the entry the loop is at: `hoop["run"]`. */
    fun read(field: String): String = fields.getValue(field).let { member ->
        "$name[${KotlinText.quoted(if ('/' in member) "/$member" else member)}]"
    }

    /**
     * The loop as data, its act [made] as a script held as data writes the run's first: each field read from an entry
     * read from the entry the loop is at, and no words but the person's, which the act served, nor a check of what one
     * entry's act changed.
     */
    fun data(made: Map<String, Any?>): Map<String, Any?> {
        val act = made.filterKeys { it != "inferred" && it != "intent" && it != "then" }.toMutableMap()
        act["fields"] = (made["fields"] as? Map<*, *>).orEmpty().mapKeys { it.key.toString() }
            .mapValues { (field, value) -> if (field in fields) reference(field) else value }
        return linkedMapOf<String, Any?>("for-each" to name, "in" to list).also { loop ->
            of?.let { loop["of"] = it }
            loop["then"] = listOf(act)
        }
    }

    /** Whether [other] makes the same act from the same members of the same list. */
    fun same(other: Entries): Boolean =
        list == other.list && of == other.of && fields == other.fields &&
            act.step.relation == other.act.step.relation
}

/**
 * [block]'s acts as one loop over a list the resource [holder] led to holds: every statement an act on the same form,
 * none opening a block; each sending, as some field, a member of entry i of the same list, i its place among the
 * acts; as many acts as the list held; every other value the same in all. Null when [block] is anything else.
 */
internal fun entries(block: Block, holder: Step, capture: Capture): Entries? {
    val acts = block.statements.filterIsInstance<Walked.Selection>()
        .takeIf { it.isNotEmpty() && it.size == block.statements.size }
        ?.takeIf { all -> all.all { it.call == Call.Act && it.block.statements.isEmpty() } }
        ?.takeIf { all -> all.map { it.step.relation }.distinct().size == 1 }
    val read = acts?.mapIndexed { i, act -> entryFields(act.step, holder, i, Sources(capture)) }.orEmpty()
    // Each list the acts could be one for each entry of: its fields, the same in every act, from that list alone.
    val lists = read.flatMap { found -> found.flatMap { (_, from) -> from.map { it.first } } }.distinct()
        .mapNotNull { list ->
            val fields = read.map { found ->
                found.mapNotNull { (field, from) -> from.firstOrNull { it.first == list }?.let { field to it.second } }
                    .toMap()
            }.distinct().singleOrNull()?.takeIf { it.isNotEmpty() }
            val size = (holder.read("/$list") as? List<*>)?.size
            val others = acts?.map { act -> act.step.params.filterKeys { it != "relation" && it !in fields.orEmpty() } }
            fields?.takeIf { size == acts?.size && others?.distinct()?.size == 1 }?.let { list to it }
        }
    // Where two lists fit, the one the goal's words the act served name; else the one the model's reasons for the acts
    // name, as it walked (Venus's openToFrost lists columns 1 to 4); else the first. Settled once, here.
    val goal = acts?.firstOrNull()?.step?.let { listOfNotNull(it.fromIntent, capture.marks(it)["fromIntent"]) }
        .orEmpty().joinToString(" ")
    val reasons = acts.orEmpty().mapNotNull { capture.why(it.step) }.joinToString(" ")
    val (list, fields) = named(lists, goal) ?: named(lists, reasons) ?: lists.firstOrNull() ?: return null
    return Entries(list, one(list), fields, checkNotNull(acts).first())
}

/**
 * Of [lists], the one [words] say the acts are in (cover each run the bed lists in uncovered); else the one they
 * name. Null when they name none.
 */
private fun <T> named(lists: List<Pair<String, T>>, words: String): Pair<String, T>? {
    fun said(list: String, before: String) = Regex("$before\\b${Regex.escape(list)}\\b").containsMatchIn(words)
    return lists.firstOrNull { said(it.first, "\\bin (?:its |the )?`?") } ?: lists.firstOrNull { said(it.first, "") }
}

/**
 * This loop, its members each acting once for each entry of the list they hold, as data: a for-each over the members,
 * and in each a for-each over its list, as [data] writes it.
 */
internal fun Loop.entered(data: (Entries) -> Map<String, Any?>): List<Map<String, Any?>> {
    val inner = checkNotNull(entries) { "a loop over members, not over a list they hold" }
    return listOf(opening(listOf(data(inner))))
}

/**
 * The same loop as Kotlin, at [depth]: `each` over the members, and in each `eachIn` over its list, its act sending
 * each field read from an entry from the entry the loop is at, every other value as [arguments] write the run's.
 */
internal fun Loop.enteredKotlin(depth: Int, arguments: (Step) -> List<Argument>): List<String> {
    val inner = checkNotNull(entries) { "a loop over members, not over a list they hold" }
    val pad = "    ".repeat(depth)
    return listOf("$pad$each {") + inner.kotlin(depth + 1, arguments) + "$pad}"
}

/**
 * This loop over a list as Kotlin, at [depth]: `eachIn` over the list, its act sending each field read from an entry
 * from the entry the loop is at, every other value as [arguments] write the run's.
 */
internal fun Entries.kotlin(depth: Int, arguments: (Step) -> List<Argument>): List<String> {
    val pad = "    ".repeat(depth)
    val pairs = arguments(act.step).map { argument ->
        val value = if (argument.field in fields) read(argument.field) else argument.expression
        "$pad        ${KotlinText.quoted(argument.field)} to $value"
    }
    val sent = pairs.mapIndexed { i, pair -> if (i < pairs.lastIndex) "$pair," else pair }
    return listOf(
        "${pad}eachIn(${KotlinText.quoted(name)}, ${KotlinText.quoted(list)}" +
            (of?.let { ", of = ${KotlinText.quoted(it)}" } ?: "") + ") { $name ->",
        "$pad    act(",
        "$pad        ${KotlinText.quoted(act.step.relation.orEmpty())},",
    ) + sent + listOf("$pad    )", "$pad}")
}

/** The loop as data opens it, by the name its members are kept by, following [Loop.follow] when it is not item. */
internal fun Loop.opening(then: List<Any?>): Map<String, Any?> = linkedMapOf<String, Any?>("for-each" to name).also {
    if (follow != "item") it["follow"] = follow
    it["then"] = then
}

/** The loop as Kotlin opens it: `each("bed")`, or `each("garden", "sb:garden")` by a relation of its own. */
internal val Loop.each: String
    get() = "each(${KotlinText.quoted(name)}" +
        (if (follow != "item") ", ${KotlinText.quoted(follow)}" else "") + ")"

/**
 * The list [block] went through, as one loop whose members each act once for each entry of a list they hold, the
 * same act from the same members of it ([listed]); a member that acted on none, such as a bed with no hoops, is one
 * the loop's list was empty at. Null when [block] is anything else.
 */
internal fun listLoop(block: Block, chosen: (String) -> Boolean, capture: Capture): Loop? =
    pages(block)?.takeUnless { members -> members.any { chosen(title(it)) } }
        ?.takeIf { members -> members.all(::opened) }
        ?.let { members -> listed(members, capture)?.let { Loop(members, null, block.opener, it) } }

/**
 * The loop over a list each of [members] holds, when every member the run acted on made one ([entries]) and they
 * make the same act from the same members; the first member's. Null when any acted otherwise, or none acted.
 */
internal fun listed(members: List<Walked.Selection>, capture: Capture): Entries? {
    val acting = members.filter { it.block.statements.isNotEmpty() }
    val each = acting.map { entries(it.block, it.step, capture) }
    val first = each.firstOrNull()
    return first?.takeIf { _ -> each.all { it != null && it.same(first) } }
}

/**
 * Each field [step], the act at [place] among a resource's acts, sent from a member of entry [place] of a list the
 * resource [holder] led to holds, by the list and the entry's member: `location` from `hoops`, `run`.
 */
private fun entryFields(
    step: Step,
    holder: Step,
    place: Int,
    sources: Sources,
): Map<String, List<Pair<String, String>>> =
    step.values.entries.associate { (field, info) ->
        field.toString() to sources.usable(info.map()["from"].list()).mapNotNull { (at, pointer) ->
            ENTRY.matchEntire(pointer)?.destructured?.let { (list, entry, member) ->
                (list to member).takeIf { at == holder.number && entry.toInt() == place }
            }
        }
    }.filterValues { it.isNotEmpty() }

/** One of [many]: hoops a hoop, entries an entry. */
private fun one(many: String): String = when {
    many.endsWith(IES) -> many.dropLast(IES.length) + "y"
    many.endsWith("s") -> many.dropLast(1)
    // A name a Kotlin script can declare too: toWater's entry is toWaterEntry, never to-water-entry.
    else -> "${many}Entry"
}

private const val IES = "ies"

/** A pointer to a member of an entry of a list: `/hoops/0/run`, the list, the entry's place, and the member. */
private val ENTRY = Regex("""^/([^/]+)/(\d+)/(.+)$""")
