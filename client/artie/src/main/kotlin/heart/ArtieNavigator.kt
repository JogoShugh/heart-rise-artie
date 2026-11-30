package heart

import heart.script.Answer
import heart.script.Choice
import heart.script.Embedded
import heart.script.Navigator
import heart.script.Reasoned
import heart.script.Refusal
import heart.script.Representation
import heart.script.Side
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * ARTIE as heart-script's client (spec/PLAN-ARTIE-SCRIPTS.md, "Not ARTIE's: a
 * contract"): a script's selections become ARTIE's acts and links, and its
 * refusals the DSL's kinds, each saying whether ARTIE refused it, from the
 * manifest, or the server did. Everything between a selection and the wire
 * stays ARTIE's: targets, methods, validators, bindings, credentials.
 */
class ArtieNavigator(
    private val client: HeartRiseClient,
    /** For `reason(…)` steps; null when the run allows none. */
    private val reasoner: Reasoner? = null,
    /** Why there is no [reasoner], when the run asked for one. */
    private val noReasoner: String = "this client has no reasoner",
    /** Where ARTIE keeps its exchanges for a run's capture; null when the run doesn't ask for them. */
    private val exchangeLog: ExchangeLog? = null,
    /** The script's lock file, held to before each act; null when the run is not guarded. */
    private val guard: ScriptGuard? = null,
    /**
     * The run's guard by name (spec/ideas/off-the-rails.md): `off-the-rails` turns ARTIE's own care off, and
     * `look-then-leap` does once the entry's forms are as the lock file pins them; any other keeps it.
     */
    private val guarding: String? = null,
) : Navigator, heart.script.Writes by ReasonerWriter(reasoner), heart.script.Links by HeldLinks(client) {
    /** The representation ARTIE holds now, as the server sent it, links with their targets; null before the entry. */
    val holding: HeartRepresentation? get() = client.current

    /** Whether this run is off the rails: no lock file, no schema check, no reading again, a 412 stops it. */
    private var offRails = guarding == OFF_THE_RAILS

    /** The lock file, unless the run is off the rails. */
    private val held: ScriptGuard? get() = guard.takeUnless { offRails }

    /** Reading again while the server catches up, before the lock file refuses a form for its set ([CatchUp]). */
    private val catchUp = CatchUp(client) { held }

    override fun exchanges(): List<heart.script.Exchange> = exchangeLog?.taken().orEmpty()

    override val usage: Map<String, Long> get() = (reasoner as? ClaudeReasoner)?.usage?.counts().orEmpty()

    override val model: Map<String, String> get() = (reasoner as? ClaudeReasoner)?.named.orEmpty()

    /** A goal run's planner: Claude's, when the reasoner is (spec/PLAN-PLAIN-TEXT-RUN.md). */
    override fun planner(): heart.script.Planner? = (reasoner as? ClaudeReasoner)?.planner()

    /** Why there is no planner: the reason there is no reasoner, such as where the model key goes. */
    override val noPlanner: String get() = noReasoner

    /** The entry; for look-then-leap, its one look: the entry's forms as pinned, the run leaves the rails. */
    override fun enter(entry: String): Answer = answer("entry") { client.enter(entry) }.also {
        if (guarding == LOOK_THEN_LEAP) {
            guard?.look(client.current)?.let { (leaps, said) ->
                offRails = leaps
                entered = said
            }
        }
    }

    /** Which way look-then-leap went, once the entry is entered; null for any other guard. */
    override var entered: String? = null
        private set

    /**
     * The lock file first: a form that is not the one pinned is the guard's refusal, whatever its fields. Then the
     * fields are checked against the form's schema (SPEC §6.3), as ARTIE's reasoner path does: a value the schema
     * doesn't allow is refused here, by the client. Either way nothing is sent.
     */
    override fun act(rel: String, fields: Map<String, Any?>, asOf: String?): Answer {
        val body = JsonObject(fields.mapValues { (_, v) -> json(v) })
        (client as? ArtieClient)?.asOf = asOf
        if (held?.waiting(client.current, rel) == true) catchUp.until(rel)
        val used = UsedAffordances.form(reading(client), rel, body, held, client.sendsValidators)
        val form = client.current?.affordance(rel)
        val read = client.current?.state
        // Off the rails, the body goes as it is: the server checks it, the client doesn't.
        val violations = form?.takeUnless { offRails }?.let { SchemaCheck.violations(body, it.schema) }.orEmpty()
        val send = {
            answer(rel) { client.act(rel, body) }.let {
                if (it is Answer.Done && client.broughtIntoBeing) Answer.NewResource(it.now) else it
            }
        }
        val answered = held?.refusal(client.current, rel, body)
            ?: violations.takeIf { it.isNotEmpty() }
                ?.let { Answer.Refused(Refusal.InvalidInput, Side.CLIENT, it.joinToString("; ")) }
            ?: send().let { first ->
                // Decided again after a 412: the form still offered, once the server has caught up, the guard holding.
                val holds = {
                    val offered = client.current?.affordance(rel) != null
                    if (offered) catchUp.until(rel)
                    offered && guard?.refusal(client.current, rel, body) == null
                }
                // What the act writes, changed by someone else since it was read: sending it again would overwrite.
                val overwrites = { body.keys.filter { read?.get(it) != client.current?.state?.get(it) } }
                // An act as of a version read before is meant to meet the 412: it is sent once, as written.
                if (offRails || asOf != null) first else decidedAgain(first, holds, overwrites, send)
            }
        return UsedAffordances.with(answered, used)
    }

    override fun follow(rel: String, title: String?): Answer {
        val used = UsedAffordances.link(client.current, rel, title, held)
        // The lock file, before anything is fetched: a refusal here is the guard's, by the client.
        val answered = held?.linkRefusal(client.current, rel, title) ?: answer(rel) { client.follow(rel, title) }
        return UsedAffordances.with(answered, used)
    }

    override fun visit(address: String): Answer = answer(address) { client.enter(address) }

    override val awaiting: (String, kotlin.time.Duration) -> Answer = { address, atMost ->
        answer(address) { client.awaiting(address, atMost.inWholeSeconds) }
    }

    /** Off the rails, the resource as last held, nothing read; else read again. */
    override fun recall(address: String): Answer =
        if (offRails) answer(address) { client.recall(address) } else visit(address)

    override fun why(rel: String): String? = client.explain(rel)

    override fun describe(rel: String): String? = client.describe(rel)

    /**
     * ARTIE's Sync-Reason-Act, once (SPEC §6.8): the reasoner chooses from what is offered, ARTIE checks the
     * choice against the representation and the form's schema, then makes it. A rejected choice is refused here,
     * by the client, and nothing is sent.
     */
    override fun reason(intent: String, asOf: String?, with: Map<String, Any?>): Reasoned {
        (client as? ArtieClient)?.asOf = asOf
        val thinker = reasoner
        val at = client.current?.url
        if (thinker == null || at == null) {
            val why = if (thinker == null) Refusal.NoReasoner to noReasoner else Refusal.NotOffered to "nothing is held"
            return Reasoned(null, Answer.Refused(why.first, Side.CLIENT, why.second))
        }
        var decided: Decision? = null
        val before = client.current
        val rung = client.appliedRung
        val keeps = thinker as? KeepsModelCalls
        keeps?.taken()
        // The step's words were decided from the resource as held now: an act on it changed since is not sent.
        val readAs = before?.etag
        val failed = answer("reason") {
            decided = ArtieAgent(client, thinker).handle(intent, at, readAs, json(with) as JsonObject)
            client.current!!
        }
        val reasoned = when (val d = decided) {
            null -> Reasoned(null, failed)
            is Decision.Acted -> Reasoned(choice(d.selection), done(d.result, client.broughtIntoBeing, client.reaches))
            is Decision.Followed -> Reasoned(choice(d.selection), Answer.Done(representation(d.result, client.reaches)))
            is Decision.Refused -> Reasoned(choice(d.selection), refusal(client, d.selection.affordance, d.refusal))
            is Decision.Rejected -> Reasoned(choice(d.selection), rejected(d.reasons))
            is Decision.Asked -> Reasoned(null, Answer.Refused(Refusal.Unclear, Side.CLIENT, d.question))
            is Decision.Changed -> Reasoned(choice(d.selection), Answer.Refused(Refusal.Stale, Side.CLIENT, CHANGED))
            is Decision.Explained ->
                Reasoned(null, Answer.Refused(Refusal.NotOffered, Side.SERVER, d.reason ?: "no reason given"))
            is Decision.Selected -> error("ARTIE makes every choice it accepts")
        }
        // The affordance the reasoner's choice used, as the representation it chose from offered it.
        val used = UsedAffordances.chosen(UsedAffordances.Reading(before, rung), decided, client.sendsValidators)
        return Reasoned(reasoned.chosen, UsedAffordances.with(reasoned.answer, used), keeps?.taken().orEmpty())
    }

    private val answer: (String, () -> HeartRepresentation) -> Answer =
        { what, select -> answered(client, what, select) }
}

