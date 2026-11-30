package com.artie.heart

import java.time.Instant

/**
 * What an act left behind: the resource's new state, any headers the act
 * adds to its answer, and, for an act that brought another resource into
 * being, where that one is: the answer is then 201, naming it in Location.
 */
data class Acted<S>(val state: S, val headers: Map<String, String> = emptyMap(), val created: String? = null)

/**
 * One search result: a resource's id, the title its `item` link carries, and
 * the values of its item path's variables; by default, its id. A [summary] of
 * its state, when the server has one at hand, is embedded in the page beside
 * the link (SPEC §6.11), so a client reads it without a request.
 */
data class Found(
    val id: Long,
    val title: String,
    val variables: PathVariables = mapOf("id" to "$id"),
    val summary: Map<String, Any?>? = null,
)

/**
 * One thing a QUERY act found: the resource's address and the title its `item` link carries (RFC 6573). It may be
 * of any type, as a garden's QUERY finds its beds.
 */
data class Match(val href: String, val title: String) {
    companion object {
        /**
         * A QUERY's answer: how many it found, what the domain says of them [beside] the links (a garden's cells to
         * water, named in the words its water form takes), and each as an `item` link, titled, as a search page lists
         * them. The count and the links are the binding's: [beside] can name neither.
         */
        fun answer(matches: List<Match>, beside: Map<String, Any?> = emptyMap()): Map<String, Any?> =
            linkedMapOf<String, Any?>("count" to matches.size).also { answer ->
                answer.putAll(beside.filterKeys { it != "count" && it != "_links" })
                answer["_links"] = mapOf("item" to matches.map { mapOf("href" to it.href, "title" to it.title) })
            }
    }
}

/** One thing that happened to a resource: its number in the resource's history, its type, when, and its data. */
data class PastEvent(val sequenceNo: Int, val type: String, val occurredAt: Instant, val event: Any)

/**
 * A resource's past, for a type whose state is folded from events: its
 * state [at] any instant, and its [history] in order. Both throw
 * [ResourceNotFoundException] for an unknown id.
 */
class Past<S>(
    val at: suspend (id: Long, instant: Instant) -> S,
    val history: suspend (id: Long) -> List<PastEvent>,
)

/**
 * A declared resource type, as a server registers it with a binding: the
 * [layers] rendered from its declaration, how one resource is read ([load],
 * which throws [ResourceNotFoundException] for an unknown id), what each act
 * does ([perform], given the checked state, the act's name and its checked
 * body), and, when the
 * declaration has a [Finding], how resources are found ([find], by part of a
 * name or by id; either may be absent), when the type keeps one, its
 * [past], and, when the bookmark offers acts for the type, what each does
 * ([performAtBookmark], given the act's name and its checked body; it
 * returns the state of the resource the act brought into being). Every
 * binding serves the rest.
 *
 * [perform] is handed the state the binding read and checked the client's
 * validator against (SPEC §6.2), and acts on that state, never on one read
 * again: it records the act only if the resource is still at that state, and
 * throws [ConcurrentWriteException] otherwise, which is a stale refusal. So a
 * write that lands between the check and the act is caught.
 */
