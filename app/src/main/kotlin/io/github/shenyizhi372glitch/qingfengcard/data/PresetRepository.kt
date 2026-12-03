package io.github.shenyizhi372glitch.qingfengcard.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.ChatCompletionPreset
import io.github.shenyizhi372glitch.qingfengcard.kernel.preset.ChatCompletionPresetParser
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class PresetRepository(private val context: Context) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val presetsDir: File
        get() = File(context.filesDir, "presets").apply { mkdirs() }

    private val activeIdFile: File
        get() = File(context.filesDir, "active_preset_id.txt")

    fun listPresets(): List<ChatCompletionPreset> {
        return presetsDir.listFiles { f -> f.isFile && f.extension == "json" }
            .orEmpty()
            .mapNotNull { file ->
                runCatching { json.decodeFromString<ChatCompletionPreset>(file.readText(Charsets.UTF_8)) }.getOrNull()
            }
            .sortedByDescending { it.importedAtMillis }
    }

    fun getActivePresetId(): String? {
        if (!activeIdFile.isFile) return null
        return activeIdFile.readText(Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
    }

    fun getActivePreset(): ChatCompletionPreset? {
        val activeId = getActivePresetId() ?: return null
        return listPresets().firstOrNull { it.id == activeId }
    }

    fun setActivePresetId(id: String?) {
        if (id == null) {
            activeIdFile.delete()
        } else {
            activeIdFile.writeText(id, Charsets.UTF_8)
        }
    }

    fun importPresetFromUri(uri: Uri): ChatCompletionPreset {
        val rawText = context.contentResolver.openInputStream(uri)?.use {
            it.readBytes().toString(Charsets.UTF_8)
        } ?: throw IllegalStateException("无法读取所选预设文件")

        val fileName = resolveDisplayName(uri) ?: "preset.json"
        val id = UUID.randomUUID().toString()
        val preset = ChatCompletionPresetParser.parse(
            jsonText = rawText,
            fileName = fileName,
            id = id,
            importedAtMillis = System.currentTimeMillis(),
        )
        File(presetsDir, "$id.json").writeText(json.encodeToString(preset), Charsets.UTF_8)
        setActivePresetId(id)
        return preset
    }

    fun deletePreset(id: String) {
        File(presetsDir, "$id.json").delete()
        if (getActivePresetId() == id) {
            setActivePresetId(null)
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }
}
