# Third-Party Notices & Attributions / 第三方许可与致谢声明

本项目为**非商业、开源**软件（应用主体代码采用 Apache-2.0）。

## 1. 直接依赖的开源库

| 组件 | 用途 | 许可证 |
|---|---|---|
| Kotlin & kotlinx.serialization / kotlinx.coroutines | 核心语言、JSON 序列化、协程 | Apache-2.0 |
| AndroidX Core / Activity / Lifecycle / Jetpack Compose Material 3 | 安卓原生 UI 框架 | Apache-2.0 |
| [quickjs-kt](https://github.com/dokar3/quickjs-kt) (`io.github.dokar3`) | QuickJS 嵌入式 JS 沙箱（TS 剥离 / Zod / EJS / MVU 模拟） | Apache-2.0 |
| [jtokkit](https://github.com/knuddelsgmbh/jtokkit) | 本地 BPE Token 估算（`cl100k_base`） | MIT |
| [OkHttp](https://square.github.io/okhttp/) | 单次 OpenAI 兼容 HTTP 客户端 | Apache-2.0 |
| [JUnit 5](https://junit.org/junit5/) | JVM 单元测试框架 | EPL-2.0 |

## 2. 方法论授权与参考项目边界

| 项目 | 关系与许可说明 |
|---|---|
| [TavernWeave](https://github.com/LiarMTTT/TavernWeave) | 已获作者授权。仅吸收裁剪后的方法论与审查规范（PolyForm Noncommercial 1.0，与本项目非商业性质兼容）；已剔除 Soul 人格层与宿主基础设施。 |
| [tavern-cards](https://github.com/ai4rpg/tavern-cards) | 已获作者授权。吸收项目文件模型、条目分类骨架与机械检查逻辑（保留个人使用与出处声明，感谢 sanmingyue / StageDog 来源链）。 |
| [SillyTavern](https://github.com/SillyTavern/SillyTavern) (AGPL-3.0) | **未复制任何源码**。仅作为角色卡 V2/V3 格式、原生正则管道、世界书及预设字段的互操作参照对象。 |
| [TauriTavern](https://github.com/Darkatse/TauriTavern) (AGPL-3.0) | **未复制任何源码**。仅调研其安卓工程化经验。 |
| [JS-Slash-Runner（酒馆助手）](https://github.com/N0VI028/JS-Slash-Runner) (PolyForm NC 1.0) | **未复制任何源码**。仅按公开文档编写兼容工件与依赖台账。 |
| [ST-Prompt-Template（提示词模板）](https://github.com/zonde306/ST-Prompt-Template) (AGPL-3.0) | **未复制任何源码**。预览层 EJS 与 `getvar`/`setvar` 兼容层为 clean-room 独立实现，仅作语义兼容参照。 |
