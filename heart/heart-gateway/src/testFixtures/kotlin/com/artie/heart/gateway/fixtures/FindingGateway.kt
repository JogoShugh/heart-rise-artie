package com.artie.heart.gateway.fixtures

import com.artie.heart.gateway.Connector
import com.artie.heart.gateway.Gateway
import com.artie.heart.gateway.GatewaySpec
import com.artie.heart.http4k.Credentials
import com.fasterxml.jackson.databind.ObjectMapper
import org.http4k.core.HttpHandler
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/**
 * The gateway in front of a security tool, as a client meets it: the [connector] folder (the shipped ones are
 * heart-gateway/connectors/sonarqube and connectors/veracode), the tool as its own upstream.openapi.yaml there
 * describes it, and the tool at [upstreamUrl]. A client calls with [TOKEN]. In process, with no network.
 */
object FindingGateway {
    /** The credential a client of the gateway calls with. */
    const val TOKEN = "finding-token"

    /** The gateway; with [connectorUrl], told where its connector's folder is (GATEWAY_CONNECTOR_URL). */
    fun handler(tool: HttpHandler, connector: Path, upstreamUrl: String, connectorUrl: String? = null): HttpHandler =
        serve(gateway(tool, connector, upstreamUrl, connectorUrl))

    /**
     * The gateway as it starts with OPENLINEAGE_URL set: it sends its mapping's lineage to [lineage], the lineage
     * server, before it serves.
     */
    fun started(tool: HttpHandler, connector: Path, upstreamUrl: String, lineage: HttpHandler): HttpHandler =
        gateway(tool, connector, upstreamUrl).also { it.sendLineage(lineage) }.let(::serve)

    private fun gateway(tool: HttpHandler, connector: Path, upstreamUrl: String, connectorUrl: String? = null): Gateway {
        val loaded = Connector.load(connector, ObjectMapper())
        val description = Files.readString(connector.resolve("upstream.openapi.yaml"))
        return Gateway(
            GatewaySpec(description, loaded.reads),
            tool,
            loaded.profile,
            connector = loaded,
            upstreamUrl = upstreamUrl,
            connectorUrl = connectorUrl,
        )
    }

    private fun serve(gateway: Gateway): HttpHandler = gateway.handler(Credentials.parse(users = "", tokens = sha256(TOKEN)))

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
