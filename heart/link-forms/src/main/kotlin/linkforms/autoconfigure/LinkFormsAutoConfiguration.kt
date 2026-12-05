package linkforms.autoconfigure

import linkforms.Asking
import linkforms.HAL_SCHEMA_FORMS
import linkforms.JsonSchemas
import linkforms.LinkForms
import linkforms.reactive.LinkFormsWebFilter
import linkforms.servlet.LinkFormsServletFilter
import linkforms.spring.ExcludedOperation
import linkforms.spring.HandlerOperations
import linkforms.spring.Mapping
import linkforms.spring.MediaTypeNames
import linkforms.spring.MediaTypePaths
import linkforms.spring.MediaTypeRules
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** What a service may set, under `linkforms`. None of it is needed. */
@ConfigurationProperties("linkforms")
class LinkFormsProperties {
    /** The profile forms follow: a client names it to ask for them, and an answer names it when it has them. */
    var profile: String = HAL_SCHEMA_FORMS

    /** By rel, the method a link means when its target answers more than one act, such as `discard: DELETE`. */
    var methods: Map<String, String> = emptyMap()

    /** Acts kept out of forms, beside those marked `@NoForm`. Their links stay: those are the service's to give. */
    var exclude: Exclude = Exclude()

    class Exclude {
        /** Rels whose links get no form, such as `discard`. */
        var rels: List<String> = emptyList()

        /** Operations that get no form, each a method and a path pattern, such as `POST /runs/{id}/assignment`. */
        var operations: List<String> = emptyList()
    }

    /**
     * By media type, the answers that get forms, beside handlers marked `@FormsFor`. A key is Spring's name for
     * a type in kebab case (`json` or `application-json`, `problem-json`, `hal-json`), or a type written whole
     * in brackets (`[application/vnd.acme+json]`). By default only `hal-json` gets forms, on every path.
     */
    var mediaTypes: Map<String, TypePaths> = emptyMap()

    class TypePaths {
        /** Path patterns whose answers get forms, such as `/runs/{id}`. Every path must be written out. */
        var paths: List<String>? = null

        /** Path patterns whose answers never get forms, whatever opts them in. */
        var excludePaths: List<String> = emptyList()
    }
}

/**
 * link-forms in a Spring Boot service: on its classpath, it is on. Each web stack gets its own filter,
 * loaded only when that stack is the one running.
 */
@AutoConfiguration
@EnableConfigurationProperties(LinkFormsProperties::class)
class LinkFormsAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    fun linkFormsSchemas() = JsonSchemas()

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(name = ["org.springframework.web.servlet.DispatcherServlet"])
    class Servlet {
        @Bean
        fun linkFormsServletFilter(
            properties: LinkFormsProperties,
            schemas: JsonSchemas,
            mappings: ObjectProvider<org.springframework.web.servlet.mvc.method.RequestMappingInfoHandlerMapping>,
        ) = LinkFormsServletFilter(
            forms(properties, schemas) { mappings.orderedStream().toList().flatMap(LinkFormsServletFilter::mappings) },
            Asking(properties.profile),
        )
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.REACTIVE)
    @ConditionalOnClass(name = ["org.springframework.web.reactive.DispatcherHandler"])
    class Reactive {
        @Bean
        fun linkFormsWebFilter(
            properties: LinkFormsProperties,
            schemas: JsonSchemas,
            mappings: ObjectProvider<org.springframework.web.reactive.result.method.RequestMappingInfoHandlerMapping>,
        ) = LinkFormsWebFilter(
            forms(properties, schemas) { mappings.orderedStream().toList().flatMap(LinkFormsWebFilter::mappings) },
            Asking(properties.profile),
        )
    }

    private companion object {
        fun forms(properties: LinkFormsProperties, schemas: JsonSchemas, mappings: () -> List<Mapping>): LinkForms {
            val operations = HandlerOperations(mappings, properties.exclude.operations.map(::ExcludedOperation))
            val mediaTypes = MediaTypeRules(mediaTypePaths(properties.mediaTypes), operations::formsFor)
            return LinkForms(
                operations,
                schemas,
                properties.methods,
                properties.profile,
                properties.exclude.rels.map(String::trim).toSet(),
                mediaTypes::takes,
            )
        }

        /** The settings by media type; HAL keeps every path unless its paths are set. Fails on an unknown name. */
        fun mediaTypePaths(settings: Map<String, LinkFormsProperties.TypePaths>): Map<String, MediaTypePaths> =
            settings.entries.groupBy({ MediaTypeNames.resolve(it.key) }, { it.value }).mapValues { (type, all) ->
                val default = if (type == MediaTypeNames.HAL) listOf(MediaTypeRules.EVERY_PATH) else emptyList()
                val paths = all.mapNotNull { it.paths }.ifEmpty { listOf(default) }.flatten()
                MediaTypePaths(paths, all.flatMap { it.excludePaths })
            }
    }
}
