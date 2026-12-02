package io.github.shenyizhi372glitch.qingfengcard.kernel.png

import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

class PngCardCodecTest {

    @Test
    fun `write and read chara and ccv3 chunks round-trip with v3 precedence`() {
        val basePng = createMinimal1x1Png()
        val charaJson = """{"name":"QingFengV2","description":"v2"}"""
        val ccv3Json = """{"spec":"chara_card_v3","spec_version":"3.0","data":{"name":"QingFengV3"}}"""

        val encodedPng = PngCardCodec.writeCardChunks(basePng, charaJson = charaJson, ccv3Json = ccv3Json)
        assertTrue(PngCardCodec.verifyRoundTrip(encodedPng, charaJson, ccv3Json))

        val extracted = PngCardCodec.readCardChunks(encodedPng)
        assertEquals(charaJson, extracted.charaJson)
        assertEquals(ccv3Json, extracted.ccv3Json)
        assertEquals(ccv3Json, extracted.preferredJson)
        assertTrue(extracted.hasDivergence)
    }

    @Test
    fun `replacing existing metadata preserves original IDAT bytes losslessly`() {
        val basePng = createMinimal1x1Png()
        val originalIdat = extractRawChunk(basePng, "IDAT")

        val firstWrite = PngCardCodec.writeCardChunks(basePng, """{"name":"First"}""", """{"data":{"name":"First"}}""")
        val secondWrite = PngCardCodec.writeCardChunks(firstWrite, """{"name":"Second"}""", """{"data":{"name":"Second"}}""")

        val idatAfterRewrite = extractRawChunk(secondWrite, "IDAT")
        assertArrayEquals(originalIdat, idatAfterRewrite)

        val extracted = PngCardCodec.readCardChunks(secondWrite)
        assertEquals("""{"name":"Second"}""", extracted.charaJson)
        assertEquals("""{"data":{"name":"Second"}}""", extracted.ccv3Json)
    }

    @Test
    fun `invalid png bytes throw explicit IllegalArgumentException`() {
        val invalidBytes = "not-a-png".toByteArray(Charsets.UTF_8)
        val ex = assertThrows(IllegalArgumentException::class.java) {
            PngCardCodec.readCardChunks(invalidBytes)
        }
        assertTrue(ex.message!!.contains("PNG signature"))
    }

    @Test
    fun `CardDocument updates name while preserving unknown extensions`() {
        val rawJson = """
            {
              "spec": "chara_card_v3",
              "spec_version": "3.0",
              "data": {
                "name": "OldName",
                "extensions": {
                  "tavern_helper": {"scripts": [{"id": "mvu-1"}]},
                  "custom_flag": true
                }
              },
              "extra_root_field": "keep-me"
            }
        """.trimIndent()

        val updated = CardDocument.parse(rawJson).withName("QingFeng")
        val reparsed = CardDocument.parse(updated.toJsonString())

        assertEquals("QingFeng", reparsed.name)
        assertEquals("chara_card_v3", reparsed.spec)
        assertFalse(reparsed.raw["extra_root_field"]?.jsonPrimitive?.content.isNullOrEmpty())
        assertEquals(
            "mvu-1",
            reparsed.raw["data"]!!.jsonObject["extensions"]!!.jsonObject["tavern_helper"]!!
                .jsonObject["scripts"]!!.toString().let { if (it.contains("mvu-1")) "mvu-1" else "" },
        )
    }

    private fun createMinimal1x1Png(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        // IHDR: 1x1, 8-bit RGBA
        writeChunk(out, "IHDR", byteArrayOf(0, 0, 0, 1, 0, 0, 0, 1, 8, 6, 0, 0, 0))
        // IDAT: minimal zlib stream for 1x1 transparent pixel
        writeChunk(
            out,
            "IDAT",
            byteArrayOf(
                0x78, 0x9C.toByte(), 0x63, 0x60, 0x00, 0x00, 0x00, 0x06, 0x00, 0x02,
            ),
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

    private fun extractRawChunk(pngBytes: ByteArray, targetType: String): ByteArray {
        val buf = ByteBuffer.wrap(pngBytes).order(ByteOrder.BIG_ENDIAN)
        buf.position(8)
        while (buf.remaining() >= 12) {
            val len = buf.int
            val typeBytes = ByteArray(4)
            buf.get(typeBytes)
            val data = ByteArray(len)
            buf.get(data)
            buf.int
            if (String(typeBytes, Charsets.ISO_8859_1) == targetType) return data
        }
        error("Chunk $targetType not found")
    }
}
