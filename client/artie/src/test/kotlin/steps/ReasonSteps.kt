package steps

import heart.ArtieAgent
import heart.ClaudeReasoner
import heart.Decision
import heart.HeartResponse
import heart.LinkOffer
import heart.Offer
import heart.Reasoner
import heart.Selection
import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A reasoner that returns scripted selections in turn (the last repeats) and records what it was shown. */
class ScriptedReasoner(private vararg val answers: Selection) : Reasoner {
    val shown = mutableListOf<List<Offer>>()
    val shownLinks = mutableListOf<List<LinkOffer>>()

    /** What it was asked to do, each time, in the words it was given. */
    val intents = mutableListOf<String>()

    override fun reason(intent: String, state: JsonObject, offers: List<Offer>, links: List<LinkOffer>): Selection {
        intents += intent
        shown += offers
        shownLinks += links
        return answers[minOf(shown.size, answers.size) - 1]
    }
}

/** Steps for SPEC §6.8 / §6.10.7: the Reason step and the checks around it. */
class ReasonSteps(private val ctx: ClientContext) {
    private var reasoner: Reasoner? = null
    private var decision: Decision? = null
    private var selection: Selection? = null

    @Given("the reasoner will select {string} with {}")
    fun willSelect(affordance: String, fields: String) {
        reasoner = ScriptedReasoner(Selection.Act(affordance, Json.parseToJsonElement(fields).jsonObject))
    }

    @Given("the reasoner will follow the {string} link")
    fun willFollowUntitled(rel: String) {
        reasoner = ScriptedReasoner(Selection.Follow(rel, null))
    }

    @Given("the reasoner will follow the {string} link titled {string}")
    fun willFollow(rel: String, title: String) {
        reasoner = ScriptedReasoner(Selection.Follow(rel, title))
    }

    @Given("the reasoner will describe {string}, then select {string} with {}")
    fun willDescribeThenSelect(described: String, affordance: String, fields: String) {
        reasoner = ScriptedReasoner(
            Selection.Describe(described),
            Selection.Act(affordance, Json.parseToJsonElement(fields).jsonObject),
        )
    }

    @Given("the reasoner will ask why {string} is not offered")
    fun willAskWhy(affordance: String) {
        reasoner = ScriptedReasoner(Selection.Explain(affordance))
    }

    @Given("the reasoner will ask {string}")
    fun willAsk(question: String) {
        reasoner = ScriptedReasoner(Selection.Clarify(question))
    }

    @Given("the reasoner is Claude, using the ANTHROPIC_API_KEY environment variable")
    fun claude() {
        val key = checkNotNull(System.getenv("ANTHROPIC_API_KEY")) { "ANTHROPIC_API_KEY is not set" }
        reasoner = ClaudeReasoner(heart.HttpTransport(), key)
    }

    @Given("the reasoner is Claude, through the scripted Claude API")
    fun claudeScripted() {
        reasoner = ClaudeReasoner(ctx.transport, "test-key")
    }

    @When("the agent handles {string} at {string}")
    fun handle(intent: String, url: String) {
        decision = agent().handle(intent, ctx.url(url))
        ctx.client.current?.let { ctx.current = it }
        ctx.requestsAfterEnter = ctx.transport.requests.count { it.method == "GET" }
    }

    @When("the agent handles {string} at {string} without acting")
    fun decide(intent: String, url: String) {
        decision = agent().decide(intent, ctx.url(url))
    }

    @Then("the reasoner was shown the offers {string} and no URI or method")
    fun shown(names: String) {
        val offers = (reasoner as ScriptedReasoner).shown.last()
        assertEquals(names.split(',').map { it.trim() }, offers.map { it.name })
        val text = offers.joinToString { it.toString() }
        assertFalse(text.contains("/beds/") || text.contains("POST"), "offers leaked a URI or method: $text")
    }

    @Then("the reasoner was shown the form {string} titled {string} described as {string}")
    fun shownDescribed(name: String, title: String, description: String) {
        val offer = (reasoner as ScriptedReasoner).shown.last().single { it.name == name }
        assertEquals(title, offer.title)
        assertEquals(description, offer.description)
    }

    @Then("the reasoner was shown {string}'s {string} with the choices {string}")
    fun shownChoices(name: String, property: String, choices: String) {
        val offer = (reasoner as ScriptedReasoner).shown.last().single { it.name == name }
        val shown = offer.schema["properties"]?.jsonObject?.get(property)?.jsonObject ?: error("no $property shown")
        val description = shown["description"]?.jsonPrimitive?.content.orEmpty()
        assertTrue(description.endsWith("Choices: $choices"), description)
        assertFalse(shown.containsKey("hr:options"), "the reasoner was shown hr:options: $shown")
    }

