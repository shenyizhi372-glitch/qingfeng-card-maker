package io.github.shenyizhi372glitch.qingfengcard.kernel.interop

import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class TavernCardsProjectState(
    val schemaVersion: Int = 1,
    val cardName: String,
    val exportedAtMillis: Long,
    val generator: String = "qingfeng-card-maker",
)

data class ImportedProjectZip(
    val card: CardDocument,
    val avatarPng: ByteArray?,
    val exportedAtMillis: Long?,
)

/**
 * Bidirectional forge-compatible project zip import/export.
 */
object ProjectZipInterop {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun exportZip(
        card: CardDocument,
        avatarPng: ByteArray? = null,
        updatedAtMillis: Long = System.currentTimeMillis(),
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            zos.putNextEntry(ZipEntry("card.json"))
            zos.write(card.toJsonString(pretty = true).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            val state = TavernCardsProjectState(
                cardName = card.name.ifBlank { "未命名角色卡" },
                exportedAtMillis = updatedAtMillis,
            )
            zos.putNextEntry(ZipEntry("tavern-cards-state.json"))
            zos.write(json.encodeToString(state).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            if (avatarPng != null && avatarPng.isNotEmpty()) {
                zos.putNextEntry(ZipEntry("avatar.png"))
                zos.write(avatarPng)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    fun importZip(zipBytes: ByteArray): ImportedProjectZip {
        var cardJsonText: String? = null
        var avatarPng: ByteArray? = null
        var exportedAtMillis: Long? = null

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.substringAfterLast('/')
                    when (name) {
                        "card.json" -> cardJsonText = zis.readBytes().toString(Charsets.UTF_8)
                        "avatar.png" -> avatarPng = zis.readBytes()
                        "tavern-cards-state.json" -> {
                            val stateText = zis.readBytes().toString(Charsets.UTF_8)
                            exportedAtMillis = runCatching {
                                json.decodeFromString<TavernCardsProjectState>(stateText).exportedAtMillis
                            }.getOrNull()
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val jsonText = cardJsonText
            ?: throw IllegalArgumentException("工程 ZIP 中未找到 card.json 文件")
        val card = CardDocument.parse(jsonText)
        return ImportedProjectZip(
            card = card,
            avatarPng = avatarPng,
            exportedAtMillis = exportedAtMillis,
        )
    }
}
