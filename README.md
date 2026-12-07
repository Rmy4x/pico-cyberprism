# CyberPrism 灵境哨兵 — PICO Space Program 2026 中国区参赛工程（V4.1）

> 官网：<https://spaceprogram-cn.picoxr.com/>
> 开源仓库：<https://github.com/Rmy4x/pico-cyberprism>
> 报名与提交截止：**2026-12-19 09:00（北京时间）**
> 主攻赛道：**PICO Spatial 空间应用（最佳 60,000 元 × 2 + Space Pro；优秀 10,000 元 × 5）**，并同步兼报 **跨赛道最佳创意创作者（10,000 元 × 5，学生优先）**。

## 项目定位

**CyberPrism 灵境哨兵** 是一款面向 **普通家庭、在校学生与企业新员工** 的 **沉浸式网络安全科普与空间攻防解谜应用**。它把看不见、摸不着的网络渗透链路搬进 PICO OS 6 立体空间中——以“像塔防一样守护你的数字家园 · 边玩边学网络安全”为核心体验：在新手模式里用大白话和生活案例看懂每一次入侵与家庭防护动作，随时也可一键切换至专家模式查看完整 MITRE ATT&CK 编号与端口取证日志，兼顾科普普及与专业安全意识培训。

---

## 1. 为什么做《CyberPrism 灵境哨兵》？（严格对齐官方 100 分评审表）
| 评审维度 | 分值 | 本项目 V4.1 核心能力 |
| :--- | :---: | :--- |
| **01 / 创新** | **25** | 把传统平面网络安全 / AI 沙箱监控仪表盘升级为 **3D 立体空间数字孪生攻防沙盘**，引入 **黑客无人机空间化身**（沿攻击链飞行/撞盾弹回）与 **塔防解谜式精准计分博弈**（盾用得越省分越高），首创 **新手科普大白话 ↔ 专家 MITRE ATT&CK 双模式无缝切换** |
| **02 / 功能设计** | **25** | 内置 **4 套可完整闭环推演的关卡**（`第 1 关 · 家庭网络保卫战`〔新手推荐〕、`第 2 关 · AI 智能体防“洗脑”`、`第 3 关 · 公司内网攻防战`、`第 4 关 · 守护双十一零点`），提供 **5 步交互式新手引导**、**下一跳预判隔离**、**换路反击机制**（家庭与公司关主路线被挡后同一步改攻备用路线）、**6 秒限时迎战**、**S/A/B/C 星级战报 + 积分连击 + 本地前 5 名排行榜（路演参考分不入榜）+ 复盘时间线 + 小测验与永久存档**；防刷分规则：隔离盾配额（最多 3 盾）、源头封堵、解隔恢复原状态、预防性对策不计健康度恢复 |
| **03 / 界面视觉** | **15** | PICO OS 6 玻璃拟态三窗空间交互 + **VisionOS 极简暗色磨砂光环底座** + **7 套专业 3D 美术师雕刻 PBR `.glb` 硬件精模** + **黑客无人机 1.3x 红色化身（含红点光与新手“黑客”标）** + **双轨道力场隔离盾 + 拦截回弹/青色粒子/飘字/失守左右抖动/S 级光环脉冲** + **焦点选择性双语防溢出胶囊铭牌** |
| **04 / 交互体验** | **15** | **严格满足“多窗口是基本要求”**：中央 3D Volumetric 主舞台 + 左侧 V4.1 控制台 + 右侧「**哨兵助手 · 攻防解说**」（基于 ATT&CK 剧本的规则研判引擎，非大模型推理）+ **外侧翼无遮挡 3D 附着浮标（`🛡 隔离盾` / `🔓 解隔` / `⚡ 处置`）** + **PICO 原生 `ObjectAudioComponent` 3D HRTF 空间方位音效** + 手势拖拽旋转与双指捏合缩放 |
| **05 / 完成度与开源加分** | **10** | 完整闭环可用（`versionCode = 6 / versionName = "4.1"`）、**21/21 单元测试** 与 PICO 6.3.0 模拟器 4 关全流程、换路反击与排行榜持久化零崩溃实测通过；规范署名 CC-BY / CC0 开源资产（[THIRD_PARTY_ASSETS.md](THIRD_PARTY_ASSETS.md)）并开源空间引擎核心 |
| **06 / 路演表现** | **10** | 内置 **🎬 一键路演模式**（引擎 `autopilotStep()`）：推荐加固 -> 预判布防 -> 双轨力场拦截 -> S 级结案与复盘展示，4 个关卡各 7–8 步约 20 秒，完美适配 3 分钟一镜到底现场路演 |

---

