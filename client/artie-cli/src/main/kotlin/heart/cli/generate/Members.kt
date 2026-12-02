package heart.cli.generate

import java.net.URI

/*
 * A list's members a run visited one by one (spec/PLAN-COST-FOLLOWS-STATES.md, step 3): written one by one, by name,
 * a script serves those members alone. A list the run went through, every member of every page, is written as a
 * for-each over it, which goes through every member it lists, page after page, each time the script runs: each member
 * acted on by what it offers (when-offered), or, where each member is a list of its own, gone through the same way.
 * A value the run read from a member and sent inside the loop is read from whichever member the loop is at.
 */

/** The link a list names each of its members by (RFC 6573), as `for-each` follows it. */
private const val ITEM = "item"

/** The link a list names its next page by (RFC 8288), as `for-each` follows it to the list's end. */
private const val NEXT = "next"

/**
 * A list the run went through, page after page: its [members], each opened by its item link, and, when each member
 * is a list of its own, those lists' members gone through the same way ([inner]); null when each holds an act or none.
 */
internal class Loop(
    val members: List<Walked.Selection>,
    val inner: Loop?,
    private val opener: String? = null,
    /** The loop over a list each member holds, when each member's acts are one for each of its entries (Entries.kt). */
    val entries: Entries? = null,
) {
    /**
     * What the loop calls each member, by which the steps inside read it: where its members live, as one of them
     * (`/members/…`, a member; `/loans/…`, a loan); else what the search that made the list names
     * (`staff:search-employees`, an employee); `item` where neither can be told.
     */
    val name: String
        get() {
            // The collection the member's own segment is in: /plans/6/gardens/home/beds/earth, a bed.
            val place = members.first().step.chose["address"]?.toString()
                ?.let { runCatching { URI(it).path }.getOrNull() }?.split('/')?.filter { it.isNotEmpty() }
                ?.let { it.getOrNull(it.size - 2) ?: it.firstOrNull() }
            val searched = opener?.substringAfter(':')?.takeIf { it.startsWith(SEARCH) }?.removePrefix(SEARCH)
            return (place ?: searched)?.let(::one) ?: ITEM
        }

    /** The list [opened] made, as this loop over its [members]. */
    fun openedBy(opened: String?) = Loop(members, inner, opened, entries)

    /** The relation the list links its members by, as the loop follows it: `item`, or one of its own. */
    val follow: String
        get() = members.first().step.relation ?: ITEM

    /**
     * Each member's visit, at every depth, by the name of the loop it is a member of: the steps inside read what the
     * run read from it by that name. A member whose name a loop inside it reuses is hidden there, so it is in none.
     */
    val scope: Map<Int, String>
        get() {
            val inside = inner?.scope.orEmpty()
            return inside + if (name in inside.values) emptyMap() else members.associate { it.step.number to name }
        }

    /** The acts made on the members of the loop at its heart, each with the member it was sent from, in run order. */
    val acts: List<Pair<Walked.Selection, Walked.Selection>>
        get() = inner?.acts ?: members.flatMap { member ->
            member.block.statements.filterIsInstance<Walked.Selection>().map { member to it }
        }

    private companion object {
        const val SEARCH = "search-"
        const val PLURAL_IES = 3

        /** A plural that adds "es" after a hiss: stretches, boxes, branches, wishes, glasses. */
        val SIBILANT_ES = Regex("(?:ch|sh|x|ss|z)es$")

        /** One of [many]: members a member, entries an entry, stretches a stretch. */
        fun one(many: String): String = when {
            many.endsWith("ies") -> many.dropLast(PLURAL_IES) + "y"
            SIBILANT_ES.containsMatchIn(many) -> many.dropLast(2)
            many.endsWith("s") -> many.dropLast(1)
            else -> many
        }
    }
}

/**
 * The list [block] went through, as one loop: every member of its page, and of each page after it the run reached by
 * its next link, opened by its item link; each holding an act or none, each act sending what every other on its form
 * sent, or a list of its own gone through the same way. Null when [block] is anything else, and it is written as the
 * run made it: a page the run picked some members of, or a member [chosen] by its title, as an input gave it.
 */
internal fun loop(block: Block, chosen: (String) -> Boolean): Loop? =
    pages(block)?.takeUnless { members -> members.any { chosen(title(it)) } }?.let(::over)?.openedBy(block.opener)
        ?.takeIf(::alike)

/** The acts made on [members], one for each form, in the order the run first made them. */
internal fun cases(members: List<Walked.Selection>): List<Walked.Selection> =
    members.flatMap { it.block.statements }.filterIsInstance<Walked.Selection>().distinctBy { it.step.relation }

