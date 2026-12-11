package com.artie.heart

/** An ALPS descriptor's type: whether following the relation changes state. */
enum class AlpsType { SAFE, UNSAFE, IDEMPOTENT }

/**
 * What a relation means (SPEC §6.1, §8.5; HAL-SCHEMA-FORMS-HR Rules 6 and 7):
 * the descriptor a CURIE such as `garden:water-cell` expands to.
 */
data class Relation(
    val id: String,
    val type: AlpsType,
    val title: String,
    /** One or two sentences, shown inline on a form. */
    val description: String,
    /** The ALPS descriptor's doc: what the act does, the state it leads to, when it is offered. */
    val doc: String,
)

/**
 * A domain's vocabulary: its relations, served as one ALPS document at
 * `/profiles/{name}`, and named in representations by the CURIE `{name}`.
 * One table serves the forms, the index, the ALPS document and problem
 * bodies, so they cannot disagree about what a relation is called or means.
 */
// A profile names each of its parts once, by name; grouping them would only rename them.
@Suppress("LongParameterList")
class Profile(
    val name: String,
    val title: String,
    val doc: String,
    val relations: List<Relation>,
    /**
     * Where the relations are named, when it is a shared vocabulary rather than this server's own: the `hr`
     * relations are `https://w3id.org/heart-rise/rels/{rel}` wherever they are served.
     */
    private val vocabulary: String? = null,
    /**
     * Vocabularies whose relations this one's acts use as they are, named by their own CURIEs: a library's watch
     * is cancelled by RISE's `hr:cancel`, not by a `library:` relation of its own.
     */
    private val borrowed: List<Profile> = emptyList(),
    /** What the profile's resources are, field by field, when it says: a finding's (ALPS semantic descriptors). */
    val semantics: Semantics? = null,
) {
    val path: String = "/profiles/$name"

    private val byId: Map<String, Relation> = relations.associateBy { it.id }

    /** The `_links.curies` entries every representation with relation-named forms declares. */
    val curies: List<Map<String, Any>> =
        listOf(mapOf("name" to name, "href" to (vocabulary ?: "$path#") + "{rel}", "templated" to true)) +
            borrowed.flatMap { it.curies }

    /** The vocabulary relation [id] is in: this one, or the borrowed one that has it. */
    private fun owner(id: String): Profile =
        if (id in byId) {
            this
        } else {
            borrowed.firstOrNull { id in it.byId } ?: throw IllegalArgumentException(
                "no relation $id in $name",
            )
        }

    fun relation(id: String): Relation = owner(id).byId.getValue(id)

    /** A form's key in `_forms`: the CURIE of relation [id]. */
    fun key(id: String): String = owner(id).let { "${it.name}:$id" }

    /** Relation [id] as a URI reference, resolved against the request URL. */
    fun reference(id: String): String = owner(id).let { (it.vocabulary ?: "${it.path}#") + id }

    /** The ALPS profile document (draft-amundsen-richardson-foster-alps). */
    val alps: Map<String, Any> = mapOf(
        "alps" to mapOf(
            "version" to "1.0",
            "title" to title,
            "doc" to mapOf("format" to "text", "value" to doc),
            "descriptor" to semantics?.descriptors.orEmpty() + relations.map { r ->
                mapOf(
                    "id" to r.id,
                    "type" to r.type.name.lowercase(),
                    "title" to r.title,
                    "doc" to mapOf("format" to "text", "value" to r.doc),
                )
            },
        ),
    )

    companion object {
        const val ALPS_MEDIA_TYPE = "application/alps+json"
    }
}

/**
 * What a profile's resources are: their [type], such as `Finding`, what it is ([doc]), and its [fields], each with
 * what it means. In ALPS, a semantic descriptor for the type that names a semantic descriptor for each field.
 */
data class Semantics(val type: String, val doc: String, val fields: List<SemanticField>) {
    /** The ALPS descriptors: the type's, then each field's. */
    val descriptors: List<Map<String, Any>>
        get() = listOf(
            mapOf(
                "id" to type,
                "type" to "semantic",
                "doc" to mapOf("format" to "text", "value" to doc),
                "descriptor" to fields.map { mapOf("href" to "#${it.id}") },
            ),
        ) + fields.map { field ->
            mapOf("id" to field.id, "type" to "semantic", "doc" to mapOf("format" to "text", "value" to field.doc))
        }
}

/** A field of a profile's type: its [id] and what it means ([doc]). */
data class SemanticField(val id: String, val doc: String)

