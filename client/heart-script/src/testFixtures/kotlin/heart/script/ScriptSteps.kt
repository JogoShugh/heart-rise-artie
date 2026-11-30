package heart.script

import heart.script.host.ScriptHost
import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import javax.script.ScriptException
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Steps for the script DSL's features: a scripted service, and real scripts run against it. An add-on's
 * features reuse them, adding its package to [imports] and reading the [run] and where it [stopped].
 */
class ScriptSteps {
    val service = ScriptedService()
    private var script = ""

    /** The packages every script imports, as a script host would. */
    val imports = mutableListOf("heart.script.*")
    var run = Run()
        private set
    var stopped: ScriptStopped? = null
        private set
    private val answers = ArrayDeque<Pair<String, String>>()
    private val askedOfPerson = mutableListOf<String>()

    @Given("a service holds these resources")
    fun resources(table: DataTable) = table.asMaps().forEach { row ->
        service.resources[row.getValue("address")] =
            mapOf("title" to row.getValue("title"), "state" to (row["state"] ?: ""))
    }

    @Given("these forms")
    fun forms(table: DataTable) = table.asMaps().forEach {
        service.forms +=
            Form(it.getValue("at"), it.getValue("relation"), it.getValue("leads to"), it.getValue("outcome"))
    }

    @Given("these links")
    fun links(table: DataTable) = table.asMaps().forEach {
        service.links +=
            Link(it.getValue("at"), it.getValue("relation"), it["title"]?.ifEmpty { null }, it.getValue("to"))
    }

    @Given("the server will refuse {string} at {string} as stale: {string}")
    fun refuseStale(rel: String, at: String, detail: String) {
        service.refusals["$rel at $at"] = Answer.Refused(Refusal.Stale, Side.SERVER, detail)
    }

    @Given("the server will refuse {string} at {string} as stale {int} times: {string}")
    fun refuseStaleTimes(rel: String, at: String, times: Int, detail: String) {
        refuseStale(rel, at, detail)
        service.refusedTimes["$rel at $at"] = times
    }

    @Given("the server answers, in order")
    fun answersInOrder(table: DataTable) = table.asMaps().forEach {
        val headers = it["etag"]?.takeIf { etag -> etag.isNotBlank() }?.let { etag -> mapOf("ETag" to etag) }.orEmpty()
        service.answers.addLast(
            "${it.getValue("method")} ${it.getValue("url")}" to
                Received(it.getValue("status").toInt(), headers, it.getValue("body")),
        )
    }

    @Then("the bare calls carried these headers")
    fun carried(table: DataTable) {
        val names = table.asLists().first().drop(1)
        val expected = table.asMaps().map { row -> listOf(row.getValue("call")) + names.map { row[it].orEmpty() } }
        val sent = service.sentHeaders.map { (call, headers) -> listOf(call) + names.map { headers[it].orEmpty() } }
        assertEquals(expected, sent)
    }

    @Given("{string} becomes {string} after {int} more reads")
    fun settles(address: String, state: String, reads: Int) {
        service.settles[address] = reads to state
    }

    @Given("the script is")
    fun theScript(text: String) {
        script = text
    }

    @When("this script runs")
    fun runs(text: String) {
        script = text
        execute(Run(navigator = { service }, pause = {}))
    }

    /** A script held as data, allowed a reasoner, falling back to its words where [fallsBack] says yes. */
    @When("this script held as data runs, allowed a reasoner, falling back to its words: {word}")
    fun runsAsDataFallingBack(fallsBack: String, text: String) {
        val with = Run(navigator = { service }, pause = {})
        with.reasoning = true
        with.fallsBack = fallsBack == "yes"
        runsAsData(text, with)
    }

    /** A script held as data (spec/PLAN-KEPT-SCRIPTS-AS-DATA.md), made step by step, with no engine. */
    @When("this script held as data runs")
    fun runsAsData(text: String) = runsAsData(text, Run(navigator = { service }, pause = {}))

    /** The replies the host keeps, given to each run (rise.feature); null when it keeps none. */
    var replies: Replies? = null

