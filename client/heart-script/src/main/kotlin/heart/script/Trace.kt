package heart.script

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant

/**
 * One step of a run, in the heart-run-report trace format: when it began
 * and how long it took, what was asked as a sentence with `{name}` for each
 * value, the outcome by meaning, where the client then was ([address], for
 * the report only) and what it held there. No protocol in it.
 */
class TraceStep(
    val began: Began,
    val asked: Asked,
    /** The outcome by meaning; `gone` where a read again found the resource an act of the run had ended. */
    var outcome: String,
    val address: String,
    val now: Representation?,
    val refused: Answer.Refused? = null,
) {
    /** What a test script expected this step to answer, in words (heart-script-test); null when nothing. */
    var expect: String? = null

    /** What an act was for, in a person's words, as its script said (`act(rel, …, intent = …)`); null if none. */
    var intent: String? = null

    /** What an act was for, in words a model inferred (`act(rel, …, inferred = …)`); null when there are none. */
    var inferred: String? = null

    /** The person's words a model's inferred ones serve (`fromIntent = …`); null when there are none. */
    var fromIntent: String? = null

    /** Keeps [said]: a person's words as the intent, a model's as inferred, and the person's they serve. */
    fun said(said: Said) {
        intent = said.intent
        inferred = said.inferred
        fromIntent = said.fromIntent
    }

    /** The script line this step came from, as its author numbers it; null when run outside a script. */
    var line: Int? = null

    /** The line of the block this step ran in; null at the script's top level. */
    var within: Int? = null

    /** The affordance the client used for this step; null when it says nothing, or none was used. */
    var used: Used? = null

    /** What the representation the step chose from offered: its forms and its links' relations. */
    var offered: Representation? = null

    /** Each value sent, with every source it has (Sources). */
    var values: JsonObject? = null

    /** A reason step's template and its slots, when the script's text is known (Sources). */
    var reason: JsonObject? = null

    /** Whether the step opens a block: the script visits what it led to, then comes back. */
    var opens = false

    /** An until that held: what it waited for, as the script wrote it, and how many reads it took. */
    var waited: JsonObject? = null

    /** A reason step's calls to the reasoner's model: what it was asked and what it answered. */
    var model: List<ModelCall> = emptyList()

    /** The exchanges the client made for this step, when it keeps them. */
    var exchanges: List<Exchange> = emptyList()

    /** When a step began, and how long it took. */
    class Began(val at: Instant, val ms: Long)

    /**
     * What a step asked: a sentence with `{name}` for each value, and the values. A script step's sentence
     * names the selection; an intent's ([mode] "intent") is the words as said, its values the choice made.
     */
    class Asked(
        val say: String,
        val params: Map<String, Any?>,
        val mode: String = "script",
        /** Each value as the model said it built it from the state it held ([Choice.sources]). */
        val cited: Map<String, String> = emptyMap(),
    )

    fun json(): JsonObject = buildJsonObject {
        put("at", began.at.toString())
        put("ms", began.ms)
        put("mode", asked.mode)
        put("say", asked.say)
        intent?.let { put("intent", it) }
        inferred?.let { put("inferred", it) }
        fromIntent?.let { put("fromIntent", it) }
        line?.let { put("line", it) }
        within?.let { put("within", it) }
        put("params", JsonObject(asked.params.mapValues { (_, v) -> element(v) }))
        shape().forEach { (name, value) -> put(name, value) }
        put("outcome", outcome)
        expect?.let { put("expect", it) }
        put("address", address)
        now?.let { held ->
            put(
                "now",
                buildJsonObject {
                    put("state", held.state)
                    put("forms", JsonArray(held.offered.map { JsonPrimitive(it) }))
                    put(
                        "links",
                        JsonObject(held.links.mapValues { (_, titles) -> JsonArray(titles.map { element(it) }) })
                    )
                    if (held.embedded.isNotEmpty()) put("embedded", embedded(held.embedded))
                }
            )
        }
        refused?.let { r ->
            put(
                "refused",
                buildJsonObject {
                    put("kind", r.kind.words)
                    put("by", r.by.words)
                    put("detail", r.detail)
                }
            )
        }
    }
}

/** What a step held embedded (SPEC §6.1): by relation, each resource's title and state. */
internal fun embedded(byRel: Map<String, List<Embedded>>): JsonObject = JsonObject(
    byRel.mapValues { (_, resources) ->
        JsonArray(
            resources.map {
                buildJsonObject {
                    put("title", element(it.title))
                    put("state", it.state)
                }
            }
        )
    },
)

/** A step the script itself takes, with no request: a check, or an act it refuses from the manifest. */
internal fun Run.record(
    asked: TraceStep.Asked,
    outcome: String,
    held: Representation,
    refused: Answer.Refused? = null,
) {
    val now = held.takeIf { refused == null }
    traced(TraceStep(TraceStep.Began(Instant.now(), 0), asked, outcome, held.address, now, refused))
}

