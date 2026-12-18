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
  <img src="https://img.shields.io/badge/Version-v1.3.4-blue.svg" alt="Version">
  <img src="https://img.shields.io/badge/Package-com.megacrit.sts2pad-orange.svg" alt="Package">
  <a href="https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases/tag/v1.3.4">
    <img src="https://img.shields.io/badge/Download-Release%20v1.3.4-success.svg" alt="Download">
  </a>
</p>

---

## 项目简介

本项目是一个**独立维护的平板定制新项目**（包名 `com.megacrit.sts2pad`，版本 `v1.3.4`），基于 [ModinMobileSTS/Sts2MobileLauncher](https://github.com/ModinMobileSTS/Sts2MobileLauncher) 手机原版（`com.megacrit.sts2re`，`v0.1.15`）的反编译基线，通过 **Java 扩展层 + 精准 Smali 注入** 的方式，为平板横屏重新构建了完整的启动器工作台，同时完整保留并同步修复竖屏模式。

- **横屏全面平板化**：游戏 / 模组 / 版本 / 设置 / 关于 / 创意工坊均按平板重新排布，不再是把手机单列布局简单拉伸到 1180dp。
- **竖屏零回归**：所有平板布局仅在 `ExtraSettingsUi.isWideLayout(context)` 命中时启用；竖屏继续走原版代码路径，并同步了开关样式与 BBCode 清理等修复。
- **独立项目定位**：不依附于原版 HD 版本，直接以手机原版为能力对比基准；本仓库同时托管全部扩展源码、构建脚本与升级指南。
- **不包含游戏本体**：需要用户自行导入合法拥有的 PC 版游戏数据，仓库不分发任何商业游戏资源。

> 当前版本：**`v1.3.4`**（`versionCode = 1017`）  
> 应用名：**杀戮尖塔2 HD** / Slay the Spire 2 HD  
> 包名：**`com.megacrit.sts2pad`**  
> 更新源：本仓库 GitHub Releases（内置 API 限流自动回退）

---

## 截图

| 游戏首页 · 平板双栏仪表盘 | 模组管理 · 紧凑顶栏 + 一行两列卡片 |
| :---: | :---: |
| [![游戏首页](docs/images/shot-v132-1.jpg)](docs/images/shot-v132-1.jpg) | [![模组管理](docs/images/shot-v132-2.jpg)](docs/images/shot-v132-2.jpg) |
| **版本管理 · 43% / 57% 主从双栏** | **设置 · 画面/操作/存档/系统 均衡分栏** |
| [![版本管理](docs/images/shot-v132-3.jpg)](docs/images/shot-v132-3.jpg) | [![设置](docs/images/shot-v132-4.jpg)](docs/images/shot-v132-4.jpg) |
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
| 项目定位 | 面向手机小屏的单列竖屏设计，平板横屏仅简单拉伸或大面积留白 | **专为平板大屏重构全模块横屏工作台**，并完整保留与同步修复竖屏模式 |
| 包名 / 版本 | `com.megacrit.sts2re`（`v0.1.15`） | `com.megacrit.sts2pad`（**`v1.3.4`** / `versionCode=1017`） |
| 更新源 | 跟随手机原版发布节奏 | 独立维护于本仓库，内置**API → Atom → latest 重定向**三级容错更新检查 |
| 扩展能力 | 基础启动、本地 MOD 启禁与工坊单条目浏览 | 新增**工坊标签筛选 / 合集批量下载 / 评论区 / 多图画廊**、**Mod 方案分享与二分排障**、**局内浮动快捷键条**、**崩溃归因与安全模式**、**存档备注锁定**等 |

---

## 全功能清单

### 一、专为平板重构的核心页面（横屏重构 + 竖屏同步）

1. **游戏首页**：双栏仪表盘——左侧 Hero 主卡 + 模组/存档双列状态卡，右侧 `2×2` 横向快捷操作磁贴与维护/进阶分组，整页一屏可视。
2. **模组管理**：双层紧凑顶栏（标题 + 内嵌搜索 + 胶囊型「允许加载 MOD」总开关），7 个操作按钮等距排布并带分区竖分隔线；正文为一行两列等宽卡片网格（v1.0.3 起，卡片空间更充足），多选底栏居中限宽；竖屏同步胶囊开关样式。
3. **版本管理**：等高 `43% / 57%` 主从双栏卡片，左侧清单、右侧常驻详情与操作面板，两栏各自独立滚动，底部操作按钮水平均分。
4. **设置**：画面 / 操作等高双栏；存档改为三段对称结构；系统双列 `8/7` 均分 + 全宽双列局域网联机面板 + 单行日志栏，消除长短错落与半屏留白。
5. **关于**：顶部两列（左侧作者卡 + 右侧「HD 版更新 / 原版启动器更新」上下两张卡）+ 官方/友情链接 3 列均分网格，文案行数统一收敛，避免文字竖排挤压与孤儿全宽卡片。
6. **诊断（v1.3.0 新增一级入口）**：集中「运行异常诊断 & 安全模式」「查看日志」「日志助手（AI）」三个入口，原游戏页/设置页的分散入口收拢到一处。
7. **更多（v1.3.0）**：设置与关于收进「更多」页两张卡片，一级导航固定为 **游戏 / 模组 / 工坊 / 版本 / 诊断 / 更多** 六项，横屏左侧栏与竖屏底部导航同步。

### 二、相对手机原版「新增的功能」

1. **Steam 创意工坊标签分类筛选**：列表顶部横向标签栏（`全部 / 角色 / 卡牌 / 遗物 / 界面 / 便捷 / 皮肤`），匿名与已登录 Steam 账号均可用。
2. **Steam 合集一键解析与批量下载**：输入合集链接或数字 ID，自动解析合集内全部 MOD，支持全选/反选后批量加入后台下载队列。
3. **创意工坊详情页玩家评论区**：首屏解析评论、头像、作者徽章与总数，支持分页「加载更多」与 6 行长评论折叠；横屏为**左描述 / 右评论独立滚动双栏**，竖屏评论置于页面底部。
4. **Mod 方案分享口令 & 冲突二分法排障助手**：导出/导入 `STS2MODS:` 分享口令并自动比对缺失；保留前置库、按 `log₂N` 轮对半启禁内容 Mod 定位闪退元凶，支持一键恢复原列表。
5. **局内自定义浮动快捷键条**：游戏内可拖拽、可收起、可调透明度的快捷按键条（默认 `Space / E / D / X / M / Esc`，最多 6 颗），直接向 Godot 发送物理 `KeyEvent`。
6. **启动崩溃智能归因 & 一键安全模式**：检测异常退出后扫描运行日志报错与高频 `modId`，列出疑似 Mod；支持备份当前方案后仅留前置库安全启动，并可一键还原。
7. **本地存档快照备注 & 锁定防清理**：创建快照时可填写备注（如 `A20 碎心前`）并 `📌` 锁定，自动轮转清理自动跳过锁定快照。
8. **日志助手（AI 分析）**：把运行日志交给自配模型分析；配置弹窗支持一键「获取模型列表」并回填 Model ID，HTTP 错误直接显示服务端正文，429/TPM 配额耗尽会给出明确提示与处理建议。

### 三、相对手机原版「优化与修复的内容」

1. **修复工坊嵌套 `<div>` 描述截断**：不再只显示标题，完整保留段落、列表与代码块内容。
2. **全端 BBCode 清理**：清除 `[h1]`、`[img]`、`[previewicon]`、`[hr]`、`[b]`、`[url=...]` 等标签，横/竖屏工坊列表、详情页与已安装 Mod 卡片/弹窗同步生效，并补充空描述回退。
3. **工坊横竖屏旋转状态保持与免重载**：旋转屏幕不丢失搜索词、选中标签与当前详情页，且不再重新请求网络、重新转圈（v1.0.1 起）。
4. **工坊搜索历史**：持久化最近 8 条搜索词，支持点击回填与一键清空。
5. **工坊截图多图横滑画廊**：支持左右横滑与 `‹ 上一张 / 2 / 6 / 下一张 ›` 页码切换。
6. **平板多列 Mod 网格防错位**：宽屏点击长简介「显示更多」改为弹出独立完整简介窗口，保持同行卡片等高。
7. **更新检查抗限流（v1.0 修复）**：GitHub 匿名 API 触发 403 / 429 时自动回退到 `releases.atom`，再回退到 `/releases/latest` 重定向，不再直接弹出「检查更新失败」。
8. **更新检查版本号修正 + 双卡片**：修复「已是最新版：v0.1.15」的硬编码残留，统一显示实际版本号；About 页拆成「HD 版更新」与「原版启动器更新」两张卡片，分别检查本改造版与手机原版。
9. **游戏首页空状态引导**：未检测到游戏本体时，Hero 卡片空白区域填充「三步开始游戏」引导、支持格式说明与「选择游戏压缩包」按钮，不再是一大片空白。
10. **作者说明更新**：About 页 Wsdx233 卡片改为「基于 Wsdx233 原版启动器改造更新」，明确本项目为改造版而非原版。
11. **全页面状态栏安全区适配（v1.0.1 修复）**：游戏 / 模组 / 版本 / 设置 / 关于五页头部按真实 `WindowInsets` 补齐顶部留白，不再顶到平板状态栏。
12. **版本页切换栏与关于页布局优化（v1.0.1 修复）**：版本页三个切换标签整行等宽铺满，不再挤在右上角；关于页顶部改为「左作者卡 + 右侧上下两张更新卡」两列布局，解决文案一字一行与版本号裁切。
13. **创意工坊横竖屏切换不重载（v1.0.1 修复）**：为 `SteamWorkshopActivity` 声明 `configChanges` 并新增旋转重建助手，旋转时复用已加载的列表、详情与评论数据，并恢复列表滚动位置，列表 / 详情 / 下载 / 设置页均不再重新转圈加载。
14. **真·沉浸式状态栏（v1.0.3 重构）**：移除导航栏顶部外边距与状态栏下沿分隔线；横屏侧边导航栏背景从屏幕最顶部开始连续延伸（通顶至状态栏后方），仅通过顶部内边距（状态栏高度 + 原有 12dp）避让，导航项仍完整位于状态栏下方。状态栏图标自然浮在应用背景上，无横向切割线或突兀色带。
15. **更新弹窗内容纯文本清理（v1.0.2 修复）**：更新说明不再直接展示 Markdown / HTML 源码，兼容 GitHub API 的 Markdown 与 Atom 回退的 HTML（去掉 `#` 标题、`**`、反引号、`<h2>/<p>/<li>` 等标记，列表转为「•」）。
16. **MOD 列表改为一行两列（v1.0.3 调整）**：横屏模组卡片网格由一行三列调整为一行两列等宽卡片，MOD 名称、版本与作者信息不再被挤压截断，可读性更好。
17. **版本页「导入 / Steam / 网盘」按钮紧凑单行化（v1.0.3 修复）**：三个操作按钮改为紧凑样式（13sp、16dp 图标、6dp 横向内边距、图标间距 2dp、强制单行+省略兜底），「Steam」不再被拆成两行显示。
18. **工坊一级入口（v1.0.7）**：横屏左侧栏与竖屏底部导航新增「工坊」，点击直接打开 Steam 创意工坊；竖屏底部导航最大项数由 5 放宽到 6，6 项标签完整显示。
19. **工坊图标与入口收敛（v1.0.8）**：工坊导航图标改为 Steam 图标；移除模组页内的「创意工坊」按钮，统一从横屏左侧栏 / 竖屏底部导航「工坊」进入。
20. **安装器与更新弹窗修复（v1.0.9）**：更新弹窗恢复标准 AlertDialog 三个文字按钮（应用内下载并安装 / 打开 Release 页面 / 稍后），B 站入口移到正文链接；应用内下载完成后增加安装权限提示、重试安装与 `ACTION_INSTALL_PACKAGE` 回退，修复下载完成不弹安装界面的问题。
21. **设置与工坊页细节优化（v1.1.0）**：设置 → 操作页右侧卡片底部空白占位移除，快捷键盘条改为两列卡片下方通栏展示；工坊顶栏搜索按钮从左侧移到右侧下载/设置按钮组，横竖屏同步。
22. **卡片样式统一（v1.1.1）**：设置 → 操作页「局内自定义浮动快捷键条」与游戏页「运行异常诊断 & 安全模式启动」改为与其他功能卡片一致的标准卡片背景 + 1dp 描边，圆角统一为 14dp。
23. **日志助手模型获取与错误诊断（v1.2.0）**：配置模型服务新增「获取模型列表」，自动请求 `/models` 并选择回填 Model ID；HTTP 401/403 等错误会显示服务返回正文，不再只有状态码，便于判断是地址、Key 还是模型权限问题。
24. **诊断一级入口与「更多」页（v1.3.0）**：一级导航调整为「游戏 / 模组 / 工坊 / 版本 / 诊断 / 更多」；设置与关于收进「更多」页；「诊断」页集中提供异常诊断与安全模式、查看日志、日志助手（AI）。HTTP 429 配额耗尽会显示明确提示。
25. **启动崩溃修复（v1.3.2）**：修正「更多」页调用参数个数（VerifyError）与内部跳转 id（NoSuchFieldError），v1.3.0 / v1.3.1 无法启动的问题已解决，请升级到 v1.3.2。
26. **诊断弹窗崩溃修复（v1.3.3）**：后台日志扫描完成时若页面已跳转/旋转导致 Activity 销毁，弹窗改为自动跳过，不再出现 `BadTokenException` 闪退。
27. **设置 / 关于可回退（v1.3.4）**：两页顶部有「‹ 更多」返回入口，系统返回键也会回到「更多」页；诊断入口从游戏页移除，统一收敛到「诊断」页。
28. **诊断即时反馈与提速（v1.3.4）**：点击立即弹出「正在扫描日志…」，日志改为只读末尾 768KB × 最近 3 个文件，大日志不再久等。

---

## 下载与安装

### 下载

- **最新版本**：[Releases · v1.3.4](https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases/tag/v1.3.4)
- **安装包**：`杀戮尖塔2 HD.apk`（约 69 MB）
- **源码**：[main 分支](https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD)

### 安装要求

- Android 7.0（API 24）及以上，推荐平板或支持横屏的大屏设备
- 需要自行准备合法拥有的 PC 版《杀戮尖塔2》游戏数据（本仓库不包含任何游戏本体文件）

### 安装说明

1. 从 Release 下载最新 `杀戮尖塔2 HD.apk` 并安装。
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
# 共存预览版（com.megacrit.sts2tab，可与原版同时安装）
python -u apply_v15_tablet_hd.py --mode coexist

# 正式覆盖版（com.megacrit.sts2pad，与手机原版隔离）
python -u apply_v15_tablet_hd.py --mode overwrite --version-name 1.0.3 --version-code 1003
```

构建流程会自动完成：Java 编译 → `d8` → Smali 反汇编 → Smali 补丁注入 → 包名/应用名/版本替换 → `apktool b` 重打包 → `uber-apk-signer` 签名校验，最终输出到桌面。

### 4. 后续跟进上游原版升级

当手机原版发布新版本时，以本仓库最新代码为基础，通过 `--base-dir` 指向新版解包目录即可迁入全部平板特性：

```powershell
python -u apply_v15_tablet_hd.py --mode overwrite --base-dir <新版解包目录> --version-name <新版本号> --version-code <递增整数>
```

详细流程见 [UPGRADE_GUIDE.md](UPGRADE_GUIDE.md)。

### 目录结构

```
├─ src/com/godot/game/        # 平板布局与增强功能 Java 源码
├─ stubs/                     # javac 编译期宿主类桩
├─ tools/DexToSmali.java      # DEX → Smali 编译辅助工具
├─ tests/run_parser_test.py   # 解析 / 分享码 / 二分排障 / 崩溃归因 / 快照筛选单测
├─ docs/images/               # README 截图与图标
├─ apply_v15_tablet_hd.py     # 一键编译、注入、重打包、签名主脚本
├─ CHANGELOG.md               # 版本变更记录
└─ UPGRADE_GUIDE.md           # 上游原版升级指南
```

---

## 常见问题（FAQ）

**Q：检查更新仍然失败怎么办？**  
A：先确认网络可访问 `github.com`。v1.0 已内置三级回退；若仍失败，可直接前往 [Releases](https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases) 手动下载。GitHub 匿名 API 对同一出口 IP 有每小时 60 次的限制，回退通道不受该限制。

**Q：可以和手机原版同时安装吗？**  
A：可以。本项目包名为 `com.megacrit.sts2pad`，手机原版为 `com.megacrit.sts2re`，两者互不覆盖。

**Q：竖屏布局被改了吗？**  
A：没有。所有平板布局仅在横屏宽屏条件命中时启用，竖屏继续使用原版布局；仅同步了开关样式与 BBCode 清理等缺陷修复。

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