/** The guards a run may name (spec/ideas/off-the-rails.md), beyond lenient and strict. */
const val OFF_THE_RAILS = "off-the-rails"
const val LOOK_THEN_LEAP = "look-then-leap"

/** Why an act chosen on a resource changed since the step read it was not sent. */
private const val CHANGED = "the resource changed since this step read it; nothing was sent."

/** What [client]'s [select] came to, as the DSL's answer: what it holds, or why it was refused. */
private fun answered(client: HeartRiseClient, what: String, select: () -> HeartRepresentation): Answer = try {
    Answer.Done(representation(select(), client.reaches))
} catch (refused: ActRefused) {
    refusal(client, what, refused)
} catch (refused: AccessRefused) {
    refusal(client, what, refused)
} catch (refused: ReadRefused) {
    val kind = if (refused.notFound) Refusal.NotFound else Refusal.Unreadable
    Answer.Refused(kind, Side.SERVER, refused.message.orEmpty())
} catch (failed: java.io.IOException) {
    // Java's HTTP client says nothing when nothing listens: a ConnectException with no message.
    Answer.Refused(Refusal.Unreachable, Side.CLIENT, failed.message ?: "could not reach the server")
} catch (refused: NoBindingException) {
    // SPEC §6.0 rule 4: a scheme ARTIE has no binding for is refused before anything is sent.
    Answer.Refused(Refusal.NoBinding, Side.CLIENT, refused.message.orEmpty())
} catch (failed: IntegrityException) {
    Answer.Refused(Refusal.IntegrityMismatch, Side.CLIENT, failed.message.orEmpty())
} catch (failed: heart.script.ModelFailed) {
    // The reasoner's model could not answer: the client's own part failed, and nothing was sent.
    Answer.Refused(Refusal.ModelFailed, Side.CLIENT, failed.message.orEmpty())
}

