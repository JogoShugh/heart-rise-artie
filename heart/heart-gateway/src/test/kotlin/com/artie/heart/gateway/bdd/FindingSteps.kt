package com.artie.heart.gateway.bdd

import com.artie.heart.gateway.fixtures.FindingGateway
import com.artie.heart.gateway.fixtures.SonarIssue
import com.artie.heart.gateway.fixtures.SonarUpstream
import com.artie.heart.gateway.fixtures.VeracodeFinding
import com.artie.heart.gateway.fixtures.VeracodeUpstream
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import io.cucumber.datatable.DataTable
import io.cucumber.java.ParameterType
import io.cucumber.java.en.Given
import io.cucumber.java.en.Then
import io.cucumber.java.en.When
import org.http4k.core.HttpHandler
import org.http4k.core.Method
import org.http4k.core.Request
import org.http4k.core.Response
import org.http4k.core.Status
import org.http4k.core.body.form
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import java.nio.file.Path
import java.util.UUID

/** A security tool's findings, in the finding profile's words, through its gateway (findings.feature). */
class FindingSteps {
    private val sonar = SonarUpstream()
    private val veracode = VeracodeUpstream()
    private val mapper = ObjectMapper()
    private val responses = mutableListOf<Response>()
    private var gateway: HttpHandler? = null
    private val gateways = mutableMapOf<Tool, HttpHandler>()

    /** Each finding the tools hold, in the order given, by its tool and id. */
    private val held = mutableListOf<Pair<Tool, String>>()

    /** Each finding read by its id, by its tool and id: what its tool's gateway answered. */
    private val read = mutableMapOf<Pair<Tool, String>, Response>()

    /** The finding profile, as each tool's gateway serves it. */
    private val profiles = mutableMapOf<Tool, Response>()

    /** The mapping each tool's finding links, as its gateway serves it. */
    private val mappings = mutableMapOf<Tool, JsonNode>()

    /** The profile's ALPS descriptors, by id, as the first gateway serves them. */
    private val descriptors: Map<String, JsonNode>
        get() = mapper.readTree(profiles.values.first().bodyString()).path("alps").path("descriptor")
            .associateBy { it.path("id").asText() }

    private val json: JsonNode get() = mapper.readTree(responses.last().bodyString())

    /** What the lineage server answers every event with. */
    private var lineageAnswer = Status.CREATED

    /** Each request the lineage server was sent, in order, by the tool whose gateway sent it. */
    private val lineageSent = mutableListOf<Pair<Tool, Request>>()

    /** Each event the lineage server was sent, in order, by the tool whose gateway sent it. */
    private val sentEvents: List<Pair<Tool, JsonNode>>
        get() = lineageSent.map { (tool, request) -> tool to mapper.readTree(request.bodyString()) }

    /** The tools a gateway serves findings from. */
    enum class Tool { SonarQube, Veracode }

    @ParameterType("SonarQube|Veracode")
    fun tool(name: String): Tool = Tool.valueOf(name)

    @Given("the {tool} gateway with the shipped connector")
    fun shipped(tool: Tool) {
        val (upstream, connector, url) = shippedFor(tool)
        serving(tool, FindingGateway.handler(upstream, connector, url))
    }

    @Given("each tool's gateway with its shipped connector")
    fun everyShipped() = Tool.entries.forEach(::shipped)

    /** The tool, its shipped connector, and the tool's address, for [tool]'s gateway. */
    private fun shippedFor(tool: Tool): Triple<HttpHandler, Path, String> = when (tool) {
        Tool.SonarQube -> Triple(sonar.handler, Path.of("connectors", "sonarqube"), SONAR)
        Tool.Veracode -> Triple(veracode.handler, Path.of("connectors", "veracode"), VeracodeUpstream.BASE)
    }

    private fun serving(tool: Tool, handler: HttpHandler) {
        gateways[tool] = handler
        gateway = handler
    }

    /** Each tool's gateway, told its connector's folder is [base] and then the folder's own name. */
    @Given("each tool's gateway with its shipped connector, its folder under {string}")
    fun everyShippedAt(base: String) = Tool.entries.forEach { tool ->
        val (upstream, connector, url) = shippedFor(tool)
        serving(tool, FindingGateway.handler(upstream, connector, url, "$base/${connector.fileName}"))
    }

    @When("a client reads each gateway's mapping")
    fun readMappings() = gateways.forEach { (tool, handler) ->
        gateway = handler
        mappings[tool] = mapper.readTree(call(Request(Method.GET, "/mappings/finding")).bodyString())
    }

