package io.github.shenyizhi372glitch.qingfengcard.data

import android.content.Context
import android.net.Uri
import io.github.shenyizhi372glitch.qingfengcard.kernel.inspect.RuntimeDependencyReport
import io.github.shenyizhi372glitch.qingfengcard.kernel.inspect.RuntimeDependencyScanner
import io.github.shenyizhi372glitch.qingfengcard.kernel.interop.ImportedProjectZip
import io.github.shenyizhi372glitch.qingfengcard.kernel.interop.ProjectZipInterop
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.png.PngCardCodec
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.zip.CRC32

data class CardProjectSummary(
    val id: String,
    val name: String,
    val worldbookCount: Int,
    val updatedAtMillis: Long,
    val dependencyReport: RuntimeDependencyReport,
    val hasCustomAvatar: Boolean,
)

data class ImportedCardResult(
    val projectId: String,
    val warningMessage: String? = null,
)

data class PendingZipImport(
    val imported: ImportedProjectZip,
    val existingConflictProject: CardProjectSummary?,
)

class CardWorkspaceRepository(private val context: Context) {
    private val workspaceRoot: File
        get() = File(context.filesDir, "workspace").apply { mkdirs() }

    private fun projectDir(id: String): File = File(workspaceRoot, id)
    private fun cardFile(id: String): File = File(projectDir(id), "card.json")
    private fun avatarFile(id: String): File = File(projectDir(id), "avatar.png")
    private fun snapshotsDir(id: String): File = File(projectDir(id), "snapshots")

    fun listProjects(): List<CardProjectSummary> {
        val dirs = workspaceRoot.listFiles { file -> file.isDirectory }.orEmpty()
        return dirs.mapNotNull { dir ->
            val file = File(dir, "card.json")
            if (!file.isFile) return@mapNotNull null
            runCatching {
                val doc = CardDocument.parse(file.readText(Charsets.UTF_8))
                CardProjectSummary(
                    id = dir.name,
                    name = doc.name.ifBlank { "未命名角色卡" },
                    worldbookCount = doc.characterBookEntriesCount,
                    updatedAtMillis = file.lastModified(),
                    dependencyReport = RuntimeDependencyScanner.scan(doc),
                    hasCustomAvatar = File(dir, "avatar.png").isFile,
                )
            }.getOrNull()
        }.sortedByDescending { it.updatedAtMillis }
    }

    fun createBlankProject(name: String): String {
        val id = UUID.randomUUID().toString()
        val dir = projectDir(id).apply { mkdirs() }
        val doc = CardDocument.createBlank(name.ifBlank { "新角色卡" })
        File(dir, "card.json").writeText(doc.toJsonString(pretty = true), Charsets.UTF_8)
        return id
    }

    fun loadCard(id: String): CardDocument {
        val file = cardFile(id)
        require(file.isFile) { "找不到项目文件：${file.name}" }
        return CardDocument.parse(file.readText(Charsets.UTF_8))
    }

    fun saveDraft(id: String, doc: CardDocument) {
        val dir = projectDir(id).apply { mkdirs() }
        File(dir, "card.json").writeText(doc.toJsonString(pretty = true), Charsets.UTF_8)
    }

    fun deleteProject(id: String) {
        projectDir(id).deleteRecursively()
    }