/**
 * A script's act refused 412 ([first]), decided again: ARTIE has read the resource again, and a script's decision
 * is its script, so when the form is still offered and the guard still holds ([holds]), the act is sent once more
 * ([send]), with the new ETag. A second 412, a form no longer offered, a guard that refuses: the first answer stands.
 * A member the act writes that someone else changed since it was read ([overwrites]) is refused, by the client: the
 * script's value sent again would overwrite theirs unseen, the lost update a validator is there to prevent.
 */
private fun decidedAgain(
    first: Answer,
    holds: () -> Boolean,
    overwrites: () -> List<String>,
    send: () -> Answer,
): Answer {
    val stale = first is Answer.Refused && first.kind == Refusal.Stale
    if (!stale || !holds()) return first
    val theirs = overwrites()
    return if (theirs.isEmpty()) {
        send()
    } else {
        val changed = theirs.joinToString(", ")
        Answer.Refused(
            Refusal.Stale,
            Side.CLIENT,
            "since it was read, someone else changed $changed, which this act writes; " +
                "sending it again would overwrite theirs",
        )
    }
}

/** ARTIE's refusals, as the DSL's kinds; a reason the server gave for an absent act is asked of [client]. */
/** What [client] holds now, at the rung the server applied: what a step's record says it chose from. */
private fun reading(client: HeartRiseClient) = UsedAffordances.Reading(client.current, client.appliedRung)

