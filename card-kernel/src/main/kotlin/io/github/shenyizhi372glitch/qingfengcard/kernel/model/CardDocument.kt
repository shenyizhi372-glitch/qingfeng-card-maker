package io.github.shenyizhi372glitch.qingfengcard.kernel.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Lossless wrapper around a SillyTavern V2/V3 character card JSON object.
 *
 * Reads and updates support both root-level V2 fields and `data.*` fields (V2-spec / V3),
 * while preserving all unknown fields and `extensions` untouched.
 */
data class CardDocument(
    val raw: JsonObject,
) {
    val spec: String?
        get() = (raw["spec"] as? JsonPrimitive)?.content

    val specVersion: String?
        get() = (raw["spec_version"] as? JsonPrimitive)?.content

    val dataObject: JsonObject?
        get() = raw["data"] as? JsonObject

    val extensionsObject: JsonObject?
        get() = (dataObject?.get("extensions") as? JsonObject)
            ?: (raw["extensions"] as? JsonObject)

    val characterBookObject: JsonObject?
        get() = (dataObject?.get("character_book") as? JsonObject)
            ?: (raw["character_book"] as? JsonObject)

    val name: String
        get() = readString("name")

    val description: String
        get() = readString("description")

    val personality: String
        get() = readString("personality")

    val scenario: String
        get() = readString("scenario")

    val firstMes: String
        get() = readString("first_mes")

    val alternateGreetings: List<String>
        get() = readStringList("alternate_greetings")

    val mesExample: String
        get() = readString("mes_example")

    val systemPrompt: String
        get() = readString("system_prompt")

    val postHistoryInstructions: String
        get() = readString("post_history_instructions")

    val creatorNotes: String
        get() = readString("creator_notes")

    val tags: List<String>
        get() = readStringList("tags")

    /**
     * Number of entries inside `character_book.entries`, supporting both JSON array (V2/V3 standard)
     * and JSON object map (SillyTavern internal worldinfo export variant).
     */
    val characterBookEntriesCount: Int
        get() = when (val entries = characterBookObject?.get("entries")) {
            is JsonArray -> entries.size
            is JsonObject -> entries.size
            else -> 0
        }

    fun readString(fieldName: String): String {
        val fromData = (dataObject?.get(fieldName) as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (fromData != null) return fromData
        return (raw[fieldName] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: ""
    }

    fun readStringList(fieldName: String): List<String> {
        val array = (dataObject?.get(fieldName) as? JsonArray)
            ?: (raw[fieldName] as? JsonArray)
            ?: return emptyList()
        return array.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
    }

    fun withDataStringField(fieldName: String, value: String): CardDocument {
        val updated = buildJsonObject {
            for ((key, element) in raw) {
                if (key == "data" && element is JsonObject) {
                    put("data", upsertJsonField(element, fieldName, JsonPrimitive(value)))
                } else if (dataObject == null && key == fieldName) {
                    put(fieldName, JsonPrimitive(value))
                } else {
                    put(key, element)
                }
            }
            if (dataObject == null && !raw.containsKey(fieldName)) {
                put(fieldName, JsonPrimitive(value))
            }
        }
        return CardDocument(updated)
    }

    fun withName(newName: String): CardDocument = withDataStringField("name", newName)

    fun withDescription(newDescription: String): CardDocument = withDataStringField("description", newDescription)

    fun withFirstMes(newFirstMes: String): CardDocument = withDataStringField("first_mes", newFirstMes)

    fun withCreatorNotes(newCreatorNotes: String): CardDocument = withDataStringField("creator_notes", newCreatorNotes)

    fun toJsonString(pretty: Boolean = false): String {
        val formatter = if (pretty) prettyJson else compactJson
        return formatter.encodeToString(JsonObject.serializer(), raw)
    }

    private fun upsertJsonField(source: JsonObject, fieldName: String, newValue: JsonElement): JsonObject {
        return buildJsonObject {
            for ((k, v) in source) {
                if (k != fieldName) put(k, v)
            }
            put(fieldName, newValue)
        }
    }

    companion object {
        private val compactJson = Json { encodeDefaults = false }
        private val prettyJson = Json { prettyPrint = true }

        fun parse(jsonText: String): CardDocument {
            val element = compactJson.parseToJsonElement(jsonText)
            return CardDocument(element.jsonObject)
        }
    }
}