/**
 * An act a resource can offer. [name] is its logical name (the HAL-FORMS
 * template name); [relation] is the id of its relation in the profile;
 * [schema] is the JSON Schema of its body, as JSON text; [path] is its
 * segment in `/{collection}/{id}/actions/{path}`. An act declared with
 * [of] has an [input] class, and its schema is generated from it.
 * [formerPaths] are segments the act was served at before it moved: a
 * request there runs the same act with the same checks, while forms name
 * only [path], and the OpenAPI description marks each one deprecated.
 * [options] says where a property's choices are (HAL-SCHEMA-FORMS-HR Rule 8);
 * its schema carries them as `hr:options`, and a value outside them is refused.
 * [method] is the HTTP method the act is served by (SPEC §6.2): POST, the
 * default, PUT, PATCH or DELETE, as its relation's ALPS type agrees.
 * An act [atItem] is served at its resource's own address, not under
 * `actions/`: a PATCH of the resource itself, told from the resource's other
 * acts there by the `state` its schema fixes (see [ItemActs]). [bodyType]
 * names the body it takes when that is not the method's own.
 */
// A declaration names each of its parts once, by name; grouping them would only rename them.
@Suppress("LongParameterList")
data class Act(
    val name: String,
    val relation: String,
    val schema: String,
    val path: String = relation,
    val input: Class<*>? = null,
    val formerPaths: List<String> = emptyList(),
    val options: Map<String, Options> = emptyMap(),
    val method: String = POST,
    val atItem: Boolean = false,
    val bodyType: String? = null,
    /** The act's own words on its form, when they say more than its relation's: how this server does it. */
    val title: String? = null,
    val description: String? = null,
) {
    /** This act with choices for some of its properties: its schema carries them as `hr:options`. */
    fun withOptions(choices: Map<String, Options>): Act =
        copy(schema = Options.merged(schema, choices), options = options + choices)

    /** Whether a request to [segment] under `actions/` reaches this act: its path, or one it was served at before. */
    fun answersAt(segment: String): Boolean = !atItem && (segment == path || segment in formerPaths)

    /** The act's target, for the resource at [item]: the resource itself, or its act under `actions/`. */
    fun target(item: String): String = if (atItem) item else "$item/actions/$path"

    /** The body the act takes: a JSON Merge Patch for a PATCH (RFC 7396), JSON otherwise; none for a DELETE. */
    val contentType: String?
        get() = bodyType ?: when (method) {
            DELETE -> null
            PATCH -> MERGE_PATCH
            else -> JSON
        }

    /** The fields a DELETE takes as its query, in its schema's order; none for any other method. */
    val queryFields: List<String>
        get() = if (method == DELETE) InputSchemas.propertyNames(schema) else emptyList()

    /** What follows the act's path in its target: a DELETE's query, as a URI template (`{?tag,count}`). */
    val querySuffix: String
        get() = queryFields.takeIf { it.isNotEmpty() }?.joinToString(",", "{?", "}").orEmpty()

    companion object {
        const val POST = "POST"
        const val PUT = "PUT"
        const val PATCH = "PATCH"
        const val DELETE = "DELETE"

        /** HTTP QUERY (draft-ietf-httpbis-safe-method-w-body): a safe request with a body, for a search. */
        const val QUERY = "QUERY"
        const val JSON = "application/json"
        const val MERGE_PATCH = "application/merge-patch+json"

        /** The methods an act may be served by. */
        val METHODS: List<String> = listOf(POST, PUT, PATCH, DELETE, QUERY)

        /** An act whose body is [input]: its schema is generated from the class (see InputSchemas). */
        fun of(
            name: String,
            relation: String,
            input: Class<*>,
            path: String = relation,
            formerPaths: List<String> = emptyList(),
            method: String = POST,
        ): Act = Act(name, relation, InputSchemas.of(input), path, input, formerPaths, method = method)
    }
}

/**
 * Which acts each offer key allows. [offered] names them, in order; the acts
 * offered must be a function of the key alone, so that every resource with
 * one key shares one affordance set (the sharing property, SPEC §6.9).
 * [keys] lists every key, so every set is known in advance. [whyAbsent] says
 * why an act is absent under a key (SPEC §6.12): a function of the key and
 * the act alone, never of one resource.
 *
 * Offers that are [open] may meet keys beyond [keys] at run time, as a server
 * that learns its acts from another API does: each new key's sets are
 * rendered the first time a state with it is, and shared from then on.
 */
class Offers<K>(
    val keys: List<K>,
    val offered: (K) -> List<String>,
    val whyAbsent: (K, String) -> String,
    val open: Boolean = false,
)

