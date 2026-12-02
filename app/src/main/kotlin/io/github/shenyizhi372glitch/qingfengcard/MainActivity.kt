package io.github.shenyizhi372glitch.qingfengcard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.shenyizhi372glitch.qingfengcard.kernel.model.CardDocument
import io.github.shenyizhi372glitch.qingfengcard.kernel.png.PngCardCodec
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                M0ScaffoldScreen()
            }
        }
    }
}

@Composable
private fun M0ScaffoldScreen() {
    var selfCheckResult by remember { mutableStateOf("尚未运行自检") }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "清风制卡器 · M0 脚手架",
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = "包名：io.github.shenyizhi372glitch.qingfengcard\n版本：0.0.1-m0",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = { selfCheckResult = runKernelSelfCheck() },
            ) {
                Text("运行 card-kernel PNG 往返自检")
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "自检输出",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = selfCheckResult,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

private fun runKernelSelfCheck(): String {
    val sampleJson = """{"spec":"chara_card_v3","spec_version":"3.0","data":{"name":"清风测试卡"}}"""
    val doc = CardDocument.parse(sampleJson).withName("清风 M0 验证卡")
    val encoded = PngCardCodec.writeCardChunks(
        pngBytes = createDemo1x1Png(),
        charaJson = doc.toJsonString(),
        ccv3Json = doc.toJsonString(),
    )
    val ok = PngCardCodec.verifyRoundTrip(encoded, doc.toJsonString(), doc.toJsonString())
    val extracted = PngCardCodec.readCardChunks(encoded)
    val parsedName = extracted.preferredJson?.let { CardDocument.parse(it).name } ?: ""
    return "往返校验：${if (ok) "PASS" else "FAIL"}\n读取角色名：$parsedName\nPNG 字节数：${encoded.size}"
}

private fun createDemo1x1Png(): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
    writePngChunk(out, "IHDR", byteArrayOf(0, 0, 0, 1, 0, 0, 0, 1, 8, 6, 0, 0, 0))
    writePngChunk(
        out,
        "IDAT",
        byteArrayOf(0x78, 0x9C.toByte(), 0x63, 0x60, 0x00, 0x00, 0x00, 0x06, 0x00, 0x02),
    )
    writePngChunk(out, "IEND", ByteArray(0))
    return out.toByteArray()
}

private fun writePngChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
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
