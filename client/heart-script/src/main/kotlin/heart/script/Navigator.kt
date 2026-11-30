package heart.script

import kotlinx.serialization.json.JsonObject
import java.util.ServiceLoader

/**
 * What a HEART client holds now (SPEC §6.8): a resource's state, the acts its
 * manifest offers, by relation, its links, each relation with its links'
 * titles (null for a link with none), and the resources it embeds (SPEC §6.1),
 * by relation. [address] is for the run's record only: a script never sees
 * it, and never names one.
 */
class Representation(
    val address: String,
    val state: JsonObject,
    val offered: Set<String>,
    val links: Map<String, List<String?>>,
    val embedded: Map<String, List<Embedded>> = emptyMap(),
    /**
     * The links the client can follow, by relation and title: what a model is shown. A link it has no binding
     * for, a template that needs values, a link out of HEART: [links] keeps them, as the server sent them.
     */
    val followable: Map<String, List<String?>> = links,
) {
    /**
     * The version the server named this representation by (its ETag), for an act as of it (kept-versions.feature);
     * null when it named none. The client sets it, for the run's record and acts only: a script never reads it.
     */
    var validator: String? = null
}

/**
 * A resource the held one embeds (SPEC §6.1): its title and its state, read in
 * place with no request. It has no forms: to act on it, a script follows its
 * relation by its title. [address] is for the run's record only.
 */
class Embedded(val title: String?, val state: JsonObject, internal val address: String) {
    /** Its state, read by JSON Pointer, as the held resource's is. */
    val read: State get() = State(state)
}

/** The resources the held one embeds under [rel], read in place with no request (SPEC §6.1). */
fun Here.embedded(rel: String): List<Embedded> = held.embedded[rel].orEmpty()

/** Which side refused: the client, before sending anything, or the server. */
enum class Side(val words: String) { CLIENT("the client"), SERVER("the server") }

/** Why a selection was refused, as HEART's core names it (SPEC §6.0), never by a status code. */
enum class Refusal(val words: String) {
    NotOffered("not offered"),
    Stale("stale"),
    InvalidInput("invalid input"),
    PreconditionRequired("precondition required"),
    NotAuthenticated("not authenticated"),
    Forbidden("forbidden"),
    NotFound("not found"),

    /** A read the server answered with an error other than not found: the resource could not be read. */
    Unreadable("unreadable"),
    NotAChoice("not a choice"),
    NoBinding("no binding"),
    IntegrityMismatch("integrity mismatch"),
    Unreachable("unreachable"),
    NoReasoner("no reasoner"),
    Unclear("unclear to the reasoner"),

    /** The model the client reasons or plans with could not answer ([ModelFailed]). */
    ModelFailed("the model failed"),

    /** A script's lock file refused the act: what it is about to use is not what the script was recorded with. */
    Guard("guard"),
}

/**
 * What a script was recorded against, from its lock file (spec/PLAN-SCRIPT-GENERATOR.md): the [rung] it read at,
 * each form's own integrity and the sets it was offered in, by relation, and each link's target template.
 */
class Pins(
    val rung: String? = null,
    val forms: Map<String, FormPin> = emptyMap(),
    val links: Map<String, String> = emptyMap(),
    /**
     * The digest of every form the server declared when the lock file was written, from its index's manifest
     * (spec/ideas/off-the-rails.md): what look-then-leap compares when it looks at everything. Null when not kept.
     */
    val digest: String? = null,
)

/**
 * One form's pin: its own integrity (HAL-SCHEMA-FORMS-HR Rule 10), the affordance sets it was offered in, its
 * [method], which a form that changed must keep for a run to go past it by the values it sends, and its [act]: a
 * digest of the form with its target set aside, so a form the server moved, and changed in nothing else, goes on.
 */
class FormPin(
    val integrity: String?,
    val sets: List<String> = emptyList(),
    val method: String? = null,
    val act: String? = null,
)

/** What came of a selection, in the core's terms (SPEC §6.0); [used], the affordance the client used, if any. */
sealed interface Answer {
    val used: Used?