/**
 * How heart-core reads a resource's state [S]: its offer key, id, version and
 * JSON body. [bodyClass], when given, is the body's shape, as an act's input
 * class is the shape of its body: the OpenAPI description's schema of the state
 * is generated from it. [keyField] names the body's member that holds the
 * offer key; that member's schema is then the closed enum of every declared key.
 * [itemPath], when given, is where each resource lives, filled from its state;
 * by default `/{collection}/{id}`.
 */
// A declaration names each of its parts once, by name; grouping them would only rename them.
@Suppress("LongParameterList")
class StateView<S, K>(
    val keyOf: (S) -> K,
    val idOf: (S) -> Long,
    /** Changes with every change of state; part of each Layer 1 validator. */
    val versionOf: (S) -> Int,
    /** The state as plain JSON values, with its `id` at the top level. */
    val bodyOf: (S) -> Map<String, Any?>,
    val bodyClass: Class<*>? = null,
    val keyField: String? = null,
    val itemPath: ItemPath? = null,
    /**
     * Links and embedded resources the state itself says, beside those the type declares: for a server
     * that learns them from another API, state by state, as the gateway does. Layer 1, never shared.
     */
    val hypermediaOf: (S) -> Hypermedia = { Hypermedia.NONE },
)

/**
 * A state's own hypermedia: [links] by relation (a link object or an array of them, as HAL writes them)
 * and [embedded] resources by relation (a resource object, with its self link, or an array of them).
 */
class Hypermedia(
    val links: Map<String, Any?> = emptyMap(),
    val embedded: Map<String, Any?> = emptyMap(),
    /** The relations of [links] the answer's Link header carries too (RFC 8288): a profile, a type, a source. */
    val inHeader: Set<String> = emptySet(),
) {
    /** The [inHeader] links, as one Link header's value; none when there are none. */
    val linkHeader: String?
        get() = inHeader.flatMap { relation ->
            val said = links[relation]
            val each = if (said is List<*>) said else listOf(said)
            each.mapNotNull { (it as? Map<*, *>)?.get("href") }.map { "<$it>; rel=\"$relation\"" }
        }.joinToString(", ").ifEmpty { null }

    companion object {
        val NONE = Hypermedia()
    }
}

/** A form's two names: its logical [name] (a HAL-FORMS template name) and its [relation] id in the profile. */
data class Named(val name: String, val relation: String)

/**
 * How a resource type is found from the service index (SPEC §6.11): a
 * search by part of a resource's name, and a lookup by id. [noun] names one
 * resource (`bed`), for the home document's variables; the words describe
 * the two fields to a person or a model.
 *
 * A type may instead declare its [collectionPath], a URI template such as
 * `/repos/{owner}/{repo}/pulls`, and its forms' [fields]: one for each
 * variable of the collection path and of the item path, and any filters,
 * which go in the search's query. Its search then takes the collection
 * path's variables and the filters, and its lookup the item path's variables.
 */
// A declaration names each of its parts once, by name; grouping them would only rename them.
@Suppress("LongParameterList")
class Finding(
    val noun: String,
    val search: Named,
    val lookup: Named,
    val nameDescription: String = "",
    val idTitle: String = "",
    val idDescription: String = "",
    val collectionPath: UriTemplate? = null,
    val fields: List<SearchField> = emptyList(),
) {
    /** The fields that are no variable of [collectionPath] or of [itemPath]: the search's query. */
    fun filters(itemPath: ItemPath): List<SearchField> {
        val variables = ItemPath.variablesOf(collectionPath.orEmpty()) + itemPath.variables
        return fields.filter { it.name !in variables }
    }

    /** The field named [name]. */
    fun field(name: String): SearchField = fields.first { it.name == name }
}

/** A field of a search or lookup form: its name, its words, and its JSON Schema. */
data class SearchField(
    val name: String,
    val title: String,
    val description: String,
    val schema: Map<String, Any> = mapOf("type" to "string", "minLength" to 1),
)

/**
 * A resource type, declared once: everything heart-core needs to render and
 * act on it. [acts] are offered by the type's resources, as their state
 * allows. [bookmarkActs] are offered by the service index, always: acts
 * whose result is a resource of this type that did not exist before, such
 * as a customer reporting a problem. The index offers them beside the
 * type's search, so such a type is also found ([finding]). Each of
 * [subCollections] is a collection under a resource, by a relation of the
 * profile, at a URI template filled from the item path's variables: an
 * issue's comments. Each resource links them. Each of [embedded] is part of
 * the state that is another resource, embedded under `_embedded` (SPEC §6.1).
 */
