package org.springdoc.api

import java.util.Locale

/**
 * The OpenAPI document springdoc serves, read in process: no HTTP call, and no security in the way.
 * springdoc's `getOpenApi` and `writeJsonValue` are protected, so this sits in their package. Both have
 * kept their shape from springdoc 2 to springdoc 3; link-forms' facts test fails the build if one changes.
 */
class LinkFormsSpringdoc(private val resource: AbstractOpenApiResource) : () -> String {
    override fun invoke(): String =
        String(resource.writeJsonValue(resource.getOpenApi(Locale.getDefault())), Charsets.UTF_8)
}
