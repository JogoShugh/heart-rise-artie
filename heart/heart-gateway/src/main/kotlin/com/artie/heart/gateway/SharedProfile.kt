package com.artie.heart.gateway

import com.artie.heart.AlpsType
import com.artie.heart.Relation
import com.artie.heart.SemanticField
import com.artie.heart.Semantics
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import java.nio.file.Path

/**
 * A profile several connectors share, so that every gateway serving it serves one document, whichever tool is
 * behind it (findings.feature): a folder with the profile's data in LinkML, `<name>.linkml.yaml`, its one class the
 * profile's type and that class's slots its fields, and its relations, `relations.yaml`, each with what it means
 * whichever tool does it. A connector names the folder by its `shared-profile`.
 */
class SharedProfile(
    /** The profile's own URI, its LinkML schema's id: `https://w3id.org/heart-rise/profiles/finding`. */
    val id: String,
    val title: String,
    val doc: String,
    val semantics: Semantics,
    val relations: List<Relation>,
    /** Each field's range, by its name, as LinkML names it: `string`, `datetime`, an enum's name. */
    val ranges: Map<String, String>,
) {
    companion object {
        /** The shared profile [name] in [folder], or a refusal naming what is missing. */
        fun load(folder: Path, name: String): SharedProfile {
            val yaml = ObjectMapper(YAMLFactory())
            val file = "$name.linkml.yaml"
            val schema = yaml.readTree(folder.resolve(file).toFile())
            val classes = schema.path("classes").properties().toList()
            check(classes.size == 1) { "$folder/$file: one class, the profile's type, not ${classes.size}" }
            val (type, described) = classes.single()
            val fields = described.path("slots").map { it.asText() }.map { slot ->
                val about = schema.path("slots").path(slot)
                check(about.isObject) { "$folder/$file: $type names slot $slot, which slots lacks" }
                SemanticField(slot, about.path("description").asText())
            }
            val relations = yaml.readTree(folder.resolve(RELATIONS).toFile()).map { relation(folder, it) }
            val range = schema.path("default_range").asText(DEFAULT_RANGE)
            return SharedProfile(
                text(schema, "id", folder, file),
                text(schema, "title", folder, file),
                text(schema, "description", folder, file),
                Semantics(type, described.path("description").asText(), fields),
                relations,
                fields.associate { it.id to schema.path("slots").path(it.id).path("range").asText(range) },
            )
        }

        private const val RELATIONS = "relations.yaml"

        /** LinkML's own default range, when the schema names none. */
        private const val DEFAULT_RANGE = "string"

        private fun relation(folder: Path, node: JsonNode): Relation {
            val id = text(node, "id", folder, RELATIONS)
            val doc = text(node, "doc", folder, RELATIONS)
            val type = AlpsType.valueOf(text(node, "type", folder, RELATIONS).uppercase())
            return Relation(id, type, text(node, "title", folder, RELATIONS), doc, doc)
        }

        private fun text(node: JsonNode, key: String, folder: Path, file: String): String =
            checkNotNull(node.path(key).asText(null)) { "$folder/$file: no $key in $node" }
    }
}