// A declaration names each of its parts once, by name; grouping them would only rename them.
@Suppress("LongParameterList")
class ResourceType<S, K>(
    val collection: String,
    val profile: Profile,
    val acts: List<Act>,
    val offers: Offers<K>,
    val state: StateView<S, K>,
    val finding: Finding? = null,
    val bookmarkActs: List<Act> = emptyList(),
    val subCollections: Map<String, UriTemplate> = emptyMap(),
    val embedded: List<Embedded> = emptyList(),
    /**
     * Whether an act the state no longer offers is a repeat of one that already took effect, with the same [body]
     * (SPEC §6.2, decision 8): if so, it is answered as the first was, not refused. Checked after the validator, so a
     * stale repeat is still refused (412). None by default: a type with no replays refuses every act not offered.
     */
    val replays: ((state: S, act: String, body: String?) -> Boolean)? = null,
) {
    /** Every act declared, the resources' and the bookmark's. */
    val allActs: List<Act> = acts + bookmarkActs

    /** Where each resource of this type lives. */
    val itemPath: ItemPath = state.itemPath ?: ItemPath.of(collection)

    init {
        allActs.forEach { profile.relation(it.relation) }
        acts.forEach { checkMethod(it, profile.relation(it.relation).type) }
        bookmarkActs.forEach {
            require(it.method == Act.POST) {
                "bookmark act ${it.name} brings a resource into being, so it is a POST"
            }
        }
        finding?.let { profile.relation(it.search.relation) }
        finding?.let { profile.relation(it.lookup.relation) }
        require(bookmarkActs.isEmpty() || finding != null) { "$collection has bookmark acts, so it is found too" }
        val twice = allActs.groupBy { it.name }.filterValues { it.size > 1 }.keys
        require(twice.isEmpty()) { "acts declared twice: $twice" }
        offers.keys.forEach { checkKey(it) }
        finding?.collectionPath?.let { path ->
            val named = finding.fields.map { it.name }.toSet()
            (ItemPath.variablesOf(path) + itemPath.variables).distinct().forEach {
                require(it in named) { "$collection: no field for $it" }
            }
        }
        subCollections.forEach { (relation, path) ->
            profile.relation(relation)
            ItemPath.variablesOf(path).forEach {
                require(it in itemPath.variables) { "$collection: the sub-collection $relation has no value for $it" }
            }
        }
        embedded.flatMap { it.relations }.forEach { profile.relation(it) }
    }

    /**
     * Refuses [act] when its method is none an act may have, or its relation's ALPS [type] disagrees with it
     * (HAL-SCHEMA-FORMS-HR Rule 7): a PUT or a DELETE is idempotent, a POST or a PATCH unsafe, a QUERY safe.
     */
    private fun checkMethod(act: Act, type: AlpsType) {
        val method = act.method
        require(method in Act.METHODS) {
            "act ${act.name} can't be a $method: an act is served by POST, PUT, PATCH, DELETE or QUERY"
        }
        val wanted = when (method) {
            Act.PUT, Act.DELETE -> AlpsType.IDEMPOTENT
            Act.QUERY -> AlpsType.SAFE
            else -> AlpsType.UNSAFE
        }
        require(type == wanted) {
            "act ${act.name} is a $method, so its relation ${act.relation} must be ${wanted.name.lowercase()}"
        }
    }

    /** Takes what [embedded] names out of [body], a mutable copy of a state, as HAL's `_embedded`. */
    fun embeddedOf(body: MutableMap<String, Any?>): Map<String, Any?> = Embedded.take(body, embedded, profile)

    /** Each sub-collection of the resource whose state reads as [body], keyed by its relation's CURIE. */
    fun subCollectionLinks(body: Map<String, Any?>): Map<String, Map<String, String>> {
        if (subCollections.isEmpty()) return emptyMap()
        val values = itemPath.valuesOf(body)
        return subCollections.entries.associate { (relation, path) ->
            profile.key(relation) to mapOf("href" to ItemPath.fill(path, values))
        }
    }

    /** Refuses a [key] that offers an act this type doesn't declare: at start, or when an open key is first met. */
    fun checkKey(key: K) {
        val unknown = offers.offered(key) - acts.map { it.name }.toSet()
        require(unknown.isEmpty()) { "key $key offers undeclared acts $unknown" }
    }

    /** Act [name], whoever offers it. */
    fun act(name: String): Act =
        allActs.firstOrNull { it.name == name } ?: throw IllegalArgumentException("no act $name")

    /** Whether the service index offers act [name]. */
    fun atBookmark(name: String): Boolean = bookmarkActs.any { it.name == name }
}
