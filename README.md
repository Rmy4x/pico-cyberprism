# CyberPrism 灵境哨兵 — PICO Space Program 2026 中国区参赛工程（V3.0）

> 官网：<https://spaceprogram-cn.picoxr.com/>
> 开源仓库：<https://github.com/Rmy4x/pico-cyberprism>
> 报名与提交截止：**2026-12-19 09:00（北京时间）**
> 主攻赛道：**PICO Spatial 空间应用（最佳 60,000 元 × 2 + Space Pro；优秀 10,000 元 × 5）**，并同步兼报 **跨赛道最佳创意创作者（10,000 元 × 5，学生优先）**。

---

## 1. 为什么做《CyberPrism 灵境哨兵》？（严格对齐官方 100 分评审表）
| 评审维度 | 分值 | 本项目 V3.0 核心能力 |
| :--- | :---: | :--- |
| **01 / 创新** | **25** | 把传统平面网络安全 / AI 沙箱监控仪表盘升级为 **3D 立体空间数字孪生攻防沙盘**，用手势 / 射线直接“预判拦截下一跳、拆节点、拉双轨道力场盾” |
| **02 / 功能设计** | **25** | 内置 **3 套可完整闭环推演的真实场景**（企业零信任内网、AI Agent 工具沙箱隔离、高并发微服务级联雪崩排障，共 32 个带 `service_port` 端口资产节点、13 个 MITRE ATT&CK / OWASP / SRE 实战步骤与等宽取证日志），支持 **下一跳预判隔离（Proactive Interception）**、**6 秒限时迎战（Challenge Mode）** 与 **S/A/B 演练结案战报**；攻防规则防刷分：**隔离盾配额（同时最多 3 盾）**、**隔离攻击源可源头封堵**、**解隔恢复隔离前状态**、**预防性对策不计健康度恢复** |
| **03 / 界面视觉** | **15** | PICO OS 6 玻璃拟态三窗空间交互 + **VisionOS 极简暗色磨砂玻璃光环底座（1024×1024 `vision_halo_floor.png` + 极细外圈光束）** + **7 套专业 3D 美术师雕刻 PBR `.glb` 硬件数字孪生体**（服务器机柜 / 大型主机 / 物理挂锁 / 科幻控制台 / 双频路由器 / 卫星天线 / 四旋翼巡检无人机）+ **双轨道纤细力场隔离盾** + **焦点选择性磨砂胶囊铭牌** |
| **04 / 交互体验** | **15** | **严格满足“多窗口是基本要求”**：3D Volumetric 主舞台 + 左侧控制甲板 + 右侧 AI Copilot 诊断日志 + **外侧翼无遮挡 3D 附着浮标（`🛡 隔离盾` / `🔓 解隔` / `⚡ 处置`）** + **PICO 原生 `ObjectAudioComponent` 3D HRTF 空间方位音效**（7 路 48kHz PCM WAV 异步预加载）+ 手势拖拽旋转与双指捏合缩放 |
| **05 / 完成度与开源加分** | **10** | 完整闭环可用、单测与 PICO 6.3.0 模拟器三场景全流程零崩溃实测通过；规范署名 CC-BY / CC0 开源资产（[THIRD_PARTY_ASSETS.md](THIRD_PARTY_ASSETS.md)）并开源空间引擎核心 |
| **06 / 路演表现** | **10** | 内置 **🎬 一键路演模式**（引擎 `autopilotStep()`）：AI 自动处置 -> 预判布防 -> 双轨力场拦截 -> S 级结案战报，三场景各 7–8 步约 20 秒，完美适配 3 分钟一镜到底现场路演 |

---

