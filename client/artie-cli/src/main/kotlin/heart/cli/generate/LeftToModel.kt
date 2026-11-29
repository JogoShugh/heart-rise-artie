package heart.cli.generate

/**
 * The list [block] went through, every member opened by its item link, that [loop] can't write: its members acted on
 * unlike one another (two covers at one bed, one at another, each worked out from the bed), so no one act fits every
 * member. Each member is left to the model, in the words the run acted on there ([leftStep]). Null when [block] is
 * anything else, or no member was acted on.
 */
internal fun leftToModel(block: Block, chosen: (String) -> Boolean): Loop? =
    pages(block)?.takeUnless { members -> members.any { chosen(title(it)) } }
        ?.takeIf { members -> members.all { it.step.opens } && members.all(::actsOnly) }
        ?.takeIf { members -> members.any { it.block.statements.isNotEmpty() } }
        ?.let { Loop(it, null, block.opener) }

/**
 * A for-each over this loop's members, each left to the model in the words [said] gives for the run's first act on
 * them, acted again until nothing more is asked at that member (intent-repeats.feature): at most twice as often as
 * any member needed.
 */
internal fun Loop.leftStep(said: (Step) -> String): Map<String, Any?> {
    val most = members.maxOf { it.block.statements.size } * 2
    val step = linkedMapOf<String, Any?>("intent" to said(acts.first().step), "reasoned" to true, "repeat" to most)
    return linkedMapOf("for-each" to name, "then" to listOf(step))
}

/** The words of the person's goal [step] served, else the words it was asked in, else what it said. */
internal fun saidAt(capture: Capture, step: Step, names: Set<String>): String =
    words(capture, step, names, emptyList())?.let { it.fromIntent ?: it.intent } ?: step.say

/** Whether [visit] made acts at the member it opened and nothing else: no follow, no list of its own. */
private fun actsOnly(visit: Walked.Selection): Boolean =
    visit.block.statements.all { it is Walked.Selection && it.call == Call.Act && it.block.statements.isEmpty() }