    @Then("each mapping's job says where its code is")
    fun codeLocation(table: DataTable) = table.asMaps().forEach { row ->
        val facet = mappings.getValue(tool(row.getValue("tool"))).at("/job/facets/sourceCodeLocation")
        assertEquals(row["type"] to row["url"], facet.path("type").asText() to facet.path("url").asText(), "$facet")
    }

    @Then("each mapping's job names the facet's schema {string}")
    fun codeLocationSchema(schema: String) = mappings.forEach { (tool, event) ->
        val facet = event.at("/job/facets/sourceCodeLocation")
        assertEquals(schema, facet.path("_schemaURL").asText(), "$tool: $facet")
        assertTrue(facet.path("_producer").asText().isNotEmpty(), "$tool: $facet")
    }

    @Given("a lineage server that takes OpenLineage events")
    fun lineageServer() {
        lineageAnswer = Status.CREATED
    }

    @Given("a lineage server that answers every event with {int}")
    fun lineageServerDown(code: Int) {
        lineageAnswer = checkNotNull(Status.fromCode(code)) { "no status $code" }
    }

    /** The gateway as it starts: it sends its mapping's lineage to the lineage server, then serves. */
    @When("the {tool} gateway starts with its shipped connector, sending its lineage to the lineage server")
    fun starts(tool: Tool) {
        val (upstream, connector, url) = shippedFor(tool)
        val server: HttpHandler = { request ->
            lineageSent += tool to request
            Response(lineageAnswer)
        }
        serving(tool, FindingGateway.started(upstream, connector, url, server))
    }

    @When("each tool's gateway starts with its shipped connector, sending its lineage to the lineage server")
    fun everyStarts() = Tool.entries.forEach(::starts)

    @Then("the lineage server was sent these events, in order")
    fun sentInOrder(table: DataTable) {
        val expected = table.asMaps().map { listOf(it["tool"], it["job"], it["event type"].orEmpty(), it["schema"]) }
        val said = sentEvents.map { (tool, event) ->
            listOf(
                tool.name,
                event.at("/job/name").asText(),
                event.path("eventType").asText(),
                event.path("schemaURL").asText(),
            )
        }
        assertEquals(expected, said)
    }

    @Then("each event was posted to {string} as {string}")
    fun posted(path: String, type: String) = lineageSent.forEach { (tool, request) ->
        assertEquals(Method.POST to path, request.method to request.uri.path, "$tool")
        assertEquals(type, request.header("Content-Type")?.substringBefore(';')?.trim(), "$tool")
    }

    /** Each gateway's START and COMPLETE name one run, by a UUID, and no two gateways share a run. */
    @Then("each gateway's two run events name one run, a different one for each gateway")
    fun oneRunEach() {
        val runs = sentEvents.filter { it.second.has("run") }
            .groupBy({ it.first }, { it.second.at("/run/runId").asText() })
        assertEquals(gateways.keys, runs.keys)
        runs.forEach { (tool, ids) ->
            assertEquals(2, ids.size, "$tool: $ids")
            assertEquals(1, ids.toSet().size, "$tool: $ids")
            UUID.fromString(ids.first())
        }
        assertEquals(runs.size, runs.values.map { it.first() }.toSet().size, "$runs")
    }

    @Then("each event sent has the inputs and outputs of the mapping its gateway serves")
    fun asServed() = sentEvents.forEach { (tool, event) ->
        gateway = gateways.getValue(tool)
        val served = mapper.readTree(call(Request(Method.GET, "/mappings/finding")).bodyString())
        assertEquals(served.path("inputs"), event.path("inputs"), "$tool")
        assertEquals(served.path("outputs"), event.path("outputs"), "$tool")
    }

    /**
     * Each field's deprecated transformationType and transformationDescription say what its first input field's
     * transformation says: its subtype, and its description when it has one.
     */
    @Then("each output field sent says how it was made in the deprecated members too, as its transformations say")
    fun deprecatedHow(table: DataTable) = table.asMaps().forEach { row ->
        val tool = tool(row.getValue("tool"))
        sentEvents.filter { it.first == tool }.forEach { (_, event) ->
            val field = lineage(event).path(row.getValue("field"))
            val how = field.at("/inputFields/0/transformations/0")
            assertEquals(row["transformationType"], field.path("transformationType").asText(), "$tool $field")
            assertEquals(how.path("subtype").asText(), field.path("transformationType").asText(), "$tool $field")
            assertEquals(how.path("description").asText(null), field.path("transformationDescription").asText(null))
        }
    }

