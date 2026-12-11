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
import org.http4k.core.body.form
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import java.nio.file.Path

/** A security tool's findings, in the finding profile's words, through its gateway (findings.feature). */
class FindingSteps {
    private val sonar = SonarUpstream()
    private val veracode = VeracodeUpstream()
    private val mapper = ObjectMapper()
    private val responses = mutableListOf<Response>()
    private var gateway: HttpHandler? = null

    private val json: JsonNode get() = mapper.readTree(responses.last().bodyString())

    /** The tools a gateway serves findings from. */
    enum class Tool { SonarQube, Veracode }

    @ParameterType("SonarQube|Veracode")
    fun tool(name: String): Tool = Tool.valueOf(name)

    @Given("the {tool} gateway with the shipped connector")
    fun shipped(tool: Tool) {
        gateway = when (tool) {
            Tool.SonarQube -> FindingGateway.handler(sonar.handler, Path.of("connectors", "sonarqube"), SONAR)
            Tool.Veracode ->
                FindingGateway.handler(veracode.handler, Path.of("connectors", "veracode"), VeracodeUpstream.BASE)
        }
    }

    /** A finding the tool holds; Veracode's status upstream is its status, then its mitigation's: `OPEN PROPOSED`. */
    @Given("{tool} holds the finding {string}, {string}, of severity {string}")
    fun holds(tool: Tool, id: String, status: String, severity: String) {
        when (tool) {
            Tool.SonarQube -> sonar.issues += SonarIssue(id, status, severity)
            Tool.Veracode -> {
                val (open, resolution) = status.split(' ')
                veracode.findings += VeracodeFinding(id.toLong(), open, resolution, severity.toInt())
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

    /** The index's link [relation], its query template filled with [field] as [value]: a search. */
    @When("a client follows {string} with {string} as {string} through the {tool} gateway")
    fun searches(relation: String, field: String, value: String, @Suppress("UNUSED_PARAMETER") tool: Tool) {
        get("/")
        get(Forms.filled(link(relation), mapper.createObjectNode().put(field, value)))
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
    @Then("the search found the findings {string}")
    fun found(ids: String) {
        val items = json.path("_links").path("item").map { it.path("href").asText().substringAfterLast('/') }
        assertEquals(ids.split(',').map { it.trim() }.toSet(), items.toSet(), "$json")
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

    @Then("the finding offers {string}")
    fun offers(acts: String) = assertEquals(
        acts.split(',').map { "finding:${it.trim()}" }.toSet(),
        json.path("_forms").fieldNames().asSequence().toSet(),
        "$json",
    )

    @Then("the {tool} gateway says {string} is absent because {string}")
    fun absent(@Suppress("UNUSED_PARAMETER") tool: Tool, key: String, reason: String) {
        val href = json.path("_links").path("hr:unavailable").path("href").asText()
        val explanation = mapper.readTree(call(Request(Method.GET, href)).bodyString())
        val reasons = explanation.path("unavailable")
            .associate { it.path("rel").asText() to it.path("reason").asText() }
        assertEquals(reason, reasons["/profiles/finding#${key.substringAfter(':')}"], "$reasons")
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
        const val JSON = "application/json"
        const val FORM = "application/x-www-form-urlencoded"
        const val SONAR = "http://localhost:9000"

        /** A lookup's one path variable, as the index's template names it. */
        val VARIABLE = Regex("\\{[^}?]+}")
    }
}