/** [members] as one loop: each holding an act or none, alike; or each a list of its own, or nothing, gone through. */
private fun over(members: List<Walked.Selection>): Loop? = when {
    members.isEmpty() || !members.all(::opened) -> null
    members.all(::acted) -> Loop(members, null)
    else -> listsOf(members)?.let(::over)?.let { Loop(members, it) }
}

/** The members of the lists [members] are, all together; null when one holds anything but a list. */
private fun listsOf(members: List<Walked.Selection>): List<Walked.Selection>? {
    // Within a loop, a member's list may hold one: Venus links one run, Earth two, and the loop goes through each.
    val lists = members.filter { it.block.statements.isNotEmpty() }.map { pages(it.block, within = true) }
    return if (lists.any { it == null }) null else lists.filterNotNull().flatten()
}

/**
 * The members [block]'s page and the pages after it list, when the run opened every one of them and followed the next
 * page from the last; null otherwise. [within] a loop, one member by a relation of its own is a list.
 */
internal fun pages(block: Block, within: Boolean = false): List<Walked.Selection>? {
    val selections = block.statements.filterIsInstance<Walked.Selection>()
        .takeIf { it.isNotEmpty() && it.size == block.statements.size }
    val next = selections?.last()?.takeIf { it.call == Call.Follow && it.step.relation == NEXT }
    val page = selections?.let { if (next == null) it else it.dropLast(1) }?.takeIf { every(block, it, within) }
    val rest = next?.let { pages(it.block, within) }
    return if (page == null || next != null && rest == null) null else page + rest.orEmpty()
}

/**
 * Whether [page] is every member [block]'s list links, all by one relation: its items, or the links of a relation of
 * its own (a plan's gardens, `sb:garden`), two at least, as a list has; items where the list isn't known, two at least.
 */
private fun every(block: Block, page: List<Walked.Selection>, within: Boolean): Boolean {
    val rel = page.firstOrNull()?.step?.relation
    val titles = page.map(::title).toSet()
    // Each member a relation of its own links once: a run through them twice is two passes (Passes.kt), not one
    // list. Items may share a title, as two copies of one book on loan do.
    val once = rel == ITEM || titles.size == page.size
    val followed = page.all { it.call == Call.Follow && it.step.relation == rel }
    return rel != null && rel != NEXT && once && followed && when {
        rel == ITEM && block.listed.isEmpty() -> page.size >= 2
        rel == ITEM -> titles == block.listed.toSet()
        else -> page.size >= (if (within) 1 else 2) && block.linked.goneThrough(rel, titles)
    }
}

/** Whether [visit] opened a member by the link its list names it by, keeping nothing from it. */
internal fun opened(visit: Walked.Selection): Boolean =
    visit.call == Call.Follow && visit.step.opens && visit.block.keeps.isEmpty()

/** Whether [visit] made one act at the member it opened, or none. */
private fun acted(visit: Walked.Selection): Boolean {
    val inside = visit.block.statements
    val act = inside.singleOrNull() as? Walked.Selection
    return inside.isEmpty() || act != null && act.call == Call.Act && act.block.statements.isEmpty()
}

/**
 * Whether every act on the same form of [loop] sent what every other sent, but its form: the same value, or the same
 * member of the member of a loop it is in, read by the loop's name and the member's pointer.
 */
private fun alike(loop: Loop): Boolean {
    val scope = loop.scope
    if (byPlace(loop.members, scope.keys)) return false
    // A value an input gave is the input's, whatever a member happened to hold: frost cloth asked for, though a bed's
    // other run already lies under it. Else it is read where the bindings read it (rule 2.3, Sources.kt): at the
    // member the act was sent from first, a stretch's first column from the stretch, though the bed's cells hold it
    // too; then at a member of a loop it is in.
    fun sent(own: Int, step: Step): Map<*, *> = (step.params - "relation").mapValues { (field, value) ->
        val from = step.values[field].map()["from"].list()
        val read = readIn(from, own, scope.keys)
        from.firstNotNullOfOrNull { it.map()["input"] } ?: read?.let { (at, pointer) -> scope[at] + pointer } ?: value
    }
    return loop.acts.groupBy { it.second.step.relation }.values.all { same ->
        same.map { (member, act) -> sent(member.step.number, act.step) }.distinct().size == 1
    }
}

/** The title [visit] followed its item link by. */
internal fun title(visit: Walked.Selection): String = visit.step.params["title"]?.toString().orEmpty()
