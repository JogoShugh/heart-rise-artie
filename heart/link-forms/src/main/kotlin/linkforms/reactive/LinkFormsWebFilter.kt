package linkforms.reactive

import linkforms.Asking
import linkforms.Here
import linkforms.LinkForms
import linkforms.spring.Mapping
import org.reactivestreams.Publisher
import org.springframework.core.io.buffer.DataBuffer
import org.springframework.core.io.buffer.DataBufferUtils
import org.springframework.http.HttpHeaders
import org.springframework.http.server.reactive.ServerHttpResponse
import org.springframework.http.server.reactive.ServerHttpResponseDecorator
import org.springframework.web.reactive.result.method.RequestMappingInfoHandlerMapping
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import org.springframework.web.server.WebFilterChain
import org.springframework.web.util.UriComponentsBuilder
import reactor.core.publisher.Mono

/**
 * link-forms on Spring WebFlux. Every answer says it varies by what a client asks for. An answer to a
 * client that asks for forms is joined into one buffer when the handler writes it, then given its forms.
 */
class LinkFormsWebFilter(private val forms: LinkForms, private val asking: Asking) : WebFilter {
    override fun filter(exchange: ServerWebExchange, chain: WebFilterChain): Mono<Void> {
        val request = exchange.request
        exchange.response.headers.add(HttpHeaders.VARY, VARY)
        // By name, not as a Map: Spring 7's HttpHeaders is no longer one, so Map's get(Object) is gone there.
        val asks = asking.forms(
            request.headers.getValuesAsList(HttpHeaders.ACCEPT),
            request.headers.getValuesAsList(ACCEPT_PROFILE),
        )
        if (!asks) return chain.filter(exchange)
        val origin = UriComponentsBuilder.fromUri(request.uri).replacePath("/").replaceQuery(null).build().toUri()
        val here = Here(origin, request.path.contextPath().value())
        val asked = Asked(request.method.name(), request.path.pathWithinApplication().value())
        return chain.filter(exchange.mutate().response(WithForms(exchange.response, forms, here, asked)).build())
    }

    companion object {
        const val VARY = "Accept, Accept-Profile"
        const val ACCEPT_PROFILE = "Accept-Profile"

        /** The request mappings of a Spring WebFlux handler mapping. */
        fun mappings(mapping: RequestMappingInfoHandlerMapping): List<Mapping> =
            mapping.handlerMethods.map { (info, handler) ->
                Mapping(
                    info.patternsCondition.patterns.toList(),
                    Mapping.methods(info.methodsCondition.methods),
                    handler,
                    info.consumesCondition.consumableMediaTypes,
                )
            }
    }
}

/** The request an answer is to: its method, and its path within the service. */
private class Asked(val method: String, val path: String)

private class WithForms(
    response: ServerHttpResponse,
    private val forms: LinkForms,
    private val here: Here,
    private val asked: Asked,
) : ServerHttpResponseDecorator(response) {
    override fun writeWith(body: Publisher<out DataBuffer>): Mono<Void> {
        val contentType = headers.contentType?.toString()?.takeIf { forms.takes(it, asked.method, asked.path) }
            ?: return super.writeWith(body)
        return DataBufferUtils.join(body).flatMap { joined ->
            val bytes = ByteArray(joined.readableByteCount()).also { joined.read(it) }
            DataBufferUtils.release(joined)
            val rewritten = forms.rewrite(bytes, here)
            if (rewritten != null) {
                headers.set(HttpHeaders.CONTENT_TYPE, forms.contentType(contentType))
                headers.add(HttpHeaders.LINK, forms.profileLink)
                headers.contentLength = rewritten.size.toLong()
            }
            write(rewritten ?: bytes)
        }
    }

    private fun write(bytes: ByteArray): Mono<Void> = super.writeWith(Mono.just(bufferFactory().wrap(bytes)))
}