    private fun runsAsData(text: String, with: Run) {
        with.replies = replies
        run = with
        Run.current = with
        try {
            runData(org.yaml.snakeyaml.Yaml().load(text))
        } catch (e: ScriptStopped) {
            stopped = e
        }
    }

    @When("the script runs unattended, given")
    fun unattended(table: DataTable) = runUnattended(table, reasoning = false)

    /** The script run with [table]'s inputs, unattended; a reasoner allowed when [reasoning]. */
    fun runUnattended(table: DataTable, reasoning: Boolean) =
        execute(Run(inputs(table), navigator = { service }, pause = {}).also { it.reasoning = reasoning })

    @When("the script runs interactively, given")
    fun interactively(table: DataTable) {
        run = Run(inputs(table), interactive = true, prompt = ::answer, navigator = { service }, pause = {})
    }

    @When("the person answers, in order")
    fun personAnswers(table: DataTable) {
        table.asMaps().forEach { answers.addLast(it.getValue("asked") to it.getValue("answer")) }
        execute(run)
    }

    @When("the script's inputs are listed")
    fun listed() = execute(Run(listing = true, navigator = { service }, pause = {}))

    @Then("the script finished")
    fun finished() = assertEquals(null, stopped?.message)

    @Then("the script stopped at step {int}, {string}: {}")
    fun stoppedAt(step: Int, what: String, reason: String) {
        val stop = checkNotNull(stopped) { "the script finished" }
        assertEquals("$step \"$what\" $reason", "${stop.step} ${stop.what} ${stop.reason}")
    }

