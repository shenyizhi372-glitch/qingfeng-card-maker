# 清风制卡器 (QingFeng Card Maker)

> **非商业 · 开源 · 安卓原生 SillyTavern 角色卡工作台**  
> **Non-commercial · Open-source · Native Android Character Card Workbench for SillyTavern**

---

## 核心特性 / Features

- **纯手动优先（完全离线可用）**：
  - 卡片库管理（新建、搜索、删除、自动草稿防丢、最多 10 份本地快照与一键回滚）。
  - 5+1 分页签编辑器：基础信息、开场白（含备选开场白与宏快捷）、世界书（蓝灯/绿灯/顺序/8 种骨架模板）、高级（正则隐藏+渲染配对向导、依赖台账、静态脚本安全审计）、宏预览、试聊/沙箱。
  - 7 种内置文风档案（白描 / 细腻心理 / 轻小说 / 古风 / 硬科幻 / 口语日常 / 暗黑压抑）+ 350ms 防抖离线机械 lint。
- **无损数据与双向互通**：
  - PNG chunk 级无损读写（双写 `chara` + `ccv3`、原图 `IDAT` 字节零改动、导出后往返自检、防微信/QQ 压图诊断）。
  - 工程 ZIP 双向互通（含 `card.json` + `tavern-cards-state.json` + `avatar.png` 及同名冲突保护）。
- **可选 AI 助手（零强制、未配 Key 不露入口）**：
  - 支持 DeepSeek / Google Gemini / 任意 OpenAI 兼容端点，支持一键拉取 `/models` 模型列表并按功能独立路由。
  - 原生 Android Keystore AES-256-GCM 加密存储密钥；单次输出模式（无静默重试）、发送前 `jtokkit` Token 预估、本地 RPM/RPD 限流、兼容 `reasoning_content` 折叠与解析失败原文兜底。
- **预设消费与 QuickJS/WebView 沙箱**：
  - 只读导入并消费 SillyTavern 对话补全预设（预设感知写卡/审计 + 高保真试聊组装 + 世界书激活模拟）。
  - QuickJS 沙箱支持 TS 剥离/Zod 校验、clean-room EJS `getvar`/`setvar` 渲染与 `<update>` JSON Patch 变量链路模拟。
  - 断网、禁 JS、禁文件访问的隔离 WebView 用于手动触发静态 HTML 状态栏预览。

---

## 工程结构 / Architecture

```text
qingfeng-card-maker/
├─ card-kernel/     # 纯 Kotlin JVM 内核（PNG 编解码、V2/V3 无损模型、文风 lint、预设/世界书引擎、QuickJS 沙箱、安全审计）
├─ app/             # Jetpack Compose Material 3 原生安卓应用、Keystore 密钥库、SAF 导入导出、OkHttp 客户端
├─ docs/            # M0 沙箱 Spike 结论与格式笔记
├─ tools/           # Skill 同步与裁剪清单 (sync-skills.yaml)
└─ .github/         # GitHub Actions CI（单测 + APK 构建产物上传）
```

---

## 本地构建与测试 / Build & Test

需要 **JDK 17** 与 **Android SDK (`compileSdk 35`)**：

```bash
./gradlew :card-kernel:test :app:assembleDebug
```

输出的调试安装包位于：`app/build/outputs/apk/debug/app-debug.apk`。  
也可直接在仓库 **GitHub Actions** 的构建记录中下载最新 CI 产出的 `qingfeng-card-maker-debug-apk`。

---

## 开源许可与声明 / License & Notices

- 应用主体代码采用 **[Apache-2.0](LICENSE)** 开源。
- **本项目明确为非商业用途**；第三方开源库与方法论授权边界详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
