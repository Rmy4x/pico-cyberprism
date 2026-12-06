# CyberPrism 灵境哨兵 — PICO Space Program 2026 中国区参赛工程

> 官网：<https://spaceprogram-cn.picoxr.com/>
> 报名与提交截止：**2026-12-19 09:00（北京时间）**
> 主攻赛道：**PICO Spatial 空间应用（最佳 60,000 元 × 2 + Space Pro；优秀 10,000 元 × 5）**，并同步兼报 **跨赛道最佳创意创作者（10,000 元 × 5，学生优先）**。

---

## 1. 为什么做《CyberPrism 灵境哨兵》？（严格对齐官方 100 分评审表）
| 评审维度 | 分值 | 本项目精准打分点 |
| :--- | :---: | :--- |
| **01 / 创新** | **25** | 把传统平面网络安全/AI 沙箱监控仪表盘升级为 **3D 立体空间数字孪生攻防沙盘**，用手势/射线直接“拆节点、拉隔离盾” |
| **02 / 功能设计** | **25** | 内置 **3 套可完整闭环推演的真实场景**（企业零信任内网、AI Agent 工具沙箱隔离、微服务雪崩排障），含 4 种交互对策、冷却时间、安全健康度评分与 AI Copilot 诊断 |
| **03 / 界面视觉** | **15** | PICO OS 6 玻璃拟态多窗口 + 发光拓扑节点/攻击脉冲射线 + 状态色实时渐变（绿 -> 琥珀 -> 红 -> 蓝盾隔离） |
| **04 / 交互体验** | **15** | **严格满足“多窗口是基本要求”**：4 个协同空间窗口（3D Volumetric 主舞台 + 控制甲板 + AI Copilot 诊断日志 + 实时 KPI HUD）+ 空间方位音频提示 + 手势/手柄捏合选点 |
| **05 / 完成度与开源加分** | **10** | 完整闭环可用；将通用空间图谱协调模块 `CyberPrismEngine` + `MultiWindowLayoutSpec` 以 **Apache-2.0 协议开源**，拿满官方“可被其他开发者二次开发”额外加分 |
| **06 / 路演表现** | **10** | 12/24 入围后，12/26 北京大钟寺现场 3 分钟“攻防推演 -> 瞬时立体阻断”一镜到底演示 |

---

## 2. Windows 11 + RTX 5050 一键初始化与运行（12/6 – 12/18 日程）

### 第一步：本机环境初始化（在联网 PowerShell 中运行）
1. 确保已安装 **Node.js 20+**（当前本机 `v24.19.0` 已就绪）、**Git**（已就绪）和 **Android Studio（2025.1+，含 Android 15 SDK 35 + PICO Spatial Plugin & Emulator）**。
2. 运行初始化脚本自动安装 `@picoxr/pico-cli`、生成 PICO Spatial `volumetric` 工程并注入本仓库核心引擎：
```powershell
Set-ExecutionPolicy -Scope Process Bypass
.\setup_pico_windows.ps1
```

### 第二步：启动 PICO 模拟器并运行调试（无需物理头显）
```powershell
pico-cli emulator install
pico-cli emulator create
pico-cli emulator start --watch

cd app-spatial
.\gradlew assembleDebug
pico-cli app install .\app\build\outputs\apk\debug\app-debug.apk
pico-cli app launch com.cyberprism.spatial
pico-cli capture screenshot -o ..\preview.png
```

### 第三步：提交 Vibe Lab 与大赛官网（12/19 09:00 前）
1. **上传 Vibe Lab**（推荐命令行，或手动到 `https://developer-cn.picoxr.com/vibelab/myapp` 上传）：
   - 应用名称：`CyberPrism 灵境哨兵`
   - **描述最前面必须加上官方要求前缀**：`【PICO Space Program 参赛作品】`
2. **官网提交表单**（`https://spaceprogram-cn.picoxr.com/` 点击“提交作品”，由队长填报）：
   - 手机号
   - 作品名称：`CyberPrism 灵境哨兵`
   - 对应公开 GitHub 仓库链接：`https://github.com/<你的用户名>/pico-cyberprism`（开源还可拿官方完成度额外加分）
   - 是否已提交 Vibe Lab：选择 **是**
3. *可选加分项*：12/4 – 12/18 每周五/六/日可预约北京/上海/广州字节办公室线下真机调试验证手感。

---

## 3. 本机真实编译与模拟器实测验收状态（已完成）
- **原生空间应用工程**：[app-spatial](app-spatial)（基于 PICO Spatial SDK `6.3.4` + Jetpack Compose SpatialUI，Target/Compile SDK `35`）
- **三窗空间架构**：
  - 中央 `DefaultWindowContainer`（Volumetric `1100x900x900`）：[HomeVolume.kt](app-spatial/app/src/main/java/com/cyberprism/spatial/content/HomeVolume.kt) + [TopologySceneController.kt](app-spatial/app/src/main/java/com/cyberprism/spatial/ecs/TopologySceneController.kt)（12 节点/连线 3D 实体、点击选点、拖拽旋转、双指捏合缩放、空间音频与附着浮标）
  - 左侧 `cyberprism_control`（Planar `480x740`）：[ControlDeckWindow.kt](app-spatial/app/src/main/java/com/cyberprism/spatial/content/ControlDeckWindow.kt)
  - 右侧 `cyberprism_copilot`（Planar `480x740`）：[CopilotPanelWindow.kt](app-spatial/app/src/main/java/com/cyberprism/spatial/content/CopilotPanelWindow.kt)
- **Gradle 构建与单测校验**：`.\gradlew.bat assembleDebug testDebugUnitTest` 实测 `BUILD SUCCESSFUL`，产出调试安装包 [app-debug.apk](app-spatial/app/build/outputs/apk/debug/app-debug.apk)（`34,409,306` 字节）。
- **PICO Emulator 6.3.0 实机级运行截图**：已在 `CyberPrism_AVD` 上完成安装、`com.cyberprism.spatial` 启动与 `adb logcat -d -s AndroidRuntime:E` 零崩溃校验，空间渲染预览图见 [emulator_preview.png](emulator_preview.png)。
