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
  <img src="https://img.shields.io/badge/Version-v1.5.2-blue.svg" alt="Version">
  <img src="https://img.shields.io/badge/Package-com.megacrit.sts2pad-orange.svg" alt="Package">
  <a href="https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases/tag/v1.5.2">
    <img src="https://img.shields.io/badge/Download-Release%20v1.5.2-success.svg" alt="Download">
  </a>
</p>

---

## 项目简介

本项目是一个**独立维护的平板定制新项目**（包名 `com.megacrit.sts2pad`，版本 `v1.5.2`），基于 [ModinMobileSTS/Sts2MobileLauncher](https://github.com/ModinMobileSTS/Sts2MobileLauncher) 手机原版（`com.megacrit.sts2re`，`v0.1.15`）的反编译基线，通过 **Java 扩展层 + 精准 Smali 注入** 的方式，为平板大屏重新构建了完整的工作台与后台下载体系，同时完整兼容竖屏模式。

- **横屏全面平板化 + 竖屏零回归**：游戏 / 模组 / 工坊 / 版本 / 诊断 / 更多（设置与关于）均按平板双栏大屏重构；竖屏自动切换单列底栏布局，核心能力保持同步。
- **创意工坊无缝直达 & 工作台重构**：与主界面共享统一的左侧 `NavigationRail`、零动画直达切换、常驻筛选侧栏（浏览 / 浏览记录 / 已收藏 / 分组分类 / 排序 / 时间筛选 / 合集导入），并支持 1 列列表 / 2 列网格自由切换与详情页收藏星标。
- **后台多并发下载引擎 & 统一更新检查**：`dataSync` 前台服务 + 通知栏控制 + 0ms 状态同步 + 全局跨页前置依赖确认；全应用（模组页 / 工坊已下载页 / 下载管理抽屉 / 启动自动检查）统一收敛至单一更新检查管线，仅检查当前作用域实际安装到本地的工坊 MOD。
- **游戏启动过渡动画**：针对大量 MOD 加载时的启动黑屏问题，加入 0ms 启动遮罩动画（实时计时 + 日志尾读取 + 首帧非黑画面自动淡出）。
- **独立项目定位 & 不含游戏本体**：独立包名可与手机原版同机共存；需要用户自行导入合法拥有的 PC 版游戏数据。

- **当前版本**：`v1.5.2`
- **应用名**：**杀戮尖塔2 HD** / Slay the Spire 2 HD
- **包名**：`com.megacrit.sts2pad`
- **更新源**：本仓库 GitHub Releases（内置 API 限流自动回退）

---

## 截图

| 游戏首页（浅色 · 玄岩青）· 快捷按钮与 6 行统计卡 | 游戏首页（深色 · 玄岩青）· 零闪烁平滑切换 |
| :---: | :---: |
| [![游戏首页浅色](docs/images/shot-v150-game-light.jpg)](docs/images/shot-v150-game-light.jpg) | [![游戏首页深色](docs/images/shot-v150-game-dark.jpg)](docs/images/shot-v150-game-dark.jpg) |
| **外观设置（浅色）· 跟随系统/浅/深与 6 套配色直选** | **外观设置（深色）· 平滑交叉淡出切换** |
| [![外观设置浅色](docs/images/shot-v150-settings-appearance-light.jpg)](docs/images/shot-v150-settings-appearance-light.jpg) | [![外观设置深色](docs/images/shot-v150-settings-appearance-dark.jpg)](docs/images/shot-v150-settings-appearance-dark.jpg) |
| **设置 · 操作（快捷键条收编入右侧卡片，左右对称）** | **Steam 账号安全（单行三列操作按钮）** |
| [![设置操作](docs/images/shot-v150-settings-input.jpg)](docs/images/shot-v150-settings-input.jpg) | [![Steam账号安全](docs/images/shot-v150-steam-security.jpg)](docs/images/shot-v150-steam-security.jpg) |
| **创意工坊 · 单行「创意工坊」标题 + 常驻筛选栏** | **工坊下载管理 · 首页点击「工坊更新」直达** |
| [![创意工坊](docs/images/shot-v150-workshop.jpg)](docs/images/shot-v150-workshop.jpg) | [![工坊下载管理](docs/images/shot-v150-workshop-downloads.jpg)](docs/images/shot-v150-workshop-downloads.jpg) |
| **模组管理 · 常驻侧栏 + 封面卡片 + 检查更新** | **创意工坊详情页 · 收藏星标 + 双栏独立滚动** |
| [![模组管理](docs/images/shot-v150-mods.jpg)](docs/images/shot-v150-mods.jpg) | [![创意工坊详情](docs/images/shot-v150-workshop-detail.jpg)](docs/images/shot-v150-workshop-detail.jpg) |
| **版本管理 · 主从双栏独立滚动** | **诊断 · 异常诊断 / 查看日志 / AI 日志助手** |
| [![版本管理](docs/images/shot-v150-versions.jpg)](docs/images/shot-v150-versions.jpg) | [![诊断](docs/images/shot-v150-diagnostics.jpg)](docs/images/shot-v150-diagnostics.jpg) |

---

## 与手机原版的核心区别

| 维度 | 手机原版（`com.megacrit.sts2re`） | **杀戮尖塔2 HD（本项目）** |
| :--- | :--- | :--- |
| 项目定位 | 面向手机小屏的单列竖屏设计，平板横屏仅简单拉伸或留白 | **专为平板大屏重构全模块横屏工作台**，同时兼容竖屏模式 |
| 导航与快捷启动 | 无全局状态提示；工坊页与主页面割裂 | 全模块统一左侧 **`NavigationRail`** + **6 项状态红点 / 数字角标** + 底部常驻 **「▶ 启动」FAB** 与 **后台下载进度微件** |
| 创意工坊体验 | 抽屉式筛选、前台单任务阻塞下载 | **常驻筛选栏 + 离线浏览记录/收藏 + 1/2 列切换** + `dataSync` 多并发后台下载与统一更新检查 |
| 包名 / 版本 / 更新 | `com.megacrit.sts2re`（`v0.1.15`） | `com.megacrit.sts2pad`（**`v1.5.2`**），内置 **API → Atom → latest** 三级容错直装更新 |
| 扩展能力 | 基础启动、本地 MOD 启禁 | 新增**启动过渡动画**、**Mod 分享口令与二分排障**、**局内快捷键条**、**崩溃归因与安全模式**、**AI 日志助手**、**存档锁定** |

---

## 下载与安装

### 下载

- **最新版本**：[Releases · v1.5.2](https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases/tag/v1.5.2)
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
python -u apply_v15_tablet_hd.py --mode overwrite --version-name 1.5.2 --version-code 1502

# 共存预览版（com.megacrit.sts2tab，可与原版/正式版同时安装）
python -u apply_v15_tablet_hd.py --mode coexist --version-name 1.5.2 --version-code 1502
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
