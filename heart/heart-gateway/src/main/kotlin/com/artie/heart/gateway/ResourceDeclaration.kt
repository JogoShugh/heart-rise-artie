package com.artie.heart.gateway

import com.artie.heart.StatePointer
import com.fasterxml.jackson.core.JsonPointer
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.databind.node.TextNode
import java.net.URLEncoder

/**
 * One resource of an upstream whose paths aren't HEART's, from its
 * `<name>.resource.yaml`: the operation that [read]s one, the one that lists
 * them ([search]), where in its state each variable of the read's path is
 * ([pointers]), which of the list's query parameters a search form offers
 * ([filters]), where a listed item's [title] is, the [acts] made of the
 * upstream's operations, and the [facts] its reader's rules may read.
 */
// A declaration names each of its parts once, by name; grouping them would only rename them.
@Suppress("LongParameterList")
class ResourceDeclaration(
    val file: String,
    val noun: String,
    val collection: String,
    val read: OperationId,
    val search: OperationId?,
    val pointers: Map<String, StatePointer>,
    val filters: List<String>,
    val title: JsonPointer?,
    val acts: List<ActDeclaration> = emptyList(),
    val facts: Map<String, FactDeclaration> = emptyMap(),
    /** A listed item for which every one of these holds is not one of these resources: GitHub lists pulls as issues. */
    val skip: List<Condition> = emptyList(),
    /**
     * Where the item's own URL is, when its state names its parts only there, as an issue's `/url` does:
     * the read's path variables are read from it, and kept in the state as `hr:address`.
     */
    val address: JsonPointer? = null,
    /** Other list operations whose members are these resources, each served at its own path: an issue's sub-issues. */
    val lists: List<OperationId> = emptyList(),
    /** List operations under one of these resources that another resource file searches by: an issue's comments. */
    val links: List<OperationId> = emptyList(),
    /** Nested objects these resources embed, when they differ from the connector's: `head/repo`. */
    val embed: List<String>? = null,
    /**
     * Where a listed item names a variable of the read's path, when the item has no address of its own;
     * the list's own path names the rest. GitHub's listed branches: `branch: /name`.
     */
    val listed: Map<String, StatePointer> = emptyMap(),
    /**
     * Members the upstream changes by itself, with no write: a pull request's mergeability. Left out when the
     * state is compared just before an act; the act must instead still be offered.
     */
    val volatile: List<JsonPointer> = emptyList(),
    /** Filters the search's own operation lacks, each served by another list operation: GitHub's pulls by label. */
    val searchedBy: List<SearchedBy> = emptyList(),
    /**
     * The connector's own words on its search, after the upstream's: what the gateway's search does that the
     * upstream's description doesn't say. GitHub's issue list has pull requests in it; the gateway's leaves them out.
     */
    val searchNote: String? = null,
    /**
     * A profile's members the state says, each made from the upstream's member [Normal.from], its values mapped:
     * GitLab's `state: opened` is scm's `state: open` (normalized.feature). A member the state already has otherwise
     * keeps the upstream's own value under `upstream`.
     */
    val normal: Map<String, Normal> = emptyMap(),
    /**
     * The path template of the URL at [address], when it isn't the read's: GitLab's merge request names itself
     * only in its page's address, `/{owner}/{repo}/-/merge_requests/{pull_number}` (normalized.feature).
     */
    val addressPath: String? = null,
    /**
     * How one resource is read when the upstream reads no one of them by itself, as neither SonarQube nor Veracode
     * does: from a list (findings.feature). The read then names the gateway's own path for it.
     */
    val readBy: ReadBy? = null,
    /** Where a list answer's items are, when it is an envelope rather than a bare array: SonarQube's /issues. */
    val items: JsonPointer? = null,
    /** Where a list answer names its next page's address, when not in its Link header: HAL's /_links/next/href. */
    val next: JsonPointer? = null,
    /** How a list answer is paged by number, when it names no next page: SonarQube's p, by its /paging. */
    val pages: PageNumbers? = null,
    /** The profile's fields the state is served in, each made from the upstream's members: a finding's. */
    val mapping: Mapping = Mapping.NONE,
) {
    /** The operations the file names, checked against the description at start. */
    val named: Set<OperationId> = setOfNotNull(read, search, readBy?.operation) + acts.map { it.operation } +
        facts.values.map { it.operation } + lists + links + searchedBy.map { it.operation }

    /**
     * [body], the state served, in the profile's words: in its fields alone, where the file has a [mapping];
     * else with the profile's members [normal] says, each made from [upstream]'s.
     */
    fun normalized(upstream: JsonNode, body: Map<String, Any?>, mapper: ObjectMapper): Map<String, Any?> = when {
        mapping.fields.isNotEmpty() -> mapping.served(upstream, body, mapper)
        normal.isEmpty() -> body
        else -> said(upstream, body, mapper)
    }

    /** [body] with the members [normal] says, made from [upstream]'s; one it had keeps its value under `upstream`. */
    private fun said(upstream: JsonNode, body: Map<String, Any?>, mapper: ObjectMapper): Map<String, Any?> {
        val said = normal.mapNotNull { (member, normal) ->
            normal.of(upstream)?.let { member to mapper.convertValue(it, Any::class.java) }
        }.toMap()
        val kept = said.filter { (member, value) -> member in body && body[member] != value }
            .mapValues { (member, _) -> body[member] }
        return body + said + (if (kept.isEmpty()) emptyMap() else mapOf(UPSTREAM to kept))
    }

    /** [state] without its [volatile] members, the members the upstream changes by itself. */
    fun steady(state: JsonNode): JsonNode = state.deepCopy<JsonNode>().also { copy ->
        volatile.forEach { pointer ->
            (copy.at(pointer.head()) as? ObjectNode)?.remove(pointer.last().matchingProperty)
        }
    }

    companion object {
        /** Where the state keeps the upstream's own value of each member a profile says otherwise. */
        const val UPSTREAM = "upstream"

        /** The declaration in [node], from the file [label], or a refusal naming it. */
        fun of(label: String, node: JsonNode): ResourceDeclaration {
            fun text(name: String): String = checkNotNull(node.path(name).asText(null)) { "$label: no $name" }
            val pointers = node.path("pointers").fields().asSequence().associate { (variable, at) ->
                variable to pointer(label, at.asText()).toString()
            }
            return ResourceDeclaration(
                file = label,
                noun = text("noun"),
                collection = text("collection"),
                read = text("read"),
                search = node.path("search").asText(null),
                pointers = pointers,
                filters = node.path("filters").map { it.asText() },
                title = node.path("title").asText(null)?.let { pointer(label, it) },
                acts = node.path("acts").fields().asSequence()
                    .map { (name, act) -> ActDeclaration.of(label, name, act) }.toList(),
                facts = node.path("facts").fields().asSequence().associate { (name, fact) ->
                    name to FactDeclaration(
                        checkNotNull(fact.path("operation").asText(null)) { "$label: fact $name has no operation" },
                        fact.path("pointers").fields().asSequence().associate { (variable, at) ->
                            val text = at.asText()
                            // A value of several members, as GitHub's compare takes BASE...HEAD, is a template.
                            FactDeclaration.MEMBER.findAll(text).forEach { pointer(label, it.groupValues[1]) }
                            variable to if ('{' in text) text else pointer(label, text).toString()
                        },
                    )
                },
                skip = Condition.all(node.path("skip")),
                address = node.path("address").asText(null)?.let { pointer(label, it) },
                lists = node.path("lists").map { it.asText() },
                links = node.path("links").map { it.asText() },
                embed = node.path("embed").takeIf { it.isArray }?.map { it.asText() },
                listed = node.path("listed").properties().associate { (variable, at) ->
                    variable to pointer(label, at.asText()).toString()
                },
                volatile = node.path("volatile").map { pointer(label, it.asText()) },
                searchNote = node.path("search-note").asText(null),
                searchedBy = node.path("searched-by").properties().map { (filter, by) ->
                    fun needs(key: String) =
                        checkNotNull(by.path(key).asText(null)) { "$label: searched-by $filter has no $key" }
                    val keep = Condition.all(by.path("keep"))
                    SearchedBy(filter, needs("operation"), keep, pointer(label, needs("address")))
                },
                addressPath = node.path("address-path").asText(null),
                normal = node.path("normal").properties().associate { (member, said) ->
                    val from = checkNotNull(said.path("from").asText(null)) { "$label: normal $member has no from" }
                    member to Normal(
                        members(label, from),
                        said.path("values").takeIf { it.isObject }?.properties()?.associate { (k, v) -> k to v },
                    )
                },
                readBy = node.path("read-by").takeIf { it.isObject }?.let { readBy(label, it) },
                items = node.path("items").asText(null)?.let { pointer(label, it) },
                next = node.path("next").asText(null)?.let { pointer(label, it) },
                pages = node.path("pages").takeIf { it.isObject }?.let { pages(label, it) },
                mapping = Mapping.of(label, node.path("mapping")),
            )
        }

        private fun readBy(label: String, by: JsonNode) = ReadBy(
            checkNotNull(by.path("operation").asText(null)) { "$label: read-by has no operation" },
            by.path("query").properties().associate { (name, value) -> name to value.asText() },
        )

        private fun pages(label: String, pages: JsonNode): PageNumbers {
            fun text(key: String) = checkNotNull(pages.path(key).asText(null)) { "$label: pages has no $key" }
            return PageNumbers(
                text("page"),
                pointer(label, text("index")),
                pointer(label, text("size")),
                pointer(label, text("total")),
            )
        }

        /** [text], one member's pointer or a template of several, each in braces, checked. */
        private fun members(label: String, text: String): String {
            if ('{' !in text) return pointer(label, text).toString()
            FactDeclaration.MEMBER.findAll(text).forEach { pointer(label, it.groupValues[1]) }
            return text
        }

        private fun pointer(label: String, text: String): JsonPointer =
            runCatching { JsonPointer.compile(text) }.getOrElse { error("$label: $text is not a JSON Pointer") }
    }
}

