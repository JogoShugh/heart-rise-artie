package heart.cli.generate

/**
 * The list [block] went through, every member it links opened by that link, when each member's steps, written by
 * [write] at whichever member the loop is at, come out the same as every other's ([same] tells): each garden a plan
 * links searched for its own beds, and each bed found watered. The loop, and the steps once, as the first member's;
 * null when [block] is anything else, a member was chosen by an input's title ([chosen]), or one member's steps differ.
 */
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
    val written = loop?.let { members.map { member -> write(loop, member) } }
    return written?.takeIf { all -> all.map(same).distinct().size == 1 }?.let { loop to it.first() }
}
