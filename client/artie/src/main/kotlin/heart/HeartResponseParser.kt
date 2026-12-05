package heart

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI

/**
 * Reads a Layer 1 representation in either dialect (SPEC §6.1). Its controls are
 * read only when it says it conforms to the dialect's profile (HTTP: `Link: rel="profile"`,
 * or its own `_links.profile` from a host that can't send one; the old media-type
 * parameter is not accepted); otherwise it is data only. Plain target hrefs are resolved
 * against the URL it came from; templated ones are kept as templates for the
 * act to expand.
 */
object HeartResponseParser {

    /** HAL-SCHEMA-FORMS-HR Rule 1. */
    private const val TEMPLATE_POINTERS = "hr:templatePointers"

    /** [named], when given, is the resource the answer says it represents (Content-Location): it wins over self. */
    fun parse(
        received: Received,
        url: String,
        dialect: Dialect = Dialect.HAL_SCHEMA_FORMS,
        named: String? = null,
    ): HeartRepresentation {
        val root = Json.parseToJsonElement(received.body).jsonObject
        // A host that can't send the Link header (a static file host) names the profile in the resource's own links.
        val profiles = received.profiles.ifEmpty { listOfNotNull(linkHref(root, "profile")) }
        // HAL-FORMS has a media type of its own, which says the dialect; HAL Schema Forms needs its profile.
        val halForms = dialect == Dialect.HAL_FORMS && received.mediaType == dialect.mediaType
        // An answer that names no profile, such as plain JSON, is data only: no controls are taken from it.
        if (!halForms && (!dialect.heart || profiles.none { it in dialect.profiles })) {
            return HeartRepresentation(named ?: url, stateOf(root), Manifest(base = url), received.validator)
        }
        // An act's response comes from the action URL; its self link says which resource it is.
        val self = linkHref(root, "self")
        return HeartRepresentation(
            url = named ?: self?.let { URI(url).resolve(it).toString() } ?: url,
            state = stateOf(root),
            manifest = if (dialect == Dialect.HAL_FORMS) {
                Manifest(HalFormsTemplates.forms(root, url), base = url)
            } else {
                manifest(root, url).copy(profiles = profiles)
            },
            etag = received.validator,
            forms = linkObject(root, FORMS_REL)?.let { link(it, url) },
            related = related(root, url),
        )
    }

    /** SPEC §6.1: the state is the body without exactly these four; any other member is state. */
    private val CONTROLS = setOf(LINKS, EMBEDDED, FORMS, HalFormsTemplates.TEMPLATES)

    private val stateOf: (JsonObject) -> JsonObject = { body -> JsonObject(body.filterKeys { it !in CONTROLS }) }

    /**
     * A resource object's links and its embedded resources, each by the rel the server wrote: one
     * object or an array of them. An embedded object without a self link names no resource, so it is skipped.
     */
    private fun related(root: JsonObject, base: String): Related {
        fun resource(obj: JsonObject): HeartEmbedded? {
            val self = linkObject(obj, "self")?.let { link(it, base) } ?: return null
            return HeartEmbedded(self.href, self.title, stateOf(obj), related(obj, base))
        }
        val embedded = root[EMBEDDED]?.jsonObject.orEmpty().mapValues { (_, value) ->
            when (value) {
                is JsonArray -> value.mapNotNull { (it as? JsonObject)?.let(::resource) }
                is JsonObject -> listOfNotNull(resource(value))
                else -> emptyList()
            }
        }
        return Related(links(root, base), embedded)
    }

    /**
     * The manifest a document carries: its `_forms`, its explanation link
     * (SPEC §6.12) and its CURIEs. Layer 1 at L0; the affordance set at L1, L2.
     */
    fun manifest(root: JsonObject, base: String): Manifest =
        Manifest(forms(root, base), linkObject(root, UNAVAILABLE_REL)?.let { link(it, base) }, Curies.of(root), base)