## 2. V4.1 核心空间交互、可玩性与科普升级
- **黑客无人机空间化身与打击反馈（P0 原生补间动画）**：每个场景入口节点上方悬停红色点亮的黑客无人机（复用 `cyber_drone.glb` 1.3x，无碰撞避免遮挡点选，新手模式下显示红色“黑客”铭牌）；推进时无人机沿攻击链平滑飞向目标，被拦截时撞盾弹回源节点、盾牌回弹放大并爆发青色粒子与「拦截！+150 / 连击 ×N！」飘字；设备失守则触发左右抖动；S 级结案时底座光环脉冲并播放 `VAULT_SEAL` 音效，无人机随后飞离舞台。全部动画均通过 PICO 原生 `TweenAnimation` / `AnimationResource.sequence` 执行，客户端零逐帧变换写入。
- **积分、连击与本地前 5 名排行榜**：结案按 `finalHealth×10 + proactiveInterceptions×150 + maxCombo×100 - shieldsPlaced×40` 计分（下限 0），用盾越准越省分越高；推进时达到 2 连击即在左控台顶栏亮起琥珀色 `连击 ×N` 徽章；结案显示新纪录标记与每关 Top-5 排行榜（仅手动闯关入榜，一键路演仅显示「路演参考分」不入榜）。
- **换路反击机制（P1）**：第 1 关「家庭网络保卫战」（S2 路由器→客厅智能电视、S4 门锁→孩子电脑）与第 3 关「公司内网攻防战」（S3 身份系统→运维跳板机）加入备用攻击路径；下一跳预警卡提前提示潜在备用目标并支持补防，主路被挡后黑客同一步内立刻改走备用路线，双重设防可全部拦下并累计连击。
- **5 步交互式新手引导与进度持久化（`ProgressRepository`）**：首次启动默认进入第 1 关「家庭网络保卫战」并弹出新手引导卡，随玩家真实操作（推演第 1 步、点击「🛡 预判隔离」、开启专家/新手提示对照等）自动推进 5 步；通关后通过 `SharedPreferences` 持久化保存各关最佳星级（★/★★/★★★）、最高得分与前 5 名排行榜、通关小测验状态与引导完成标记，回到桌面或冷重启后完整保留。
- **新手科普 ↔ 专家攻防双模式无缝切换**：左侧控制台与右侧「**哨兵助手 · 攻防解说**」（**基于 ATT&CK 剧本的规则研判引擎**）支持一键切换「🎓 专家模式：关 / 开」，同步切换 3D 节点胶囊铭牌（新手显示「智能门锁 · 安全 / 告警 / 被入侵 / 已隔离」，专家显示端口 `SSH:22` / `LLM:8080`）、外侧 3D 浮标按钮文案、下一跳预警卡片（大白话危害说明 vs MITRE ATT&CK 编号）以及取证/防骗小贴士。
- **S/A/B/C 结案战报 + 5 步复盘时间线 + 科普小测验**：每一关演练结束后立即生成星级战报，逐条回顾 5 个攻防回合的“拦住了 / 失守”结果与可落地的现实安全小贴士（如修改出厂默认密码、开启双重验证、重要照片按 3-2-1 原则备份），并附带 1 道情境选择题与解析，支持一键「下一关 ▶」连续闯关。
- **艺术家 PBR `.glb` 多材质硬件树体系（`Entity.load + ModelFormat.GLTF`）**：精选 Poly.pizza 7 套 CC-BY / CC0 专业 3D 硬件精模并做中心归一化（`CyberPrismNormRoot`）与贴图轻量化，同时映射家用摄像头、智能电视、手机与硬盘节点；配合 **三点影棚级定向光阵** 完整保留真实金属拉丝与表面纹理；署名详见 [THIRD_PARTY_ASSETS.md](THIRD_PARTY_ASSETS.md)。
- **VisionOS 极简光环底座、双轨道力场盾与原生补间动画**：`TweenAnimation` + `Entity.playAnimation` 驱动主机转台、双轨力场盾反旋、红蓝光点沿拓扑边飞行与受攻击脉冲，客户端零逐帧 Transform 写入；配合 **原生 3D HRTF 空间音频（`ObjectAudioComponent`）** 实时从被攻击设备方向发声。
- **🎬 一键路演自动驾驶（`CyberPrismEngine.autopilotStep()`）与防刷分规则**：限制同时最多 3 盾，支持源头封堵与解隔还原状态，4 个关卡一键路演均以 S 级结案。

---

## 3. V4.1 实机级空间渲染图库（PICO Emulator 6.3.0 实测，共 7 张）