private fun refusal(client: HeartRiseClient, what: String, refused: RuntimeException): Answer.Refused =
    when (refused) {
        // ARTIE refuses an act its manifest lacks with an IllegalStateException; the DSL checks first.
        is StaleAct -> Answer.Refused(Refusal.Stale, Side.SERVER, "the resource changed since it was read")
        is ValidatorRequired ->
            Answer.Refused(Refusal.PreconditionRequired, Side.SERVER, "the act was sent with no validator")
        is IllegalTransition ->
            Answer.Refused(Refusal.NotOffered, Side.SERVER, client.explain(what) ?: "no reason given")
        // The server's 422: the body broke the form's schema, in the server's own check.
        is InvalidPayload -> Answer.Refused(Refusal.InvalidInput, Side.SERVER, refused.violations.joinToString("; "))
        is RuleRefused -> Answer.Refused(Refusal.InvalidInput, Side.SERVER, refused.violations.joinToString("; "))
        is NotAChoice -> Answer.Refused(Refusal.NotAChoice, Side.CLIENT, refused.violations.joinToString("; "))
        // The client's own check of the whole schema, last before sending.
        is OutsideSchema -> Answer.Refused(Refusal.InvalidInput, Side.CLIENT, refused.violations.joinToString("; "))
        is NotAuthenticated -> Answer.Refused(Refusal.NotAuthenticated, Side.SERVER, refused.message.orEmpty())
        is Forbidden -> Answer.Refused(Refusal.Forbidden, Side.SERVER, refused.message.orEmpty())
        else -> throw refused
    }

/** A reasoner's selection, as a script's trace records the choice. */
private fun choice(selection: Selection): Choice? = when (selection) {
    is Selection.Act ->
        Choice(selection.affordance, selection.fields.mapValues { (_, v) -> plain(v) }, sources = selection.sources)
    is Selection.Follow -> Choice(selection.rel, follow = true, title = selection.title)
    else -> null
}

/** What an accepted act led to: a new resource when it brought one into being ([made]). */
private fun done(result: HeartRepresentation, made: Boolean, reaches: (HeartLink) -> Boolean): Answer =
    representation(result, reaches).let { if (made) Answer.NewResource(it) else Answer.Done(it) }

/** A choice ARTIE's checks rejected: not offered when nothing matched it, else input the schema doesn't allow. */
private fun rejected(reasons: List<String>): Answer.Refused {
    val absent = reasons.any { "not in the current manifest" in it || it.startsWith("no ") }
    val kind = if (absent) Refusal.NotOffered else Refusal.InvalidInput
    return Answer.Refused(kind, Side.CLIENT, reasons.joinToString("; "))
}

/** A JSON value, as a script's trace shows it. */
private fun plain(value: JsonElement): Any? {
    val primitive = value as? JsonPrimitive ?: return value.toString()
    return if (primitive.isString) primitive.content else primitive.toString()
}

/**
 * What ARTIE holds, as a script sees it: state, the acts offered, the links by relation and title, and the
 * resources it embeds (SPEC §6.1); and, for a model, only the links it [reaches], `self` and the forms link,
 * ARTIE's plumbing, left out.
 */
private fun representation(held: HeartRepresentation, reaches: (HeartLink) -> Boolean) = Representation(
    address = held.url,
    state = held.state,
    offered = held.affordances.keys,
    links = held.linksByRel.mapValues { (_, links) -> links.map { it.title } },
    embedded = held.embeddedByRel.mapValues { (_, resources) ->
        resources.map { Embedded(it.title, it.state, it.href) }
    },
    followable = held.linksByRel.filterKeys { it != "self" }
        .mapValues { (_, links) -> links.filter { it != held.forms && reaches(it) }.map { it.title } }
        .filterValues { it.isNotEmpty() },
).also { it.validator = held.etag }

/** A script's field value, as JSON. */
private fun json(value: Any?): JsonElement = when (value) {
    null -> JsonNull
    is JsonElement -> value
    is Number -> JsonPrimitive(value)
    is Boolean -> JsonPrimitive(value)
    is List<*> -> JsonArray(value.map { json(it) })
    // An object, such as a RISE envelope's links (rise.feature).
    is Map<*, *> -> JsonObject(value.entries.associate { (name, member) -> name.toString() to json(member) })
    else -> JsonPrimitive(value.toString())
}