    /** Done: what the client holds now, the resource's new state or what a link led to. */
    class Done(val now: Representation, override val used: Used? = null) : Answer

    /** The act brought a resource into being, and the client holds it now. */
    class NewResource(val now: Representation, override val used: Used? = null) : Answer

    /** Refused, by [by], with HEART's own reason. */
    class Refused(val kind: Refusal, val by: Side, val detail: String, override val used: Used? = null) : Answer
}

/** A resource the server names by address and integrity (SPEC §6.5): an affordance set, a schema. */
class Pinned(val href: String, val integrity: String?)

/**
 * What a replay checks before it acts (spec/ideas/replay-guards-lenient-strict.md): the [rung] read at, the
 * affordance [set] the form came from, the [form]'s own integrity, its [schema], and the If-Match sent.
 */
// A record names each of its parts once, by name; grouping them would only rename them.
@Suppress("LongParameterList")
class Guard(
    val rung: String? = null,
    val set: Pinned? = null,
    val form: String? = null,
    val schema: Pinned? = null,
    val ifMatch: String? = null,
    /** How a lock file was held to when the act was checked: lenient or strict; null when unguarded. */
    val checked: String? = null,
    /** Whether the lock file pinned nothing for this relation, and a lenient run went on. */
    val unpinned: Boolean = false,
    /** What a lenient run went past: an unchanged form in a set the lock file didn't record, with both sets. */
    val warning: String? = null,
    /**
     * What held the act to the lock file, when it passed: `set`, offered in a set recorded for it, which covers every
     * form in it; `form`, its own integrity alone, its set new or none (a lookup form of the service index);
     * `act`, the form changed only in its target, moved by the server; `values`, the form changed, but kept its
     * method, and what the script sent fits it (`on-change: values`).
     */
    val held: String? = null,
    /** The form's act: a digest of it with its target set aside (its method, content type, pointers and schema). */
    val act: String? = null,
)

/**
 * The affordance a selection used, as the client made it, for the run's record only
 * (spec/PLAN-LINE-BY-LINE-REPORT.md): a form or a link, its relation and title, the method, the [target] as
 * offered (a form's URI template, or a link's href), the [address] requested, the [fields] the form asks for,
 * and what a replay would guard on. A script never reads it.
 */
// A record names each of its parts once, by name; grouping them would only rename them.
@Suppress("LongParameterList")
class Used(
    val kind: String,
    val relation: String,
    val title: String? = null,
    val method: String,
    val target: String,
    val address: String,
    val fields: List<String> = emptyList(),
    val guard: Guard? = null,
    /** Each field's JSON Schema type, as the form's schema says, by name. */
    val types: Map<String, String> = emptyMap(),
)

/**
 * A HEART client, as a script needs it: the contract any client implements
 * to run scripts (spec/PLAN-ARTIE-SCRIPTS.md, "Not ARTIE's: a contract").
 * Each call is a selection or a read, never an address but the entry, or an
 * address the client already holds; the client does the rest: target,
 * method, validator, binding.
 */
interface Navigator : Explains {
    /** The entry's representation: the only address a script knows. */
    fun enter(entry: String): Answer

    /**
     * What the client says of the entry once entered, for the run's notes: look-then-leap's one look, and which
     * way it went (spec/ideas/off-the-rails.md). Null when it says nothing.
     */
    val entered: String? get() = null

    /**
     * Select the form [rel], with [fields]: the client knows whether it reads or acts. [asOf], a version the client
     * held of the resource before, is the one the act goes on, not the one held now (kept-versions.feature).
     */
    fun act(rel: String, fields: Map<String, Any?>, asOf: String? = null): Answer

    /** Select the link [rel] titled [title] (null: the one with no title). */
    fun follow(rel: String, title: String?): Answer

    /** Read again a resource the client held before, at [address]: never one it wasn't given. */
    fun visit(address: String): Answer

    /**
     * The resource at [address] again, where the script reads it again for care, not because the task asks: on
     * leaving a block, and at sync(). A client off the rails (spec/ideas/off-the-rails.md) gives what it last held
     * there, reading nothing; any other reads it again.
     */
    fun recall(address: String): Answer = visit(address)

