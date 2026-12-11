package com.artie.heart.gateway.fixtures

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import org.http4k.core.HttpHandler
import org.http4k.core.Method
import org.http4k.core.Request
import org.http4k.core.Response
import org.http4k.core.Status

/**
 * A finding as the small Veracode keeps it: its issue id, its status (OPEN or CLOSED), the status of a mitigation
 * proposed for it (NONE, PROPOSED, APPROVED or REJECTED), and its severity, 0 to 5.
 */
data class VeracodeFinding(
    val issueId: Long,
    var status: String,
    var resolutionStatus: String,
    val severity: Int,
    var resolution: String = "UNRESOLVED",
    val annotations: MutableList<JsonNode> = mutableListOf(),
)

/**
 * A small Veracode, in memory, for one application, answering its Findings API and Annotations API as Veracode
 * does, at the paths under the application's own address ([BASE]). The findings answer HAL: the page's items in
 * `_embedded.findings`, the next page's absolute address in `_links.next`, paged by `page` (from 0) and `size`,
 * filtered by `severity`. An annotation is a JSON body whose `issue_list` is a string of ids; a mitigation's action
 * only proposes it, and an approver's ACCEPTED or REJECTED decides it. It keeps every request.
 */
class VeracodeUpstream {
    val findings = mutableListOf<VeracodeFinding>()
    val requests = mutableListOf<Request>()

    /** How many findings a page holds when the caller doesn't say; Veracode's own default is 100. */
    var pageSize = DEFAULT_PAGE_SIZE

    private val mapper = ObjectMapper()

    val handler: HttpHandler = { request ->
        requests += request
        when (request.method to request.uri.path) {
            Method.GET to "/findings" -> listed(request)
            Method.POST to "/annotations" -> annotated(request)
            else -> Response(Status.NOT_FOUND)
        }
    }

    private fun listed(request: Request): Response {
        val severity = request.query("severity")?.toInt()
        val matches = findings.filter { severity == null || it.severity == severity }
        val page = request.query("page")?.toInt() ?: 0
        val size = request.query("size")?.toInt() ?: pageSize
        val pages = (matches.size + size - 1) / size
        val body = mapper.createObjectNode()
        body.putObject("_embedded").putArray("findings").addAll(matches.drop(page * size).take(size).map(::json))
        val links = body.putObject("_links")
        links.putObject("self").put("href", "$BASE/findings?page=$page&size=$size")
        if (page + 1 < pages) {
            val filter = severity?.let { "&severity=$it" }.orEmpty()
            links.putObject("next").put("href", "$BASE/findings?page=${page + 1}&size=$size$filter")
        }
        body.putObject("page").put("size", size).put("total_elements", matches.size).put("total_pages", pages)
            .put("number", page)
        return Response(Status.OK).header(CONTENT_TYPE, HAL).body(mapper.writeValueAsString(body))
    }

    private fun annotated(request: Request): Response {
        val json = request.header(CONTENT_TYPE)?.startsWith(JSON) == true
        val sent = if (json) mapper.readTree(request.bodyString()) else mapper.createObjectNode()
        val ids = sent.path("issue_list").takeIf { it.isTextual }?.asText()?.split(',')?.map { it.trim().toLong() }
        val targets = findings.filter { ids != null && it.issueId in ids }
        val action = sent.path("action").asText()
        return if (targets.isEmpty() || action !in ACTIONS) {
            Response(Status.BAD_REQUEST).header(CONTENT_TYPE, JSON)
                .body("""{"message":"issue_list must name findings, as a string, and action one of $ACTIONS"}""")
        } else {
            targets.forEach { annotate(it, action, sent) }
            val body = mapper.createObjectNode().put("findings", targets.joinToString(",") { "${it.issueId}" })
            Response(Status.OK).header(CONTENT_TYPE, JSON).body(mapper.writeValueAsString(body))
        }
    }

    /** [finding] annotated with [action]: a comment changes nothing; a mitigation is proposed, then decided. */
    private fun annotate(finding: VeracodeFinding, action: String, sent: JsonNode) {
        val annotation: JsonNode = mapper.createObjectNode().put("action", action)
            .put("comment", sent.path("comment").asText())
        finding.annotations.add(annotation)
        when (action) {
            "COMMENT" -> Unit
            "ACCEPTED" -> finding.resolutionStatus = "APPROVED"
            "REJECTED" -> finding.resolutionStatus = "REJECTED"
            else -> {
                finding.resolutionStatus = "PROPOSED"
                finding.resolution = if (action == "FP") POTENTIAL_FP else "MITIGATED"
            }
        }
    }

    /** [finding] as the Findings API lists it. */
    private fun json(finding: VeracodeFinding): ObjectNode {
        val node = mapper.createObjectNode()
            .put("issue_id", finding.issueId)
            .put("scan_type", "STATIC")
            .put("description", "This database query contains a SQL injection flaw.")
            .put("count", 1)
            .put("context_type", "APPLICATION")
            .put("context_guid", APPLICATION)
            .put("violates_policy", finding.resolutionStatus != "APPROVED")
        node.putObject("finding_status")
            .put("first_found_date", "2026-11-02T10:00:00.000Z")
            .put("status", finding.status)
            .put("resolution", finding.resolution)
            .put("mitigation_review_status", "NONE")
            .put("new", false)
            .put("resolution_status", finding.resolutionStatus)
            .put("last_seen_date", "2026-12-08T10:00:00.000Z")
        val details = node.putObject("finding_details").put("severity", finding.severity)
        details.putObject("cwe").put("id", CWE_SQL_INJECTION).put("name", "SQL Injection")
        details.put("file_path", "src/main/java/acme/web/Orders.java").put("file_line_number", LINE)
            .put("module", "web.jar")
        node.putArray("annotations").addAll(finding.annotations)
        return node
    }

    companion object {
        /** The application these findings are of. */
        const val APPLICATION = "f3b7c2a0-5d1e-4c8a-9b6f-2e4d8a1c7b90"

        /** The application's own address, under which its findings and annotations are. */
        const val BASE = "https://api.veracode.com/appsec/v2/applications/$APPLICATION"

        private const val DEFAULT_PAGE_SIZE = 100
        private const val LINE = 42
        private const val CWE_SQL_INJECTION = 89
        private const val CONTENT_TYPE = "Content-Type"
        private const val JSON = "application/json"
        private const val HAL = "application/hal+json"
        private const val POTENTIAL_FP = "POTENTIAL_FALSE_POSITIVE"

        /** The annotation actions Veracode takes. */
        private val ACTIONS = setOf(
            "COMMENT", "FP", "APPDESIGN", "OSENV", "NETENV", "LIBRARY", "ACCEPTRISK", "ACCEPTED", "REJECTED",
        )
    }
}
