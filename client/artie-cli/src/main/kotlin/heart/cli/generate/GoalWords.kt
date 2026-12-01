package heart.cli.generate

/*
 * What the goal's words say of a value the model sent. A goal run's acts each serve a line of the person's goal; a
 * value that line names is the person's, though the model sent it, and a script sends it with nothing to review.
 */

/**
 * Whether [value] is a truth the goal's words [step] served name by its [field], so the person's, not the model's:
 * frostTender true, where the goal says "each bed its sb:find-beds finds frostTender". Never one they say is not.
 */
internal fun Capture.goalNames(step: Step, field: String, value: Any?): Boolean {
    val named = Regex("""(?<!\bnot )(?<!\bno )\b${Regex.escape(field)}\b""")
    return value?.toString() == "true" && named.containsMatchIn(words(step))
}

/**
 * The relation [step] followed, when the goal's words it served say to go through each of what that relation links:
 * "for each run the bed links (sb:run)". The run may have opened only some, the ones it had something to do at; the
 * words say the script goes through them all, settled once.
 */
internal fun Capture.toldEach(step: Step): String? = step.relation?.takeIf { step.follows }?.takeIf { rel ->
    Regex("""\b(?:each|every)\b[^.;]*?\(${Regex.escape(rel)}\)""").containsMatchIn(words(step))
}

/** The goal's words [step] served. */
private fun Capture.words(step: Step): String =
    listOfNotNull(step.fromIntent, marks(step)["fromIntent"]).joinToString(" ")
