package heart

import kotlinx.serialization.json.JsonObject

/**
 * What the Reason step is shown of one affordance: its name (a link
 * relation), its title and description, its schema, and, once asked for,
 * the [detail] of its ALPS descriptor. Deliberately no target and no method
 * (SPEC §6.8): a reasoner that is never shown a URI cannot hallucinate one.
 */
data class Offer(
    val name: String,
    val schema: JsonObject,
    val title: String? = null,
    val description: String? = null,
    val detail: String? = null,
)

/**
 * What the Reason step is shown of one link: its relation and title, and,
 * for an embedded resource (SPEC §6.1), its [state]. Deliberately no href,
 * for the same reason as [Offer]: ARTIE follows the link the reasoner names;
 * the reasoner never sees or builds a URI.
 */
data class LinkOffer(val rel: String, val title: String?, val state: JsonObject? = null)

/** The Reason step's entire output space (SPEC §6.8). It has no field for a URI, method, header or precondition. */
sealed interface Selection {
    /**
     * An act on [affordance] with [fields]. Each of [sources] is a field's value as the model says it built it, each
     * part it copied from the state a JSON Pointer in braces (`{/label}, retired`), so a script made from the run
     * reads it there again; never sent.
     */
    data class Act(
        val affordance: String,
        val fields: JsonObject,
        val sources: Map<String, String> = emptyMap(),
    ) : Selection
    data class Follow(val rel: String, val title: String?) : Selection

    /** Ask for an offered form's ALPS descriptor before choosing (SPEC §6.8). Deterministic code fetches it. */
    data class Describe(val affordance: String) : Selection

    /** Ask why an act is not offered (SPEC §6.12). ARTIE answers from the server's explanation; nothing is sent. */
    data class Explain(val affordance: String) : Selection
    data class Clarify(val question: String) : Selection
}

/**
 * A reasoner that keeps each call it makes to its model, for a run's record (spec/PLAN-LINE-BY-LINE-REPORT.md):
 * [taken] hands them over and forgets them.
 */
fun interface KeepsModelCalls {
    fun taken(): List<heart.script.ModelCall>
}

/** L6 (SPEC §6.10.7): intent plus manifest and links in, one selection out. Optional; ARTIE works without one. */
fun interface Reasoner {
    fun reason(intent: String, state: JsonObject, offers: List<Offer>, links: List<LinkOffer>): Selection
}