/**
 * A profile's member, made from the upstream's member at [from], each of its [values] said as the profile says it.
 * [from] may be a template of several members, each by its pointer in braces, when the profile's one member is
 * several of the upstream's: Veracode's `{/finding_status/status} {/finding_status/resolution_status}`.
 */
class Normal(val from: StatePointer, val values: Map<String, JsonNode>?) {
    /** The member, from [state], the upstream's: its value as the profile says it; null when the upstream has none. */
    fun of(state: JsonNode): JsonNode? {
        val upstream = said(state) ?: return null
        return values?.get(upstream.asText()) ?: upstream
    }

    private fun said(state: JsonNode): JsonNode? {
        if ('{' !in from) return state.at(from).takeUnless { it.isMissingNode }
        val parts = FactDeclaration.MEMBER.findAll(from).map { state.at(it.groupValues[1]) }.toList()
        return if (parts.any { it.isMissingNode }) {
            null
        } else {
            TextNode(FactDeclaration.MEMBER.replace(from) { state.at(it.groupValues[1]).asText() })
        }
    }
}

/**
 * One resource read from the list [operation], when the upstream reads no one by itself: its [query], each value a
 * template of the read's path variables (`issues: "{id}"`), and of what it lists, the one item whose pointers are
 * those variables.
 */
