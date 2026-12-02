package io.github.shenyizhi372glitch.qingfengcard.kernel.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Lossless wrapper around a SillyTavern V2/V3 character card JSON object.
 *
 * All unknown fields and `extensions` (such as `tavern_helper` and `regex_scripts`) are preserved
 * untouched across reads and updates.
 */
data class CardDocument(
    val raw: JsonObject,
) {
    val spec: String?
        get() = (raw["spec"] as? JsonPrimitive)?.content

    val specVersion: String?
        get() = (raw["spec_version"] as? JsonPrimitive)?.content

    val name: String
        get() = dataObject?.get("name")?.jsonPrimitive?.content
            ?: raw["name"]?.jsonPrimitive?.content
            ?: ""

    private val dataObject: JsonObject?
        get() = raw["data"] as? JsonObject

    fun withName(newName: String): CardDocument {
        val updated = buildJsonObject {
            for ((key, value) in raw) {
                if (key == "data" && value is JsonObject) {
                    put("data", buildJsonObject {
                        for ((dataKey, dataValue) in value) {
                            if (dataKey != "name") put(dataKey, dataValue)
                        }
                        put("name", JsonPrimitive(newName))
                    })
                } else if (key != "name" || dataObject != null) {
                    put(key, value)
                }
            }
            if (dataObject == null) {
                put("name", JsonPrimitive(newName))
            }
        }
        return CardDocument(updated)
    }

    fun toJsonString(pretty: Boolean = false): String {
        val formatter = if (pretty) prettyJson else compactJson
        return formatter.encodeToString(JsonObject.serializer(), raw)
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
