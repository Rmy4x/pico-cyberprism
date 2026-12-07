# CyberPrism 灵境哨兵 — PICO Space Program 2026 中国区参赛工程（V2.0）

> 官网：<https://spaceprogram-cn.picoxr.com/>
> 开源仓库：<https://github.com/Rmy4x/pico-cyberprism>
> 报名与提交截止：**2026-12-19 09:00（北京时间）**
> 主攻赛道：**PICO Spatial 空间应用（最佳 60,000 元 × 2 + Space Pro；优秀 10,000 元 × 5）**，并同步兼报 **跨赛道最佳创意创作者（10,000 元 × 5，学生优先）**。

---

## 1. 为什么做《CyberPrism 灵境哨兵》？（严格对齐官方 100 分评审表）
| 评审维度 | 分值 | 本项目 V2.0 核心能力 |
| :--- | :---: | :--- |
| **01 / 创新** | **25** | 把传统平面网络安全 / AI 沙箱监控仪表盘升级为 **3D 立体空间数字孪生攻防沙盘**，用手势 / 射线直接“预判拦截下一跳、拆节点、拉量子隔离盾” |
| **02 / 功能设计** | **25** | 内置 **3 套可完整闭环推演的真实场景**（企业零信任内网、AI Agent 工具沙箱隔离、高并发微服务级联雪崩排障，共 32 个带 `service_port` 端口资产节点、13 个 MITRE ATT&CK / OWASP / SRE 实战步骤与等宽取证日志），支持 **下一跳预判隔离（Proactive Interception）**、**6 秒限时迎战（Challenge Mode）** 与 **S/A/B 演练结案战报** |
| **03 / 界面视觉** | **15** | PICO OS 6 玻璃拟态三窗空间交互 + 水平双环旋转全息雷达底座 + 双色调高对比 PBR 金属机身与角色差异化拓扑建筑（黄金钻石库/防御塔/身份棱柱/蜜罐诱饵）+ 半透明青色立体力场隔离穹顶 + 原生 GPU 粒子火花与环境光尘 + 琥珀色下一跳预警弧线与攻击脉冲光球 |
| **04 / 交互体验** | **15** | **严格满足“多窗口是基本要求”**：3D Volumetric 主舞台 + 左侧控制甲板 + 右侧 AI Copilot 诊断日志 + **3D 附着浮标内直达操作（`🛡 隔离盾` / `🔓 解隔` / `⚡ 处置`）** + **PICO 原生 `ObjectAudioComponent` 3D HRTF 空间方位音效**（7 路 48kHz PCM WAV 异步预加载）+ 手势拖拽旋转与双指捏合缩放 |
| **05 / 完成度与开源加分** | **10** | 完整闭环可用、单测与 PICO 6.3.0 模拟器三场景全流程零崩溃/零 ANR 实测通过；开源核心空间引擎拿满官方二次开发加分 |
| **06 / 路演表现** | **10** | 适配 3 分钟一镜到底现场路演：自动推演 -> 预判布防 -> 全息力场拦截 -> 结案评级战报 |

---

## 2. V2.0 核心空间技术亮点
- **原生 3D 空间音频（`ObjectAudioComponent` + HRTF）**：使用程序化合成的 7 路 48kHz 16-bit Mono PCM 空间音效资源（位于 `app/src/main/assets/Audio/`），在 `Dispatchers.IO` 异步预加载并标记全局生命周期，绑定 3D 声源信标跟随告警/处置节点空间发声，右侧诊断面板实时显示 `ObjectAudio HRTF 激活` 状态并支持一键开关 `3D声场`。
- **多部件 PBR 角色建筑与力场穹顶**：严格按 PICO Spatial SDK 6.3.4 规范构建水平 XZ 全息雷达底座（`MeshResource.createTorus`）、`1400 lux` 主光 + `650 lux` 青色轮廓光 + 动态追踪 `PointLightComponent`；为 `ISOLATED` 节点叠加透明立体球形防护穹顶与双反向倾斜旋转盾环，并用 21 个 `.toGlobal()` 缓存原语网格实现零阻塞毫秒级切场景。
- **原生 GPU 粒子系统（`ParticleComponent`）**：程序化生成 64×64 径向发光贴图，驱动高危节点告警火花爆发与全局全息微尘。
- **MITRE ATT&CK 下一跳预判与 6 秒限时迎战**：控制甲板实时预测下一跳高危目标与风险分，支持单手点击琥珀色卡片 `🛡 预判隔离` 提前布防，也可开启 `限时迎战(6s)` 与 3D 浮标直达处置。