| 第 1 关·家庭网络保卫战：三窗空间全景 | 家庭关 3D 近景：黑客无人机悬停与双轨力场盾 |
| :---: | :---: |
| ![家庭关三窗全景](docs/screenshots/01_home_panorama.jpg) | ![黑客无人机与力场盾近景](docs/screenshots/02_home_closeup.jpg) |

| 5 步交互式新手引导（第 3 步高亮教学） | 结案战报 · 得分新纪录 · 排行榜与小测验 |
| :---: | :---: |
| ![新手引导第3步](docs/screenshots/03_tutorial_step3.jpg) | ![结案得分排行榜与小测验](docs/screenshots/04_closing_quiz.jpg) |

| 新手大白话模式 vs 专家 ATT&CK 模式对比 | 第 2 关：AI 智能体防“洗脑” 空间推演近景 |
| :---: | :---: |
| ![新手与专家模式对比](docs/screenshots/05_novice_vs_expert.jpg) | ![AI智能体防洗脑关卡](docs/screenshots/06_ai_level.jpg) |

| 第 3 关：公司内网攻防战 空间推演近景 |
| :---: |
| ![公司内网攻防战关卡](docs/screenshots/07_enterprise_level.jpg) |

---

## 4. 本地构建、单元测试与 PICO 模拟器运行
```powershell
cd app-spatial # 若已在仓库根目录则跳过
.\gradlew.bat testDebugUnitTest assembleDebug "-Pkotlin.compiler.execution.strategy=in-process" --no-daemon

# 启动 PICO Spatial 模拟器并安装运行 V4.1（versionCode = 6, versionName = "4.1"）
pico-cli emulator start --avd CyberPrism_AVD --watch
pico-cli app install .\app\build\outputs\apk\debug\app-debug.apk
pico-cli app launch com.cyberprism.spatial
```

### 实测验证结果（2026-12-08）
- **单元测试与编译**：`.\gradlew.bat testDebugUnitTest assembleDebug "-Pkotlin.compiler.execution.strategy=in-process" --offline --no-daemon` —— `BUILD SUCCESSFUL`，**21/21 单元测试全部通过**（`CyberPrismEngineTest` 20/20 + `ExampleUnitTest` 1/1，0 跳过/失败）；`python core-engine/verify_scenarios.py` 4 关剧本（`schema_version: 3`，含 3 条换路反击路线）平衡性与一键路演 S 级推演全部通过，产出 V4.1 Debug APK。
- **V4.1 全流程与可玩性实测**：在 PICO Emulator 6.3.0（`CyberPrism_AVD`）实测确认黑客无人机沿攻击链飞行/停留在目标节点、家庭关 S2 主路被拦后换路攻向客厅智能电视、连续拦截展示 `连击 ×N` 徽章、结案得分与 `🏆 新纪录！` + 前 5 名排行榜冷重启保留、以及第 2 关一键路演展示 `路演参考分` 且不入排行榜，**0 崩溃 / 0 ANR / 0 `Native tween failed`**。
- **官方准入门槛自检（30 分钟稳定性）**：模拟器上连续 1861 秒（约 31.0 分钟）循环切换 4 关卡并运行一键路演（27 轮），进程 `pid=9390` 始终不变，**0 崩溃 / 0 ANR / 0 `Native tween failed`**，内存 `pss_kb` 稳定在 `280,973–286,690 KB`（约 274–280 MB）无增长。
- **工程结构**：
  - 中央 Volumetric 主舞台：[HomeVolume.kt](app/src/main/java/com/cyberprism/spatial/content/HomeVolume.kt) + [TopologySceneController.kt](app/src/main/java/com/cyberprism/spatial/ecs/TopologySceneController.kt)
  - 左侧 V4 控制甲板：[ControlDeckWindow.kt](app/src/main/java/com/cyberprism/spatial/content/ControlDeckWindow.kt)
  - 右侧哨兵助手诊断面板（规则引擎）：[CopilotPanelWindow.kt](app/src/main/java/com/cyberprism/spatial/content/CopilotPanelWindow.kt)
  - 推演引擎、状态库与持久化：[CyberPrismEngine.kt](app/src/main/java/com/cyberprism/spatial/engine/CyberPrismEngine.kt) + [CyberPrismStore.kt](app/src/main/java/com/cyberprism/spatial/state/CyberPrismStore.kt) + [ProgressRepository.kt](app/src/main/java/com/cyberprism/spatial/state/ProgressRepository.kt) + [scenarios.json](app/src/main/assets/scenarios.json)
  - 第三方模型署名清单：[THIRD_PARTY_ASSETS.md](THIRD_PARTY_ASSETS.md)
