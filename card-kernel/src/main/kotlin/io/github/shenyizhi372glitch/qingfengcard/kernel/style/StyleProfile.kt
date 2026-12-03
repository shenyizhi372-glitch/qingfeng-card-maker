package io.github.shenyizhi372glitch.qingfengcard.kernel.style

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class StyleLintConfig(
    val maxEmDashPer1000Chars: Int,
    val maxClausesPerSentence: Int,
    val bannedPhrases: List<String>,
    val vagueWords: List<String>,
    val negationPivotPatterns: List<String>,
    val metaNarrativeMarkers: List<String>,
)

@Serializable
data class StyleProfile(
    val id: String,
    val name: String,
    val description: String,
    val positiveRules: List<String>,
    val negativeRules: List<String>,
    val sampleParagraphs: List<String>,
    val lintConfig: StyleLintConfig,
)

/**
 * Built-in catalog of the 7 finalized v1.3 writing styles + JSON import/export support.
 */
object StylePackCatalog {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val commonVagueWords = listOf(
        "似乎", "仿佛", "隐约", "某种", "一丝", "一抹", "不知为何", "说不清", "莫名",
    )

    private val commonNegationPivots = listOf(
        "不是.+?而是", "与其说是.+?不如说是", "并非.+?只是", "没有.+?反而",
    )

    private val commonMetaMarkers = listOf(
        "作为AI", "这段对话", "系统提示", "人设", "剧情需要", "OOC", "状态栏",
    )

    private val commonBanned = listOf(
        "嘴角勾起一抹", "眼底闪过一丝", "空气仿佛凝固", "时间仿佛静止", "心脏漏跳一拍", "深邃如墨",
    )

