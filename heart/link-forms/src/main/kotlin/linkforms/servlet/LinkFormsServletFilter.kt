package linkforms.servlet

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import linkforms.Asking
import linkforms.Here
import linkforms.LinkForms
import linkforms.spring.Mapping
import org.springframework.http.HttpHeaders
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.servlet.mvc.method.RequestMappingInfoHandlerMapping
import org.springframework.web.util.ContentCachingResponseWrapper
import java.net.URI

/**
 * link-forms on Spring MVC. Every answer says it varies by what a client asks for. An answer to a
 * client that asks for forms is held until the handler has written it, then given its forms.
 */
class LinkFormsServletFilter(private val forms: LinkForms, private val asking: Asking) : OncePerRequestFilter() {
    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        response.addHeader(HttpHeaders.VARY, VARY)
        val asks = asking.forms(
            request.getHeaders(HttpHeaders.ACCEPT).toList(),
            request.getHeaders(ACCEPT_PROFILE).toList(),
        )
        if (!asks) {
            chain.doFilter(request, response)
            return
        }
        val held = ContentCachingResponseWrapper(response)
        chain.doFilter(request, held)
        rewrite(request, held)
        held.copyBodyToResponse()
    }

    private fun rewrite(request: HttpServletRequest, held: ContentCachingResponseWrapper) {
        val path = request.requestURI.removePrefix(request.contextPath)
        val contentType = held.contentType?.takeIf { forms.takes(it, request.method, path) } ?: return
        val origin = URI(request.scheme, null, request.serverName, request.serverPort, "/", null, null)
        val here = Here(origin, request.contextPath)
        val rewritten = forms.rewrite(held.contentAsByteArray, here) ?: return
        held.resetBuffer()
        held.contentType = forms.contentType(contentType)
        held.addHeader(HttpHeaders.LINK, forms.profileLink)
        held.outputStream.write(rewritten)
    }

    companion object {
        const val VARY = "Accept, Accept-Profile"
        const val ACCEPT_PROFILE = "Accept-Profile"

        /** The request mappings of a Spring MVC handler mapping. */
        fun mappings(mapping: RequestMappingInfoHandlerMapping): List<Mapping> =
            mapping.handlerMethods.map { (info, handler) ->
                Mapping(
                    info.patternValues.mapNotNull(Mapping::pattern),
                    Mapping.methods(info.methodsCondition.methods),
                    handler,
                    info.consumesCondition.consumableMediaTypes,
                )
            }
    }
}