    @Then("the lineage server was sent the job event alone")
    fun jobEventAlone() {
        assertEquals(1, sentEvents.size, "${sentEvents.map { it.second }}")
        assertTrue(sentEvents.single().second.path("eventType").isMissingNode, "${sentEvents.single().second}")
    }

    @Given("the tools hold these findings")
    fun toolsHold(table: DataTable) = table.asMaps().forEach { row ->
        val (status, severity) = row.getValue("status upstream") to row.getValue("severity upstream")
        holds(tool(row.getValue("tool")), row.getValue("id"), status, severity, row["assignee"])
    }

    /**
     * A finding the tool holds. Veracode's status upstream is its status, then its mitigation's, then, if said, its
     * resolution: `OPEN PROPOSED POTENTIAL_FALSE_POSITIVE`.
     */
    @Given("{tool} holds the finding {string}, {string}, of severity {string}")
    fun holds(tool: Tool, id: String, status: String, severity: String) = holds(tool, id, status, severity, null)

    private fun holds(tool: Tool, id: String, status: String, severity: String, assignee: String?) {
        held += tool to id
        when (tool) {
            Tool.SonarQube -> sonar.issues += SonarIssue(id, status, severity, assignee)
            Tool.Veracode -> {
                val words = status.split(' ')
                val finding = VeracodeFinding(id.toLong(), words[0], words[1], severity.toInt())
                words.getOrNull(2)?.let { finding.resolution = it }
                veracode.findings += finding
            }
        }
    }

    @Given("{tool} holds these findings")
    fun holdsThese(tool: Tool, table: DataTable) = table.asMaps().forEach { row ->
        holds(tool, row.getValue("id"), row.getValue("status upstream"), row.getValue("severity upstream"))
    }

    @Given("{tool} lists two findings a page")
    fun twoAPage(tool: Tool) {
        when (tool) {
            Tool.SonarQube -> sonar.pageSize = 2
            Tool.Veracode -> veracode.pageSize = 2
        }
    }

    @When("a client reads the service index through the {tool} gateway")
    fun index(@Suppress("UNUSED_PARAMETER") tool: Tool) = get("/")

    /** The index's link [relation], its one variable filled with [value]: the lookup's path, by the finding's id. */
    @When("a client follows {string} with {string} through the {tool} gateway")
    fun follows(relation: String, value: String, @Suppress("UNUSED_PARAMETER") tool: Tool) {
        get("/")
        get(VARIABLE.replace(link(relation), value))
    }

    /** As [follows], the lookup asked with `Prefer: [preference]` (RFC 7240). */
    @When("a client follows {string} with {string}, preferring {string}, through the {tool} gateway")
    fun followsPreferring(
        relation: String,
        value: String,
        preference: String,
        @Suppress("UNUSED_PARAMETER") tool: Tool,
    ) {
        get("/")
        val lookup = Request(Method.GET, VARIABLE.replace(link(relation), value))
        responses += call(lookup.header("Prefer", preference))
    }

    /** The index's link [relation], its query template filled with [field] as [value]: a search. */
    @When("a client follows {string} with {string} as {string} through the {tool} gateway")
    fun searches(relation: String, field: String, value: String, @Suppress("UNUSED_PARAMETER") tool: Tool) {
        get("/")
        get(Forms.filled(link(relation), mapper.createObjectNode().put(field, value)))
    }

    /** Each finding the tools hold, followed from its gateway's index by "finding:find-by-id". */
    @When("a client reads each finding by its id, through its tool's gateway")
    fun readEach() = held.forEach { (tool, id) ->
        gateway = gateways.getValue(tool)
        follows("finding:find-by-id", id, tool)
        read[tool to id] = responses.last()
    }

    /** Each finding read, its link [relation] followed through its tool's gateway: the mapping it was made by. */
    @When("the client follows each finding's {string} link")
    fun followEach(relation: String) = read.forEach { (finding, response) ->
        val href = mapper.readTree(response.bodyString()).path("_links").path(relation).path("href").asText()
        gateway = gateways.getValue(finding.first)
        val answer = call(Request(Method.GET, href))
        assertEquals(200, answer.status.code, "$href: ${answer.bodyString()}")
        mappings[finding.first] = mapper.readTree(answer.bodyString())
    }

