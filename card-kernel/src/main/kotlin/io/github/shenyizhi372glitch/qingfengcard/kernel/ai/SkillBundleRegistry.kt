package io.github.shenyizhi372glitch.qingfengcard.kernel.ai

import kotlinx.serialization.Serializable

@Serializable
enum class AiFeatureType(
    val displayName: String,
    val description: String,
    val recommendsStrongModel: Boolean,
) {
    POLISH_TEXT("文本润色", "按目标文风改写，保留原意与宏/变量语法", false),
    BRAINSTORM("给思路 / 脑暴", "围绕当前人设与世界观提供 3 组可落地冲突与扩展方向", false),
    GENERATE_ENTRY("世界书条目生成", "生成符合单条边界、不越界剧透的设定条目", false),
    GENERATE_OPENING("开场白生成", "生成具象感官开场，留出用户行动空间不抢话", false),
    AUDIT_CARD("整卡审计", "检查字段契约、越界设定、安全风险与依赖完整性", true),
    GENERATE_REGEX("正则脚本生成", "产出酒馆隐藏/渲染配对正则 JSON 草案", false),
}

data class SkillBundle(
    val feature: AiFeatureType,
    val skillSources: List<String>,
    val methodologyPrompt: String,
)

/**
 * Trimmed skill bundles routed per feature (Planning Spec Section 7).
 * Host-specific Front Door, Soul persona layers, and growth-review rules are strictly excluded.
 */
object SkillBundleRegistry {
    private val bundles: Map<AiFeatureType, SkillBundle> = mapOf(
        AiFeatureType.POLISH_TEXT to SkillBundle(
            feature = AiFeatureType.POLISH_TEXT,
            skillSources = listOf(
                "TavernWeave/rewrite-natural-prose (natural-chinese-review)",
                "tavern-cards/rules.md",
            ),
            methodologyPrompt = """
                任务：在不改变原意与剧情事实的前提下，按目标文风润色文本。
                硬性约束：
                1. 严禁改动 {{char}}、{{user}}、<char>、<user>、<status> 等宏、变量名、HTML/EJS 标签与代码块。
                2. 去除公式化 AI 味：减少"似乎/仿佛/一丝/一抹"、否定转折套话（"不是…而是…"）及高频破折号。
                3. 只输出润色后的正文，不要附加多余开场白或自我解释。
            """.trimIndent(),
        ),
        AiFeatureType.BRAINSTORM to SkillBundle(
            feature = AiFeatureType.BRAINSTORM,
            skillSources = listOf(
                "tavern-design/design-guide",
                "TavernWeave/tavern-card-builder (character-design, worldbuilding-design)",
            ),
            methodologyPrompt = """
                任务：基于当前角色卡，给出 3 个相互区分且可落地的创作方向或冲突钩子。
                要求：
                1. 每个方向包含「核心矛盾」「日常切入场景」「可补充的世界书条目建议」。
                2. 留出 {{user}} 的主动选择权，不替玩家预设单一固定路线。
            """.trimIndent(),
        ),
        AiFeatureType.GENERATE_ENTRY to SkillBundle(
            feature = AiFeatureType.GENERATE_ENTRY,
            skillSources = listOf(
                "TavernWeave/worldbook-design-and-writing",
                "tavern-cards/contents-creation",
            ),
            methodologyPrompt = """
                任务：撰写一条边界清晰的 SillyTavern 世界书条目。
                要求：
                1. 明确建议触发方式（蓝灯常驻或绿灯关键词），单条只负责一个主题，不重复已有设定。
                2. 区分公开常识与角色私密信息，避免全知视角的剧透式堆砌。
                3. 输出包含「建议标题/备注」「建议关键词」「条目正文」。
            """.trimIndent(),
        ),
        AiFeatureType.GENERATE_OPENING to SkillBundle(
            feature = AiFeatureType.GENERATE_OPENING,
            skillSources = listOf(
                "tavern-cards/first-message.md",
                "TavernWeave/tavern-card-builder (opening-strategies)",
            ),
            methodologyPrompt = """
                任务：编写 SillyTavern 角色卡主开场白（first_mes）。
                要求：
                1. 用具体感官细节、当下动作与环境氛围开篇，切忌大段背景说明书。
                2. 严格保留 {{user}} 的行动与台词空间，禁止替 {{user}} 决定心理或台词。
                3. 正确使用 {{char}} 与 {{user}} 宏，严格遵循目标文风。
            """.trimIndent(),
        ),
        AiFeatureType.AUDIT_CARD to SkillBundle(
            feature = AiFeatureType.AUDIT_CARD,
            skillSources = listOf(
                "TavernWeave/tavern-card-builder (validation)",
                "TavernWeave/sillytavern-rolecard-security",
                "tavern-cards/rules-check",
            ),
            methodologyPrompt = """
                任务：对当前角色卡做一次结构与安全审计。
                检查维度：
                1. 字段契约与一致性：description / personality / scenario / first_mes / 世界书之间是否矛盾或重复。
                2. 玩家能动性：开场白是否抢话、是否限制死 {{user}} 身份。
                3. 安全与依赖风险：检查 regex_scripts / tavern_helper 是否存在远程加载（如 jsdelivr）、动态执行或凭据风险，核对扩展依赖声明。
                4. 给出按严重程度排序的「必改项 / 建议项 / 亮点」。
            """.trimIndent(),
        ),
        AiFeatureType.GENERATE_REGEX to SkillBundle(
            feature = AiFeatureType.GENERATE_REGEX,
            skillSources = listOf(
                "TavernWeave/sillytavern-render-regex-pipeline",
                "tavern-cards/ui/regex-scripts",
            ),
            methodologyPrompt = """
                任务：生成符合 SillyTavern 原生正则管道的配对脚本草案。
                要求：
                1. 遵循「隐藏（promptOnly: true，对 AI 抹除标签）+ 渲染（markdownOnly: true，对用户替换 HTML）」配对规范。
                2. 明确写出 findRegex、replaceString、placement（默认 [2] AI 输出），避免误伤正常正文。
            """.trimIndent(),
        ),
    )

    fun getBundle(feature: AiFeatureType): SkillBundle =
        bundles[feature] ?: error("Unsupported feature: $feature")
}
