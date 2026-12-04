package linkforms.spring

import linkforms.Operation
import linkforms.Operations
import org.springframework.core.ReactiveAdapterRegistry
import org.springframework.core.ResolvableType
import org.springframework.http.HttpEntity
import org.springframework.http.MediaType
import org.springframework.http.server.PathContainer
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMethod
import org.springframework.web.method.HandlerMethod
import org.springframework.web.util.pattern.PathPattern
import org.springframework.web.util.pattern.PathPatternParser
import java.lang.reflect.Type

/** One request mapping, MVC or WebFlux: the paths it matches, the methods it answers, its handler, what it reads. */
class Mapping(
    val patterns: List<PathPattern>,
    val methods: Set<String>,
    val handler: HandlerMethod,
    val consumes: Set<MediaType>,
) {
    companion object {
        /** A mapping that names no method answers every one. */
        fun methods(declared: Set<RequestMethod>): Set<String> =
            declared.ifEmpty { RequestMethod.entries.toSet() }.map { it.name }.toSet()

        /** A pattern as Spring writes it, or null for an old-style one the path-pattern parser refuses. */
        fun pattern(text: String): PathPattern? =
            runCatching { PathPatternParser.defaultInstance.parse(text) }.getOrNull()
    }
}

/**
 * The acts a Spring service answers at a path, read from its request mappings. For each method the most
 * specific pattern that matches wins, as it does when Spring dispatches. Mappings are read once, at the
 * first request, when every handler is registered.
 */
class HandlerOperations(mappings: () -> List<Mapping>) : Operations {
    private val all by lazy(mappings)

    override fun at(path: String): List<Operation> {
        val container = PathContainer.parsePath(path)
        return all.flatMap { mapping -> mapping.patterns.filter { it.matches(container) }.map { it to mapping } }
            .flatMap { (pattern, mapping) -> mapping.methods.map { Triple(it, pattern, mapping) } }
            .groupBy { it.first }
            .map { (method, matches) ->
                operation(method, matches.minWith(compareBy(PathPattern.SPECIFICITY_COMPARATOR) { it.second }).third)
            }
    }

    private fun operation(method: String, mapping: Mapping) =
        Operation(method, bodyOf(mapping.handler), mapping.consumes.firstOrNull()?.toString())

    /** The type of the handler's `@RequestBody`, out of any `Mono`, `Flux` or `HttpEntity` around it. */
    private fun bodyOf(handler: HandlerMethod): Type? = handler.methodParameters
        .firstOrNull { it.hasParameterAnnotation(RequestBody::class.java) }
        ?.let { unwrapped(ResolvableType.forMethodParameter(it)) }

    private fun unwrapped(type: ResolvableType): Type {
        val raw = type.resolve()
        val wrapped = raw != null &&
            (REACTIVE.getAdapter(raw) != null || HttpEntity::class.java.isAssignableFrom(raw))
        return if (wrapped) type.getGeneric(0).type else type.type
    }

    private companion object {
        val REACTIVE: ReactiveAdapterRegistry = ReactiveAdapterRegistry.getSharedInstance()
    }
}
