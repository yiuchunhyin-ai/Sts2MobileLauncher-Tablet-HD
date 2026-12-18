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
  <img src="https://img.shields.io/badge/Version-v1.3.6-blue.svg" alt="Version">
  <img src="https://img.shields.io/badge/Package-com.megacrit.sts2pad-orange.svg" alt="Package">
  <a href="https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases/tag/v1.3.6">
    <img src="https://img.shields.io/badge/Download-Release%20v1.3.6-success.svg" alt="Download">
  </a>
</p>

---

## 项目简介

本项目是一个**独立维护的平板定制新项目**（包名 `com.megacrit.sts2pad`，版本 `v1.3.6`），基于 [ModinMobileSTS/Sts2MobileLauncher](https://github.com/ModinMobileSTS/Sts2MobileLauncher) 手机原版（`com.megacrit.sts2re`，`v0.1.15`）的反编译基线，通过 **Java 扩展层 + 精准 Smali 注入** 的方式，为平板横屏重新构建了完整的启动器工作台，同时完整保留竖屏使用体验。

- **横屏全面平板化**：游戏 / 模组 / 工坊 / 版本 / 诊断 / 更多（设置与关于）均按平板大屏重新排布，不再是将手机单列布局简单拉伸。
- **竖屏零回归**：平板双栏与宽屏网格仅在 `ExtraSettingsUi.isWideLayout(context)` 命中时启用；竖屏继续沿用单列导航与布局，同步兼容后台下载等核心能力。
- **独立项目定位**：采用独立包名与手机原版同机共存，直接以手机原版为能力对比基准；本仓库同时托管全部扩展源码、构建脚本与升级指南。
- **不包含游戏本体**：需要用户自行导入合法拥有的 PC 版游戏数据，仓库不分发任何商业游戏资源。

> 当前版本：**`v1.3.6`**（`versionCode = 1019`）  
> 应用名：**杀戮尖塔2 HD** / Slay the Spire 2 HD  
> 包名：**`com.megacrit.sts2pad`**  
> 更新源：本仓库 GitHub Releases（内置 API 限流自动回退）

---

## 截图

| 游戏首页 · 平板双栏仪表盘 | 模组管理 · 紧凑顶栏 + 一行两列卡片 |
| :---: | :---: |
| [![游戏首页](docs/images/shot-v134-1.jpg)](docs/images/shot-v134-1.jpg) | [![模组管理](docs/images/shot-v132-2.jpg)](docs/images/shot-v132-2.jpg) |
| **版本管理 · 43% / 57% 主从双栏** | **设置 · 画面/操作/存档/系统 均衡分栏** |
| [![版本管理](docs/images/shot-v132-3.jpg)](docs/images/shot-v132-3.jpg) | [![设置](docs/images/shot-v134-4.jpg)](docs/images/shot-v134-4.jpg) |
| **关于 · 左作者卡 + 右侧双更新卡 + 3 列链接网格** | **创意工坊 · 标签筛选 + 合集导入** |
| [![关于](docs/images/shot-v132-5.jpg)](docs/images/shot-v132-5.jpg) | [![创意工坊](docs/images/shot-v132-6.jpg)](docs/images/shot-v132-6.jpg) |
| **诊断 · 异常诊断/查看日志/日志助手三入口** | **更多 · 设置与关于收纳（一级导航 6 项）** |
| [![诊断](docs/images/shot-v132-8.jpg)](docs/images/shot-v132-8.jpg) | [![更多](docs/images/shot-v132-9.jpg)](docs/images/shot-v132-9.jpg) |

**创意工坊详情页 · 左侧详情 / 右侧玩家评论独立双栏滚动**

[![创意工坊详情](docs/images/shot-v133-detail.jpg)](docs/images/shot-v133-detail.jpg)

**竖屏模式 · 底部导航同样 6 项（游戏 / 模组 / 工坊 / 版本 / 诊断 / 更多）**

| 游戏首页 | 模组管理 | 版本管理 |
| :---: | :---: | :---: |
| [![竖屏游戏首页](docs/images/shot-v133-p1.jpg)](docs/images/shot-v133-p1.jpg) | [![竖屏模组管理](docs/images/shot-v133-p2.jpg)](docs/images/shot-v133-p2.jpg) | [![竖屏版本管理](docs/images/shot-v133-p3.jpg)](docs/images/shot-v133-p3.jpg) |

| 设置 | 关于 | 诊断 | 更多 |
| :---: | :---: | :---: | :---: |
| [![竖屏设置](docs/images/shot-v133-p4.jpg)](docs/images/shot-v133-p4.jpg) | [![竖屏关于](docs/images/shot-v133-p5.jpg)](docs/images/shot-v133-p5.jpg) | [![竖屏诊断](docs/images/shot-v133-p6.jpg)](docs/images/shot-v133-p6.jpg) | [![竖屏更多](docs/images/shot-v133-p7.jpg)](docs/images/shot-v133-p7.jpg) |

---

## 与手机原版的核心区别

| 维度 | 手机原版（`com.megacrit.sts2re`） | **杀戮尖塔2 HD（本项目）** |
| :--- | :--- | :--- |
| 项目定位 | 面向手机小屏的单列竖屏设计，平板横屏仅简单拉伸或大面积留白 | **专为平板大屏重构全模块横屏工作台**，并完整兼容竖屏模式 |
| 包名 / 版本 | `com.megacrit.sts2re`（`v0.1.15`） | `com.megacrit.sts2pad`（**`v1.3.6`** / `versionCode=1019`） |
| 更新源 | 跟随手机原版发布节奏 | 独立维护于本仓库，内置**API → Atom → latest 重定向**三级容错与直装更新器 |
| 扩展能力 | 基础启动、本地 MOD 启禁与工坊前台单任务下载 | 新增**全局后台多线程工坊下载中心**、**工坊标签筛选 / 合集批量下载 / 评论区 / 多图画廊**、**Mod 方案分享与二分排障**、**局内浮动快捷键条**、**崩溃归因与安全模式**、**AI 日志助手**、**存档备注锁定**等 |

---

## 全功能清单

### 一、平板专属重构页面（横屏重构 + 竖屏兼容）

1. **游戏首页**：双栏仪表盘——左侧 Hero 主卡（未导入本体时展示三步引导）+ 模组/存档双列状态卡，右侧 `2×2` 横向快捷操作磁贴与维护分组，整页一屏可视。
2. **模组管理**：双层紧凑顶栏（标题 + 内嵌搜索 + 胶囊型「允许加载 MOD」总开关），7 个操作按钮分区等距排布；正文为一行两列等宽卡片网格，长简介支持独立弹窗阅读避免同行错位。
3. **创意工坊与下载中心**：一级导航直接进入，横屏卡片双列、详情页**左介绍 / 右玩家评论**独立双栏滚动、多图截图横滑画廊；内置重构后的后台下载队列管理页与详情前置依赖状态联动。
4. **版本管理**：等高 `43% / 57%` 主从双栏卡片，左侧清单、右侧常驻详情与操作面板独立滚动，顶部标签整行等宽，底部操作按钮紧凑单行均分。
5. **诊断（一级入口）**：集中「运行异常诊断 & 安全模式」「查看日志」「日志助手（AI）」三大入口，日志扫描自动分段裁剪大文件响应迅速。
6. **更多（设置 / 关于收拢页）**：一级导航精简固定为 **游戏 / 模组 / 工坊 / 版本 / 诊断 / 更多** 六项（横屏侧边栏 + 竖屏底栏同步），支持 6 项图标实时状态红点/数字角标；横屏左侧栏底部常驻 **「▶ 启动」快捷 FAB**，任意页面一键进游戏；设置与关于支持顶部入口与系统返回键直接回退。

### 二、相对手机原版新增与强化能力

1. **全局后台创意工坊下载引擎（v1.3.5 重构升级）**：下载与导入队列从工坊页面解耦为应用级后台调度器，搭配 `dataSync` 前台服务与通知栏进度控制；离开工坊或浏览游戏/模组页不再中断任务，支持 `1~5` 并发数调节（默认 `3`）、实时速率与 ETA 显示、暂停/恢复/重试/置顶、智能过滤与已安装检索、冲突挂起手选、左侧栏底部实时进度微件，以及**跨全应用任意页面的缺失前置/分支确认弹窗**。
2. **Steam 创意工坊标签筛选与合集批量下载**：列表顶部支持横向标签分类筛选（`全部 / 角色 / 卡牌 / 遗物 / 界面 / 便捷 / 皮肤`）与搜索历史记忆；支持输入 Steam 合集链接或 ID 一键解析全部条目，全选/反选后批量入队后台下载。
3. **工坊详情评论区、多图画廊与前置状态联动**：解析首屏评论、头像与作者徽章并支持分页加载和长评折叠；支持多图截图横滑预览；前置依赖列表实时标注「已安装 / 队列中 / 未安装」，点击可在应用内直达对应依赖详情。
4. **Mod 方案分享口令 & 冲突二分法排障助手**：一键导出/导入 `STS2MODS:` 分享口令并自动比对缺失；自动保留前置库、按 `log₂N` 轮对半启禁内容 Mod 快速定位闪退元凶，支持随时恢复原列表。
5. **局内自定义浮动快捷键条**：游戏内可拖拽、可收起、可调透明度的快捷按键条（默认 `Space / E / D / X / M / Esc`，最多 6 颗），直接向 Godot 发送物理 `KeyEvent`。
6. **启动崩溃智能归因 & 一键安全模式**：检测异常退出后扫描末尾运行日志与高频 `modId`，列出疑似 Mod 并支持备份当前方案后仅留前置库安全启动、一键还原以及启动前自动快照回滚。
7. **日志助手（AI 分析）**：将运行日志交给自配 OpenAI 兼容模型分析；配置弹窗支持自动拉取 `/models` 列表并回填 Model ID，遇到 HTTP 错误或 429/TPM 配额耗尽会直接透出服务端信息与处理建议。
8. **本地存档快照备注 & 锁定防清理**：创建快照时可自定义备注（如 `A20 碎心前`）并 `📌` 锁定，显示数量与占用体积，自动轮转或一键清理时自动跳过已锁定快照。
9. **真·沉浸式状态栏与无感横竖屏切换**：结合真实 `WindowInsets` 适配全页面顶部安全区，横屏侧边导航栏背景通顶至状态栏后方；创意工坊声明 `configChanges`，横竖屏旋转复用已加载的列表、详情、评论数据与滚动位置，免重新转圈。
10. **三级容错更新检查与应用内直装**：About 页拆分为「HD 版更新」与「原版启动器更新」双卡，内置 `GitHub API → releases.atom → releases/latest` 三级限流回退；支持弹窗内直接下载 APK 并引导安装权限完成升级。

> 历次版本变更记录与问题修复详情请参阅 [CHANGELOG.md](CHANGELOG.md)。

---

## 下载与安装

### 下载

- **最新版本**：[Releases · v1.3.6](https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases/tag/v1.3.6)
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

「关于」页现在有两个更新检查入口：

- **HD 版更新**：检查本改造版（`yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD`）的 GitHub Releases；
- **原版启动器更新**：检查手机原版（`ModinMobileSTS/Sts2MobileLauncher`）的 Releases，并与当前基线 `v0.1.15` 比较。

两者都使用同一套三级容错：

1. 优先请求 GitHub REST API（`/releases?per_page=20`）；
2. 若匿名 API 触发 **403 rate limit**、429 或网络异常，自动回退到 `releases.atom` 订阅源；
3. 若 Atom 也不可用，再回退到 `releases/latest` 的重定向地址读取最新 tag；
4. 三级通道全部失败时才会提示「检查更新失败」，并给出具体原因。

因此，即使共享出口 IP 被 GitHub 限流，正常网络下仍可完成更新检查。你也可以直接打开 [HD 版 Release 页面](https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases) 或 [原版 Release 页面](https://github.com/ModinMobileSTS/Sts2MobileLauncher/releases) 手动下载。

---

## 从源码构建

本项目不是重新编译上游 Java 工程，而是对反编译后的 HD 基线 APK 做 **Java 扩展类编译 → DEX → Smali 注入 → 重打包签名**。

### 1. 环境要求

- Windows（当前构建脚本以 PowerShell / Windows 路径为基准）
- JDK 17+（`javac`、`java`）
- Android SDK Platform 35（`android.jar`）与 Build-Tools 35（`d8.bat`）
- Python 3
- [apktool](https://apktool.org/)（`apktool.jar`）
- [uber-apk-signer](https://github.com/patrickfav/uber-apk-signer)（`uber-apk-signer-1.3.0.jar`）

### 2. 准备反编译基线

将上游 APK 解包到脚本约定的目录（默认 `apk_unpacked_v15`），并确保存在原始备份目录 `apk_unpacked_v15_orig`。脚本会自动从中恢复干净基线，避免重复构建污染。

### 3. 一键构建

```powershell
# 共存预览版（com.megacrit.sts2tab，可与原版/正式版同时安装）
python -u apply_v15_tablet_hd.py --mode coexist --version-name 1.3.6 --version-code 1019

# 正式覆盖版（com.megacrit.sts2pad，与手机原版隔离）
python -u apply_v15_tablet_hd.py --mode overwrite --version-name 1.3.6 --version-code 1019
```

构建流程会自动完成：Java 编译 → `d8` → Smali 反汇编 → Smali 补丁注入 → 包名/应用名/版本替换 → `apktool b` 重打包 → `uber-apk-signer` 签名校验，最终输出到桌面。

### 4. 后续跟进上游原版升级

当手机原版发布新版本时，以本仓库最新代码为基础，通过 `--base-dir` 指向新版解包目录即可迁入全部平板特性：

```powershell
python -u apply_v15_tablet_hd.py --mode overwrite --base-dir <新版解包目录> --version-name <新版本号> --version-code <递增整数>
```

详细流程见 [UPGRADE_GUIDE.md](UPGRADE_GUIDE.md)。

### 目录结构

```text
├─ src/com/godot/game/        # 平板布局与增强功能 Java 源码
├─ stubs/                     # javac 编译期宿主类桩
├─ tools/DexToSmali.java      # DEX → Smali 编译辅助工具
├─ tests/run_parser_test.py   # 解析 / 分享码 / 二分排障 / 崩溃归因 / 快照 / 下载队列单测
├─ docs/images/               # README 截图与图标
├─ apply_v15_tablet_hd.py     # 一键编译、注入、重打包、签名主脚本
├─ CHANGELOG.md               # 版本变更记录
└─ UPGRADE_GUIDE.md           # 上游原版升级指南
```

---

## 常见问题（FAQ）

**Q：工坊下载时返回游戏页或模组页会中断吗？**  
A：不会。v1.3.5 起工坊下载与导入由全局后台管理器和 Android 前台服务驱动，点击下载即刻进入队列并在通知栏和左侧导航栏底部微件实时同步；即使中途切到游戏页或模组页也会继续下载，缺少前置 Mod 时还会在当前所在前台页面弹窗向你确认。

**Q：检查更新仍然失败怎么办？**  
A：先确认网络可访问 `github.com`。v1.0 起已内置三级回退；若仍失败，可直接前往 [Releases](https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases) 手动下载。GitHub 匿名 API 对同一出口 IP 有每小时 60 次的限制，回退通道不受该限制。

**Q：可以和手机原版同时安装吗？**  
A：可以。本项目包名为 `com.megacrit.sts2pad`，手机原版为 `com.megacrit.sts2re`，两者互不覆盖。

**Q：竖屏布局被改了吗？**  
A：没有。所有平板布局仅在横屏宽屏条件命中时启用，竖屏继续使用原版布局；同步兼容后台下载等核心能力。

**Q：为什么安装时提示签名冲突？**  
A：同包名旧版本若使用不同签名密钥，Android 不允许直接覆盖。请先备份存档并卸载旧包，再安装本版本；后续同签名版本可无缝升级。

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

本项目的实现离不开开源社区的探索，特别感谢：

- **[ModinMobileSTS/Sts2MobileLauncher](https://github.com/ModinMobileSTS/Sts2MobileLauncher)**：手机原版启动器，本项目的反编译基线与能力对照基准。
- **[StS2-Launcher_Mod_Manager](https://github.com/iunius612/StS2-Launcher_Mod_Manager)**：Godot/Mono 运行时拆分、兼容补丁加载顺序与构建脚本设计参考。
- **[SlayTheAmethystModded](https://github.com/ModinMobileSTS/SlayTheAmethystModded)**：STS1 移动端启动器，Steam 协议 / SteamPipe 下载 / Steam Cloud 存档的逆向集成参考。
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