    /**
     * The resource at [address] again, the server asked to hold the read up to [atMost] while nothing changed since
     * this client last read it (spec/PLAN-LISTENERS.md, slice 6): a watch's poll. A client that can't ask reads it.
     */
    val awaiting: (address: String, atMost: kotlin.time.Duration) -> Answer get() = { address, _ -> visit(address) }

    /**
     * The exchanges the client made since it was last asked, when it keeps them for a run's capture
     * (spec/PLAN-LINE-BY-LINE-REPORT.md): each request as sent and its answer, credentials never in them.
     */
    fun exchanges(): List<Exchange> = emptyList()

    /** What its model calls took, by count: calls, input, output, cache_read, cache_write; empty with no model. */
    val usage: Map<String, Long> get() = emptyMap()

    /** The model its calls went to: its name, and the url it answers at; empty with no model. */
    val model: Map<String, String> get() = emptyMap()

    /** The client's planner for a goal run (spec/PLAN-PLAIN-TEXT-RUN.md); null when it has none. */
    fun planner(): Planner? = null

    /** Why the client has no planner, when it has none: for ARTIE, where the model key goes. */
    val noPlanner: String get() = "this client has no planner"

    /**
     * Hand [intent] to the client's reasoner, which chooses one selection from what the held representation
     * offers; the client checks it and makes it. A client with no reasoner refuses. [asOf], a version the client
     * held before, is the one the act goes on (goal-scenarios.feature). [with], fields the host adds to the act the
     * reasoner chooses: a reply's envelope (goal-rise.feature).
     */
    fun reason(intent: String, asOf: String? = null, with: Map<String, Any?> = emptyMap()): Reasoned =
        Reasoned(null, Answer.Refused(Refusal.NoReasoner, Side.CLIENT, "this client has no reasoner"))
}

/** What a client says about the acts it holds: why one is not offered, and what a relation means. */
interface Explains {
    /** Why the act [rel] is not offered, as the server says (SPEC §6.12); null when it says nothing. */
    fun why(rel: String): String?

    /** What the relation [rel] means, from its profile; null when it says nothing. */
    fun describe(rel: String): String?
}

/**
 * A client that says where a link of what it holds leads, by relation and title: a deployment a build links, given to
 * the script the build links as the address to run it at (goal-rise.feature). Null when there is no such link.
 */
fun interface Links {
    fun href(rel: String, title: String?): String?

    companion object {
        /** Where [navigator]'s links lead, if it says; else nowhere. */
        fun of(navigator: Navigator): Links = navigator as? Links ?: Links { _, _ -> null }
    }
}

/** A client that reads what a link leads to as it is, beside HEART representations (linked-scripts.feature). */
fun interface Reads {
    /**
     * What the link [rel] titled [title] leads to, read as it is, not as a HEART representation: a kept script a
     * party hands over (linked-scripts.feature). Null when there is no such link.
     */
    fun read(rel: String, title: String?): Received?

    companion object {
        /** What [navigator] reads, if it reads; else nothing. */
        fun of(navigator: Navigator): Reads = navigator as? Reads ?: Reads { _, _ -> null }
    }
}

/**
 * A client whose reasoner also writes: a bare script's one reasoned line, where there is no form to choose from,
 * only text to send. [write] gives the words [intent] asks for; null when it wrote nothing.
 */
fun interface Writes {
    fun write(intent: String): String?
}

/**
 * What a reasoner chose: an act on the form [relation] with [fields], or a link [relation] titled [title]. Each of
 * [sources] is a field's value as the model built it, each part it copied from the state it held a JSON Pointer in
 * braces: `{/label}, retired`.
 */
class Choice(
    val relation: String,
    val fields: Map<String, Any?> = emptyMap(),
    val follow: Boolean = false,
    val title: String? = null,
    val sources: Map<String, String> = emptyMap(),
)