    @Then("the reasoner was shown {string}'s {string} as {}")
    fun shownProperty(name: String, property: String, expected: String) {
        val offer = (reasoner as ScriptedReasoner).shown.last().single { it.name == name }
        val shown = offer.schema["properties"]?.jsonObject?.get(property) ?: error("no $property shown")
        assertEquals(Json.parseToJsonElement(expected), shown)
    }

    @Then("the reasoner was last shown {string} with the detail {string}")
    fun shownDetail(name: String, detail: String) {
        val offer = (reasoner as ScriptedReasoner).shown.last().single { it.name == name }
        assertEquals(detail, offer.detail)
    }

    @Then("the reasoner was shown these links and no URI")
    fun shownLinks(table: DataTable) {
        val links = (reasoner as ScriptedReasoner).shownLinks.single()
        assertEquals(table.asMaps(), links.map { mapOf("rel" to it.rel, "title" to it.title) })
        assertFalse(links.toString().contains("/beds"), "links leaked a URI: $links")
    }

    @Then("the reasoner was shown the {string} link titled {string} with the state member {string} as {string}")
    fun shownEmbedded(rel: String, title: String, member: String, value: String) {
        val link = (reasoner as ScriptedReasoner).shownLinks.single().single { it.rel == rel && it.title == title }
        assertEquals(value, link.state?.get(member)?.jsonPrimitive?.content, "$link")
    }

    @Then("the agent followed the link to {string}")
    fun followed(url: String) = assertEquals(url, assertIs<Decision.Followed>(decision).result.url)

    @Then("the agent acted")
    fun acted() = assertIs<Decision.Acted>(decision)

    @Then("the agent rejected the selection because {string}")
    fun rejected(reason: String) {
        val rejected = assertIs<Decision.Rejected>(decision)
        assertTrue(rejected.reasons.any { it.contains(reason) }, "reasons: ${rejected.reasons}")
    }

    @Then("the agent explained {string} as {string}")
    fun explained(affordance: String, reason: String) {
        val explained = assertIs<Decision.Explained>(decision)
        assertEquals(affordance, explained.selection.affordance)
        assertEquals(reason, explained.reason)
    }

    @Then("the agent explained {string} with no reason")
    fun explainedWithoutReason(affordance: String) {
        val explained = assertIs<Decision.Explained>(decision)
        assertEquals(affordance, explained.selection.affordance)
        assertNull(explained.reason)
    }

    @Then("the agent asked {string}")
    fun asked(question: String) = assertEquals(question, assertIs<Decision.Asked>(decision).question)

    @Then("the agent acted on {string} with milliliters {int}")
    fun actedLive(affordance: String, milliliters: Int) {
        val acted = assertIs<Decision.Acted>(decision, "decision: $decision")
        assertEquals(affordance, acted.selection.affordance)
        assertEquals(milliliters, acted.selection.fields["milliliters"]?.jsonPrimitive?.int)
    }

    /** Reads the server's own event log for the bed, apart from ARTIE, so the act is known to have happened. */
    @Then("the server's history of bed {int} ends with {string} of {int} ml")
    fun historyEndsWith(bed: Int, type: String, milliliters: Int) {
        val wire = heart.AuthTransport(ctx.credentials, heart.HttpTransport())
        val response = wire.send(heart.HeartRequest("GET", ctx.url("/beds/$bed/history")))
        val last = Json.parseToJsonElement(response.body).jsonArray.last().jsonObject
        assertEquals(type, last["type"]?.jsonPrimitive?.content, "last event: $last")
        assertEquals(milliliters, last["event"]?.jsonObject?.get("milliliters")?.jsonPrimitive?.int)
    }

    @Then("the reasoner selected {string} with milliliters {int}")
    fun selectedLive(affordance: String, milliliters: Int) {
        val chosen = assertIs<Selection.Act>(assertIs<Decision.Selected>(decision).selection)
        assertEquals(affordance, chosen.affordance)
        assertEquals(milliliters, chosen.fields["milliliters"]?.jsonPrimitive?.int)
    }

    // ---- the Claude reasoner, against the scripted transport ----

    @Given("the Claude API will answer with a tool call selecting {string} with {}")
    fun claudeAnswers(affordance: String, fields: String) = claudeAnswersAt(ClaudeReasoner.ENDPOINT, affordance, fields)

    @Given("the Claude API at {string} will answer with a tool call selecting {string} with {}")
    fun claudeAnswersAt(url: String, affordance: String, fields: String) {
        val body = """{"id":"msg_1","type":"message","role":"assistant","content":[""" +
            """{"type":"tool_use","id":"t1","name":"select","input":""" +
            """{"action":"act","affordance":"$affordance","fields":$fields}}],"stop_reason":"tool_use"}"""
        ctx.transport.respond("POST", url, HeartResponse(OK, emptyMap(), body))
    }

