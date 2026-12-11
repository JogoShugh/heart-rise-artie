package com.artie.heart.gateway

import com.fasterxml.jackson.databind.JsonNode
import java.net.URI

/**
 * A list the upstream answers, read page by page, as a resource file says: its items are the answer, a bare array
 * as GitHub's are, or where the file's `items` says, when the answer is an envelope (SonarQube's /issues, HAL's
 * /_embedded/findings). The next page is named by the answer's Link header, else where the file's `next` says
 * (HAL's /_links/next/href), else asked by number, as the file's `pages` says (SonarQube's p).
 */
internal class Listing(
    private val calls: Upstream,
    private val declared: ResourceDeclaration,
    /**
     * The path of the upstream's own address, where it has one: Veracode's application. A next page named by its
     * whole address is called at its path under it.
     */
    private val upstreamPath: String,
) {
    /** Every item listed at [first] and the pages after it. */
    fun items(first: String): List<JsonNode> {
        val all = mutableListOf<JsonNode>()
        var next: String? = first
        while (next != null) {
            val answer = calls.get(next)
            all += (declared.items?.let { answer.body.at(it) } ?: answer.body).toList()
            next = after(answer, next)
        }
        return all
    }

    /** The page after [answer], asked at [at]; null on the last. */
    private fun after(answer: Answer, at: String): String? {
        val linked = answer.links["next"]?.toString() ?: declared.next?.let { answer.body.at(it).asText(null) }
        // A next page's address is absolute; the gateway calls its upstream by path, under the upstream's own.
        return linked?.let { href ->
            val uri = URI(href)
            val path = uri.rawPath.removePrefix(upstreamPath)
            if (uri.rawQuery == null) path else "$path?${uri.rawQuery}"
        } ?: declared.pages?.let { numbered(it, answer.body, at) }
    }

    /** The page after [body], asked at [at], by its number; null when [body] says it is the last. */
    private fun numbered(pages: PageNumbers, body: JsonNode, at: String): String? {
        val index = body.at(pages.index).asInt()
        val last = index * body.at(pages.size).asInt() >= body.at(pages.total).asInt()
        val path = at.substringBefore('?')
        val query = at.substringAfter('?', "").split('&')
            .filter { it.isNotEmpty() && !it.startsWith("${pages.page}=") }
        return if (last) null else "$path?" + (query + "${pages.page}=${index + 1}").joinToString("&")
    }
}