/**
 * A reason step's outcome: what was [chosen] (null when nothing was), the [answer] to making it, and each call
 * the client made to its [model] for it, for the run's record.
 */
class Reasoned(val chosen: Choice?, val answer: Answer, val model: List<ModelCall> = emptyList())

/** One exchange a client made: when, how long it took, the request it [sent] and what it [received]. */
class Exchange(val at: java.time.Instant, val ms: Long, val sent: Sent, val received: Received)

/** A request as sent: credentials written `<token>`. */
class Sent(val method: String, val url: String, val headers: Map<String, String>, val body: String?)

/** An answer as received. */
class Received(val status: Int, val headers: Map<String, String>, val body: String?)

/** One call to a reasoner's model: which [model], what it was [asked], and what it [answered]. No key. */
class ModelCall(val model: String?, val asked: String, val answered: String)

/** How a HEART client is found to run scripts: by ServiceLoader, as a JDBC driver is. */
fun interface NavigatorProvider {
    fun navigator(): Navigator

    /** A client made as the run asks ([settings]); a setting a client doesn't support is its own choice. */
    fun navigator(settings: ClientSettings): Navigator = navigator()

    companion object {
        /** The first client on the classpath that provides one, made with [settings]. */
        fun load(settings: ClientSettings = ClientSettings()): Navigator =
            ServiceLoader.load(NavigatorProvider::class.java).firstOrNull()?.navigator(settings)
                ?: error("no HEART client on the classpath provides heart.script.NavigatorProvider")
    }
}

/**
 * What a run asks of the client it is given: the [rung] to read at (L0, L1, L2: SPEC §6.10), and the
 * [reasoner] to use for `act(intent = …)` steps (for ARTIE: `claude`). Null: the client's own choice, or none.
 */
// Settings name each of their parts once, by name, each with its default; grouping them would only rename them.
@Suppress("LongParameterList")
class ClientSettings(
    val rung: String? = null,
    val reasoner: String? = null,
    /** Whether the client keeps its exchanges for the run's capture (`--exchanges`). */
    val exchanges: Boolean = false,
    /** The script's lock file, when it has one; the client checks each act against it before sending. */
    val pins: Pins? = null,
    /** How careful the run is: how it holds to the lock file, and what its acts carry. */
    val guarding: Guarding = Guarding(),
    /** The model the reasoner asks, and where (spec/PLAN-LOCAL-MODEL.md); each null for the client's default. */
    val model: Model = Model(),
    /** The dialect the client asks in, `hal-forms` or `hal-schema-forms`; null for HAL Schema Forms. */
    val dialect: String? = null,
)

/** A run's model (spec/PLAN-LOCAL-MODEL.md): its [name] as its runtime knows it, and the origin it answers at. */
class Model(
    /** `--model`: the name, such as `claude-sonnet-5-5` or `qwen3:30b-a3b-instruct-2507-q4_K_M`. */
    val name: String? = null,
    /** `--model-url`: an origin that serves the Messages API, such as `http://localhost:11434`. */
    val url: String? = null,
    /** `--max-tokens`: the most an answer may run to; a model that thinks before its tool call needs more. */
    val maxTokens: Int? = null,
)

/** How careful a run is (spec/ideas/replay-guards-lenient-strict.md, spec/ideas/off-the-rails.md). */
class Guarding(
    /** How the lock file is held to: "lenient" (the default), "strict", "look-then-leap" or "off-the-rails". */
    val guard: String? = null,
    /**
     * What a lenient run does when a form it uses changed: "refuse" (the default), or "values", act when the form
     * keeps its pinned method and what the script sends fits its new schema.
     */
    val onChange: String? = null,
    /**
     * The validator each act carries (spec/ideas/off-the-rails.md): "last" (the default), the last one the run was
     * given for the resource, or "none", a blind write, which only a server's development switch takes.
     */
    val validators: String? = null,
    /**
     * What look-then-leap's one look compares (spec/ideas/off-the-rails.md): "used" (the default), each form the
     * lock file pins, or "everything", the digest of every form the server declares.
     */
    val look: String? = null,
)
