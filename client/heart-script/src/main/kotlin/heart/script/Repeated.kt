package heart.script

/** What a reasoner's answer says when the words ask nothing more where it is: it asks, or what it chose isn't there. */
private val NOTHING_MORE = setOf(Refusal.Unclear, Refusal.NotOffered)

/**
 * [said], acted on again at what each act led to, until the reasoner finds nothing more the words ask there (it asks,
 * or what it chose is not offered), at most [times] acts (intent-repeats.feature). A resource that needs nothing ends
 * the step as quietly as one done: each bed covered as often as it holds runs of hoops, none for a bed that holds none.
 */
internal fun Here.repeated(step: Int, said: Said, block: (Here.() -> Unit)?, times: Int) {
    val intent = checkNotNull(said.words)
    if (!run.reasoning) {
        throw ScriptStopped(step, INTENT, "\"act(intent = …) needs a reasoner, and this run has none\"")
    }
    repeat(times) {
        val answer = decided(step, intent).reasoned.answer
        if (answer is Answer.Refused && answer.kind in NOTHING_MORE) return
        go(step, INTENT, answer, block)
    }
}
