# M0 Spike：QuickJS 沙箱 + TypeScript 剥离 + Zod 校验

- **日期**：2026-12-02
- **状态**：验证通过（已拍板）

## 1. 双引擎最终定位

| 引擎 | 适用阶段 | 职责范围 | 理由 |
|---|---|---|---|
| **QuickJS**（`io.github.dokar3:quickjs-kt:1.0.0-alpha13`，Apache-2.0，兼容当前 Kotlin 2.0.21 + `compileSdk 35`；后续升级工具链可平滑升至 `1.1.x`） | M0 / M3 | MVU `schema.ts` 校验、EJS 渲染、酒馆 JS 正则管道模拟、JSON Patch 变量链路计算 | 纯逻辑计算，不绑定 Android UI 线程；JVM 单测与 Android 运行时共用同一套逻辑，隔离干净 |
| **Android WebView** | M4 | 前端状态栏 HTML / Vue 交互界面预览 | 仅负责可视化 DOM/CSS/Vue 渲染；绝不用于常规纯逻辑校验 |

## 2. TypeScript 剥离策略（`TypeScriptStripper`）

针对 MVU `schema.ts` 文件特点，M0 验证了纯 Kotlin 轻量剥离路线：
- 移除 `import ... from '...'` 与副作用 `import '...'`；
- 移除 `type ... = ...` 与 `interface ... { ... }` 声明；
- 移除 `export ` 修饰符与 `as const` 断言；
- 剥离后的纯 ES2020 代码直接在 QuickJS 中执行。

**边界说明**：若极少数第三方卡的 `schema.ts` 使用了复杂泛型函数或非标准 TS 语法，将在 M3 文档中明确约束写卡向导生成兼容的 MVU `schema.ts` 子集（本 App 自产卡片天然满足该子集）。

## 3. Zod 集成路线

- **M0 Spike**：在 `QuickJsSandbox` 内验证了 `TypeScriptStripper` + 链式 Zod v3 API 校验 + 结构化字段路径报错，以及中文/环视正则（`(?<=...)`）在 QuickJS 中的原生执行保真度。
- **M3 正式落地**：将官方 MIT 许可的 `zod` 单文件 bundle 打包进资产，直接注入 QuickJS 替代 M0 轻量验证子集，获得 100% 完整 Zod 语义覆盖。
