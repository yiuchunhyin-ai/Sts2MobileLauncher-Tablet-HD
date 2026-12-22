<p align="center">
  <img src="docs/images/icon.png" width="112" alt="杀戮尖塔2 HD 图标">
</p>

<h1 align="center">杀戮尖塔2 HD</h1>

<p align="center">
  <b>Slay the Spire 2 HD Tablet</b><br>
  以手机原版启动器为能力起点、专为平板大屏重构的非官方 Android 启动器
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%207.0%2B-brightgreen.svg" alt="Platform">
  <img src="https://img.shields.io/badge/Godot-4.5%20Mono-478CBF.svg" alt="Godot">
  <img src="https://img.shields.io/badge/Version-v1.4.7-blue.svg" alt="Version">
  <img src="https://img.shields.io/badge/Package-com.megacrit.sts2pad-orange.svg" alt="Package">
  <a href="https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases/tag/v1.4.7">
    <img src="https://img.shields.io/badge/Download-Release%20v1.4.7-success.svg" alt="Download">
  </a>
</p>

---

## 项目简介

本项目是一个**独立维护的平板定制新项目**（包名 `com.megacrit.sts2pad`，版本 `v1.4.7`），基于 [ModinMobileSTS/Sts2MobileLauncher](https://github.com/ModinMobileSTS/Sts2MobileLauncher) 手机原版（`com.megacrit.sts2re`，`v0.1.15`）的反编译基线，通过 **Java 扩展层 + 精准 Smali 注入** 的方式，为平板大屏重新构建了完整的工作台与后台下载体系，同时完整兼容竖屏模式。

- **横屏全面平板化 + 竖屏零回归**：游戏 / 模组 / 工坊 / 版本 / 诊断 / 更多（设置与关于）均按平板双栏大屏重构；竖屏自动切换单列底栏布局，核心能力保持同步。
- **创意工坊无缝直达 & 工作台重构**：与主界面共享统一的左侧 `NavigationRail`、零动画直达切换、常驻筛选侧栏（浏览 / 浏览记录 / 已收藏 / 分组分类 / 排序 / 时间筛选 / 合集导入），并支持 1 列列表 / 2 列网格自由切换与详情页收藏星标。
- **后台多并发下载引擎 & 统一更新检查**：`dataSync` 前台服务 + 通知栏控制 + 0ms 状态同步 + 全局跨页前置依赖确认；全应用（模组页 / 工坊已下载页 / 下载管理抽屉 / 启动自动检查）统一收敛至单一更新检查管线，仅检查当前作用域实际安装到本地的工坊 MOD。
- **游戏启动过渡动画**：针对大量 MOD 加载时的启动黑屏问题，加入 0ms 启动遮罩动画（实时计时 + 日志尾读取 + 首帧非黑画面自动淡出）。
- **独立项目定位 & 不含游戏本体**：独立包名可与手机原版同机共存；需要用户自行导入合法拥有的 PC 版游戏数据。

> 当前版本：**`v1.4.7`**（`versionCode = 1407`）  
> 应用名：**杀戮尖塔2 HD** / Slay the Spire 2 HD  
> 包名：**`com.megacrit.sts2pad`**  
> 更新源：本仓库 GitHub Releases（内置 API 限流自动回退）

---

## 截图

| 游戏首页 · 杀戮尖塔2 HD 启动卡片与三项迷你统计 | 模组管理 · 常驻侧栏 + 封面卡片 + 检查更新 / 重新扫描 |
| :---: | :---: |
| [![游戏首页](docs/images/shot-v140-game.jpg)](docs/images/shot-v140-game.jpg) | [![模组管理](docs/images/shot-v140-mods.jpg)](docs/images/shot-v140-mods.jpg) |
| **创意工坊 · 双列网格 + 常驻侧栏 + 收藏 `★` 前缀** | **创意工坊 · 单列列表模式（顶栏一键切换）** |
| [![创意工坊双列网格](docs/images/shot-v140-workshop-grid.jpg)](docs/images/shot-v140-workshop-grid.jpg) | [![创意工坊单列列表](docs/images/shot-v140-workshop.jpg)](docs/images/shot-v140-workshop.jpg) |
| **创意工坊详情页 · 右上角收藏星标 + 双栏独立滚动** | **工坊下载管理抽屉 · 统一检查更新与已下载库入口** |
| [![创意工坊详情](docs/images/shot-v140-workshop-detail.jpg)](docs/images/shot-v140-workshop-detail.jpg) | [![工坊下载管理抽屉](docs/images/shot-v140-workshop-downloads.jpg)](docs/images/shot-v140-workshop-downloads.jpg) |
| **版本管理 · 主从双栏独立滚动** | **设置 · 预设与分栏参数面板** |
| [![版本管理](docs/images/shot-v140-versions.jpg)](docs/images/shot-v140-versions.jpg) | [![设置](docs/images/shot-v140-settings.jpg)](docs/images/shot-v140-settings.jpg) |
| **诊断 · 异常诊断 / 查看日志 / AI 日志助手** | **更多 · 设置与关于收纳（一级导航 6 项）** |
| [![诊断](docs/images/shot-v140-diagnostics.jpg)](docs/images/shot-v140-diagnostics.jpg) | [![更多](docs/images/shot-v140-more.jpg)](docs/images/shot-v140-more.jpg) |
| **关于 · 精简卡片布局 + HD / 原版双更新检查** | |
| [![关于](docs/images/shot-v140-about.jpg)](docs/images/shot-v140-about.jpg) | |

---

## v1.4.7 更新亮点

- **修复应用内下载更新时因 Activity 重建导致的闪退**：调用 `Dialog.dismiss()` 关闭下载进度弹窗时，如果设置页（`GameSettingsActivity`）已被销毁重建，窗口已从 `WindowManager` 摘除，会抛出 `IllegalArgumentException: View ... not attached to window manager`。现在关闭弹窗统一走 `dismissDialogSafely`（先判断 Activity 存活 + 捕获异常），下载进度刷新、下载完成调起安装、失败提示及安装权限弹窗均增加 `isFinishing()/isDestroyed()` 守卫，不再在已销毁页面上操作窗口。

---

## v1.4.6 更新亮点

- **修复部分设备提示「安装包没有签名文件」**：此前构建用 `uber-apk-signer` 签名，它在 `minSdk ≥ 24` 时默认只输出 v2/v3 签名、跳过 v1（JAR）签名，APK 内没有 `META-INF/MANIFEST.MF`、`.SF`、`.RSA`，导致仅检查 v1 签名文件的旧设备/第三方安装器拒绝安装。现已改为 `zipalign` + `apksigner` 显式同时签名 **v1（JAR）+ v2 + v3**，并校验三种签名方案与 `META-INF` 签名文件均存在。

---

## v1.4.5 更新亮点

- **修复模组开关崩溃（AbstractMethodError）**：`ExtraSettingsRepository.JsonMutator` 编译桩接口方法名由误写的 `apply(JSONObject)` 修正为基线 APK 的真实方法 `mutate(JSONObject)`，并同步修正 `TabletModAssistantHelper` 两处匿名实现（开启模组自动启用前置依赖 / 撤销启用），点击模组开关写入设置不再闪退。

---

## v1.4.4 更新亮点

- **已订阅 MOD 返回工坊不再自动刷新**：修复暂停时被置位的「回到前台重拉已订阅」标记，`requestFirstPage` 统一先命中本地快照；从其他页面返回时已订阅列表直接恢复内容与滚动位置，不再每次联网重拉。
- **从其他页面重新进入工坊不再自动刷新**：新增跨 Activity 的最近浏览状态快照，经「模组」页往返等导致工坊页重建时，自动恢复上次入口（含已订阅）、分类、排序与列表内容；仅手动刷新 / 下拉或从未加载过才联网。

---

## v1.4.3 更新亮点

- **创意工坊左侧「浏览」入口切换不再自动刷新**：新增本地列表快照缓存，`全部 MOD / 已订阅 / 浏览记录 / 已收藏` 与分类标签互相切换时命中快照即原地恢复列表与滚动位置，不再每次自动联网刷新；只有从未加载过的条件才首次加载；重复点击当前入口不再重复渲染；顶栏刷新按钮与下拉刷新仍会强制拉取最新数据。
- **游戏页「启动游戏」卡片改为纯色背景**：移除卡片上的渐变流光与光斑旋转动画，就绪态统一使用主题深绿纯色 + 24dp 圆角底，消除持续重绘与软件图层开销；无游戏本体时的虚线空态卡保持不变。

---

## v1.4.2 更新亮点

- **创意工坊与全 App 流畅度深度优化**：修复封面加载器 `ConnectionPool(0, 1ms)` / `HTTP_1_1` / 3 线程 / 16MB 缓存硬伤（升级为 `ConnectionPool(8, 5min)` + `HTTP/2` + 6 线程 + 32MB）；消除滑动重建下载控制区并保留回收池复用；摘要正则预编译 + `LruCache(256)`；详情客户端连接池与 TTL 读取短路；全局开启 `hardwareAccelerated`、窗口高刷请求及「实验性强制高刷（1px LTPO 保活，紧贴刷新率下方，默认关）」。
- **检查更新秒弹秒关修复**：新增 `TabletUpdateCheckCoordinator` 统一收口 HD 与原版更新检查（单飞防重、可取消进度框、显式结果对话框、`isDestroyed()` 守卫与 `5s/6s` 超时）。
- **Steam 云存档融合与游玩时间同步（横竖屏同步，默认关）**：新增独立 `TabletSteamPresenceService` 支持在线状态与游玩时间同步、顶号检测与本地时长统计；横屏融入 Hero 统计面板第 4 行，竖屏紧跟状态栏，共用统一管理弹窗。
- **模组页细节与「MOD 方案」弹窗重构（横竖屏同步）**：统一圆角卡片弹窗替换原生 `PopupMenu`（修正 `✓ 当前使用` 徽章位置）；`导入 MOD` 移至左侧栏最底部；去除标题 `★ ` 前缀并新增模组卡片右上角独立收藏星标按钮。
- **启动动画卡死实时归因诊断**：后台分析 `godot.log` 尾部 `64KB`，`≥ 45s` 无推进自动展开诊断卡片，列出停滞日志与 Top 3 可疑 MOD，支持一键「查看画面」或「返回关 MOD」。

---

## v1.4.1 更新亮点

- **模组标签推理与详情弹窗优化**：过滤兜底泛型标签「内容」，优先保留原生标签并按名称/描述/ID 推理高置信度分类标签；详情弹窗底部 5 按钮改为 `2 + 3` 双行布局，解决文字截断；「允许加载 MOD」总开关移至左侧栏底部。
- **检查更新操作闭环**：副标题新增可点击 `N 个可更新 ↑` 胶囊直达工坊下载抽屉，检查完毕弹窗引导「去工坊更新」，可更新卡片显示 `可更新` 标识。
- **工坊与启动 5 项零风险提速**：工坊列表客户端启用 `ConnectionPool(8, 5min)` + `HTTP/2` 并复用单例连接池；默认首屏 SWR 磁盘缓存进页先显后刷；详情页 5 分钟内存 TTL 缓存写入；模组页单次 IO 缓存可更新 ID；启动遮罩双帧非黑确认门。
- **启动过渡动画 v2**：移除右下角「隐藏遮罩」按钮，升级为「尖塔星门 · 符文星轨」动效（粒子场 + 符文星轨 + 极光进度条）。
- **两项问题修复**：进入诊断页或运行异常诊断后自动清除 `pending_launch` 并刷新角标（解决诊断徽章常亮）；退出重进 App 自动回到「游戏」首页。

---

## v1.4.0 更新亮点

- **模组管理页重构**：采用与全 App 统一的冷灰蓝 + 薄荷绿配色，常驻左侧筛选栏（搜索 / 状态含已收藏 / 按标签自动填充分类 / 排序支持名称·更新时间·大小与升降序 / 导入 MOD / MOD 方案），右侧两列封面卡片（修复封面加载、支持 `★` 收藏与「新」徽章、点击弹窗详情与前置自动启用、长按多选），右上角新增「检查更新」按钮并显示可更新数量。
- **创意工坊工作台升级**：
  - 与主界面共享统一的左侧 `NavigationRail` 与零动画无缝切换；
  - 宽屏常驻左侧筛选栏（Steam 账号 / 全部 MOD / 已下载 / **浏览记录** / **已收藏** / 分组**分类** / 排序 / 时间筛选 / **+ 合集导入**），修复点击原抽屉项时侧栏误平移错位的问题；
  - 新增**离线浏览记录**（最多 200 条）与**离线收藏**（详情页右上角 `☆`/`★` 切换、列表卡片金色 `★` 前缀、侧栏计数实时联动）；
  - 列表顶栏支持**单列列表 / 双列网格**一键切换并持久化记忆。
- **检查更新管线统一**：将原本并行的两套检查逻辑统一收敛至 `TabletWorkshopAutoUpdateHelper`，共享单飞锁、检查时间戳、角标口径与通知广播；请求前过滤未安装到本地的记录，消除无效请求与界面锁定。
- **游戏启动过渡动画与体验细节**：新增 `TabletBootOverlayController` 解决大量 MOD 加载黑屏等待；新增轻触觉反馈 `TabletHaptics` 与版本更新说明弹窗 `TabletWhatsNewDialog`；游戏首页标题统一为「杀戮尖塔2 HD」。

---

## 与手机原版的核心区别

| 维度 | 手机原版（`com.megacrit.sts2re`） | **杀戮尖塔2 HD（本项目）** |
| :--- | :--- | :--- |
| 项目定位 | 面向手机小屏的单列竖屏设计，平板横屏仅简单拉伸或留白 | **专为平板大屏重构全模块横屏工作台**，同时兼容竖屏模式 |
| 导航与快捷启动 | 无全局状态提示；工坊页与主页面割裂 | 全模块统一左侧 **`NavigationRail`** + **6 项状态红点 / 数字角标** + 底部常驻 **「▶ 启动」FAB** 与 **后台下载进度微件** |
| 创意工坊体验 | 抽屉式筛选、前台单任务阻塞下载 | **常驻筛选栏 + 离线浏览记录/收藏 + 1/2 列切换** + `dataSync` 多并发后台下载与统一更新检查 |
| 包名 / 版本 / 更新 | `com.megacrit.sts2re`（`v0.1.15`） | `com.megacrit.sts2pad`（**`v1.4.7`** / `versionCode=1407`），内置 **API → Atom → latest** 三级容错直装更新 |
| 扩展能力 | 基础启动、本地 MOD 启禁 | 新增**启动过渡动画**、**Mod 分享口令与二分排障**、**局内快捷键条**、**崩溃归因与安全模式**、**AI 日志助手**、**存档锁定** |

---

## 下载与安装

### 下载

- **最新版本**：[Releases · v1.4.7](https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases/tag/v1.4.7)
- **安装包**：`Slay-The-Spire-2-HD.apk`（约 69 MB）
- **源码**：[main 分支](https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD)

### 安装要求

- Android 7.0（API 24）及以上，推荐平板或支持横屏的大屏设备
- 需要自行准备合法拥有的 PC 版《杀戮尖塔2》游戏数据（本仓库不包含任何游戏本体文件）

### 安装说明

1. 从 Release 下载最新 `Slay-The-Spire-2-HD.apk` 并安装。
2. 若设备上已有同包名（`com.megacrit.sts2pad`）旧版本：
   - 使用**同一签名**构建的版本可直接覆盖升级；
   - 若旧包来自不同签名，请先备份存档并卸载旧包，再安装本版本。
3. 手机原版（`com.megacrit.sts2re`）与本项目包名不同，可**同机共存**，互不覆盖。
4. 首次启动后按引导导入游戏本体 / MOD / 存档即可。

---

## 更新检查说明

「关于」页提供两个更新检查入口：

- **HD 版更新**：检查本改造版（`yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD`）的 GitHub Releases；
- **原版启动器更新**：检查手机原版（`ModinMobileSTS/Sts2MobileLauncher`）的 Releases，并与当前基线 `v0.1.15` 比较。

两者均内置三级容错：GitHub REST API → `releases.atom` → `releases/latest` 重定向读取，避免匿名 API 限流导致检查失败。

---

## 从源码构建

本项目基于反编译后的 HD 基线 APK 做 **Java 扩展类编译 → DEX → Smali 注入 → 重打包签名**。

### 1. 环境要求

- Windows（当前构建脚本以 PowerShell / Windows 路径为基准）
- JDK 17+（`javac`、`java`）
- Android SDK Platform 35（`android.jar`）与 Build-Tools 35（`d8.bat`）
- Python 3
- [apktool](https://apktool.org/)（`apktool.jar`）
- Android SDK Build-Tools 自带的 `zipalign` 与 `apksigner`（需同时输出 v1 + v2 + v3 签名）

### 2. 一键构建

```powershell
# 正式覆盖版（com.megacrit.sts2pad，与手机原版隔离）
python -u apply_v15_tablet_hd.py --mode overwrite --version-name 1.4.7 --version-code 1407

# 共存预览版（com.megacrit.sts2tab，可与原版/正式版同时安装）
python -u apply_v15_tablet_hd.py --mode coexist --version-name 1.4.7 --version-code 1407
```

后续跟进上游原版升级详见 [UPGRADE_GUIDE.md](UPGRADE_GUIDE.md)。

### 目录结构

```text
├─ src/com/godot/game/        # 平板布局与增强功能 Java 源码
├─ stubs/                     # javac 编译期宿主类桩
├─ tools/DexToSmali.java      # DEX → Smali 编译辅助工具
├─ tests/run_parser_test.py   # 解析 / 分享码 / 二分排障 / 崩溃归因 / 快照 / 下载队列单测
├─ docs/images/               # 最新版本 README 截图与图标
├─ apply_v15_tablet_hd.py     # 一键编译、注入、重打包、签名主脚本
├─ CHANGELOG.md               # 版本变更记录
└─ UPGRADE_GUIDE.md           # 上游原版升级指南
```

---

## 常见问题（FAQ）

**Q：工坊下载时返回游戏页或模组页会中断吗？**  
A：不会。工坊下载与导入由全局后台管理器和 Android 前台服务驱动，离开工坊仍会持续下载并在左侧导航栏底部微件和通知栏实时同步；缺少前置 Mod 时会在当前前台页面弹窗确认。

**Q：检查更新失败怎么办？**  
A：确认网络可访问 `github.com`。已内置三级回退；仍失败可直接前往 [Releases](https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases) 手动下载。

**Q：可以和手机原版同时安装吗？**  
A：可以。本项目包名为 `com.megacrit.sts2pad`，手机原版为 `com.megacrit.sts2re`，两者互不覆盖。

**Q：项目包含游戏本体吗？**  
A：不包含。仓库与 APK 均不分发任何商业游戏资源，需要你自行导入合法拥有的 PC 版游戏数据。

---

## 免责声明

- **非官方项目**：本项目由玩家社区独立开发，与 Mega Crit、*Slay the Spire 2*、Godot Engine 均无关联，也不代表其观点。
- **不含游戏资源**：本仓库**不包含也不分发**任何受版权保护的游戏商业资源（包括但不限于音频、图像、PCK、核心逻辑 DLL 等）。
- **合法使用**：请遵守相关软件许可、平台规则与当地法律；你必须**合法拥有** PC 版《杀戮尖塔2》才能使用本工具在自己的设备上运行游戏。
- **禁止盗版分发**：请勿将捆绑商业游戏资源的独立 APK 用于公开传播或商业牟利。

---

## 致谢与参考

- **[ModinMobileSTS/Sts2MobileLauncher](https://github.com/ModinMobileSTS/Sts2MobileLauncher)**：手机原版启动器，本项目的反编译基线与能力对照基准。
- **[StS2-Launcher_Mod_Manager](https://github.com/iunius612/StS2-Launcher_Mod_Manager)**：Godot/Mono 运行时拆分、兼容补丁加载顺序与构建脚本设计参考。
- **[SlayTheAmethystModded](https://github.com/ModinMobileSTS/SlayTheAmethystModded)**：STS1 移动端启动器，Steam 协议 / SteamPipe 下载 / 浏览历史与启动体验参考。
- **[STS2-RitsuLib](https://github.com/BAKAOLC/STS2-RitsuLib)**、**[BaseLib-StS2](https://github.com/Alchyr/BaseLib-StS2)**：Android MOD 兼容性排查的重要测试基线库。
- **[WorkshopAndroidDownloader](https://github.com/Apricityx/WorkshopAndroidDownloader)**：创意工坊浏览、下载与更新跟踪流程参考。
- **[Godot Engine](https://github.com/godotengine/godot)**：游戏运行时与 Android 模板。
- **[Google Material Symbols](https://fonts.google.com/icons)**：启动器界面使用的官方圆角图标轮廓。

---

## 更多文档

- [CHANGELOG.md](CHANGELOG.md) — 版本变更记录
- [UPGRADE_GUIDE.md](UPGRADE_GUIDE.md) — 上游原版升级与 `--base-dir` 迁移指南
- [Releases](https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases) — 安装包与版本说明

如果本项目对你有帮助，欢迎 Star ⭐ 支持。
