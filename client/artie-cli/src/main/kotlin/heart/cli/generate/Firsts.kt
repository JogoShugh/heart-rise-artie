package heart.cli.generate

/** The first of [tries] that gives something; null when none does. */
internal fun <T> firstOf(vararg tries: () -> T?): T? = tries.firstNotNullOfOrNull { it() }

/** [block], what [holder] led to, as [listed] writes a loop over a list it holds ([entries]); else as [otherwise]. */
internal fun <T> entriesOr(
    block: Block,
    holder: Step,
    capture: Capture,
    listed: (Entries) -> T,
    otherwise: () -> T,
): T = entries(block, holder, capture)?.let(listed) ?: otherwise()