    @When("the Claude reasoner for {string} at {string} reasons about {string} over the manifest of {string}")
    fun claudeReasonsAt(model: String, origin: String, intent: String, url: String) =
        claudeReasonsWith(ClaudeReasoner(ctx.transport, null, model, "$origin/v1/messages"), intent, url)

    @When("the Claude reasoner, allowed {int} tokens an answer, reasons about {string} over the manifest of {string}")
    fun claudeReasonsLong(tokens: Int, intent: String, url: String) =
        claudeReasonsWith(ClaudeReasoner(ctx.transport, "test-key", maxTokens = tokens), intent, url)

    private fun claudeReasonsWith(reasoner: ClaudeReasoner, intent: String, url: String) {
        val synced = ctx.client.enter(ctx.url(url))
        val offers = synced.affordances.values.map { Offer(it.rel, it.schema, it.title, it.description) }
        val links = synced.linksByRel.flatMap { (rel, list) -> list.map { LinkOffer(rel, it.title) } }
        selection = reasoner.reason(intent, synced.state, offers, links)
    }

    @Then("the Claude request asks for at most {int} tokens")
    fun asksForTokens(tokens: Int) = assertEquals(tokens, claudeRequestBody().getValue("max_tokens").jsonPrimitive.int)

    @Then("the request went to {string} naming the model {string}, with no x-api-key header")
    fun wentTo(url: String, model: String) {
        val request = ctx.transport.requests.last { it.url == url }
        val body = Json.parseToJsonElement(request.body.orEmpty()).jsonObject
        assertEquals(model, body["model"]?.jsonPrimitive?.content)
        assertFalse(request.headers.containsKey("x-api-key"), "headers: ${request.headers.keys}")
    }

    @Given("the Claude API will answer {int} with {string}")
    fun claudeFails(status: Int, body: String) =
        ctx.transport.respond("POST", ClaudeReasoner.ENDPOINT, HeartResponse(status, emptyMap(), body))

    @Given("the Claude API will answer with the text {string}")
    fun claudeAnswersInWords(text: String) {
        val body = """{"id":"msg_1","type":"message","role":"assistant","content":[""" +
            """{"type":"text","text":"$text"}],"stop_reason":"end_turn"}"""
        ctx.transport.respond("POST", ClaudeReasoner.ENDPOINT, HeartResponse(OK, emptyMap(), body))
    }

    @Then("the Claude request lets the model choose whether to call the tool")
    fun toolChoiceAuto() =
        assertEquals("auto", claudeRequestBody().getValue("tool_choice").jsonObject["type"]?.jsonPrimitive?.content)

    @Then("the Claude reasoner asked {string}")
    fun claudeAsked(question: String) = assertEquals(question, assertIs<Selection.Clarify>(selection).question)

    @When("the Claude reasoner reasons about {string} over the manifest of {string}")
    fun claudeReasons(intent: String, url: String) {
        val synced = ctx.client.enter(ctx.url(url))
        val offers = synced.affordances.values.map { Offer(it.rel, it.schema, it.title, it.description) }
        val links = synced.linksByRel.flatMap { (rel, list) -> list.map { LinkOffer(rel, it.title) } }
        selection = ClaudeReasoner(ctx.transport, "test-key").reason(intent, synced.state, offers, links)
    }

    @Then("the Claude request has a system prompt and one {string} tool, both marked for prompt caching")
    fun claudePrefix(tool: String) {
        val body = claudeRequestBody()
        val system = body.getValue("system").jsonArray.last().jsonObject
        assertTrue(system.containsKey("cache_control"), "system: $system")
        val tools = body.getValue("tools").jsonArray
        assertEquals(1, tools.size)
        assertEquals(tool, tools.single().jsonObject.getValue("name").jsonPrimitive.content)
        assertTrue(tools.single().jsonObject.containsKey("cache_control"), "tool: ${tools.single()}")
    }

    @Then("the Claude request's system prompt says")
    fun claudeSystemSays(table: DataTable) {
        val system = claudeRequestBody().getValue("system").jsonArray.last().jsonObject.getValue("text")
            .jsonPrimitive.content.replace(Regex("\\s+"), " ")
        table.asMaps().map { it.getValue("part") }.forEach { assertTrue(it in system, "no \"$it\" in:\n$system") }
    }

    @Then("the Claude request's last message carries the state, the offers and the intent, in that order")
    fun claudeOrder() {
        val text = claudeRequestBody().getValue("messages").jsonArray.last().jsonObject
            .getValue("content").jsonArray.joinToString { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() }
        val positions = listOf("<state>", "<offers>", "<intent>").map { text.indexOf(it) }
        assertTrue(positions.all { it >= 0 } && positions == positions.sorted(), "order $positions in: $text")
    }

