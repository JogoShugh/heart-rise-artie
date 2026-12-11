package com.artie.heart.gateway

import com.artie.heart.http4k.HeartSettings
import org.http4k.client.JavaHttpClient
import org.http4k.core.Method
import org.http4k.core.Request
import org.http4k.core.Uri
import org.http4k.core.then
import org.http4k.filter.ClientFilters
import org.http4k.server.asServer
import java.io.File

/**
 * Starts a gateway from its environment ([GatewayConfig]): reads the
 * upstream's description once, and its connector if it has one, builds the
 * resource types, sends its mapping's lineage to the lineage server if one is
 * set (a refusal is said, and the gateway serves all the same), and serves
 * them on its port until stopped.
 */
fun main() {
    val config = GatewayConfig.from(System.getenv())
    val settings = config.upstream
    val upstream = ClientFilters.SetBaseUriFrom(Uri.of(settings.url)).then(JavaHttpClient())
    val spec = if (settings.spec.startsWith("http://") || settings.spec.startsWith("https://")) {
        val request = Request(Method.GET, settings.spec)
        val signed = settings.auth.authorization()?.let { request.header("Authorization", it) } ?: request
        JavaHttpClient()(signed).also { check(it.status.successful) { "${settings.spec}: ${it.status}" } }.bodyString()
    } else {
        File(settings.spec).readText()
    }
    val mapper = HeartSettings.defaultMapper()
    val connector = config.connector?.let { Connector.load(it, mapper) }
    val profile = connector?.profile ?: checkNotNull(config.profile)
    val gateway = Gateway(
        GatewaySpec(spec, connector?.reads),
        upstream,
        profile,
        settings.auth,
        mapper,
        connector,
        upstreamUrl = settings.url,
        record = config.record?.let { UpstreamRecord(it, mapper, settings.url) },
        connectorUrl = config.connectorUrl,
    )
    config.lineage?.let { url ->
        val answers = gateway.sendLineage(ClientFilters.SetBaseUriFrom(Uri.of(url)).then(JavaHttpClient()))
        System.err.println("OPENLINEAGE_URL: sent ${answers.size} lineage events, answered ${answers.joinToString()}")
    }
    val serving = config.serving
    val heart = HeartSettings(mapper = mapper, limits = serving.limits)
    val hub = config.webhookSecret?.let { Hub(it, settings.url, mapper) }
    gateway.handler(serving.credentials, heart, serving.care, hub, serving.dam).asServer(listener(serving)).start()
        .block()
}
