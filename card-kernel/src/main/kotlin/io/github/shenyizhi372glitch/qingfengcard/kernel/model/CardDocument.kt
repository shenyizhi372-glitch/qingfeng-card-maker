package io.github.shenyizhi372glitch.qingfengcard.kernel.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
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

    fun readWorldbookEntries(): List<WorldbookEntry> {
        val rawEntries = characterBookObject?.get("entries") ?: return emptyList()
        val entryObjects = when (rawEntries) {
            is JsonArray -> rawEntries.mapNotNull { it as? JsonObject }
            is JsonObject -> rawEntries.values.mapNotNull { it as? JsonObject }
            else -> emptyList()
        }
        return entryObjects.mapIndexed { index, obj ->
            val keysArray = (obj["keys"] as? JsonArray) ?: (obj["key"] as? JsonArray)
            val keys = keysArray
                ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
                ?: emptyList()
            val id = (obj["id"] as? JsonPrimitive)?.intOrNull ?: index
            val content = (obj["content"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: ""
            val comment = (obj["comment"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?: (obj["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                ?: ""
            val constant = (obj["constant"] as? JsonPrimitive)?.booleanOrNull ?: false
            val enabled = (obj["enabled"] as? JsonPrimitive)?.booleanOrNull
                ?: ((obj["disable"] as? JsonPrimitive)?.booleanOrNull?.not() ?: true)
            val order = (obj["insertion_order"] as? JsonPrimitive)?.intOrNull
                ?: (obj["order"] as? JsonPrimitive)?.intOrNull
                ?: 100

            WorldbookEntry(
                id = id,
                keys = keys,
                content = content,
                comment = comment,
                constant = constant,
                enabled = enabled,
                insertionOrder = order,
            )
        }
    }

    fun withWorldbookEntries(entries: List<WorldbookEntry>): CardDocument {
        val existingBook = characterBookObject ?: buildJsonObject {
            put("name", JsonPrimitive(if (name.isNotBlank()) "$name Worldbook" else "Worldbook"))
        }
        val existingEntriesById = buildMap<Int, JsonObject> {
            val rawEntries = existingBook["entries"]
            val list = when (rawEntries) {
                is JsonArray -> rawEntries.mapNotNull { it as? JsonObject }
                is JsonObject -> rawEntries.values.mapNotNull { it as? JsonObject }
                else -> emptyList()
            }
            list.forEachIndexed { idx, obj ->
                val entryId = (obj["id"] as? JsonPrimitive)?.intOrNull ?: idx
                put(entryId, obj)
            }
        }

        val updatedEntriesArray = buildJsonArray {
            entries.forEachIndexed { idx, entry ->
                val base = existingEntriesById[entry.id]
                add(
                    buildJsonObject {
                        if (base != null) {
                            for ((k, v) in base) {
                                if (k !in MANAGED_WORLDBOOK_KEYS) put(k, v)
                            }
                        }
                        put("id", JsonPrimitive(entry.id))
                        put("keys", buildJsonArray { entry.keys.forEach { add(JsonPrimitive(it)) } })
                        put("content", JsonPrimitive(entry.content))
                        put("comment", JsonPrimitive(entry.comment))
                        put("constant", JsonPrimitive(entry.constant))
                        put("enabled", JsonPrimitive(entry.enabled))
                        put("insertion_order", JsonPrimitive(entry.insertionOrder))
                        if (base?.containsKey("position") != true) {
                            put("position", JsonPrimitive("before_char"))
                        }
                        if (base?.containsKey("secondary_keys") != true) {
                            put("secondary_keys", buildJsonArray { })
                        }
                        if (base?.containsKey("selective") != true) {
                            put("selective", JsonPrimitive(true))
                        }
                        if (base?.containsKey("extensions") != true) {
                            put("extensions", buildJsonObject { })
                        }
                    },
                )
            }
        }

        val updatedBook = upsertJsonField(existingBook, "entries", updatedEntriesArray)
        return withDataElement("character_book", updatedBook)
    }

    fun withDataStringField(fieldName: String, value: String): CardDocument =
        withDataElement(fieldName, JsonPrimitive(value))

    fun withDataStringList(fieldName: String, values: List<String>): CardDocument =
        withDataElement(
            fieldName,
            buildJsonArray { values.forEach { add(JsonPrimitive(it)) } },
        )

    private fun withDataElement(fieldName: String, newValue: JsonElement): CardDocument {
        val updated = buildJsonObject {
            for ((key, element) in raw) {
                if (key == "data" && element is JsonObject) {
                    put("data", upsertJsonField(element, fieldName, newValue))
                } else if (dataObject == null && key == fieldName) {
                    put(fieldName, newValue)
                } else {
                    put(key, element)
                }
            }
            if (dataObject == null && !raw.containsKey(fieldName)) {
                put(fieldName, newValue)
            }
        }
        return CardDocument(updated)
    }

    fun withName(newName: String): CardDocument = withDataStringField("name", newName)

    fun withDescription(newDescription: String): CardDocument = withDataStringField("description", newDescription)

    fun withPersonality(newPersonality: String): CardDocument = withDataStringField("personality", newPersonality)

    fun withScenario(newScenario: String): CardDocument = withDataStringField("scenario", newScenario)

    fun withFirstMes(newFirstMes: String): CardDocument = withDataStringField("first_mes", newFirstMes)

    fun withAlternateGreetings(greetings: List<String>): CardDocument =
        withDataStringList("alternate_greetings", greetings)

    fun withSystemPrompt(newSystemPrompt: String): CardDocument =
        withDataStringField("system_prompt", newSystemPrompt)

    fun withPostHistoryInstructions(newInstructions: String): CardDocument =
        withDataStringField("post_history_instructions", newInstructions)

    fun withCreatorNotes(newCreatorNotes: String): CardDocument = withDataStringField("creator_notes", newCreatorNotes)

    fun withTags(newTags: List<String>): CardDocument = withDataStringList("tags", newTags)

    fun readRegexScripts(): List<RegexScript> {
        val array = extensionsObject?.get("regex_scripts") as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            runCatching { compactJson.decodeFromJsonElement(RegexScript.serializer(), element) }.getOrNull()
        }
    }

    fun withRegexScripts(scripts: List<RegexScript>): CardDocument {
        val currentExt = extensionsObject ?: buildJsonObject { }
        val encodedArray = buildJsonArray {
            scripts.forEach { script ->
                add(compactJson.encodeToJsonElement(RegexScript.serializer(), script))
            }
        }
        val updatedExt = upsertJsonField(currentExt, "regex_scripts", encodedArray)
        return withDataElement("extensions", updatedExt)
    }

    fun toJsonString(pretty: Boolean = false): String {
        val formatter = if (pretty) prettyJson else compactJson
        return formatter.encodeToString(JsonObject.serializer(), raw)
    }

    /**
     * Generates a V2-compatible JSON string (`chara_card_v2`) projected from the primary V3 document,
     * used when dual-writing `chara` alongside `ccv3` into PNG metadata.
     */
    fun toV2CompatJsonString(): String {
        val data = dataObject
        val v2Obj = if (data != null) {
            buildJsonObject {
                put("spec", JsonPrimitive("chara_card_v2"))
                put("spec_version", JsonPrimitive("2.0"))
                put("data", data)
                // Mirror top-level V2 fields for legacy readers
                for (field in V2_MIRROR_FIELDS) {
                    data[field]?.let { put(field, it) }
                }
            }
        } else {
            raw
        }
        return compactJson.encodeToString(JsonObject.serializer(), v2Obj)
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

        private val MANAGED_WORLDBOOK_KEYS = setOf(
            "id", "keys", "key", "content", "comment", "constant", "enabled", "disable", "insertion_order", "order",
        )

        private val V2_MIRROR_FIELDS = listOf(
            "name",
            "description",
            "personality",
            "scenario",
            "first_mes",
            "mes_example",
        )

        fun createBlank(name: String): CardDocument {
            val root = buildJsonObject {
                put("spec", JsonPrimitive("chara_card_v3"))
                put("spec_version", JsonPrimitive("3.0"))
                put(
                    "data",
                    buildJsonObject {
                        put("name", JsonPrimitive(name))
                        put("description", JsonPrimitive(""))
                        put("personality", JsonPrimitive(""))
                        put("scenario", JsonPrimitive(""))
                        put("first_mes", JsonPrimitive(""))
                        put("alternate_greetings", buildJsonArray { })
                        put("mes_example", JsonPrimitive(""))
                        put("system_prompt", JsonPrimitive(""))
                        put("post_history_instructions", JsonPrimitive(""))
                        put("creator_notes", JsonPrimitive(""))
                        put("tags", buildJsonArray { })
                        put("extensions", buildJsonObject { })
                        put(
                            "character_book",
                            buildJsonObject {
                                put("name", JsonPrimitive("$name Worldbook"))
                                put("entries", buildJsonArray { })
                            },
                        )
                    },
                )
            }
            return CardDocument(root)
        }

        fun parse(jsonText: String): CardDocument {
            val element = compactJson.parseToJsonElement(jsonText)
            return CardDocument(element.jsonObject)
        }
    }
}