    @Given("the Claude API will answer with a tool call following the {string} link titled {string}")
    fun claudeFollows(rel: String, title: String) {
        val body = """{"id":"msg_1","type":"message","role":"assistant","content":[""" +
            """{"type":"tool_use","id":"t1","name":"select","input":""" +
            """{"action":"follow","rel":"$rel","title":"$title"}}],"stop_reason":"tool_use"}"""
        ctx.transport.respond("POST", ClaudeReasoner.ENDPOINT, HeartResponse(OK, emptyMap(), body))
    }

    @Given("the Claude API will answer with a tool call describing {string}")
    fun claudeDescribes(affordance: String) {
        val body = """{"id":"msg_1","type":"message","role":"assistant","content":[""" +
            """{"type":"tool_use","id":"t1","name":"select","input":""" +
            """{"action":"describe","affordance":"$affordance"}}],"stop_reason":"tool_use"}"""
        ctx.transport.respond("POST", ClaudeReasoner.ENDPOINT, HeartResponse(OK, emptyMap(), body))
    }

    @Then("the Claude request shows these texts")
    fun claudeShowsText(table: DataTable) {
        val raw = ctx.transport.requests.last { it.url == ClaudeReasoner.ENDPOINT }.body.orEmpty()
        table.asMaps().forEach { assertTrue(raw.contains(it.getValue("text")), raw) }
    }

    @Given("the Claude API will answer with a tool call explaining {string}")
    fun claudeExplains(affordance: String) {
        val body = """{"id":"msg_1","type":"message","role":"assistant","content":[""" +
            """{"type":"tool_use","id":"t1","name":"select","input":""" +
            """{"action":"explain","affordance":"$affordance"}}],"stop_reason":"tool_use"}"""
        ctx.transport.respond("POST", ClaudeReasoner.ENDPOINT, HeartResponse(OK, emptyMap(), body))
    }

    @Then("the Claude reasoner chose to explain {string}")
    fun claudeExplained(affordance: String) = assertEquals(Selection.Explain(affordance), selection)

    @Then("the Claude reasoner chose to describe {string}")
    fun claudeDescribed(affordance: String) = assertEquals(Selection.Describe(affordance), selection)

    @Then("the Claude request shows the link {string} titled {string} and no href")
    fun claudeShowsLink(rel: String, title: String) {
        val raw = ctx.transport.requests.last { it.url == ClaudeReasoner.ENDPOINT }.body.orEmpty()
        assertTrue(raw.contains(rel) && raw.contains(title), raw)
        assertFalse(raw.contains("/beds/1") || raw.contains("/beds/2") || raw.contains("href"), raw)
    }

    @Then("the Claude reasoner chose to follow the {string} link titled {string}")
    fun claudeFollowed(rel: String, title: String) =
        assertEquals(Selection.Follow(rel, title), selection)

    @Then("the Claude reasoner chose to follow the {string} link, with no title")
    fun claudeFollowedUntitled(rel: String) = assertEquals(Selection.Follow(rel, null), selection)

    @Then("the Claude request contains no URI from the manifest")
    fun claudeNoUri() {
        val raw = ctx.transport.requests.last { it.url == ClaudeReasoner.ENDPOINT }.body.orEmpty()
        assertFalse(raw.contains("/beds/2/actions") || raw.contains("garden.test"), raw)
    }

    @Given("the Claude API will answer with a tool call citing {}, selecting {string} with {}")
    fun claudeAnswersCiting(sources: String, affordance: String, fields: String) {
        val body = """{"id":"msg_1","type":"message","role":"assistant","content":[""" +
            """{"type":"tool_use","id":"t1","name":"select","input":""" +
            """{"action":"act","affordance":"$affordance","fields":$fields,"sources":$sources}}],""" +
            """"stop_reason":"tool_use"}"""
        ctx.transport.respond("POST", ClaudeReasoner.ENDPOINT, HeartResponse(OK, emptyMap(), body))
    }

    @Then("the Claude reasoner said it built {string} as {string}")
    fun claudeBuilt(field: String, built: String) {
        // Read from the selection as it prints, so the step holds before and after the selection keeps its sources.
        val chosen = assertIs<Selection.Act>(selection).toString()
        assertTrue("$field=$built" in chosen, "selection: $chosen")
    }

    @Then("the Claude reasoner selected {string} with {}")
    fun claudeSelected(affordance: String, fields: String) {
        val chosen = assertIs<Selection.Act>(selection)
        assertEquals(affordance, chosen.affordance)
        assertEquals(Json.parseToJsonElement(fields), chosen.fields)
    }

    private fun agent() = ArtieAgent(ctx.client, checkNotNull(reasoner) { "no reasoner given" })

    private fun claudeRequestBody(): JsonObject =
        Json.parseToJsonElement(ctx.transport.requests.last { it.url == ClaudeReasoner.ENDPOINT }.body.orEmpty())
            .jsonObject

    private companion object {
        const val OK = 200
    }
}