    fun saveSnapshot(id: String, doc: CardDocument): Int {
        val sDir = snapshotsDir(id).apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        File(sDir, "snap_$stamp.json").writeText(doc.toJsonString(pretty = true), Charsets.UTF_8)
        val all = sDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.name }
            .orEmpty()
        if (all.size > MAX_SNAPSHOTS) {
            all.drop(MAX_SNAPSHOTS).forEach { it.delete() }
        }
        return minOf(all.size, MAX_SNAPSHOTS)
    }

    fun listSnapshotCount(id: String): Int {
        val sDir = snapshotsDir(id)
        if (!sDir.isDirectory) return 0
        return sDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.size ?: 0
    }

    fun restoreLatestSnapshot(id: String): CardDocument? {
        val sDir = snapshotsDir(id)
        if (!sDir.isDirectory) return null
        val latest = sDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.maxByOrNull { it.name }
            ?: return null
        val restored = CardDocument.parse(latest.readText(Charsets.UTF_8))
        saveDraft(id, restored)
        latest.delete()
        return restored
    }

    fun importFromUri(uri: Uri): ImportedCardResult {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法读取所选文件")

        if (isPngBytes(bytes)) {
            val chunks = try {
                PngCardCodec.readCardChunks(bytes)
            } catch (e: Exception) {
                throw IllegalArgumentException("PNG 解析失败：${e.message}", e)
            }

            val preferred = chunks.preferredJson
                ?: throw IllegalArgumentException(
                    "未检测到角色卡元数据（chara / ccv3）。这可能是普通图片，或经过微信/QQ 压缩传输导致元数据被剥离。",
                )

            val doc = CardDocument.parse(preferred)
            val id = UUID.randomUUID().toString()
            val dir = projectDir(id).apply { mkdirs() }
            File(dir, "card.json").writeText(doc.toJsonString(pretty = true), Charsets.UTF_8)
            File(dir, "avatar.png").writeBytes(bytes)

            val warning = if (chunks.hasDivergence) {
                "检测到 PNG 中 chara 与 ccv3 数据不一致，已按酒馆标准优先读取 ccv3。"
            } else {
                null
            }
            return ImportedCardResult(projectId = id, warningMessage = warning)
        }

        val jsonText = bytes.toString(Charsets.UTF_8)
        val doc = runCatching { CardDocument.parse(jsonText) }.getOrElse {
            throw IllegalArgumentException("无法识别为角色卡 PNG 或 JSON 文件。")
        }
        val id = UUID.randomUUID().toString()
        val dir = projectDir(id).apply { mkdirs() }
        File(dir, "card.json").writeText(doc.toJsonString(pretty = true), Charsets.UTF_8)
        return ImportedCardResult(projectId = id)
    }

    fun exportPngToUri(id: String, uri: Uri): String {
        val doc = loadCard(id)
        val basePng = avatarFile(id).takeIf { it.isFile }?.readBytes() ?: createFallback1x1Png()
        val charaJson = doc.toV2CompatJsonString()
        val ccv3Json = doc.toJsonString(pretty = false)
        val exportedBytes = PngCardCodec.writeCardChunks(
            pngBytes = basePng,
            charaJson = charaJson,
            ccv3Json = ccv3Json,
        )
        check(PngCardCodec.verifyRoundTrip(exportedBytes, charaJson, ccv3Json)) {
            "导出后自检失败：PNG 元数据校验未通过"
        }
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(exportedBytes)
            out.flush()
        } ?: throw IllegalStateException("无法写入目标文件")
        return "PNG 导出成功并通过自检（${exportedBytes.size / 1024} KB）"
    }

    fun exportJsonToUri(id: String, uri: Uri): String {
        val doc = loadCard(id)
        val jsonBytes = doc.toJsonString(pretty = true).toByteArray(Charsets.UTF_8)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(jsonBytes)
            out.flush()
        } ?: throw IllegalStateException("无法写入目标文件")
        return "JSON 导出成功（${jsonBytes.size / 1024} KB）"
    }

    fun exportZipToUri(id: String, uri: Uri): String {
        val doc = loadCard(id)
        val avatarBytes = avatarFile(id).takeIf { it.isFile }?.readBytes()
        val zipBytes = ProjectZipInterop.exportZip(
            card = doc,
            avatarPng = avatarBytes,
            updatedAtMillis = System.currentTimeMillis(),
        )
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(zipBytes)
            out.flush()
        } ?: throw IllegalStateException("无法写入目标 ZIP 文件")
        return "工程 ZIP 导出成功（${zipBytes.size / 1024} KB）"
    }

    fun isZipUri(uri: Uri): Boolean {
        val header = ByteArray(4)
        val read = context.contentResolver.openInputStream(uri)?.use { it.read(header) } ?: return false
        return read == 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
    }

    fun inspectZipFromUri(uri: Uri): PendingZipImport {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法读取所选 ZIP 文件")
        val imported = ProjectZipInterop.importZip(bytes)
        val importedName = imported.card.name.trim()
        val conflict = if (importedName.isNotEmpty()) {
            listProjects().firstOrNull { it.name.equals(importedName, ignoreCase = true) }
        } else {
            null
        }
        return PendingZipImport(imported = imported, existingConflictProject = conflict)
    }

    fun commitImportedZip(pending: PendingZipImport, overwriteProjectId: String?): String {
        val targetId = overwriteProjectId ?: UUID.randomUUID().toString()
        val dir = projectDir(targetId).apply { mkdirs() }
        if (overwriteProjectId != null) {
            runCatching {
                val old = loadCard(overwriteProjectId)
                saveSnapshot(overwriteProjectId, old)
            }
        }
        File(dir, "card.json").writeText(pending.imported.card.toJsonString(pretty = true), Charsets.UTF_8)
        val avatar = pending.imported.avatarPng
        if (avatar != null && avatar.isNotEmpty()) {
            File(dir, "avatar.png").writeBytes(avatar)
        }
        return targetId
    }

    private fun isPngBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        val sig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        return bytes.copyOfRange(0, 8).contentEquals(sig)
    }

    private fun createFallback1x1Png(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        writeChunk(out, "IHDR", byteArrayOf(0, 0, 0, 1, 0, 0, 0, 1, 8, 6, 0, 0, 0))
        writeChunk(
            out,
            "IDAT",
            byteArrayOf(0x78, 0x9C.toByte(), 0x63, 0x60, 0x00, 0x00, 0x00, 0x06, 0x00, 0x02),
        )
        writeChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun writeChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.ISO_8859_1)
        val len = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(data.size).array()
        val crc = CRC32().apply {
            update(typeBytes)
            update(data)
        }.value.toInt()
        val crcBytes = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(crc).array()
        out.write(len)
        out.write(typeBytes)
        out.write(data)
        out.write(crcBytes)
    }

    companion object {
        private const val MAX_SNAPSHOTS = 10
    }
}
