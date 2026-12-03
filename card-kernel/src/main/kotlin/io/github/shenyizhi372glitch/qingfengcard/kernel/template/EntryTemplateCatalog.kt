package io.github.shenyizhi372glitch.qingfengcard.kernel.template

data class EntryTemplate(
    val id: String,
    val title: String,
    val defaultComment: String,
    val defaultKeys: List<String>,
    val defaultConstant: Boolean,
    val skeletonContent: String,
)

data class MacroShortcut(
    val label: String,
    val token: String,
)

/**
 * Offline skeleton templates adapted from `tavern-cards` entry categories + macro shortcuts.
 */
object EntryTemplateCatalog {
    val macroShortcuts: List<MacroShortcut> = listOf(
        MacroShortcut("{{char}}", "{{char}}"),
        MacroShortcut("{{user}}", "{{user}}"),
        MacroShortcut("状态栏占位", "<StatusPlaceHolderImpl/>"),
    )

    val templates: List<EntryTemplate> = listOf(
        EntryTemplate(
            id = "char_basic",
            title = "角色基础信息",
            defaultComment = "角色基础档案",
            defaultKeys = emptyList(),
            defaultConstant = true,
            skeletonContent = """
                姓名：
                年龄/外貌特征：
                身份与日常位置：
                说话习惯与口癖：
                核心生活细节：
            """.trimIndent(),
        ),
        EntryTemplate(
            id = "personality_palette",
            title = "性格调色盘",
            defaultComment = "性格调色盘",
            defaultKeys = emptyList(),
            defaultConstant = true,
            skeletonContent = """
                底色性格（常态）：
                顺境表现：
                受挫/高压应激反应：
                对亲近之人的反差：
                绝对底线：
            """.trimIndent(),
        ),
        EntryTemplate(
            id = "three_faces",
            title = "角色三面性",
            defaultComment = "角色三面性",
            defaultKeys = emptyList(),
            defaultConstant = true,
            skeletonContent = """
                外在示人面（面具）：
                独处/私下真实面：
                连自己都不愿承认的暗面：
            """.trimIndent(),
        ),
        EntryTemplate(
            id = "reinterpretation",
            title = "二次解释（行为逻辑）",
            defaultComment = "行为逻辑二次解释",
            defaultKeys = emptyList(),
            defaultConstant = true,
            skeletonContent = """
                表面行为特征：
                背后的真实动机：
                何时会出现反常破绽：
            """.trimIndent(),
        ),
        EntryTemplate(
            id = "worldview",
            title = "世界观规则",
            defaultComment = "世界观核心规则",
            defaultKeys = listOf("世界", "规则"),
            defaultConstant = true,
            skeletonContent = """
                时代/技术/超自然基调：
                社会运行核心规则：
                普通人的日常限制与代价：
            """.trimIndent(),
        ),
        EntryTemplate(
            id = "timeline",
            title = "时间线",
            defaultComment = "关键时间线",
            defaultKeys = listOf("过去", "当年", "时间线"),
            defaultConstant = false,
            skeletonContent = """
                - [节点时间] 事件与影响：
                - [节点时间] 事件与影响：
                - [当前时间] 现状起点：
            """.trimIndent(),
        ),
        EntryTemplate(
            id = "region",
            title = "区域档案",
            defaultComment = "区域地点设定",
            defaultKeys = listOf("地名"),
            defaultConstant = false,
            skeletonContent = """
                地点名称与方位：
                建筑与感官氛围（光影/气味/声音）：
                常驻人群与潜规则：
                与{{char}}的关联：
            """.trimIndent(),
        ),
        EntryTemplate(
            id = "npc_stage",
            title = "NPC 与阶段指导",
            defaultComment = "NPC / 阶段指导",
            defaultKeys = listOf("NPC名称"),
            defaultConstant = false,
            skeletonContent = """
                人物/阶段定位：
                与{{char}}及{{user}}的关系：
                出场条件与互动边界：
            """.trimIndent(),
        ),
    )
}