/** What selecting the form [rel] with [fields] asks, whether it is sent or refused before it is. */
internal fun actAsked(rel: String, fields: Map<String, Any?>) = TraceStep.Asked(
    "act {relation}" + fields.keys.joinToString("") { ", $it {$it}" },
    mapOf("relation" to rel) + fields,
)

/** What following the link [rel] titled [title] asks, whether it is followed or refused before it is. */
internal fun followAsked(rel: String, title: String?) = TraceStep.Asked(
    "follow {relation}" + (if (title != null) ", titled {title}" else ""),
    mapOf("relation" to rel) + (title?.let { mapOf("title" to it) } ?: emptyMap()),
)

/** A trace's value, as JSON. */
internal fun element(value: Any?): JsonElement = when (value) {
    null -> JsonNull
    is JsonElement -> value
    is Number -> JsonPrimitive(value)
    is Boolean -> JsonPrimitive(value)
    is List<*> -> JsonArray(value.map { element(it) })
    is Map<*, *> -> JsonObject(value.entries.associate { (k, v) -> k.toString() to element(v) })
    else -> JsonPrimitive(value.toString())
}

/** The outcome of [answer], by meaning. */
internal fun outcomeOf(answer: Answer): String = when (answer) {
    is Answer.Done -> "done"
    is Answer.NewResource -> "new resource"
    is Answer.Refused -> "refused"
}

/** A client whose every call is a step of [run]'s trace: so any client's run is traced alike. */
internal class TracingNavigator(private val inner: Navigator, private val run: Run) :
    Navigator, Explains by inner, Reads by Reads.of(inner), Links by Links.of(inner) {
    private var at = ""

    override fun enter(entry: String): Answer =
        traced({ TraceStep.Asked("enter {entry}", mapOf("entry" to entry)) }) { inner.enter(entry) }

    override val entered: String? get() = inner.entered

    override fun act(rel: String, fields: Map<String, Any?>, asOf: String?): Answer =
        traced({ actAsked(rel, fields) }) { inner.act(rel, fields, asOf) }

    override fun follow(rel: String, title: String?): Answer =
        traced({ followAsked(rel, title) }) { inner.follow(rel, title) }

    override fun visit(address: String): Answer =
        traced({ TraceStep.Asked("return to {address}", mapOf("address" to address)) }) {
            unhanded(address) ?: inner.visit(address)
        }

    override fun recall(address: String): Answer =
        traced({ TraceStep.Asked("return to {address}", mapOf("address" to address)) }) {
            unhanded(address) ?: inner.recall(address)
        }

    /**
     * The addresses the server handed over in this run (Fielding's Rule 4): each resource it answered with, the
     * entry's, a new one's Location, and each it embedded. A resource is read again only at one of them.
     */
    private val handed: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** A refusal of [address] when neither the server nor the run's host handed it over; null when one did. */
    private fun unhanded(address: String): Answer.Refused? =
        if (address in handed || run.replied.values.any { it.address == address }) {
            null
        } else {
            Answer.Refused(Refusal.NotOffered, Side.CLIENT, "$address is no address the server handed over in this run")
        }

    /** One intent step: the words, and the choice the reasoner made, known only once it has made it. */
    override fun reason(intent: String, asOf: String?, with: Map<String, Any?>): Reasoned {
        var reasoned: Reasoned? = null
        // What the run tells the reasoner besides the words (a wait gave up, and why) is the reasoner's, not the
        // person's: the trace keeps the words alone.
        val told = run.besides?.let { "$intent. $it" } ?: intent
        val answer = traced({ reasonAsked(intent, reasoned?.chosen) }) {
            inner.reason(told, asOf, with).also { reasoned = it }.answer
        }
        reasoned?.model?.takeIf { it.isNotEmpty() }?.let { run.trace.last().model = it }
        return Reasoned(reasoned?.chosen, answer, reasoned?.model.orEmpty())
    }

    /** Make the [call], and trace it as [asked], read after the call. */
    private fun traced(asked: () -> TraceStep.Asked, call: () -> Answer): Answer {
        val began = Instant.now()
        val started = System.nanoTime()
        val answer = call()
        val now = when (answer) {
            is Answer.Done -> answer.now
            is Answer.NewResource -> answer.now
            is Answer.Refused -> null
        }
        val from = held
        now?.let {
            at = it.address
            held = it
        }
        now?.let {
            handed += it.address
            handed += it.embedded.values.flatten().map { embedded -> embedded.address }
        }
        val ms = (System.nanoTime() - started) / NANOS_PER_MILLI
        val step = TraceStep(TraceStep.Began(began, ms), asked(), outcomeOf(answer), at, now, answer as? Answer.Refused)
        step.used = answer.used
        step.offered = from.takeIf { answer.used != null }
        step.exchanges = inner.exchanges()
        run.traced(step)
        return answer
    }

    /** What the client held before the step: what a selection chose from. */
    private var held: Representation? = null

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