    /** The finding profile, as ALPS, from each tool's gateway. */
    @When("a client reads the finding profile through each gateway")
    fun profiles() = gateways.forEach { (tool, handler) ->
        val request = Request(Method.GET, "/profiles/finding").header("Accept", ALPS)
            .header("Authorization", "Bearer ${FindingGateway.TOKEN}")
        profiles[tool] = handler(request)
    }

    @When("the client sends {string} with {} and the ETag it holds, through the {tool} gateway")
    fun send(key: String, body: String, @Suppress("UNUSED_PARAMETER") tool: Tool) {
        val etag = checkNotNull(responses.last().header("ETag")) { "no ETag on ${responses.last()}" }
        val form = json.path("_forms").path(key)
        check(!form.isMissingNode) { "no form $key in $json" }
        val target = form.path("_links").path("target").path("href").asText()
        val request = Request(Method.valueOf(form.path("method").asText()), target)
            .header("Authorization", "Bearer ${FindingGateway.TOKEN}").header("Accept", HAL)
            .header("If-Match", etag).header("Content-Type", form.path("contentType").asText(JSON)).body(body)
        responses += checkNotNull(gateway)(request)
    }

    @Then("the {tool} gateway answers {int}")
    fun answers(@Suppress("UNUSED_PARAMETER") tool: Tool, code: Int) =
        assertEquals(code, responses.last().status.code, responses.last().bodyString())

    /** The last answer's Preference-Applied names [preference] (RFC 7240 §3). */
    @Then("the answer says it applied the preference {string}")
    fun applied(preference: String) {
        val applied = responses.last().headerValues("Preference-Applied").filterNotNull()
            .flatMap { it.split(',') }.map { it.trim() }
        assertTrue(preference in applied, "Preference-Applied: $applied")
    }

    /** Each relation is a form of the index's, a GET whose target is a URI template (RFC 6570). */
    @Then("the index links these relations to templates")
    fun templates(table: DataTable) = table.asMaps().map { it.getValue("relation") }.forEach { relation ->
        val form = json.path("_forms").path(relation)
        assertEquals("GET", form.path("method").asText(), "$relation in ${json.path("_forms")}")
        assertTrue('{' in form.path("_links").path("target").path("href").asText(), "$relation: $form")
    }

    @Then("the finding holds")
    fun findingHolds(table: DataTable) = table.asMaps().forEach { row ->
        assertEquals(row.getValue("value"), json.at(row.getValue("pointer")).asText(), "${row["pointer"]} in $json")
    }

    /** The search's answer lists exactly these findings, each by its id, the last segment of its address. */
    @Then("the search found these findings")
    fun found(table: DataTable) {
        val items = json.path("_links").path("item").map { it.path("href").asText().substringAfterLast('/') }
        assertEquals(table.asMaps().map { it.getValue("id") }.toSet(), items.toSet(), "$json")
    }

    /** The tool's last POST to [path] carried [sent], encoded as a form or as JSON, as the tool takes it. */
    @Then("{tool} was asked to POST {string} with {}, as {word}")
    fun asked(tool: Tool, path: String, sent: String, encoding: String) {
        val requests = if (tool == Tool.SonarQube) sonar.requests else veracode.requests
        val request = checkNotNull(requests.lastOrNull { it.method == Method.POST && it.uri.path == path }) {
            "$tool was never asked to POST $path; it was asked ${requests.map { "${it.method} ${it.uri}" }}"
        }
        val body = when (encoding) {
            "form" -> {
                val type = request.header("Content-Type").orEmpty()
                assertTrue(type.startsWith(FORM), type)
                mapper.valueToTree(request.form().associate { (name, value) -> name to value })
            }
            else -> mapper.readTree(request.bodyString())
        }
        assertEquals(mapper.readTree(sent), body)
    }

    /**
     * The one finding read from each tool holds, at each row's pointer, the value in that tool's column; a blank
     * cell says it holds nothing there.
     */
    @Then("the findings hold, by tool")
    fun holdByTool(table: DataTable) = table.asMaps().forEach { row ->
        Tool.entries.filter { it.name in row }.forEach { tool ->
            val body = mapper.readTree(read.entries.single { it.key.first == tool }.value.bodyString())
            val at = body.at(row.getValue("pointer"))
            when (val value = row[tool.name]) {
                null -> assertTrue(at.isMissingNode, "$tool ${row["pointer"]} is $at in $body")
                else -> assertEquals(value, at.asText(), "$tool ${row["pointer"]} in $body")
            }
        }
    }