class ReadBy(val operation: OperationId, val query: Map<String, String>) {
    /** Where the list at [path] is asked for the resource at [at], the read's path variables: its query filled. */
    fun address(path: String, at: Map<String, String>): String {
        val filled = query.entries.joinToString("&") { (name, template) ->
            "$name=" + URLEncoder.encode(VARIABLE.replace(template) { at[it.groupValues[1]].orEmpty() }, Charsets.UTF_8)
        }
        return if (filled.isEmpty()) path else "$path?$filled"
    }

    private companion object {
        /** A variable of the read's path in a query's value: `{id}`. */
        val VARIABLE = Regex("\\{([A-Za-z0-9_]+)}")
    }
}

/**
 * A list paged by number: the query parameter [page] names the page; the answer says which page it is ([index]),
 * how many a page holds ([size]) and how many there are in all ([total]).
 */
class PageNumbers(val page: String, val index: JsonPointer, val size: JsonPointer, val total: JsonPointer)

/**
 * A search [filter] the search's own operation lacks, served by another list [operation]: of what it lists, only the
 * items for which every one of [keep] holds are these resources, each at its own URL, found at [address]. GitHub's
 * pull request list has no label filter; its issue list has, and lists pull requests as issues too.
 */
class SearchedBy(val filter: String, val operation: OperationId, val keep: List<Condition>, val address: JsonPointer)

/**
 * Another answer a resource's rules read: the [operation] that gives it, its
 * path filled from the resource's state by [pointers]. GitHub says whether
 * the caller may push not on a pull request but on its repository. A pointer
 * may be a template of several, each in braces: `{/base/ref}...{/head/sha}`.
 */
class FactDeclaration(val operation: OperationId, val pointers: Map<String, StatePointer>) {

    /** Each of the path's variables, as [state] fills it. */
    fun values(state: JsonNode): Map<String, String> = pointers.mapValues { (_, at) ->
        if ('{' in at) MEMBER.replace(at) { state.at(it.groupValues[1]).asText() } else state.at(at).asText()
    }

    companion object {
        /** A member of the state, named by its pointer in braces, in a template. */
        val MEMBER = Regex("""\{(/[^}]*)\}""")
    }
}