    @Then("the script stopped before its first request: {}")
    fun stoppedBefore(reason: String) {
        val stop = checkNotNull(stopped) { "the script finished" }
        assertEquals("0 \"${reason.removeSurrounding("\"")}\"", "${stop.step} \"${stop.reason}\"")
    }

    @Then("the client was asked, in order")
    fun askedInOrder(table: DataTable) = assertEquals(
        table.asMaps().map { it.getValue("call") to it.getValue("what") },
        service.asked,
    )

    @Then("the client's acts and reasons, joined, are {string}")
    fun actsAndReasons(joined: String) = assertEquals(
        joined,
        service.asked.filter { it.first in setOf("act", "reason") }.joinToString("; ") { "${it.first} ${it.second}" },
    )

    @Then("the client was asked nothing")
    fun askedNothing() = assertEquals(emptyList(), service.asked)

    @Then("the script noted {string}")
    fun noted(note: String) = assertTrue(note in run.notes, "notes: ${run.notes}")

    @Then("the script's notes, joined, are {string}")
    fun notesJoined(notes: String) = assertEquals(notes, run.notes.joinToString("; "))

    @Then("the script noted, in order")
    fun notedInOrder(table: DataTable) = assertEquals(table.asMaps().map { it.getValue("note") }, run.notes)

    @Then("the run says these defaults were used")
    fun defaults(table: DataTable) = assertEquals(
        table.asMaps().map { it.getValue("question") to it.getValue("default") },
        run.defaultsUsed,
    )

    @Then("they are")
    fun inputsAre(table: DataTable) = assertEquals(
        table.asMaps().map { listOf(it["input"], it["kind"], it["default"].orEmpty(), it["question"].orEmpty()) },
        run.declared.map { listOf(it.name, it.kind, it.default.orEmpty(), it.question.orEmpty()) },
    )

    @Given("the reasoner chooses")
    fun reasonerChooses(table: DataTable) = table.asMaps().forEach { row ->
        val fields = kotlinx.serialization.json.Json.parseToJsonElement(row.getValue("fields"))
            as kotlinx.serialization.json.JsonObject
        service.reasons[row.getValue("intent")] = Choice(
            row.getValue("relation"),
            fields.mapValues { (_, v) -> (v as kotlinx.serialization.json.JsonPrimitive).content },
            follow = row.getValue("selection") == "follow",
        )
    }

    @Given("the reasoner chooses, citing where each value came from")
    fun reasonerChoosesCiting(table: DataTable) = table.asMaps().forEach { row ->
        fun strings(column: String) = (kotlinx.serialization.json.Json.parseToJsonElement(row.getValue(column))
            as kotlinx.serialization.json.JsonObject)
            .mapValues { (_, v) -> (v as kotlinx.serialization.json.JsonPrimitive).content }
        service.reasons[row.getValue("intent")] = Choice(
            row.getValue("relation"),
            strings("fields"),
            follow = row.getValue("selection") == "follow",
            sources = strings("sources"),
        )
    }

    @Given("the reasoner chooses, by the state it holds")
    fun reasonerChoosesHolding(table: DataTable) = table.asMaps().forEach { row ->
        val fields = kotlinx.serialization.json.Json.parseToJsonElement(row.getValue("fields"))
            as kotlinx.serialization.json.JsonObject
        service.reasonsHolding[row.getValue("intent") to row.getValue("holding")] = Choice(
            row.getValue("relation"),
            fields.mapValues { (_, v) -> (v as kotlinx.serialization.json.JsonPrimitive).content },
            follow = row.getValue("selection") == "follow",
        )
    }

    @Given("the reasoner asks, by the state it holds")
    fun reasonerAsksHolding(table: DataTable) = table.asMaps().forEach { row ->
        service.asksHolding[row.getValue("intent") to row.getValue("holding")] = row.getValue("question")
    }

    @Given("the reasoner, told the words are not offered yet, chooses")
    fun reasonerChoosesToward(table: DataTable) = table.asMaps().forEach { row ->
        service.towardHolding[row.getValue("intent") to row.getValue("holding")] =
            Choice(row.getValue("relation"), follow = row.getValue("selection") == "follow")
    }

    @Given("the reasoner, told the words are not offered yet, asks")
    fun reasonerAsksToward(table: DataTable) = table.asMaps().forEach { row ->
        service.towardAsks[row.getValue("intent") to row.getValue("holding")] = row.getValue("question")
    }

    @Given("the server says why {string} is not offered: {string}")
    fun whyNot(rel: String, why: String) {
        service.whyNot[rel] = why
    }

    @Then("the reasoner was told, besides the words, in order")
    fun reasonerTold(table: DataTable) = assertEquals(table.asMaps().map { it.getValue("told") }, service.told)

    @Given("the reasoner writes")
    fun reasonerWrites(table: DataTable) = table.asMaps().forEach {
        service.writes[it.getValue("intent")] = it.getValue("words")
    }

    @When("this script runs, allowed a reasoner, each pause moving the clock {int} seconds")
    fun runsOnAClock(seconds: Int, text: String) {
        script = text
        var now = java.time.Instant.parse("2026-01-01T00:00:00Z")
        val run = Run(navigator = { service }, pause = { now = now.plusSeconds(seconds.toLong()) })
        run.clock = { now }
        run.reasoning = true
        execute(run)
    }

    @When("this script runs, allowed a reasoner, falling back to its words: {word}")
    fun runsFallingBack(fallsBack: String, text: String) {
        script = text
        execute(Run(navigator = { service }, pause = {}).also { it.reasoning = true; it.fallsBack = fallsBack == "yes" })
    }

    @Given("the client will refuse {string} at {string} by its guard: {string}")
    fun refuseByGuard(rel: String, at: String, detail: String) {
        service.refusals["$rel at $at"] = Answer.Refused(Refusal.Guard, Side.CLIENT, detail)
    }

    @When("this script runs, allowed a reasoner")
    fun runsReasoning(text: String) {
        script = text
        execute(Run(navigator = { service }, pause = {}).also { it.reasoning = true })
    }

    @Then("trace step {int} is an intent, whose values are")
    fun intentValues(step: Int, table: DataTable) {
        assertEquals("intent", traced(step).asked.mode)
        traceValues(step, table)
    }

    @When("this script runs, written to a trace")
    fun runsTraced(text: String) = runs(text)

    @Then("the trace has these steps")
    fun traceSteps(table: DataTable) = assertEquals(
        table.asMaps().map { listOf(it["step"], it["say"], it["outcome"], it["at"]) },
        run.trace.mapIndexed { i, s -> listOf("${i + 1}", s.asked.say, s.outcome, s.address) },
    )

    @Then("trace step {int} keeps the intent {string}")
    fun traceIntent(step: Int, words: String) {
        // The trace's YAML, one document a step after the run's own; the intent is a top-level member, as written.
        val documents = run.traceYaml().split(Regex("(?m)^---$")).filter { it.isNotBlank() }
        val intent = Regex("(?m)^intent: (.*)$").find(documents[step])?.groupValues?.get(1)
        assertEquals(words, intent?.removeSurrounding("'")?.removeSurrounding("\""), documents[step])
    }

    @Then("the trace's steps keep these words")
    fun traceWords(table: DataTable) {
        val documents = run.traceYaml().split(Regex("(?m)^---$")).filter { it.isNotBlank() }
        fun member(document: String, name: String) = Regex("(?m)^$name: (.*)$").find(document)?.groupValues?.get(1)
            ?.removeSurrounding("'")?.removeSurrounding("\"").orEmpty()
        val says = documents.drop(1).mapIndexed { i, d -> "${i + 1}: ${member(d, "say")}" }.joinToString("; ")
        table.asMaps().forEach { row ->
            val document = documents[row.getValue("step").toInt()]
            assertEquals(row["intent"].orEmpty(), member(document, "intent"), says)
            assertEquals(row["inferred"].orEmpty(), member(document, "inferred"), says)
            row["fromIntent"]?.let { assertEquals(it, member(document, "fromIntent"), says) }
        }
    }

    @Then("trace step {int}'s values are")
    fun traceValues(step: Int, table: DataTable) = assertEquals(
        table.asMaps().associate { it.getValue("name") to it.getValue("value") },
        traced(step).asked.params.mapValues { (_, v) -> v.toString() },
    )

    @Then("trace step {int} holds {int} data fields, {int} forms and {int} links")
    fun traceHolds(step: Int, fields: Int, forms: Int, links: Int) {
        val now = checkNotNull(traced(step).now) { "trace step $step holds nothing" }
        assertEquals(listOf(fields, forms, links), listOf(now.state.size, now.offered.size, now.links.size))
    }

    @Then("every trace step has when it began and how long it took")
    fun traceTimes() {
        val json = kotlinx.serialization.json.Json.parseToJsonElement(run.traceJson())
        val steps = (json as kotlinx.serialization.json.JsonObject).getValue("steps")
            as kotlinx.serialization.json.JsonArray
        assertEquals(run.trace.size, steps.size)
        steps.forEach { step ->
            val fields = step as kotlinx.serialization.json.JsonObject
            assertTrue(java.time.Instant.parse(fields.getValue("at").toString().trim('"')) <= java.time.Instant.now())
            assertTrue(fields.getValue("ms").toString().toLong() >= 0, "ms: ${fields["ms"]}")
        }
    }

    @Then("trace step {int} was refused as {string}, by {string}: {string}")
    fun traceRefused(step: Int, kind: String, by: String, detail: String) {
        val refused = checkNotNull(traced(step).refused) { "trace step $step was not refused" }
        assertEquals(listOf(kind, by, detail), listOf(refused.kind.words, refused.by.words, refused.detail))
    }

    private fun traced(step: Int): TraceStep = run.trace[step - 1]

    private fun answer(question: String, default: String?): String {
        askedOfPerson += question
        val (asked, answer) = answers.removeFirst()
        assertEquals(asked, question, "the person was asked something else")
        return answer.ifEmpty { default.orEmpty() }
    }

    private fun inputs(table: DataTable): Map<String, String> =
        table.asMaps().associate { it.getValue("input") to it.getValue("value") }

    /** Runs the script as a script: Kotlin's script engine, the DSL imported, the run current. */
    private fun execute(with: Run) {
        run = with
        with.source = script
        Run.current = with
        val engine = ScriptHost.engine(imports)
        try {
            engine.eval(script)
        } catch (e: ScriptException) {
            val causes = generateSequence(e as Throwable) { it.cause }
            stopped = causes.filterIsInstance<ScriptStopped>().firstOrNull()
            // A script that failed on its own, not stopped by a step: kept, for a feature to say so.
            if (stopped == null) failed = causes.last().message ?: throw e
        } catch (e: ScriptStopped) {
            stopped = e
        }
    }

    /** Why the script failed on its own (an error in it, not a step's stop); null when it didn't. */
    var failed: String? = null

    @Then("the script failed: {string}")
    fun scriptFailed(message: String) = assertEquals(message, failed)
}
