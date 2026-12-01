package heart.cli.generate

/**
 * A goal run's detours, left out of the script made from it (spec/PLAN-PLAIN-TEXT-RUN.md): a selection, with what
 * is nested in it, that changed nothing, waited for nothing, checked nothing, and gave no later step a value. A
 * planner looks around as it goes; the script does only what the goal needed. A script's own run keeps every
 * selection, as its author wrote it.
 */
internal object Detours {
    /** The link a list names each of its members by (RFC 6573). */
    private const val ITEM = "item"

    fun trimmed(root: Node, capture: Capture): Node {
        val used = used(capture) + named(capture)
        val scope = { step: Step -> SCOPES.any { it in capture.marks(step) } }
        told = { step -> capture.toldEach(step) != null }
        prune(root, used, { capture.marks(it)["scenario"] != null }, scope, inScope = false)
        return root
    }

    /** Whether the goal's words a follow served say to go through each of what its relation links. */
    private var told: (Step) -> Boolean = { false }

    /**
     * A scenario's selections are never a detour: in a smoke test, reading is the test (goal-scenarios.feature). Nor
     * is a party entered or a reply waited on, nor anything done there (goal-rise.feature): following the links an
     * answer hands over is what the wait was for.
     */
    private fun prune(
        node: Node,
        used: Set<Int>,
        scenario: (Step) -> Boolean,
        scope: (Step) -> Boolean,
        inScope: Boolean,
    ) {
        val members = members(node, used)
        if (!inScope) {
            node.children.removeAll { it !in members && !needed(it, used) && !scenario(it.step) && !scope(it.step) }
        }
        node.children.forEach { prune(it, used, scenario, scope, inScope || scope(it.step)) }
    }

    /**
     * The members of a list [node]'s answer linked, by its items or by a relation of its own (a bed's runs, sb:run),
     * when the run opened every one of them and acted in one at least: each is kept, acted on or not, so the script
     * goes through the list each time it runs. A run that opened some of them only looked around.
     */
    private fun members(node: Node, used: Set<Int>): Set<Node> =
        node.children.filter { it.step.follows && it.step.relation != null }.groupBy { it.step.relation }
            .flatMap { (rel, visits) ->
                val listed = if (rel == ITEM) node.step.items else node.step.linked[rel].orEmpty()
                val opened = visits.mapNotNull { it.step.chose["title"]?.toString() }.toSet()
                // Every one; or some, where the goal's words say to go through each of them.
                val some = visits.any { told(it.step) } && listed.containsAll(opened)
                val every = listed.isNotEmpty() && (opened == listed.toSet() || some)
                if (every && visits.any { needed(it, used) }) visits else emptyList()
            }.toSet()

    private fun needed(node: Node, used: Set<Int>): Boolean = steps(node).any { it.number in used || acts(it) }

    private fun steps(node: Node): Sequence<Step> = sequenceOf(node.step) + node.children.asSequence().flatMap(::steps)

    /** Whether [step] did something a script must do again: an act that changes, a wait, a check. */
    private fun acts(step: Step): Boolean = step.say == "until" || step.say == "check" ||
        (!step.follows && step.relation != null && step.chose["method"]?.toString()?.uppercase() != "GET")

    /**
     * The steps a goal's step named `as NAME` where another of its steps names NAME (`{pr}`, `${pr.@self}`): what
     * they led to is read by that name, though no value of it is sent.
     */
    private fun named(capture: Capture): Set<Int> {
        val marks = capture.steps.associateWith { capture.marks(it) }
        return marks.filter { (step, own) ->
            val name = own["as"]?.toString() ?: return@filter false
            val mention = Regex("""\{$name[.}]""")
            marks.any { (other, its) -> other.line != step.line && its.values.any { mention.containsMatchIn("$it") } }
        }.keys.map { it.number }.toSet()
    }

    /**
     * The steps a later value is read from, as the generator binds it: an input wins; else, for a value sent, the
     * resource it is sent from; else the earliest answer.
     */
    private fun used(capture: Capture): Set<Int> {
        val sources = Sources(capture)
        fun read(from: List<*>, own: Int?): List<Int> {
            if (from.any { it.map()["input"] != null }) return emptyList()
            val parts = from.flatMap { it.map()["parts"].map().values }.filter { it.map()["input"] == null }
            return listOfNotNull(sources.first(from, own = own)?.first) +
                parts.mapNotNull { sources.first(listOf(it))?.first }
        }
        return capture.steps.flatMap { step ->
            step.values.values.flatMap { read(it.map()["from"].list(), sources.own(step)) } +
                step.slots.values.flatMap { read(it.map()["from"].list(), null) }
        }.toSet()
    }
}
