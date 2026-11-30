package heart.cli.generate

/*
 * Acts made after a search, back at the resource searched, one for each place the search's answer listed
 * (each-in-answer.feature in heart-script): a bed's sb:find-cells answers with the cells to water in toTend and offers
 * no act of its own, so the bed waters them. Written as a loop over that answer's list, a script waters as many places
 * as the search finds when it runs, with no model, and none where it finds nothing.
 */

/** [block]'s statements as written: the [before] ones as they are, then the acts after the search as [entries]. */
internal class Answered(val before: List<Walked>, val entries: Entries)

/**
 * [block] as statements up to a search, then acts made after it, one for each entry of a list its answer held
 * ([entries]): those acts as one loop over that list, of the search's act, and the search keeping nothing the loop
 * reads by an entry's place. Null when [block] ends otherwise.
 */
internal fun answered(block: Block, capture: Capture): Answered? {
    val statements = withoutLookAgain(block.statements)
    // The acts on one form the block ends with, every one made after the search.
    val last = statements.lastOrNull()?.step?.relation
    val acts = statements.takeLastWhile { walked ->
        walked is Walked.Selection && walked.call == Call.Act && walked.block.statements.isEmpty() &&
            walked.step.relation == last
    }
    // The bed read again on the way back from the search's answer is no statement between them.
    val at = statements.dropLast(acts.size).indexOfLast { it !is Walked.Sync }
    val search = (statements.getOrNull(at) as? Walked.Selection)
        ?.takeIf { acts.isNotEmpty() && it.call == Call.Act && it.step.opens }
    val found = search?.let { entries(Block(emptyList(), null, acts), it.step, capture) } ?: return null
    // What the search kept for the acts, read by an entry's place, the loop reads by the entry it is at.
    val inner = search.block
    val keeps = inner.keeps.filterNot { it.step == search.step.number && it.pointer.startsWith("/${found.list}/") }
    val kept = Walked.Selection(
        search.step,
        search.call,
        search.fresh,
        Block(keeps, inner.watched, inner.statements, inner.listed, inner.opener, inner.linked),
    )
    val of = Entries(found.list, found.name, found.fields, found.act, search.step.relation)
    return Answered(statements.take(at) + kept, of)
}

/**
 * [statements] without the search made again after the acts, to see they were done: the same act with the same
 * values as one before it, opening nothing. It only looked, and nothing read its answer (walk 11 of frost night).
 */
private fun withoutLookAgain(statements: List<Walked>): List<Walked> {
    val all = statements.dropLastWhile { it is Walked.Sync }
    val again = all.lastOrNull() as? Walked.Selection
    val looked = again != null && again.block.statements.isEmpty() && all.dropLast(1).any {
        it is Walked.Selection && it.step.relation == again.step.relation && it.step.params == again.step.params
    }
    return if (looked) all.dropLast(1).dropLastWhile { it is Walked.Sync } else statements
}