// A declaration names each of its parts once, by name; grouping them would only rename them.
@Suppress("LongParameterList")
class HeartResource<S, K>(
    val layers: Layers<S, K>,
    val load: suspend (Long) -> S = { throw ResourceNotFoundException("${layers.type.collection} has no ids") },
    val perform: suspend (current: S, act: String, input: ActInput) -> Acted<S>,
    val find: (suspend (name: String?, id: Long?) -> List<Found>)? = null,
    val past: Past<S>? = null,
    val performAtBookmark: (suspend (act: String, input: ActInput) -> Acted<S>)? = null,
    /** How a resource of a type that declares its item path is read: by the path's variables. */
    val loadAt: (suspend (PathVariables) -> S)? = null,
    /** How a type that declares its collection path is searched: by its search form's fields, as filled. */
    val search: (suspend (SearchValues) -> List<Found>)? = null,
    /**
     * The type's sub-collections whose members are this type's resources, by
     * relation: each lists the members under the resource its path's
     * variables name, and throws [ResourceNotFoundException] when there is none.
     */
    val lists: Map<String, suspend (PathVariables) -> List<Found>> = emptyMap(),
    /** What a QUERY act finds, asked of the resource as it is now with the act's checked input: its matches. */
    val query: (suspend (current: S, act: String, input: ActInput) -> List<Match>)? = null,
    /**
     * What a QUERY's answer holds beside its matches, asked of the resource as it is now with what [query] found:
     * members of the answer's state, such as a garden's cells to water in the words its water form takes.
     */
    val alongside: (suspend (current: S, act: String, matches: List<Match>) -> Map<String, Any?>)? = null,
) {
    private val type = layers.type

    init {
        require(type.acts.any { it.method == Act.QUERY } == (query != null)) {
            "${type.collection}: QUERY acts need query, and only they do"
        }
        val declared = type.bookmarkActs.isNotEmpty()
        require(declared == (performAtBookmark != null)) {
            "${type.collection}: bookmark acts need performAtBookmark, and only they do"
        }
        val itemPath = type.state.itemPath != null
        require(itemPath == (loadAt != null)) {
            "${type.collection}: a declared item path needs loadAt, and only it does"
        }
        // find and past name resources by id; a type with a declared item path has no id to name them by.
        require(!itemPath || (find == null && past == null)) { "${type.collection}: an item path has no find or past" }
        val collectionPath = type.finding?.collectionPath != null
        require(collectionPath == (search != null)) {
            "${type.collection}: a declared collection path needs search, and only it does"
        }
        lists.keys.forEach { require(it in type.subCollections) { "${type.collection}: $it is no sub-collection" } }
    }

    /** The sub-collection [relation] under the resource a request's path filled with [variables]. */
    suspend fun listed(relation: String, variables: PathVariables): Pair<Search, List<Found>> {
        val path = ItemPath.fill(type.subCollections.getValue(relation), variables)
        val found = lists.getValue(relation)(variables)
        return Search(type.collection, path = path, item = type.itemPath.template) to found
    }

    /**
     * A search as a request asked for it: the collection path's [variables]
     * and the [query]. A type that declares its collection path is searched by
     * those and its filters; any other, by part of a name and by id.
     */
    suspend fun searched(variables: PathVariables, query: (String) -> String?): Pair<Search, List<Found>> {
        val finding = checkNotNull(type.finding)
        val search = search ?: return byName(query)
        val filters = finding.filters(type.itemPath).mapNotNull { field -> query(field.name)?.let { field.name to it } }
        val path = ItemPath.fill(checkNotNull(finding.collectionPath), variables)
        val found = search(variables + filters)
        return Search(type.collection, path = path, filters = filters.toMap(), item = type.itemPath.template) to found
    }

    private suspend fun byName(query: (String) -> String?): Pair<Search, List<Found>> {
        val name = query("name")
        val id = query("id")?.toLongOrNull()
        return Search(type.collection, name, id) to checkNotNull(find)(name, id)
    }

    /** The resource whose item path a request filled with [variables]; [ResourceNotFoundException] when none. */
    suspend fun locate(variables: PathVariables): S =
        loadAt?.invoke(variables) ?: load(id(variables))

    /** The id a request to `/{collection}/{id}` names; [ResourceNotFoundException] when it is no number. */
    fun id(variables: PathVariables): Long {
        val id = variables["id"]
        return id?.toLongOrNull() ?: throw ResourceNotFoundException("no ${type.collection} $id")
    }

    /** Where [state] lives: its item path, filled from it. */
    fun location(state: S): String = type.itemPath.expand(type.state.bodyOf(state))
}

/** An item path's variables, by name, as a request's path filled them: `owner` to `acme`. */
typealias PathVariables = Map<String, String>

/** A search form's fields, by name, as a request filled them: the collection path's variables and the filters. */
typealias SearchValues = Map<String, String>