    @Then("the two profiles are the same document")
    fun sameProfile() {
        profiles.values.forEach { assertEquals(200, it.status.code, it.bodyString()) }
        val bodies = profiles.mapValues { it.value.bodyString() }
        assertEquals(1, bodies.values.toSet().size, "$bodies")
    }

    /** The profile's semantic descriptor [type] names these fields, in order, each a semantic descriptor of its own. */
    @Then("the profile's type {string} has these fields")
    fun typeFields(type: String, table: DataTable) {
        val fields = table.asMaps().map { it.getValue("field") }
        val described = checkNotNull(descriptors[type]) { "no descriptor $type in ${descriptors.keys}" }
        assertEquals("semantic", described.path("type").asText(), "$described")
        assertEquals(fields.map { "#$it" }, described.path("descriptor").map { it.path("href").asText() }, "$described")
        fields.forEach { assertEquals("semantic", descriptors[it]?.path("type")?.asText(), "$it in $descriptors") }
    }

    @Then("the profile has these relations")
    fun relations(table: DataTable) = table.asMaps().forEach { row ->
        assertEquals(row["type"], descriptors[row.getValue("relation")]?.path("type")?.asText(), "${descriptors.keys}")
    }

    /** Each relation is a link in `_links` to its href, and an RFC 8288 link of the answer's Link header too. */
    @Then("the finding links these, in its body and in its Link header")
    fun linksThese(table: DataTable) {
        val header = responses.last().headerValues("Link").filterNotNull().joinToString(", ")
        table.asMaps().forEach { row ->
            val (relation, href) = row.getValue("relation") to row.getValue("href")
            assertEquals(href, json.path("_links").path(relation).path("href").asText(), "${json.path("_links")}")
            assertTrue("<$href>; rel=\"$relation\"" in header, "Link: $header")
        }
    }

    /** Each tool's mapping is an OpenLineage 2-0-2 JobEvent (no run): its job, its one input, its one output. */
    @Then("each mapping is an OpenLineage job event")
    fun jobEvents(table: DataTable) = table.asMaps().forEach { row ->
        val event = mappings.getValue(tool(row.getValue("tool")))
        assertTrue(event.path("run").isMissingNode, "a job event has no run: $event")
        assertTrue(event.path("eventTime").asText().isNotEmpty() && event.path("producer").asText().isNotEmpty())
        val named = { node: JsonNode -> node.path("namespace").asText() to node.path("name").asText() }
        assertEquals(row["job namespace"] to row["job name"], named(event.path("job")), "$event")
        assertEquals(listOf(row["input namespace"] to row["input name"]), event.path("inputs").map(named), "$event")
        assertEquals(listOf(row["output namespace"] to row["output name"]), event.path("outputs").map(named), "$event")
    }

    /** The event's schemaURL: OpenLineage's spec, and in it the event's own definition, as lineage servers read it. */
    @Then("each mapping names its schema {string}")
    fun schemaUrl(expected: String) = mappings.forEach { (tool, event) ->
        assertEquals(expected, event.path("schemaURL").asText(), "$tool")
    }

    @Then("each mapping's output has the profile's fields as its schema")
    fun outputSchema(table: DataTable) = mappings.forEach { (tool, event) ->
        val schema = event.path("outputs").path(0).path("facets").path("schema")
        val fields = schema.path("fields").map { it.path("name").asText() to it.path("type").asText() }
        assertEquals(table.asMaps().map { it["field"] to it["type"] }, fields, "$tool: $schema")
    }

    /** Each output field's description is its ALPS descriptor's doc: the profile's own words, from LinkML. */
    @Then("each mapping's output field says what it means, as the profile does")
    fun outputDescriptions() = mappings.forEach { (tool, event) ->
        val fields = event.path("outputs").path(0).path("facets").path("schema").path("fields")
        fields.forEach { field ->
            val name = field.path("name").asText()
            val doc = descriptors[name]?.path("doc")?.path("value")?.asText()
            assertTrue(!doc.isNullOrEmpty(), "$tool $name: no doc in the profile")
            assertEquals(doc, field.path("description").asText(), "$tool $name")
        }
    }