    val builtInProfiles: List<StyleProfile> = listOf(
        StyleProfile(
            id = "baimiao",
            name = "白描",
            description = "少形容词、少抒情，只写动作、物件、声音与可观测的细节，让读者自己感受情绪。",
            positiveRules = listOf(
                "用具体动词和名词推进画面，情绪藏在动作与停顿里。",
                "句子短而干净，主谓宾明确，不堆砌修辞。",
            ),
            negativeRules = listOf(
                "避免直接点破内心情绪词（如'他感到一阵悲伤'）。",
                "禁用高频破折号和'一丝/一抹/仿佛'等虚化修饰。",
            ),
            sampleParagraphs = listOf(
                "茶水凉透了。他把杯盖扣回去，指节在桌沿敲了两下，起身把门闩拉上。外面下起雨，檐角的水滴砸在青石板上，一声接一声。",
            ),
            lintConfig = StyleLintConfig(
                maxEmDashPer1000Chars = 1,
                maxClausesPerSentence = 3,
                bannedPhrases = commonBanned + listOf("悲伤涌上心头", "百感交集"),
                vagueWords = commonVagueWords + listOf("些许", "淡淡的"),
                negationPivotPatterns = commonNegationPivots,
                metaNarrativeMarkers = commonMetaMarkers,
            ),
        ),
        StyleProfile(
            id = "xinli",
            name = "细腻心理",
            description = "聚焦人物细微念头、感官牵动与情绪暗流，允许中等长度的心理推演。",
            positiveRules = listOf(
                "心理活动贴合角色当下处境与性格逻辑，有因果推进。",
                "感官细节与念头交织，避免空洞抽象的心理标签。",
            ),
            negativeRules = listOf(
                "避免用'不是A而是B'句式反复自我总结。",
                "禁止上帝视角剧透或替角色写'他意识到'套话。",
            ),
            sampleParagraphs = listOf(
                "那句话落下来的时候，他先注意到的其实是自己握着筷子的手顿住了。指尖有点凉，碗里的汤还冒着热气，他偏偏没去端，只是盯着桌布上一块洗不掉的油渍发了半秒呆。",
            ),
            lintConfig = StyleLintConfig(
                maxEmDashPer1000Chars = 3,
                maxClausesPerSentence = 5,
                bannedPhrases = commonBanned,
                vagueWords = commonVagueWords,
                negationPivotPatterns = commonNegationPivots,
                metaNarrativeMarkers = commonMetaMarkers,
            ),
        ),
        StyleProfile(
            id = "qingxiaoshuo",
            name = "轻小说",
            description = "节奏轻快、对话占比高，带适度吐槽与鲜明动作感，段落短小易读。",
            positiveRules = listOf(
                "多用短段与自然对白推进节奏，角色反应鲜活。",
                "适度保留生活化比喻和临场感。",
            ),
            negativeRules = listOf(
                "避免大段书面语说明和文绉绉的倒装句。",
                "不要用过度沉重的哲学感叹收尾。",
            ),
            sampleParagraphs = listOf(
                "「等一下，这跟说好的不一样吧？」\n他把背包往肩上一甩，盯着眼前贴着封条的社团教室门牌，叹了口气。早知道昨天就不该顺手接下那张传单。",
            ),
            lintConfig = StyleLintConfig(
                maxEmDashPer1000Chars = 4,
                maxClausesPerSentence = 4,
                bannedPhrases = commonBanned,
                vagueWords = commonVagueWords,
                negationPivotPatterns = commonNegationPivots,
                metaNarrativeMarkers = commonMetaMarkers,
            ),
        ),
        StyleProfile(
            id = "gufeng",
            name = "古风",
            description = "语序沉稳雅致，兼顾古代器物与礼法分寸，允许适度对仗与长句铺陈。",
            positiveRules = listOf(
                "称谓、器物与动作符合时代语境，克制用词不堆砌生僻词。",
                "长短句错落，对话留有余韵。",
            ),
            negativeRules = listOf(
                "禁止混入现代网络词汇或英文缩写。",
                "避免'墨发如瀑/凤眸微眯'等网文套话。",
            ),
            sampleParagraphs = listOf(
                "暮色漫过廊下石阶时，他方才收了棋枰。袖口沾着一点未散的松烟墨气，抬袖斟茶之际，檐外恰好有归鸦掠过青瓦，留下一声短促的哑鸣。",
            ),
            lintConfig = StyleLintConfig(
                maxEmDashPer1000Chars = 2,
                maxClausesPerSentence = 6,
                bannedPhrases = commonBanned + listOf("墨发如瀑", "凤眸微眯", "邪魅一笑"),
                vagueWords = commonVagueWords,
                negationPivotPatterns = commonNegationPivots,
                metaNarrativeMarkers = commonMetaMarkers,
            ),
        ),
        StyleProfile(
            id = "yingkehuan",
            name = "硬科幻",
            description = "冷峻精确、逻辑自洽，重视物理尺度、设备状态与操作规程描写。",
            positiveRules = listOf(
                "用准确的技术参数、状态反馈和环境约束建立真实感。",
                "因果链条严密，人物决策受限于资源与物理条件。",
            ),
            negativeRules = listOf(
                "避免用'量子/奇点'当万能魔法解释。",
                "禁止用模糊抒情掩盖技术细节漏洞。",
            ),
            sampleParagraphs = listOf(
                "气闸舱压力表停在 42 千帕，泄压阀的密封圈发出一阵高频颤音。他把磁性扳手卡进手动旁通槽，顺时针拧了半圈，头盔面罩上的结霜才缓缓退到边缘。",
            ),
            lintConfig = StyleLintConfig(
                maxEmDashPer1000Chars = 2,
                maxClausesPerSentence = 4,
                bannedPhrases = commonBanned + listOf("神秘的能量", "不可名状的力量"),
                vagueWords = commonVagueWords + listOf("大概", "差不多"),
                negationPivotPatterns = commonNegationPivots,
                metaNarrativeMarkers = commonMetaMarkers,
            ),
        ),
        StyleProfile(
            id = "kouyu",
            name = "口语日常",
            description = "贴近真实聊天与日常起居，句子短、词口语化，像身边人说话一样自然。",
            positiveRules = listOf(
                "句子干脆，多用常见口语词和自然停顿。",
                "动作琐碎真实，像拿手机、找钥匙、顺手关灯。",
            ),
            negativeRules = listOf(
                "严禁书面腔、翻译腔和过度修饰的长难句。",
                "避免每句话末尾强行拔高立意。",
            ),
            sampleParagraphs = listOf(
                "他把钥匙往玄关柜上一丢，踢掉鞋子就往沙发上瘫。茶几上还放着中午没喝完的冰美式，杯壁全是水珠，顺着杯垫浸湿了一小圈。",
            ),
            lintConfig = StyleLintConfig(
                maxEmDashPer1000Chars = 1,
                maxClausesPerSentence = 3,
                bannedPhrases = commonBanned + listOf("不禁感叹", "油然而生"),
                vagueWords = commonVagueWords + listOf("宛如", "犹如"),
                negationPivotPatterns = commonNegationPivots,
                metaNarrativeMarkers = commonMetaMarkers,
            ),
        ),
        StyleProfile(
            id = "anhei",
            name = "暗黑压抑",
            description = "冷硬克制、感官压迫感强，通过环境腐朽感与微弱异样制造不安，不靠血腥词堆砌。",
            positiveRules = listOf(
                "用潮湿、铁锈、低照度、重复声响等具体环境感官营造压迫。",
                "叙事冷静近乎麻木，反衬出异常感。",
            ),
            negativeRules = listOf(
                "避免廉价尖叫、感叹号轰炸或直白喊口号。",
                "禁止用'嘴角勾起残忍笑意'等脸谱化反派描写。",
            ),
            sampleParagraphs = listOf(
                "楼道里的声控灯坏了第三天，只剩应急出口标志泛着一层发绿的暗光。他踩着积灰的台阶往下走，鞋底粘到一点发黏的水渍，空气里飘着淡淡的漂白水味。",
            ),
            lintConfig = StyleLintConfig(
                maxEmDashPer1000Chars = 2,
                maxClausesPerSentence = 4,
                bannedPhrases = commonBanned + listOf("残忍的笑意", "陷入无尽深渊"),
                vagueWords = commonVagueWords,
                negationPivotPatterns = commonNegationPivots,
                metaNarrativeMarkers = commonMetaMarkers,
            ),
        ),
    )

    fun defaultProfile(): StyleProfile = builtInProfiles.first()

    fun findById(id: String): StyleProfile =
        builtInProfiles.firstOrNull { it.id == id } ?: defaultProfile()

    fun toJson(profile: StyleProfile): String = json.encodeToString(profile)

    fun fromJson(jsonText: String): StyleProfile = json.decodeFromString(jsonText)
}
