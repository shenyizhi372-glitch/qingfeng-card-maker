package io.github.shenyizhi372glitch.qingfengcard.kernel.png

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.zip.CRC32

/**
 * Result of reading SillyTavern character metadata (`chara` and `ccv3` tEXt chunks) from a PNG file.
 */
data class ExtractedCardChunks(
    val charaJson: String?,
    val ccv3Json: String?,
) {
    /** V3 (`ccv3`) takes precedence over V2 (`chara`), matching SillyTavern's import behavior. */
    val preferredJson: String?
        get() = ccv3Json ?: charaJson

    /** True when both chunks are present and their raw JSON strings differ. */
    val hasDivergence: Boolean
        get() = charaJson != null && ccv3Json != null && charaJson != ccv3Json
}

/**
 * Lossless chunk-level PNG codec for SillyTavern character cards (`chara` and `ccv3` tEXt chunks).
 *
 * Image chunks (`IHDR`, `IDAT`, etc.) are copied byte-for-byte without decoding or re-encoding pixels.
 */
object PngCardCodec {
    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(),
        0x50, // P
        0x4E, // N
        0x47, // G
        0x0D, // CR
        0x0A, // LF
        0x1A, // EOF
        0x0A, // LF
    )

    private const val KEYWORD_CHARA = "chara"
    private const val KEYWORD_CCV3 = "ccv3"
    private const val CHUNK_TEXT = "tEXt"
    private const val CHUNK_IEND = "IEND"

    private data class PngChunk(
        val type: String,
        val data: ByteArray,
    )

    fun readCardChunks(pngBytes: ByteArray): ExtractedCardChunks {
        var charaJson: String? = null
        var ccv3Json: String? = null

        for (chunk in parseChunks(pngBytes)) {
            if (chunk.type != CHUNK_TEXT) continue
            val separatorIndex = chunk.data.indexOf(0)
            if (separatorIndex <= 0) continue

            val keyword = String(chunk.data, 0, separatorIndex, Charsets.ISO_8859_1)
            if (keyword != KEYWORD_CHARA && keyword != KEYWORD_CCV3) continue

            val base64Text = String(
                chunk.data,
                separatorIndex + 1,
                chunk.data.size - separatorIndex - 1,
                Charsets.ISO_8859_1,
            ).filterNot { it.isWhitespace() }

            val decodedJson = try {
                String(Base64.getDecoder().decode(base64Text), Charsets.UTF_8)
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException(
                    "Invalid Base64 payload in PNG tEXt chunk '$keyword': ${e.message}",
                    e,
                )
            }

            when (keyword) {
                KEYWORD_CHARA -> charaJson = decodedJson
                KEYWORD_CCV3 -> ccv3Json = decodedJson
            }
        }

        return ExtractedCardChunks(charaJson = charaJson, ccv3Json = ccv3Json)
    }

    fun writeCardChunks(
        pngBytes: ByteArray,
        charaJson: String?,
        ccv3Json: String?,
    ): ByteArray {
        val chunks = parseChunks(pngBytes)
        val out = ByteArrayOutputStream(pngBytes.size + 4096)
        out.write(PNG_SIGNATURE)

        var wroteMetadata = false
        fun appendMetadataChunks() {
            if (wroteMetadata) return
            wroteMetadata = true
            if (charaJson != null) {
                writeChunk(out, CHUNK_TEXT, encodeTextChunk(KEYWORD_CHARA, charaJson))
            }
            if (ccv3Json != null) {
                writeChunk(out, CHUNK_TEXT, encodeTextChunk(KEYWORD_CCV3, ccv3Json))
            }
        }

        for (chunk in chunks) {
            if (chunk.type == CHUNK_TEXT && isCardKeyword(chunk.data)) {
                continue
            }
            if (chunk.type == CHUNK_IEND) {
                appendMetadataChunks()
            }
            writeChunk(out, chunk.type, chunk.data)
        }

        if (!wroteMetadata) {
            appendMetadataChunks()
        }

        return out.toByteArray()
    }

    fun verifyRoundTrip(
        pngBytes: ByteArray,
        expectedCharaJson: String?,
        expectedCcv3Json: String?,
    ): Boolean {
        val extracted = readCardChunks(pngBytes)
        return extracted.charaJson == expectedCharaJson && extracted.ccv3Json == expectedCcv3Json
    }

    private fun isCardKeyword(textData: ByteArray): Boolean {
        val sep = textData.indexOf(0)
        if (sep <= 0) return false
        val keyword = String(textData, 0, sep, Charsets.ISO_8859_1)
        return keyword == KEYWORD_CHARA || keyword == KEYWORD_CCV3
    }

    private fun encodeTextChunk(keyword: String, json: String): ByteArray {
        val keywordBytes = keyword.toByteArray(Charsets.ISO_8859_1)
        val base64Bytes = Base64.getEncoder().encode(json.toByteArray(Charsets.UTF_8))
        return ByteArray(keywordBytes.size + 1 + base64Bytes.size).apply {
            System.arraycopy(keywordBytes, 0, this, 0, keywordBytes.size)
            this[keywordBytes.size] = 0
            System.arraycopy(base64Bytes, 0, this, keywordBytes.size + 1, base64Bytes.size)
        }
    }

    private fun parseChunks(pngBytes: ByteArray): List<PngChunk> {
        if (pngBytes.size < PNG_SIGNATURE.size ||
            !pngBytes.copyOfRange(0, PNG_SIGNATURE.size).contentEquals(PNG_SIGNATURE)
        ) {
            throw IllegalArgumentException("Not a valid PNG file: missing 8-byte PNG signature.")
        }

        val buffer = ByteBuffer.wrap(pngBytes).order(ByteOrder.BIG_ENDIAN)
        buffer.position(PNG_SIGNATURE.size)

        val chunks = mutableListOf<PngChunk>()
        while (buffer.remaining() >= 12) {
            val length = buffer.int
            if (length < 0 || buffer.remaining() < length.toLong() + 8L) {
                throw IllegalArgumentException("Corrupted PNG chunk length: $length")
            }

            val typeBytes = ByteArray(4)
            buffer.get(typeBytes)
            val type = String(typeBytes, Charsets.ISO_8859_1)

            val data = ByteArray(length)
            buffer.get(data)
            buffer.int // skip stored CRC; recomputed on write

            chunks += PngChunk(type = type, data = data)
            if (type == CHUNK_IEND) break
        }

        if (chunks.none { it.type == CHUNK_IEND }) {
            throw IllegalArgumentException("Corrupted PNG file: missing IEND chunk.")
        }
        return chunks
    }

    private fun writeChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.ISO_8859_1)
        require(typeBytes.size == 4) { "PNG chunk type must be 4 ASCII bytes: $type" }

        val lengthBytes = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(data.size).array()
        val crc = CRC32().apply {
            update(typeBytes)
            update(data)
        }.value.toInt()
        val crcBytes = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(crc).array()

        out.write(lengthBytes)
        out.write(typeBytes)
        out.write(data)
        out.write(crcBytes)
    }

    private fun ByteArray.indexOf(target: Byte): Int {
        for (i in indices) {
            if (this[i] == target) return i
        }
        return -1
    }
}