## 2. V3.0 核心空间技术亮点
- **艺术家 PBR `.glb` 多材质硬件树体系（`Entity.load + ModelFormat.GLTF`）**：精选 Poly.pizza 7 套 CC-BY / CC0 专业 3D 硬件精模并做中心归一化（`CyberPrismNormRoot`）与贴图轻量化，在 `Dispatchers.IO` 并发载入并在主线程提取 `.toGlobal()` 网格与原始多材质阵列，配合 **三点影棚级定向光阵**（主光 + 补光 + 青色轮廓光）完整保留真实金属拉丝与表面纹理；署名详见 [THIRD_PARTY_ASSETS.md](THIRD_PARTY_ASSETS.md)。
- **VisionOS 极简光环底座与双轨道陀螺力场盾**：以低饱和半透明暗色磨砂圆盘 `Textures/vision_halo_floor.png` 配合极细光环替代厚重底座；节点底环实时映射 `OK / WARN / BREACH / LOCKED` 健康色；隔离盾升级为两组斜交反旋的 **纤细光轨环**，让被保护的物理挂锁与主机模型内部一览无余；3D 悬浮胶囊铭牌仅在受攻击、隔离、选中或核心金库节点上方展示，彻底告别杂乱遮挡。
- **原生 3D 空间音频（`ObjectAudioComponent` + HRTF）与 GPU 粒子**：7 路 48kHz Mono PCM 空间音效跟随事件节点坐标空间发声，支持 `ObjectAudio HRTF 激活` 状态显示与一键开关 `3D声场`。
- **MITRE ATT&CK 下一跳预判与 6 秒限时迎战**：支持单手点击琥珀色卡片 `🛡 预判隔离` 提前布防，也可开启 `限时迎战(6s)` 与 3D 浮标直达处置。
- **🎬 一键路演自动驾驶（`CyberPrismEngine.autopilotStep()`）**：左侧控制台一键启动，每 2.6 秒执行一次防守决策——优先用就绪对策处置失陷节点，其次在配额内为下一跳目标预布隔离盾，否则推进攻击链；三场景均以 S 级结案，现场路演无需手动操作。
- **防刷分的零信任攻防规则**：手动隔离盾同时最多 3 个（可按场景 `shield_budget` 配置）；隔离攻击源同样可在源头封堵下一跳；解隔恢复为隔离前状态（失陷节点不会被“洗白”）；只有真正切断进行中攻击的隔离 / 对策才计入健康度恢复与拦截数。
- **PICO 原生补间动画驱动（`TweenAnimation` + `Entity.playAnimation`）**：核心资产转台展示、双轨力场盾反旋、链路流量光点飞行、受攻击节点呼吸脉冲全部交由空间运行时原生插值，客户端零逐帧变换写入；模拟器实测 App 进程 CPU 较旧版定时重组方案下降约 70%，动画不再 220ms 跳帧。

---

## 3. V3.0 实机级空间渲染图库（PICO Emulator 6.3.0 近景与 3D 特写实测，共 7 张）

| 近景三窗全景：攻防对抗进行中 | 3D PBR 数字孪生与双轨力场盾超近特写 |
| :---: | :---: |
| ![近景三窗全景](docs/screenshots/01_hero_panorama.jpg) | ![3D力场隔离盾特写](docs/screenshots/02_3d_shield_closeup.jpg) |

| S 级结案：三盾预判布防 3D 超近特写 | 左侧控制台特写：`演练结案战报 · 评级 S` 与 3 大场景 |
| :---: | :---: |
| ![S级结案三盾特写](docs/screenshots/03_3d_srank_shields.jpg) | ![左侧控制台特写](docs/screenshots/04_control_deck_closeup.jpg) |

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

# 启动 PICO Spatial 模拟器并安装运行 V3.0（versionCode = 4, versionName = "3.0"）
pico-cli emulator start --avd CyberPrism_AVD --watch
pico-cli app install .\app\build\outputs\apk\debug\app-debug.apk
pico-cli app launch com.cyberprism.spatial
```

### 实测验证结果（2026-12-07）
- **单元测试与编译**：`.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon` —— `BUILD SUCCESSFUL`，**11/11 单元测试全部通过**（`CyberPrismEngineTest` 10/10 + `ExampleUnitTest` 1/1，0 跳过/失败）；`python core-engine/verify_scenarios.py` 三场景平衡性与一键路演 S 级推演全部通过，成功打通 V3.0 Debug APK 构建。
- **三场景全流程空间实测**：在 PICO Emulator 6.3.0（`CyberPrism_AVD`）实测确认 `Loaded vision_halo_floor.png (1024x1024)` 与 `Preloaded 7/7 artist PBR GLB trees & 2/2 HUD quads`（12 节点共 55 个 PBR 网格部件），完成全部 3 套场景端到端 UI + 3D 拓扑交互走查与 7 张近景图库检验，**0 `AndroidRuntime:E` 崩溃**。
- **官方准入门槛自检（30 分钟稳定性）**：模拟器上连续 31 分钟循环切换三场景并运行一键路演（34 轮），进程 PID 始终不变，**0 崩溃 / 0 ANR / 0 原生动画错误**，内存稳定在 266–288 MB 无增长；回到桌面后重新打开可恢复运行并保留推演进度。
- **工程结构**：
  - 中央 Volumetric 主舞台：[HomeVolume.kt](app/src/main/java/com/cyberprism/spatial/content/HomeVolume.kt) + [TopologySceneController.kt](app/src/main/java/com/cyberprism/spatial/ecs/TopologySceneController.kt)
  - 左侧控制甲板：[ControlDeckWindow.kt](app/src/main/java/com/cyberprism/spatial/content/ControlDeckWindow.kt)
  - 右侧 AI Copilot 诊断面板：[CopilotPanelWindow.kt](app/src/main/java/com/cyberprism/spatial/content/CopilotPanelWindow.kt)
  - 推演引擎与状态库：[CyberPrismEngine.kt](app/src/main/java/com/cyberprism/spatial/engine/CyberPrismEngine.kt) + [CyberPrismStore.kt](app/src/main/java/com/cyberprism/spatial/state/CyberPrismStore.kt) + [scenarios.json](app/src/main/assets/scenarios.json)
  - 第三方模型署名清单：[THIRD_PARTY_ASSETS.md](THIRD_PARTY_ASSETS.md)