    /** Every link but `curies`, by the rel the server wrote. A rel with one link or an array of them. */
    private fun links(root: JsonObject, base: String): Map<String, List<HeartLink>> =
        root[LINKS]?.jsonObject.orEmpty().filterKeys { it != "curies" }.mapValues { (_, value) ->
            when (value) {
                is JsonArray -> value.mapNotNull { (it as? JsonObject)?.let { obj -> link(obj, base) } }
                is JsonObject -> listOfNotNull(link(value, base))
                else -> emptyList()
            }
        }

    private fun link(obj: JsonObject, base: String): HeartLink? {
        val href = obj["href"]?.jsonPrimitive?.content ?: return null
        val templated = obj["templated"]?.jsonPrimitive?.booleanOrNull == true
        return HeartLink(
            href = if (templated) resolveTemplate(href, base) else URI(base).resolve(href).toString(),
            // Only a text is a title.
            title = (obj["title"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
            integrity = obj["integrity"]?.jsonPrimitive?.content,
            templated = templated,
            type = obj["type"]?.jsonPrimitive?.content,
        )
    }

    /**
     * A URI Template (RFC 6570) is not a URI until it is expanded: its expressions are set aside while
     * it is resolved against [base], then put back, so a relative template resolves and nothing is parsed
     * that isn't a URI.
     */
    /** [href], resolved against [base] with its template expressions left as they are (RFC 6570). */
    internal fun resolveTemplate(href: String, base: String): String {
        val expressions = EXPRESSION.findAll(href).map { it.value }.toList()
        var at = 0
        val held = EXPRESSION.replace(href) { "${HOLE}${at++}$HOLE" }
        return URI(base).resolve(held).toString()
            .replace(Regex("$HOLE(\\d+)$HOLE")) { expressions[it.groupValues[1].toInt()] }
    }

    private val EXPRESSION = Regex("\\{[^}]*}")
    private const val HOLE = "zzheartexpr"

    /** The `_forms` of a Layer 1 body (L0) or of a Layer 2 affordance set (L1, L2). */
    fun forms(root: JsonObject, base: String): Map<String, AffordanceForm> {
        val curies = Curies.of(root)
        return root[FORMS]?.jsonObject.orEmpty().mapValues { (rel, form) ->
            form(rel, form.jsonObject, base).copy(relation = Curies.relation(rel, curies, base))
        }
    }

    /** The link object whose rel, after CURIE expansion, is [rel]. */
    private fun linkObject(root: JsonObject, rel: String): JsonObject? {
        val links = root[LINKS]?.jsonObject ?: return null
        val curies = Curies.of(root)
        return links.keys.firstOrNull { Curies.expand(it, curies) == rel }?.let { links[it] as? JsonObject }
    }

    private fun linkHref(root: JsonObject, rel: String): String? =
        root[LINKS]?.jsonObject?.get(rel)?.jsonObject?.get("href")?.jsonPrimitive?.content

    private fun form(rel: String, obj: JsonObject, base: String): AffordanceForm {
        val target = obj[LINKS]?.jsonObject?.get("target")?.jsonObject ?: error("affordance '$rel' has no target link")
        val href = target["href"]?.jsonPrimitive?.content ?: error("affordance '$rel' target has no href")
        val templated = target["templated"]?.jsonPrimitive?.booleanOrNull == true
        return AffordanceForm(
            rel = rel,
            // A target that is no template is kept as written: a brace in it is a character, sent encoded.
            target = if (templated) href else URI(base).resolve(Uris.braces(href)).toString(),
            templated = templated,
            // A form that names no method is a POST, as one that names no content type sends JSON.
            method = obj["method"]?.jsonPrimitive?.content ?: "POST",
            contentType = obj["contentType"]?.jsonPrimitive?.content ?: "application/json",
            schema = obj["schema"]?.jsonObject ?: error("affordance '$rel' has no schema"),
            // Only a pointer that is text counts.
            templatePointers = (obj[TEMPLATE_POINTERS] as? JsonObject).orEmpty()
                .filterValues { it is JsonPrimitive && it.isString }
                .mapValues { (_, pointer) -> pointer.jsonPrimitive.content },
            title = obj["title"]?.jsonPrimitive?.content,
            description = obj["description"]?.jsonPrimitive?.content,
            integrity = obj["hr:integrity"]?.jsonPrimitive?.content,
        )
    }
}
