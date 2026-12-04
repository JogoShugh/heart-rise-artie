package linkforms.autoconfigure

import linkforms.Asking
import linkforms.HAL_SCHEMA_FORMS
import linkforms.JsonSchemas
import linkforms.LinkForms
import linkforms.reactive.LinkFormsWebFilter
import linkforms.servlet.LinkFormsServletFilter
import linkforms.spring.HandlerOperations
import linkforms.spring.Mapping
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** What a service may set, under `linkforms`. Neither is needed. */
@ConfigurationProperties("linkforms")
class LinkFormsProperties {
    /** The profile forms follow: a client names it to ask for them, and an answer names it when it has them. */
    var profile: String = HAL_SCHEMA_FORMS

    /** By rel, the method a link means when its target answers more than one act, such as `discard: DELETE`. */
    var methods: Map<String, String> = emptyMap()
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
        fun forms(properties: LinkFormsProperties, schemas: JsonSchemas, mappings: () -> List<Mapping>) =
            LinkForms(HandlerOperations(mappings), schemas, properties.methods, properties.profile)
    }
}
