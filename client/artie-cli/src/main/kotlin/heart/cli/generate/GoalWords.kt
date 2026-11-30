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
    val words = listOfNotNull(step.fromIntent, marks(step)["fromIntent"]).joinToString(" ")
    val named = Regex("""(?<!\bnot )(?<!\bno )\b${Regex.escape(field)}\b""")
    return value?.toString() == "true" && named.containsMatchIn(words)
}