---

## 3. V2.0 实机级空间渲染图库（PICO Emulator 6.3.0 近景与 3D 特写实测，共 7 张）

| 近景三窗全景：攻防对抗进行中 | 3D 全息拓扑与透明力场隔离盾超近特写 |
| :---: | :---: |
| ![近景三窗全景](docs/screenshots/01_hero_panorama.jpg) | ![3D力场隔离盾特写](docs/screenshots/02_3d_shield_closeup.jpg) |

| S 级五盾齐开：`Finance DB` 3D 超近特写 | 左侧控制台特写：`演练结案战报 · 评级 S` 与 3 大场景 |
| :---: | :---: |
| ![S级五盾齐开特写](docs/screenshots/03_3d_srank_shields.jpg) | ![左侧控制台特写](docs/screenshots/04_control_deck_closeup.jpg) |

| 右侧 AI Copilot 特写：`ObjectAudio HRTF 激活` 与 MITRE 取证流 | 场景二：AI 智能体工具链沙箱隔离近景 |
| :---: | :---: |
| ![AI Copilot与HRTF特写](docs/screenshots/05_copilot_hrtf_closeup.jpg) | ![AI智能体沙箱场景](docs/screenshots/06_ai_sandbox_closeup.jpg) |

| 场景三：高并发微服务级联雪崩排障近景（`SRE-02 PgSQL`） |
| :---: |
| ![微服务级联雪崩场景](docs/screenshots/07_microservice_closeup.jpg) |

---

## 4. 本地构建、单元测试与 PICO 模拟器运行
```powershell
cd app-spatial # 若已在仓库根目录则跳过
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon

# 启动 PICO Spatial 模拟器并安装运行 V2.0（versionCode = 2, versionName = "2.0"）
pico-cli emulator start --avd CyberPrism_AVD --watch
pico-cli app install .\app\build\outputs\apk\debug\app-debug.apk
pico-cli app launch com.cyberprism.spatial
```

### 实测验证结果（2026-12-07）
- **单元测试与编译**：`.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon` —— `BUILD SUCCESSFUL`，`CyberPrismEngineTest` **5/5 全部通过**，0 Kotlin 弃用告警，产出 `app/build/outputs/apk/debug/app-debug.apk`（`35,060,166` 字节）。
- **三场景全流程空间实测**：在 PICO Emulator 6.3.0（`CyberPrism_AVD`）完成全部 3 套场景端到端 UI + 3D 拓扑交互走查，日志检验 **0 `AndroidRuntime:E` 崩溃、0 ANR**。
- **工程结构**：
  - 中央 Volumetric 主舞台：[HomeVolume.kt](app/src/main/java/com/cyberprism/spatial/content/HomeVolume.kt) + [TopologySceneController.kt](app/src/main/java/com/cyberprism/spatial/ecs/TopologySceneController.kt)
  - 左侧控制甲板：[ControlDeckWindow.kt](app/src/main/java/com/cyberprism/spatial/content/ControlDeckWindow.kt)
  - 右侧 AI Copilot 诊断面板：[CopilotPanelWindow.kt](app/src/main/java/com/cyberprism/spatial/content/CopilotPanelWindow.kt)
  - 推演引擎与状态库：[CyberPrismEngine.kt](app/src/main/java/com/cyberprism/spatial/engine/CyberPrismEngine.kt) + [CyberPrismStore.kt](app/src/main/java/com/cyberprism/spatial/state/CyberPrismStore.kt) + [scenarios.json](app/src/main/assets/scenarios.json)
