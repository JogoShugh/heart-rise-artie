package heart.cli.generate

/**
 * [block]'s statements in passes (gardens-twice.trace.yaml): each run of follows of one relation, one after another,
 * that opens every member the resource links by it once, two at least, is a block of its own, as a list the run went
 * through; every other statement is one on its own. A plan's gardens watered, then mulched, are two passes, each a
 * loop. Null when no pass is found, or the whole block is one.
 */
internal fun passes(block: Block): List<Block>? {
    val statements = block.statements
    val parts = mutableListOf<List<Walked>>()
    var at = 0
    while (at < statements.size) {
        val size = passAt(block, at)
        parts += statements.subList(at, at + size)
        at += size
    }
    return parts.takeIf { it.size > 1 && it.any { part -> part.size > 1 } }
        ?.map { Block(emptyList(), null, it, block.listed, block.opener, block.linked) }
}

/** How many statements of [block] the pass that begins at [at] holds: every member its relation links, else one. */
private fun passAt(block: Block, at: Int): Int {
    val first = block.statements[at] as? Walked.Selection
    val rel = first?.step?.relation?.takeIf { first.call == Call.Follow }
    val titles = rel?.let { if (it == "item") block.listed else block.linked[it].orEmpty() }.orEmpty()
    val window = block.statements.drop(at).take(titles.size).filterIsInstance<Walked.Selection>()
    val whole = titles.size >= 2 && window.size == titles.size &&
        window.all { it.call == Call.Follow && it.step.relation == rel } &&
        window.map(::title).let { it.distinct().size == it.size && it.toSet() == titles.toSet() }
    return if (whole) titles.size else 1
}
