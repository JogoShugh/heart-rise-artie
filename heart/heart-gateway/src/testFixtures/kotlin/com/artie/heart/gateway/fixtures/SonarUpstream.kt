package com.artie.heart.gateway.fixtures

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import org.http4k.core.HttpHandler
import org.http4k.core.Method
import org.http4k.core.Request
import org.http4k.core.Response
import org.http4k.core.Status
import org.http4k.core.body.form

/** An issue as the small SonarQube keeps it: its key, its issue status and its severity, as Web API v1 names them. */
data class SonarIssue(
    val key: String,
    var status: String,
    val severity: String,
    var assignee: String? = null,
    val comments: MutableList<String> = mutableListOf(),
)

/**
 * A small SonarQube, in memory, answering Web API v1 as SonarQube does. api/issues/search answers an envelope,
 * `{total, p, ps, paging, issues}`, filtered by `issues`, `severities` and `issueStatuses`, paged by `p` and `ps`.
 * Its writes (do_transition, add_comment, assign) take form parameters, never JSON, and a transition the issue's
 * status has no way to is refused with 400. It keeps every request, to show what the gateway asked.
 */
class SonarUpstream {
    val issues = mutableListOf<SonarIssue>()
    val requests = mutableListOf<Request>()

    /** How many issues a page holds when the caller doesn't say; SonarQube's own default is 100. */
    var pageSize = DEFAULT_PAGE_SIZE

    private val mapper = ObjectMapper()

    val handler: HttpHandler = { request ->
        requests += request
        answer(request)
    }

    private fun answer(request: Request): Response = when (request.method to request.uri.path) {
        Method.GET to "/api/issues/search" -> search(request)
        Method.POST to "/api/issues/do_transition" -> written(request) { issue, form ->
            transition(issue, form.getValue("transition"))
        }
        Method.POST to "/api/issues/add_comment" -> written(request) { issue, form ->
            issue.comments += form.getValue("text")
            null
        }
        Method.POST to "/api/issues/assign" -> written(request) { issue, form ->
            issue.assignee = form["assignee"]
            null
        }
        else -> Response(Status.NOT_FOUND)
    }

    private fun search(request: Request): Response {
        fun listed(name: String) = request.query(name)?.split(',')?.toSet()
        val keys = listed("issues")
        val severities = listed("severities")
        val statuses = listed("issueStatuses")
        val matches = issues.filter { issue ->
            (keys == null || issue.key in keys) && (severities == null || issue.severity in severities) &&
                (statuses == null || issue.status in statuses)
        }
        val page = request.query("p")?.toInt() ?: 1
        val size = request.query("ps")?.toInt() ?: pageSize
        val shown = matches.drop((page - 1) * size).take(size)
        val body = mapper.createObjectNode().put("total", matches.size).put("p", page).put("ps", size)
        body.putObject("paging").put("pageIndex", page).put("pageSize", size).put("total", matches.size)
        body.putArray("issues").addAll(shown.map(::json))
        return Response(Status.OK).header(CONTENT_TYPE, JSON).body(mapper.writeValueAsString(body))
    }

    /**
     * A write to the issue its form names, by [change], which says why it refuses, or null. SonarQube reads its
     * parameters from a form, so a body of any other type names no issue.
     */
    private fun written(request: Request, change: (SonarIssue, Map<String, String>) -> String?): Response {
        val typed = request.header(CONTENT_TYPE)?.startsWith(FORM) == true
        val form = if (typed) {
            request.form().mapNotNull { (name, value) -> value?.let { name to it } }.toMap()
        } else {
            emptyMap()
        }
        val issue = issues.firstOrNull { it.key == form["issue"] } ?: return error(Status.BAD_REQUEST, "No issue named")
        val refused = change(issue, form)
        return if (refused != null) {
            error(Status.BAD_REQUEST, refused)
        } else {
            val body = mapper.createObjectNode().set<ObjectNode>("issue", json(issue))
            Response(Status.OK).header(CONTENT_TYPE, JSON).body(mapper.writeValueAsString(body))
        }
    }

    /** [issue] moved by [transition], as SonarQube's workflow allows; what SonarQube says when it doesn't. */
    private fun transition(issue: SonarIssue, transition: String): String? {
        val to = TRANSITIONS[transition]?.get(issue.status)
        if (to != null) issue.status = to
        return if (to == null) "Transition from state ${issue.status} does not exist: $transition" else null
    }

    private fun error(status: Status, message: String): Response {
        val body = mapper.createObjectNode()
        body.putArray("errors").addObject().put("msg", message)
        return Response(status).header(CONTENT_TYPE, JSON).body(mapper.writeValueAsString(body))
    }

    /** [issue] as api/issues/search lists it: the issue status, and the older status and resolution beside it. */
    private fun json(issue: SonarIssue): ObjectNode {
        val node = mapper.createObjectNode()
            .put("key", issue.key)
            .put("rule", "javasecurity:S3649")
            .put("severity", issue.severity)
            .put("component", "acme:web:src/main/java/acme/web/Orders.java")
            .put("project", "acme:web")
            .put("line", LINE)
            .put("status", LEGACY.getValue(issue.status).first)
            .put("issueStatus", issue.status)
            .put("message", "Change this code to not construct SQL queries directly from user-controlled data.")
            .put("type", "VULNERABILITY")
            .put("creationDate", "2026-11-02T10:00:00+0000")
            .put("updateDate", "2026-12-08T10:00:00+0000")
        node.putArray("impacts").addObject().put("softwareQuality", "SECURITY").put("severity", "HIGH")
        LEGACY.getValue(issue.status).second?.let { node.put("resolution", it) }
        issue.assignee?.let { node.put("assignee", it) }
        node.putArray("comments").addAll(issue.comments.map { mapper.createObjectNode().put("markdown", it) })
        return node
    }

    private companion object {
        const val DEFAULT_PAGE_SIZE = 100
        const val LINE = 42
        const val CONTENT_TYPE = "Content-Type"
        const val JSON = "application/json"
        const val FORM = "application/x-www-form-urlencoded"

        /** Each transition: the issue statuses it leaves, each with the one it reaches. */
        val TRANSITIONS = mapOf(
            "falsepositive" to mapOf("OPEN" to "FALSE_POSITIVE", "CONFIRMED" to "FALSE_POSITIVE"),
            "accept" to mapOf("OPEN" to "ACCEPTED", "CONFIRMED" to "ACCEPTED"),
            "reopen" to mapOf("FALSE_POSITIVE" to "OPEN", "ACCEPTED" to "OPEN"),
        )

        /** Each issue status as the older status and resolution say it. */
        val LEGACY = mapOf(
            "OPEN" to ("OPEN" to null),
            "CONFIRMED" to ("CONFIRMED" to null),
            "FALSE_POSITIVE" to ("RESOLVED" to "FALSE-POSITIVE"),
            "ACCEPTED" to ("RESOLVED" to "WONTFIX"),
            "FIXED" to ("CLOSED" to "FIXED"),
        )
    }
}
