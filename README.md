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
  <img src="https://img.shields.io/badge/Version-v1.3.20-blue.svg" alt="Version">
  <img src="https://img.shields.io/badge/Package-com.megacrit.sts2pad-orange.svg" alt="Package">
  <a href="https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases/tag/v1.3.20">
    <img src="https://img.shields.io/badge/Download-Release%20v1.3.20-success.svg" alt="Download">
  </a>
</p>

---

## 项目简介

本项目是一个**独立维护的平板定制新项目**（包名 `com.megacrit.sts2pad`，版本 `v1.3.20`），基于 [ModinMobileSTS/Sts2MobileLauncher](https://github.com/ModinMobileSTS/Sts2MobileLauncher) 手机原版（`com.megacrit.sts2re`，`v0.1.15`）的反编译基线，通过 **Java 扩展层 + 精准 Smali 注入** 的方式，为平板大屏重新构建了完整的工作台与后台下载体系，同时完整兼容竖屏模式。

- **横屏全面平板化 + 竖屏零回归**：游戏 / 模组 / 工坊 / 版本 / 诊断 / 更多（设置与关于）均按平板双栏大屏重构；竖屏自动切换单列底栏布局，核心能力保持同步。
- **创意工坊下载完全重构**：彻底重写手机原版「离开下载页即取消」的阻塞式逻辑，升级为**应用级后台多并发下载引擎**（`dataSync` 前台服务 + 通知栏控制 + 0ms 状态同步 + 全局跨页前置依赖确认），比原版更快、更稳、更顺手。
- **高频操作全应用直达**：左侧栏底部新增 **「▶ 启动」快捷 FAB**、**后台下载进度微件**与 **6 项导航状态红点 / 数字角标**，任意页面一键进游戏或掌握后台进度。
- **创意工坊更新管理**：下载页支持「可更新」「已屏蔽」筛选与单 MOD 屏蔽更新（卡片操作行内的图标按钮，与下载/跳转/删除同排，屏蔽态琥珀色高亮）；「一键全部更新」位于顶栏右上角图标并带可更新数量徽章；「工坊」角标与「检查更新」汇总提示均只统计当前作用域本地已安装的工坊 MOD（扣除已屏蔽）。
- **独立项目定位 & 不含游戏本体**：独立包名可与手机原版同机共存；需要用户自行导入合法拥有的 PC 版游戏数据。

> 当前版本：**`v1.3.20`**（`versionCode = 1033`）  
> 应用名：**杀戮尖塔2 HD** / Slay the Spire 2 HD  
> 包名：**`com.megacrit.sts2pad`**  
> 更新源：本仓库 GitHub Releases（内置 API 限流自动回退）

---

## 截图

| 游戏首页 · 两栏启动卡片（方案B）+ 侧栏启动按钮隐藏 | 模组管理 · 紧凑顶栏 + 一行两列卡片 |
| :---: | :---: |
| [![游戏首页](docs/images/shot-v1314-game.jpg)](docs/images/shot-v1314-game.jpg) | [![模组管理](docs/images/shot-v132-2.jpg)](docs/images/shot-v132-2.jpg) |
| **版本管理 · 43% / 57% 主从双栏** | **设置 · 画面/操作/存档/系统 均衡分栏** |
| [![版本管理](docs/images/shot-v132-3.jpg)](docs/images/shot-v132-3.jpg) | [![设置](docs/images/shot-v134-4.jpg)](docs/images/shot-v134-4.jpg) |
| **关于 · 精简卡片布局 + HD / 原版双更新检查** | **创意工坊 · 顶栏刷新 / 更新徽章 + 标签筛选 + 合集导入** |
| [![关于](docs/images/shot-v136-5.jpg)](docs/images/shot-v136-5.jpg) | [![创意工坊](docs/images/shot-v1314-workshop.jpg)](docs/images/shot-v1314-workshop.jpg) |
| **诊断 · 异常诊断/查看日志/日志助手三入口** | **更多 · 设置与关于收纳（一级导航 6 项）** |
| [![诊断](docs/images/shot-v132-8.jpg)](docs/images/shot-v132-8.jpg) | [![更多](docs/images/shot-v132-9.jpg)](docs/images/shot-v132-9.jpg) |

| **全新重构 · 工坊下载管理中心（后台多并发 / 速率 ETA / 暂停续传 / 智能筛选）** | **创意工坊详情页 · 左详情 / 右玩家评论独立双栏滚动** |
| :---: | :---: |
| [![工坊下载管理中心](docs/images/shot-v136-downloads.jpg)](docs/images/shot-v136-downloads.jpg) | [![创意工坊详情](docs/images/shot-v133-detail.jpg)](docs/images/shot-v133-detail.jpg) |

**竖屏模式 · 底部导航同样 6 项（游戏 / 模组 / 工坊 / 版本 / 诊断 / 更多）**

| 游戏首页 | 模组管理 | 版本管理 |
| :---: | :---: | :---: |
| [![竖屏游戏首页](docs/images/shot-v133-p1.jpg)](docs/images/shot-v133-p1.jpg) | [![竖屏模组管理](docs/images/shot-v133-p2.jpg)](docs/images/shot-v133-p2.jpg) | [![竖屏版本管理](docs/images/shot-v133-p3.jpg)](docs/images/shot-v133-p3.jpg) |

| 设置 | 关于 | 诊断 | 更多 |
| :---: | :---: | :---: | :---: |
| [![竖屏设置](docs/images/shot-v133-p4.jpg)](docs/images/shot-v133-p4.jpg) | [![竖屏关于](docs/images/shot-v133-p5.jpg)](docs/images/shot-v133-p5.jpg) | [![竖屏诊断](docs/images/shot-v133-p6.jpg)](docs/images/shot-v133-p6.jpg) | [![竖屏更多](docs/images/shot-v133-p7.jpg)](docs/images/shot-v133-p7.jpg) |

### 本次优化截图（v1.3.20 · 列表修复 / 任务置顶 / 批量动作直出）

| **去掉 ⋯ 菜单：全部重试、清理失败记录直接展示在批量栏** | **危险操作保留二次确认（全部取消 / 清理失败记录）** |
| :---: | :---: |
| [![批量动作直出](docs/images/shot-v1320-actions.jpg)](docs/images/shot-v1320-actions.jpg) | [![清理失败记录确认](docs/images/shot-v1320-confirm.jpg)](docs/images/shot-v1320-confirm.jpg) |

### 历史优化截图（v1.3.20 · 抽屉更新检查工具栏与启动自动检查）

| **抽屉顶部新增「上次检查：时间 + 检查更新」常驻工具栏** | **点击「检查更新」执行并 Toast 反馈结果** |
| :---: | :---: |
| [![更新检查工具栏](docs/images/shot-v1319-check.jpg)](docs/images/shot-v1319-check.jpg) | [![手动检查反馈](docs/images/shot-v1319-manual.jpg)](docs/images/shot-v1319-manual.jpg) |

### 历史优化截图（v1.3.20 · 批量动作按 Tab 分域 / 可更新信息卡 / 已下载库导航卡片）

| **待处理/暂停 Tab：仅显示当前 Tab 相关批量动作（全部重试 + ⋯），底部改为醒目的「已下载库」导航卡片** | **下载队列 Tab：无可执行批量动作时动作栏自动隐藏，空态干净** |
| :---: | :---: |
| [![待处理批量动作与底部卡片](docs/images/shot-v1317-drawer.jpg)](docs/images/shot-v1317-drawer.jpg) | [![下载队列空态](docs/images/shot-v1317-queue.jpg)](docs/images/shot-v1317-queue.jpg) |

### 历史优化截图（v1.3.20 · 抽屉避让状态栏 / 单一下载入口 / 统一角标 + 可更新区块）

| **抽屉内容避让状态栏（标题/并发/关闭按钮不再与状态栏重叠）** | **已下载页顶栏只保留一个「下载管理」入口（原一键更新图标已合并）** |
| :---: | :---: |
| [![抽屉避让状态栏](docs/images/shot-v1316-drawer.jpg)](docs/images/shot-v1316-drawer.jpg) | [![已下载页单一下载入口](docs/images/shot-v1316-library.jpg)](docs/images/shot-v1316-library.jpg) |
| **工坊顶栏统一角标（待处理数红底优先；否则 可更新+活跃任务 绿底），点开抽屉即可见对应内容** | |
| [![工坊统一角标](docs/images/shot-v1316-workshop.jpg)](docs/images/shot-v1316-workshop.jpg) | |

### 历史优化截图（v1.3.15 · 已下载页重构 + 右侧「下载管理」抽屉）

| **创意工坊 · 「下载管理」右侧抽屉（待处理/暂停 Tab）** | **下载队列 Tab · 实时进度与状态摘要** |
| :---: | :---: |
| [![下载管理抽屉](docs/images/shot-v1315-drawer.jpg)](docs/images/shot-v1315-drawer.jpg) | [![下载队列](docs/images/shot-v1315-queue.jpg)](docs/images/shot-v1315-queue.jpg) |
| **已下载库 · 精简为 已安装 / 可更新 / 已屏蔽 + 常驻搜索，顶栏新增下载管理入口（带角标）** | |
| [![已下载库](docs/images/shot-v1315-library.jpg)](docs/images/shot-v1315-library.jpg) | |

### 历史优化截图（v1.3.10 → v1.3.14）

| **游戏首页 · 启动卡片横向两栏（方案B）+ 侧栏启动按钮隐藏** | **创意工坊 · 顶栏刷新按钮 / 下载更新徽章（新图标区分）** |
| :---: | :---: |
| [![游戏首页方案B](docs/images/shot-v1314-game.jpg)](docs/images/shot-v1314-game.jpg) | [![工坊新顶栏](docs/images/shot-v1314-workshop.jpg)](docs/images/shot-v1314-workshop.jpg) |
| **工坊下拉刷新 · 筛选项 + 模组列表整体跟手位移（松开刷新）** | **工坊刷新中 · 保留旧列表 + 顶部转圈「正在刷新…」** |
| [![工坊下拉刷新](docs/images/shot-v1314-workshop-pull.jpg)](docs/images/shot-v1314-workshop-pull.jpg) | [![工坊刷新保留旧列表](docs/images/shot-v1314-workshop-refreshing.jpg)](docs/images/shot-v1314-workshop-refreshing.jpg) |
| **设置 · 从游戏页进入时侧栏同步高亮「更多」** | **返回更多 · 左侧高亮与右侧内容一致** |
| [![设置侧栏同步](docs/images/shot-v1314-settings-nav.jpg)](docs/images/shot-v1314-settings-nav.jpg) | [![更多侧栏同步](docs/images/shot-v1314-more-nav.jpg)](docs/images/shot-v1314-more-nav.jpg) |

---

## 本次优化亮点（v1.3.20）

- **修复列表覆盖头部问题**：列表改为 `clipToPadding=true` 并设置不透明背景，摘要块/批量栏显隐时显式触发头部重新布局，卡片不再向上覆盖分段 Tab、批量动作栏或可更新标题。
- **下载队列改为「任务在上，可更新 MOD 在下」**：点击某个 MOD 的「更新」后，该 MOD 立即出现在列表顶部的任务区并显示解析/下载进度，不再跑到最下方；同时当队列存在活跃/排队任务时，可更新区块默认折叠成一行「可更新的 MOD (N) ▸」，点标题可展开/折叠，全部任务完成后自动恢复展开。
- **去掉 `⋯` 菜单弹窗，批量操作直出**：下载队列 Tab 直接展示「全部暂停 / 清理已完成 (n) / 全部取消」；待处理/暂停 Tab 直接展示「全部继续 (n) / 全部重试 (n) / 清理失败记录 (n)」。主要操作使用实色 pill，清理类使用浅色文字，危险操作（全部取消、清理失败记录）使用红色警示样式并保留一次二次确认弹窗；无对应任务时按钮自动隐藏。

---

## 历史优化亮点（v1.3.20）

- **Tab 0 可正常点击**：移除了抽屉渲染时强制把用户从「待处理/暂停 (0)」弹回「下载队列」的逻辑，仅在打开抽屉时做一次智能默认选择；打开后点击任意 Tab（含数量为 0）都会正常切换并记住，0 时显示对应空态卡。
- **抽屉内新增常驻更新检查工具栏**：标题栏下方显示「上次检查：yyyy/MM/dd HH:mm」（未检查显示「尚未检查过更新」），右侧「检查更新」按钮；检查进行中按钮置灰显示「检查中…」，完成后自动更新检查时间。
- **App 启动自动后台检查更新**：新增 `TabletWorkshopAutoUpdateHelper` 统一检查入口，App 启动/回主界面时自动后台检查（默认 6 小时限频，受现有「自动检查更新」开关控制；检查中 single-flight 防重复）；检查完成后自动刷新左侧导航工坊角标、工坊顶栏角标、已打开抽屉的可更新区块，并写入上次检查时间；手动点「检查更新」无视限频立即执行并 Toast 结果（发现 N 个可更新 / 均最新 / 检查失败 / 暂无已安装 MOD）；失败或无网络静默保留上次结果。
- **兼容已下载页手动检查**：上次检查时间取持久化记录与库条目 `lastCheckedAtMs` 最大值，已下载页顶栏手动检查的结果也会同步体现在抽屉工具栏。

---

## 历史优化亮点（v1.3.20）

- **可更新区块间距优化**：「可更新的 MOD」标题行（含「全部更新」按钮）与首张卡片间距增至 12dp，卡片之间间距增至 10dp，不再紧贴挤压。
- **点击可更新 MOD 卡片跳转详情页**：点击可更新卡片（非「更新」按钮区域）会关闭下载管理抽屉并调用工坊详情接口 `tabletOpenItemById` 打开该 MOD 的详情页；右侧「更新」按钮仍保持直接加入更新队列，互不干扰。
- **批量动作栏再收紧**：「下载队列」Tab 仅在存在活跃/排队任务时显示 `⋯`（全部取消），仅有暂停任务时不再出现孤立的 `⋯` 按钮；「待处理/暂停」Tab 仅在有失败任务时显示 `⋯`（清理失败记录）。

---

## 历史优化亮点（v1.3.20）

- **可更新 MOD 与任务去重**：点击「更新」后，该 MOD 一旦产生下载任务（排队/下载中/暂停/失败/冲突等任意状态），就会从「可更新的 MOD」区块隐藏，只在对应任务 Tab 展示，不再同一 MOD 跨两处重复出现；任务被清理/移除后若仍可更新会自动回到可更新区块。角标口径同步修正：绿底数字 = 剩余可更新数 + 活跃任务数，不重复计数；失败/暂停等仍优先红底显示待处理数。
- **批量操作按 Tab 分域**：「下载队列」Tab 只提供「全部暂停」「清理已完成 (n)」及 `⋯` →「全部取消」；「待处理/暂停」Tab 只提供「全部继续 (n)」「全部重试 (n)」及 `⋯` →「清理失败记录 (n)」。`⋯` 固定在最右侧，当前 Tab 无可执行操作时整条动作栏隐藏；新增仅清理已完成 / 仅清理失败记录的内存级方法，不再互相误删另一 Tab 的任务。
- **可更新 MOD 升级为信息卡**：新增封面缩略图（加载 `previewUrl`）、标题、`#工坊ID · 远端更新时间`、`安装大小 · 分支` 次级信息与右侧「更新」按钮，与任务卡视觉统一；区块标题行保留「全部更新 (N)」。
- **底部「查看全部」改为醒目的导航卡片**：抽屉底部改为整卡可点的「已下载库」入口（文件夹图标 + 标题「已下载库」+ 副标题「已安装 N 个 MOD · 查看与管理」+ 右侧箭头，圆角卡片底色与描边 + 点击反馈），不再是容易被忽略的小字行；点击跳转已下载页面。

---

## 历史优化亮点（v1.3.20）

- **抽屉避让状态栏与手势条**：抽屉背景仍铺满全高（状态栏区域保持 `#191D26` 连续背景），标题/并发 pill/关闭按钮按系统状态栏 + 挖孔高度自动下移，底部页脚按导航栏/手势条高度留白，不再与状态栏打架；横竖屏与不同 ROM 挖孔自动适配。
- **顶栏图标去重**：已下载页移除与「下载管理」字形几乎一致的独立「一键全部更新」图标，顶栏只保留唯一的「下载管理」入口 + 云同步「检查更新」；「全部更新」动作移入抽屉内的可更新区块。
- **抽屉内新增「可更新的 MOD (N)」区块**：位于「下载队列」Tab 列表顶部，提供「全部更新 (N)」与每个 MOD 的单独「更新」按钮；无任务但有可更新 MOD 时打开抽屉直接看到可更新列表，不再出现“外面有更新数、点开空空”。
- **三处入口统一角标口径**（工坊顶栏下载入口、已下载页入口、左侧导航「工坊」）：有失败/冲突/暂停任务 → 深红底显示待处理任务数；否则有可更新 MOD 或活跃任务 → 绿底显示 `可更新数 + 活跃任务数`；均为 0 隐藏。

---

## 历史优化亮点（v1.3.15）

- **新增独立「下载管理」右侧抽屉（方案A）**：从右侧滑出覆盖式抽屉（`#191D26` 背景、左圆角 20dp、遮罩点击 / X / 标题栏右滑 / 系统返回键均可关闭；横屏宽度 `min(404dp, 40%)`、竖屏 88%），结构为「标题 + 并发设置 pill + 关闭 → 状态摘要 + 总进度 → 分段筛选（下载队列 / 待处理·暂停）→ 随上下文出现的批量动作（全部暂停 / 全部继续 / 全部重试）+「⋯」更多（清理已完成·失败 / 全部取消）→ 单列任务卡 → 底部已下载库入口」。
- **「已下载」页面减负**：去掉顶部汇总卡片与「当前没有活跃下载任务」占位行，筛选项只保留「已安装 / 可更新 / 已屏蔽」，搜索框常驻；顶栏新增下载管理图标入口（带任务数角标，有需处理任务时变红），原「一键全部更新」入口保留。
- **入口统一**：工坊顶栏下载图标与菜单中的下载入口改为直接弹出抽屉；抽屉底部「已下载库 · N 个已安装 查看全部 ›」进入已下载库页。
- **任务操作与实时联动**：抽屉内支持置顶 / 暂停 / 继续 / 重试 / 移除 / 详情 / 处理冲突 / 去模组页等操作，摘要、总进度、Tab 计数与角标实时更新；旋转重建后保持抽屉与当前 Tab；系统返回键优先关闭抽屉而不退出或切换页面。

---

## 历史优化亮点（v1.3.10 → v1.3.14）

- **游戏首页启动卡片（方案B）**：横屏启动卡片改为横向两栏——左侧版本信息与「启动游戏」按钮，右侧纵向三行迷你统计（模组 / 本地存档 / 工坊更新，带分隔线与数值同步）；下方「游戏维护」「高级工具」左右两栏并排；无游戏本体时三步引导面板嵌入左栏，卡片高度按内容自适应，消除大片空白。
- **游戏页隐藏侧栏启动按钮**：位于「游戏」页时左侧导航栏底部不再重复显示独立「启动 / 未导入」按钮（卡片内已有启动按钮）；切换到模组、工坊等其它页面时自动恢复显示。
- **工坊下拉刷新整体动画与保留旧列表（方案3）**：顶栏固定，筛选栏（标签胶囊）与模组列表整体跟手下拉位移并回弹；顶栏下方露出圆形箭头指示器（随下拉进度旋转：下拉刷新 → 松开刷新 → 正在刷新…转圈）；刷新期间快照并保留旧列表与滚动位置，直到新数据返回才整体替换，不再闪空；顶栏刷新按钮与空态「重新加载」入口复用同款动画反馈。
- **工坊刷新组合与图标区分**：顶栏新增刷新图标按钮；刷新反馈改为内容区顶部转圈 + 文案（不再使用顶部胶囊或整页下移）；列表刷新使用圆形刷新图标，已下载页「检查 MOD 更新」使用云朵同步图标，避免混淆。
- **工坊顶栏下载图标更新徽章**：工坊顶栏下载图标显示当前作用域本地已安装、未屏蔽的可更新 MOD 数量（与左侧栏「工坊」角标同口径）；无更新时回退显示进行中的下载任务数。
- **修复首页「设置」误跳诊断页**：游戏首页「高级工具 → 设置」及存档状态卡入口正确进入启动器设置页。
- **修复侧边栏选中态不同步**：从游戏页进入「设置 / 关于」时同步将左侧导航栏高亮切到「更多」，返回「更多」后左侧高亮与右侧内容保持一致。
- **竖屏模组页去除重复胶囊**：竖屏顶栏「允许加载 MOD」不再额外包裹外层胶囊，改为标签 + 开关直接平铺，避免与开关自身胶囊样式叠加。

---

## 与手机原版的核心区别

| 维度 | 手机原版（`com.megacrit.sts2re`） | **杀戮尖塔2 HD（本项目）** |
| :--- | :--- | :--- |
| 项目定位 | 面向手机小屏的单列竖屏设计，平板横屏仅简单拉伸或留白 | **专为平板大屏重构全模块横屏工作台**，同时兼容竖屏模式 |
| 导航与快捷启动 | 无全局状态提示；每次启动游戏需切回游戏首页 | 左侧栏 **6 项状态红点 / 数字角标** + 底部常驻 **「▶ 启动」FAB** 与 **后台下载进度微件** |
| 创意工坊下载 | 前台单任务且强绑定页面生命周期：退出或浏览其他 Mod 即中断，无并发与暂停续传 | **完全重构**：`dataSync` 后台引擎、`1~5` 并发、通知栏控制、实时速率/ETA、暂停/续传/置顶、0ms 状态同步及**全局跨页前置弹窗** |
| 包名 / 版本 / 更新 | `com.megacrit.sts2re`（`v0.1.15`） | `com.megacrit.sts2pad`（**`v1.3.20`** / `versionCode=1033`），内置 **API → Atom → latest** 三级容错直装更新 |
| 扩展能力 | 基础启动、本地 MOD 启禁 | 新增**标签筛选 / 合集批量下载 / 评论区 / 多图画廊**、**Mod 分享口令与二分排障**、**局内快捷键条**、**崩溃归因与安全模式**、**AI 日志助手**、**存档锁定** |

---

## 全功能清单

### 一、平板专属重构页面（横屏重构 + 竖屏兼容）

1. **全局侧边栏（左侧 Rail）**：固定 **游戏 / 模组 / 工坊 / 版本 / 诊断 / 更多** 六项入口；实时显示各模块**状态红点与工坊下载数字角标**；底部常驻 **后台下载进度微件** 与 **「▶ 启动」快捷 FAB**（未导入本体时呈禁用态；位于「游戏」页时自动隐藏以避免与卡片内启动按钮重复，其余页面显示）。
2. **游戏首页**：横屏新版两栏启动卡片（方案B）——左侧版本信息与启动按钮（未导入本体时嵌入三步引导 + 选择压缩包），右侧纵向三行迷你统计（模组 / 本地存档 / 工坊更新）；下方「游戏维护」「高级工具」左右两栏并排，整页紧凑一屏可视。
3. **模组管理**：双层紧凑顶栏（标题 + 内嵌搜索 + 胶囊型「允许加载 MOD」总开关），7 个操作按钮分区等距排布；正文为一行两列等宽卡片网格，长简介独立弹窗阅读；竖屏顶栏去除重复胶囊，标签与开关直接平铺。
4. **创意工坊 & 全新下载管理中心**：一级导航直达，横屏双列卡片；列表支持顶栏刷新按钮与筛选栏 + 模组列表整体下拉刷新动画（刷新中保留旧列表，空态居中「重新加载」）；顶栏下载图标带可更新数徽章；列表刷新与已下载页「检查 MOD 更新」使用不同图标；详情页**左介绍 / 右玩家评论**独立双栏滚动 + 多图画廊；独立重构的**下载管理中心**默认双列展示队列、速率与批量控制，并在有活跃任务时智能切换「下载队列」。
5. **版本管理**：等高 `43% / 57%` 主从双栏卡片，左侧版本清单与右侧常驻操作面板独立滚动，顶部标签整行等宽，底部操作按钮紧凑均分。
6. **诊断与更多**：**诊断**提升为一级入口（异常诊断 / 安全模式 / 日志分析三合一）；**更多**收纳「设置」与「关于」（关于页精简为单行摘要卡），支持顶部返航与系统返回键。

### 二、相对手机原版新增与强化能力

1. **完全重构的全局后台创意工坊下载引擎（比原版全面升级）**：彻底推翻手机原版绑定页面的脆弱实现，将下载与导入调度下沉至应用级 `TabletWorkshopDownloadManager` + `TabletWorkshopDownloadService`（`dataSync` 前台服务 + 通知栏控制）：
   - **永不因切换页面中断**：点击下载后可随意返回游戏页、浏览其他 Mod 详情或查看版本，后台持续高速下载并自动导入；
   - **0ms 状态同步 + 智能页签**：队列变更瞬时刷新左侧栏角标、工坊卡片进度环与下载中心；打开下载中心时依据当前任务智能默认展示「下载队列」或「已安装库」；
   - **全能队列控制**：支持 `1~5` 并发数随时切换（默认 `3`）、实时速率与 ETA 估算、单条与批量暂停/继续/重试/置顶/取消、本地库检索与更新检查；
   - **全局跨页前置/分支弹窗**：无论停留在游戏、模组、诊断还是工坊页面，遇到「缺少前置 Mod」或「多版本分支」均会先弹窗由玩家决定「仅下载当前 / 一并下载前置」，杜绝后台静默擅自加塞。
2. **Steam 创意工坊标签筛选与合集批量下载**：列表顶部支持横向标签分类筛选（`全部 / 角色 / 卡牌 / 遗物 / 界面 / 便捷 / 皮肤`）与搜索历史记忆；支持输入 Steam 合集链接或 ID 一键解析全部条目，全选/反选后批量入队后台下载。
3. **工坊详情评论区、多图画廊与前置状态联动**：解析首屏评论、头像与作者徽章并支持分页加载和长评折叠；支持多图截图横滑预览；前置依赖列表实时标注「已安装 / 队列中 / 未安装」，点击可在应用内直达对应依赖详情。
4. **Mod 方案分享口令 & 冲突二分法排障助手**：一键导出/导入 `STS2MODS:` 分享口令并自动比对缺失；自动保留前置库、按 `log₂N` 轮对半启禁内容 Mod 快速定位闪退元凶，支持随时恢复原列表。
5. **局内自定义浮动快捷键条**：游戏内可拖拽、可收起、可调透明度的快捷按键条（默认 `Space / E / D / X / M / Esc`，最多 6 颗），直接向 Godot 发送物理 `KeyEvent`。
6. **启动崩溃智能归因 & 一键安全模式**：检测异常退出后扫描末尾运行日志与高频 `modId`，列出疑似 Mod 并支持备份当前方案后仅留前置库安全启动、一键还原以及启动前自动快照回滚。
7. **日志助手（AI 分析）**：将运行日志交给自配 OpenAI 兼容模型分析；配置弹窗支持自动拉取 `/models` 列表并回填 Model ID，遇到 HTTP 错误或 429/TPM 配额耗尽会直接透出服务端信息与处理建议。
8. **本地存档快照备注 & 锁定防清理**：创建快照时可自定义备注（如 `A20 碎心前`）并 `📌` 锁定，显示数量与占用体积，自动轮转或一键清理时自动跳过已锁定快照。
9. **真·沉浸式状态栏与无感横竖屏切换**：结合真实 `WindowInsets` 适配全页面顶部安全区，横屏侧边导航栏背景通顶至状态栏后方；创意工坊声明 `configChanges`，横竖屏旋转复用已加载的列表、详情、评论数据与滚动位置，免重新转圈。
10. **三级容错更新检查与应用内直装**：About 页精简为「Wsdx233 原版作者」「HD 版更新」与「原版启动器更新」核心卡片，内置 `GitHub API → releases.atom → releases/latest` 三级限流回退；支持弹窗内直接下载 APK 并引导安装权限完成升级。

> 历次版本变更记录与问题修复详情请参阅 [CHANGELOG.md](CHANGELOG.md)。

---

## 下载与安装

### 下载

- **最新版本**：[Releases · v1.3.20](https://github.com/yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD/releases/tag/v1.3.20)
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
python -u apply_v15_tablet_hd.py --mode coexist --version-name 1.3.7 --version-code 1020

# 正式覆盖版（com.megacrit.sts2pad，与手机原版隔离）
python -u apply_v15_tablet_hd.py --mode overwrite --version-name 1.3.7 --version-code 1020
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