    /** For each tool and field, its column lineage names exactly these input fields, each by its transformation. */
    @Then("each mapping's output fields are made from these input fields")
    fun madeFrom(table: DataTable) = table.asMaps().groupBy { tool(it.getValue("tool")) to it.getValue("field") }
        .forEach { (at, rows) ->
            val (tool, field) = at
            val event = mappings.getValue(tool)
            val input = event.path("inputs").path(0)
            val named = { node: JsonNode -> node.path("namespace").asText() to node.path("name").asText() }
            val said = lineage(event).path(field).path("inputFields").map { from ->
                assertEquals(named(input), named(from), "$tool $field: $from")
                val how = from.path("transformations").path(0)
                listOf(from.path("field").asText(), how.path("type").asText(), how.path("subtype").asText())
            }.toSet()
            assertEquals(rows.map { listOf(it["from"], it["type"], it["subtype"]) }.toSet(), said, "$tool $field")
        }

    @Then("no mapping names an input field for these")
    fun noInput(table: DataTable) = table.asMaps().forEach { row ->
        val fields = lineage(mappings.getValue(tool(row.getValue("tool")))).path(row.getValue("field"))
        assertTrue(fields.path("inputFields").isEmpty, "${row["tool"]} ${row["field"]}: $fields")
    }

    @Then("each mapping's input lists every field the output is made from, as its schema")
    fun inputSchema() = mappings.forEach { (tool, event) ->
        val listed = event.path("inputs").path(0).path("facets").path("schema").path("fields")
            .map { it.path("name").asText() }.toSet()
        val used = lineage(event).properties().flatMap { (_, made) -> made.path("inputFields").toList() }
            .map { it.path("field").asText() }.toSet()
        assertEquals(used, listed, "$tool")
    }

    /** The column lineage of [event]'s output: each output field, with the input fields it is made from. */
    private fun lineage(event: JsonNode): JsonNode = event.path("outputs").path(0).path("facets")
        .path("columnLineage").path("fields")

    @Then("the finding's form {string} says {string}")
    fun formSays(key: String, description: String) =
        assertEquals(description, json.path("_forms").path(key).path("description").asText(), "${json.path("_forms")}")

    /** No finding read has a top-level member but these. */
    @Then("each finding's members are among these")
    fun membersAmong(table: DataTable) {
        val allowed = table.asMaps().map { it.getValue("member") }.toSet()
        read.forEach { (finding, response) ->
            val body = mapper.readTree(response.bodyString())
            assertEquals(emptySet<String>(), body.fieldNames().asSequence().toSet() - allowed, "$finding: $body")
        }
    }

    /**
     * Each finding read offers exactly the acts marked yes for it, and its gateway's explanation gives each act
     * marked no the reason written beside it.
     */
    @Then("each finding offers these acts, and says why the others are absent")
    fun offersEach(table: DataTable) = table.asMaps().groupBy { tool(it.getValue("tool")) to it.getValue("id") }
        .forEach { (finding, rows) ->
            val body = mapper.readTree(read.getValue(finding).bodyString())
            val offered = rows.filter { it["offered"] == "yes" }.map { "finding:${it.getValue("act")}" }.toSet()
            assertEquals(offered, body.path("_forms").fieldNames().asSequence().toSet(), "$finding: $body")
            gateway = gateways.getValue(finding.first)
            val href = body.path("_links").path("hr:unavailable").path("href").asText()
            val reasons = mapper.readTree(call(Request(Method.GET, href)).bodyString()).path("unavailable")
                .associate { it.path("rel").asText().substringAfter('#') to it.path("reason").asText() }
            rows.filter { it["offered"] == "no" }.forEach { row ->
                assertEquals(row["because"], reasons[row.getValue("act")], "$finding ${row["act"]}: $reasons")
            }
        }

    /** The target of the index's form [relation]: a URI template. */
    private fun link(relation: String): String {
        val href = json.path("_forms").path(relation).path("_links").path("target").path("href")
        check(!href.isMissingNode) { "no form $relation in ${json.path("_forms")}" }
        return href.asText()
    }

    private fun get(path: String) {
        responses += call(Request(Method.GET, path))
    }

    private fun call(request: Request): Response = checkNotNull(gateway) { "no gateway yet" }(
        request.header("Authorization", "Bearer ${FindingGateway.TOKEN}").header("Accept", HAL),
    )

    private companion object {
        const val HAL = "application/hal+json"
        const val ALPS = "application/alps+json"
        const val JSON = "application/json"
        const val FORM = "application/x-www-form-urlencoded"
        const val SONAR = "http://localhost:9000"

        /** A lookup's one path variable, as the index's template names it. */
        val VARIABLE = Regex("\\{[^}?]+}")
    }
}
