import argparse
import os
import re
import shutil
import subprocess
import zipfile

SCRATCH = r'C:\Users\Administrator\.gemini\antigravity\scratch'
ORIG_UNPACKED = os.path.join(SCRATCH, 'apk_unpacked_v15')
ORIG_BACKUP = os.path.join(SCRATCH, 'apk_unpacked_v15_orig')
TARGET_BASE = os.path.join(SCRATCH, 'apk_unpacked_v15_tablet')
BUILD_ROOT = os.path.join(SCRATCH, 'tablet_hd_build')
ANDROID_JAR = r'C:\dev\tools\android-sdk\platforms\android-35\android.jar'
D8_BAT = r'C:\dev\tools\android-sdk\build-tools\35.0.0\d8.bat'
ZIPALIGN_EXE = r'C:\dev\tools\android-sdk\build-tools\35.0.0\zipalign.exe'
APKSIGNER_BAT = r'C:\dev\tools\android-sdk\build-tools\35.0.0\apksigner.bat'
APKTOOL_JAR = os.path.join(SCRATCH, 'apktool.jar')
# 历史 HD 版统一使用内嵌 debug 证书（SHA-256 1e08a903...），必须沿用同一签名才能覆盖安装
RELEASE_KEYSTORE = os.path.join(SCRATCH, 'embedded_debug.keystore')

DESKTOP = r'C:\Users\Administrator\Desktop'

MOD_SPAN_SMALI = """.class public Lcom/godot/game/ModsPage$ModSpanSizeLookup;
.super Landroidx/recyclerview/widget/GridLayoutManager$SpanSizeLookup;
.source "ModsPage.java"


# annotations
.annotation system Ldalvik/annotation/EnclosingClass;
    value = Lcom/godot/game/ModsPage;
.end annotation

.annotation system Ldalvik/annotation/InnerClass;
    accessFlags = 0x9
    name = "ModSpanSizeLookup"
.end annotation


# instance fields
.field final mPage:Lcom/godot/game/ModsPage;

.field final mRecyclerView:Landroidx/recyclerview/widget/RecyclerView;

.field final mSpanCount:I


# direct methods
.method public constructor <init>(Lcom/godot/game/ModsPage;I)V
    .locals 1
    .param p1, "page"    # Lcom/godot/game/ModsPage;
    .param p2, "spanCount"    # I

    invoke-direct {p0}, Landroidx/recyclerview/widget/GridLayoutManager$SpanSizeLookup;-><init>()V

    iput-object p1, p0, Lcom/godot/game/ModsPage$ModSpanSizeLookup;->mPage:Lcom/godot/game/ModsPage;

    const/4 v0, 0x0

    iput-object v0, p0, Lcom/godot/game/ModsPage$ModSpanSizeLookup;->mRecyclerView:Landroidx/recyclerview/widget/RecyclerView;

    iput p2, p0, Lcom/godot/game/ModsPage$ModSpanSizeLookup;->mSpanCount:I

    return-void
.end method

.method public constructor <init>(Landroidx/recyclerview/widget/RecyclerView;I)V
    .locals 1
    .param p1, "recyclerView"    # Landroidx/recyclerview/widget/RecyclerView;
    .param p2, "spanCount"    # I

    invoke-direct {p0}, Landroidx/recyclerview/widget/GridLayoutManager$SpanSizeLookup;-><init>()V

    const/4 v0, 0x0

    iput-object v0, p0, Lcom/godot/game/ModsPage$ModSpanSizeLookup;->mPage:Lcom/godot/game/ModsPage;

    iput-object p1, p0, Lcom/godot/game/ModsPage$ModSpanSizeLookup;->mRecyclerView:Landroidx/recyclerview/widget/RecyclerView;

    iput p2, p0, Lcom/godot/game/ModsPage$ModSpanSizeLookup;->mSpanCount:I

    return-void
.end method


# virtual methods
.method public getSpanSize(I)I
    .locals 3
    .param p1, "position"    # I

    if-gez p1, :cond_check_adapter

    iget v0, p0, Lcom/godot/game/ModsPage$ModSpanSizeLookup;->mSpanCount:I

    return v0

    :cond_check_adapter
    const/4 v0, 0x0

    iget-object v1, p0, Lcom/godot/game/ModsPage$ModSpanSizeLookup;->mPage:Lcom/godot/game/ModsPage;

    if-eqz v1, :cond_try_rv

    iget-object v0, v1, Lcom/godot/game/ModsPage;->adapter:Lcom/godot/game/ModsPage$ModsListAdapter;

    :cond_try_rv
    if-nez v0, :cond_got_adapter

    iget-object v1, p0, Lcom/godot/game/ModsPage$ModSpanSizeLookup;->mRecyclerView:Landroidx/recyclerview/widget/RecyclerView;

    if-eqz v1, :cond_got_adapter

    invoke-virtual {v1}, Landroidx/recyclerview/widget/RecyclerView;->getAdapter()Landroidx/recyclerview/widget/RecyclerView$Adapter;

    move-result-object v0

    :cond_got_adapter
    if-eqz v0, :cond_default

    invoke-virtual {v0}, Landroidx/recyclerview/widget/RecyclerView$Adapter;->getItemCount()I

    move-result v1

    if-ge p1, v1, :cond_default

    invoke-virtual {v0, p1}, Landroidx/recyclerview/widget/RecyclerView$Adapter;->getItemViewType(I)I

    move-result v2

    const/4 v1, 0x2

    if-ne v2, v1, :cond_default

    const/4 v0, 0x1

    return v0

    :cond_default
    iget v0, p0, Lcom/godot/game/ModsPage$ModSpanSizeLookup;->mSpanCount:I

    return v0
.end method
"""

WORKSHOP_SPAN_SMALI = """.class public Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;
.super Landroidx/recyclerview/widget/GridLayoutManager$SpanSizeLookup;
.source "SteamWorkshopActivity.java"


# annotations
.annotation system Ldalvik/annotation/EnclosingClass;
    value = Lcom/godot/game/SteamWorkshopActivity;
.end annotation

.annotation system Ldalvik/annotation/InnerClass;
    accessFlags = 0x9
    name = "WorkshopSpanSizeLookup"
.end annotation


# instance fields
.field final mActivity:Lcom/godot/game/SteamWorkshopActivity;

.field final mRecyclerView:Landroidx/recyclerview/widget/RecyclerView;

.field final mSpanCount:I


# direct methods
.method public constructor <init>(Lcom/godot/game/SteamWorkshopActivity;I)V
    .locals 1
    .param p1, "activity"    # Lcom/godot/game/SteamWorkshopActivity;
    .param p2, "spanCount"    # I

    invoke-direct {p0}, Landroidx/recyclerview/widget/GridLayoutManager$SpanSizeLookup;-><init>()V

    iput-object p1, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;->mActivity:Lcom/godot/game/SteamWorkshopActivity;

    const/4 v0, 0x0

    iput-object v0, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;->mRecyclerView:Landroidx/recyclerview/widget/RecyclerView;

    iput p2, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;->mSpanCount:I

    return-void
.end method

.method public constructor <init>(Landroidx/recyclerview/widget/RecyclerView;I)V
    .locals 1
    .param p1, "recyclerView"    # Landroidx/recyclerview/widget/RecyclerView;
    .param p2, "spanCount"    # I

    invoke-direct {p0}, Landroidx/recyclerview/widget/GridLayoutManager$SpanSizeLookup;-><init>()V

    const/4 v0, 0x0

    iput-object v0, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;->mActivity:Lcom/godot/game/SteamWorkshopActivity;

    iput-object p1, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;->mRecyclerView:Landroidx/recyclerview/widget/RecyclerView;

    iput p2, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;->mSpanCount:I

    return-void
.end method


# virtual methods
.method public getSpanSize(I)I
    .locals 2
    .param p1, "position"    # I

    if-gez p1, :cond_check_adapter

    iget v0, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;->mSpanCount:I

    return v0

    :cond_check_adapter
    const/4 v0, 0x0

    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;->mActivity:Lcom/godot/game/SteamWorkshopActivity;

    if-eqz v1, :cond_try_rv

    iget-object v0, v1, Lcom/godot/game/SteamWorkshopActivity;->searchAdapter:Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;

    :cond_try_rv
    if-nez v0, :cond_got_adapter

    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;->mRecyclerView:Landroidx/recyclerview/widget/RecyclerView;

    if-eqz v1, :cond_got_adapter

    invoke-virtual {v1}, Landroidx/recyclerview/widget/RecyclerView;->getAdapter()Landroidx/recyclerview/widget/RecyclerView$Adapter;

    move-result-object v0

    :cond_got_adapter
    if-eqz v0, :cond_default

    invoke-virtual {v0}, Landroidx/recyclerview/widget/RecyclerView$Adapter;->getItemCount()I

    move-result v1

    if-ge p1, v1, :cond_default

    invoke-virtual {v0, p1}, Landroidx/recyclerview/widget/RecyclerView$Adapter;->getItemViewType(I)I

    move-result v0

    if-nez v0, :cond_default

    const/4 v0, 0x1

    return v0

    :cond_default
    iget v0, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;->mSpanCount:I

    return v0
.end method
"""


def run(cmd, cwd=None):
    print(f">>> {' '.join(cmd)}")
    res = subprocess.run(cmd, cwd=cwd, check=True)
    return res


def compile_tablet_java_to_smali():
    print("\n=== 1. Compiling Tablet Java classes -> DEX -> Smali ===")
    out_stubs = os.path.join(BUILD_ROOT, 'out_stubs')
    out_src = os.path.join(BUILD_ROOT, 'out_src')
    out_dex = os.path.join(BUILD_ROOT, 'out_dex')
    out_smali = os.path.join(BUILD_ROOT, 'out_smali')
    for d in (out_stubs, out_src, out_dex, out_smali):
        if os.path.exists(d):
            shutil.rmtree(d)
        os.makedirs(d, exist_ok=True)

    repo_root = os.path.dirname(os.path.abspath(__file__))
    stub_dir = os.path.join(repo_root, 'stubs')
    src_dir = os.path.join(repo_root, 'src')
    tools_dir = os.path.join(repo_root, 'tools')

    stub_files = []
    for root, _, files in os.walk(stub_dir):
        for f in files:
            if f.endswith('.java'):
                stub_files.append(os.path.join(root, f))

    src_files = []
    for root, _, files in os.walk(src_dir):
        for f in files:
            if f.endswith('.java'):
                src_files.append(os.path.join(root, f))

    run(['javac', '-encoding', 'UTF-8', '--release', '17', '-cp', ANDROID_JAR, '-d', out_stubs] + stub_files)
    run(['javac', '-encoding', 'UTF-8', '--release', '17', '-cp', f"{ANDROID_JAR};{out_stubs}", '-d', out_src] + src_files)

    classes_jar = os.path.join(BUILD_ROOT, 'out_classes.jar')
    with zipfile.ZipFile(classes_jar, 'w', zipfile.ZIP_DEFLATED) as zf:
        for root, _, files in os.walk(out_src):
            for f in files:
                if f.endswith('.class'):
                    full_p = os.path.join(root, f)
                    rel_p = os.path.relpath(full_p, out_src).replace('\\', '/')
                    zf.write(full_p, rel_p)

    run([D8_BAT, '--min-api', '24', '--lib', ANDROID_JAR, '--output', out_dex, classes_jar])
    run(['java', '-cp', f"{APKTOOL_JAR};{tools_dir}", 'DexToSmali', os.path.join(out_dex, 'classes.dex'), out_smali])

    generated = []
    smali_pkg_dir = os.path.join(out_smali, 'com', 'godot', 'game')
    for fn in os.listdir(smali_pkg_dir):
        if fn.endswith('.smali'):
            generated.append(os.path.join(smali_pkg_dir, fn))
    print(f"Generated {len(generated)} tablet smali files.")
    return generated


def prepare_clean_target_dir():
    print("\n=== 2. Preparing clean apk_unpacked_v15_tablet workspace ===")
    # Ensure our extra 5 clean smali files are backed up in apk_unpacked_v15_orig before anything touches them
    extra_clean_files = [
        'smali_classes11/com/godot/game/GamePage.smali',
        'smali_classes11/com/godot/game/GameVersionManagerPage.smali',
        'smali_classes11/com/godot/game/SettingsPage.smali',
        'smali_classes11/com/godot/game/AboutPage.smali',
        'smali_classes11/com/godot/game/ScrollableBottomSheet.smali',
        'smali_classes11/com/godot/game/SteamWorkshopCatalog.smali',
        'smali_classes11/com/godot/game/SteamWorkshopActivity$WorkshopItemHolder.smali',
        'smali_classes11/com/godot/game/ModsPage$ModViewHolder.smali',
        'smali_classes11/com/godot/game/ModsPage$ModsListAdapter.smali',
        'smali_classes11/com/godot/game/InGameOverlayController.smali',
        'smali_classes11/com/godot/game/WorkshopImageViewerActivity.smali',
        'smali_classes11/com/godot/game/LocalSaveSnapshotManager.smali',
        'smali_classes11/com/godot/game/GameSettingsActivity.smali',
        'AndroidManifest.xml',
        'res/values/strings.xml',
        'res/values-zh/strings.xml',
        'res/values-b+zh+Hant/strings.xml',
        'apktool.yml',
        'smali_classes11/com/godot/game/BuildConfig.smali',
        'smali_classes11/com/godot/game/ExtraSettingsUpdateChecker.smali',
        'smali_classes11/com/godot/game/ExtraSettingsRepository.smali',
        'smali_classes11/com/godot/game/DirectoryStatsCalculator.smali',
        'smali_classes11/com/godot/game/DirectoryStatsCalculator$DirectoryStats.smali',
        # 以下基线文件会被补丁就地修改，必须纳入备份与还原，避免旧版补丁残留跨版本累积
        'smali_classes11/com/godot/game/AndroidRuntimeEnvironment.smali',
        'smali_classes11/com/godot/game/FileBrowserActivity.smali',
        'smali_classes11/com/godot/game/GameLaunchPreparationManager.smali',
        'smali_classes11/com/godot/game/GamePage$ActionItemView.smali',
        'smali_classes11/com/godot/game/GodotApp.smali',
        'smali_classes11/com/godot/game/GodotLaunchRetryActivity.smali',
        'smali_classes11/com/godot/game/ModsPage$ModIssue.smali',
        'smali_classes11/com/godot/game/ModsPage$ModSpanSizeLookup.smali',
        'smali_classes11/com/godot/game/NexusModsStoreActivity.smali',
        'smali_classes11/com/godot/game/SteamAccountActivity.smali',
        'smali_classes11/com/godot/game/SteamWorkshopActivity$WorkshopImageLoader.smali',
        'smali_classes11/com/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup.smali',
        'smali_classes11/com/godot/game/SteamWorkshopLibrary.smali',
        'smali_classes11/com/godot/game/SteamWorkshopPreferences.smali',
        'smali_classes11/com/godot/game/Sts2LogcatCollector.smali',
        'smali_classes11/com/godot/game/TextEditorActivity.smali',
    ]
    for rel in extra_clean_files:
        bak = os.path.join(ORIG_BACKUP, rel)
        src = os.path.join(ORIG_UNPACKED, rel)
        if not os.path.exists(bak):
            os.makedirs(os.path.dirname(bak), exist_ok=True)
            shutil.copy2(src, bak)

    if not os.path.exists(TARGET_BASE):
        print(f"Cloning {ORIG_UNPACKED} -> {TARGET_BASE} (this runs once)...")
        shutil.copytree('\\\\?\\' + ORIG_UNPACKED, '\\\\?\\' + TARGET_BASE)

    # Restore EVERY clean original file from ORIG_BACKUP into TARGET_BASE
    restored = 0
    for root, _, files in os.walk(ORIG_BACKUP):
        for fn in files:
            bak_path = os.path.join(root, fn)
            rel = os.path.relpath(bak_path, ORIG_BACKUP)
            dst_path = os.path.join(TARGET_BASE, rel)
            os.makedirs(os.path.dirname(dst_path), exist_ok=True)
            shutil.copy2(bak_path, dst_path)
            restored += 1
    print(f"Restored {restored} pristine baseline files into {TARGET_BASE}.")


def replace_once(text, old, new, label):
    assert old in text, f"Target snippet not found: {label}"
    count = text.count(old)
    assert count == 1, f"Expected 1 occurrence for {label}, found {count}"
    return text.replace(old, new, 1)


def patch_extra_settings_ui(classes11):
    print("\n=== 3. Patching ExtraSettingsUi.smali ===")
    p = os.path.join(classes11, 'ExtraSettingsUi.smali')
    with open(p, 'r', encoding='utf-8') as f:
        c = f.read()

    c = re.sub(
        r'\.method public static isTablet\(Landroid/content/Context;\)Z.*?\n\.end method',
        """.method public static isTablet(Landroid/content/Context;)Z
    .locals 1
    .param p0, "context"    # Landroid/content/Context;

    const/4 v0, 0x1

    return v0
.end method""",
        c,
        count=1,
        flags=re.DOTALL,
    )

    c = re.sub(
        r'\.method public static isWideLayout\(Landroid/content/Context;\)Z.*?\n\.end method',
        """.method public static isWideLayout(Landroid/content/Context;)Z
    .locals 3
    .param p0, "context"    # Landroid/content/Context;

    invoke-virtual {p0}, Landroid/content/Context;->getResources()Landroid/content/res/Resources;

    move-result-object v0

    invoke-virtual {v0}, Landroid/content/res/Resources;->getConfiguration()Landroid/content/res/Configuration;

    move-result-object v0

    iget v1, v0, Landroid/content/res/Configuration;->screenWidthDp:I

    iget v2, v0, Landroid/content/res/Configuration;->screenHeightDp:I

    if-le v1, v2, :cond_fail

    const/16 v2, 0x1e0

    if-lt v1, v2, :cond_fail

    const/4 v1, 0x1

    return v1

    :cond_fail
    const/4 v1, 0x0

    return v1
.end method""",
        c,
        count=1,
        flags=re.DOTALL,
    )

    c = re.sub(
        r'\.method public static applyPhonePortraitTabletFreeOrientation\(Landroid/app/Activity;\)V.*?\n\.end method',
        """.method public static applyPhonePortraitTabletFreeOrientation(Landroid/app/Activity;)V
    .locals 1
    .param p0, "activity"    # Landroid/app/Activity;

    const/4 v0, -0x1

    invoke-virtual {p0, v0}, Landroid/app/Activity;->setRequestedOrientation(I)V

    return-void
.end method""",
        c,
        count=1,
        flags=re.DOTALL,
    )

    # Wide landscape contentMaxWidth: 1280dp (0x44a00000), portrait unchanged 640dp
    c = replace_once(c, 'const v0, 0x44938000    # 1180.0f', 'const v0, 0x44a00000    # 1280.0f', 'ExtraSettingsUi.contentMaxWidth')
    # Wide landscape pageHorizontalPadding: 24dp (0x41c00000), portrait unchanged 20dp
    c = replace_once(c, 'const/high16 v0, 0x41e00000    # 28.0f', 'const/high16 v0, 0x41c00000    # 24.0f', 'ExtraSettingsUi.pageHorizontalPadding')

    with open(p, 'w', encoding='utf-8') as f:
        f.write(c)
    print("ExtraSettingsUi.smali patched.")


def patch_game_page(classes11):
    print("\n=== 4. Patching GamePage.smali (Landscape Tablet Dashboard) ===")
    p = os.path.join(classes11, 'GamePage.smali')
    with open(p, 'r', encoding='utf-8') as f:
        c = f.read()

    # Compact top bar vertical padding in landscape
    old_topbar_pad = """    const/high16 v1, 0x41a00000    # 20.0f

    invoke-direct {p0, v1}, Lcom/godot/game/GamePage;->dp(F)I

    move-result v2

    const/high16 v3, 0x41c00000    # 24.0f

    invoke-direct {p0, v3}, Lcom/godot/game/GamePage;->dp(F)I

    move-result v3

    invoke-direct {p0, v1}, Lcom/godot/game/GamePage;->dp(F)I

    move-result v1

    const/high16 v4, 0x41800000    # 16.0f

    invoke-direct {p0, v4}, Lcom/godot/game/GamePage;->dp(F)I

    move-result v4

    invoke-virtual {v0, v2, v3, v1, v4}, Landroid/widget/LinearLayout;->setPadding(IIII)V"""

    new_topbar_pad = """    iget-object v1, p0, Lcom/godot/game/GamePage;->context:Landroid/content/Context;

    invoke-static {v1}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v1

    if-eqz v1, :cond_gp_bar_port

    const/high16 v1, 0x41c00000    # 24.0f

    invoke-direct {p0, v1}, Lcom/godot/game/GamePage;->dp(F)I

    move-result v2

    const/high16 v3, 0x41600000    # 14.0f

    invoke-direct {p0, v3}, Lcom/godot/game/GamePage;->dp(F)I

    move-result v3

    invoke-direct {p0, v1}, Lcom/godot/game/GamePage;->dp(F)I

    move-result v1

    const/high16 v4, 0x41200000    # 10.0f

    invoke-direct {p0, v4}, Lcom/godot/game/GamePage;->dp(F)I

    move-result v4

    goto :goto_gp_bar_pad

    :cond_gp_bar_port
    const/high16 v1, 0x41a00000    # 20.0f

    invoke-direct {p0, v1}, Lcom/godot/game/GamePage;->dp(F)I

    move-result v2

    const/high16 v3, 0x41c00000    # 24.0f

    invoke-direct {p0, v3}, Lcom/godot/game/GamePage;->dp(F)I

    move-result v3

    invoke-direct {p0, v1}, Lcom/godot/game/GamePage;->dp(F)I

    move-result v1

    const/high16 v4, 0x41800000    # 16.0f

    invoke-direct {p0, v4}, Lcom/godot/game/GamePage;->dp(F)I

    move-result v4

    :goto_gp_bar_pad
    invoke-virtual {v0, v2, v3, v1, v4}, Landroid/widget/LinearLayout;->setPadding(IIII)V"""

    c = replace_once(c, old_topbar_pad, new_topbar_pad, 'GamePage.buildTopAppBar padding')

    old_topbar_chip = """    invoke-direct {p0}, Lcom/godot/game/GamePage;->buildSteamChip()Landroid/view/View;

    move-result-object v2

    invoke-virtual {v0, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 295
    return-object v0"""
    new_topbar_chip = """    invoke-direct {p0}, Lcom/godot/game/GamePage;->buildSteamChip()Landroid/view/View;

    move-result-object v2

    invoke-virtual {v0, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    iget-object v1, p0, Lcom/godot/game/GamePage;->context:Landroid/content/Context;

    invoke-static {v1, v0, v2}, Lcom/godot/game/TabletGamePageLayout;->attachTopRightQuickActionsToHeader(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;)V

    iget-object v1, p0, Lcom/godot/game/GamePage;->context:Landroid/content/Context;

    invoke-static {v1, v0, v3, v2}, Lcom/godot/game/TabletGamePageLayout;->applyHomeTopBarLayout(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    .line 295
    return-object v0"""
    if 'attachTopRightQuickActionsToHeader' not in c:
        c = replace_once(c, old_topbar_chip, new_topbar_chip, 'GamePage.buildTopAppBar quick actions')

    wide_method_re = re.compile(r'\.method private populateWideContent\(Landroid/widget/LinearLayout;\)V.*?\n\.end method', re.DOTALL)
    assert wide_method_re.search(c), "populateWideContent not found in GamePage.smali"

    new_wide_method = """.method private populateWideContent(Landroid/widget/LinearLayout;)V
    .locals 9
    .param p1, "content"    # Landroid/widget/LinearLayout;

    iget-object v0, p0, Lcom/godot/game/GamePage;->context:Landroid/content/Context;

    invoke-direct {p0}, Lcom/godot/game/GamePage;->buildHeroCard()Landroid/view/View;

    move-result-object v2

    invoke-direct {p0}, Lcom/godot/game/GamePage;->buildStatusRow()Landroid/view/View;

    move-result-object v3

    sget v1, Lcom/godot/game/R$string;->game_maintenance_section:I

    invoke-direct {p0, v1}, Lcom/godot/game/GamePage;->sectionTitle(I)Landroid/widget/TextView;

    move-result-object v4

    invoke-direct {p0}, Lcom/godot/game/GamePage;->maintenanceActions()[Lcom/godot/game/GamePage$ActionSpec;

    move-result-object v1

    const/4 v8, 0x2

    invoke-direct {p0, v1, v8}, Lcom/godot/game/GamePage;->buildActionRow([Lcom/godot/game/GamePage$ActionSpec;I)Landroid/view/View;

    move-result-object v5

    sget v1, Lcom/godot/game/R$string;->game_advanced_tools_section:I

    invoke-direct {p0, v1}, Lcom/godot/game/GamePage;->sectionTitle(I)Landroid/widget/TextView;

    move-result-object v6

    invoke-direct {p0}, Lcom/godot/game/GamePage;->advancedActions()[Lcom/godot/game/GamePage$ActionSpec;

    move-result-object v1

    invoke-direct {p0, v1, v8}, Lcom/godot/game/GamePage;->buildActionRow([Lcom/godot/game/GamePage$ActionSpec;I)Landroid/view/View;

    move-result-object v7

    move-object v1, p1

    invoke-static/range {v0 .. v7}, Lcom/godot/game/TabletGamePageLayout;->populateWide(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;Landroid/widget/TextView;Landroid/view/View;Landroid/widget/TextView;Landroid/view/View;)V

    return-void
.end method"""

    c = wide_method_re.sub(new_wide_method, c, count=1)

    # 启动游戏卡片改为纯色背景：关闭 AnimatedHeroCard 的渐变流光动画，有本体时改用纯色圆角底
    if 'buildSolidHeroBackground' not in c:
        c = replace_once(
            c,
            """    .line 407
    iget-object v3, p0, Lcom/godot/game/GamePage;->hero:Lcom/godot/game/GamePage$AnimatedHeroCard;

    invoke-virtual {v3, v2}, Lcom/godot/game/GamePage$AnimatedHeroCard;->setAnimationEnabled(Z)V

    .line 408
    iget-object v3, p0, Lcom/godot/game/GamePage;->hero:Lcom/godot/game/GamePage$AnimatedHeroCard;

    if-eqz v2, :cond_2

    const/4 v4, 0x0

    goto :goto_2""",
            """    .line 407
    iget-object v3, p0, Lcom/godot/game/GamePage;->hero:Lcom/godot/game/GamePage$AnimatedHeroCard;

    invoke-virtual {v3, v1}, Lcom/godot/game/GamePage$AnimatedHeroCard;->setAnimationEnabled(Z)V

    .line 408
    iget-object v3, p0, Lcom/godot/game/GamePage;->hero:Lcom/godot/game/GamePage$AnimatedHeroCard;

    if-eqz v2, :cond_2

    iget-object v4, p0, Lcom/godot/game/GamePage;->context:Landroid/content/Context;

    invoke-static {v4}, Lcom/godot/game/TabletGamePageLayout;->buildSolidHeroBackground(Landroid/content/Context;)Landroid/graphics/drawable/GradientDrawable;

    move-result-object v4

    goto :goto_2""",
            'GamePage.bindHero solid hero background',
        )

    with open(p, 'w', encoding='utf-8') as f:
        f.write(c)
    print("GamePage.smali patched.")


def patch_mods_page(classes11):
    print("\n=== 5. Patching ModsPage.smali (Tablet Header, Adaptive 2/3-Col Grid, Centered Dock) ===")
    p = os.path.join(classes11, 'ModsPage.smali')
    with open(p, 'r', encoding='utf-8') as f:
        c = f.read()

    c = replace_once(
        c,
        '.field private adapter:Lcom/godot/game/ModsPage$ModsListAdapter;',
        '.field public adapter:Lcom/godot/game/ModsPage$ModsListAdapter;',
        'ModsPage.adapter visibility',
    )
    c = replace_once(
        c,
        '.field private final actions:Lcom/godot/game/ExtraSettingsActions;',
        '.field public final actions:Lcom/godot/game/ExtraSettingsActions;',
        'ModsPage.actions visibility',
    )
    c = replace_once(
        c,
        '.field private final context:Landroid/content/Context;',
        '.field public final context:Landroid/content/Context;',
        'ModsPage.context visibility',
    )
    c = replace_once(
        c,
        '.field private final repository:Lcom/godot/game/ExtraSettingsRepository;',
        '.field public final repository:Lcom/godot/game/ExtraSettingsRepository;',
        'ModsPage.repository visibility',
    )
    for priv_f, pub_f in [
        ('.field private cachedSettings:Lorg/json/JSONObject;', '.field public cachedSettings:Lorg/json/JSONObject;'),
        ('.field private filter:Ljava/lang/String;', '.field public filter:Ljava/lang/String;'),
        ('.field private sortMode:Ljava/lang/String;', '.field public sortMode:Ljava/lang/String;'),
        ('.field private searchInput:Landroid/widget/EditText;', '.field public searchInput:Landroid/widget/EditText;'),
        ('.field private final selectedModIds:Ljava/util/Set;', '.field public final selectedModIds:Ljava/util/Set;'),
        ('.field private final modNotesById:Ljava/util/Map;', '.field public final modNotesById:Ljava/util/Map;'),
        ('.field private final issuesByModId:Ljava/util/Map;', '.field public final issuesByModId:Ljava/util/Map;'),
    ]:
        c = replace_once(c, priv_f, pub_f, f'ModsPage visibility {pub_f}')

    # Expose ModIssue fields as public for TabletModsPageLayout / TabletModAssistantHelper
    mi_path = os.path.join(classes11, 'ModsPage$ModIssue.smali')
    if os.path.exists(mi_path):
        with open(mi_path, 'r', encoding='utf-8') as f:
            mi = f.read()
        for old_m, new_m in [
            ('.field static final TYPE_DEPENDENCY:', '.field public static final TYPE_DEPENDENCY:'),
            ('.field static final TYPE_DEPENDENCY_DISABLED:', '.field public static final TYPE_DEPENDENCY_DISABLED:'),
            ('.field static final TYPE_GAME_VERSION:', '.field public static final TYPE_GAME_VERSION:'),
            ('.field static final TYPE_LOAD_ORDER:', '.field public static final TYPE_LOAD_ORDER:'),
            ('.field static final TYPE_MISSING_DLL:', '.field public static final TYPE_MISSING_DLL:'),
            ('.field static final TYPE_MISSING_PCK:', '.field public static final TYPE_MISSING_PCK:'),
            ('.field final displayName:', '.field public final displayName:'),
            ('.field final message:', '.field public final message:'),
            ('.field final modId:', '.field public final modId:'),
            ('.field final relatedModId:', '.field public final relatedModId:'),
            ('.field final type:', '.field public final type:'),
        ]:
            mi = mi.replace(old_m, new_m, 1)
        with open(mi_path, 'w', encoding='utf-8') as f:
            f.write(mi)

    # Delegate createModCardShell to TabletModsPageLayout.createWideModCardShell in wide 2-column workspace
    old_card_shell_start = """.method private createModCardShell()Landroid/view/View;
    .locals 15

    .line 2135
    iget-object v0, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;"""
    new_card_shell_start = """.method private createModCardShell()Landroid/view/View;
    .locals 15

    iget-object v0, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v0}, Lcom/godot/game/TabletModsPageLayout;->useTabletCards(Landroid/content/Context;)Z

    move-result v1

    if-eqz v1, :cond_card_shell_legacy

    invoke-static {v0}, Lcom/godot/game/TabletModsPageLayout;->createWideModCardShell(Landroid/content/Context;)Landroid/view/View;

    move-result-object v0

    return-object v0

    :cond_card_shell_legacy
    .line 2135
    iget-object v0, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;"""
    c = replace_once(c, old_card_shell_start, new_card_shell_start, 'ModsPage.createModCardShell wide delegate')

    # Delegate applyModCardStyle to TabletModsPageLayout.applyWideCardStyle in wide 2-column workspace
    old_apply_style_start = """.method private applyModCardStyle(Lcom/google/android/material/card/MaterialCardView;ZZZ)V
    .locals 4
    .param p1, "card"    # Lcom/google/android/material/card/MaterialCardView;
    .param p2, "enabled"    # Z
    .param p3, "selected"    # Z
    .param p4, "hasIssues"    # Z

    .line 2713"""
    new_apply_style_start = """.method private applyModCardStyle(Lcom/google/android/material/card/MaterialCardView;ZZZ)V
    .locals 4
    .param p1, "card"    # Lcom/google/android/material/card/MaterialCardView;
    .param p2, "enabled"    # Z
    .param p3, "selected"    # Z
    .param p4, "hasIssues"    # Z

    iget-object v0, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v0}, Lcom/godot/game/TabletModsPageLayout;->useTabletCards(Landroid/content/Context;)Z

    move-result v1

    if-eqz v1, :cond_apply_style_legacy

    invoke-static {v0, p1, p2, p3, p4}, Lcom/godot/game/TabletModsPageLayout;->applyWideCardStyle(Landroid/content/Context;Lcom/google/android/material/card/MaterialCardView;ZZZ)V

    return-void

    :cond_apply_style_legacy
    .line 2713"""
    c = replace_once(c, old_apply_style_start, new_apply_style_start, 'ModsPage.applyModCardStyle wide delegate')

    # Extend filterMods with "dep_issues" and wide sidebar category/group filter
    old_filter_missing = """    .line 914
    :cond_4
    const-string v6, "missing"

    iget-object v7, p0, Lcom/godot/game/ModsPage;->filter:Ljava/lang/String;

    invoke-virtual {v6, v7}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v6

    if-eqz v6, :cond_5

    if-nez v5, :cond_5

    .line 915
    goto :goto_2

    .line 917
    :cond_5"""
    new_filter_missing = """    .line 914
    :cond_4
    const-string v6, "missing"

    iget-object v7, p0, Lcom/godot/game/ModsPage;->filter:Ljava/lang/String;

    invoke-virtual {v6, v7}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v6

    if-eqz v6, :cond_filter_dep

    if-nez v5, :cond_filter_dep

    .line 915
    goto :goto_2

    :cond_filter_dep
    const-string v6, "dep_issues"

    iget-object v7, p0, Lcom/godot/game/ModsPage;->filter:Ljava/lang/String;

    invoke-virtual {v6, v7}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v6

    if-eqz v6, :cond_filter_fav

    invoke-static {p0, v3}, Lcom/godot/game/TabletModsPageLayout;->hasDependencyIssue(Lcom/godot/game/ModsPage;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)Z

    move-result v6

    if-nez v6, :cond_filter_fav

    goto :goto_2

    :cond_filter_fav
    const-string v6, "favorites"

    iget-object v7, p0, Lcom/godot/game/ModsPage;->filter:Ljava/lang/String;

    invoke-virtual {v6, v7}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z

    move-result v6

    if-eqz v6, :cond_filter_type

    iget-object v6, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    iget-object v7, v3, Lcom/godot/game/ExtraSettingsRepository$ModEntry;->modId:Ljava/lang/String;

    invoke-static {v6, v7}, Lcom/godot/game/TabletModMetaStore;->isFavorite(Landroid/content/Context;Ljava/lang/String;)Z

    move-result v6

    if-nez v6, :cond_filter_type

    goto :goto_2

    :cond_filter_type
    iget-object v6, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v6}, Lcom/godot/game/TabletModsPageLayout;->isTwoColumnWorkspace(Landroid/content/Context;)Z

    move-result v6

    if-eqz v6, :cond_5

    invoke-static {p0, v3}, Lcom/godot/game/TabletModsPageLayout;->matchesWideTypeFilter(Lcom/godot/game/ModsPage;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)Z

    move-result v6

    if-nez v6, :cond_5

    goto :goto_2

    .line 917
    :cond_5"""
    c = replace_once(c, old_filter_missing, new_filter_missing, 'ModsPage.filterMods dep_issues & wide type filter')

    # In rebuildFilteredList: in wide 2-column workspace, flatten sorted filtered list directly so favorites-first & size/name/date sort are preserved verbatim
    old_rebuild_buckets_start = """    .line 821
    :cond_2
    invoke-direct {p0, v0}, Lcom/godot/game/ModsPage;->buildModGroups(Ljava/util/List;)Ljava/util/List;"""
    new_rebuild_buckets_start = """    .line 821
    :cond_2
    iget-object v1, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v1}, Lcom/godot/game/TabletModsPageLayout;->isTwoColumnWorkspace(Landroid/content/Context;)Z

    move-result v1

    if-eqz v1, :cond_rebuild_use_buckets

    invoke-static {p0, v0}, Lcom/godot/game/TabletModsPageLayout;->buildWideFlatList(Lcom/godot/game/ModsPage;Ljava/util/List;)Z

    move-result v1

    if-eqz v1, :cond_flat_done

    invoke-interface {v0}, Ljava/util/List;->iterator()Ljava/util/Iterator;

    move-result-object v1

    :goto_flat_loop
    invoke-interface {v1}, Ljava/util/Iterator;->hasNext()Z

    move-result v2

    if-eqz v2, :cond_flat_done

    invoke-interface {v1}, Ljava/util/Iterator;->next()Ljava/lang/Object;

    move-result-object v2

    check-cast v2, Lcom/godot/game/ExtraSettingsRepository$ModEntry;

    iget-object v3, p0, Lcom/godot/game/ModsPage;->listItems:Ljava/util/List;

    const-string v4, ""

    invoke-static {v4, v2}, Lcom/godot/game/ModsPage$ListItem;->mod(Ljava/lang/String;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)Lcom/godot/game/ModsPage$ListItem;

    move-result-object v4

    invoke-interface {v3, v4}, Ljava/util/List;->add(Ljava/lang/Object;)Z

    goto :goto_flat_loop

    :cond_flat_done
    goto :goto_2

    :cond_rebuild_use_buckets
    invoke-direct {p0, v0}, Lcom/godot/game/ModsPage;->buildModGroups(Ljava/util/List;)Ljava/util/List;"""
    c = replace_once(c, old_rebuild_buckets_start, new_rebuild_buckets_start, 'ModsPage.rebuildFilteredList flat sorted wide list')

    # Delegate sortMods to TabletModsPageLayout.sortWideMods in wide 2-column workspace
    old_sort_start = """    .local p1, "mods":Ljava/util/List;, "Ljava/util/List<Lcom/godot/game/ExtraSettingsRepository$ModEntry;>;"
    const-string v0, "name\""""
    new_sort_start = """    .local p1, "mods":Ljava/util/List;, "Ljava/util/List<Lcom/godot/game/ExtraSettingsRepository$ModEntry;>;"
    iget-object v0, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v0}, Lcom/godot/game/TabletModsPageLayout;->useTabletCards(Landroid/content/Context;)Z

    move-result v0

    if-eqz v0, :cond_sort_legacy

    invoke-static {p0, p1}, Lcom/godot/game/TabletModsPageLayout;->sortWideMods(Lcom/godot/game/ModsPage;Ljava/util/List;)V

    return-void

    :cond_sort_legacy
    const-string v0, "name\""""
    c = replace_once(c, old_sort_start, new_sort_start, 'ModsPage.sortMods wide delegate')

    # In rebuildFilteredList: in wide 2-column workspace, flatten buckets into clean 2-col card grid (no group headers) and refresh sidebar counts
    old_rebuild_group = """    .line 827
    :cond_3
    iget-object v4, p0, Lcom/godot/game/ModsPage;->collapsedGroupIds:Ljava/util/Set;

    iget-object v5, v3, Lcom/godot/game/ModsPage$ModGroupBucket;->id:Ljava/lang/String;

    invoke-interface {v4, v5}, Ljava/util/Set;->contains(Ljava/lang/Object;)Z

    move-result v4

    .line 828
    .local v4, "collapsed":Z
    iget-object v5, p0, Lcom/godot/game/ModsPage;->listItems:Ljava/util/List;

    invoke-static {v3, v4}, Lcom/godot/game/ModsPage$ListItem;->group(Lcom/godot/game/ModsPage$ModGroupBucket;Z)Lcom/godot/game/ModsPage$ListItem;

    move-result-object v6

    invoke-interface {v5, v6}, Ljava/util/List;->add(Ljava/lang/Object;)Z

    .line 829
    if-nez v4, :cond_4"""
    new_rebuild_group = """    .line 827
    :cond_3
    iget-object v4, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v4}, Lcom/godot/game/TabletModsPageLayout;->useTabletCards(Landroid/content/Context;)Z

    move-result v4

    if-eqz v4, :cond_rebuild_add_group

    const/4 v4, 0x0

    goto :goto_rebuild_entries

    :cond_rebuild_add_group
    iget-object v4, p0, Lcom/godot/game/ModsPage;->collapsedGroupIds:Ljava/util/Set;

    iget-object v5, v3, Lcom/godot/game/ModsPage$ModGroupBucket;->id:Ljava/lang/String;

    invoke-interface {v4, v5}, Ljava/util/Set;->contains(Ljava/lang/Object;)Z

    move-result v4

    .line 828
    .local v4, "collapsed":Z
    iget-object v5, p0, Lcom/godot/game/ModsPage;->listItems:Ljava/util/List;

    invoke-static {v3, v4}, Lcom/godot/game/ModsPage$ListItem;->group(Lcom/godot/game/ModsPage$ModGroupBucket;Z)Lcom/godot/game/ModsPage$ListItem;

    move-result-object v6

    invoke-interface {v5, v6}, Ljava/util/List;->add(Ljava/lang/Object;)Z

    :goto_rebuild_entries
    .line 829
    if-nez v4, :cond_4"""
    c = replace_once(c, old_rebuild_group, new_rebuild_group, 'ModsPage.rebuildFilteredList flatten in wide workspace')

    old_rebuild_end = """    .line 838
    invoke-direct {p0}, Lcom/godot/game/ModsPage;->updateWarningBadge()V"""
    new_rebuild_end = """    .line 838
    invoke-direct {p0}, Lcom/godot/game/ModsPage;->updateWarningBadge()V

    invoke-static {p0}, Lcom/godot/game/TabletModsPageLayout;->refreshWideSidebarCounts(Lcom/godot/game/ModsPage;)V"""
    c = replace_once(c, old_rebuild_end, new_rebuild_end, 'ModsPage.rebuildFilteredList refreshWideSidebarCounts')

    old_top_margin = """    iget-object v6, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    const/high16 v7, 0x41000000    # 8.0f

    invoke-static {v6, v7}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v6

    iput v6, v3, Landroidx/recyclerview/widget/RecyclerView$LayoutParams;->topMargin:I"""

    new_top_margin = """    iget-object v6, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v6}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v6

    if-eqz v6, :cond_mod_card_port

    iput v1, v3, Landroidx/recyclerview/widget/RecyclerView$LayoutParams;->topMargin:I

    goto :goto_mod_card_margin

    :cond_mod_card_port
    iget-object v6, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    const/high16 v7, 0x41000000    # 8.0f

    invoke-static {v6, v7}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v6

    iput v6, v3, Landroidx/recyclerview/widget/RecyclerView$LayoutParams;->topMargin:I

    :goto_mod_card_margin"""

    c = replace_once(c, old_top_margin, new_top_margin, 'ModsPage.createModCardShell topMargin')

    # In build(): stash topBar + compactActions, wait until recyclerView + adapter are ready before assembling workspace
    old_build_header_hook = """    .line 180
    invoke-direct {p0}, Lcom/godot/game/ModsPage;->buildTopBar()Landroid/view/View;

    move-result-object v2

    invoke-virtual {v1, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 181
    invoke-direct {p0}, Lcom/godot/game/ModsPage;->buildCompactActions()Landroid/view/View;

    move-result-object v2

    invoke-virtual {v1, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V"""

    new_build_header_hook = """    .line 180
    invoke-direct {p0}, Lcom/godot/game/ModsPage;->buildTopBar()Landroid/view/View;

    move-result-object v2

    invoke-virtual {v1, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 181
    invoke-direct {p0}, Lcom/godot/game/ModsPage;->buildCompactActions()Landroid/view/View;

    move-result-object v4

    invoke-virtual {v1, v4}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    iget-object v5, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v5, v4, p0}, Lcom/godot/game/TabletModsPageLayout;->attachCompactToolsEntry(Landroid/content/Context;Landroid/view/View;Lcom/godot/game/ModsPage;)V

    invoke-static {v5}, Lcom/godot/game/TabletModsPageLayout;->isTwoColumnWorkspace(Landroid/content/Context;)Z

    move-result v6

    if-nez v6, :cond_mods_hdr_done

    invoke-static {v5}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v6

    if-eqz v6, :cond_mods_port_hdr

    invoke-static {v5, v1, v2, v4}, Lcom/godot/game/TabletModsPageLayout;->applyWideHeader(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    goto :goto_mods_hdr_done

    :cond_mods_port_hdr
    invoke-static {v5, v2}, Lcom/godot/game/TabletModsPageLayout;->stylePortraitTopBar(Landroid/content/Context;Landroid/view/View;)V

    :cond_mods_hdr_done
    :goto_mods_hdr_done"""

    c = replace_once(c, old_build_header_hook, new_build_header_hook, 'ModsPage.build header hook')

    old_rv_attach = """    iget-object v6, p0, Lcom/godot/game/ModsPage;->recyclerView:Landroidx/recyclerview/widget/RecyclerView;

    iget-object v7, p0, Lcom/godot/game/ModsPage;->adapter:Lcom/godot/game/ModsPage$ModsListAdapter;

    invoke-virtual {v6, v7}, Landroidx/recyclerview/widget/RecyclerView;->setAdapter(Landroidx/recyclerview/widget/RecyclerView$Adapter;)V"""

    new_rv_attach = """    iget-object v6, p0, Lcom/godot/game/ModsPage;->recyclerView:Landroidx/recyclerview/widget/RecyclerView;

    iget-object v7, p0, Lcom/godot/game/ModsPage;->adapter:Lcom/godot/game/ModsPage$ModsListAdapter;

    invoke-virtual {v6, v7}, Landroidx/recyclerview/widget/RecyclerView;->setAdapter(Landroidx/recyclerview/widget/RecyclerView$Adapter;)V

    iget-object v7, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    iget-object v6, p0, Lcom/godot/game/ModsPage;->recyclerView:Landroidx/recyclerview/widget/RecyclerView;

    invoke-static {v7, v6, p0}, Lcom/godot/game/TabletModsPageLayout;->configureWideRecyclerView(Landroid/content/Context;Landroidx/recyclerview/widget/RecyclerView;Lcom/godot/game/ModsPage;)V

    :cond_skip_wide_mods_rv"""

    c = replace_once(c, old_rv_attach, new_rv_attach, 'ModsPage.build wide recyclerView')

    old_rv_add_to_col = """    .line 194
    iget-object v6, p0, Lcom/godot/game/ModsPage;->recyclerView:Landroidx/recyclerview/widget/RecyclerView;

    new-instance v7, Landroid/widget/LinearLayout$LayoutParams;

    const/high16 v8, 0x3f800000    # 1.0f

    invoke-direct {v7, v3, v4, v8}, Landroid/widget/LinearLayout$LayoutParams;-><init>(IIF)V

    invoke-virtual {v1, v6, v7}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V"""

    new_rv_add_to_col = """    .line 194
    iget-object v6, p0, Lcom/godot/game/ModsPage;->recyclerView:Landroidx/recyclerview/widget/RecyclerView;

    iget-object v7, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v7}, Lcom/godot/game/TabletModsPageLayout;->isTwoColumnWorkspace(Landroid/content/Context;)Z

    move-result v7

    if-eqz v7, :cond_rv_col_legacy

    invoke-virtual {v1, v4}, Landroid/widget/LinearLayout;->getChildAt(I)Landroid/view/View;

    move-result-object v7

    const/4 v8, 0x1

    invoke-virtual {v1, v8}, Landroid/widget/LinearLayout;->getChildAt(I)Landroid/view/View;

    move-result-object v8

    iget-object v5, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    move-object/from16 v2, p0

    move-object v3, v5

    move-object v4, v1

    move-object v5, v7

    move-object v7, v6

    move-object v6, v8

    invoke-static/range {v2 .. v7}, Lcom/godot/game/TabletModsPageLayout;->applyWideWorkspace(Lcom/godot/game/ModsPage;Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;Landroidx/recyclerview/widget/RecyclerView;)V

    const/4 v3, -0x1

    goto :goto_rv_col_done

    :cond_rv_col_legacy
    new-instance v7, Landroid/widget/LinearLayout$LayoutParams;

    const/high16 v8, 0x3f800000    # 1.0f

    invoke-direct {v7, v3, v4, v8}, Landroid/widget/LinearLayout$LayoutParams;-><init>(IIF)V

    invoke-virtual {v1, v6, v7}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    :goto_rv_col_done"""

    c = replace_once(c, old_rv_add_to_col, new_rv_add_to_col, 'ModsPage.build attach wide workspace')

    # Constrain bottomPanelParams in landscape
    old_bp = """.method private bottomPanelParams()Landroid/widget/FrameLayout$LayoutParams;
    .locals 5

    .line 439"""
    new_bp = """.method private bottomPanelParams()Landroid/widget/FrameLayout$LayoutParams;
    .locals 5

    iget-object v0, p0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v0}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v1

    if-eqz v1, :cond_bp_port

    invoke-static {v0}, Lcom/godot/game/TabletModsPageLayout;->buildWideBottomPanelParams(Landroid/content/Context;)Landroid/widget/FrameLayout$LayoutParams;

    move-result-object v0

    return-object v0

    :cond_bp_port
    .line 439"""

    c = replace_once(c, old_bp, new_bp, 'ModsPage.bottomPanelParams')

    # Expose tabletReloadMods / tabletShowMessage on ModsPage and hook Share / Import / Bisect into MOD 方案 menu
    old_profiles_show = """    invoke-virtual {v4, v8}, Landroidx/appcompat/widget/PopupMenu;->setOnMenuItemClickListener(Landroidx/appcompat/widget/PopupMenu$OnMenuItemClickListener;)V

    .line 581
    invoke-virtual {v4}, Landroidx/appcompat/widget/PopupMenu;->show()V"""
    new_profiles_show = """    invoke-virtual {v4, v8}, Landroidx/appcompat/widget/PopupMenu;->setOnMenuItemClickListener(Landroidx/appcompat/widget/PopupMenu$OnMenuItemClickListener;)V

    invoke-static {v1, v7}, Lcom/godot/game/TabletModAssistantHelper;->augmentProfilesMenu(Lcom/godot/game/ModsPage;Landroid/view/Menu;)V

    .line 581
    invoke-virtual {v4}, Landroidx/appcompat/widget/PopupMenu;->show()V"""
    c = replace_once(c, old_profiles_show, new_profiles_show, 'ModsPage.showProfilesMenu augment')

    old_profiles_click_none = """    :cond_2
    const/4 v1, 0x0

    return v1
.end method"""
    new_profiles_click_none = """    :cond_2
    invoke-interface {p3}, Landroid/view/MenuItem;->getItemId()I

    move-result v0

    invoke-static {p0, v0}, Lcom/godot/game/TabletModAssistantHelper;->handleProfilesMenuItem(Lcom/godot/game/ModsPage;I)Z

    move-result v0

    if-eqz v0, :cond_assist_none

    return v2

    :cond_assist_none
    const/4 v1, 0x0

    return v1
.end method

.method public tabletReloadMods()V
    .locals 1

    const/4 v0, 0x1

    invoke-direct {p0, v0}, Lcom/godot/game/ModsPage;->refreshList(Z)V

    return-void
.end method

.method public tabletShowMessage(Ljava/lang/String;)V
    .locals 1
    .param p1, "message"    # Ljava/lang/String;

    iget-object v0, p0, Lcom/godot/game/ModsPage;->actions:Lcom/godot/game/ExtraSettingsActions;

    if-eqz v0, :cond_0

    invoke-interface {v0, p1}, Lcom/godot/game/ExtraSettingsActions;->showMessage(Ljava/lang/String;)V

    :cond_0
    return-void
.end method

.method public tabletSetFilter(Ljava/lang/String;)V
    .locals 0
    .param p1, "value"    # Ljava/lang/String;

    invoke-direct {p0, p1}, Lcom/godot/game/ModsPage;->setFilter(Ljava/lang/String;)V

    return-void
.end method

.method public tabletSetSortMode(Ljava/lang/String;)V
    .locals 0
    .param p1, "value"    # Ljava/lang/String;

    iput-object p1, p0, Lcom/godot/game/ModsPage;->sortMode:Ljava/lang/String;

    invoke-direct {p0}, Lcom/godot/game/ModsPage;->rebuildFilteredList()V

    return-void
.end method

.method public tabletOpenProfilesMenu(Landroid/view/View;)V
    .locals 0
    .param p1, "anchor"    # Landroid/view/View;

    invoke-direct {p0, p1}, Lcom/godot/game/ModsPage;->showProfilesMenu(Landroid/view/View;)V

    return-void
.end method

.method public tabletOpenGroupManage()V
    .locals 0

    invoke-direct {p0}, Lcom/godot/game/ModsPage;->showGroupManageSheet()V

    return-void
.end method

.method public tabletOpenModDetails(Lcom/godot/game/ExtraSettingsRepository$ModEntry;Z)V
    .locals 0
    .param p1, "entry"    # Lcom/godot/game/ExtraSettingsRepository$ModEntry;
    .param p2, "enabled"    # Z

    invoke-direct {p0, p1, p2}, Lcom/godot/game/ModsPage;->showModDetails(Lcom/godot/game/ExtraSettingsRepository$ModEntry;Z)V

    return-void
.end method

.method public tabletOpenModNote(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V
    .locals 0
    .param p1, "entry"    # Lcom/godot/game/ExtraSettingsRepository$ModEntry;

    invoke-direct {p0, p1}, Lcom/godot/game/ModsPage;->showModNoteDialog(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V

    return-void
.end method

.method public tabletConfirmDelete(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V
    .locals 0
    .param p1, "entry"    # Lcom/godot/game/ExtraSettingsRepository$ModEntry;

    invoke-direct {p0, p1}, Lcom/godot/game/ModsPage;->confirmDelete(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V

    return-void
.end method

.method public tabletToggleSelected(Ljava/lang/String;)V
    .locals 0
    .param p1, "modId"    # Ljava/lang/String;

    invoke-direct {p0, p1}, Lcom/godot/game/ModsPage;->toggleSelected(Ljava/lang/String;)V

    return-void
.end method

.method public tabletRecomputeIssuesAndBadge()V
    .locals 1

    iget-object v0, p0, Lcom/godot/game/ModsPage;->loadedSnapshot:Lcom/godot/game/ModsPage$LoadedMods;

    if-eqz v0, :cond_0

    iget-object v0, v0, Lcom/godot/game/ModsPage$LoadedMods;->mods:Ljava/util/List;

    invoke-direct {p0, v0}, Lcom/godot/game/ModsPage;->rebuildModIssues(Ljava/util/List;)V

    :cond_0
    invoke-direct {p0}, Lcom/godot/game/ModsPage;->updateWarningBadge()V

    return-void
.end method

.method public tabletGetLoadedMods()Ljava/util/List;
    .locals 1

    iget-object v0, p0, Lcom/godot/game/ModsPage;->loadedSnapshot:Lcom/godot/game/ModsPage$LoadedMods;

    if-eqz v0, :cond_0

    iget-object v0, v0, Lcom/godot/game/ModsPage$LoadedMods;->mods:Ljava/util/List;

    return-object v0

    :cond_0
    invoke-static {}, Ljava/util/Collections;->emptyList()Ljava/util/List;

    move-result-object v0

    return-object v0
.end method

.method public tabletGetUserGroups()Ljava/util/List;
    .locals 1

    iget-object v0, p0, Lcom/godot/game/ModsPage;->loadedSnapshot:Lcom/godot/game/ModsPage$LoadedMods;

    if-eqz v0, :cond_0

    iget-object v0, v0, Lcom/godot/game/ModsPage$LoadedMods;->userGroups:Ljava/util/List;

    return-object v0

    :cond_0
    invoke-static {}, Ljava/util/Collections;->emptyList()Ljava/util/List;

    move-result-object v0

    return-object v0
.end method

.method public tabletGetGroupAssignments()Ljava/util/Map;
    .locals 1

    iget-object v0, p0, Lcom/godot/game/ModsPage;->loadedSnapshot:Lcom/godot/game/ModsPage$LoadedMods;

    if-eqz v0, :cond_0

    iget-object v0, v0, Lcom/godot/game/ModsPage$LoadedMods;->groupAssignments:Ljava/util/Map;

    return-object v0

    :cond_0
    invoke-static {}, Ljava/util/Collections;->emptyMap()Ljava/util/Map;

    move-result-object v0

    return-object v0
.end method

.method public tabletGroupIdForEntry(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)Ljava/lang/String;
    .locals 3
    .param p1, "entry"    # Lcom/godot/game/ExtraSettingsRepository$ModEntry;

    if-eqz p1, :cond_0

    iget-object v0, p0, Lcom/godot/game/ModsPage;->loadedSnapshot:Lcom/godot/game/ModsPage$LoadedMods;

    if-eqz v0, :cond_0

    new-instance v1, Ljava/util/LinkedHashSet;

    iget-object v2, v0, Lcom/godot/game/ModsPage$LoadedMods;->userGroups:Ljava/util/List;

    invoke-direct {v1, v2}, Ljava/util/LinkedHashSet;-><init>(Ljava/util/Collection;)V

    iget-object v0, v0, Lcom/godot/game/ModsPage$LoadedMods;->groupAssignments:Ljava/util/Map;

    invoke-direct {p0, p1, v1, v0}, Lcom/godot/game/ModsPage;->groupIdForEntry(Lcom/godot/game/ExtraSettingsRepository$ModEntry;Ljava/util/Set;Ljava/util/Map;)Ljava/lang/String;

    move-result-object v0

    return-object v0

    :cond_0
    const-string v0, ""

    return-object v0
.end method

.method public tabletGroupLabel(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;
    .locals 0
    .param p1, "groupId"    # Ljava/lang/String;
    .param p2, "fallback"    # Ljava/lang/String;

    invoke-direct {p0, p1, p2}, Lcom/godot/game/ModsPage;->groupLabel(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;

    move-result-object p1

    return-object p1
.end method

.method public tabletNormalizeGroupId(Ljava/lang/String;)Ljava/lang/String;
    .locals 0
    .param p1, "groupName"    # Ljava/lang/String;

    invoke-direct {p0, p1}, Lcom/godot/game/ModsPage;->normalizeGroupId(Ljava/lang/String;)Ljava/lang/String;

    move-result-object p1

    return-object p1
.end method

.method public tabletIsLibraryLike(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)Z
    .locals 0
    .param p1, "entry"    # Lcom/godot/game/ExtraSettingsRepository$ModEntry;

    invoke-direct {p0, p1}, Lcom/godot/game/ModsPage;->isLibraryLike(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)Z

    move-result p1

    return p1
.end method

.method public tabletIsMissingPayload(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)Z
    .locals 0
    .param p1, "entry"    # Lcom/godot/game/ExtraSettingsRepository$ModEntry;

    invoke-direct {p0, p1}, Lcom/godot/game/ModsPage;->isMissingPayload(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)Z

    move-result p1

    return p1
.end method

.method public tabletDisplayNameFor(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)Ljava/lang/String;
    .locals 0
    .param p1, "entry"    # Lcom/godot/game/ExtraSettingsRepository$ModEntry;

    invoke-direct {p0, p1}, Lcom/godot/game/ModsPage;->displayNameFor(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)Ljava/lang/String;

    move-result-object p1

    return-object p1
.end method

.method public tabletDisplayCategory(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)Ljava/lang/String;
    .locals 0
    .param p1, "entry"    # Lcom/godot/game/ExtraSettingsRepository$ModEntry;

    invoke-direct {p0, p1}, Lcom/godot/game/ModsPage;->displayCategory(Lcom/godot/game/ExtraSettingsRepository$ModEntry;)Ljava/lang/String;

    move-result-object p1

    return-object p1
.end method"""
    c = replace_once(c, old_profiles_click_none, new_profiles_click_none, 'ModsPage.showProfilesMenu click & bridges')

    old_mods_dialog_desc = """    invoke-virtual {v0, v3}, Ljava/lang/StringBuilder;->append(C)Ljava/lang/StringBuilder;

    move-result-object v3

    iget-object v4, p1, Lcom/godot/game/ExtraSettingsRepository$ModEntry;->description:Ljava/lang/String;

    invoke-virtual {v3, v4}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;"""
    new_mods_dialog_desc = """    invoke-virtual {v0, v3}, Ljava/lang/StringBuilder;->append(C)Ljava/lang/StringBuilder;

    move-result-object v3

    iget-object v4, p1, Lcom/godot/game/ExtraSettingsRepository$ModEntry;->description:Ljava/lang/String;

    invoke-static {v4}, Lcom/godot/game/TabletUiHelper;->formatWorkshopDetailDescription(Ljava/lang/String;)Ljava/lang/String;

    move-result-object v4

    invoke-virtual {v3, v4}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;"""
    c = replace_once(c, old_mods_dialog_desc, new_mods_dialog_desc, 'ModsPage detail dialog BBCode cleanup')

    with open(p, 'w', encoding='utf-8') as f:
        f.write(c)

    # Also clean cached Workshop BBCode from installed ModEntry descriptions in ModsPage$ModViewHolder (both portrait & landscape)
    mvh_path = os.path.join(classes11, 'ModsPage$ModViewHolder.smali')
    with open(mvh_path, 'r', encoding='utf-8') as f:
        mvh = f.read()
    old_mvh_desc = """    :cond_2
    iget-object v7, v1, Lcom/godot/game/ExtraSettingsRepository$ModEntry;->description:Ljava/lang/String;

    :goto_0"""
    new_mvh_desc = """    :cond_2
    iget-object v7, v1, Lcom/godot/game/ExtraSettingsRepository$ModEntry;->description:Ljava/lang/String;

    invoke-static {v7}, Lcom/godot/game/TabletUiHelper;->formatWorkshopDetailDescription(Ljava/lang/String;)Ljava/lang/String;

    move-result-object v7

    :goto_0"""
    mvh = replace_once(mvh, old_mvh_desc, new_mvh_desc, 'ModsPage$ModViewHolder description BBCode cleanup')

    old_mvh_long = """    iget-object v7, v0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    iget-object v8, v1, Lcom/godot/game/ExtraSettingsRepository$ModEntry;->description:Ljava/lang/String;

    invoke-static {v7, v8}, Lcom/godot/game/ModsPage;->-$$Nest$misLongDescription(Lcom/godot/game/ModsPage;Ljava/lang/String;)Z"""
    new_mvh_long = """    iget-object v7, v0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    iget-object v8, v1, Lcom/godot/game/ExtraSettingsRepository$ModEntry;->description:Ljava/lang/String;

    invoke-static {v8}, Lcom/godot/game/TabletUiHelper;->formatWorkshopDetailDescription(Ljava/lang/String;)Ljava/lang/String;

    move-result-object v8

    invoke-static {v7, v8}, Lcom/godot/game/ModsPage;->-$$Nest$misLongDescription(Lcom/godot/game/ModsPage;Ljava/lang/String;)Z"""
    mvh = replace_once(mvh, old_mvh_long, new_mvh_long, 'ModsPage$ModViewHolder isLongDescription BBCode cleanup')

    # O-3: On wide multi-column grid, open full mod description in a clean modal dialog instead of stretching the grid row
    old_mvh_more = """    .line 2403
    iget-object v0, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    invoke-static {v0}, Lcom/godot/game/ModsPage;->-$$Nest$fgetfullDescriptionModIds(Lcom/godot/game/ModsPage;)Ljava/util/Set;"""
    new_mvh_more = """    .line 2403
    iget-object v0, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    iget-object v1, v0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v1}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v2

    if-eqz v2, :cond_mvh_inline_more

    invoke-static {v1, p1}, Lcom/godot/game/TabletModAssistantHelper;->showModDescriptionDialog(Landroid/content/Context;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V

    return-void

    :cond_mvh_inline_more
    invoke-static {v0}, Lcom/godot/game/ModsPage;->-$$Nest$fgetfullDescriptionModIds(Lcom/godot/game/ModsPage;)Ljava/util/Set;"""
    mvh = replace_once(mvh, old_mvh_more, new_mvh_more, 'ModsPage$ModViewHolder wide dialog show_more')

    # Wide 2-col card: skip null details/handle, bind TabletModsPageLayout card + dialog click + keep long-press multi-select
    old_mvh_bind_details = """    .line 2296
    if-eqz v5, :cond_2

    .line 2297
    invoke-direct {p0, p2, v2}, Lcom/godot/game/ModsPage$ModViewHolder;->rebuildDetails(Lcom/godot/game/ExtraSettingsRepository$ModEntry;Z)V

    goto :goto_1

    .line 2300
    :cond_2
    iget-object v2, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    iget-object v7, p0, Lcom/godot/game/ModsPage$ModViewHolder;->details:Landroid/widget/LinearLayout;

    invoke-static {v2, v7, v3}, Lcom/godot/game/ModsPage;->-$$Nest$msetDetailsExpandedImmediately(Lcom/godot/game/ModsPage;Landroid/view/View;Z)V

    .line 2302
    :goto_1
    new-instance v2, Lcom/godot/game/ModsPage$ModViewHolder$$ExternalSyntheticLambda10;

    invoke-direct {v2, p0, p2}, Lcom/godot/game/ModsPage$ModViewHolder$$ExternalSyntheticLambda10;-><init>(Lcom/godot/game/ModsPage$ModViewHolder;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V

    .line 2309
    .local v2, "itemClick":Landroid/view/View$OnClickListener;
    iget-object v3, p0, Lcom/godot/game/ModsPage$ModViewHolder;->card:Lcom/google/android/material/card/MaterialCardView;

    invoke-virtual {v3, v2}, Lcom/google/android/material/card/MaterialCardView;->setOnClickListener(Landroid/view/View$OnClickListener;)V

    .line 2310
    iget-object v3, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    invoke-static {v3, p1}, Lcom/godot/game/ModsPage;->-$$Nest$mfindBucket(Lcom/godot/game/ModsPage;Ljava/lang/String;)Lcom/godot/game/ModsPage$ModGroupBucket;

    move-result-object v3

    .line 2311
    .local v3, "bucket":Lcom/godot/game/ModsPage$ModGroupBucket;
    iget-object v7, p0, Lcom/godot/game/ModsPage$ModViewHolder;->handle:Landroid/widget/ImageView;

    new-instance v8, Lcom/godot/game/ModsPage$ModViewHolder$$ExternalSyntheticLambda11;

    invoke-direct {v8, p0, v3, p2}, Lcom/godot/game/ModsPage$ModViewHolder$$ExternalSyntheticLambda11;-><init>(Lcom/godot/game/ModsPage$ModViewHolder;Lcom/godot/game/ModsPage$ModGroupBucket;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V

    invoke-virtual {v7, v8}, Landroid/widget/ImageView;->setOnLongClickListener(Landroid/view/View$OnLongClickListener;)V

    .line 2312
    iget-object v7, p0, Lcom/godot/game/ModsPage$ModViewHolder;->handle:Landroid/widget/ImageView;

    new-instance v8, Lcom/godot/game/ModsPage$ModViewHolder$$ExternalSyntheticLambda1;

    invoke-direct {v8, p0, p2}, Lcom/godot/game/ModsPage$ModViewHolder$$ExternalSyntheticLambda1;-><init>(Lcom/godot/game/ModsPage$ModViewHolder;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V

    invoke-virtual {v7, v8}, Landroid/widget/ImageView;->setOnClickListener(Landroid/view/View$OnClickListener;)V"""
    new_mvh_bind_details = """    .line 2296
    iget-object v7, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    iget-object v8, v7, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v8}, Lcom/godot/game/TabletModsPageLayout;->useTabletCards(Landroid/content/Context;)Z

    move-result v8

    if-eqz v8, :cond_mvh_legacy_bind

    iget-object v2, p0, Lcom/godot/game/ModsPage$ModViewHolder;->card:Lcom/google/android/material/card/MaterialCardView;

    move-object v0, v7

    move v3, v1

    move-object v1, v2

    move-object v2, p2

    move v5, v6

    invoke-static/range {v0 .. v5}, Lcom/godot/game/TabletModsPageLayout;->bindWideModCard(Lcom/godot/game/ModsPage;Lcom/google/android/material/card/MaterialCardView;Lcom/godot/game/ExtraSettingsRepository$ModEntry;ZZZ)V

    goto :goto_mvh_long_click

    :cond_mvh_legacy_bind
    if-eqz v5, :cond_2

    .line 2297
    invoke-direct {p0, p2, v2}, Lcom/godot/game/ModsPage$ModViewHolder;->rebuildDetails(Lcom/godot/game/ExtraSettingsRepository$ModEntry;Z)V

    goto :goto_1

    .line 2300
    :cond_2
    iget-object v2, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    iget-object v7, p0, Lcom/godot/game/ModsPage$ModViewHolder;->details:Landroid/widget/LinearLayout;

    invoke-static {v2, v7, v3}, Lcom/godot/game/ModsPage;->-$$Nest$msetDetailsExpandedImmediately(Lcom/godot/game/ModsPage;Landroid/view/View;Z)V

    .line 2302
    :goto_1
    new-instance v2, Lcom/godot/game/ModsPage$ModViewHolder$$ExternalSyntheticLambda10;

    invoke-direct {v2, p0, p2}, Lcom/godot/game/ModsPage$ModViewHolder$$ExternalSyntheticLambda10;-><init>(Lcom/godot/game/ModsPage$ModViewHolder;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V

    .line 2309
    .local v2, "itemClick":Landroid/view/View$OnClickListener;
    iget-object v3, p0, Lcom/godot/game/ModsPage$ModViewHolder;->card:Lcom/google/android/material/card/MaterialCardView;

    invoke-virtual {v3, v2}, Lcom/google/android/material/card/MaterialCardView;->setOnClickListener(Landroid/view/View$OnClickListener;)V

    .line 2310
    iget-object v3, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    invoke-static {v3, p1}, Lcom/godot/game/ModsPage;->-$$Nest$mfindBucket(Lcom/godot/game/ModsPage;Ljava/lang/String;)Lcom/godot/game/ModsPage$ModGroupBucket;

    move-result-object v3

    .line 2311
    .local v3, "bucket":Lcom/godot/game/ModsPage$ModGroupBucket;
    iget-object v7, p0, Lcom/godot/game/ModsPage$ModViewHolder;->handle:Landroid/widget/ImageView;

    new-instance v8, Lcom/godot/game/ModsPage$ModViewHolder$$ExternalSyntheticLambda11;

    invoke-direct {v8, p0, v3, p2}, Lcom/godot/game/ModsPage$ModViewHolder$$ExternalSyntheticLambda11;-><init>(Lcom/godot/game/ModsPage$ModViewHolder;Lcom/godot/game/ModsPage$ModGroupBucket;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V

    invoke-virtual {v7, v8}, Landroid/widget/ImageView;->setOnLongClickListener(Landroid/view/View$OnLongClickListener;)V

    .line 2312
    iget-object v7, p0, Lcom/godot/game/ModsPage$ModViewHolder;->handle:Landroid/widget/ImageView;

    new-instance v8, Lcom/godot/game/ModsPage$ModViewHolder$$ExternalSyntheticLambda1;

    invoke-direct {v8, p0, p2}, Lcom/godot/game/ModsPage$ModViewHolder$$ExternalSyntheticLambda1;-><init>(Lcom/godot/game/ModsPage$ModViewHolder;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V

    invoke-virtual {v7, v8}, Landroid/widget/ImageView;->setOnClickListener(Landroid/view/View$OnClickListener;)V

    :goto_mvh_long_click"""
    mvh = replace_once(mvh, old_mvh_bind_details, new_mvh_bind_details, 'ModsPage$ModViewHolder bind wide delegate')

    # Guard applyExpandState when details == null
    old_mvh_expand = """    .line 2363
    if-nez p1, :cond_0

    .line 2364
    return-void"""
    new_mvh_expand = """    .line 2363
    if-eqz p1, :cond_expand_ret

    iget-object v0, p0, Lcom/godot/game/ModsPage$ModViewHolder;->details:Landroid/widget/LinearLayout;

    if-nez v0, :cond_0

    :cond_expand_ret
    return-void"""
    mvh = replace_once(mvh, old_mvh_expand, new_mvh_expand, 'ModsPage$ModViewHolder applyExpandState null guard')

    # Guard applySelectionState for wide 2-col card (no details)
    old_mvh_sel = """    .line 2351
    iget-object v2, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    invoke-static {v2}, Lcom/godot/game/ModsPage;->-$$Nest$fgetexpandedModIds(Lcom/godot/game/ModsPage;)Ljava/util/Set;"""
    new_mvh_sel = """    iget-object v2, p0, Lcom/godot/game/ModsPage$ModViewHolder;->details:Landroid/widget/LinearLayout;

    if-nez v2, :cond_sel_legacy

    iget-object v2, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    iget-object v3, p0, Lcom/godot/game/ModsPage$ModViewHolder;->card:Lcom/google/android/material/card/MaterialCardView;

    invoke-static {v2, v3, p1, v0}, Lcom/godot/game/TabletModsPageLayout;->updateWideCardSelection(Lcom/godot/game/ModsPage;Lcom/google/android/material/card/MaterialCardView;Lcom/godot/game/ExtraSettingsRepository$ModEntry;Z)V

    return-void

    :cond_sel_legacy
    .line 2351
    iget-object v2, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    invoke-static {v2}, Lcom/godot/game/ModsPage;->-$$Nest$fgetexpandedModIds(Lcom/godot/game/ModsPage;)Ljava/util/Set;"""
    mvh = replace_once(mvh, old_mvh_sel, new_mvh_sel, 'ModsPage$ModViewHolder applySelectionState wide delegate')

    # Refresh wide sidebar counts + haptics + auto-enable prerequisites when per-card switch changes
    old_mvh_switch_warn = """    .line 2287
    iget-object v0, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    invoke-static {v0}, Lcom/godot/game/ModsPage;->-$$Nest$mupdateWarningBadge(Lcom/godot/game/ModsPage;)V"""
    new_mvh_switch_warn = """    .line 2287
    iget-object v0, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    invoke-static {v0}, Lcom/godot/game/ModsPage;->-$$Nest$mupdateWarningBadge(Lcom/godot/game/ModsPage;)V

    iget-object v0, p0, Lcom/godot/game/ModsPage$ModViewHolder;->this$0:Lcom/godot/game/ModsPage;

    iget-object v2, v0, Lcom/godot/game/ModsPage;->context:Landroid/content/Context;

    invoke-static {v2}, Lcom/godot/game/TabletHaptics;->vibrateToggle(Landroid/content/Context;)V

    if-eqz p4, :cond_skip_auto_deps

    invoke-static {v0, p2}, Lcom/godot/game/TabletModAssistantHelper;->onModEnabledCheckDeps(Lcom/godot/game/ModsPage;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V

    :cond_skip_auto_deps
    invoke-static {v0}, Lcom/godot/game/TabletModsPageLayout;->refreshWideSidebarCounts(Lcom/godot/game/ModsPage;)V"""
    mvh = replace_once(mvh, old_mvh_switch_warn, new_mvh_switch_warn, 'ModsPage$ModViewHolder switch refreshWideSidebarCounts')

    with open(mvh_path, 'w', encoding='utf-8') as f:
        f.write(mvh)

    # 最终渲染兜底：提交给列表适配器前按 modId 去重，避免同一 MOD 显示两张卡片
    adapter_path = os.path.join(classes11, 'ModsPage$ModsListAdapter.smali')
    with open(adapter_path, 'r', encoding='utf-8') as f:
        adapter = f.read()
    old_submit_head = """    .line 2032
    .local p1, "next":Ljava/util/List;, "Ljava/util/List<Lcom/godot/game/ModsPage$ListItem;>;"
    new-instance v0, Ljava/util/ArrayList;"""
    new_submit_head = """    .line 2032
    .local p1, "next":Ljava/util/List;, "Ljava/util/List<Lcom/godot/game/ModsPage$ListItem;>;"
    invoke-static {p1}, Lcom/godot/game/TabletModsPageLayout;->dedupeListItemList(Ljava/util/List;)V

    new-instance v0, Ljava/util/ArrayList;"""
    adapter = replace_once(adapter, old_submit_head, new_submit_head, 'ModsPage$ModsListAdapter submit dedupe') if 'dedupeListItemList' not in adapter else adapter
    with open(adapter_path, 'w', encoding='utf-8') as f:
        f.write(adapter)

    print("ModsPage.smali & ModsPage$ModViewHolder.smali & ModsListAdapter.smali patched.")


def patch_version_manager_page(classes11):
    print("\n=== 6. Patching GameVersionManagerPage.smali (Master-Detail Dual-Pane Workspace) ===")
    p = os.path.join(classes11, 'GameVersionManagerPage.smali')
    with open(p, 'r', encoding='utf-8') as f:
        c = f.read()

    # 1. Add tabletDetailPane & tabletMasterList fields
    c = replace_once(
        c,
        '.field private final releaseRepository:Lcom/godot/game/CompatPackReleaseRepository;',
        """.field private final releaseRepository:Lcom/godot/game/CompatPackReleaseRepository;

.field public tabletDetailPane:Landroid/widget/LinearLayout;

.field public tabletMasterList:Landroid/widget/LinearLayout;""",
        'GameVersionManagerPage fields',
    )

    # 2. Hook build(): in wide layout, use TabletVersionManagerLayout.buildWideShell(context, tabContent)
    old_build_tabs = """    iget-object v0, v7, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v0}, Lcom/godot/game/ExtraSettingsUi;->vertical(Landroid/content/Context;)Landroid/widget/LinearLayout;

    move-result-object v6

    .line 112
    .local v6, "tabContent":Landroid/widget/LinearLayout;
    move-object/from16 v0, p0

    move-object v1, v6

    move-object v2, v11

    move-object v3, v12

    move-object v4, v13

    move-object v5, v14

    move-object v7, v6

    .end local v6    # "tabContent":Landroid/widget/LinearLayout;
    .local v7, "tabContent":Landroid/widget/LinearLayout;
    move-object v6, v15

    invoke-direct/range {v0 .. v6}, Lcom/godot/game/GameVersionManagerPage;->buildSegmentedTabs(Landroid/widget/LinearLayout;Lcom/godot/game/PayloadManager$Status;Ljava/util/List;Ljava/util/List;Ljava/util/List;Lcom/godot/game/LaunchProfileManager$LaunchProfile;)Landroid/view/View;

    move-result-object v0

    invoke-static {v10, v0}, Lcom/godot/game/ExtraSettingsUi;->addSmallSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 113
    invoke-static {v10, v7}, Lcom/godot/game/ExtraSettingsUi;->addSmallSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 114
    move-object/from16 v0, p0

    move-object v1, v7

    invoke-direct/range {v0 .. v6}, Lcom/godot/game/GameVersionManagerPage;->populateTabContent(Landroid/widget/LinearLayout;Lcom/godot/game/PayloadManager$Status;Ljava/util/List;Ljava/util/List;Ljava/util/List;Lcom/godot/game/LaunchProfileManager$LaunchProfile;)V

    .line 116
    new-instance v0, Landroid/widget/FrameLayout$LayoutParams;

    const/4 v1, -0x1

    invoke-direct {v0, v1, v1}, Landroid/widget/FrameLayout$LayoutParams;-><init>(II)V

    invoke-virtual {v8, v9, v0}, Landroid/widget/FrameLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    .line 117
    return-object v8"""

    new_build_tabs = """    iget-object v0, v7, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v0}, Lcom/godot/game/ExtraSettingsUi;->vertical(Landroid/content/Context;)Landroid/widget/LinearLayout;

    move-result-object v6

    .line 112
    .local v6, "tabContent":Landroid/widget/LinearLayout;
    const/4 v0, 0x0

    iput-object v0, v7, Lcom/godot/game/GameVersionManagerPage;->tabletMasterList:Landroid/widget/LinearLayout;

    iput-object v0, v7, Lcom/godot/game/GameVersionManagerPage;->tabletDetailPane:Landroid/widget/LinearLayout;

    iget-object v1, v7, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v1}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v1

    if-eqz v1, :cond_vm_port_shell

    iget-object v0, v7, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v0, v6}, Lcom/godot/game/TabletVersionManagerLayout;->buildWideShell(Landroid/content/Context;Landroid/widget/LinearLayout;)Lcom/godot/game/TabletVersionManagerLayout$WideShellRefs;

    move-result-object v8

    iget-object v0, v8, Lcom/godot/game/TabletVersionManagerLayout$WideShellRefs;->masterList:Landroid/widget/LinearLayout;

    iput-object v0, v7, Lcom/godot/game/GameVersionManagerPage;->tabletMasterList:Landroid/widget/LinearLayout;

    iget-object v0, v8, Lcom/godot/game/TabletVersionManagerLayout$WideShellRefs;->detailPane:Landroid/widget/LinearLayout;

    iput-object v0, v7, Lcom/godot/game/GameVersionManagerPage;->tabletDetailPane:Landroid/widget/LinearLayout;

    move-object/from16 v0, p0

    move-object v1, v6

    move-object v2, v11

    move-object v3, v12

    move-object v4, v13

    move-object v5, v14

    move-object v7, v6

    move-object v6, v15

    invoke-direct/range {v0 .. v6}, Lcom/godot/game/GameVersionManagerPage;->buildSegmentedTabs(Landroid/widget/LinearLayout;Lcom/godot/game/PayloadManager$Status;Ljava/util/List;Ljava/util/List;Ljava/util/List;Lcom/godot/game/LaunchProfileManager$LaunchProfile;)Landroid/view/View;

    move-result-object v0

    invoke-static {v8, v0}, Lcom/godot/game/TabletVersionManagerLayout;->attachHeaderTabs(Lcom/godot/game/TabletVersionManagerLayout$WideShellRefs;Landroid/view/View;)V

    move-object/from16 v0, p0

    move-object v1, v7

    invoke-direct/range {v0 .. v6}, Lcom/godot/game/GameVersionManagerPage;->populateTabContent(Landroid/widget/LinearLayout;Lcom/godot/game/PayloadManager$Status;Ljava/util/List;Ljava/util/List;Ljava/util/List;Lcom/godot/game/LaunchProfileManager$LaunchProfile;)V

    iget-object v0, v8, Lcom/godot/game/TabletVersionManagerLayout$WideShellRefs;->root:Landroid/view/View;

    return-object v0

    :cond_vm_port_shell
    move-object/from16 v0, p0

    move-object v1, v6

    move-object v2, v11

    move-object v3, v12

    move-object v4, v13

    move-object v5, v14

    move-object v7, v6

    move-object v6, v15

    invoke-direct/range {v0 .. v6}, Lcom/godot/game/GameVersionManagerPage;->buildSegmentedTabs(Landroid/widget/LinearLayout;Lcom/godot/game/PayloadManager$Status;Ljava/util/List;Ljava/util/List;Ljava/util/List;Lcom/godot/game/LaunchProfileManager$LaunchProfile;)Landroid/view/View;

    move-result-object v0

    invoke-static {v10, v0}, Lcom/godot/game/ExtraSettingsUi;->addSmallSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 113
    invoke-static {v10, v7}, Lcom/godot/game/ExtraSettingsUi;->addSmallSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 114
    move-object/from16 v0, p0

    move-object v1, v7

    invoke-direct/range {v0 .. v6}, Lcom/godot/game/GameVersionManagerPage;->populateTabContent(Landroid/widget/LinearLayout;Lcom/godot/game/PayloadManager$Status;Ljava/util/List;Ljava/util/List;Ljava/util/List;Lcom/godot/game/LaunchProfileManager$LaunchProfile;)V

    .line 116
    new-instance v0, Landroid/widget/FrameLayout$LayoutParams;

    const/4 v1, -0x1

    invoke-direct {v0, v1, v1}, Landroid/widget/FrameLayout$LayoutParams;-><init>(II)V

    invoke-virtual {v8, v9, v0}, Landroid/widget/FrameLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    .line 117
    return-object v8"""

    c = replace_once(c, old_build_tabs, new_build_tabs, 'GameVersionManagerPage.build wide shell')

    # 3. Auto-select active/first row at the end of populateTabContent
    old_pop_tab = """    if-ne v0, v1, :cond_0

    .line 189
    invoke-direct {p0, p1, p2, p3, p6}, Lcom/godot/game/GameVersionManagerPage;->populatePayloadsTab(Landroid/widget/LinearLayout;Lcom/godot/game/PayloadManager$Status;Ljava/util/List;Lcom/godot/game/LaunchProfileManager$LaunchProfile;)V

    .line 190
    return-void

    .line 192
    :cond_0
    sget v0, Lcom/godot/game/GameVersionManagerPage;->lastSelectedTab:I

    const/4 v1, 0x3

    if-ne v0, v1, :cond_1

    .line 193
    invoke-direct {p0, p1, p5, p6}, Lcom/godot/game/GameVersionManagerPage;->populateCompatTab(Landroid/widget/LinearLayout;Ljava/util/List;Lcom/godot/game/LaunchProfileManager$LaunchProfile;)V

    .line 194
    return-void

    .line 196
    :cond_1
    move-object v0, p0

    move-object v1, p1

    move-object v2, p3

    move-object v3, p4

    move-object v4, p5

    move-object v5, p6

    invoke-direct/range {v0 .. v5}, Lcom/godot/game/GameVersionManagerPage;->populateProfilesTab(Landroid/widget/LinearLayout;Ljava/util/List;Ljava/util/List;Ljava/util/List;Lcom/godot/game/LaunchProfileManager$LaunchProfile;)V

    .line 197
    return-void"""

    new_pop_tab = """    if-ne v0, v1, :cond_0

    .line 189
    invoke-direct {p0, p1, p2, p3, p6}, Lcom/godot/game/GameVersionManagerPage;->populatePayloadsTab(Landroid/widget/LinearLayout;Lcom/godot/game/PayloadManager$Status;Ljava/util/List;Lcom/godot/game/LaunchProfileManager$LaunchProfile;)V

    goto :goto_vm_tab_done

    .line 192
    :cond_0
    sget v0, Lcom/godot/game/GameVersionManagerPage;->lastSelectedTab:I

    const/4 v1, 0x3

    if-ne v0, v1, :cond_1

    .line 193
    invoke-direct {p0, p1, p5, p6}, Lcom/godot/game/GameVersionManagerPage;->populateCompatTab(Landroid/widget/LinearLayout;Ljava/util/List;Lcom/godot/game/LaunchProfileManager$LaunchProfile;)V

    goto :goto_vm_tab_done

    .line 196
    :cond_1
    move-object v0, p0

    move-object v1, p1

    move-object v2, p3

    move-object v3, p4

    move-object v4, p5

    move-object v5, p6

    invoke-direct/range {v0 .. v5}, Lcom/godot/game/GameVersionManagerPage;->populateProfilesTab(Landroid/widget/LinearLayout;Ljava/util/List;Ljava/util/List;Ljava/util/List;Lcom/godot/game/LaunchProfileManager$LaunchProfile;)V

    :goto_vm_tab_done
    iget-object v0, p0, Lcom/godot/game/GameVersionManagerPage;->tabletMasterList:Landroid/widget/LinearLayout;

    if-eqz v0, :cond_vm_no_autoselect

    iget-object v1, p0, Lcom/godot/game/GameVersionManagerPage;->tabletDetailPane:Landroid/widget/LinearLayout;

    if-eqz v1, :cond_vm_no_autoselect

    iget-object v2, p0, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v2, v0, v1}, Lcom/godot/game/TabletVersionManagerLayout;->autoSelectMasterRow(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/widget/LinearLayout;)V

    :cond_vm_no_autoselect
    return-void"""

    c = replace_once(c, old_pop_tab, new_pop_tab, 'GameVersionManagerPage.populateTabContent autoSelect')

    # 4. Style selectable rows in populateProfilesTab, populatePayloadsTab, buildCompatPackGroup
    old_prof_item = """    invoke-direct/range {v0 .. v5}, Lcom/godot/game/GameVersionManagerPage;->listItem(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Landroid/view/View$OnClickListener;)Landroid/view/View;

    move-result-object v0

    invoke-static {v7, v0}, Lcom/godot/game/ExtraSettingsUi;->addSmallSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 231
    .end local v12    # "profile":Lcom/godot/game/LaunchProfileManager$LaunchProfile;"""

    new_prof_item = """    invoke-direct/range {v0 .. v5}, Lcom/godot/game/GameVersionManagerPage;->listItem(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Landroid/view/View$OnClickListener;)Landroid/view/View;

    move-result-object v0

    iget-object v1, v6, Lcom/godot/game/GameVersionManagerPage;->tabletMasterList:Landroid/widget/LinearLayout;

    if-eqz v1, :cond_skip_prof_style

    iget-object v1, v6, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v1, v0, v15}, Lcom/godot/game/TabletVersionManagerLayout;->styleSelectableRow(Landroid/content/Context;Landroid/view/View;Z)V

    :cond_skip_prof_style
    invoke-static {v7, v0}, Lcom/godot/game/ExtraSettingsUi;->addSmallSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 231
    .end local v12    # "profile":Lcom/godot/game/LaunchProfileManager$LaunchProfile;"""

    c = replace_once(c, old_prof_item, new_prof_item, 'GameVersionManagerPage.populateProfilesTab styleRow')

    old_pay_item = """    invoke-direct/range {v0 .. v5}, Lcom/godot/game/GameVersionManagerPage;->listItem(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Landroid/view/View$OnClickListener;)Landroid/view/View;

    move-result-object v0

    invoke-static {v7, v0}, Lcom/godot/game/ExtraSettingsUi;->addSmallSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 267
    .end local v16    # "payload":Lcom/godot/game/LaunchProfileManager$GamePayload;
    .end local v18    # "selected":Z"""

    new_pay_item = """    invoke-direct/range {v0 .. v5}, Lcom/godot/game/GameVersionManagerPage;->listItem(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Landroid/view/View$OnClickListener;)Landroid/view/View;

    move-result-object v0

    iget-object v1, v6, Lcom/godot/game/GameVersionManagerPage;->tabletMasterList:Landroid/widget/LinearLayout;

    if-eqz v1, :cond_skip_pay_style

    iget-object v1, v6, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    move/from16 v2, v18

    invoke-static {v1, v0, v2}, Lcom/godot/game/TabletVersionManagerLayout;->styleSelectableRow(Landroid/content/Context;Landroid/view/View;Z)V

    :cond_skip_pay_style
    invoke-static {v7, v0}, Lcom/godot/game/ExtraSettingsUi;->addSmallSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 267
    .end local v16    # "payload":Lcom/godot/game/LaunchProfileManager$GamePayload;
    .end local v18    # "selected":Z"""

    c = replace_once(c, old_pay_item, new_pay_item, 'GameVersionManagerPage.populatePayloadsTab styleRow')

    old_compat_item = """    invoke-direct/range {v0 .. v6}, Lcom/godot/game/GameVersionManagerPage;->listItem(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Landroid/view/View$OnClickListener;Landroid/text/TextUtils$TruncateAt;)Landroid/view/View;

    move-result-object v0

    .line 370
    .local v0, "targetItem":Landroid/view/View;"""

    new_compat_item = """    invoke-direct/range {v0 .. v6}, Lcom/godot/game/GameVersionManagerPage;->listItem(ILjava/lang/String;Ljava/lang/String;Ljava/lang/String;Landroid/view/View$OnClickListener;Landroid/text/TextUtils$TruncateAt;)Landroid/view/View;

    move-result-object v0

    iget-object v1, v7, Lcom/godot/game/GameVersionManagerPage;->tabletMasterList:Landroid/widget/LinearLayout;

    if-eqz v1, :cond_skip_compat_style

    iget-object v1, v7, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    move/from16 v2, v20

    invoke-static {v1, v0, v2}, Lcom/godot/game/TabletVersionManagerLayout;->styleSelectableRow(Landroid/content/Context;Landroid/view/View;Z)V

    :cond_skip_compat_style
    .line 370
    .local v0, "targetItem":Landroid/view/View;"""

    c = replace_once(c, old_compat_item, new_compat_item, 'GameVersionManagerPage.buildCompatPackGroup styleRow')

    old_compat_group_ret = """    invoke-virtual {v13, v1}, Lcom/google/android/material/button/MaterialButton;->setOnClickListener(Landroid/view/View$OnClickListener;)V

    .line 392
    return-object v9"""

    new_compat_group_ret = """    invoke-virtual {v13, v1}, Lcom/google/android/material/button/MaterialButton;->setOnClickListener(Landroid/view/View$OnClickListener;)V

    iget-object v2, v7, Lcom/godot/game/GameVersionManagerPage;->tabletMasterList:Landroid/widget/LinearLayout;

    if-eqz v2, :cond_skip_compat_card

    iget-object v2, v7, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v2, v9}, Lcom/godot/game/TabletVersionManagerLayout;->wrapCompatGroupInCard(Landroid/content/Context;Landroid/view/View;)V

    :cond_skip_compat_card
    .line 392
    return-object v9"""

    c = replace_once(c, old_compat_group_ret, new_compat_group_ret, 'GameVersionManagerPage.buildCompatPackGroup card wrap')

    # 5. Highlight clicked master item in click lambdas
    c = replace_once(
        c,
        """.method private synthetic lambda$populateProfilesTab$2(Lcom/godot/game/LaunchProfileManager$LaunchProfile;Lcom/godot/game/CompatPackManager$CompatPack;ZLandroid/view/View;)V
    .locals 0
    .param p1, "profile"    # Lcom/godot/game/LaunchProfileManager$LaunchProfile;
    .param p2, "pack"    # Lcom/godot/game/CompatPackManager$CompatPack;
    .param p3, "selected"    # Z
    .param p4, "v"    # Landroid/view/View;

    .line 229
    invoke-direct {p0, p1, p2, p3}, Lcom/godot/game/GameVersionManagerPage;->showProfileSheet(Lcom/godot/game/LaunchProfileManager$LaunchProfile;Lcom/godot/game/CompatPackManager$CompatPack;Z)V""",
        """.method private synthetic lambda$populateProfilesTab$2(Lcom/godot/game/LaunchProfileManager$LaunchProfile;Lcom/godot/game/CompatPackManager$CompatPack;ZLandroid/view/View;)V
    .locals 2
    .param p1, "profile"    # Lcom/godot/game/LaunchProfileManager$LaunchProfile;
    .param p2, "pack"    # Lcom/godot/game/CompatPackManager$CompatPack;
    .param p3, "selected"    # Z
    .param p4, "v"    # Landroid/view/View;

    iget-object v0, p0, Lcom/godot/game/GameVersionManagerPage;->tabletMasterList:Landroid/widget/LinearLayout;

    if-eqz v0, :cond_skip_hl_prof

    iget-object v1, p0, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v1, v0, p4}, Lcom/godot/game/TabletVersionManagerLayout;->markSelectedMasterItem(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;)V

    :cond_skip_hl_prof
    .line 229
    invoke-direct {p0, p1, p2, p3}, Lcom/godot/game/GameVersionManagerPage;->showProfileSheet(Lcom/godot/game/LaunchProfileManager$LaunchProfile;Lcom/godot/game/CompatPackManager$CompatPack;Z)V""",
        'lambda$populateProfilesTab$2',
    )

    c = replace_once(
        c,
        """.method private synthetic lambda$populatePayloadsTab$7(Lcom/godot/game/LaunchProfileManager$GamePayload;ZLandroid/view/View;)V
    .locals 0
    .param p1, "payload"    # Lcom/godot/game/LaunchProfileManager$GamePayload;
    .param p2, "selected"    # Z
    .param p3, "v"    # Landroid/view/View;

    .line 265
    invoke-direct {p0, p1, p2}, Lcom/godot/game/GameVersionManagerPage;->showPayloadSheet(Lcom/godot/game/LaunchProfileManager$GamePayload;Z)V""",
        """.method private synthetic lambda$populatePayloadsTab$7(Lcom/godot/game/LaunchProfileManager$GamePayload;ZLandroid/view/View;)V
    .locals 2
    .param p1, "payload"    # Lcom/godot/game/LaunchProfileManager$GamePayload;
    .param p2, "selected"    # Z
    .param p3, "v"    # Landroid/view/View;

    iget-object v0, p0, Lcom/godot/game/GameVersionManagerPage;->tabletMasterList:Landroid/widget/LinearLayout;

    if-eqz v0, :cond_skip_hl_pay

    iget-object v1, p0, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v1, v0, p3}, Lcom/godot/game/TabletVersionManagerLayout;->markSelectedMasterItem(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;)V

    :cond_skip_hl_pay
    .line 265
    invoke-direct {p0, p1, p2}, Lcom/godot/game/GameVersionManagerPage;->showPayloadSheet(Lcom/godot/game/LaunchProfileManager$GamePayload;Z)V""",
        'lambda$populatePayloadsTab$7',
    )

    c = replace_once(
        c,
        """.method private synthetic lambda$buildCompatPackGroup$12(Lcom/godot/game/CompatPackManager$CompatPack;Landroid/view/View;)V
    .locals 0
    .param p1, "pack"    # Lcom/godot/game/CompatPackManager$CompatPack;
    .param p2, "v"    # Landroid/view/View;

    .line 367
    invoke-direct {p0, p1}, Lcom/godot/game/GameVersionManagerPage;->showCompatSheet(Lcom/godot/game/CompatPackManager$CompatPack;)V""",
        """.method private synthetic lambda$buildCompatPackGroup$12(Lcom/godot/game/CompatPackManager$CompatPack;Landroid/view/View;)V
    .locals 2
    .param p1, "pack"    # Lcom/godot/game/CompatPackManager$CompatPack;
    .param p2, "v"    # Landroid/view/View;

    iget-object v0, p0, Lcom/godot/game/GameVersionManagerPage;->tabletMasterList:Landroid/widget/LinearLayout;

    if-eqz v0, :cond_skip_hl_compat

    iget-object v1, p0, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v1, v0, p2}, Lcom/godot/game/TabletVersionManagerLayout;->markSelectedMasterItem(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;)V

    :cond_skip_hl_compat
    .line 367
    invoke-direct {p0, p1}, Lcom/godot/game/GameVersionManagerPage;->showCompatSheet(Lcom/godot/game/CompatPackManager$CompatPack;)V""",
        'lambda$buildCompatPackGroup$12',
    )

    # 6. Inline render in showProfileSheet, showPayloadSheet, showCompatSheet when tabletDetailPane != null
    c = replace_once(
        c,
        """    .line 577
    invoke-direct {p0}, Lcom/godot/game/GameVersionManagerPage;->createBottomSheetDialog()Lcom/google/android/material/bottomsheet/BottomSheetDialog;

    move-result-object v0

    .line 578
    .local v0, "dialog":Lcom/google/android/material/bottomsheet/BottomSheetDialog;""",
        """    iget-object v0, p0, Lcom/godot/game/GameVersionManagerPage;->tabletDetailPane:Landroid/widget/LinearLayout;

    if-nez v0, :cond_prof_inline_null

    invoke-direct {p0}, Lcom/godot/game/GameVersionManagerPage;->createBottomSheetDialog()Lcom/google/android/material/bottomsheet/BottomSheetDialog;

    move-result-object v0

    goto :goto_prof_dlg_ready

    :cond_prof_inline_null
    const/4 v0, 0x0

    :goto_prof_dlg_ready""",
        'showProfileSheet dialog skip',
    )
    c = replace_once(
        c,
        """    .line 605
    invoke-static {v0, v1}, Lcom/godot/game/ScrollableBottomSheet;->setContent(Lcom/google/android/material/bottomsheet/BottomSheetDialog;Landroid/widget/LinearLayout;)V

    .line 606
    invoke-virtual {v0}, Lcom/google/android/material/bottomsheet/BottomSheetDialog;->show()V""",
        """    iget-object v5, p0, Lcom/godot/game/GameVersionManagerPage;->tabletDetailPane:Landroid/widget/LinearLayout;

    if-eqz v5, :cond_prof_show_sheet

    iget-object v6, p0, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v6, v5, v1}, Lcom/godot/game/TabletVersionManagerLayout;->renderDetailContent(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/widget/LinearLayout;)V

    goto :goto_prof_done

    :cond_prof_show_sheet
    invoke-static {v0, v1}, Lcom/godot/game/ScrollableBottomSheet;->setContent(Lcom/google/android/material/bottomsheet/BottomSheetDialog;Landroid/widget/LinearLayout;)V

    invoke-virtual {v0}, Lcom/google/android/material/bottomsheet/BottomSheetDialog;->show()V

    :goto_prof_done""",
        'showProfileSheet renderDetailContent',
    )

    c = replace_once(
        c,
        """    .line 610
    move-object v7, p0

    move-object/from16 v8, p1

    invoke-direct {p0}, Lcom/godot/game/GameVersionManagerPage;->createBottomSheetDialog()Lcom/google/android/material/bottomsheet/BottomSheetDialog;

    move-result-object v9

    .line 611
    .local v9, "dialog":Lcom/google/android/material/bottomsheet/BottomSheetDialog;""",
        """    .line 610
    move-object v7, p0

    move-object/from16 v8, p1

    iget-object v0, p0, Lcom/godot/game/GameVersionManagerPage;->tabletDetailPane:Landroid/widget/LinearLayout;

    if-nez v0, :cond_pay_inline_null

    invoke-direct {p0}, Lcom/godot/game/GameVersionManagerPage;->createBottomSheetDialog()Lcom/google/android/material/bottomsheet/BottomSheetDialog;

    move-result-object v9

    goto :goto_pay_dlg_ready

    :cond_pay_inline_null
    const/4 v9, 0x0

    :goto_pay_dlg_ready

    .line 611
    .local v9, "dialog":Lcom/google/android/material/bottomsheet/BottomSheetDialog;""",
        'showPayloadSheet dialog skip',
    )
    c = replace_once(
        c,
        """    .line 646
    invoke-static {v9, v10}, Lcom/godot/game/ScrollableBottomSheet;->setContent(Lcom/google/android/material/bottomsheet/BottomSheetDialog;Landroid/widget/LinearLayout;)V

    .line 647
    invoke-virtual {v9}, Lcom/google/android/material/bottomsheet/BottomSheetDialog;->show()V""",
        """    iget-object v0, v7, Lcom/godot/game/GameVersionManagerPage;->tabletDetailPane:Landroid/widget/LinearLayout;

    if-eqz v0, :cond_pay_show_sheet

    iget-object v1, v7, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v1, v0, v10}, Lcom/godot/game/TabletVersionManagerLayout;->renderDetailContent(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/widget/LinearLayout;)V

    goto :goto_pay_done

    :cond_pay_show_sheet
    invoke-static {v9, v10}, Lcom/godot/game/ScrollableBottomSheet;->setContent(Lcom/google/android/material/bottomsheet/BottomSheetDialog;Landroid/widget/LinearLayout;)V

    invoke-virtual {v9}, Lcom/google/android/material/bottomsheet/BottomSheetDialog;->show()V

    :goto_pay_done""",
        'showPayloadSheet renderDetailContent',
    )

    c = replace_once(
        c,
        """    .line 651
    invoke-direct {p0}, Lcom/godot/game/GameVersionManagerPage;->createBottomSheetDialog()Lcom/google/android/material/bottomsheet/BottomSheetDialog;

    move-result-object v0

    .line 652
    .local v0, "dialog":Lcom/google/android/material/bottomsheet/BottomSheetDialog;""",
        """    iget-object v0, p0, Lcom/godot/game/GameVersionManagerPage;->tabletDetailPane:Landroid/widget/LinearLayout;

    if-nez v0, :cond_compat_inline_null

    invoke-direct {p0}, Lcom/godot/game/GameVersionManagerPage;->createBottomSheetDialog()Lcom/google/android/material/bottomsheet/BottomSheetDialog;

    move-result-object v0

    goto :goto_compat_dlg_ready

    :cond_compat_inline_null
    const/4 v0, 0x0

    :goto_compat_dlg_ready""",
        'showCompatSheet dialog skip',
    )
    c = replace_once(
        c,
        """    .line 677
    invoke-static {v0, v1}, Lcom/godot/game/ScrollableBottomSheet;->setContent(Lcom/google/android/material/bottomsheet/BottomSheetDialog;Landroid/widget/LinearLayout;)V

    .line 678
    invoke-virtual {v0}, Lcom/google/android/material/bottomsheet/BottomSheetDialog;->show()V""",
        """    iget-object v5, p0, Lcom/godot/game/GameVersionManagerPage;->tabletDetailPane:Landroid/widget/LinearLayout;

    if-eqz v5, :cond_compat_show_sheet

    iget-object v6, p0, Lcom/godot/game/GameVersionManagerPage;->context:Landroid/content/Context;

    invoke-static {v6, v5, v1}, Lcom/godot/game/TabletVersionManagerLayout;->renderDetailContent(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/widget/LinearLayout;)V

    goto :goto_compat_done

    :cond_compat_show_sheet
    invoke-static {v0, v1}, Lcom/godot/game/ScrollableBottomSheet;->setContent(Lcom/google/android/material/bottomsheet/BottomSheetDialog;Landroid/widget/LinearLayout;)V

    invoke-virtual {v0}, Lcom/google/android/material/bottomsheet/BottomSheetDialog;->show()V

    :goto_compat_done""",
        'showCompatSheet renderDetailContent',
    )

    # 7. Make dialog.dismiss() null-safe in all 7 sheet action lambdas
    old_dismiss = "    invoke-virtual {p1}, Lcom/google/android/material/bottomsheet/BottomSheetDialog;->dismiss()V"
    parts = c.split(old_dismiss)
    assert len(parts) - 1 == 7, f"Expected 7 dialog.dismiss() calls in GameVersionManagerPage.smali, found {len(parts) - 1}"
    out_parts = [parts[0]]
    for idx, tail in enumerate(parts[1:], 1):
        safe_dismiss = f"""    if-eqz p1, :cond_skip_d_{idx}

    invoke-virtual {{p1}}, Lcom/google/android/material/bottomsheet/BottomSheetDialog;->dismiss()V

    :cond_skip_d_{idx}"""
        out_parts.append(safe_dismiss)
        out_parts.append(tail)
    c = ''.join(out_parts)

    with open(p, 'w', encoding='utf-8') as f:
        f.write(c)
    print("GameVersionManagerPage.smali patched.")


def patch_settings_page(classes11):
    print("\n=== 7. Patching SettingsPage.smali (Compact Header + Balanced Multi-Card Grids) ===")
    p = os.path.join(classes11, 'SettingsPage.smali')
    with open(p, 'r', encoding='utf-8') as f:
        c = f.read()

    # 1. Header compact horizontal bar in build() when isWideLayout == true
    old_hdr = """    invoke-virtual {v2, v5, v6}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    .line 137
    iget-object v9, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;"""

    new_hdr = """    invoke-virtual {v2, v5, v6}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    iget-object v9, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    invoke-static {v9}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v10

    if-eqz v10, :cond_skip_wide_set_hdr

    const/4 v10, 0x0

    invoke-virtual {v2, v10}, Landroid/widget/LinearLayout;->getChildAt(I)Landroid/view/View;

    move-result-object v10

    const/4 v11, 0x1

    invoke-virtual {v2, v11}, Landroid/widget/LinearLayout;->getChildAt(I)Landroid/view/View;

    move-result-object v11

    invoke-static {v9, v0, v2, v10, v11}, Lcom/godot/game/TabletSettingsPageLayout;->configureWideHeader(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    :cond_skip_wide_set_hdr
    .line 137
    iget-object v9, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;"""

    c = replace_once(c, old_hdr, new_hdr, 'SettingsPage.build header hook')

    # 2. showSettingsSegment: delegate wide layout per segment to TabletSettingsPageLayout
    old_seg = """    .line 234
    .local v0, "settings":Lorg/json/JSONObject;
    sget-object v1, Lcom/godot/game/SettingsPage$SettingsSegment;->INPUT:Lcom/godot/game/SettingsPage$SettingsSegment;

    if-ne p1, v1, :cond_0

    .line 235
    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildInputPresetCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildInputDetailsCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v2

    filled-new-array {v1, v2}, [Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, p2, v1}, Lcom/godot/game/SettingsPage;->addResponsiveCards(Landroid/widget/LinearLayout;[Landroid/view/View;)V

    goto :goto_0

    .line 236
    :cond_0
    sget-object v1, Lcom/godot/game/SettingsPage$SettingsSegment;->SAVE:Lcom/godot/game/SettingsPage$SettingsSegment;

    if-ne p1, v1, :cond_1

    .line 237
    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildSaveCard()Landroid/view/View;

    move-result-object v1

    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildLocalSaveSnapshotCard()Landroid/view/View;

    move-result-object v2

    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildSteamCloudCard()Landroid/view/View;

    move-result-object v3

    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildWebDavCloudCard()Landroid/view/View;

    move-result-object v4

    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildFullDataBackupCard()Landroid/view/View;

    move-result-object v5

    filled-new-array {v1, v2, v3, v4, v5}, [Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, p2, v1}, Lcom/godot/game/SettingsPage;->addResponsiveCards(Landroid/widget/LinearLayout;[Landroid/view/View;)V

    goto :goto_0

    .line 238
    :cond_1
    sget-object v1, Lcom/godot/game/SettingsPage$SettingsSegment;->SYSTEM:Lcom/godot/game/SettingsPage$SettingsSegment;

    if-ne p1, v1, :cond_2

    .line 239
    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildSystemCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildLanCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v2

    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildLogCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v3

    filled-new-array {v1, v2, v3}, [Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, p2, v1}, Lcom/godot/game/SettingsPage;->addResponsiveCards(Landroid/widget/LinearLayout;[Landroid/view/View;)V

    goto :goto_0

    .line 241
    :cond_2
    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildPresetCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildGraphicsAdvancedCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v2

    filled-new-array {v1, v2}, [Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, p2, v1}, Lcom/godot/game/SettingsPage;->addResponsiveCards(Landroid/widget/LinearLayout;[Landroid/view/View;)V"""

    new_seg = """    .line 234
    .local v0, "settings":Lorg/json/JSONObject;
    sget-object v1, Lcom/godot/game/SettingsPage$SettingsSegment;->INPUT:Lcom/godot/game/SettingsPage$SettingsSegment;

    if-ne p1, v1, :cond_0

    .line 235
    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildInputPresetCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildInputDetailsCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v2

    iget-object v3, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    invoke-static {v3}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v4

    if-eqz v4, :cond_port_input

    invoke-static {v3, p2, v1, v2}, Lcom/godot/game/TabletSettingsPageLayout;->populateInput(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    goto :goto_0

    :cond_port_input
    filled-new-array {v1, v2}, [Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, p2, v1}, Lcom/godot/game/SettingsPage;->addResponsiveCards(Landroid/widget/LinearLayout;[Landroid/view/View;)V

    goto :goto_0

    .line 236
    :cond_0
    sget-object v1, Lcom/godot/game/SettingsPage$SettingsSegment;->SAVE:Lcom/godot/game/SettingsPage$SettingsSegment;

    if-ne p1, v1, :cond_1

    .line 237
    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildSaveCard()Landroid/view/View;

    move-result-object v1

    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildLocalSaveSnapshotCard()Landroid/view/View;

    move-result-object v2

    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildSteamCloudCard()Landroid/view/View;

    move-result-object v3

    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildWebDavCloudCard()Landroid/view/View;

    move-result-object v4

    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildFullDataBackupCard()Landroid/view/View;

    move-result-object v5

    iget-object v6, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    invoke-static {v6}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v7

    if-eqz v7, :cond_port_save

    move-object/from16 v0, v6

    move-object v6, v1

    move-object v7, v2

    move-object v8, v3

    move-object v9, v4

    move-object v10, v5

    move-object v1, p2

    invoke-static/range {v0 .. v5}, Lcom/godot/game/TabletSettingsPageLayout;->populateSave(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;Landroid/view/View;Landroid/view/View;)V

    goto :goto_0

    :cond_port_save
    filled-new-array {v1, v2, v3, v4, v5}, [Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, p2, v1}, Lcom/godot/game/SettingsPage;->addResponsiveCards(Landroid/widget/LinearLayout;[Landroid/view/View;)V

    goto :goto_0

    .line 238
    :cond_1
    sget-object v1, Lcom/godot/game/SettingsPage$SettingsSegment;->SYSTEM:Lcom/godot/game/SettingsPage$SettingsSegment;

    if-ne p1, v1, :cond_2

    .line 239
    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildSystemCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildLanCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v2

    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildLogCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v3

    iget-object v4, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    invoke-static {v4}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v5

    if-eqz v5, :cond_port_sys

    invoke-static {v4, p2, v1, v2, v3}, Lcom/godot/game/TabletSettingsPageLayout;->populateSystem(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;Landroid/view/View;)V

    goto :goto_0

    :cond_port_sys
    filled-new-array {v1, v2, v3}, [Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, p2, v1}, Lcom/godot/game/SettingsPage;->addResponsiveCards(Landroid/widget/LinearLayout;[Landroid/view/View;)V

    goto :goto_0

    .line 241
    :cond_2
    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildPresetCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildGraphicsAdvancedCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v2

    iget-object v3, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    invoke-static {v3}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v4

    if-eqz v4, :cond_port_gfx

    invoke-static {v3, p2, v1, v2}, Lcom/godot/game/TabletSettingsPageLayout;->populateGraphics(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    goto :goto_0

    :cond_port_gfx
    filled-new-array {v1, v2}, [Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, p2, v1}, Lcom/godot/game/SettingsPage;->addResponsiveCards(Landroid/widget/LinearLayout;[Landroid/view/View;)V"""

    # Note: in SAVE block above, check parameter count of populateSave:
    # populateSave(Context, LinearLayout, View, View, View, View, View) -> 7 args!
    # In Smali, invoke-static/range can take 7 registers! Let's fix the register setup cleanly (need .locals 11 instead of .locals 6).
    new_seg = """    .line 234
    .local v0, "settings":Lorg/json/JSONObject;
    sget-object v1, Lcom/godot/game/SettingsPage$SettingsSegment;->INPUT:Lcom/godot/game/SettingsPage$SettingsSegment;

    if-ne p1, v1, :cond_0

    .line 235
    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildInputPresetCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildInputDetailsCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v2

    iget-object v3, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    invoke-static {v3}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v4

    if-eqz v4, :cond_port_input

    invoke-static {v3, p2, v1, v2}, Lcom/godot/game/TabletSettingsPageLayout;->populateInput(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    goto :goto_0

    :cond_port_input
    filled-new-array {v1, v2}, [Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, p2, v1}, Lcom/godot/game/SettingsPage;->addResponsiveCards(Landroid/widget/LinearLayout;[Landroid/view/View;)V

    goto :goto_0

    .line 236
    :cond_0
    sget-object v1, Lcom/godot/game/SettingsPage$SettingsSegment;->SAVE:Lcom/godot/game/SettingsPage$SettingsSegment;

    if-ne p1, v1, :cond_1

    .line 237
    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildSaveCard()Landroid/view/View;

    move-result-object v1

    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildLocalSaveSnapshotCard()Landroid/view/View;

    move-result-object v2

    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildSteamCloudCard()Landroid/view/View;

    move-result-object v3

    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildWebDavCloudCard()Landroid/view/View;

    move-result-object v4

    invoke-direct {p0}, Lcom/godot/game/SettingsPage;->buildFullDataBackupCard()Landroid/view/View;

    move-result-object v5

    iget-object v6, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    invoke-static {v6}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v7

    if-eqz v7, :cond_port_save

    move-object v0, v6

    move-object v11, v1

    move-object v1, p2

    move-object v6, v5

    move-object v5, v4

    move-object v4, v3

    move-object v3, v2

    move-object v2, v11

    invoke-static/range {v0 .. v6}, Lcom/godot/game/TabletSettingsPageLayout;->populateSave(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;Landroid/view/View;Landroid/view/View;Landroid/view/View;)V

    goto :goto_0

    :cond_port_save
    filled-new-array {v1, v2, v3, v4, v5}, [Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, p2, v1}, Lcom/godot/game/SettingsPage;->addResponsiveCards(Landroid/widget/LinearLayout;[Landroid/view/View;)V

    goto :goto_0

    .line 238
    :cond_1
    sget-object v1, Lcom/godot/game/SettingsPage$SettingsSegment;->SYSTEM:Lcom/godot/game/SettingsPage$SettingsSegment;

    if-ne p1, v1, :cond_2

    .line 239
    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildSystemCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildLanCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v2

    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildLogCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v3

    iget-object v4, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    invoke-static {v4}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v5

    if-eqz v5, :cond_port_sys

    invoke-static {v4, p2, v1, v2, v3}, Lcom/godot/game/TabletSettingsPageLayout;->populateSystem(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;Landroid/view/View;)V

    goto :goto_0

    :cond_port_sys
    filled-new-array {v1, v2, v3}, [Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, p2, v1}, Lcom/godot/game/SettingsPage;->addResponsiveCards(Landroid/widget/LinearLayout;[Landroid/view/View;)V

    goto :goto_0

    .line 241
    :cond_2
    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildPresetCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, v0}, Lcom/godot/game/SettingsPage;->buildGraphicsAdvancedCard(Lorg/json/JSONObject;)Landroid/view/View;

    move-result-object v2

    iget-object v3, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    invoke-static {v3}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v4

    if-eqz v4, :cond_port_gfx

    invoke-static {v3, p2, v1, v2}, Lcom/godot/game/TabletSettingsPageLayout;->populateGraphics(Landroid/content/Context;Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    goto :goto_0

    :cond_port_gfx
    filled-new-array {v1, v2}, [Landroid/view/View;

    move-result-object v1

    invoke-direct {p0, p2, v1}, Lcom/godot/game/SettingsPage;->addResponsiveCards(Landroid/widget/LinearLayout;[Landroid/view/View;)V"""

    c = replace_once(
        c,
        """.method private showSettingsSegment(Lcom/godot/game/SettingsPage$SettingsSegment;Landroid/widget/LinearLayout;)V
    .locals 6""",
        """.method private showSettingsSegment(Lcom/godot/game/SettingsPage$SettingsSegment;Landroid/widget/LinearLayout;)V
    .locals 12""",
        'showSettingsSegment locals',
    )
    c = replace_once(c, old_seg, new_seg, 'SettingsPage.showSettingsSegment')

    # 3. Constrain bottom sheet width in landscape inside lambda$configureBottomSheetWindow$104
    c = replace_once(
        c,
        """    .line 1021
    :cond_0
    return-void
.end method""",
        """    .line 1021
    :cond_0
    invoke-static {p0}, Lcom/godot/game/TabletUiHelper;->constrainBottomSheetInLandscape(Lcom/google/android/material/bottomsheet/BottomSheetDialog;)V

    return-void
.end method""",
        'SettingsPage.lambda$configureBottomSheetWindow$104',
    )

    with open(p, 'w', encoding='utf-8') as f:
        f.write(c)
    print("SettingsPage.smali patched.")


def patch_about_page(classes11):
    print("\n=== 8. Patching AboutPage.smali (Balanced 2/3-Col Tablet Grid) ===")
    p = os.path.join(classes11, 'AboutPage.smali')
    with open(p, 'r', encoding='utf-8') as f:
        c = f.read()

    old_build = """.method public build()Landroid/view/View;
    .locals 7"""

    new_build = """.method public build()Landroid/view/View;
    .locals 9"""

    c = replace_once(c, old_build, new_build, 'AboutPage.build locals')

    old_body = """    .line 45
    invoke-direct {p0}, Lcom/godot/game/AboutPage;->authorCard()Landroid/view/View;

    move-result-object v1

    sget v3, Lcom/godot/game/R$drawable;->ic_desktop_windows_24:I

    sget v4, Lcom/godot/game/R$string;->steam_link_title:I

    sget v5, Lcom/godot/game/R$string;->steam_link_desc:I

    const-string v6, "https://store.steampowered.com/app/2868840/Slay_the_Spire_2/"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v3

    invoke-direct {p0, v2, v1, v3}, Lcom/godot/game/AboutPage;->addResponsiveCards(Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    .line 46
    sget v1, Lcom/godot/game/R$drawable;->ic_download_24:I

    sget v3, Lcom/godot/game/R$string;->download_link_title:I

    sget v4, Lcom/godot/game/R$string;->download_link_desc:I

    const-string v5, "https://pan.quark.cn/s/9e8dcfd284cb"

    invoke-direct {p0, v1, v3, v4, v5}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    sget v3, Lcom/godot/game/R$drawable;->ic_error_outline_24:I

    sget v4, Lcom/godot/game/R$string;->issue_feedback_title:I

    sget v5, Lcom/godot/game/R$string;->issue_feedback_desc:I

    const-string v6, "https://github.com/ModinMobileSTS/Sts2MobileLauncher/issues/new"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v3

    invoke-direct {p0, v2, v1, v3}, Lcom/godot/game/AboutPage;->addResponsiveCards(Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    .line 47
    invoke-direct {p0}, Lcom/godot/game/AboutPage;->updateCheckCard()Landroid/view/View;

    move-result-object v1

    invoke-static {v2, v1}, Lcom/godot/game/ExtraSettingsUi;->addCardSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 48
    invoke-direct {p0}, Lcom/godot/game/AboutPage;->friendHeader()Landroid/view/View;

    move-result-object v1

    invoke-static {v2, v1}, Lcom/godot/game/ExtraSettingsUi;->addCardSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 49
    sget v1, Lcom/godot/game/R$drawable;->ic_extension_24:I

    sget v3, Lcom/godot/game/R$string;->friend_link_amethyst_title:I

    sget v4, Lcom/godot/game/R$string;->friend_link_amethyst_desc:I

    const-string v5, "https://github.com/ModinMobileSTS/SlayTheAmethystModded"

    invoke-direct {p0, v1, v3, v4, v5}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    sget v3, Lcom/godot/game/R$drawable;->ic_restart_alt_24:I

    sget v4, Lcom/godot/game/R$string;->friend_link_quick_restart_title:I

    sget v5, Lcom/godot/game/R$string;->friend_link_quick_restart_desc:I

    const-string v6, "https://github.com/freude916/sts2-quickRestart"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v3

    invoke-direct {p0, v2, v1, v3}, Lcom/godot/game/AboutPage;->addResponsiveCards(Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    .line 50
    sget v1, Lcom/godot/game/R$drawable;->ic_code_24:I

    sget v3, Lcom/godot/game/R$string;->friend_link_ritsu_lib_title:I

    sget v4, Lcom/godot/game/R$string;->friend_link_ritsu_lib_desc:I

    const-string v5, "https://github.com/BAKAOLC/STS2-RitsuLib"

    invoke-direct {p0, v1, v3, v4, v5}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    sget v3, Lcom/godot/game/R$drawable;->ic_settings_24:I

    sget v4, Lcom/godot/game/R$string;->friend_link_sts2_launcher_mod_manager_title:I

    sget v5, Lcom/godot/game/R$string;->friend_link_sts2_launcher_mod_manager_desc:I

    const-string v6, "https://github.com/iunius612/StS2-Launcher_Mod_Manager"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v3

    invoke-direct {p0, v2, v1, v3}, Lcom/godot/game/AboutPage;->addResponsiveCards(Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    .line 51
    sget v1, Lcom/godot/game/R$drawable;->ic_steam_24:I

    sget v3, Lcom/godot/game/R$string;->friend_link_workshop_android_downloader_title:I

    sget v4, Lcom/godot/game/R$string;->friend_link_workshop_android_downloader_desc:I

    const-string v5, "https://github.com/Apricityx/WorkshopAndroidDownloader"

    invoke-direct {p0, v1, v3, v4, v5}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    invoke-static {v2, v1}, Lcom/godot/game/ExtraSettingsUi;->addCardSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V"""

    new_body = """    iget-object v1, p0, Lcom/godot/game/AboutPage;->context:Landroid/content/Context;

    invoke-static {v1}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v1

    if-eqz v1, :cond_about_port

    const/16 v1, 0xb

    new-array v7, v1, [Landroid/view/View;

    invoke-direct {p0}, Lcom/godot/game/AboutPage;->authorCard()Landroid/view/View;

    move-result-object v1

    const/4 v3, 0x0

    aput-object v1, v7, v3

    invoke-direct {p0}, Lcom/godot/game/AboutPage;->updateCheckCard()Landroid/view/View;

    move-result-object v1

    const/4 v3, 0x1

    aput-object v1, v7, v3

    sget v3, Lcom/godot/game/R$drawable;->ic_desktop_windows_24:I

    sget v4, Lcom/godot/game/R$string;->steam_link_title:I

    sget v5, Lcom/godot/game/R$string;->steam_link_desc:I

    const-string v6, "https://store.steampowered.com/app/2868840/Slay_the_Spire_2/"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    const/4 v3, 0x2

    aput-object v1, v7, v3

    sget v3, Lcom/godot/game/R$drawable;->ic_download_24:I

    sget v4, Lcom/godot/game/R$string;->download_link_title:I

    sget v5, Lcom/godot/game/R$string;->download_link_desc:I

    const-string v6, "https://pan.quark.cn/s/9e8dcfd284cb"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    const/4 v3, 0x3

    aput-object v1, v7, v3

    sget v3, Lcom/godot/game/R$drawable;->ic_error_outline_24:I

    sget v4, Lcom/godot/game/R$string;->issue_feedback_title:I

    sget v5, Lcom/godot/game/R$string;->issue_feedback_desc:I

    const-string v6, "https://github.com/ModinMobileSTS/Sts2MobileLauncher/issues/new"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    const/4 v3, 0x4

    aput-object v1, v7, v3

    invoke-direct {p0}, Lcom/godot/game/AboutPage;->friendHeader()Landroid/view/View;

    move-result-object v1

    const/4 v3, 0x5

    aput-object v1, v7, v3

    sget v3, Lcom/godot/game/R$drawable;->ic_extension_24:I

    sget v4, Lcom/godot/game/R$string;->friend_link_amethyst_title:I

    sget v5, Lcom/godot/game/R$string;->friend_link_amethyst_desc:I

    const-string v6, "https://github.com/ModinMobileSTS/SlayTheAmethystModded"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    const/4 v3, 0x6

    aput-object v1, v7, v3

    sget v3, Lcom/godot/game/R$drawable;->ic_restart_alt_24:I

    sget v4, Lcom/godot/game/R$string;->friend_link_quick_restart_title:I

    sget v5, Lcom/godot/game/R$string;->friend_link_quick_restart_desc:I

    const-string v6, "https://github.com/freude916/sts2-quickRestart"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    const/4 v3, 0x7

    aput-object v1, v7, v3

    sget v3, Lcom/godot/game/R$drawable;->ic_code_24:I

    sget v4, Lcom/godot/game/R$string;->friend_link_ritsu_lib_title:I

    sget v5, Lcom/godot/game/R$string;->friend_link_ritsu_lib_desc:I

    const-string v6, "https://github.com/BAKAOLC/STS2-RitsuLib"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    const/16 v3, 0x8

    aput-object v1, v7, v3

    sget v3, Lcom/godot/game/R$drawable;->ic_settings_24:I

    sget v4, Lcom/godot/game/R$string;->friend_link_sts2_launcher_mod_manager_title:I

    sget v5, Lcom/godot/game/R$string;->friend_link_sts2_launcher_mod_manager_desc:I

    const-string v6, "https://github.com/iunius612/StS2-Launcher_Mod_Manager"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    const/16 v3, 0x9

    aput-object v1, v7, v3

    sget v3, Lcom/godot/game/R$drawable;->ic_steam_24:I

    sget v4, Lcom/godot/game/R$string;->friend_link_workshop_android_downloader_title:I

    sget v5, Lcom/godot/game/R$string;->friend_link_workshop_android_downloader_desc:I

    const-string v6, "https://github.com/Apricityx/WorkshopAndroidDownloader"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    const/16 v3, 0xa

    aput-object v1, v7, v3

    iget-object v1, p0, Lcom/godot/game/AboutPage;->context:Landroid/content/Context;

    invoke-static {v1, v2, v7}, Lcom/godot/game/TabletAboutPageLayout;->populateWide(Landroid/content/Context;Landroid/widget/LinearLayout;[Landroid/view/View;)V

    return-object v0

    :cond_about_port
    .line 45
    invoke-direct {p0}, Lcom/godot/game/AboutPage;->authorCard()Landroid/view/View;

    move-result-object v1

    sget v3, Lcom/godot/game/R$drawable;->ic_desktop_windows_24:I

    sget v4, Lcom/godot/game/R$string;->steam_link_title:I

    sget v5, Lcom/godot/game/R$string;->steam_link_desc:I

    const-string v6, "https://store.steampowered.com/app/2868840/Slay_the_Spire_2/"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v3

    invoke-direct {p0, v2, v1, v3}, Lcom/godot/game/AboutPage;->addResponsiveCards(Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    .line 46
    sget v1, Lcom/godot/game/R$drawable;->ic_download_24:I

    sget v3, Lcom/godot/game/R$string;->download_link_title:I

    sget v4, Lcom/godot/game/R$string;->download_link_desc:I

    const-string v5, "https://pan.quark.cn/s/9e8dcfd284cb"

    invoke-direct {p0, v1, v3, v4, v5}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    sget v3, Lcom/godot/game/R$drawable;->ic_error_outline_24:I

    sget v4, Lcom/godot/game/R$string;->issue_feedback_title:I

    sget v5, Lcom/godot/game/R$string;->issue_feedback_desc:I

    const-string v6, "https://github.com/ModinMobileSTS/Sts2MobileLauncher/issues/new"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v3

    invoke-direct {p0, v2, v1, v3}, Lcom/godot/game/AboutPage;->addResponsiveCards(Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    .line 47
    invoke-direct {p0}, Lcom/godot/game/AboutPage;->updateCheckCard()Landroid/view/View;

    move-result-object v1

    invoke-static {v2, v1}, Lcom/godot/game/ExtraSettingsUi;->addCardSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 48
    invoke-direct {p0}, Lcom/godot/game/AboutPage;->friendHeader()Landroid/view/View;

    move-result-object v1

    invoke-static {v2, v1}, Lcom/godot/game/ExtraSettingsUi;->addCardSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 49
    sget v1, Lcom/godot/game/R$drawable;->ic_extension_24:I

    sget v3, Lcom/godot/game/R$string;->friend_link_amethyst_title:I

    sget v4, Lcom/godot/game/R$string;->friend_link_amethyst_desc:I

    const-string v5, "https://github.com/ModinMobileSTS/SlayTheAmethystModded"

    invoke-direct {p0, v1, v3, v4, v5}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    sget v3, Lcom/godot/game/R$drawable;->ic_restart_alt_24:I

    sget v4, Lcom/godot/game/R$string;->friend_link_quick_restart_title:I

    sget v5, Lcom/godot/game/R$string;->friend_link_quick_restart_desc:I

    const-string v6, "https://github.com/freude916/sts2-quickRestart"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v3

    invoke-direct {p0, v2, v1, v3}, Lcom/godot/game/AboutPage;->addResponsiveCards(Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    .line 50
    sget v1, Lcom/godot/game/R$drawable;->ic_code_24:I

    sget v3, Lcom/godot/game/R$string;->friend_link_ritsu_lib_title:I

    sget v4, Lcom/godot/game/R$string;->friend_link_ritsu_lib_desc:I

    const-string v5, "https://github.com/BAKAOLC/STS2-RitsuLib"

    invoke-direct {p0, v1, v3, v4, v5}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    sget v3, Lcom/godot/game/R$drawable;->ic_settings_24:I

    sget v4, Lcom/godot/game/R$string;->friend_link_sts2_launcher_mod_manager_title:I

    sget v5, Lcom/godot/game/R$string;->friend_link_sts2_launcher_mod_manager_desc:I

    const-string v6, "https://github.com/iunius612/StS2-Launcher_Mod_Manager"

    invoke-direct {p0, v3, v4, v5, v6}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v3

    invoke-direct {p0, v2, v1, v3}, Lcom/godot/game/AboutPage;->addResponsiveCards(Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    .line 51
    sget v1, Lcom/godot/game/R$drawable;->ic_steam_24:I

    sget v3, Lcom/godot/game/R$string;->friend_link_workshop_android_downloader_title:I

    sget v4, Lcom/godot/game/R$string;->friend_link_workshop_android_downloader_desc:I

    const-string v5, "https://github.com/Apricityx/WorkshopAndroidDownloader"

    invoke-direct {p0, v1, v3, v4, v5}, Lcom/godot/game/AboutPage;->linkCard(IIILjava/lang/String;)Landroid/view/View;

    move-result-object v1

    invoke-static {v2, v1}, Lcom/godot/game/ExtraSettingsUi;->addCardSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V"""

    c = replace_once(c, old_body, new_body, 'AboutPage.build body')

    with open(p, 'w', encoding='utf-8') as f:
        f.write(c)
    print("AboutPage.smali patched.")


def patch_scrollable_bottom_sheet(classes11):
    print("\n=== 9. Patching ScrollableBottomSheet.smali (Tablet Sheet Max Width) ===")
    p = os.path.join(classes11, 'ScrollableBottomSheet.smali')
    with open(p, 'r', encoding='utf-8') as f:
        c = f.read()

    c = replace_once(
        c,
        """    .line 58
    :cond_0
    return-void
.end method""",
        """    .line 58
    :cond_0
    invoke-static {p0}, Lcom/godot/game/TabletUiHelper;->constrainBottomSheetInLandscape(Lcom/google/android/material/bottomsheet/BottomSheetDialog;)V

    return-void
.end method""",
        'ScrollableBottomSheet.setContent',
    )

    with open(p, 'w', encoding='utf-8') as f:
        f.write(c)
    print("ScrollableBottomSheet.smali patched.")


def patch_steam_workshop(classes11):
    print("\n=== 10. Patching SteamWorkshopActivity.smali & Adapter (v0.1.15 HD Base) ===")
    ws_path = os.path.join(classes11, 'SteamWorkshopActivity.smali')
    with open(ws_path, 'r', encoding='utf-8') as f:
        ws_content = f.read()

    ws_content = replace_once(
        ws_content,
        ".field private searchAdapter:Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;",
        ".field public searchAdapter:Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;",
        'SteamWorkshopActivity.searchAdapter',
    )

    old_padding = """    const/high16 v1, 0x41000000    # 8.0f

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v2

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v3

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v4

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v5

    invoke-virtual {v0, v2, v3, v4, v5}, Landroid/widget/FrameLayout;->setPadding(IIII)V"""

    new_padding = """    invoke-static {p0}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v1

    if-eqz v1, :cond_sw_bar_port

    const/high16 v1, 0x41400000    # 12.0f

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v2

    const/high16 v1, 0x41000000    # 8.0f

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v3

    const/high16 v1, 0x41900000    # 18.0f

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v4

    const/high16 v1, 0x41000000    # 8.0f

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v5

    goto :goto_sw_bar_pad

    :cond_sw_bar_port
    const/high16 v1, 0x41000000    # 8.0f

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v2

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v3

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v4

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v5

    :goto_sw_bar_pad
    invoke-virtual {v0, v2, v3, v4, v5}, Landroid/widget/FrameLayout;->setPadding(IIII)V"""

    ws_content = replace_once(ws_content, old_padding, new_padding, 'SteamWorkshopActivity padding')

    ws_layout_pattern = re.compile(
        r'\.line \d+\s+'
        r'iget-object v2, p0, Lcom/godot/game/SteamWorkshopActivity;->searchList:Landroidx/recyclerview/widget/RecyclerView;\s+'
        r'new-instance v5, Landroidx/recyclerview/widget/LinearLayoutManager;\s+'
        r'invoke-direct \{v5, p0\}, Landroidx/recyclerview/widget/LinearLayoutManager;-><init>\(Landroid/content/Context;\)V\s+'
        r'invoke-virtual \{v2, v5\}, Landroidx/recyclerview/widget/RecyclerView;->setLayoutManager\(Landroidx/recyclerview/widget/RecyclerView\$LayoutManager;\)V'
    )
    assert ws_layout_pattern.search(ws_content), "ws_layout_pattern not matched"
    new_ws_layout = """    invoke-static {p0}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v2

    if-eqz v2, :cond_sw_lm

    new-instance v5, Landroidx/recyclerview/widget/GridLayoutManager;

    const/4 v2, 0x2

    invoke-direct {v5, p0, v2}, Landroidx/recyclerview/widget/GridLayoutManager;-><init>(Landroid/content/Context;I)V

    new-instance v6, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;

    invoke-direct {v6, p0, v2}, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;-><init>(Lcom/godot/game/SteamWorkshopActivity;I)V

    invoke-virtual {v5, v6}, Landroidx/recyclerview/widget/GridLayoutManager;->setSpanSizeLookup(Landroidx/recyclerview/widget/GridLayoutManager$SpanSizeLookup;)V

    goto :goto_sw_lm

    :cond_sw_lm
    new-instance v5, Landroidx/recyclerview/widget/LinearLayoutManager;

    invoke-direct {v5, p0}, Landroidx/recyclerview/widget/LinearLayoutManager;-><init>(Landroid/content/Context;)V

    :goto_sw_lm
    iget-object v2, p0, Lcom/godot/game/SteamWorkshopActivity;->searchList:Landroidx/recyclerview/widget/RecyclerView;

    invoke-virtual {v2, v5}, Landroidx/recyclerview/widget/RecyclerView;->setLayoutManager(Landroidx/recyclerview/widget/RecyclerView$LayoutManager;)V"""
    ws_content = ws_layout_pattern.sub(new_ws_layout, ws_content, count=1)

    old_decor_anchor = """    iget-object v6, p0, Lcom/godot/game/SteamWorkshopActivity;->searchList:Landroidx/recyclerview/widget/RecyclerView;

    invoke-static {v6, v3, v4, v4, v4}, Lcom/godot/game/SystemBarInsetsHelper;->applySystemBarPadding(Landroid/view/View;ZZZZ)V"""
    new_decor = """    iget-object v6, p0, Lcom/godot/game/SteamWorkshopActivity;->searchList:Landroidx/recyclerview/widget/RecyclerView;

    invoke-static {v6, v3, v4, v4, v4}, Lcom/godot/game/SystemBarInsetsHelper;->applySystemBarPadding(Landroid/view/View;ZZZZ)V

    invoke-static {p0}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v7

    if-eqz v7, :cond_skip_ws_decor

    const/high16 v7, 0x41600000    # 14.0f

    invoke-static {p0, v7}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v7

    new-instance v8, Lcom/godot/game/GridSpacingItemDecoration;

    invoke-direct {v8, v7}, Lcom/godot/game/GridSpacingItemDecoration;-><init>(I)V

    invoke-virtual {v6, v8}, Landroidx/recyclerview/widget/RecyclerView;->addItemDecoration(Landroidx/recyclerview/widget/RecyclerView$ItemDecoration;)V

    :cond_skip_ws_decor"""
    ws_content = replace_once(ws_content, old_decor_anchor, new_decor, 'SteamWorkshopActivity decor')

    bls_start = ws_content.find('.method private buildListScreen()Landroid/view/View;')
    assert bls_start != -1
    bls_end = ws_content.find('.end method', bls_start)
    bls_body = ws_content[bls_start:bls_end]
    assert '.locals 9' in bls_body
    bls_body = bls_body.replace('.locals 9', '.locals 10', 1)
    ws_content = ws_content[:bls_start] + bls_body + ws_content[bls_end:]

    ws_content = replace_once(
        ws_content,
        ".field private catalog:Lcom/godot/game/SteamWorkshopCatalog;",
        ".field public catalog:Lcom/godot/game/SteamWorkshopCatalog;",
        'SteamWorkshopActivity.catalog',
    )
    ws_content = replace_once(
        ws_content,
        ".field private volatile destroyed:Z",
        ".field public volatile destroyed:Z",
        'SteamWorkshopActivity.destroyed',
    )
    ws_content = replace_once(
        ws_content,
        ".field private volatile detailGeneration:I",
        ".field public volatile detailGeneration:I",
        'SteamWorkshopActivity.detailGeneration',
    )
    ws_content = replace_once(
        ws_content,
        ".field private imageLoader:Lcom/godot/game/SteamWorkshopActivity$WorkshopImageLoader;",
        ".field public imageLoader:Lcom/godot/game/SteamWorkshopActivity$WorkshopImageLoader;",
        'SteamWorkshopActivity.imageLoader',
    )
    ws_content = replace_once(
        ws_content,
        ".field private screenHost:Landroid/widget/FrameLayout;",
        ".field public screenHost:Landroid/widget/FrameLayout;",
        'SteamWorkshopActivity.screenHost',
    )
    ws_content = replace_once(
        ws_content,
        ".field private currentQuery:Ljava/lang/String;",
        ".field public currentQuery:Ljava/lang/String;",
        'SteamWorkshopActivity.currentQuery',
    )
    ws_content = replace_once(
        ws_content,
        ".field private showingSubscriptions:Z",
        ".field public showingSubscriptions:Z",
        'SteamWorkshopActivity.showingSubscriptions',
    )
    ws_content = replace_once(
        ws_content,
        ".field private pendingDetail:Lcom/godot/game/SteamWorkshopCatalog$Item;",
        ".field public pendingDetail:Lcom/godot/game/SteamWorkshopCatalog$Item;",
        'SteamWorkshopActivity.pendingDetail',
    )
    ws_content = replace_once(
        ws_content,
        ".field private lastDetailResult:Lcom/godot/game/SteamWorkshopCatalog$Detail;",
        ".field public lastDetailResult:Lcom/godot/game/SteamWorkshopCatalog$Detail;",
        'SteamWorkshopActivity.lastDetailResult',
    )

    # P0-1: Attach tag chip bar & Collection Import entry under List AppBar
    old_ws_tag_hook = """    .line 502
    sget v1, Lcom/godot/game/R$string;->workshop_title:I

    new-instance v2, Lcom/godot/game/SteamWorkshopActivity$$ExternalSyntheticLambda78;

    invoke-direct {v2, p0}, Lcom/godot/game/SteamWorkshopActivity$$ExternalSyntheticLambda78;-><init>(Lcom/godot/game/SteamWorkshopActivity;)V

    const/4 v3, 0x0

    const/4 v4, 0x1

    invoke-direct {p0, v3, v1, v2, v4}, Lcom/godot/game/SteamWorkshopActivity;->buildAppBar(ZILjava/lang/Runnable;Z)Landroid/view/View;

    move-result-object v1

    invoke-virtual {v0, v1}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V"""
    new_ws_tag_hook = """    .line 502
    sget v1, Lcom/godot/game/R$string;->workshop_title:I

    new-instance v2, Lcom/godot/game/SteamWorkshopActivity$$ExternalSyntheticLambda78;

    invoke-direct {v2, p0}, Lcom/godot/game/SteamWorkshopActivity$$ExternalSyntheticLambda78;-><init>(Lcom/godot/game/SteamWorkshopActivity;)V

    const/4 v3, 0x0

    const/4 v4, 0x1

    invoke-direct {p0, v3, v1, v2, v4}, Lcom/godot/game/SteamWorkshopActivity;->buildAppBar(ZILjava/lang/Runnable;Z)Landroid/view/View;

    move-result-object v1

    invoke-virtual {v0, v1}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    invoke-static {p0, v0}, Lcom/godot/game/TabletWorkshopCollectionHelper;->attachBrowseTagBar(Lcom/godot/game/SteamWorkshopActivity;Landroid/widget/LinearLayout;)V"""
    ws_content = replace_once(ws_content, old_ws_tag_hook, new_ws_tag_hook, 'SteamWorkshopActivity attachBrowseTagBar')

    # O-4: Search dialog history chips + record submitted query
    old_ws_search_dlg = """    .line 896
    invoke-static {p0, v0}, Lcom/godot/game/ExtraSettingsUi;->scrollableDialog(Landroid/content/Context;Landroid/view/View;)Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;"""
    new_ws_search_dlg = """    .line 896
    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->searchInput:Lcom/google/android/material/textfield/TextInputEditText;

    invoke-static {p0, v0, v1}, Lcom/godot/game/TabletWorkshopCollectionHelper;->wrapSearchDialogContent(Landroid/content/Context;Landroid/view/View;Landroid/widget/EditText;)Landroid/view/View;

    move-result-object v0

    invoke-static {p0, v0}, Lcom/godot/game/ExtraSettingsUi;->scrollableDialog(Landroid/content/Context;Landroid/view/View;)Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;"""
    ws_content = replace_once(ws_content, old_ws_search_dlg, new_ws_search_dlg, 'SteamWorkshopActivity search history UI')

    old_ws_search_submit = """    :cond_0
    const/4 v2, 0x0

    invoke-direct {p0, v0, v2}, Lcom/godot/game/SteamWorkshopActivity;->loadWorkshopList(Ljava/lang/String;Z)V"""
    new_ws_search_submit = """    :cond_0
    invoke-static {p0, v0}, Lcom/godot/game/TabletWorkshopCollectionHelper;->recordSearchHistory(Landroid/content/Context;Ljava/lang/String;)V

    const/4 v2, 0x0

    invoke-direct {p0, v0, v2}, Lcom/godot/game/SteamWorkshopActivity;->loadWorkshopList(Ljava/lang/String;Z)V"""
    ws_content = replace_once(ws_content, old_ws_search_submit, new_ws_search_submit, 'SteamWorkshopActivity search history record')

    # O-1: Rotation state preservation (onCreate restore + onSaveInstanceState)
    old_ws_oncreate_load = """    .line 200
    const-string v1, ""

    invoke-direct {p0, v1, v0}, Lcom/godot/game/SteamWorkshopActivity;->requestFirstPage(Ljava/lang/String;Z)V

    .line 201
    return-void
.end method"""
    new_ws_oncreate_load = """    .line 200
    invoke-static {p0, p1}, Lcom/godot/game/TabletWorkshopCollectionHelper;->restoreOrLoadInitial(Lcom/godot/game/SteamWorkshopActivity;Landroid/os/Bundle;)V

    .line 201
    return-void
.end method

.method protected onSaveInstanceState(Landroid/os/Bundle;)V
    .locals 0
    .param p1, "outState"    # Landroid/os/Bundle;

    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onSaveInstanceState(Landroid/os/Bundle;)V

    invoke-static {p1, p0}, Lcom/godot/game/TabletWorkshopCollectionHelper;->saveActivityState(Landroid/os/Bundle;Lcom/godot/game/SteamWorkshopActivity;)V

    return-void
.end method"""
    ws_content = replace_once(ws_content, old_ws_oncreate_load, new_ws_oncreate_load, 'SteamWorkshopActivity rotation state save/restore')

    old_detail_desc = """    :goto_0
    invoke-direct {p0, v7, v8}, Lcom/godot/game/SteamWorkshopActivity;->buildInfoCard(ILjava/lang/String;)Landroid/view/View;"""
    new_detail_desc = """    :goto_0
    invoke-static {v8}, Lcom/godot/game/TabletUiHelper;->formatWorkshopDetailDescription(Ljava/lang/String;)Ljava/lang/String;

    move-result-object v8

    invoke-direct {p0, v7, v8}, Lcom/godot/game/SteamWorkshopActivity;->buildInfoCard(ILjava/lang/String;)Landroid/view/View;"""
    ws_content = replace_once(ws_content, old_detail_desc, new_detail_desc, 'SteamWorkshopActivity detail description format')

    old_detail_end = """    invoke-direct {p0, v0}, Lcom/godot/game/SteamWorkshopActivity;->buildDetailInfoGrid(Lcom/godot/game/SteamWorkshopCatalog$Item;)Landroid/view/View;

    move-result-object v7

    invoke-static {v6, v7}, Lcom/godot/game/ExtraSettingsUi;->addCardSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 1586
    return-void
.end method"""
    new_detail_end = """    invoke-direct {p0, v0}, Lcom/godot/game/SteamWorkshopActivity;->buildDetailInfoGrid(Lcom/godot/game/SteamWorkshopCatalog$Item;)Landroid/view/View;

    move-result-object v7

    invoke-static {v6, v7}, Lcom/godot/game/ExtraSettingsUi;->addCardSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    iget-object v6, p0, Lcom/godot/game/SteamWorkshopActivity;->detailContainer:Landroid/widget/LinearLayout;

    invoke-static {p0, v6, v0}, Lcom/godot/game/TabletWorkshopDetailLayout;->applyDetailLayout(Lcom/godot/game/SteamWorkshopActivity;Landroid/widget/LinearLayout;Lcom/godot/game/SteamWorkshopCatalog$Item;)V

    .line 1586
    return-void
.end method

.method public tabletOpenWorkshopUrl(Ljava/lang/String;)V
    .locals 0
    .param p1, "url"    # Ljava/lang/String;

    invoke-direct {p0, p1}, Lcom/godot/game/SteamWorkshopActivity;->openUrl(Ljava/lang/String;)V

    return-void
.end method

.method public tabletRunBg(Ljava/lang/String;Ljava/lang/Runnable;)V
    .locals 0
    .param p1, "name"    # Ljava/lang/String;
    .param p2, "task"    # Ljava/lang/Runnable;

    invoke-direct {p0, p1, p2}, Lcom/godot/game/SteamWorkshopActivity;->startWorkshopBackgroundThread(Ljava/lang/String;Ljava/lang/Runnable;)V

    return-void
.end method

.method public tabletOpenItemById(Ljava/lang/String;)V
    .locals 0
    .param p1, "fileId"    # Ljava/lang/String;

    invoke-direct {p0, p1}, Lcom/godot/game/SteamWorkshopActivity;->openWorkshopItemById(Ljava/lang/String;)V

    return-void
.end method

.method public tabletEnqueueDownloadById(Ljava/lang/String;)V
    .locals 2
    .param p1, "fileId"    # Ljava/lang/String;

    invoke-direct {p0, p1}, Lcom/godot/game/SteamWorkshopActivity;->workshopItemShell(Ljava/lang/String;)Lcom/godot/game/SteamWorkshopCatalog$Item;

    move-result-object v0

    const/4 v1, 0x0

    invoke-direct {p0, v0, v1}, Lcom/godot/game/SteamWorkshopActivity;->downloadAndImport(Lcom/godot/game/SteamWorkshopCatalog$Item;Z)V

    return-void
.end method

.method public tabletRequestFirstPage(Ljava/lang/String;Z)V
    .locals 1
    .param p1, "query"    # Ljava/lang/String;
    .param p2, "subscriptions"    # Z

    invoke-static {p0, p1, p2}, Lcom/godot/game/TabletWorkshopTabCacheHelper;->tryRestoreFromCache(Lcom/godot/game/SteamWorkshopActivity;Ljava/lang/String;Z)Z

    move-result v0

    if-eqz v0, :cond_ws_tab_cache_continue

    return-void

    :cond_ws_tab_cache_continue
    const/4 v0, 0x0

    iput-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->loadingFirstPage:Z

    invoke-direct {p0, p1, p2}, Lcom/godot/game/SteamWorkshopActivity;->requestFirstPage(Ljava/lang/String;Z)V

    return-void
.end method

.method public tabletShowToast(Ljava/lang/String;)V
    .locals 1
    .param p1, "message"    # Ljava/lang/String;

    const/4 v0, 0x0

    invoke-static {p0, p1, v0}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;

    move-result-object v0

    invoke-virtual {v0}, Landroid/widget/Toast;->show()V

    return-void
.end method"""
    ws_content = replace_once(ws_content, old_detail_end, new_detail_end, 'SteamWorkshopActivity detail layout and comments')

    # 工坊左侧「浏览」入口 / 分类切换：命中本地快照则直接恢复，不再自动联网刷新
    if ':cond_ws_list_cache_continue' not in ws_content:
        ws_content = replace_once(
            ws_content,
            """.method private loadWorkshopList(Ljava/lang/String;Z)V
    .locals 3
    .param p1, "query"    # Ljava/lang/String;
    .param p2, "subscriptions"    # Z

    .line 1042
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->isUiUnavailable()Z""",
            """.method private loadWorkshopList(Ljava/lang/String;Z)V
    .locals 3
    .param p1, "query"    # Ljava/lang/String;
    .param p2, "subscriptions"    # Z

    invoke-static {p0, p1, p2}, Lcom/godot/game/TabletWorkshopTabCacheHelper;->tryRestoreFromCache(Lcom/godot/game/SteamWorkshopActivity;Ljava/lang/String;Z)Z

    move-result v0

    if-eqz v0, :cond_ws_list_cache_continue

    return-void

    :cond_ws_list_cache_continue
    .line 1042
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->isUiUnavailable()Z""",
            'SteamWorkshopActivity loadWorkshopList tab cache restore',
        )
    if 'TabletWorkshopTabCacheHelper;->onSearchResultsShown' not in ws_content:
        ws_content = replace_once(
            ws_content,
            """    invoke-virtual {v0, v1}, Landroidx/recyclerview/widget/RecyclerView;->post(Ljava/lang/Runnable;)Z

    .line 1090
    return-void
.end method

.method private showSettings()V""",
            """    invoke-virtual {v0, v1}, Landroidx/recyclerview/widget/RecyclerView;->post(Ljava/lang/Runnable;)Z

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopTabCacheHelper;->onSearchResultsShown(Lcom/godot/game/SteamWorkshopActivity;)V

    .line 1090
    return-void
.end method

.method private showSettings()V""",
            'SteamWorkshopActivity showSearchResults cache snapshot',
        )
    # 其它直接调用 requestFirstPage 的路径（返回前台重拉已订阅 / 断点续拉等）同样先走本地快照
    if ':cond_ws_first_page_cache_continue' not in ws_content:
        ws_content = replace_once(
            ws_content,
            """.method private requestFirstPage(Ljava/lang/String;Z)V
    .locals 7
    .param p1, "query"    # Ljava/lang/String;
    .param p2, "subscriptions"    # Z

    .line 1053
    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->catalog:Lcom/godot/game/SteamWorkshopCatalog;""",
            """.method private requestFirstPage(Ljava/lang/String;Z)V
    .locals 7
    .param p1, "query"    # Ljava/lang/String;
    .param p2, "subscriptions"    # Z

    invoke-static {p0, p1, p2}, Lcom/godot/game/TabletWorkshopTabCacheHelper;->tryRestoreFromCache(Lcom/godot/game/SteamWorkshopActivity;Ljava/lang/String;Z)Z

    move-result v0

    if-eqz v0, :cond_ws_first_page_cache_continue

    return-void

    :cond_ws_first_page_cache_continue
    .line 1053
    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->catalog:Lcom/godot/game/SteamWorkshopCatalog;""",
            'SteamWorkshopActivity requestFirstPage tab cache restore',
        )

    old_show_loading = """    .line 1531
    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->detailContainer:Landroid/widget/LinearLayout;

    invoke-virtual {v1}, Landroid/widget/LinearLayout;->removeAllViews()V"""
    new_show_loading = """    .line 1531
    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->detailContainer:Landroid/widget/LinearLayout;

    invoke-static {v1}, Lcom/godot/game/TabletWorkshopDetailLayout;->resetDetailHost(Landroid/widget/LinearLayout;)V

    invoke-virtual {v1}, Landroid/widget/LinearLayout;->removeAllViews()V"""
    ws_content = replace_once(ws_content, old_show_loading, new_show_loading, 'SteamWorkshopActivity showItemDetails resetDetailHost')

    old_finish_err = """    :cond_2
    invoke-direct {p0, p4}, Lcom/godot/game/SteamWorkshopActivity;->showError(Ljava/lang/Exception;)V"""
    new_finish_err = """    :cond_2
    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->detailContainer:Landroid/widget/LinearLayout;

    invoke-static {v0}, Lcom/godot/game/TabletWorkshopDetailLayout;->resetDetailHost(Landroid/widget/LinearLayout;)V

    invoke-direct {p0, p4}, Lcom/godot/game/SteamWorkshopActivity;->showError(Ljava/lang/Exception;)V"""
    ws_content = replace_once(ws_content, old_finish_err, new_finish_err, 'SteamWorkshopActivity finishDetailLoad error resetDetailHost')

    # O-2: Pass full screenshot URLs & index to WorkshopImageViewerActivity for swipe gallery
    old_ws_img = """    :cond_1
    invoke-static {p0, v0}, Lcom/godot/game/WorkshopImageViewerActivity;->createIntent(Landroid/content/Context;Ljava/lang/String;)Landroid/content/Intent;

    move-result-object v1

    invoke-virtual {p0, v1}, Lcom/godot/game/SteamWorkshopActivity;->startActivity(Landroid/content/Intent;)V"""
    new_ws_img = """    :cond_1
    invoke-static {p0, v0}, Lcom/godot/game/WorkshopImageViewerActivity;->createIntent(Landroid/content/Context;Ljava/lang/String;)Landroid/content/Intent;

    move-result-object v1

    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->lastDetailResult:Lcom/godot/game/SteamWorkshopCatalog$Detail;

    invoke-static {v1, v0, p1}, Lcom/godot/game/TabletImageGalleryHelper;->attachGalleryExtras(Landroid/content/Intent;Lcom/godot/game/SteamWorkshopCatalog$Detail;Ljava/lang/String;)V

    invoke-virtual {p0, v1}, Lcom/godot/game/SteamWorkshopActivity;->startActivity(Landroid/content/Intent;)V"""
    ws_content = replace_once(ws_content, old_ws_img, new_ws_img, 'SteamWorkshopActivity showImageViewer gallery extras')

    # 横竖屏切换保留已加载数据：暴露旋转重建所需的字段与包装方法
    for priv_field, pub_field in (
        (
            ".field private searchList:Landroidx/recyclerview/widget/RecyclerView;",
            ".field public searchList:Landroidx/recyclerview/widget/RecyclerView;",
        ),
        (
            ".field private searchInput:Lcom/google/android/material/textfield/TextInputEditText;",
            ".field public searchInput:Lcom/google/android/material/textfield/TextInputEditText;",
        ),
        (
            ".field private lastSearchResult:Lcom/godot/game/SteamWorkshopCatalog$SearchResult;",
            ".field public lastSearchResult:Lcom/godot/game/SteamWorkshopCatalog$SearchResult;",
        ),
    ):
        ws_content = replace_once(ws_content, priv_field, pub_field, pub_field)

    rotation_methods = """    .method public tabletBuildContent()Landroid/view/View;
    .locals 1

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->buildContent()Landroid/view/View;

    move-result-object v0

    return-object v0
.end method

.method public tabletShowScreen(I)V
    .locals 0

    invoke-direct {p0, p1}, Lcom/godot/game/SteamWorkshopActivity;->showScreen(I)V

    return-void
.end method

.method public tabletShowSearchResults(Lcom/godot/game/SteamWorkshopCatalog$SearchResult;)V
    .locals 0

    invoke-direct {p0, p1}, Lcom/godot/game/SteamWorkshopActivity;->showSearchResults(Lcom/godot/game/SteamWorkshopCatalog$SearchResult;)V

    return-void
.end method

.method public tabletShowDetailResult(Lcom/godot/game/SteamWorkshopCatalog$Detail;)V
    .locals 0

    invoke-direct {p0, p1}, Lcom/godot/game/SteamWorkshopActivity;->showDetailResult(Lcom/godot/game/SteamWorkshopCatalog$Detail;)V

    return-void
.end method

.method public tabletShowDownloads()V
    .locals 0

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->showDownloads()V

    return-void
.end method

.method public tabletShowSettings()V
    .locals 0

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->showSettings()V

    return-void
.end method

.method public tabletUpdateTopSpinner()V
    .locals 0

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->updateTopSpinner()V

    return-void
.end method

.method public tabletRefreshLocalControls()V
    .locals 0

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->refreshLocalControls()V

    return-void
.end method

.method public onConfigurationChanged(Landroid/content/res/Configuration;)V
    .locals 0

    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onConfigurationChanged(Landroid/content/res/Configuration;)V

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopRotationHelper;->onConfigurationChanged(Lcom/godot/game/SteamWorkshopActivity;)V

    return-void
.end method"""
    ws_content = replace_once(
        ws_content,
        ".method protected onCreate(Landroid/os/Bundle;)V",
        rotation_methods + "\n\n.method protected onCreate(Landroid/os/Bundle;)V",
        'SteamWorkshopActivity rotation methods',
    )

    with open(ws_path, 'w', encoding='utf-8') as f:
        f.write(ws_content)

    # Fix SteamWorkshopCatalog nested-div description truncation (only showing heading/title)
    cat_path = os.path.join(classes11, 'SteamWorkshopCatalog.smali')
    with open(cat_path, 'r', encoding='utf-8') as f:
        cat_content = f.read()

    old_browse_client_end = """    invoke-direct {p0, p1}, Lcom/godot/game/SteamWorkshopCatalog;->createWorkshopBrowseClient(Lcom/godot/game/WorkshopHttpRouteMode;)Lokhttp3/OkHttpClient;

    move-result-object p0

    return-object p0
.end method"""
    new_browse_client_end = """    invoke-direct {p0, p1}, Lcom/godot/game/SteamWorkshopCatalog;->createWorkshopBrowseClient(Lcom/godot/game/WorkshopHttpRouteMode;)Lokhttp3/OkHttpClient;

    move-result-object p0

    return-object p0
.end method

.method public final tabletHttpClient()Lokhttp3/OkHttpClient;
    .locals 1

    sget-object v0, Lcom/godot/game/WorkshopHttpRouteMode;->DEFAULT:Lcom/godot/game/WorkshopHttpRouteMode;

    invoke-direct {p0, v0}, Lcom/godot/game/SteamWorkshopCatalog;->createWorkshopBrowseClient(Lcom/godot/game/WorkshopHttpRouteMode;)Lokhttp3/OkHttpClient;

    move-result-object v0

    return-object v0
.end method"""
    cat_content = replace_once(cat_content, old_browse_client_end, new_browse_client_end, 'SteamWorkshopCatalog.tabletHttpClient')

    old_comm_cache = """    .line 689
    .local v5, "payload":Ljava/lang/String;
    :cond_1
    new-instance v6, Lcom/godot/game/SteamWorkshopCatalog$CommunityDetail;"""
    new_comm_cache = """    .line 689
    .local v5, "payload":Ljava/lang/String;
    :cond_1
    invoke-virtual {p1}, Lcom/godot/game/SteamWorkshopCatalog$Item;->getPublishedFileId()Ljava/lang/String;

    move-result-object v7

    invoke-static {v7, v5}, Lcom/godot/game/WorkshopCommentModels;->cacheFromCommunityHtml(Ljava/lang/String;Ljava/lang/String;)V

    new-instance v6, Lcom/godot/game/SteamWorkshopCatalog$CommunityDetail;"""
    cat_content = replace_once(cat_content, old_comm_cache, new_comm_cache, 'SteamWorkshopCatalog.loadCommunityDetail cacheComments')

    ext_start = cat_content.find('.method private final extractDescription(Ljava/lang/String;)Ljava/lang/String;')
    assert ext_start != -1, "extractDescription not found in SteamWorkshopCatalog.smali"
    ext_end = cat_content.find('.end method', ext_start)
    assert ext_end != -1
    ext_end += len('.end method')
    new_extract_desc = """.method private final extractDescription(Ljava/lang/String;)Ljava/lang/String;
    .locals 1
    .param p1, "payload"    # Ljava/lang/String;

    invoke-static {p1}, Lcom/godot/game/TabletUiHelper;->extractWorkshopDescription(Ljava/lang/String;)Ljava/lang/String;

    move-result-object v0

    return-object v0
.end method"""
    cat_content = cat_content[:ext_start] + new_extract_desc + cat_content[ext_end:]

    old_detail_keys = """    const-string v4, "description"

    const-string v5, "file_description"

    const-string v7, "short_description"

    filled-new-array {v7, v4, v5}, [Ljava/lang/String;"""
    new_detail_keys = """    const-string v4, "description"

    const-string v5, "file_description"

    const-string v7, "short_description"

    filled-new-array {v5, v4, v7}, [Ljava/lang/String;"""
    cat_content = replace_once(cat_content, old_detail_keys, new_detail_keys, 'SteamWorkshopCatalog.parseDetail full description priority')

    # P0-1: Apply requiredtags[] filter in searchPublic & route logged-in users through searchPublic when tag active
    old_search_url_build = """    .line 413
    invoke-virtual {v0}, Lokhttp3/HttpUrl$Builder;->build()Lokhttp3/HttpUrl;"""
    new_search_url_build = """    invoke-static {v0}, Lcom/godot/game/TabletWorkshopCollectionHelper;->applySelectedTagQuery(Lokhttp3/HttpUrl$Builder;)V

    .line 413
    invoke-virtual {v0}, Lokhttp3/HttpUrl$Builder;->build()Lokhttp3/HttpUrl;"""
    cat_content = replace_once(cat_content, old_search_url_build, new_search_url_build, 'SteamWorkshopCatalog.searchPublic tag filter')

    old_auth_fallback_branch = """    .line 275
    .local v5, "steamId":Ljava/lang/Long;
    if-eqz v4, :cond_4"""
    new_auth_fallback_branch = """    .line 275
    .local v5, "steamId":Ljava/lang/Long;
    invoke-static {}, Lcom/godot/game/TabletWorkshopCollectionHelper;->getSelectedTag()Ljava/lang/String;

    move-result-object v3

    invoke-virtual {v3}, Ljava/lang/String;->isEmpty()Z

    move-result v3

    if-eqz v3, :cond_4

    if-eqz v4, :cond_4"""
    cat_content = replace_once(cat_content, old_auth_fallback_branch, new_auth_fallback_branch, 'SteamWorkshopCatalog.searchWithAuthenticatedFallback tag route')

    with open(cat_path, 'w', encoding='utf-8') as f:
        f.write(cat_content)

    # Clean BBCode tags (e.g., [h1]...[/h1]) from Workshop list card summary text
    holder_path = os.path.join(classes11, 'SteamWorkshopActivity$WorkshopItemHolder.smali')
    with open(holder_path, 'r', encoding='utf-8') as f:
        holder_content = f.read()
    old_holder_desc = """    invoke-virtual {p1}, Lcom/godot/game/SteamWorkshopCatalog$Item;->getDescription()Ljava/lang/String;

    move-result-object v1

    invoke-static {v1}, Landroid/text/TextUtils;->isEmpty(Ljava/lang/CharSequence;)Z

    move-result v1

    if-eqz v1, :cond_0

    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopItemHolder;->this$0:Lcom/godot/game/SteamWorkshopActivity;

    sget v2, Lcom/godot/game/R$string;->workshop_no_description:I

    invoke-virtual {v1, v2}, Lcom/godot/game/SteamWorkshopActivity;->getString(I)Ljava/lang/String;

    move-result-object v1

    goto :goto_0

    :cond_0
    invoke-virtual {p1}, Lcom/godot/game/SteamWorkshopCatalog$Item;->getDescription()Ljava/lang/String;

    move-result-object v1

    :goto_0
    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V"""
    new_holder_desc = """    invoke-virtual {p1}, Lcom/godot/game/SteamWorkshopCatalog$Item;->getDescription()Ljava/lang/String;

    move-result-object v1

    invoke-static {v1}, Lcom/godot/game/TabletUiHelper;->cleanWorkshopSummaryText(Ljava/lang/String;)Ljava/lang/String;

    move-result-object v1

    invoke-static {v1}, Landroid/text/TextUtils;->isEmpty(Ljava/lang/CharSequence;)Z

    move-result v2

    if-eqz v2, :goto_0

    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopItemHolder;->this$0:Lcom/godot/game/SteamWorkshopActivity;

    sget v2, Lcom/godot/game/R$string;->workshop_no_description:I

    invoke-virtual {v1, v2}, Lcom/godot/game/SteamWorkshopActivity;->getString(I)Ljava/lang/String;

    move-result-object v1

    :goto_0
    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V"""
    holder_content = replace_once(holder_content, old_holder_desc, new_holder_desc, 'WorkshopItemHolder clean BBCode summary')
    with open(holder_path, 'w', encoding='utf-8') as f:
        f.write(holder_content)

    ws_adapter_path = os.path.join(classes11, "SteamWorkshopActivity$WorkshopListAdapter.smali")
    with open(ws_adapter_path, "r", encoding="utf-8") as f:
        ad_content = f.read()
    old_margin = """    iget-object v2, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;->this$0:Lcom/godot/game/SteamWorkshopActivity;

    const/high16 v3, 0x41400000    # 12.0f

    invoke-static {v2, v3}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v2

    iput v2, v1, Landroidx/recyclerview/widget/RecyclerView$LayoutParams;->bottomMargin:I"""
    new_margin = """    iget-object v2, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;->this$0:Lcom/godot/game/SteamWorkshopActivity;

    invoke-static {v2}, Lcom/godot/game/ExtraSettingsUi;->isWideLayout(Landroid/content/Context;)Z

    move-result v2

    if-eqz v2, :cond_ws_item_port

    const/4 v2, 0x0

    goto :goto_ws_item_margin

    :cond_ws_item_port
    iget-object v2, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;->this$0:Lcom/godot/game/SteamWorkshopActivity;

    const/high16 v3, 0x41400000    # 12.0f

    invoke-static {v2, v3}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v2

    :goto_ws_item_margin
    iput v2, v1, Landroidx/recyclerview/widget/RecyclerView$LayoutParams;->bottomMargin:I"""
    ad_content = replace_once(ad_content, old_margin, new_margin, 'WorkshopListAdapter bottomMargin')
    with open(ws_adapter_path, "w", encoding="utf-8") as f:
        f.write(ad_content)
    print("SteamWorkshopActivity patched.")


def patch_package_and_strings(new_pkg, app_name_zh, app_name_en, app_name_hant):
    print(f"\n=== 11. Updating Package ({new_pkg}) & App Name ({app_name_zh}) ===")
    pkg_files = [
        'AndroidManifest.xml',
        'res/xml/game_shortcuts.xml',
        'res/xml/settings_shortcuts.xml',
        'smali_classes11/com/godot/game/BuildConfig.smali',
        'smali_classes11/com/godot/game/FileBrowserSupport.smali',
        'smali_classes11/com/godot/game/LogFileViewerActivity.smali',
        'smali_classes11/com/godot/game/LogViewerActivity.smali',
        'smali_classes11/com/godot/game/Sts2Application$Sts2CrashDataCollector.smali',
        'smali_classes11/com/godot/game/WorkshopImageViewerActivity.smali',
    ]
    for pf in pkg_files:
        p = os.path.join(TARGET_BASE, pf)
        with open(p, 'r', encoding='utf-8') as f:
            c = f.read()
        c = c.replace('com.megacrit.sts2re', new_pkg).replace('com.megacrit.sts2pad', new_pkg)
        assert new_pkg in c, f"{new_pkg} missing after replace in {pf}"
        with open(p, 'w', encoding='utf-8') as f:
            f.write(c)

    res_dir = os.path.join(TARGET_BASE, 'res')
    count = 0
    for root, _, files in os.walk(res_dir):
        if 'strings.xml' in files:
            fp = os.path.join(root, 'strings.xml')
            with open(fp, 'r', encoding='utf-8') as f:
                c = f.read()
            orig = c
            is_hant = 'Hant' in root
            is_en = os.path.basename(root) == 'values'
            title = app_name_hant if is_hant else (app_name_en if is_en else app_name_zh)
            c = re.sub(r'<string name="godot_project_name_string">.*?</string>', f'<string name="godot_project_name_string">{title}</string>', c)
            c = re.sub(r'<string name="game_home_title">.*?</string>', f'<string name="game_home_title">{title}</string>', c)
            c = c.replace('<string name="welcome_title">欢迎来到 StS2 手机版</string>', f'<string name="welcome_title">欢迎来到 {title}</string>')
            c = c.replace('<string name="welcome_title">Welcome to StS2 Mobile</string>', f'<string name="welcome_title">Welcome to {title}</string>')
            c = c.replace('<string name="welcome_title">歡迎使用 StS2 手機版</string>', f'<string name="welcome_title">歡迎使用 {title}</string>')
            if c != orig:
                with open(fp, 'w', encoding='utf-8') as f:
                    f.write(c)
                count += 1
    assert count >= 1, f"Expected updated strings.xml files, got {count}"


def patch_version_and_repo(classes11, version_name, version_code, repo_slug='yiuchunhyin-ai/Sts2MobileLauncher-Tablet-HD'):
    print(f"\n=== 11b. Setting Version ({version_name} / code={version_code}) & Update Repo ({repo_slug}) ===")
    yml_path = os.path.join(TARGET_BASE, 'apktool.yml')
    with open(yml_path, 'r', encoding='utf-8') as f:
        yml = f.read()
    yml = re.sub(r'(versionCode:\s*)\d+', rf'\g<1>{version_code}', yml)
    yml = re.sub(r'(versionName:\s*).*', rf'\g<1>{version_name}', yml)
    with open(yml_path, 'w', encoding='utf-8') as f:
        f.write(yml)

    bc_path = os.path.join(classes11, 'BuildConfig.smali')
    with open(bc_path, 'r', encoding='utf-8') as f:
        bc = f.read()
    bc = re.sub(r'(\.field public static final VERSION_CODE:I = )0x[0-9a-fA-F]+', rf'\g<1>{hex(version_code)}', bc)
    bc = re.sub(r'(\.field public static final VERSION_NAME:Ljava/lang/String; = )"[^"]*"', rf'\g<1>"{version_name}"', bc)
    with open(bc_path, 'w', encoding='utf-8') as f:
        f.write(bc)

    ab_path = os.path.join(classes11, 'AboutPage.smali')
    with open(ab_path, 'r', encoding='utf-8') as f:
        ab = f.read()
    display_ver = f'v{version_name}' if not str(version_name).startswith('v') else str(version_name)
    ab = ab.replace('const-string v8, "v0.1.15"', f'const-string v8, "{display_ver}"')
    ab = ab.replace(
        'https://github.com/ModinMobileSTS/Sts2MobileLauncher/issues/new',
        f'https://github.com/{repo_slug}/issues/new',
    )
    with open(ab_path, 'w', encoding='utf-8') as f:
        f.write(ab)

    uc_path = os.path.join(classes11, 'ExtraSettingsUpdateChecker.smali')
    with open(uc_path, 'r', encoding='utf-8') as f:
        uc = f.read()
    uc = uc.replace('const-string v5, "v0.1.15"', f'const-string v5, "{display_ver}"')
    uc = uc.replace('ModinMobileSTS/Sts2MobileLauncher', repo_slug)
    with open(uc_path, 'w', encoding='utf-8') as f:
        f.write(uc)

    # 更新弹窗里「当前版本」与「已是最新版」仍硬编码了原版基线 v0.1.15，
    # 这里统一替换为本次构建的版本号，避免与 About 页显示的 v1.0 不一致。
    gsa_path = os.path.join(classes11, 'GameSettingsActivity.smali')
    with open(gsa_path, 'r', encoding='utf-8') as f:
        gsa = f.read()
    gsa = gsa.replace('const-string v1, "v0.1.15"', f'const-string v1, "{display_ver}"')
    gsa = gsa.replace('const-string v3, "v0.1.15"', f'const-string v3, "{display_ver}"')
    assert f'const-string v1, "{display_ver}"' in gsa, "GameSettingsActivity already-latest version not patched"
    assert f'const-string v3, "{display_ver}"' in gsa, "GameSettingsActivity update-dialog version not patched"
    with open(gsa_path, 'w', encoding='utf-8') as f:
        f.write(gsa)


def patch_manifest_rotation():
    print("\n=== 11c. Declaring configChanges for SteamWorkshopActivity ===")
    p = os.path.join(TARGET_BASE, 'AndroidManifest.xml')
    with open(p, 'r', encoding='utf-8') as f:
        c = f.read()
    needle = (
        '<activity android:exported="false" android:label="@string/workshop_title" '
        'android:name="com.godot.game.SteamWorkshopActivity"'
    )
    assert needle in c, 'SteamWorkshopActivity manifest entry not found'
    if 'android:configChanges=' not in c[c.find(needle):c.find(needle) + 600]:
        c = c.replace(
            needle,
            needle + ' android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden|uiMode"',
            1,
        )
    with open(p, 'w', encoding='utf-8') as f:
        f.write(c)


def patch_about_strings():
    print("\n=== 11d. Updating About page author & update-check strings ===")
    updates = {
        'res/values-zh/strings.xml': [
            (
                '<string name="author_wsdx233_desc">此启动器作者，可以到B站我的动态查看更新，或者到Github查看此启动器源码</string>',
                '<string name="author_wsdx233_desc">原版启动器作者 · 本平板版基于其改造优化</string>',
            ),
            (
                '<string name="update_check_title">检查启动器更新</string>',
                '<string name="update_check_title">HD 版更新</string>',
            ),
            (
                '<string name="update_check_desc">启动时检查更新</string>',
                '<string name="update_check_desc">平板 HD 版更新检查</string>',
            ),
        ],
        'res/values-b+zh+Hant/strings.xml': [
            (
                '<string name="author_wsdx233_desc">此啟動器作者，可以到B站我的動態檢視更新，或者到Github檢視此啟動器原始碼</string>',
                '<string name="author_wsdx233_desc">原版啟動器作者 · 本平板版基於其改造最佳化</string>',
            ),
            (
                '<string name="update_check_title">檢查啟動器更新</string>',
                '<string name="update_check_title">HD 版更新</string>',
            ),
            (
                '<string name="update_check_desc">啟動時檢查更新</string>',
                '<string name="update_check_desc">平板 HD 版更新檢查</string>',
            ),
        ],
        'res/values/strings.xml': [
            (
                '<string name="author_wsdx233_desc">Main author of this mobile port.</string>',
                '<string name="author_wsdx233_desc">Original launcher author · Tablet fork based on his work</string>',
            ),
            (
                '<string name="update_check_title">Check for launcher updates</string>',
                '<string name="update_check_title">HD build updates</string>',
            ),
            (
                '<string name="update_check_desc">Automatically checks the GitHub releases of ModinMobileSTS/Sts2MobileLauncher when Extra Settings opens.</string>',
                '<string name="update_check_desc">Check Tablet HD updates</string>',
            ),
        ],
    }
    for rel, pairs in updates.items():
        p = os.path.join(TARGET_BASE, rel)
        with open(p, 'r', encoding='utf-8') as f:
            c = f.read()
        for old, new in pairs:
            assert old in c, f"Expected string not found in {rel}: {old[:70]}"
            c = c.replace(old, new)
        with open(p, 'w', encoding='utf-8') as f:
            f.write(c)
    print("About page author description and HD/upstream update-check strings updated.")


def patch_update_checker(classes11):
    print("\n=== 11c. Patching ExtraSettingsUpdateChecker with resilient fallback ===")
    p = os.path.join(classes11, 'ExtraSettingsUpdateChecker.smali')
    with open(p, 'r', encoding='utf-8') as f:
        c = f.read()

    new_method = """.method private static requestLatestRelease()Lorg/json/JSONObject;
    .locals 1
    .annotation system Ldalvik/annotation/Throws;
        value = {
            Ljava/lang/Exception;
        }
    .end annotation

    invoke-static {}, Lcom/godot/game/TabletUpdateCheckerHelper;->requestLatestRelease()Lorg/json/JSONObject;

    move-result-object v0

    return-object v0
.end method"""

    c2, n = re.subn(
        r'\.method private static requestLatestRelease\(\)Lorg/json/JSONObject;.*?\n\.end method',
        new_method,
        c,
        count=1,
        flags=re.S,
    )
    assert n == 1, f"requestLatestRelease replacement expected 1, got {n}"

    old_body_call = """    invoke-virtual {v0, v4, v3}, Lorg/json/JSONObject;->optString(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;

    move-result-object v9"""
    new_body_call = old_body_call + """

    invoke-static {v9}, Lcom/godot/game/TabletUpdateCheckerHelper;->plainTextFromMarkdown(Ljava/lang/String;)Ljava/lang/String;

    move-result-object v9"""
    c2 = replace_once(c2, old_body_call, new_body_call, 'ExtraSettingsUpdateChecker changelog markdown sanitize')
    with open(p, 'w', encoding='utf-8') as f:
        f.write(c2)
    print("ExtraSettingsUpdateChecker.requestLatestRelease -> TabletUpdateCheckerHelper (API -> atom -> latest redirect).")
    print("ExtraSettingsUpdateChecker changelog -> plainTextFromMarkdown.")


def patch_nav_rail_inset():
    print("\n=== 11e. Immersive rail + portrait chrome inset + compact version actions ===")
    p = os.path.join(TARGET_BASE, 'smali_classes11', 'com', 'godot', 'game', 'GameSettingsActivity.smali')
    with open(p, 'r', encoding='utf-8') as f:
        c = f.read()
    old = """    invoke-virtual {v1, v2, v4}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    .line 267"""
    new = """    invoke-virtual {v1, v2, v4}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    invoke-static {p0, v2}, Lcom/godot/game/TabletUiHelper;->configureImmersiveRail(Landroid/content/Context;Landroid/view/View;)V

    .line 267"""
    c = replace_once(c, old, new, 'GameSettingsActivity immersive nav rail (cutout + even distribution)')

    # 竖屏页面统一补状态栏留白（与横屏同一套 TabletUiHelper 逻辑）
    old_page = """    invoke-virtual {v1, v0, v2}, Landroid/widget/FrameLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    .line 432"""
    new_page = """    invoke-virtual {v1, v0, v2}, Landroid/widget/FrameLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    invoke-static {v0}, Lcom/godot/game/TabletUiHelper;->ensurePageChromeInset(Landroid/view/View;)V

    .line 432"""
    c = replace_once(c, old_page, new_page, 'GameSettingsActivity openTab portrait status bar inset')
    with open(p, 'w', encoding='utf-8') as f:
        f.write(c)

    # 竖屏关于页：追加「原版启动器更新」卡片
    p_about = os.path.join(TARGET_BASE, 'smali_classes11', 'com', 'godot', 'game', 'AboutPage.smali')
    with open(p_about, 'r', encoding='utf-8') as f:
        ca = f.read()
    old_about = """    invoke-static {v2, v1}, Lcom/godot/game/ExtraSettingsUi;->addCardSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 48"""
    new_about = """    invoke-static {v2, v1}, Lcom/godot/game/ExtraSettingsUi;->addCardSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    invoke-static {v2}, Lcom/godot/game/TabletAboutPageLayout;->appendUpstreamUpdateCard(Landroid/widget/LinearLayout;)V

    .line 48"""
    ca = replace_once(ca, old_about, new_about, 'AboutPage portrait upstream update card')
    with open(p_about, 'w', encoding='utf-8') as f:
        f.write(ca)

    # 竖屏模组页：标签 + 总开关包成胶囊
    p_mods = os.path.join(TARGET_BASE, 'smali_classes11', 'com', 'godot', 'game', 'ModsPage.smali')
    with open(p_mods, 'r', encoding='utf-8') as f:
        cm = f.read()
    old_mods = """    invoke-virtual {v1, v9}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 280"""
    new_mods = """    invoke-virtual {v1, v9}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    invoke-static {v1, v10, v9}, Lcom/godot/game/TabletModsPageLayout;->wrapPortraitSwitchPill(Landroid/widget/LinearLayout;Landroid/view/View;Landroid/view/View;)V

    .line 280"""
    cm = replace_once(cm, old_mods, new_mods, 'ModsPage portrait master switch pill')
    with open(p_mods, 'w', encoding='utf-8') as f:
        f.write(cm)

    # 版本管理页「导入 / Steam / 网盘」三个按钮紧凑化，避免 Steam 换行
    p2 = os.path.join(TARGET_BASE, 'smali_classes11', 'com', 'godot', 'game', 'GameVersionManagerPage.smali')
    with open(p2, 'r', encoding='utf-8') as f:
        c2 = f.read()
    old_btn = """    invoke-virtual {v12, v0}, Lcom/google/android/material/button/MaterialButton;->setOnClickListener(Landroid/view/View$OnClickListener;)V

    .line 242"""
    new_btn = """    invoke-virtual {v12, v0}, Lcom/google/android/material/button/MaterialButton;->setOnClickListener(Landroid/view/View$OnClickListener;)V

    invoke-static {v10}, Lcom/godot/game/TabletUiHelper;->compactActionButton(Landroid/view/View;)V

    invoke-static {v11}, Lcom/godot/game/TabletUiHelper;->compactActionButton(Landroid/view/View;)V

    invoke-static {v12}, Lcom/godot/game/TabletUiHelper;->compactActionButton(Landroid/view/View;)V

    .line 242"""
    c2 = replace_once(c2, old_btn, new_btn, 'GameVersionManagerPage compact payload action buttons')
    with open(p2, 'w', encoding='utf-8') as f:
        f.write(c2)
    print("Immersive nav rail top padding + compact version action buttons patched.")


def patch_v105_features():
    print("\n=== 11f. Update download/skip + badge + settings search hooks ===")
    # 1) 应用内安装更新需要 REQUEST_INSTALL_PACKAGES 权限
    manifest = os.path.join(TARGET_BASE, 'AndroidManifest.xml')
    with open(manifest, 'r', encoding='utf-8') as f:
        m = f.read()
    if 'android.permission.REQUEST_INSTALL_PACKAGES' not in m:
        old_perm = '    <uses-permission android:name="android.permission.INTERNET"/>'
        new_perm = old_perm + '\n    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES"/>'
        m = replace_once(m, old_perm, new_perm, 'AndroidManifest REQUEST_INSTALL_PACKAGES')
        with open(manifest, 'w', encoding='utf-8') as f:
            f.write(m)

    # 2) 更新弹窗按钮文案：明确是应用内下载
    for rel, value in (
        ('res/values/strings.xml', 'Download and install'),
        ('res/values-zh/strings.xml', '下载并安装'),
        ('res/values-b+zh+Hant/strings.xml', '下載並安裝'),
    ):
        p_str = os.path.join(TARGET_BASE, rel)
        with open(p_str, 'r', encoding='utf-8') as f:
            cs = f.read()
        if 'name="update_download"' in cs:
            cs = re.sub(r'<string name="update_download">.*?</string>', f'<string name="update_download">{value}</string>', cs, count=1)
            with open(p_str, 'w', encoding='utf-8') as f:
                f.write(cs)

    # 3) 更新弹窗：下载按钮改为应用内下载
    p = os.path.join(TARGET_BASE, 'smali_classes11', 'com', 'godot', 'game', 'GameSettingsActivity.smali')
    with open(p, 'r', encoding='utf-8') as f:
        c = f.read()

    old_download = """    .line 2874
    iget-object v0, p1, Lcom/godot/game/ExtraSettingsUpdateChecker$UpdateInfo;->releaseUrl:Ljava/lang/String;

    invoke-virtual {p0, v0}, Lcom/godot/game/GameSettingsActivity;->openUrl(Ljava/lang/String;)V"""
    new_download = """    .line 2874
    iget-object v0, p1, Lcom/godot/game/ExtraSettingsUpdateChecker$UpdateInfo;->versionName:Ljava/lang/String;

    invoke-static {p0, v0}, Lcom/godot/game/TabletUpdateInstaller;->downloadAndInstall(Landroid/app/Activity;Ljava/lang/String;)V"""
    c = replace_once(c, old_download, new_download, 'showUpdateDialog in-app download')

    # 4) 自定义更新弹窗：应用内下载 / 打开 Release / B站 / 稍后 四个独立入口
    method_pattern = re.compile(
        r'\.method private showUpdateDialog\(Lcom/godot/game/ExtraSettingsUpdateChecker\$UpdateInfo;\)V.*?\n\.end method',
        re.DOTALL,
    )
    new_method = """.method private showUpdateDialog(Lcom/godot/game/ExtraSettingsUpdateChecker$UpdateInfo;)V
    .locals 4
    .param p1, "updateInfo"    # Lcom/godot/game/ExtraSettingsUpdateChecker$UpdateInfo;

    iget-object v0, p1, Lcom/godot/game/ExtraSettingsUpdateChecker$UpdateInfo;->versionName:Ljava/lang/String;

    iget-object v1, p1, Lcom/godot/game/ExtraSettingsUpdateChecker$UpdateInfo;->changelog:Ljava/lang/String;

    iget-object v2, p1, Lcom/godot/game/ExtraSettingsUpdateChecker$UpdateInfo;->releaseUrl:Ljava/lang/String;

    invoke-static {p0, v0, v1, v2}, Lcom/godot/game/TabletUpdateDialog;->show(Landroid/app/Activity;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V

    return-void
.end method"""
    c, method_count = method_pattern.subn(new_method, c, count=1)
    assert method_count == 1, 'showUpdateDialog custom dialog replacement failed'
    with open(p, 'w', encoding='utf-8') as f:
        f.write(c)

    # 3) 设置页：每个分段渲染完成后注入搜索框
    ps = os.path.join(TARGET_BASE, 'smali_classes11', 'com', 'godot', 'game', 'SettingsPage.smali')
    with open(ps, 'r', encoding='utf-8') as f:
        cs = f.read()
    old_tail = """    .line 246
    .end local v0    # "exception":Ljava/lang/Exception;
    :goto_1
    return-void
.end method"""
    new_tail = """    .line 246
    .end local v0    # "exception":Ljava/lang/Exception;
    :goto_1
    iget-object v0, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    invoke-static {v0, p2}, Lcom/godot/game/TabletSettingsSearchHelper;->attach(Landroid/content/Context;Landroid/widget/LinearLayout;)V

    return-void
.end method"""
    cs = replace_once(cs, old_tail, new_tail, 'SettingsPage search attach')
    with open(ps, 'w', encoding='utf-8') as f:
        f.write(cs)
    print("Update download and settings search patched.")


def patch_more_diagnostics_nav():
    """一级导航：设置+关于收进「更多」，腾出「诊断」。"""
    # 字符串
    strings = {
        'res/values/strings.xml': (
            '<string name="tab_diagnostics">Diagnostics</string>\n'
            '    <string name="tab_more">More</string>\n'
        ),
        'res/values-zh/strings.xml': (
            '<string name="tab_diagnostics">诊断</string>\n'
            '    <string name="tab_more">更多</string>\n'
        ),
        'res/values-b+zh+Hant/strings.xml': (
            '<string name="tab_diagnostics">診斷</string>\n'
            '    <string name="tab_more">更多</string>\n'
        ),
    }
    for rel, block in strings.items():
        p_str = os.path.join(TARGET_BASE, rel)
        if not os.path.exists(p_str):
            continue
        with open(p_str, 'r', encoding='utf-8') as f:
            cs = f.read()
        if 'name="tab_diagnostics"' not in cs:
            cs = cs.replace('</resources>', '    ' + block + '</resources>')
            with open(p_str, 'w', encoding='utf-8') as f:
                f.write(cs)

    # 注意：不能新增 id 后直接引用 R$id 字段（R$id 为预编译 smali，新增字段会 NoSuchFieldError）。
    # 「更多」页内部跳转复用现有 R$id：button_open_settings / button_about。
    p_ids = os.path.join(TARGET_BASE, 'res', 'values', 'ids.xml')
    with open(p_ids, 'r', encoding='utf-8') as f:
        ci = f.read()
    if 'name="nav_legacy_settings"' in ci or 'name="nav_legacy_about"' in ci:
        ci = ci.replace('    <item type="id" name="nav_legacy_settings" />\n', '')
        ci = ci.replace('    <item type="id" name="nav_legacy_about" />\n', '')
        with open(p_ids, 'w', encoding='utf-8') as f:
            f.write(ci)

    # 菜单：设置→诊断，关于→更多
    p_menu = os.path.join(TARGET_BASE, 'res', 'menu', 'menu_extra_settings_nav.xml')
    with open(p_menu, 'r', encoding='utf-8') as f:
        cm = f.read()
    cm = cm.replace(
        '<item android:icon="@drawable/ic_settings_24" android:id="@id/nav_settings" android:orderInCategory="5" android:title="@string/tab_settings" />',
        '<item android:icon="@drawable/ic_ms_bug_report_24" android:id="@id/nav_settings" android:orderInCategory="5" android:title="@string/tab_diagnostics" />'
    )
    cm = cm.replace(
        '<item android:icon="@drawable/ic_info_24" android:id="@id/nav_about" android:orderInCategory="6" android:title="@string/tab_about" />',
        '<item android:icon="@drawable/ic_ms_more_horiz_24" android:id="@id/nav_about" android:orderInCategory="6" android:title="@string/tab_more" />'
    )
    with open(p_menu, 'w', encoding='utf-8') as f:
        f.write(cm)

    # GameSettingsActivity：图标覆盖 + openTab + 内部打开设置/关于
    p_activity = os.path.join(TARGET_BASE, 'smali_classes11', 'com', 'godot', 'game', 'GameSettingsActivity.smali')
    with open(p_activity, 'r', encoding='utf-8') as f:
        ca = f.read()

    ca = ca.replace(
        """    sget v3, Lcom/godot/game/R$id;->nav_settings:I

    invoke-interface {v2, v3}, Landroid/view/Menu;->findItem(I)Landroid/view/MenuItem;

    move-result-object v2

    const-string v3, "settings\"""",
        """    sget v3, Lcom/godot/game/R$id;->nav_settings:I

    invoke-interface {v2, v3}, Landroid/view/Menu;->findItem(I)Landroid/view/MenuItem;

    move-result-object v2

    const-string v3, "bug_report\""""
    )
    ca = ca.replace(
        """    sget v3, Lcom/godot/game/R$id;->nav_about:I

    invoke-interface {v2, v3}, Landroid/view/Menu;->findItem(I)Landroid/view/MenuItem;

    move-result-object v2

    const-string v3, "info\"""",
        """    sget v3, Lcom/godot/game/R$id;->nav_about:I

    invoke-interface {v2, v3}, Landroid/view/Menu;->findItem(I)Landroid/view/MenuItem;

    move-result-object v2

    const-string v3, "more_horiz\""""
    )

    old_settings_case = """    :cond_4
    sget v0, Lcom/godot/game/R$id;->nav_settings:I

    if-ne p1, v0, :cond_5

    .line 422
    new-instance v0, Lcom/godot/game/SettingsPage;

    iget-object v1, p0, Lcom/godot/game/GameSettingsActivity;->repository:Lcom/godot/game/ExtraSettingsRepository;

    invoke-direct {v0, p0, v1, p0}, Lcom/godot/game/SettingsPage;-><init>(Landroid/content/Context;Lcom/godot/game/ExtraSettingsRepository;Lcom/godot/game/ExtraSettingsActions;)V

    invoke-virtual {v0}, Lcom/godot/game/SettingsPage;->build()Landroid/view/View;

    move-result-object v0

    .restart local v0    # "page":Landroid/view/View;
    goto :goto_0

    .line 423
    .end local v0    # "page":Landroid/view/View;
    :cond_5
"""
    new_settings_case = """    :cond_4
    sget v0, Lcom/godot/game/R$id;->button_open_settings:I

    if-ne p1, v0, :cond_4a

    new-instance v0, Lcom/godot/game/SettingsPage;

    iget-object v1, p0, Lcom/godot/game/GameSettingsActivity;->repository:Lcom/godot/game/ExtraSettingsRepository;

    invoke-direct {v0, p0, v1, p0}, Lcom/godot/game/SettingsPage;-><init>(Landroid/content/Context;Lcom/godot/game/ExtraSettingsRepository;Lcom/godot/game/ExtraSettingsActions;)V

    invoke-virtual {v0}, Lcom/godot/game/SettingsPage;->build()Landroid/view/View;

    move-result-object v0

    goto :goto_0

    :cond_4a
    sget v0, Lcom/godot/game/R$id;->button_about:I

    if-ne p1, v0, :cond_4b

    new-instance v0, Lcom/godot/game/AboutPage;

    invoke-direct {v0, p0, p0}, Lcom/godot/game/AboutPage;-><init>(Landroid/content/Context;Lcom/godot/game/ExtraSettingsActions;)V

    invoke-virtual {v0}, Lcom/godot/game/AboutPage;->build()Landroid/view/View;

    move-result-object v0

    goto :goto_0

    :cond_4b
    sget v0, Lcom/godot/game/R$id;->nav_settings:I

    if-ne p1, v0, :cond_5

    invoke-static {p0, p0}, Lcom/godot/game/TabletDiagnosticsPage;->create(Lcom/godot/game/GameSettingsActivity;Lcom/godot/game/ExtraSettingsActions;)Landroid/view/View;

    move-result-object v0

    goto :goto_0

    .line 423
    .end local v0    # "page":Landroid/view/View;
    :cond_5
"""
    ca = replace_once(ca, old_settings_case, new_settings_case, 'openTab legacy settings/about + diagnostics')

    old_about_case = """    :cond_5
    sget v0, Lcom/godot/game/R$id;->nav_about:I

    if-ne p1, v0, :cond_6

    .line 424
    new-instance v0, Lcom/godot/game/AboutPage;

    invoke-direct {v0, p0, p0}, Lcom/godot/game/AboutPage;-><init>(Landroid/content/Context;Lcom/godot/game/ExtraSettingsActions;)V

    invoke-virtual {v0}, Lcom/godot/game/AboutPage;->build()Landroid/view/View;

    move-result-object v0

    .restart local v0    # "page":Landroid/view/View;
    goto :goto_0

    .line 426
    .end local v0    # "page":Landroid/view/View;
    :cond_6
"""
    new_about_case = """    :cond_5
    sget v0, Lcom/godot/game/R$id;->nav_about:I

    if-ne p1, v0, :cond_6

    .line 424
    invoke-static {p0}, Lcom/godot/game/TabletMorePage;->create(Lcom/godot/game/GameSettingsActivity;)Landroid/view/View;

    move-result-object v0

    goto :goto_0

    .line 426
    .end local v0    # "page":Landroid/view/View;
    :cond_6
"""
    ca = replace_once(ca, old_about_case, new_about_case, 'openTab more page')

    if '.method public openSettings()V' not in ca:
        methods = """.method public openSettings()V
    .locals 2

    sget v0, Lcom/godot/game/R$id;->nav_about:I

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->selectNavigationItem(I)V

    const/4 v1, 0x1

    iput-boolean v1, p0, Lcom/godot/game/GameSettingsActivity;->subPageFromMore:Z

    sget v0, Lcom/godot/game/R$id;->button_open_settings:I

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->openTab(I)V

    sget v0, Lcom/godot/game/R$id;->nav_about:I

    invoke-static {p0, v0}, Lcom/godot/game/ExtraSettingsPreferences;->setLastSelectedMainTab(Landroid/content/Context;I)V

    return-void
.end method

.method public openAbout()V
    .locals 2

    sget v0, Lcom/godot/game/R$id;->nav_about:I

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->selectNavigationItem(I)V

    const/4 v1, 0x1

    iput-boolean v1, p0, Lcom/godot/game/GameSettingsActivity;->subPageFromMore:Z

    sget v0, Lcom/godot/game/R$id;->button_about:I

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->openTab(I)V

    sget v0, Lcom/godot/game/R$id;->nav_about:I

    invoke-static {p0, v0}, Lcom/godot/game/ExtraSettingsPreferences;->setLastSelectedMainTab(Landroid/content/Context;I)V

    return-void
.end method

.method public openMore()V
    .locals 1

    const/4 v0, 0x0

    iput-boolean v0, p0, Lcom/godot/game/GameSettingsActivity;->subPageFromMore:Z

    sget v0, Lcom/godot/game/R$id;->nav_about:I

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->selectNavigationItem(I)V

    sget v0, Lcom/godot/game/R$id;->nav_about:I

    invoke-static {p0, v0}, Lcom/godot/game/ExtraSettingsPreferences;->setLastSelectedMainTab(Landroid/content/Context;I)V

    return-void
.end method

"""
        ca = ca.replace('.method private openTab(I)V', methods + '.method private openTab(I)V', 1)

    # 子页标记字段（设置/关于从「更多」进入时置位，返回键据此回到更多页）
    if '.field private subPageFromMore:Z' not in ca:
        ca = ca.replace(
            '''.field private currentTabId:I''',
            '''.field private currentTabId:I

.field private subPageFromMore:Z''',
            1,
        )

    # openTab：切到任何其它一级页时清除子页标记
    if ':cond_sub_more_keep' not in ca:
        ca = ca.replace(
            '''    .locals 4
    .param p1, "itemId"    # I

    .line 409''',
            '''    .locals 4
    .param p1, "itemId"    # I

    sget v2, Lcom/godot/game/R$id;->button_open_settings:I

    if-ne p1, v2, :cond_sub_more_keep

    sget v2, Lcom/godot/game/R$id;->button_about:I

    if-ne p1, v2, :cond_sub_more_keep

    const/4 v2, 0x0

    iput-boolean v2, p0, Lcom/godot/game/GameSettingsActivity;->subPageFromMore:Z

    :cond_sub_more_keep

    .line 409''',
            1,
        )

    # onBackPressed：设置/关于页按返回 → 回到「更多」页
    if ':cond_sub_back_normal' not in ca:
        ca = ca.replace(
            '''.method public onBackPressed()V
    .locals 3

    .line 3060''',
            '''.method public onBackPressed()V
    .locals 3

    iget-boolean v0, p0, Lcom/godot/game/GameSettingsActivity;->subPageFromMore:Z

    if-eqz v0, :cond_sub_back_normal

    const/4 v0, 0x0

    iput-boolean v0, p0, Lcom/godot/game/GameSettingsActivity;->subPageFromMore:Z

    sget v0, Lcom/godot/game/R$id;->nav_about:I

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->selectNavigationItem(I)V

    sget v0, Lcom/godot/game/R$id;->nav_about:I

    invoke-static {p0, v0}, Lcom/godot/game/ExtraSettingsPreferences;->setLastSelectedMainTab(Landroid/content/Context;I)V

    return-void

    :cond_sub_back_normal

    .line 3060''',
            1,
        )

    # 首页/存档状态卡的「设置」入口仍调用 openSettingsTab()，现在 nav_settings 已被改为「诊断」，
    # 需重定向到真正的设置页（openSettings），避免跳到诊断页。
    old_open_settings_tab = """.method public openSettingsTab()V
    .locals 1

    .line 2885
    sget v0, Lcom/godot/game/R$id;->nav_settings:I

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->selectNavigationItem(I)V

    .line 2886
    return-void
.end method"""
    new_open_settings_tab = """.method public openSettingsTab()V
    .locals 0

    invoke-virtual {p0}, Lcom/godot/game/GameSettingsActivity;->openSettings()V

    return-void
.end method"""
    ca = replace_once(ca, old_open_settings_tab, new_open_settings_tab, 'GameSettingsActivity.openSettingsTab -> settings page')

    with open(p_activity, 'w', encoding='utf-8') as f:
        f.write(ca)


def patch_llm_log_analysis():
    """日志助手：配置弹窗增加“获取模型列表”；HTTP 错误带出响应正文。"""
    p_activity = os.path.join(TARGET_BASE, 'smali_classes12', 'com', 'godot', 'game', 'loganalysis', 'LogAnalysisActivity.smali')
    with open(p_activity, 'r', encoding='utf-8') as f:
        ca = f.read()
    if 'TabletLlmModelFetcher' not in ca:
        old_model = """    .line 277
    .local v15, "model":Lcom/google/android/material/textfield/TextInputEditText;
    sget v0, Lcom/godot/game/R$string;->log_analysis_effort:I"""
        new_model = """    .line 277
    .local v15, "model":Lcom/google/android/material/textfield/TextInputEditText;
    invoke-static {v9, v10, v13, v14, v15}, Lcom/godot/game/TabletLlmModelFetcher;->attach(Landroid/app/Activity;Landroid/widget/LinearLayout;Lcom/google/android/material/textfield/TextInputEditText;Lcom/google/android/material/textfield/TextInputEditText;Lcom/google/android/material/textfield/TextInputEditText;)V

    sget v0, Lcom/godot/game/R$string;->log_analysis_effort:I"""
        ca = replace_once(ca, old_model, new_model, 'LogAnalysisActivity model fetch button')
        with open(p_activity, 'w', encoding='utf-8') as f:
            f.write(ca)

    p_client = os.path.join(TARGET_BASE, 'smali_classes14', 'com', 'godot', 'game', 'llm', 'OpenAiClient.smali')
    with open(p_client, 'r', encoding='utf-8') as f:
        cc = f.read()
    if 'TabletLlmErrorHelper' not in cc:
        old_error = r"""    :cond_7
    new-instance v2, Lcom/godot/game/llm/OpenAiClient$ReplyException;

    new-instance v5, Ljava/lang/StringBuilder;

    invoke-direct {v5}, Ljava/lang/StringBuilder;-><init>()V

    const-string v6, "\u670d\u52a1\u8fd4\u56de HTTP "

    invoke-virtual {v5, v6}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v5

    invoke-virtual {v4}, Lokhttp3/Response;->code()I

    move-result v6

    invoke-virtual {v5, v6}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    move-result-object v5

    const-string v6, "\uff1b\u8bf7\u68c0\u67e5\u5730\u5740\u3001\u5bc6\u94a5\u3001\u6a21\u578b\u548c\u5de5\u5177\u652f\u6301"

    invoke-virtual {v5, v6}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    move-result-object v5

    invoke-virtual {v5}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v5

    invoke-direct {v2, v5}, Lcom/godot/game/llm/OpenAiClient$ReplyException;-><init>(Ljava/lang/String;)V"""
        new_error = """    :cond_7
    new-instance v2, Lcom/godot/game/llm/OpenAiClient$ReplyException;

    invoke-static {v4}, Lcom/godot/game/TabletLlmErrorHelper;->httpError(Lokhttp3/Response;)Ljava/lang/String;

    move-result-object v5

    invoke-direct {v2, v5}, Lcom/godot/game/llm/OpenAiClient$ReplyException;-><init>(Ljava/lang/String;)V"""
        cc = replace_once(cc, old_error, new_error, 'OpenAiClient error body')
        with open(p_client, 'w', encoding='utf-8') as f:
            f.write(cc)


def patch_workshop_nav():
    print("\n=== 11g. Workshop nav entry (rail + bottom nav) ===")
    menu_path = os.path.join(TARGET_BASE, 'res', 'menu', 'menu_extra_settings_nav.xml')
    menu_xml = """<?xml version="1.0" encoding="utf-8"?>
<menu
  xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:icon="@drawable/ic_controller_24" android:id="@id/nav_game" android:orderInCategory="1" android:title="@string/tab_game" />
    <item android:icon="@drawable/ic_extension_24" android:id="@id/nav_mods" android:orderInCategory="2" android:title="@string/tab_mods" />
    <item android:icon="@drawable/ic_steam_24" android:id="@+id/nav_workshop" android:orderInCategory="3" android:title="@string/tab_workshop" />
    <item android:icon="@drawable/ic_layers_24" android:id="@id/nav_versions" android:orderInCategory="4" android:title="@string/tab_versions" />
    <item android:icon="@drawable/ic_settings_24" android:id="@id/nav_settings" android:orderInCategory="5" android:title="@string/tab_settings" />
    <item android:icon="@drawable/ic_info_24" android:id="@id/nav_about" android:orderInCategory="6" android:title="@string/tab_about" />
</menu>
"""
    with open(menu_path, 'w', encoding='utf-8') as f:
        f.write(menu_xml)

    for rel, value in (
        ('res/values/strings.xml', 'Workshop'),
        ('res/values-zh/strings.xml', '工坊'),
        ('res/values-b+zh+Hant/strings.xml', '工坊'),
    ):
        p = os.path.join(TARGET_BASE, rel)
        with open(p, 'r', encoding='utf-8') as f:
            c = f.read()
        if 'name="tab_workshop"' in c:
            c = re.sub(r'<string name="tab_workshop">.*?</string>', f'<string name="tab_workshop">{value}</string>', c, count=1)
        else:
            c = c.replace('</resources>', f'    <string name="tab_workshop">{value}</string>\n</resources>', 1)
        with open(p, 'w', encoding='utf-8') as f:
            f.write(c)

    p = os.path.join(TARGET_BASE, 'smali_classes11', 'com', 'godot', 'game', 'GameSettingsActivity.smali')
    with open(p, 'r', encoding='utf-8') as f:
        c = f.read()
    old_listener = """.method private synthetic lambda$configureNavigationBar$4(Landroid/view/MenuItem;)Z
    .locals 1
    .param p1, "item"    # Landroid/view/MenuItem;

    .line 319
    invoke-interface {p1}, Landroid/view/MenuItem;->getItemId()I

    move-result v0

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->openTab(I)V

    .line 320
    const/4 v0, 0x1

    return v0
.end method"""
    new_listener = """.method private synthetic lambda$configureNavigationBar$4(Landroid/view/MenuItem;)Z
    .locals 2
    .param p1, "item"    # Landroid/view/MenuItem;

    .line 319
    invoke-interface {p1}, Landroid/view/MenuItem;->getOrder()I

    move-result v0

    const/4 v1, 0x3

    if-ne v0, v1, :cond_tablet_workshop_nav

    invoke-virtual {p0}, Lcom/godot/game/GameSettingsActivity;->openSteamWorkshop()V

    const/4 v0, 0x0

    return v0

    :cond_tablet_workshop_nav
    invoke-interface {p1}, Landroid/view/MenuItem;->getItemId()I

    move-result v0

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->openTab(I)V

    .line 320
    const/4 v0, 0x1

    return v0
.end method"""
    c = replace_once(c, old_listener, new_listener, 'GameSettingsActivity workshop nav listener')
    with open(p, 'w', encoding='utf-8') as f:
        f.write(c)

    # 模组页移除「创意工坊」chip，统一从导航栏「工坊」进入
    p_mods = os.path.join(TARGET_BASE, 'smali_classes11', 'com', 'godot', 'game', 'ModsPage.smali')
    with open(p_mods, 'r', encoding='utf-8') as f:
        cm = f.read()
    old_chip = """    .line 331
    sget v3, Lcom/godot/game/R$string;->workshop_open:I

    sget v8, Lcom/godot/game/R$drawable;->ic_steam_24:I

    new-instance v9, Lcom/godot/game/ModsPage$$ExternalSyntheticLambda36;

    invoke-direct {v9, p0}, Lcom/godot/game/ModsPage$$ExternalSyntheticLambda36;-><init>(Lcom/godot/game/ModsPage;)V

    invoke-direct {p0, v3, v8, v9}, Lcom/godot/game/ModsPage;->actionChip(IILjava/util/function/Consumer;)Lcom/google/android/material/button/MaterialButton;

    move-result-object v3

    invoke-virtual {v7, v3}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 332
    invoke-direct {p0, v7}, Lcom/godot/game/ModsPage;->addChipGap(Landroid/widget/LinearLayout;)V

"""
    cm = replace_once(cm, old_chip, '', 'ModsPage remove workshop chip')
    with open(p_mods, 'w', encoding='utf-8') as f:
        f.write(cm)

    # 工坊顶栏：搜索按钮从标题左侧移到右侧下载/设置按钮组
    p_ws = os.path.join(TARGET_BASE, 'smali_classes11', 'com', 'godot', 'game', 'SteamWorkshopActivity.smali')
    with open(p_ws, 'r', encoding='utf-8') as f:
        cw = f.read()
    old_search = """    .line 585
    if-eqz p4, :cond_3

    .line 586
    sget v7, Lcom/godot/game/R$drawable;->ic_search_24:I

    invoke-static {p0, v7}, Lcom/godot/game/ExtraSettingsUi;->iconButton(Landroid/content/Context;I)Lcom/google/android/material/button/MaterialButton;

    move-result-object v7

    .line 587
    .local v7, "search":Lcom/google/android/material/button/MaterialButton;
    sget v8, Lcom/godot/game/R$string;->workshop_search:I

    invoke-virtual {p0, v8}, Lcom/godot/game/SteamWorkshopActivity;->getString(I)Ljava/lang/String;

    move-result-object v8

    invoke-virtual {v7, v8}, Lcom/google/android/material/button/MaterialButton;->setContentDescription(Ljava/lang/CharSequence;)V

    .line 588
    new-instance v8, Lcom/godot/game/SteamWorkshopActivity$$ExternalSyntheticLambda8;

    invoke-direct {v8, p0}, Lcom/godot/game/SteamWorkshopActivity$$ExternalSyntheticLambda8;-><init>(Lcom/godot/game/SteamWorkshopActivity;)V

    invoke-virtual {v7, v8}, Lcom/google/android/material/button/MaterialButton;->setOnClickListener(Landroid/view/View$OnClickListener;)V

    .line 589
    invoke-virtual {v4, v7}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 590
    iput-object v7, p0, Lcom/godot/game/SteamWorkshopActivity;->workshopListSearchButton:Lcom/google/android/material/button/MaterialButton;

    .line 593
    .end local v7    # "search":Lcom/google/android/material/button/MaterialButton;
    :cond_3
"""
    cw = replace_once(cw, old_search, '', 'SteamWorkshopActivity remove left search button')
    old_settings_add = """    .line 613
    invoke-virtual {v4, v8}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 614
    .end local v1    # "steam":Lcom/google/android/material/button/MaterialButton;"""
    new_settings_add = """    .line 613
    invoke-virtual {v4, v8}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    if-eqz p4, :cond_tablet_ws_search_done

    sget v7, Lcom/godot/game/R$drawable;->ic_ms_refresh_24:I

    invoke-static {p0, v7}, Lcom/godot/game/ExtraSettingsUi;->iconButton(Landroid/content/Context;I)Lcom/google/android/material/button/MaterialButton;

    move-result-object v7

    invoke-static {p0, v7}, Lcom/godot/game/TabletWorkshopRefreshHelper;->styleRefreshButton(Lcom/godot/game/SteamWorkshopActivity;Lcom/google/android/material/button/MaterialButton;)V

    invoke-virtual {v4, v7}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    sget v7, Lcom/godot/game/R$drawable;->ic_search_24:I

    invoke-static {p0, v7}, Lcom/godot/game/ExtraSettingsUi;->iconButton(Landroid/content/Context;I)Lcom/google/android/material/button/MaterialButton;

    move-result-object v7

    sget v9, Lcom/godot/game/R$string;->workshop_search:I

    invoke-virtual {p0, v9}, Lcom/godot/game/SteamWorkshopActivity;->getString(I)Ljava/lang/String;

    move-result-object v9

    invoke-virtual {v7, v9}, Lcom/google/android/material/button/MaterialButton;->setContentDescription(Ljava/lang/CharSequence;)V

    new-instance v9, Lcom/godot/game/SteamWorkshopActivity$$ExternalSyntheticLambda8;

    invoke-direct {v9, p0}, Lcom/godot/game/SteamWorkshopActivity$$ExternalSyntheticLambda8;-><init>(Lcom/godot/game/SteamWorkshopActivity;)V

    invoke-virtual {v7, v9}, Lcom/google/android/material/button/MaterialButton;->setOnClickListener(Landroid/view/View$OnClickListener;)V

    invoke-virtual {v4, v7}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    iput-object v7, p0, Lcom/godot/game/SteamWorkshopActivity;->workshopListSearchButton:Lcom/google/android/material/button/MaterialButton;

    :cond_tablet_ws_search_done
    .line 614
    .end local v1    # "steam":Lcom/google/android/material/button/MaterialButton;"""
    cw = replace_once(cw, old_settings_add, new_settings_add, 'SteamWorkshopActivity move search button right')
    with open(p_ws, 'w', encoding='utf-8') as f:
        f.write(cw)

    pbn = os.path.join(TARGET_BASE, 'smali', 'com', 'google', 'android', 'material', 'bottomnavigation', 'BottomNavigationView.smali')
    with open(pbn, 'r', encoding='utf-8') as f:
        cb = f.read()
    old_meta = """.method public getMaxItemCount()I
    .locals 1

    .line 213
    const/4 v0, 0x5"""
    new_meta = """.method public getMaxItemCount()I
    .locals 1

    .line 213
    const/4 v0, 0x6"""
    if 'const/4 v0, 0x6' not in cb:
        cb = replace_once(cb, old_meta, new_meta, 'BottomNavigationView max item count')
    cb = cb.replace('.field private static final MAX_ITEM_COUNT:I = 0x5', '.field private static final MAX_ITEM_COUNT:I = 0x6')
    with open(pbn, 'w', encoding='utf-8') as f:
        f.write(cb)
    print("Workshop nav entry patched (menu + listener + bottom nav max count).")


def sanity_checks_and_build(new_pkg, apk_name_tag, desktop_name):
    print("\n=== 12. Static Sanity Checks & APK Build + Sign ===")
    classes11 = os.path.join(TARGET_BASE, 'smali_classes11', 'com', 'godot', 'game')
    build_dir = os.path.join(TARGET_BASE, 'build')
    if os.path.exists(build_dir):
        shutil.rmtree(build_dir)

    seen_classes = {}
    for fn in os.listdir(classes11):
        if fn.endswith('.smali'):
            with open(os.path.join(classes11, fn), 'r', encoding='utf-8') as f:
                for line in f:
                    if line.startswith('.class '):
                        cname = line.strip().split()[-1]
                        assert cname not in seen_classes, f"Duplicate class {cname} in {fn} and {seen_classes[cname]}"
                        seen_classes[cname] = fn
                        break

    for root, _, files in os.walk('\\\\?\\' + TARGET_BASE):
        for fn in files:
            if fn.endswith(('.xml', '.smali', '.yml', '.json')):
                p = os.path.join(root, fn)
                with open(p, 'r', encoding='utf-8', errors='ignore') as fp:
                    txt = fp.read()
                assert 'com.megacrit.sts2re' not in txt, f"Leftover com.megacrit.sts2re found in {p}"

    print(f"Static checks passed ({len(seen_classes)} classes in com/godot/game, 0 duplicates).")

    unsigned_apk = os.path.join(SCRATCH, f'{apk_name_tag}_unsigned.apk')
    aligned_apk = os.path.join(SCRATCH, f'{apk_name_tag}_aligned.apk')
    signed_out = os.path.join(SCRATCH, 'signed_tablet_out')
    if os.path.exists(signed_out):
        shutil.rmtree(signed_out)
    os.makedirs(signed_out, exist_ok=True)

    run(['java', '-jar', APKTOOL_JAR, 'b', TARGET_BASE, '-o', unsigned_apk])
    # 必须同时生成 v1(JAR) + v2 + v3 签名：uber-apk-signer 在 minSdk>=24 时默认跳过 v1，
    # 会让仅检查 META-INF 签名文件的旧设备/第三方安装器报「安装包没有签名文件」。
    assert os.path.exists(ZIPALIGN_EXE), f"zipalign not found: {ZIPALIGN_EXE}"
    assert os.path.exists(APKSIGNER_BAT), f"apksigner not found: {APKSIGNER_BAT}"
    run([ZIPALIGN_EXE, '-f', '-p', '4', unsigned_apk, aligned_apk])
    signed_apk = os.path.join(signed_out, os.path.basename(aligned_apk).replace('_aligned.apk', '-signed.apk'))
    assert os.path.exists(RELEASE_KEYSTORE), f"keystore not found: {RELEASE_KEYSTORE}"
    run([
        APKSIGNER_BAT, 'sign',
        '--v1-signing-enabled', 'true',
        '--v2-signing-enabled', 'true',
        '--v3-signing-enabled', 'true',
        '--ks', RELEASE_KEYSTORE,
        '--ks-key-alias', 'androiddebugkey',
        '--ks-pass', 'pass:android',
        '--key-pass', 'pass:android',
        '--in', aligned_apk,
        '--out', signed_apk,
    ])
    verify_res = subprocess.run(
        [APKSIGNER_BAT, 'verify', '--verbose', '--print-certs', '--min-sdk-version', '21', signed_apk],
        capture_output=True, text=True, encoding='utf-8', errors='replace', check=True,
    )
    print(verify_res.stdout.strip())
    assert 'Verified using v1 scheme (JAR signing): true' in verify_res.stdout, 'v1 JAR signing missing'
    assert 'Verified using v2 scheme (APK Signature Scheme v2): true' in verify_res.stdout, 'v2 signing missing'
    assert 'Verified using v3 scheme (APK Signature Scheme v3): true' in verify_res.stdout, 'v3 signing missing'

    with zipfile.ZipFile(signed_apk, 'r') as z:
        meta_names = z.namelist()
    assert 'META-INF/MANIFEST.MF' in meta_names, 'v1 META-INF/MANIFEST.MF missing'
    assert any(n.startswith('META-INF/') and n.endswith('.SF') for n in meta_names), 'v1 .SF signature file missing'
    assert any(n.startswith('META-INF/') and n.endswith('.RSA') for n in meta_names), 'v1 .RSA signature block missing'
    print('Signature verified: v1(JAR) + v2 + v3, META-INF JAR signature files present')

    with zipfile.ZipFile(signed_apk, 'r') as z:
        names = z.namelist()
        manifest_bin = z.read('AndroidManifest.xml')
        c11 = z.read('classes11.dex')
        assert new_pkg.encode('utf-16le') in manifest_bin, f"{new_pkg} missing in AndroidManifest.xml"
        assert b'Lcom/godot/game/TabletGamePageLayout;' in c11
        assert b'Lcom/godot/game/TabletModsPageLayout;' in c11
        assert b'Lcom/godot/game/TabletModCoverLoader;' in c11
        assert b'Lcom/godot/game/TabletBootOverlayController;' in c11
        assert b'Lcom/godot/game/TabletWorkshopHistoryStore;' in c11
        assert b'Lcom/godot/game/TabletWorkshopFavoritesStore;' in c11
        assert b'Lcom/godot/game/TabletWorkshopWorkspaceLayout;' in c11
        assert b'Lcom/godot/game/TabletWorkshopTabCacheHelper;' in c11
        assert b'Lcom/godot/game/TabletWorkshopCacheHelper;' in c11
        assert b'Lcom/godot/game/TabletDisplayRefreshHelper;' in c11
        assert b'Lcom/godot/game/TabletUpdateCheckCoordinator;' in c11
        assert b'Lcom/godot/game/TabletSteamPresenceService;' in c11
        assert b'Lcom/godot/game/TabletSteamCloudEnhancer;' in c11
        assert b'Lcom/godot/game/TabletPageTransition;' in c11
        assert b'Lcom/godot/game/TabletThemeManager;' in c11
        assert b'Lcom/godot/game/TabletHaptics;' in c11
        assert b'Lcom/godot/game/TabletModMetaStore;' in c11
        assert b'Lcom/godot/game/TabletWhatsNewDialog;' in c11
        assert b'Lcom/godot/game/TabletVersionManagerLayout;' in c11
        assert b'Lcom/godot/game/TabletSettingsPageLayout;' in c11
        assert b'Lcom/godot/game/TabletAboutPageLayout;' in c11
        assert b'Lcom/godot/game/TabletUiHelper;' in c11
        assert b'Lcom/godot/game/GridSpacingItemDecoration;' in c11
        assert b'Lcom/godot/game/TabletQuickKeysBarController;' in c11
        assert b'Lcom/godot/game/TabletCrashDiagnosticsHelper;' in c11
        assert b'Lcom/godot/game/TabletImageGalleryHelper;' in c11
        assert b'Lcom/godot/game/TabletSnapshotHelper;' in c11
        assert b'Lcom/godot/game/TabletWorkshopDownloadManager;' in c11
        assert b'Lcom/godot/game/TabletWorkshopDownloadService;' in c11
        assert b'Lcom/godot/game/TabletWorkshopDownloadsPage;' in c11
        assert b'Lcom/godot/game/TabletRailDownloadWidget;' in c11
        print(f"DEX & Manifest verified: {len(names)} entries, classes11.dex={len(c11):,} bytes")

    dst = os.path.join(DESKTOP, desktop_name)
    shutil.copy2(signed_apk, dst)
    print(f"Copied final APK to: {dst} ({os.path.getsize(dst):,} bytes)")


def patch_batch2_features(classes11):
    print("\n=== 10b. Patching Batch 2 Features (Quick Keys Bar, Crash Attribution, Image Gallery, Snapshot Pinning) ===")

    # 1. P1-1: InGameOverlayController attach/detach Quick Keys Bar
    ov_path = os.path.join(classes11, 'InGameOverlayController.smali')
    with open(ov_path, 'r', encoding='utf-8') as f:
        ov = f.read()
    ov = replace_once(
        ov,
        """    .line 223
    invoke-direct {p0}, Lcom/godot/game/InGameOverlayController;->applyBubbleIdleAlpha()V""",
        """    .line 223
    invoke-direct {p0}, Lcom/godot/game/InGameOverlayController;->applyBubbleIdleAlpha()V

    iget-object v0, p0, Lcom/godot/game/InGameOverlayController;->root:Landroid/widget/FrameLayout;

    iget-object v2, p0, Lcom/godot/game/InGameOverlayController;->activity:Lcom/godot/game/GodotApp;

    invoke-static {v0, v2}, Lcom/godot/game/TabletQuickKeysBarController;->attach(Landroid/widget/FrameLayout;Lcom/godot/game/GodotApp;)V""",
        'InGameOverlayController.attach QuickKeysBar',
    )
    ov = replace_once(
        ov,
        """.method public detach()V
    .locals 3""",
        """.method public detach()V
    .locals 3

    invoke-static {}, Lcom/godot/game/TabletQuickKeysBarController;->detach()V""",
        'InGameOverlayController.detach QuickKeysBar',
    )
    with open(ov_path, 'w', encoding='utf-8') as f:
        f.write(ov)

    # 2. 游戏页不再挂「运行异常诊断」卡片：诊断入口统一收敛到「诊断」页（v1.3.4 起移除）

    # 3. O-2: WorkshopImageViewerActivity multi-image gallery overlay + reload helper
    iv_path = os.path.join(classes11, 'WorkshopImageViewerActivity.smali')
    with open(iv_path, 'r', encoding='utf-8') as f:
        iv = f.read()
    iv = replace_once(
        iv,
        '.field private imageUrl:Ljava/lang/String;',
        '.field public imageUrl:Ljava/lang/String;',
        'WorkshopImageViewerActivity.imageUrl visibility',
    )
    iv = replace_once(
        iv,
        """    .line 135
    return-object v0
.end method""",
        """    iget-object v1, p0, Lcom/godot/game/WorkshopImageViewerActivity;->imageView:Lcom/godot/game/WorkshopImageViewerActivity$ZoomableImageView;

    invoke-static {p0, v0, v1}, Lcom/godot/game/TabletImageGalleryHelper;->attachGalleryOverlay(Lcom/godot/game/WorkshopImageViewerActivity;Landroid/widget/FrameLayout;Landroid/view/View;)V

    .line 135
    return-object v0
.end method

.method public tabletReloadImage()V
    .locals 2

    iget-object v0, p0, Lcom/godot/game/WorkshopImageViewerActivity;->progress:Landroid/widget/ProgressBar;

    if-eqz v0, :cond_0

    const/4 v1, 0x0

    invoke-virtual {v0, v1}, Landroid/widget/ProgressBar;->setVisibility(I)V

    :cond_0
    iget-object v0, p0, Lcom/godot/game/WorkshopImageViewerActivity;->error:Landroid/widget/TextView;

    if-eqz v0, :cond_1

    const/16 v1, 0x8

    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setVisibility(I)V

    :cond_1
    invoke-direct {p0}, Lcom/godot/game/WorkshopImageViewerActivity;->loadImage()V

    return-void
.end method""",
        'WorkshopImageViewerActivity gallery overlay',
    )
    with open(iv_path, 'w', encoding='utf-8') as f:
        f.write(iv)

    # 4. P2-1: LocalSaveSnapshotManager prune skip pinned + SettingsPage Snapshot Note/Pin + QuickKeys Settings Row
    sm_path = os.path.join(classes11, 'LocalSaveSnapshotManager.smali')
    with open(sm_path, 'r', encoding='utf-8') as f:
        sm = f.read()
    old_prune = """    .line 170
    .local v1, "retention":I
    move v2, v1

    .local v2, "i":I
    :goto_0
    invoke-interface {v0}, Ljava/util/List;->size()I

    move-result v3

    if-ge v2, v3, :cond_1

    .line 171
    new-instance v3, Ljava/io/File;

    invoke-direct {p0}, Lcom/godot/game/LocalSaveSnapshotManager;->getSnapshotRootDir()Ljava/io/File;

    move-result-object v4

    invoke-interface {v0, v2}, Ljava/util/List;->get(I)Ljava/lang/Object;

    move-result-object v5

    check-cast v5, Lcom/godot/game/LocalSaveSnapshotManager$Snapshot;

    iget-object v5, v5, Lcom/godot/game/LocalSaveSnapshotManager$Snapshot;->id:Ljava/lang/String;

    invoke-direct {v3, v4, v5}, Ljava/io/File;-><init>(Ljava/io/File;Ljava/lang/String;)V

    .line 172
    .local v3, "file":Ljava/io/File;
    invoke-virtual {v3}, Ljava/io/File;->isFile()Z

    move-result v4

    if-eqz v4, :cond_0

    .line 173
    invoke-virtual {v3}, Ljava/io/File;->delete()Z

    .line 170
    .end local v3    # "file":Ljava/io/File;
    :cond_0
    add-int/lit8 v2, v2, 0x1

    goto :goto_0

    .line 176
    .end local v2    # "i":I
    :cond_1
    return-void"""
    new_prune = """    .line 170
    .local v1, "retention":I
    iget-object v2, p0, Lcom/godot/game/LocalSaveSnapshotManager;->context:Landroid/content/Context;

    invoke-direct {p0}, Lcom/godot/game/LocalSaveSnapshotManager;->getSnapshotRootDir()Ljava/io/File;

    move-result-object v3

    invoke-static {v2, v3, v0, v1}, Lcom/godot/game/TabletSnapshotHelper;->pruneUnpinnedSnapshots(Landroid/content/Context;Ljava/io/File;Ljava/util/List;I)V

    return-void"""
    sm = replace_once(sm, old_prune, new_prune, 'LocalSaveSnapshotManager.pruneSnapshots pinned guard')
    with open(sm_path, 'w', encoding='utf-8') as f:
        f.write(sm)

    sp_path = os.path.join(classes11, 'SettingsPage.smali')
    with open(sp_path, 'r', encoding='utf-8') as f:
        sp = f.read()
    sp = replace_once(
        sp,
        """    move-object v2, p0

    invoke-direct/range {v2 .. v8}, Lcom/godot/game/SettingsPage;->addSwitchRow(Landroid/widget/LinearLayout;IIIZLcom/godot/game/SettingsPage$BoolSettingOperation;)V

    .line 660
    return-object v0""",
        """    move-object v2, p0

    invoke-direct/range {v2 .. v8}, Lcom/godot/game/SettingsPage;->addSwitchRow(Landroid/widget/LinearLayout;IIIZLcom/godot/game/SettingsPage$BoolSettingOperation;)V

    iget-object v4, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    invoke-static {v4, v3}, Lcom/godot/game/TabletQuickKeysBarController;->appendSettingsRow(Landroid/content/Context;Landroid/widget/LinearLayout;)V

    .line 660
    return-object v0""",
        'SettingsPage QuickKeys row',
    )
    sp = replace_once(
        sp,
        """    .line 476
    iget-object v0, p0, Lcom/godot/game/SettingsPage;->actions:Lcom/godot/game/ExtraSettingsActions;

    iget-object v1, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    sget v2, Lcom/godot/game/R$string;->status_busy_create_local_save_snapshot:I

    invoke-virtual {v1, v2}, Landroid/content/Context;->getString(I)Ljava/lang/String;

    move-result-object v1

    new-instance v2, Lcom/godot/game/SettingsPage$$ExternalSyntheticLambda87;

    invoke-direct {v2, p0}, Lcom/godot/game/SettingsPage$$ExternalSyntheticLambda87;-><init>(Lcom/godot/game/SettingsPage;)V

    invoke-interface {v0, v1, v2}, Lcom/godot/game/ExtraSettingsActions;->runAsyncOperation(Ljava/lang/String;Lcom/godot/game/ExtraSettingsRepository$ThrowingSupplier;)V

    return-void""",
        """    .line 476
    iget-object v0, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    iget-object v1, p0, Lcom/godot/game/SettingsPage;->actions:Lcom/godot/game/ExtraSettingsActions;

    invoke-static {v0, v1}, Lcom/godot/game/TabletSnapshotHelper;->promptCreateManualSnapshot(Landroid/content/Context;Lcom/godot/game/ExtraSettingsActions;)V

    return-void""",
        'SettingsPage promptCreateManualSnapshot',
    )
    sp = replace_once(
        sp,
        """    invoke-virtual {v3, v4, v5}, Landroid/content/Context;->getString(I[Ljava/lang/Object;)Ljava/lang/String;

    move-result-object v3

    return-object v3""",
        """    invoke-virtual {v3, v4, v5}, Landroid/content/Context;->getString(I[Ljava/lang/Object;)Ljava/lang/String;

    move-result-object v3

    iget-object v4, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    invoke-static {v4, p1, v3}, Lcom/godot/game/TabletSnapshotHelper;->decorateSnapshotDisplay(Landroid/content/Context;Lcom/godot/game/LocalSaveSnapshotManager$Snapshot;Ljava/lang/String;)Ljava/lang/String;

    move-result-object v3

    return-object v3""",
        'SettingsPage snapshotDisplayText decorate',
    )
    sp = replace_once(
        sp,
        """    invoke-virtual {v1, v2, v3}, Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;->setNegativeButton(ILandroid/content/DialogInterface$OnClickListener;)Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;

    move-result-object v1

    .line 505
    invoke-virtual {v1}, Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;->show()Landroidx/appcompat/app/AlertDialog;""",
        """    invoke-virtual {v1, v2, v3}, Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;->setNegativeButton(ILandroid/content/DialogInterface$OnClickListener;)Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;

    move-result-object v1

    iget-object v2, p0, Lcom/godot/game/SettingsPage;->context:Landroid/content/Context;

    iget-object v3, p0, Lcom/godot/game/SettingsPage;->actions:Lcom/godot/game/ExtraSettingsActions;

    invoke-static {v1, v2, v3, p1}, Lcom/godot/game/TabletSnapshotHelper;->addPinButtonToRestoreDialog(Landroidx/appcompat/app/AlertDialog$Builder;Landroid/content/Context;Lcom/godot/game/ExtraSettingsActions;Ljava/util/List;)V

    .line 505
    invoke-virtual {v1}, Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;->show()Landroidx/appcompat/app/AlertDialog;""",
        'SettingsPage restoreDialog pin manager',
    )
    with open(sp_path, 'w', encoding='utf-8') as f:
        f.write(sp)
    print("Batch 2 features patched cleanly.")


def patch_workshop_downloads_refactor(classes11):
    print("\n=== 11h. Workshop Background Download Manager, Service & Downloads Center ===")

    # 1. AndroidManifest.xml: register TabletWorkshopDownloadService + singleTop on SteamWorkshopActivity
    manifest_path = os.path.join(TARGET_BASE, 'AndroidManifest.xml')
    with open(manifest_path, 'r', encoding='utf-8') as f:
        manifest = f.read()
    if 'TabletWorkshopDownloadService' not in manifest:
        anchor_svc = '<service android:exported="false" android:foregroundServiceType="dataSync" android:name="com.godot.game.steam.auth.SteamAuthForegroundService" android:stopWithTask="false"/>'
        new_svc = anchor_svc + '\n        <service android:exported="false" android:foregroundServiceType="dataSync" android:name="com.godot.game.TabletWorkshopDownloadService" android:stopWithTask="false"/>'
        manifest = replace_once(manifest, anchor_svc, new_svc, 'AndroidManifest TabletWorkshopDownloadService')
    ws_act_needle = 'android:name="com.godot.game.SteamWorkshopActivity"'
    assert ws_act_needle in manifest
    if 'android:launchMode=' not in manifest[manifest.find(ws_act_needle):manifest.find(ws_act_needle) + 300]:
        manifest = replace_once(
            manifest,
            ws_act_needle,
            ws_act_needle + ' android:launchMode="singleTop"',
            'AndroidManifest SteamWorkshopActivity singleTop',
        )
    with open(manifest_path, 'w', encoding='utf-8') as f:
        f.write(manifest)

    # 2. GameSettingsActivity.smali: expose rail/tab fields, attach left-rail observer, add bridge methods
    gs_path = os.path.join(classes11, 'GameSettingsActivity.smali')
    with open(gs_path, 'r', encoding='utf-8') as f:
        gs = f.read()
    gs = replace_once(
        gs,
        '.field private bottomNavigationView:Lcom/google/android/material/bottomnavigation/BottomNavigationView;',
        '.field public bottomNavigationView:Lcom/google/android/material/bottomnavigation/BottomNavigationView;',
        'GameSettingsActivity.bottomNavigationView public',
    )
    gs = replace_once(
        gs,
        '.field private navigationRailView:Lcom/google/android/material/navigationrail/NavigationRailView;',
        '.field public navigationRailView:Lcom/google/android/material/navigationrail/NavigationRailView;',
        'GameSettingsActivity.navigationRailView public',
    )
    gs = replace_once(
        gs,
        '.field private currentTabId:I',
        '.field public currentTabId:I',
        'GameSettingsActivity.currentTabId public',
    )
    gs = replace_once(
        gs,
        """    .line 415
    invoke-static {p0, p1}, Lcom/godot/game/ExtraSettingsPreferences;->setLastSelectedMainTab(Landroid/content/Context;I)V""",
        """    .line 415
    invoke-static {p0, p1}, Lcom/godot/game/ExtraSettingsPreferences;->setLastSelectedMainTab(Landroid/content/Context;I)V

    invoke-static {p0}, Lcom/godot/game/TabletRailDownloadWidget;->refreshStatus(Lcom/godot/game/GameSettingsActivity;)V""",
        'GameSettingsActivity.openTab refresh rail badges',
    )
    gs = replace_once(
        gs,
        """.method private synthetic lambda$requestUpdateCheck$170()V
    .locals 0

    .line 2821
    invoke-direct {p0}, Lcom/godot/game/GameSettingsActivity;->showUpdateCheckAlreadyLatestMessage()V""",
        """.method private synthetic lambda$requestUpdateCheck$170()V
    .locals 1

    .line 2821
    const/4 v0, 0x0

    invoke-static {p0, v0}, Lcom/godot/game/TabletRailDownloadWidget;->markCachedHdUpdate(Landroid/content/Context;Ljava/lang/String;)V

    invoke-direct {p0}, Lcom/godot/game/GameSettingsActivity;->showUpdateCheckAlreadyLatestMessage()V""",
        'GameSettingsActivity.alreadyLatest clear cached update badge',
    )
    gs = replace_once(
        gs,
        """    .line 176
    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V""",
        """    .line 176
    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V

    invoke-static {p0}, Lcom/godot/game/TabletRailDownloadWidget;->onResume(Lcom/godot/game/GameSettingsActivity;)V""",
        'GameSettingsActivity.onResume TabletRailDownloadWidget',
    )
    gs = replace_once(
        gs,
        """    .line 196
    :cond_0
    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onPause()V""",
        """    .line 196
    :cond_0
    invoke-static {p0}, Lcom/godot/game/TabletRailDownloadWidget;->onPause(Lcom/godot/game/GameSettingsActivity;)V

    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onPause()V""",
        'GameSettingsActivity.onPause TabletRailDownloadWidget',
    )
    if '.method public tabletOpenModsTab()V' not in gs:
        gs_bridges = """.method public tabletOpenModsTab()V
    .locals 1

    const/4 v0, 0x0

    iput-boolean v0, p0, Lcom/godot/game/GameSettingsActivity;->subPageFromMore:Z

    sget v0, Lcom/godot/game/R$id;->nav_mods:I

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->selectNavigationItem(I)V

    return-void
.end method

.method public tabletOpenWorkshopDownloads()V
    .locals 3

    :try_start_0
    new-instance v0, Landroid/content/Intent;

    const-class v1, Lcom/godot/game/SteamWorkshopActivity;

    invoke-direct {v0, p0, v1}, Landroid/content/Intent;-><init>(Landroid/content/Context;Ljava/lang/Class;)V

    const-string v1, "open_downloads"

    const/4 v2, 0x1

    invoke-virtual {v0, v1, v2}, Landroid/content/Intent;->putExtra(Ljava/lang/String;Z)Landroid/content/Intent;

    const/high16 v1, 0x24000000

    invoke-virtual {v0, v1}, Landroid/content/Intent;->addFlags(I)Landroid/content/Intent;

    invoke-virtual {p0, v0}, Lcom/godot/game/GameSettingsActivity;->startActivity(Landroid/content/Intent;)V
    :try_end_0
    .catch Ljava/lang/Exception; {:try_start_0 .. :try_end_0} :catch_0

    goto :goto_0

    :catch_0
    move-exception v0

    invoke-virtual {p0, v0}, Lcom/godot/game/GameSettingsActivity;->showError(Ljava/lang/Exception;)V

    :goto_0
    return-void
.end method

"""
        gs = replace_once(gs, '.method public openSteamWorkshop()V', gs_bridges + '.method public openSteamWorkshop()V', 'GameSettingsActivity tablet download bridges')
    with open(gs_path, 'w', encoding='utf-8') as f:
        f.write(gs)

    # 2b. ExtraSettingsRepository.smali: notify rail mod badges immediately when settings JSON is saved
    repo_path = os.path.join(classes11, 'ExtraSettingsRepository.smali')
    with open(repo_path, 'r', encoding='utf-8') as f:
        repo_s = f.read()
    if 'TabletRailDownloadWidget;->notifyLocalStateChanged()V' not in repo_s:
        repo_s = replace_once(
            repo_s,
            """    .line 173
    invoke-virtual {p0}, Lcom/godot/game/ExtraSettingsRepository;->getSettingsFile()Ljava/io/File;

    move-result-object v0

    const/4 v1, 0x2

    invoke-virtual {p1, v1}, Lorg/json/JSONObject;->toString(I)Ljava/lang/String;

    move-result-object v1

    invoke-direct {p0, v0, v1}, Lcom/godot/game/ExtraSettingsRepository;->writeTextFile(Ljava/io/File;Ljava/lang/String;)V

    .line 174""",
            """    .line 173
    invoke-virtual {p0}, Lcom/godot/game/ExtraSettingsRepository;->getSettingsFile()Ljava/io/File;

    move-result-object v0

    const/4 v1, 0x2

    invoke-virtual {p1, v1}, Lorg/json/JSONObject;->toString(I)Ljava/lang/String;

    move-result-object v1

    invoke-direct {p0, v0, v1}, Lcom/godot/game/ExtraSettingsRepository;->writeTextFile(Ljava/io/File;Ljava/lang/String;)V

    invoke-static {}, Lcom/godot/game/TabletRailDownloadWidget;->notifyLocalStateChanged()V

    .line 174""",
            'ExtraSettingsRepository.saveSettingsJson notify rail badges',
        )
        with open(repo_path, 'w', encoding='utf-8') as f:
            f.write(repo_s)

    # 3. SteamWorkshopActivity.smali: decouple download lifecycle, delegate Downloads UI, expose bridge methods
    ws_path = os.path.join(classes11, 'SteamWorkshopActivity.smali')
    with open(ws_path, 'r', encoding='utf-8') as f:
        ws = f.read()

    ws = replace_once(
        ws,
        '.field private detailActions:Landroid/widget/LinearLayout;',
        '.field public detailActions:Landroid/widget/LinearLayout;',
        'SteamWorkshopActivity.detailActions public',
    )
    ws = replace_once(
        ws,
        '.field private volatile libraryReady:Z',
        '.field public volatile libraryReady:Z',
        'SteamWorkshopActivity.libraryReady public',
    )

    # onCreate: attach ActivityObserver + add onNewIntent
    ws = replace_once(
        ws,
        """    .line 200
    invoke-static {p0, p1}, Lcom/godot/game/TabletWorkshopCollectionHelper;->restoreOrLoadInitial(Lcom/godot/game/SteamWorkshopActivity;Landroid/os/Bundle;)V

    .line 201
    return-void
.end method""",
        """    .line 200
    invoke-static {p0, p1}, Lcom/godot/game/TabletWorkshopCollectionHelper;->restoreOrLoadInitial(Lcom/godot/game/SteamWorkshopActivity;Landroid/os/Bundle;)V

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->attachActivity(Lcom/godot/game/SteamWorkshopActivity;)V

    .line 201
    return-void
.end method

.method protected onNewIntent(Landroid/content/Intent;)V
    .locals 0
    .param p1, "intent"    # Landroid/content/Intent;

    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onNewIntent(Landroid/content/Intent;)V

    invoke-virtual {p0, p1}, Lcom/godot/game/SteamWorkshopActivity;->setIntent(Landroid/content/Intent;)V

    invoke-static {p0, p1}, Lcom/godot/game/TabletWorkshopCollectionHelper;->handleOpenDownloadsIntent(Lcom/godot/game/SteamWorkshopActivity;Landroid/content/Intent;)V

    return-void
.end method""",
        'SteamWorkshopActivity onCreate attach + onNewIntent',
    )

    # onBackPressed: intercept at the very start so the drawer closes first on every screen
    ws = replace_once(
        ws,
        """.method public onBackPressed()V
    .locals 3

    .line 451
    iget-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->drawerOpen:Z""",
        """.method public onBackPressed()V
    .locals 3

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->handleBackPressed(Lcom/godot/game/SteamWorkshopActivity;)Z

    move-result v0

    if-eqz v0, :cond_ws_back_continue

    return-void

    :cond_ws_back_continue
    .line 451
    iget-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->drawerOpen:Z""",
        'SteamWorkshopActivity onBackPressed closes download drawer first',
    )

    # onBackPressed fallthrough (workshop list): notify user when exiting with active background downloads
    ws = replace_once(
        ws,
        """    .line 460
    :cond_2
    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onBackPressed()V""",
        """    .line 460
    :cond_2
    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->onWorkshopActivityBackPressed(Lcom/godot/game/SteamWorkshopActivity;)V

    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onBackPressed()V""",
        'SteamWorkshopActivity onBackPressed background toast',
    )

    # Workshop top bar download icon: open the right-side Download Manager drawer
    ws = replace_once(
        ws,
        """.method private synthetic lambda$buildAppBar$19(Landroid/view/View;)V
    .locals 0
    .param p1, "v"    # Landroid/view/View;

    .line 608
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->showDownloads()V

    return-void
.end method""",
        """.method private synthetic lambda$buildAppBar$19(Landroid/view/View;)V
    .locals 0
    .param p1, "v"    # Landroid/view/View;

    .line 608
    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->showDownloadManager(Lcom/godot/game/SteamWorkshopActivity;)V

    return-void
.end method""",
        'SteamWorkshopActivity appbar download icon opens Download Manager drawer',
    )

    # Workshop side drawer "downloads" item: open the Download Manager drawer as well
    ws = replace_once(
        ws,
        """    .line 851
    const/4 v0, 0x0

    invoke-direct {p0, v0}, Lcom/godot/game/SteamWorkshopActivity;->toggleDrawer(Z)V

    .line 852
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->showDownloads()V""",
        """    .line 851
    const/4 v0, 0x0

    invoke-direct {p0, v0}, Lcom/godot/game/SteamWorkshopActivity;->toggleDrawer(Z)V

    .line 852
    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->showDownloadManager(Lcom/godot/game/SteamWorkshopActivity;)V""",
        'SteamWorkshopActivity side drawer downloads opens Download Manager drawer',
    )

    # onDestroy: detach UI observers ONLY (keep TabletWorkshopDownloadManager running!)
    old_ondestroy_cancel = """    .line 431
    const/4 v0, 0x1

    iput-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->destroyed:Z

    .line 432
    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->cancelReadiness:Ljava/lang/Runnable;

    if-eqz v1, :cond_0

    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->cancelReadiness:Ljava/lang/Runnable;

    invoke-interface {v1}, Ljava/lang/Runnable;->run()V

    .line 433
    :cond_0
    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->downloadTasks:Ljava/util/Map;

    invoke-interface {v1}, Ljava/util/Map;->values()Ljava/util/Collection;

    move-result-object v1

    invoke-interface {v1}, Ljava/util/Collection;->iterator()Ljava/util/Iterator;

    move-result-object v1

    :goto_0
    invoke-interface {v1}, Ljava/util/Iterator;->hasNext()Z

    move-result v2

    if-eqz v2, :cond_1

    invoke-interface {v1}, Ljava/util/Iterator;->next()Ljava/lang/Object;

    move-result-object v2

    check-cast v2, Lcom/godot/game/SteamWorkshopActivity$DownloadTask;

    .local v2, "task":Lcom/godot/game/SteamWorkshopActivity$DownloadTask;
    invoke-virtual {v2}, Lcom/godot/game/SteamWorkshopActivity$DownloadTask;->cancel()V

    .end local v2    # "task":Lcom/godot/game/SteamWorkshopActivity$DownloadTask;
    goto :goto_0

    .line 434
    :cond_1
    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->modImportDialog:Landroidx/appcompat/app/AlertDialog;

    if-eqz v1, :cond_2

    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->modImportDialog:Landroidx/appcompat/app/AlertDialog;

    invoke-virtual {v1}, Landroidx/appcompat/app/AlertDialog;->dismiss()V

    .line 435
    :cond_2
    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->pendingImportQueue:Ljava/util/ArrayDeque;

    invoke-virtual {v1}, Ljava/util/ArrayDeque;->iterator()Ljava/util/Iterator;

    move-result-object v1

    :goto_1
    invoke-interface {v1}, Ljava/util/Iterator;->hasNext()Z

    move-result v2

    if-eqz v2, :cond_3

    invoke-interface {v1}, Ljava/util/Iterator;->next()Ljava/lang/Object;

    move-result-object v2

    check-cast v2, Lcom/godot/game/SteamWorkshopActivity$PendingImport;

    .local v2, "pending":Lcom/godot/game/SteamWorkshopActivity$PendingImport;
    iget-object v3, v2, Lcom/godot/game/SteamWorkshopActivity$PendingImport;->prepared:Lcom/godot/game/ExtraSettingsRepository$PreparedModImport;

    invoke-direct {p0, v3}, Lcom/godot/game/SteamWorkshopActivity;->discardWorkshopImport(Lcom/godot/game/ExtraSettingsRepository$PreparedModImport;)V

    .end local v2    # "pending":Lcom/godot/game/SteamWorkshopActivity$PendingImport;
    goto :goto_1

    .line 436
    :cond_3
    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->pendingImportQueue:Ljava/util/ArrayDeque;

    invoke-virtual {v1}, Ljava/util/ArrayDeque;->clear()V

    .line 437
    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->activeImport:Lcom/godot/game/SteamWorkshopActivity$PendingImport;

    if-eqz v1, :cond_4

    iget-boolean v1, p0, Lcom/godot/game/SteamWorkshopActivity;->importCommitRunning:Z

    if-nez v1, :cond_4

    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->activeImport:Lcom/godot/game/SteamWorkshopActivity$PendingImport;

    iget-object v1, v1, Lcom/godot/game/SteamWorkshopActivity$PendingImport;->prepared:Lcom/godot/game/ExtraSettingsRepository$PreparedModImport;

    invoke-direct {p0, v1}, Lcom/godot/game/SteamWorkshopActivity;->discardWorkshopImport(Lcom/godot/game/ExtraSettingsRepository$PreparedModImport;)V

    .line 438
    :cond_4"""
    new_ondestroy_keep = """    .line 431
    const/4 v0, 0x1

    iput-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->destroyed:Z

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->onActivityDestroyed(Lcom/godot/game/SteamWorkshopActivity;)V

    .line 432
    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->cancelReadiness:Ljava/lang/Runnable;

    if-eqz v1, :cond_0

    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->cancelReadiness:Ljava/lang/Runnable;

    invoke-interface {v1}, Ljava/lang/Runnable;->run()V

    .line 434
    :cond_0
    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->modImportDialog:Landroidx/appcompat/app/AlertDialog;

    if-eqz v1, :cond_4

    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->modImportDialog:Landroidx/appcompat/app/AlertDialog;

    invoke-virtual {v1}, Landroidx/appcompat/app/AlertDialog;->dismiss()V

    .line 438
    :cond_4"""
    ws = replace_once(ws, old_ondestroy_cancel, new_ondestroy_keep, 'SteamWorkshopActivity.onDestroy preserve downloads')

    # buildAppBar: attach live downloads badge on the downloads icon button
    ws = replace_once(
        ws,
        """    .line 609
    invoke-virtual {v4, v3}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 610""",
        """    .line 609
    invoke-virtual {v4, v3}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    invoke-static {p0, v4, v3}, Lcom/godot/game/TabletWorkshopDownloadsPage;->attachHeaderDownloadsBadge(Lcom/godot/game/SteamWorkshopActivity;Landroid/widget/LinearLayout;Lcom/google/android/material/button/MaterialButton;)V

    .line 610""",
        'SteamWorkshopActivity.buildAppBar header downloads badge',
    )

    # refreshLocalControls: 本地工坊库/更新检查/屏蔽状态变化时同步刷新顶栏下载图标徽章（可更新数）
    ws = replace_once(
        ws,
        """    .line 376
    :cond_1
    return-void
.end method

.method private refreshSettingsSummary()V""",
        """    .line 376
    :cond_1
    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->refreshHeaderUpdateBadge(Lcom/godot/game/SteamWorkshopActivity;)V

    return-void
.end method

.method private refreshSettingsSummary()V""",
        'SteamWorkshopActivity.refreshLocalControls header update badge',
    )

    # buildListScreen: 返回前用下拉刷新/重载容器包裹工坊列表页（方案C）
    ws = replace_once(
        ws,
        """    .line 522
    iget-object v4, p0, Lcom/godot/game/SteamWorkshopActivity;->searchList:Landroidx/recyclerview/widget/RecyclerView;

    new-instance v5, Landroid/widget/LinearLayout$LayoutParams;

    const/4 v6, -0x1

    const/high16 v7, 0x3f800000    # 1.0f

    invoke-direct {v5, v6, v3, v7}, Landroid/widget/LinearLayout$LayoutParams;-><init>(IIF)V

    invoke-virtual {v0, v4, v5}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    .line 523
    return-object v0
.end method""",
        """    .line 522
    iget-object v4, p0, Lcom/godot/game/SteamWorkshopActivity;->searchList:Landroidx/recyclerview/widget/RecyclerView;

    new-instance v5, Landroid/widget/LinearLayout$LayoutParams;

    const/4 v6, -0x1

    const/high16 v7, 0x3f800000    # 1.0f

    invoke-direct {v5, v6, v3, v7}, Landroid/widget/LinearLayout$LayoutParams;-><init>(IIF)V

    invoke-virtual {v0, v4, v5}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    .line 523
    invoke-static {p0, v0}, Lcom/godot/game/TabletWorkshopRefreshHelper;->wrapListScreen(Lcom/godot/game/SteamWorkshopActivity;Landroid/view/View;)Landroid/view/View;

    move-result-object v0

    return-object v0
.end method""",
        'SteamWorkshopActivity.buildListScreen wrap pull-to-refresh',
    )

    # 已下载页顶栏「检查 MOD 更新」改用云端同步图标，避免与工坊列表页的刷新按钮（标准刷新图标）混淆
    ws = replace_once(
        ws,
        """    .line 615
    sget v1, Lcom/godot/game/R$drawable;->ic_sync_24:I

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->iconButton(Landroid/content/Context;I)Lcom/google/android/material/button/MaterialButton;

    move-result-object v1

    .line 616
    .local v1, "refresh":Lcom/google/android/material/button/MaterialButton;
    iput-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->checkUpdatesButton:Lcom/google/android/material/button/MaterialButton;""",
        """    .line 615
    sget v1, Lcom/godot/game/R$drawable;->ic_ms_cloud_sync_24:I

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->iconButton(Landroid/content/Context;I)Lcom/google/android/material/button/MaterialButton;

    move-result-object v1

    .line 616
    .local v1, "refresh":Lcom/google/android/material/button/MaterialButton;
    iput-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->checkUpdatesButton:Lcom/google/android/material/button/MaterialButton;""",
        'SteamWorkshopActivity checkUpdatesButton icon -> cloud_sync',
    )

    # buildDownloadsScreen: delegate to TabletWorkshopDownloadsPage
    bds_start = ws.find('.method private buildDownloadsScreen()Landroid/view/View;')
    assert bds_start != -1
    bds_end = ws.find('.end method', bds_start) + len('.end method')
    new_bds = """.method private buildDownloadsScreen()Landroid/view/View;
    .locals 1

    new-instance v0, Lcom/godot/game/SteamWorkshopActivity$$ExternalSyntheticLambda11;

    invoke-direct {v0, p0}, Lcom/godot/game/SteamWorkshopActivity$$ExternalSyntheticLambda11;-><init>(Lcom/godot/game/SteamWorkshopActivity;)V

    invoke-static {p0, v0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->buildDownloadsScreen(Lcom/godot/game/SteamWorkshopActivity;Ljava/lang/Runnable;)Landroid/view/View;

    move-result-object v0

    return-object v0
.end method"""
    ws = ws[:bds_start] + new_bds + ws[bds_end:]

    # renderDownloads: delegate to TabletWorkshopDownloadsPage.refresh
    rd_start = ws.find('.method private renderDownloads()V')
    assert rd_start != -1
    rd_end = ws.find('.end method', rd_start) + len('.end method')
    new_rd = """.method private renderDownloads()V
    .locals 0

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->refresh(Lcom/godot/game/SteamWorkshopActivity;)V

    return-void
.end method"""
    ws = ws[:rd_start] + new_rd + ws[rd_end:]

    # refreshDownloadUi & refreshLocalControls: allow renderDownloads without downloadsAdapter
    ws = replace_once(
        ws,
        """    const/4 v2, 0x2

    if-ne v1, v2, :cond_5

    iget-object v2, p0, Lcom/godot/game/SteamWorkshopActivity;->downloadsAdapter:Lcom/godot/game/SteamWorkshopActivity$DownloadedLibraryAdapter;

    if-eqz v2, :cond_5

    .line 3030
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->renderDownloads()V""",
        """    const/4 v2, 0x2

    if-ne v1, v2, :cond_5

    .line 3030
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->renderDownloads()V""",
        'SteamWorkshopActivity.refreshDownloadUi downloads page hook',
    )
    ws = replace_once(
        ws,
        """    if-nez v0, :cond_0

    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->downloadsAdapter:Lcom/godot/game/SteamWorkshopActivity$DownloadedLibraryAdapter;

    const/4 v1, 0x0

    invoke-virtual {v0, v1}, Lcom/godot/game/SteamWorkshopActivity$DownloadedLibraryAdapter;->submitRows(Ljava/util/List;)V""",
        """    if-nez v0, :cond_0

    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->downloadsAdapter:Lcom/godot/game/SteamWorkshopActivity$DownloadedLibraryAdapter;

    if-eqz v0, :cond_0

    const/4 v1, 0x0

    invoke-virtual {v0, v1}, Lcom/godot/game/SteamWorkshopActivity$DownloadedLibraryAdapter;->submitRows(Ljava/util/List;)V""",
        'SteamWorkshopActivity.refreshLocalControls null guard',
    )

    # buildDownloadControl: check TabletWorkshopDownloadsPage first
    ws = replace_once(
        ws,
        """    .line 1627
    .end local v0    # "loading":Landroid/widget/ProgressBar;
    :cond_0
    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->downloadTasks:Ljava/util/Map;""",
        """    .line 1627
    .end local v0    # "loading":Landroid/widget/ProgressBar;
    :cond_0
    invoke-static {p0, p1, p2}, Lcom/godot/game/TabletWorkshopDownloadsPage;->buildItemDownloadControl(Lcom/godot/game/SteamWorkshopActivity;Lcom/godot/game/SteamWorkshopCatalog$Item;Z)Landroid/view/View;

    move-result-object v0

    if-eqz v0, :cond_tablet_dl_ctrl_fallback

    return-object v0

    :cond_tablet_dl_ctrl_fallback
    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->downloadTasks:Ljava/util/Map;""",
        'SteamWorkshopActivity.buildDownloadControl manager state',
    )

    # startDownloadAndImport: hand off to TabletWorkshopDownloadManager
    sdi_start = ws.find('.method private startDownloadAndImport(Lcom/godot/game/SteamWorkshopCatalog$Item;Lcom/godot/game/SteamWorkshopDownloader$BranchOption;Z)V')
    assert sdi_start != -1
    sdi_end = ws.find('.end method', sdi_start) + len('.end method')
    new_sdi = """.method private startDownloadAndImport(Lcom/godot/game/SteamWorkshopCatalog$Item;Lcom/godot/game/SteamWorkshopDownloader$BranchOption;Z)V
    .locals 1
    .param p1, "item"    # Lcom/godot/game/SteamWorkshopCatalog$Item;
    .param p2, "selectedOption"    # Lcom/godot/game/SteamWorkshopDownloader$BranchOption;
    .param p3, "updateExisting"    # Z

    iget-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->libraryReady:Z

    if-nez v0, :cond_0

    return-void

    :cond_0
    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->maybeRequestNotificationPermission(Lcom/godot/game/SteamWorkshopActivity;)V

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadManager;->getInstance(Landroid/content/Context;)Lcom/godot/game/TabletWorkshopDownloadManager;

    move-result-object v0

    invoke-virtual {v0, p1, p2, p3}, Lcom/godot/game/TabletWorkshopDownloadManager;->enqueueResolved(Lcom/godot/game/SteamWorkshopCatalog$Item;Lcom/godot/game/SteamWorkshopDownloader$BranchOption;Z)V

    return-void
.end method"""
    ws = ws[:sdi_start] + new_sdi + ws[sdi_end:]

    # downloadAndImport(Item, boolean): immediately enter TabletWorkshopDownloadManager (0ms sync)
    dai_start = ws.find('.method private downloadAndImport(Lcom/godot/game/SteamWorkshopCatalog$Item;Z)V')
    assert dai_start != -1
    dai_end = ws.find('.end method', dai_start) + len('.end method')
    new_dai = """.method private downloadAndImport(Lcom/godot/game/SteamWorkshopCatalog$Item;Z)V
    .locals 1
    .param p1, "item"    # Lcom/godot/game/SteamWorkshopCatalog$Item;
    .param p2, "checkPrerequisites"    # Z

    iget-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->libraryReady:Z

    if-nez v0, :cond_0

    return-void

    :cond_0
    invoke-static {p0, p1, p2}, Lcom/godot/game/TabletWorkshopDownloadsPage;->handleDownloadClick(Lcom/godot/game/SteamWorkshopActivity;Lcom/godot/game/SteamWorkshopCatalog$Item;Z)V

    return-void
.end method"""
    ws = ws[:dai_start] + new_dai + ws[dai_end:]

    # downloadWorkshopUpdate: immediately enter TabletWorkshopDownloadManager (0ms sync)
    dwu_start = ws.find('.method private downloadWorkshopUpdate(Lcom/godot/game/SteamWorkshopLibrary$Entry;Lcom/godot/game/SteamWorkshopCatalog$Item;)V')
    assert dwu_start != -1
    dwu_end = ws.find('.end method', dwu_start) + len('.end method')
    new_dwu = """.method private downloadWorkshopUpdate(Lcom/godot/game/SteamWorkshopLibrary$Entry;Lcom/godot/game/SteamWorkshopCatalog$Item;)V
    .locals 1
    .param p1, "entry"    # Lcom/godot/game/SteamWorkshopLibrary$Entry;
    .param p2, "item"    # Lcom/godot/game/SteamWorkshopCatalog$Item;

    iget-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->libraryReady:Z

    if-eqz v0, :cond_0

    if-eqz p2, :cond_0

    invoke-static {p0, p1, p2}, Lcom/godot/game/TabletWorkshopDownloadsPage;->handleUpdateClick(Lcom/godot/game/SteamWorkshopActivity;Lcom/godot/game/SteamWorkshopLibrary$Entry;Lcom/godot/game/SteamWorkshopCatalog$Item;)V

    :cond_0
    return-void
.end method"""
    ws = ws[:dwu_start] + new_dwu + ws[dwu_end:]

    # queueRequiredDownloads: route through TabletWorkshopDownloadsPage
    qrd_start = ws.find('.method private queueRequiredDownloads(Ljava/util/List;Lcom/godot/game/SteamWorkshopCatalog$Item;)V')
    assert qrd_start != -1
    qrd_end = ws.find('.end method', qrd_start) + len('.end method')
    new_qrd = """.method private queueRequiredDownloads(Ljava/util/List;Lcom/godot/game/SteamWorkshopCatalog$Item;)V
    .locals 0
    .param p1, "missing"    # Ljava/util/List;
    .param p2, "item"    # Lcom/godot/game/SteamWorkshopCatalog$Item;

    invoke-static {p0, p1, p2}, Lcom/godot/game/TabletWorkshopDownloadsPage;->handleQueueRequiredDownloads(Lcom/godot/game/SteamWorkshopActivity;Ljava/util/List;Lcom/godot/game/SteamWorkshopCatalog$Item;)V

    return-void
.end method"""
    ws = ws[:qrd_start] + new_qrd + ws[qrd_end:]

    # cancelDownload: forward to TabletWorkshopDownloadManager
    cd_start = ws.find('.method private cancelDownload(Ljava/lang/String;)V')
    assert cd_start != -1
    cd_end = ws.find('.end method', cd_start) + len('.end method')
    new_cd = """.method private cancelDownload(Ljava/lang/String;)V
    .locals 1
    .param p1, "publishedFileId"    # Ljava/lang/String;

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadManager;->getInstance(Landroid/content/Context;)Lcom/godot/game/TabletWorkshopDownloadManager;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/godot/game/TabletWorkshopDownloadManager;->cancelTask(Ljava/lang/String;)V

    return-void
.end method"""
    ws = ws[:cd_start] + new_cd + ws[cd_end:]

    # updateAllDownloaded: route through TabletWorkshopDownloadsPage.enqueueAllUpdatable
    uad_start = ws.find('.method private updateAllDownloaded()V')
    assert uad_start != -1
    uad_end = ws.find('.end method', uad_start) + len('.end method')
    new_uad = """.method private updateAllDownloaded()V
    .locals 2

    iget-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->libraryReady:Z

    if-nez v0, :cond_0

    return-void

    :cond_0
    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->librarySnapshot:Lcom/godot/game/SteamWorkshopActivity$WorkshopLibrarySnapshot;

    iget-object v0, v0, Lcom/godot/game/SteamWorkshopActivity$WorkshopLibrarySnapshot;->entries:Ljava/util/List;

    invoke-direct {p0, v0}, Lcom/godot/game/SteamWorkshopActivity;->updatableEntries(Ljava/util/List;)Ljava/util/List;

    move-result-object v0

    invoke-interface {v0}, Ljava/util/List;->isEmpty()Z

    move-result v1

    if-eqz v1, :cond_1

    return-void

    :cond_1
    invoke-static {p0, v0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->enqueueAllUpdatable(Lcom/godot/game/SteamWorkshopActivity;Ljava/util/List;)V

    return-void
.end method"""
    ws = ws[:uad_start] + new_uad + ws[uad_end:]

    # buildRequiredItemRow: delegate to TabletWorkshopDetailLayout
    bri_start = ws.find('.method private buildRequiredItemRow(Lcom/godot/game/SteamWorkshopCatalog$RequiredItem;)Landroid/view/View;')
    assert bri_start != -1
    bri_end = ws.find('.end method', bri_start) + len('.end method')
    new_bri = """.method private buildRequiredItemRow(Lcom/godot/game/SteamWorkshopCatalog$RequiredItem;)Landroid/view/View;
    .locals 1
    .param p1, "required"    # Lcom/godot/game/SteamWorkshopCatalog$RequiredItem;

    invoke-static {p0, p1}, Lcom/godot/game/TabletWorkshopDetailLayout;->buildRequiredItemRow(Lcom/godot/game/SteamWorkshopActivity;Lcom/godot/game/SteamWorkshopCatalog$RequiredItem;)Landroid/view/View;

    move-result-object v0

    return-object v0
.end method"""
    ws = ws[:bri_start] + new_bri + ws[bri_end:]

    # Public bridge methods for TabletWorkshopDownloadsPage & TabletWorkshopCollectionHelper
    ws_bridges = """.method public tabletGetLibraryEntries()Ljava/util/List;
    .locals 1

    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->librarySnapshot:Lcom/godot/game/SteamWorkshopActivity$WorkshopLibrarySnapshot;

    if-eqz v0, :cond_empty

    iget-object v0, v0, Lcom/godot/game/SteamWorkshopActivity$WorkshopLibrarySnapshot;->entries:Ljava/util/List;

    if-eqz v0, :cond_empty

    return-object v0

    :cond_empty
    invoke-static {}, Ljava/util/Collections;->emptyList()Ljava/util/List;

    move-result-object v0

    return-object v0
.end method

.method public tabletFindLibraryEntry(Ljava/lang/String;)Lcom/godot/game/SteamWorkshopLibrary$Entry;
    .locals 1
    .param p1, "publishedFileId"    # Ljava/lang/String;

    invoke-direct {p0, p1}, Lcom/godot/game/SteamWorkshopActivity;->findLibraryEntry(Ljava/lang/String;)Lcom/godot/game/SteamWorkshopLibrary$Entry;

    move-result-object v0

    return-object v0
.end method

.method public tabletIsLibraryEntryInstalled(Lcom/godot/game/SteamWorkshopLibrary$Entry;)Z
    .locals 1
    .param p1, "entry"    # Lcom/godot/game/SteamWorkshopLibrary$Entry;

    if-eqz p1, :cond_false

    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->librarySnapshot:Lcom/godot/game/SteamWorkshopActivity$WorkshopLibrarySnapshot;

    if-eqz v0, :cond_false

    invoke-virtual {v0, p1}, Lcom/godot/game/SteamWorkshopActivity$WorkshopLibrarySnapshot;->installedMods(Lcom/godot/game/SteamWorkshopLibrary$Entry;)Ljava/util/List;

    move-result-object v0

    invoke-interface {v0}, Ljava/util/List;->isEmpty()Z

    move-result v0

    xor-int/lit8 v0, v0, 0x1

    return v0

    :cond_false
    const/4 v0, 0x0

    return v0
.end method

.method public tabletGetUpdatableCount()I
    .locals 1

    iget-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->libraryReady:Z

    if-eqz v0, :cond_zero

    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->librarySnapshot:Lcom/godot/game/SteamWorkshopActivity$WorkshopLibrarySnapshot;

    if-eqz v0, :cond_zero

    iget-object v0, v0, Lcom/godot/game/SteamWorkshopActivity$WorkshopLibrarySnapshot;->entries:Ljava/util/List;

    invoke-direct {p0, v0}, Lcom/godot/game/SteamWorkshopActivity;->updatableEntries(Ljava/util/List;)Ljava/util/List;

    move-result-object v0

    invoke-interface {v0}, Ljava/util/List;->size()I

    move-result v0

    return v0

    :cond_zero
    const/4 v0, 0x0

    return v0
.end method

.method public tabletBuildLibraryEntryCard(Lcom/godot/game/SteamWorkshopLibrary$Entry;)Landroid/view/View;
    .locals 1
    .param p1, "entry"    # Lcom/godot/game/SteamWorkshopLibrary$Entry;

    invoke-direct {p0, p1}, Lcom/godot/game/SteamWorkshopActivity;->buildLibraryEntryCard(Lcom/godot/game/SteamWorkshopLibrary$Entry;)Landroid/view/View;

    move-result-object v0

    return-object v0
.end method

.method public tabletUpdateAllDownloaded()V
    .locals 0

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->updateAllDownloaded()V

    return-void
.end method

.method public tabletCheckTrackedUpdates()V
    .locals 0

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->checkTrackedUpdates()V

    return-void
.end method

.method public tabletRequestLibraryRefresh()V
    .locals 0

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->requestLibraryRefresh()V

    return-void
.end method

.method public tabletShowConflictDialog(Lcom/godot/game/ExtraSettingsRepository$PreparedModImport;Ljava/util/List;Ljava/lang/Runnable;Ljava/lang/Runnable;)V
    .locals 6

    move-object v0, p0

    move-object v1, p1

    move-object v2, p2

    move-object v3, p3

    move-object v4, p4

    move-object v5, p3

    invoke-direct/range {v0 .. v5}, Lcom/godot/game/SteamWorkshopActivity;->showModImportConflictDialog(Lcom/godot/game/ExtraSettingsRepository$PreparedModImport;Ljava/util/List;Ljava/lang/Runnable;Ljava/lang/Runnable;Ljava/lang/Runnable;)V

    return-void
.end method

.method public tabletShowError(Ljava/lang/Exception;)V
    .locals 0
    .param p1, "error"    # Ljava/lang/Exception;

    invoke-direct {p0, p1}, Lcom/godot/game/SteamWorkshopActivity;->showError(Ljava/lang/Exception;)V

    return-void
.end method

.method public tabletOpenModsPage()V
    .locals 0

    invoke-static {}, Lcom/godot/game/TabletRailDownloadWidget;->requestOpenModsOnResume()V

    invoke-virtual {p0}, Lcom/godot/game/SteamWorkshopActivity;->finish()V

    return-void
.end method

.method public tabletRefreshWorkshopList()V
    .locals 7

    iget-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->loadingFirstPage:Z

    if-eqz v0, :cond_refresh_continue

    return-void

    :cond_refresh_continue
    invoke-static {p0}, Lcom/godot/game/TabletWorkshopTabCacheHelper;->invalidateCurrent(Lcom/godot/game/SteamWorkshopActivity;)V

    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->currentQuery:Ljava/lang/String;

    iget-boolean v1, p0, Lcom/godot/game/SteamWorkshopActivity;->showingSubscriptions:Z

    const/4 v6, 0x0

    iget-object v2, p0, Lcom/godot/game/SteamWorkshopActivity;->searchList:Landroidx/recyclerview/widget/RecyclerView;

    if-eqz v2, :cond_refresh_no_pos

    invoke-virtual {v2}, Landroidx/recyclerview/widget/RecyclerView;->getChildCount()I

    move-result v3

    if-lez v3, :cond_refresh_no_pos

    const/4 v3, 0x0

    invoke-virtual {v2, v3}, Landroidx/recyclerview/widget/RecyclerView;->getChildAt(I)Landroid/view/View;

    move-result-object v3

    if-eqz v3, :cond_refresh_no_pos

    invoke-virtual {v2, v3}, Landroidx/recyclerview/widget/RecyclerView;->getChildAdapterPosition(Landroid/view/View;)I

    move-result v6

    :cond_refresh_no_pos
    const/4 v3, 0x0

    iget-object v2, p0, Lcom/godot/game/SteamWorkshopActivity;->searchAdapter:Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;

    if-eqz v2, :cond_refresh_no_snapshot

    invoke-static {v2}, Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;->-$$Nest$fgetitems(Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;)Ljava/util/List;

    move-result-object v4

    if-eqz v4, :cond_refresh_no_snapshot

    invoke-interface {v4}, Ljava/util/List;->isEmpty()Z

    move-result v5

    if-nez v5, :cond_refresh_no_snapshot

    new-instance v3, Ljava/util/ArrayList;

    invoke-direct {v3, v4}, Ljava/util/ArrayList;-><init>(Ljava/util/Collection;)V

    :cond_refresh_no_snapshot
    invoke-direct {p0, v0, v1}, Lcom/godot/game/SteamWorkshopActivity;->loadWorkshopList(Ljava/lang/String;Z)V

    if-eqz v3, :cond_refresh_after_restore

    iget-object v2, p0, Lcom/godot/game/SteamWorkshopActivity;->searchAdapter:Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;

    if-eqz v2, :cond_refresh_after_restore

    const/4 v4, 0x0

    invoke-virtual {v2, v3, v4}, Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;->replace(Ljava/util/List;Z)V

    iget-object v2, p0, Lcom/godot/game/SteamWorkshopActivity;->searchList:Landroidx/recyclerview/widget/RecyclerView;

    if-eqz v2, :cond_refresh_after_restore

    invoke-virtual {v2, v6}, Landroidx/recyclerview/widget/RecyclerView;->scrollToPosition(I)V

    :cond_refresh_after_restore
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->requestLibraryRefresh()V

    return-void
.end method

.method public tabletIsWorkshopListLoading()Z
    .locals 1

    iget-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->loadingFirstPage:Z

    return v0
.end method

.method public tabletResolvePreferredBranch()Ljava/lang/String;
    .locals 1

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->resolvePreferredWorkshopDownloadBranch()Ljava/lang/String;

    move-result-object v0

    return-object v0
.end method

.method public tabletBuildAppBar(ZILjava/lang/Runnable;Z)Landroid/view/View;
    .locals 1

    invoke-direct {p0, p1, p2, p3, p4}, Lcom/godot/game/SteamWorkshopActivity;->buildAppBar(ZILjava/lang/Runnable;Z)Landroid/view/View;

    move-result-object v0

    return-object v0
.end method

"""
    ws = replace_once(ws, '.method public tabletBuildContent()Landroid/view/View;', ws_bridges + '.method public tabletBuildContent()Landroid/view/View;', 'SteamWorkshopActivity extra tablet bridges')

    # 屏蔽更新的 MOD 不参与可更新统计与一键全部更新（详情页手动下载仍允许）
    old_upd_loop = """    sget-object v4, Lcom/godot/game/SteamWorkshopActivity$WorkshopInstallState;->INSTALLED:Lcom/godot/game/SteamWorkshopActivity$WorkshopInstallState;

    if-ne v3, v4, :cond_0

    .line 2039
    invoke-interface {v0, v2}, Ljava/util/List;->add(Ljava/lang/Object;)Z"""
    new_upd_loop = """    sget-object v4, Lcom/godot/game/SteamWorkshopActivity$WorkshopInstallState;->INSTALLED:Lcom/godot/game/SteamWorkshopActivity$WorkshopInstallState;

    if-ne v3, v4, :cond_0

    iget-object v3, v2, Lcom/godot/game/SteamWorkshopLibrary$Entry;->publishedFileId:Ljava/lang/String;

    invoke-static {p0, v3}, Lcom/godot/game/WorkshopUpdateBlockStore;->isBlocked(Landroid/content/Context;Ljava/lang/String;)Z

    move-result v3

    if-eqz v3, :cond_add_blocked_upd

    goto :cond_0

    :cond_add_blocked_upd
    .line 2039
    invoke-interface {v0, v2}, Ljava/util/List;->add(Ljava/lang/Object;)Z"""
    if 'WorkshopUpdateBlockStore' not in ws:
        ws = replace_once(ws, old_upd_loop, new_upd_loop, 'updatableEntries skip blocked')

    # 检查更新汇总 toast 只统计当前作用域本地已安装 MOD（与下载页「可更新」筛选/角标口径一致）
    old_summary_ret = """    invoke-virtual {v3, v2}, Lcom/godot/game/SteamWorkshopLibrary;->updateCheckResults(Ljava/util/Map;)Lcom/godot/game/SteamWorkshopLibrary$UpdateSummary;

    move-result-object v3

    return-object v3
.end method"""
    new_summary_ret = """    invoke-virtual {v3, v2}, Lcom/godot/game/SteamWorkshopLibrary;->updateCheckResults(Ljava/util/Map;)Lcom/godot/game/SteamWorkshopLibrary$UpdateSummary;

    move-result-object v3

    invoke-static {p0, v3}, Lcom/godot/game/WorkshopUpdateBlockStore;->refineUpdateSummary(Landroid/content/Context;Lcom/godot/game/SteamWorkshopLibrary$UpdateSummary;)Lcom/godot/game/SteamWorkshopLibrary$UpdateSummary;

    move-result-object v3

    return-object v3
.end method"""
    if 'refineUpdateSummary' not in ws:
        ws = replace_once(ws, old_summary_ret, new_summary_ret, 'checkTrackedUpdates refine local summary')

    with open(ws_path, 'w', encoding='utf-8') as f:
        f.write(ws)

    # 检查更新汇总的可更新数扣除已屏蔽项
    lib_path = os.path.join(classes11, 'SteamWorkshopLibrary.smali')
    with open(lib_path, 'r', encoding='utf-8') as f:
        lib = f.read()
    old_avail = """    .line 282
    add-int/lit8 v17, v17, 0x1

    goto :goto_1"""
    new_avail = """    .line 282
    iget-object v5, v1, Lcom/godot/game/SteamWorkshopLibrary;->context:Landroid/content/Context;

    iget-object v13, v11, Lcom/godot/game/SteamWorkshopLibrary$Entry;->publishedFileId:Ljava/lang/String;

    invoke-static {v5, v13}, Lcom/godot/game/WorkshopUpdateBlockStore;->isBlocked(Landroid/content/Context;Ljava/lang/String;)Z

    move-result v5

    if-nez v5, :cond_skip_blocked_avail

    add-int/lit8 v17, v17, 0x1

    :cond_skip_blocked_avail
    goto :goto_1"""
    if 'WorkshopUpdateBlockStore' not in lib:
        lib = replace_once(lib, old_avail, new_avail, 'updateCheckResults exclude blocked')
        with open(lib_path, 'w', encoding='utf-8') as f:
            f.write(lib)

    print("Workshop background download manager, service & UI hooks patched.")


def patch_boot_overlay(classes11):
    print("\n=== 11i. Patching GodotApp.smali (Boot Animation Overlay) & SteamWorkshopActivity.onResume ===")
    ga_path = os.path.join(classes11, 'GodotApp.smali')
    with open(ga_path, 'r', encoding='utf-8') as f:
        ga = f.read()

    if 'TabletBootOverlayController;->attach' not in ga:
        ga = replace_once(
            ga,
            """    .line 172
    invoke-direct {p0}, Lcom/godot/game/GodotApp;->applyConfiguredScreenOrientation()V""",
            """    .line 172
    invoke-direct {p0}, Lcom/godot/game/GodotApp;->applyConfiguredScreenOrientation()V

    invoke-static {p0}, Lcom/godot/game/TabletBootOverlayController;->attach(Lcom/godot/game/GodotApp;)V""",
            'GodotApp.onCreate attach boot overlay',
        )

    if 'TabletBootOverlayController;->onMainLoopStarted' not in ga:
        ga = replace_once(
            ga,
            """    .line 1015
    invoke-super {p0}, Lorg/godotengine/godot/GodotActivity;->onGodotMainLoopStarted()V""",
            """    .line 1015
    invoke-super {p0}, Lorg/godotengine/godot/GodotActivity;->onGodotMainLoopStarted()V

    invoke-static {p0}, Lcom/godot/game/TabletBootOverlayController;->onMainLoopStarted(Lcom/godot/game/GodotApp;)V""",
            'GodotApp.onGodotMainLoopStarted notify boot overlay',
        )

    if 'TabletBootOverlayController;->detach' not in ga:
        ga = replace_once(
            ga,
            """    .line 988
    :cond_0
    iget-object v0, p0, Lcom/godot/game/GodotApp;->inGameOverlayController:Lcom/godot/game/InGameOverlayController;""",
            """    .line 988
    :cond_0
    invoke-static {p0}, Lcom/godot/game/TabletBootOverlayController;->detach(Lcom/godot/game/GodotApp;)V

    iget-object v0, p0, Lcom/godot/game/GodotApp;->inGameOverlayController:Lcom/godot/game/InGameOverlayController;""",
            'GodotApp.onDestroy detach boot overlay',
        )

    with open(ga_path, 'w', encoding='utf-8') as f:
        f.write(ga)

    sw_path = os.path.join(classes11, 'SteamWorkshopActivity.smali')
    with open(sw_path, 'r', encoding='utf-8') as f:
        sw = f.read()

    if 'TabletModAssistantHelper;->consumePendingWorkshopItem' not in sw:
        sw = replace_once(
            sw,
            """    .line 206
    const/4 v0, 0x1

    iput-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->resumed:Z""",
            """    .line 206
    const/4 v0, 0x1

    iput-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->resumed:Z

    invoke-static {p0}, Lcom/godot/game/TabletModAssistantHelper;->consumePendingWorkshopItem(Lcom/godot/game/SteamWorkshopActivity;)V""",
            'SteamWorkshopActivity.onResume consume pending workshop item',
        )

    with open(sw_path, 'w', encoding='utf-8') as f:
        f.write(sw)
    print("Boot overlay & Workshop deep-link hooks patched.")


def patch_workshop_workspace(classes11):
    print("\n=== 13. Workshop seamless NavigationRail + persistent sidebar + browsing history ===")

    # 1. GameSettingsActivity: zero-animation REORDER_TO_FRONT jump + tabletSelectNavTab bridge
    gs_path = os.path.join(classes11, 'GameSettingsActivity.smali')
    with open(gs_path, 'r', encoding='utf-8') as f:
        gs = f.read()

    old_open_ws = """.method public openSteamWorkshop()V
    .locals 2

    .line 1015
    :try_start_0
    new-instance v0, Landroid/content/Intent;

    const-class v1, Lcom/godot/game/SteamWorkshopActivity;

    invoke-direct {v0, p0, v1}, Landroid/content/Intent;-><init>(Landroid/content/Context;Ljava/lang/Class;)V

    invoke-virtual {p0, v0}, Lcom/godot/game/GameSettingsActivity;->startActivity(Landroid/content/Intent;)V
    :try_end_0
    .catch Ljava/lang/Exception; {:try_start_0 .. :try_end_0} :catch_0"""
    new_open_ws = """.method public openSteamWorkshop()V
    .locals 2

    .line 1015
    :try_start_0
    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->openWorkshopFromSettings(Lcom/godot/game/GameSettingsActivity;)V
    :try_end_0
    .catch Ljava/lang/Exception; {:try_start_0 .. :try_end_0} :catch_0"""
    if 'TabletWorkshopWorkspaceLayout;->openWorkshopFromSettings' not in gs:
        gs = replace_once(gs, old_open_ws, new_open_ws, 'GameSettingsActivity.openSteamWorkshop seamless transition')

    if '.method public tabletSelectNavTab(I)V' not in gs:
        bridge = """.method public tabletSelectNavTab(I)V
    .locals 0
    .param p1, "itemId"    # I

    invoke-direct {p0, p1}, Lcom/godot/game/GameSettingsActivity;->selectNavigationItem(I)V

    return-void
.end method

"""
        gs = replace_once(gs, '.method public tabletOpenModsTab()V', bridge + '.method public tabletOpenModsTab()V', 'GameSettingsActivity.tabletSelectNavTab bridge')

    with open(gs_path, 'w', encoding='utf-8') as f:
        f.write(gs)

    # 2. SteamWorkshopActivity: public fields, bridges, persistent sidebar, history hooks, zero-anim back
    sw_path = os.path.join(classes11, 'SteamWorkshopActivity.smali')
    with open(sw_path, 'r', encoding='utf-8') as f:
        sw = f.read()

    for priv_field, pub_field in (
        (
            '.field private drawer:Landroid/widget/LinearLayout;',
            '.field public drawer:Landroid/widget/LinearLayout;',
        ),
        (
            '.field private drawerContent:Landroid/widget/LinearLayout;',
            '.field public drawerContent:Landroid/widget/LinearLayout;',
        ),
        (
            '.field private drawerScrim:Landroid/widget/FrameLayout;',
            '.field public drawerScrim:Landroid/widget/FrameLayout;',
        ),
        (
            '.field private drawerOpen:Z',
            '.field public drawerOpen:Z',
        ),
        (
            '.field private hasMoreResults:Z',
            '.field public hasMoreResults:Z',
        ),
        (
            '.field private workshopListTitle:Landroid/widget/TextView;',
            '.field public workshopListTitle:Landroid/widget/TextView;',
        ),
        (
            '.field private currentPage:I',
            '.field public currentPage:I',
        ),
        (
            '.field private currentSortOption:Lcom/godot/game/SteamWorkshopCatalog$SortOption;',
            '.field public currentSortOption:Lcom/godot/game/SteamWorkshopCatalog$SortOption;',
        ),
        (
            '.field private currentTimeWindow:Lcom/godot/game/SteamWorkshopCatalog$TimeWindow;',
            '.field public currentTimeWindow:Lcom/godot/game/SteamWorkshopCatalog$TimeWindow;',
        ),
        (
            '.field private reloadSubscriptions:Z',
            '.field public reloadSubscriptions:Z',
        ),
    ):
        if priv_field in sw:
            sw = sw.replace(priv_field, pub_field, 1)

    if '.method public tabletReplaceSearchItems(' not in sw:
        ws_bridges = """.method public tabletGetSearchItems()Ljava/util/List;
    .locals 1

    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->searchAdapter:Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;

    if-eqz v0, :cond_empty_items

    invoke-static {v0}, Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;->-$$Nest$fgetitems(Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;)Ljava/util/List;

    move-result-object v0

    if-eqz v0, :cond_empty_items

    return-object v0

    :cond_empty_items
    invoke-static {}, Ljava/util/Collections;->emptyList()Ljava/util/List;

    move-result-object v0

    return-object v0
.end method

.method public tabletIsWorkshopBusy()Z
    .locals 1

    iget-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->busy:Z

    if-eqz v0, :cond_busy_false

    const/4 v0, 0x1

    return v0

    :cond_busy_false
    iget-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->loadingFirstPage:Z

    return v0
.end method

.method public tabletReplaceSearchItems(Ljava/util/List;Z)V
    .locals 1
    .param p1, "items"    # Ljava/util/List;
    .param p2, "showEmpty"    # Z

    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->searchAdapter:Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;

    if-eqz v0, :cond_ret

    invoke-virtual {v0, p1, p2}, Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;->replace(Ljava/util/List;Z)V

    :cond_ret
    return-void
.end method

.method public tabletUpdateLoadMoreView()V
    .locals 0

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->updateLoadMoreView()V

    return-void
.end method

.method public tabletRebuildDrawerContent()V
    .locals 0

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->rebuildDrawerContent()V

    return-void
.end method

.method public tabletCloseDrawer()V
    .locals 1

    const/4 v0, 0x0

    invoke-direct {p0, v0}, Lcom/godot/game/SteamWorkshopActivity;->toggleDrawer(Z)V

    return-void
.end method

"""
        sw = replace_once(sw, '.method public tabletBuildContent()Landroid/view/View;', ws_bridges + '.method public tabletBuildContent()Landroid/view/View;', 'SteamWorkshopActivity workspace bridges')

    if 'TabletWorkshopWorkspaceLayout;->wrapRootContent' not in sw:
        sw = replace_once(
            sw,
            """    .line 495
    iget-object v5, p0, Lcom/godot/game/SteamWorkshopActivity;->drawer:Landroid/widget/LinearLayout;

    neg-int v6, v3

    int-to-float v6, v6

    invoke-virtual {v5, v6}, Landroid/widget/LinearLayout;->setTranslationX(F)V

    .line 496
    return-object v0""",
            """    .line 495
    iget-object v5, p0, Lcom/godot/game/SteamWorkshopActivity;->drawer:Landroid/widget/LinearLayout;

    neg-int v6, v3

    int-to-float v6, v6

    invoke-virtual {v5, v6}, Landroid/widget/LinearLayout;->setTranslationX(F)V

    .line 496
    invoke-static {p0, v0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->wrapRootContent(Lcom/godot/game/SteamWorkshopActivity;Landroid/widget/FrameLayout;)Landroid/view/View;

    move-result-object v0

    return-object v0""",
            'SteamWorkshopActivity.buildContent wrapRootContent',
        )

    if 'TabletWorkshopWorkspaceLayout;->hideMenuButtonIfWide' not in sw:
        sw = replace_once(
            sw,
            """    .line 578
    .local v6, "nav":Lcom/google/android/material/button/MaterialButton;
    if-eqz p1, :cond_1""",
            """    .line 578
    .local v6, "nav":Lcom/google/android/material/button/MaterialButton;
    invoke-static {p0, v6, p1}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->hideMenuButtonIfWide(Lcom/godot/game/SteamWorkshopActivity;Landroid/view/View;Z)V

    if-eqz p1, :cond_1""",
            'SteamWorkshopActivity.buildAppBar hideMenuButtonIfWide',
        )

    if 'cond_ws_toggle_normal' not in sw:
        sw = replace_once(
            sw,
            """.method private toggleDrawer(Z)V
    .locals 7
    .param p1, "open"    # Z

    .line 704""",
            """.method private toggleDrawer(Z)V
    .locals 7
    .param p1, "open"    # Z

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->isWideWorkspace(Landroid/content/Context;)Z

    move-result v0

    if-eqz v0, :cond_ws_toggle_normal

    const/4 v0, 0x0

    iput-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->drawerOpen:Z

    return-void

    :cond_ws_toggle_normal
    .line 704""",
            'SteamWorkshopActivity.toggleDrawer wide-mode guard',
        )

    if 'TabletWorkshopWorkspaceLayout;->afterRebuildDrawerContent' not in sw:
        sw = replace_once(
            sw,
            """    invoke-virtual {v2, v1}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    .line 881
    return-void""",
            """    invoke-virtual {v2, v1}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->drawerContent:Landroid/widget/LinearLayout;

    invoke-static {p0, v1}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->afterRebuildDrawerContent(Lcom/godot/game/SteamWorkshopActivity;Landroid/widget/LinearLayout;)V

    .line 881
    return-void""",
            'SteamWorkshopActivity.rebuildDrawerContent inject history and categories',
        )

    if 'TabletWorkshopWorkspaceLayout;->onScreenChanged' not in sw:
        sw = replace_once(
            sw,
            """    .line 699
    :cond_5
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->refreshDownloadProgressBindings()V

    .line 701
    :goto_3
    return-void""",
            """    .line 699
    :cond_5
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->refreshDownloadProgressBindings()V

    .line 701
    :goto_3
    invoke-static {p0, p1}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->onScreenChanged(Lcom/godot/game/SteamWorkshopActivity;I)V

    return-void""",
            'SteamWorkshopActivity.showScreen onScreenChanged',
        )

    if 'TabletWorkshopWorkspaceLayout;->recordItemViewed' not in sw:
        sw = replace_once(
            sw,
            """    .line 1557
    .local v0, "item":Lcom/godot/game/SteamWorkshopCatalog$Item;
    iput-object p1, p0, Lcom/godot/game/SteamWorkshopActivity;->lastDetailResult:Lcom/godot/game/SteamWorkshopCatalog$Detail;""",
            """    .line 1557
    .local v0, "item":Lcom/godot/game/SteamWorkshopCatalog$Item;
    iput-object p1, p0, Lcom/godot/game/SteamWorkshopActivity;->lastDetailResult:Lcom/godot/game/SteamWorkshopCatalog$Detail;

    invoke-static {p0, p1}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->recordItemViewed(Lcom/godot/game/SteamWorkshopActivity;Lcom/godot/game/SteamWorkshopCatalog$Detail;)V""",
            'SteamWorkshopActivity.showDetailResult recordItemViewed',
        )

    if 'TabletWorkshopWorkspaceLayout;->exitHistoryMode' not in sw:
        sw = replace_once(
            sw,
            """    .line 1053
    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->catalog:Lcom/godot/game/SteamWorkshopCatalog;""",
            """    .line 1053
    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->exitHistoryMode(Lcom/godot/game/SteamWorkshopActivity;)V

    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->catalog:Lcom/godot/game/SteamWorkshopCatalog;""",
            'SteamWorkshopActivity.requestFirstPage exitHistoryMode',
        )

    if 'TabletWorkshopWorkspaceLayout;->onResume' not in sw:
        sw = replace_once(
            sw,
            """    invoke-static {p0}, Lcom/godot/game/TabletModAssistantHelper;->consumePendingWorkshopItem(Lcom/godot/game/SteamWorkshopActivity;)V""",
            """    invoke-static {p0}, Lcom/godot/game/TabletModAssistantHelper;->consumePendingWorkshopItem(Lcom/godot/game/SteamWorkshopActivity;)V

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->onResume(Lcom/godot/game/SteamWorkshopActivity;)V""",
            'SteamWorkshopActivity.onResume workspace bind',
        )

    if 'TabletWorkshopWorkspaceLayout;->onPause' not in sw:
        sw = replace_once(
            sw,
            """    .line 224
    const/4 v0, 0x0

    iput-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->resumed:Z""",
            """    .line 224
    const/4 v0, 0x0

    iput-boolean v0, p0, Lcom/godot/game/SteamWorkshopActivity;->resumed:Z

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->onPause(Lcom/godot/game/SteamWorkshopActivity;)V""",
            'SteamWorkshopActivity.onPause workspace unbind',
        )

    if 'TabletWorkshopWorkspaceLayout;->onDestroy' not in sw:
        sw = replace_once(
            sw,
            """    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->onActivityDestroyed(Lcom/godot/game/SteamWorkshopActivity;)V""",
            """    invoke-static {p0}, Lcom/godot/game/TabletWorkshopDownloadsPage;->onActivityDestroyed(Lcom/godot/game/SteamWorkshopActivity;)V

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->onDestroy(Lcom/godot/game/SteamWorkshopActivity;)V""",
            'SteamWorkshopActivity.onDestroy workspace cleanup',
        )

    if 'TabletWorkshopWorkspaceLayout;->onBackPressed' not in sw:
        sw = replace_once(
            sw,
            """    :cond_ws_back_continue
    .line 451""",
            """    :cond_ws_back_continue
    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->onBackPressed(Lcom/godot/game/SteamWorkshopActivity;)Z

    move-result v0

    if-eqz v0, :cond_ws_hist_back_done

    return-void

    :cond_ws_hist_back_done
    .line 451""",
            'SteamWorkshopActivity.onBackPressed history exit',
        )
        sw = replace_once(
            sw,
            """    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onBackPressed()V

    .line 461
    return-void""",
            """    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onBackPressed()V

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->afterBackFinishTransition(Landroid/app/Activity;)V

    .line 461
    return-void""",
            'SteamWorkshopActivity.onBackPressed zero-anim exit',
        )

    if '.method public tabletCloseDrawer()' in sw and '.method public tabletSetSearchGridColumns(' not in sw:
        sw = replace_once(
            sw,
            """.method public tabletCloseDrawer()V
    .locals 1

    const/4 v0, 0x0

    invoke-direct {p0, v0}, Lcom/godot/game/SteamWorkshopActivity;->toggleDrawer(Z)V

    return-void
.end method""",
            """.method public tabletCloseDrawer()V
    .locals 1

    const/4 v0, 0x0

    invoke-direct {p0, v0}, Lcom/godot/game/SteamWorkshopActivity;->toggleDrawer(Z)V

    return-void
.end method

.method public tabletSetSearchGridColumns(I)V
    .locals 3
    .param p1, "columns"    # I

    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity;->searchList:Landroidx/recyclerview/widget/RecyclerView;

    if-nez v0, :cond_col_ok

    return-void

    :cond_col_ok
    invoke-virtual {v0}, Landroidx/recyclerview/widget/RecyclerView;->getLayoutManager()Landroidx/recyclerview/widget/RecyclerView$LayoutManager;

    move-result-object v1

    instance-of v2, v1, Landroidx/recyclerview/widget/GridLayoutManager;

    if-eqz v2, :cond_col_ret

    check-cast v1, Landroidx/recyclerview/widget/GridLayoutManager;

    invoke-virtual {v1, p1}, Landroidx/recyclerview/widget/GridLayoutManager;->setSpanCount(I)V

    new-instance v2, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;

    invoke-direct {v2, p0, p1}, Lcom/godot/game/SteamWorkshopActivity$WorkshopSpanSizeLookup;-><init>(Lcom/godot/game/SteamWorkshopActivity;I)V

    invoke-virtual {v1, v2}, Landroidx/recyclerview/widget/GridLayoutManager;->setSpanSizeLookup(Landroidx/recyclerview/widget/GridLayoutManager$SpanSizeLookup;)V

    invoke-virtual {v0}, Landroidx/recyclerview/widget/RecyclerView;->invalidateItemDecorations()V

    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity;->searchAdapter:Lcom/godot/game/SteamWorkshopActivity$WorkshopListAdapter;

    if-eqz v1, :cond_col_ret

    invoke-virtual {v1}, Landroidx/recyclerview/widget/RecyclerView$Adapter;->notifyDataSetChanged()V

    :cond_col_ret
    return-void
.end method""",
            'SteamWorkshopActivity.tabletSetSearchGridColumns bridge',
        )

    # Dynamic persisted column count (1 col list / 2 col grid) on wide screens
    old_ws_cols = """    new-instance v5, Landroidx/recyclerview/widget/GridLayoutManager;

    const/4 v2, 0x2

    invoke-direct {v5, p0, v2}, Landroidx/recyclerview/widget/GridLayoutManager;-><init>(Landroid/content/Context;I)V"""
    new_ws_cols = """    new-instance v5, Landroidx/recyclerview/widget/GridLayoutManager;

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->getListColumns(Landroid/content/Context;)I

    move-result v2

    invoke-direct {v5, p0, v2}, Landroidx/recyclerview/widget/GridLayoutManager;-><init>(Landroid/content/Context;I)V"""
    if 'TabletWorkshopWorkspaceLayout;->getListColumns' not in sw:
        sw = replace_once(sw, old_ws_cols, new_ws_cols, 'SteamWorkshopActivity.buildListScreen persisted column count')

    # List screen column toggle icon button (before search icon)
    if 'TabletWorkshopWorkspaceLayout;->attachColumnToggleButton' not in sw:
        sw = replace_once(
            sw,
            """    invoke-virtual {v4, v7}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    iput-object v7, p0, Lcom/godot/game/SteamWorkshopActivity;->workshopListSearchButton:Lcom/google/android/material/button/MaterialButton;

    :cond_tablet_ws_search_done""",
            """    invoke-virtual {v4, v7}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    iput-object v7, p0, Lcom/godot/game/SteamWorkshopActivity;->workshopListSearchButton:Lcom/google/android/material/button/MaterialButton;

    invoke-static {p0, v4}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->attachColumnToggleButton(Lcom/godot/game/SteamWorkshopActivity;Landroid/widget/LinearLayout;)V

    :cond_tablet_ws_search_done""",
            'SteamWorkshopActivity.buildAppBar attachColumnToggleButton',
        )

    # Detail screen favorite star button (left of Open in Steam)
    if 'TabletWorkshopWorkspaceLayout;->attachDetailFavoriteButton' not in sw:
        sw = replace_once(
            sw,
            """    invoke-virtual {v4, v1}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    goto :goto_3

    .line 621
    .end local v1    # "web":Lcom/google/android/material/button/MaterialButton;""",
            """    invoke-virtual {v4, v1}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    invoke-static {p0, v4}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->attachDetailFavoriteButton(Lcom/godot/game/SteamWorkshopActivity;Landroid/widget/LinearLayout;)V

    goto :goto_3

    .line 621
    .end local v1    # "web":Lcom/google/android/material/button/MaterialButton;""",
            'SteamWorkshopActivity.buildAppBar attachDetailFavoriteButton',
        )

    # Unify legacy checkTrackedUpdates into TabletWorkshopAutoUpdateHelper (single lock, single timestamp, no busy lockout)
    old_check_manual = """.method private checkTrackedUpdates()V
    .locals 1

    .line 3322
    const/4 v0, 0x1

    invoke-direct {p0, v0}, Lcom/godot/game/SteamWorkshopActivity;->checkTrackedUpdates(Z)V

    .line 3323
    return-void
.end method"""
    new_check_manual = """.method private checkTrackedUpdates()V
    .locals 0

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopAutoUpdateHelper;->manualCheck(Landroid/content/Context;)V

    return-void
.end method"""
    if 'TabletWorkshopAutoUpdateHelper;->manualCheck' not in sw:
        sw = replace_once(sw, old_check_manual, new_check_manual, 'SteamWorkshopActivity.checkTrackedUpdates -> unified manualCheck')

    old_check_auto = """    iget-boolean v2, p0, Lcom/godot/game/SteamWorkshopActivity;->libraryVisible:Z

    invoke-direct {p0, v2}, Lcom/godot/game/SteamWorkshopActivity;->checkTrackedUpdates(Z)V"""
    new_check_auto = """    invoke-static {p0}, Lcom/godot/game/TabletWorkshopAutoUpdateHelper;->maybeAutoCheck(Landroid/content/Context;)V"""
    if 'TabletWorkshopAutoUpdateHelper;->maybeAutoCheck' not in sw:
        sw = replace_once(sw, old_check_auto, new_check_auto, 'SteamWorkshopActivity auto update -> unified maybeAutoCheck')

    if 'TabletWorkshopWorkspaceLayout;->maybeShowCachedDefaultFirstPage' not in sw:
        sw = replace_once(
            sw,
            """    .line 1053
    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->exitHistoryMode(Lcom/godot/game/SteamWorkshopActivity;)V""",
            """    .line 1053
    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->exitHistoryMode(Lcom/godot/game/SteamWorkshopActivity;)V

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->maybeShowCachedDefaultFirstPage(Lcom/godot/game/SteamWorkshopActivity;)V""",
            'SteamWorkshopActivity.requestFirstPage SWR cache instant show',
        )

    if 'TabletWorkshopWorkspaceLayout;->maybeCacheDefaultFirstPage' not in sw:
        sw = replace_once(
            sw,
            """    .line 1083
    iput-object p1, p0, Lcom/godot/game/SteamWorkshopActivity;->lastSearchResult:Lcom/godot/game/SteamWorkshopCatalog$SearchResult;""",
            """    .line 1083
    iput-object p1, p0, Lcom/godot/game/SteamWorkshopActivity;->lastSearchResult:Lcom/godot/game/SteamWorkshopCatalog$SearchResult;

    invoke-static {p0, p1}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->maybeCacheDefaultFirstPage(Lcom/godot/game/SteamWorkshopActivity;Lcom/godot/game/SteamWorkshopCatalog$SearchResult;)V""",
            'SteamWorkshopActivity.showSearchResults SWR cache save',
        )

    if 'TabletWorkshopWorkspaceLayout;->syncDetailFavoriteButton' not in sw:
        sw = replace_once(
            sw,
            """.method private showItemDetails(Lcom/godot/game/SteamWorkshopCatalog$Item;)V
    .locals 5
    .param p1, "item"    # Lcom/godot/game/SteamWorkshopCatalog$Item;

    .line 1523""",
            """.method private showItemDetails(Lcom/godot/game/SteamWorkshopCatalog$Item;)V
    .locals 5
    .param p1, "item"    # Lcom/godot/game/SteamWorkshopCatalog$Item;

    invoke-static {p0, p1}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->syncDetailFavoriteButton(Lcom/godot/game/SteamWorkshopActivity;Lcom/godot/game/SteamWorkshopCatalog$Item;)V

    .line 1523""",
            'SteamWorkshopActivity.showItemDetails sync favorite star',
        )
        sw = replace_once(
            sw,
            """    invoke-virtual {p1}, Lcom/godot/game/SteamWorkshopCatalog$Detail;->getItem()Lcom/godot/game/SteamWorkshopCatalog$Item;

    move-result-object v0

    .line 1557
    .local v0, "item":Lcom/godot/game/SteamWorkshopCatalog$Item;""",
            """    invoke-virtual {p1}, Lcom/godot/game/SteamWorkshopCatalog$Detail;->getItem()Lcom/godot/game/SteamWorkshopCatalog$Item;

    move-result-object v0

    invoke-static {p0, v0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->syncDetailFavoriteButton(Lcom/godot/game/SteamWorkshopActivity;Lcom/godot/game/SteamWorkshopCatalog$Item;)V

    .line 1557
    .local v0, "item":Lcom/godot/game/SteamWorkshopCatalog$Item;""",
            'SteamWorkshopActivity.showDetailResult sync favorite star',
        )
        sw = replace_once(
            sw,
            """.method private showInstalledWorkshopModDetails(Lcom/godot/game/SteamWorkshopCatalog$Item;Lcom/godot/game/SteamWorkshopLibrary$Entry;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V
    .locals 9
    .param p1, "item"    # Lcom/godot/game/SteamWorkshopCatalog$Item;
    .param p2, "entry"    # Lcom/godot/game/SteamWorkshopLibrary$Entry;
    .param p3, "selected"    # Lcom/godot/game/ExtraSettingsRepository$ModEntry;

    .line 1683""",
            """.method private showInstalledWorkshopModDetails(Lcom/godot/game/SteamWorkshopCatalog$Item;Lcom/godot/game/SteamWorkshopLibrary$Entry;Lcom/godot/game/ExtraSettingsRepository$ModEntry;)V
    .locals 9
    .param p1, "item"    # Lcom/godot/game/SteamWorkshopCatalog$Item;
    .param p2, "entry"    # Lcom/godot/game/SteamWorkshopLibrary$Entry;
    .param p3, "selected"    # Lcom/godot/game/ExtraSettingsRepository$ModEntry;

    invoke-static {p0, p1}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->syncDetailFavoriteButton(Lcom/godot/game/SteamWorkshopActivity;Lcom/godot/game/SteamWorkshopCatalog$Item;)V

    .line 1683""",
            'SteamWorkshopActivity.showInstalledWorkshopModDetails sync favorite star',
        )

    if 'TabletSteamAvatarHelper;->attach' not in sw:
        sw = replace_once(
            sw,
            """    invoke-static {p0, v2, v3, v5}, Lcom/godot/game/ExtraSettingsUi;->iconCircle(Landroid/content/Context;III)Landroid/view/View;

    move-result-object v2

    invoke-virtual {v1, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V""",
            """    invoke-static {p0, v2, v3, v5}, Lcom/godot/game/ExtraSettingsUi;->iconCircle(Landroid/content/Context;III)Landroid/view/View;

    move-result-object v2

    invoke-virtual {v1, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    invoke-static {p0, v2}, Lcom/godot/game/TabletSteamAvatarHelper;->attach(Landroid/content/Context;Landroid/view/View;)V""",
            'SteamWorkshopActivity drawer account avatar',
        )

    with open(sw_path, 'w', encoding='utf-8') as f:
        f.write(sw)

    # 2b. SteamWorkshopCatalog: fix killer ConnectionPool(0, 1ms) & HTTP/1.1-only lock + reuse shared client
    cat_path = os.path.join(classes11, 'SteamWorkshopCatalog.smali')
    with open(cat_path, 'r', encoding='utf-8') as f:
        cat = f.read()

    old_tablet_client = """.method public final tabletHttpClient()Lokhttp3/OkHttpClient;
    .locals 1

    sget-object v0, Lcom/godot/game/WorkshopHttpRouteMode;->DEFAULT:Lcom/godot/game/WorkshopHttpRouteMode;

    invoke-direct {p0, v0}, Lcom/godot/game/SteamWorkshopCatalog;->createWorkshopBrowseClient(Lcom/godot/game/WorkshopHttpRouteMode;)Lokhttp3/OkHttpClient;

    move-result-object v0

    return-object v0
.end method"""
    new_tablet_client = """.method public final tabletHttpClient()Lokhttp3/OkHttpClient;
    .locals 1

    invoke-static {}, Lcom/godot/game/TabletWorkshopCacheHelper;->getSharedClient()Lokhttp3/OkHttpClient;

    move-result-object v0

    return-object v0
.end method"""
    if 'TabletWorkshopCacheHelper;->getSharedClient' not in cat:
        cat = replace_once(cat, old_tablet_client, new_tablet_client, 'SteamWorkshopCatalog.tabletHttpClient shared pool')

    old_pool = """    .line 958
    sget-object v0, Lokhttp3/Protocol;->HTTP_1_1:Lokhttp3/Protocol;

    invoke-static {v0}, Lkotlin/collections/CollectionsKt;->listOf(Ljava/lang/Object;)Ljava/util/List;

    move-result-object v0

    invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient$Builder;->protocols(Ljava/util/List;)Lokhttp3/OkHttpClient$Builder;

    .line 959
    new-instance v0, Lokhttp3/ConnectionPool;

    const-wide/16 v1, 0x1

    sget-object v3, Ljava/util/concurrent/TimeUnit;->MILLISECONDS:Ljava/util/concurrent/TimeUnit;

    const/4 v4, 0x0

    invoke-direct {v0, v4, v1, v2, v3}, Lokhttp3/ConnectionPool;-><init>(IJLjava/util/concurrent/TimeUnit;)V

    invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient$Builder;->connectionPool(Lokhttp3/ConnectionPool;)Lokhttp3/OkHttpClient$Builder;"""
    new_pool = """    .line 958
    sget-object v0, Lokhttp3/Protocol;->HTTP_2:Lokhttp3/Protocol;

    sget-object v1, Lokhttp3/Protocol;->HTTP_1_1:Lokhttp3/Protocol;

    filled-new-array {v0, v1}, [Lokhttp3/Protocol;

    move-result-object v0

    invoke-static {v0}, Ljava/util/Arrays;->asList([Ljava/lang/Object;)Ljava/util/List;

    move-result-object v0

    invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient$Builder;->protocols(Ljava/util/List;)Lokhttp3/OkHttpClient$Builder;

    .line 959
    new-instance v0, Lokhttp3/ConnectionPool;

    const-wide/16 v1, 0x5

    sget-object v3, Ljava/util/concurrent/TimeUnit;->MINUTES:Ljava/util/concurrent/TimeUnit;

    const/16 v4, 0x8

    invoke-direct {v0, v4, v1, v2, v3}, Lokhttp3/ConnectionPool;-><init>(IJLjava/util/concurrent/TimeUnit;)V

    invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient$Builder;->connectionPool(Lokhttp3/ConnectionPool;)Lokhttp3/OkHttpClient$Builder;"""
    if 'const/16 v4, 0x8' not in cat:
        cat = replace_once(cat, old_pool, new_pool, 'SteamWorkshopCatalog ConnectionPool(8, 5min) + HTTP/2')

    with open(cat_path, 'w', encoding='utf-8') as f:
        f.write(cat)

    # 2c. AndroidManifest: clearTaskOnLaunch="true" on GameSettingsActivity so reopening APK returns to Game page
    manifest_path = os.path.join(TARGET_BASE, 'AndroidManifest.xml')
    with open(manifest_path, 'r', encoding='utf-8') as f:
        mf = f.read()
    old_gs_act = 'android:name="com.godot.game.GameSettingsActivity"'
    if 'clearTaskOnLaunch' not in mf:
        mf = replace_once(mf, old_gs_act, 'android:clearTaskOnLaunch="true" ' + old_gs_act, 'GameSettingsActivity clearTaskOnLaunch')
        with open(manifest_path, 'w', encoding='utf-8') as f:
            f.write(mf)

    # 3. WorkshopItemHolder: ★ gold prefix on favorited cards in browse/history/favorites lists
    holder_path = os.path.join(classes11, 'SteamWorkshopActivity$WorkshopItemHolder.smali')
    with open(holder_path, 'r', encoding='utf-8') as f:
        wh = f.read()
    if 'TabletWorkshopWorkspaceLayout;->formatItemTitle' not in wh:
        wh = replace_once(
            wh,
            """    .line 1475
    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopItemHolder;->title:Landroid/widget/TextView;

    invoke-virtual {p1}, Lcom/godot/game/SteamWorkshopCatalog$Item;->getTitle()Ljava/lang/String;

    move-result-object v1

    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V""",
            """    .line 1475
    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopItemHolder;->title:Landroid/widget/TextView;

    invoke-virtual {p1}, Lcom/godot/game/SteamWorkshopCatalog$Item;->getTitle()Ljava/lang/String;

    move-result-object v1

    iget-object v2, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopItemHolder;->this$0:Lcom/godot/game/SteamWorkshopActivity;

    invoke-static {v2, p1, v1}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->formatItemTitle(Landroid/content/Context;Lcom/godot/game/SteamWorkshopCatalog$Item;Ljava/lang/String;)Ljava/lang/CharSequence;

    move-result-object v1

    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V""",
            'WorkshopItemHolder.bind favorite star prefix',
        )
        with open(holder_path, 'w', encoding='utf-8') as f:
            f.write(wh)
    print("Workshop workspace, persistent sidebar, favorites, column toggle, and unified update hooks patched.")


def patch_v142_features(classes11):
    print("\n=== 11k. Patching v1.4.2 (Fluency 5 fixes, Updater coordinator, Steam Presence service) ===")

    # 1. AndroidManifest: hardwareAccelerated="true" + TabletSteamPresenceService
    manifest_path = os.path.join(TARGET_BASE, 'AndroidManifest.xml')
    with open(manifest_path, 'r', encoding='utf-8') as f:
        mf = f.read()
    if 'android:hardwareAccelerated=' not in mf:
        mf = replace_once(
            mf,
            'android:name="com.godot.game.Sts2Application"',
            'android:hardwareAccelerated="true" android:name="com.godot.game.Sts2Application"',
            'application hardwareAccelerated=true',
        )
    if 'TabletSteamPresenceService' not in mf:
        svc_anchor = '<service android:exported="false" android:foregroundServiceType="dataSync" android:name="com.godot.game.TabletWorkshopDownloadService" android:stopWithTask="false"/>'
        svc_new = svc_anchor + '\n        <service android:exported="false" android:foregroundServiceType="dataSync" android:name="com.godot.game.TabletSteamPresenceService" android:stopWithTask="false"/>'
        mf = replace_once(mf, svc_anchor, svc_new, 'register TabletSteamPresenceService')
    with open(manifest_path, 'w', encoding='utf-8') as f:
        f.write(mf)

    # 2. WorkshopImageLoader: ConnectionPool(8, 5min) + HTTP/2 + 6 workers + 32MB LRU cache
    il_path = os.path.join(classes11, 'SteamWorkshopActivity$WorkshopImageLoader.smali')
    with open(il_path, 'r', encoding='utf-8') as f:
        il = f.read()
    old_mem = """    const-wide/16 v3, 0x10

    div-long/2addr v1, v3

    const-wide/32 v3, 0x1000000"""
    new_mem = """    const-wide/16 v3, 0x8

    div-long/2addr v1, v3

    const-wide/32 v3, 0x2000000"""
    if old_mem in il:
        il = replace_once(il, old_mem, new_mem, 'WorkshopImageLoader LRU maxMemory/8 capped 32MB')
    old_workers = """    const/4 v1, 0x3

    invoke-static {v1, v0}, Ljava/util/concurrent/Executors;->newFixedThreadPool(ILjava/util/concurrent/ThreadFactory;)Ljava/util/concurrent/ExecutorService;"""
    new_workers = """    const/4 v1, 0x6

    invoke-static {v1, v0}, Ljava/util/concurrent/Executors;->newFixedThreadPool(ILjava/util/concurrent/ThreadFactory;)Ljava/util/concurrent/ExecutorService;"""
    if old_workers in il:
        il = replace_once(il, old_workers, new_workers, 'WorkshopImageLoader workers 3 -> 6')
    old_il_pool = """    .line 4240
    sget-object v0, Lokhttp3/Protocol;->HTTP_1_1:Lokhttp3/Protocol;

    invoke-static {v0}, Ljava/util/Collections;->singletonList(Ljava/lang/Object;)Ljava/util/List;

    move-result-object v0

    invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient$Builder;->protocols(Ljava/util/List;)Lokhttp3/OkHttpClient$Builder;

    .line 4241
    new-instance v0, Lokhttp3/ConnectionPool;

    const-wide/16 v1, 0x1

    sget-object v3, Ljava/util/concurrent/TimeUnit;->MILLISECONDS:Ljava/util/concurrent/TimeUnit;

    const/4 v4, 0x0

    invoke-direct {v0, v4, v1, v2, v3}, Lokhttp3/ConnectionPool;-><init>(IJLjava/util/concurrent/TimeUnit;)V

    invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient$Builder;->connectionPool(Lokhttp3/ConnectionPool;)Lokhttp3/OkHttpClient$Builder;"""
    new_il_pool = """    .line 4240
    sget-object v0, Lokhttp3/Protocol;->HTTP_2:Lokhttp3/Protocol;

    sget-object v1, Lokhttp3/Protocol;->HTTP_1_1:Lokhttp3/Protocol;

    filled-new-array {v0, v1}, [Lokhttp3/Protocol;

    move-result-object v0

    invoke-static {v0}, Ljava/util/Arrays;->asList([Ljava/lang/Object;)Ljava/util/List;

    move-result-object v0

    invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient$Builder;->protocols(Ljava/util/List;)Lokhttp3/OkHttpClient$Builder;

    .line 4241
    new-instance v0, Lokhttp3/ConnectionPool;

    const-wide/16 v1, 0x5

    sget-object v3, Ljava/util/concurrent/TimeUnit;->MINUTES:Ljava/util/concurrent/TimeUnit;

    const/16 v4, 0x8

    invoke-direct {v0, v4, v1, v2, v3}, Lokhttp3/ConnectionPool;-><init>(IJLjava/util/concurrent/TimeUnit;)V

    invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient$Builder;->connectionPool(Lokhttp3/ConnectionPool;)Lokhttp3/OkHttpClient$Builder;"""
    if old_il_pool in il:
        il = replace_once(il, old_il_pool, new_il_pool, 'WorkshopImageLoader ConnectionPool(8, 5min) + HTTP/2')
    with open(il_path, 'w', encoding='utf-8') as f:
        f.write(il)

    # 3. SteamWorkshopCatalog: detail client ConnectionPool(8, 5min) + HTTP/2 & loadDetail TTL cache read
    cat_path = os.path.join(classes11, 'SteamWorkshopCatalog.smali')
    with open(cat_path, 'r', encoding='utf-8') as f:
        cat = f.read()
    old_detail_pool = """    .line 969
    sget-object v0, Lokhttp3/Protocol;->HTTP_1_1:Lokhttp3/Protocol;

    invoke-static {v0}, Lkotlin/collections/CollectionsKt;->listOf(Ljava/lang/Object;)Ljava/util/List;

    move-result-object v0

    invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient$Builder;->protocols(Ljava/util/List;)Lokhttp3/OkHttpClient$Builder;

    .line 970
    new-instance v0, Lokhttp3/ConnectionPool;

    const-wide/16 v1, 0x1

    sget-object v3, Ljava/util/concurrent/TimeUnit;->MILLISECONDS:Ljava/util/concurrent/TimeUnit;

    const/4 v4, 0x0

    invoke-direct {v0, v4, v1, v2, v3}, Lokhttp3/ConnectionPool;-><init>(IJLjava/util/concurrent/TimeUnit;)V

    invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient$Builder;->connectionPool(Lokhttp3/ConnectionPool;)Lokhttp3/OkHttpClient$Builder;"""
    new_detail_pool = """    .line 969
    sget-object v0, Lokhttp3/Protocol;->HTTP_2:Lokhttp3/Protocol;

    sget-object v1, Lokhttp3/Protocol;->HTTP_1_1:Lokhttp3/Protocol;

    filled-new-array {v0, v1}, [Lokhttp3/Protocol;

    move-result-object v0

    invoke-static {v0}, Ljava/util/Arrays;->asList([Ljava/lang/Object;)Ljava/util/List;

    move-result-object v0

    invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient$Builder;->protocols(Ljava/util/List;)Lokhttp3/OkHttpClient$Builder;

    .line 970
    new-instance v0, Lokhttp3/ConnectionPool;

    const-wide/16 v1, 0x5

    sget-object v3, Ljava/util/concurrent/TimeUnit;->MINUTES:Ljava/util/concurrent/TimeUnit;

    const/16 v4, 0x8

    invoke-direct {v0, v4, v1, v2, v3}, Lokhttp3/ConnectionPool;-><init>(IJLjava/util/concurrent/TimeUnit;)V

    invoke-virtual {p0, v0}, Lokhttp3/OkHttpClient$Builder;->connectionPool(Lokhttp3/ConnectionPool;)Lokhttp3/OkHttpClient$Builder;"""
    if old_detail_pool in cat:
        cat = replace_once(cat, old_detail_pool, new_detail_pool, 'SteamWorkshopCatalog detail client ConnectionPool(8, 5min) + HTTP/2')

    old_load_detail_head = """    .line 327
    invoke-virtual/range {p1 .. p1}, Lcom/godot/game/SteamWorkshopCatalog$Item;->getPublishedFileId()Ljava/lang/String;

    move-result-object v0

    invoke-static {v0}, Lkotlin/collections/CollectionsKt;->listOf(Ljava/lang/Object;)Ljava/util/List;"""
    new_load_detail_head = """    .line 327
    invoke-virtual/range {p1 .. p1}, Lcom/godot/game/SteamWorkshopCatalog$Item;->getPublishedFileId()Ljava/lang/String;

    move-result-object v0

    invoke-static {v0}, Lcom/godot/game/TabletWorkshopCacheHelper;->getFreshDetail(Ljava/lang/String;)Lcom/godot/game/SteamWorkshopCatalog$Detail;

    move-result-object v3

    if-eqz v3, :cond_tablet_cache_miss

    return-object v3

    :cond_tablet_cache_miss
    invoke-static {v0}, Lkotlin/collections/CollectionsKt;->listOf(Ljava/lang/Object;)Ljava/util/List;"""
    if 'getFreshDetail' not in cat:
        cat = replace_once(cat, old_load_detail_head, new_load_detail_head, 'SteamWorkshopCatalog.loadDetail TTL cache read')
    with open(cat_path, 'w', encoding='utf-8') as f:
        f.write(cat)

    # 4. WorkshopItemHolder.refreshControl: skip redundant removeAllViews + rebuild when same item is already bound
    holder_path = os.path.join(classes11, 'SteamWorkshopActivity$WorkshopItemHolder.smali')
    with open(holder_path, 'r', encoding='utf-8') as f:
        wh = f.read()
    old_rc = """.method refreshControl()V
    .locals 4

    .line 1483
    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopItemHolder;->download:Landroid/widget/LinearLayout;

    invoke-virtual {v0}, Landroid/widget/LinearLayout;->removeAllViews()V"""
    new_rc = """.method refreshControl()V
    .locals 4

    .line 1483
    iget-object v0, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopItemHolder;->download:Landroid/widget/LinearLayout;

    iget-object v1, p0, Lcom/godot/game/SteamWorkshopActivity$WorkshopItemHolder;->item:Lcom/godot/game/SteamWorkshopCatalog$Item;

    invoke-static {v0, v1}, Lcom/godot/game/TabletWorkshopCacheHelper;->shouldSkipControlRefresh(Landroid/view/ViewGroup;Lcom/godot/game/SteamWorkshopCatalog$Item;)Z

    move-result v1

    if-eqz v1, :cond_tablet_rc_rebuild

    return-void

    :cond_tablet_rc_rebuild
    invoke-virtual {v0}, Landroid/widget/LinearLayout;->removeAllViews()V"""
    if 'shouldSkipControlRefresh' not in wh:
        wh = replace_once(wh, old_rc, new_rc, 'WorkshopItemHolder.refreshControl skip redundant rebuild')
    with open(holder_path, 'w', encoding='utf-8') as f:
        f.write(wh)

    # 5. WorkshopListAdapter.onViewRecycled: keep download control children for RecyclerView reuse
    adapter_path = os.path.join(classes11, 'SteamWorkshopActivity$WorkshopListAdapter.smali')
    with open(adapter_path, 'r', encoding='utf-8') as f:
        ad = f.read()
    old_recycle_rm = """    .line 1422
    iget-object v1, v0, Lcom/godot/game/SteamWorkshopActivity$WorkshopItemHolder;->download:Landroid/widget/LinearLayout;

    invoke-virtual {v1}, Landroid/widget/LinearLayout;->removeAllViews()V"""
    new_recycle_rm = """    .line 1422
    # v1.4.2: keep download control subtree attached for ViewHolder reuse; signature guards stale state."""
    if old_recycle_rm in ad:
        ad = replace_once(ad, old_recycle_rm, new_recycle_rm, 'WorkshopListAdapter.onViewRecycled avoid removeAllViews')
    with open(adapter_path, 'w', encoding='utf-8') as f:
        f.write(ad)

    # 6. GameSettingsActivity.requestManualUpdateCheck -> TabletUpdateCheckCoordinator.checkHdUpdate
    gsa_path = os.path.join(classes11, 'GameSettingsActivity.smali')
    with open(gsa_path, 'r', encoding='utf-8') as f:
        gsa = f.read()
    old_manual_upd = """.method public requestManualUpdateCheck()V
    .locals 1

    .line 2811
    const/4 v0, 0x1

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->requestUpdateCheck(Z)V

    .line 2812
    return-void
.end method"""
    new_manual_upd = """.method public requestManualUpdateCheck()V
    .locals 0

    invoke-static {p0}, Lcom/godot/game/TabletUpdateCheckCoordinator;->checkHdUpdate(Landroid/app/Activity;)V

    return-void
.end method"""
    if 'TabletUpdateCheckCoordinator;->checkHdUpdate' not in gsa:
        gsa = replace_once(gsa, old_manual_upd, new_manual_upd, 'GameSettingsActivity.requestManualUpdateCheck -> coordinator')
    with open(gsa_path, 'w', encoding='utf-8') as f:
        f.write(gsa)

    # 7. GodotApp: start/stop TabletSteamPresenceService on game launch/exit
    ga_path = os.path.join(classes11, 'GodotApp.smali')
    with open(ga_path, 'r', encoding='utf-8') as f:
        ga = f.read()
    if 'TabletSteamPresenceService;->startIfEnabled' not in ga:
        ga = replace_once(
            ga,
            """    invoke-static {p0}, Lcom/godot/game/TabletBootOverlayController;->attach(Lcom/godot/game/GodotApp;)V""",
            """    invoke-static {p0}, Lcom/godot/game/TabletBootOverlayController;->attach(Lcom/godot/game/GodotApp;)V

    invoke-static {p0}, Lcom/godot/game/TabletSteamPresenceService;->startIfEnabled(Landroid/content/Context;)V""",
            'GodotApp.onCreate start TabletSteamPresenceService',
        )
    if 'TabletSteamPresenceService;->stop' not in ga:
        ga = replace_once(
            ga,
            """    invoke-static {p0}, Lcom/godot/game/TabletBootOverlayController;->detach(Lcom/godot/game/GodotApp;)V""",
            """    invoke-static {p0}, Lcom/godot/game/TabletBootOverlayController;->detach(Lcom/godot/game/GodotApp;)V

    invoke-static {p0}, Lcom/godot/game/TabletSteamPresenceService;->stop(Landroid/content/Context;)V""",
            'GodotApp.onDestroy stop TabletSteamPresenceService',
        )
    with open(ga_path, 'w', encoding='utf-8') as f:
        f.write(ga)

    # 8. Portrait sync: GamePage.populateCompactContent -> appendPortraitSteamRow
    gp_path = os.path.join(classes11, 'GamePage.smali')
    with open(gp_path, 'r', encoding='utf-8') as f:
        gp = f.read()
    old_gp_portrait = """    .line 235
    invoke-direct {p0}, Lcom/godot/game/GamePage;->buildStatusRow()Landroid/view/View;

    move-result-object v0

    const/16 v1, 0x14

    invoke-direct {p0, v1}, Lcom/godot/game/GamePage;->matchWrapParams(I)Landroid/widget/LinearLayout$LayoutParams;

    move-result-object v2

    invoke-virtual {p1, v0, v2}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V"""
    new_gp_portrait = old_gp_portrait + """

    invoke-virtual {p1}, Landroid/widget/LinearLayout;->getContext()Landroid/content/Context;

    move-result-object v0

    invoke-static {v0, p1}, Lcom/godot/game/TabletGamePageLayout;->appendPortraitSteamRow(Landroid/content/Context;Landroid/widget/LinearLayout;)V"""
    if 'appendPortraitSteamRow' not in gp:
        gp = replace_once(gp, old_gp_portrait, new_gp_portrait, 'GamePage portrait appendPortraitSteamRow')
    with open(gp_path, 'w', encoding='utf-8') as f:
        f.write(gp)

    # 9. Unified MOD 方案 dialog for BOTH landscape & portrait (replace ModsPage.showProfilesMenu)
    mp_path = os.path.join(classes11, 'ModsPage.smali')
    with open(mp_path, 'r', encoding='utf-8') as f:
        mp = f.read()
    old_mp_prof = """.method private showProfilesMenu(Landroid/view/View;)V
    .locals 16
    .param p1, "anchor"    # Landroid/view/View;"""
    new_mp_prof = """.method private showProfilesMenu(Landroid/view/View;)V
    .locals 16
    .param p1, "anchor"    # Landroid/view/View;

    invoke-static/range {p0 .. p0}, Lcom/godot/game/TabletModAssistantHelper;->showProfilesDialog(Lcom/godot/game/ModsPage;)V

    return-void"""
    if 'TabletModAssistantHelper;->showProfilesDialog' not in mp:
        mp = replace_once(mp, old_mp_prof, new_mp_prof, 'ModsPage.showProfilesMenu -> unified showProfilesDialog')
    with open(mp_path, 'w', encoding='utf-8') as f:
        f.write(mp)

    # 10. Portrait sync: SettingsPage.buildSystemCard -> addForceHighRefreshSwitchIfPortrait right below refresh_rate
    sp_path = os.path.join(classes11, 'SettingsPage.smali')
    with open(sp_path, 'r', encoding='utf-8') as f:
        sp = f.read()
    old_sp_rr = """    invoke-direct/range {v2 .. v8}, Lcom/godot/game/SettingsPage;->addSpinnerRow(Landroid/widget/LinearLayout;IILjava/util/List;ILcom/godot/game/SettingsPage$SettingOperation;)V

    .line 677
    sget v4, Lcom/godot/game/R$drawable;->ic_ms_tune_24:I

    sget v5, Lcom/godot/game/R$string;->in_game_overlay_switch:I"""
    new_sp_rr = """    invoke-direct/range {v2 .. v8}, Lcom/godot/game/SettingsPage;->addSpinnerRow(Landroid/widget/LinearLayout;IILjava/util/List;ILcom/godot/game/SettingsPage$SettingOperation;)V

    invoke-virtual {v1}, Landroid/widget/LinearLayout;->getContext()Landroid/content/Context;

    move-result-object v2

    invoke-static {v2, v1}, Lcom/godot/game/TabletSettingsPageLayout;->addForceHighRefreshSwitchIfPortrait(Landroid/content/Context;Landroid/widget/LinearLayout;)V

    .line 677
    sget v4, Lcom/godot/game/R$drawable;->ic_ms_tune_24:I

    sget v5, Lcom/godot/game/R$string;->in_game_overlay_switch:I"""
    if 'addForceHighRefreshSwitchIfPortrait' not in sp:
        sp = replace_once(sp, old_sp_rr, new_sp_rr, 'SettingsPage portrait addForceHighRefreshSwitchIfPortrait')
    with open(sp_path, 'w', encoding='utf-8') as f:
        f.write(sp)

    # 11. v1.4.8: Smooth directional page transition animation on GameSettingsActivity.openTab
    gsa_open_old = """    invoke-virtual {v1, v0, v2}, Landroid/widget/FrameLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    invoke-static {v0}, Lcom/godot/game/TabletUiHelper;->ensurePageChromeInset(Landroid/view/View;)V"""
    gsa_open_new = """    invoke-virtual {v1, v0, v2}, Landroid/widget/FrameLayout;->addView(Landroid/view/View;Landroid/view/ViewGroup$LayoutParams;)V

    invoke-static {v0}, Lcom/godot/game/TabletUiHelper;->ensurePageChromeInset(Landroid/view/View;)V

    invoke-static {v0, p1}, Lcom/godot/game/TabletPageTransition;->animateGameSettingsTab(Landroid/view/View;I)V"""
    if 'TabletPageTransition;->animateGameSettingsTab' not in gsa:
        gsa = replace_once(gsa, gsa_open_old, gsa_open_new, 'GameSettingsActivity.openTab transition animation')
        with open(gsa_path, 'w', encoding='utf-8') as f:
            f.write(gsa)

    print("v1.4.2 features patched successfully.")



def _v150_clamp255(v):
    return 0 if v < 0 else (255 if v > 255 else int(round(v)))


def _v150_blend(c1, c2, ratio):
    r = max(0.0, min(1.0, ratio))
    inv = 1.0 - r
    a1, r1, g1, b1 = (c1 >> 24) & 0xFF, (c1 >> 16) & 0xFF, (c1 >> 8) & 0xFF, c1 & 0xFF
    a2, r2, g2, b2 = (c2 >> 24) & 0xFF, (c2 >> 16) & 0xFF, (c2 >> 8) & 0xFF, c2 & 0xFF
    return (_v150_clamp255(a1 * inv + a2 * r) << 24) | (_v150_clamp255(r1 * inv + r2 * r) << 16) | (_v150_clamp255(g1 * inv + g2 * r) << 8) | _v150_clamp255(b1 * inv + b2 * r)


def _v150_luminance(c):
    def ch(x):
        f = x / 255.0
        return f / 12.92 if f <= 0.03928 else ((f + 0.055) / 1.055) ** 2.4
    return 0.2126 * ch((c >> 16) & 0xFF) + 0.7152 * ch((c >> 8) & 0xFF) + 0.0722 * ch(c & 0xFF)


def _v150_adjust_light_primary(seed):
    import colorsys
    r, g, b = ((seed >> 16) & 0xFF) / 255.0, ((seed >> 8) & 0xFF) / 255.0, (seed & 0xFF) / 255.0
    h, s, v = colorsys.rgb_to_hsv(r, g, b)
    s = min(1.0, s * 1.05)
    v = min(0.76, v * 0.88)
    deg = h * 360.0
    if 35.0 <= deg <= 65.0:
        v = min(v, 0.64)
        s = min(1.0, s * 1.12)
    nr, ng, nb = colorsys.hsv_to_rgb(h, s, v)
    return 0xFF000000 | (int(round(nr * 255)) << 16) | (int(round(ng * 255)) << 8) | int(round(nb * 255))


def _v150_hex(c):
    return f"#{c & 0xFFFFFFFF:08x}"


def _v150_compute_palette(color_key, dark):
    seeds = {
        'spire_green': 0xFF2E8B99,  # 玄岩青（默认，取代原森屿翠）
        'ironclad_red': 0xFFC24A4A,
        'silent_emerald': 0xFF3F8A4B,
        'defect_gold': 0xFFD2A72E,
        'watcher_violet': 0xFF6F4C93,
        'colorless_blue': 0xFF2196F3,
    }
    seed = seeds[color_key]
    if dark:
        dark_base = 0xFF101218
        primary = _v150_blend(seed, 0xFFFFFFFF, 0.44)
        surf = _v150_blend(seed, 0xFF171A22, 0.86)
        return {
            'background': _v150_blend(seed, dark_base, 0.90),
            'surface': surf,
            'surfaceContainerLowest': _v150_blend(seed, 0xFF0A0C10, 0.92),
            'surfaceContainerLow': _v150_blend(seed, 0xFF14171F, 0.88),
            'surfaceContainer': _v150_blend(seed, 0xFF1E222B, 0.84),
            'surfaceContainerHigh': _v150_blend(seed, 0xFF252A36, 0.82),
            'surfaceContainerHighest': _v150_blend(seed, 0xFF2E3442, 0.78),
            'surfaceVariant': _v150_blend(seed, 0xFF282D39, 0.80),
            'outline': _v150_blend(0xFF7B8292, seed, 0.24),
            'outlineVariant': _v150_blend(0xFF3C4252, seed, 0.20),
            'onSurface': _v150_blend(0xFFEDEFF4, seed, 0.05),
            'onSurfaceVariant': _v150_blend(0xFFC2C7D3, seed, 0.14),
            'primary': primary,
            'onPrimary': 0xFF15171C if _v150_luminance(primary) > 0.44 else 0xFFFFFFFF,
            'primaryContainer': _v150_blend(seed, dark_base, 0.46),
            'onPrimaryContainer': _v150_blend(seed, 0xFFFFFFFF, 0.84),
            'secondaryContainer': _v150_blend(seed, 0xFF2E3340, 0.72),
            'error': 0xFFFFB4AB,
            'onError': 0xFF690005,
        }
    primary = _v150_adjust_light_primary(seed)
    return {
        'background': _v150_blend(seed, 0xFFF7F8FC, 0.95),
        'surface': _v150_blend(seed, 0xFFFFFFFF, 0.92),
        'surfaceContainerLowest': 0xFFFFFFFF,
        'surfaceContainerLow': _v150_blend(seed, 0xFFFFFFFF, 0.95),
        'surfaceContainer': _v150_blend(seed, 0xFFFFFFFF, 0.96),
        'surfaceContainerHigh': _v150_blend(seed, 0xFFF2F4F9, 0.93),
        'surfaceContainerHighest': _v150_blend(seed, 0xFFE6EAF2, 0.88),
        'surfaceVariant': _v150_blend(seed, 0xFFE9ECF3, 0.86),
        'outline': _v150_blend(0xFF737986, seed, 0.24),
        'outlineVariant': _v150_blend(0xFFC8CDD8, seed, 0.18),
        'onSurface': _v150_blend(0xFF1A1D24, seed, 0.06),
        'onSurfaceVariant': _v150_blend(0xFF454B57, seed, 0.16),
        'primary': primary,
        'onPrimary': 0xFF171A20 if _v150_luminance(primary) > 0.48 else 0xFFFFFFFF,
        'primaryContainer': _v150_blend(seed, 0xFFFFFFFF, 0.80),
        'onPrimaryContainer': _v150_blend(seed, 0xFF11151B, 0.62),
        'secondaryContainer': _v150_blend(seed, 0xFFE8ECF4, 0.80),
        'error': 0xFFBA1A1A,
        'onError': 0xFFFFFFFF,
    }


def _v150_strip_final_color_fields(path):
    with open(path, 'r', encoding='utf-8') as f:
        text = f.read()
    text = re.sub(
        r'\.field (public|private) static final (COLOR_[A-Z0-9_]+):I',
        r'.field \1 static \2:I',
        text,
    )
    with open(path, 'w', encoding='utf-8') as f:
        f.write(text)


def patch_v150_features(classes11):
    print("\n=== Patching v1.5.0 dual-mode theme (Light/Dark + 6 colors), soft borders, overlays & polish ===")

    # 1. Strip final on ExtraSettingsUi & GamePage static COLOR_* fields
    esu_p = os.path.join(classes11, 'ExtraSettingsUi.smali')
    _v150_strip_final_color_fields(esu_p)
    _v150_strip_final_color_fields(os.path.join(classes11, 'GamePage.smali'))

    # 1b. ExtraSettingsUi.card() soft hairline border + clickableCard() theme ripple
    with open(esu_p, 'r', encoding='utf-8') as f:
        esu = f.read()
    if 'cardBorderColor()I' not in esu:
        esu = replace_once(
            esu,
            '    sget v1, Lcom/godot/game/ExtraSettingsUi;->COLOR_OUTLINE:I\n\n    invoke-virtual {v0, v1}, Lcom/google/android/material/card/MaterialCardView;->setStrokeColor(I)V',
            '    invoke-static {}, Lcom/godot/game/TabletThemeManager;->cardBorderColor()I\n\n    move-result v1\n\n    invoke-virtual {v0, v1}, Lcom/google/android/material/card/MaterialCardView;->setStrokeColor(I)V',
            'ExtraSettingsUi.card soft border',
        )
        esu_old_ripple = '    const/16 v1, 0xee\n\n    const/16 v2, 0xd3\n\n    const/16 v3, 0x48\n\n    const/16 v4, 0xc9\n\n    invoke-static {v3, v4, v1, v2}, Landroid/graphics/Color;->argb(IIII)I\n\n    move-result v1'
        esu_new_ripple = '    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railRipple()I\n\n    move-result v1'
        assert esu_old_ripple in esu, 'ExtraSettingsUi hardcoded green ripples not found'
        esu = esu.replace(esu_old_ripple, esu_new_ripple)
        with open(esu_p, 'w', encoding='utf-8') as f:
            f.write(esu)

    # 2. Inject TabletThemeManager.apply(this) BEFORE super.onCreate
    for fname in ('GameSettingsActivity.smali', 'SteamWorkshopActivity.smali', 'SteamAccountActivity.smali', 'WebDavCloudActivity.smali'):
        p = os.path.join(classes11, fname)
        with open(p, 'r', encoding='utf-8') as f:
            txt = f.read()
        if 'TabletThemeManager;->apply(Landroid/app/Activity;)V' not in txt:
            old = '    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onCreate(Landroid/os/Bundle;)V'
            new = '    invoke-static {p0}, Lcom/godot/game/TabletThemeManager;->apply(Landroid/app/Activity;)V\n\n    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onCreate(Landroid/os/Bundle;)V'
            txt = replace_once(txt, old, new, f'{fname} TabletThemeManager.apply')
            with open(p, 'w', encoding='utf-8') as f:
                f.write(txt)

    # 3. SteamWorkshopActivity.onConfigurationChanged -> follow system day/night switch
    sw_p = os.path.join(classes11, 'SteamWorkshopActivity.smali')
    with open(sw_p, 'r', encoding='utf-8') as f:
        sw = f.read()
    if 'TabletThemeManager;->onConfigurationChanged' not in sw:
        old_sw_cfg = '    invoke-static {p0}, Lcom/godot/game/TabletWorkshopRotationHelper;->onConfigurationChanged(Lcom/godot/game/SteamWorkshopActivity;)V'
        new_sw_cfg = old_sw_cfg + '\n\n    invoke-static {p0, p1}, Lcom/godot/game/TabletThemeManager;->onConfigurationChanged(Landroid/app/Activity;Landroid/content/res/Configuration;)V'
        sw = replace_once(sw, old_sw_cfg, new_sw_cfg, 'SteamWorkshopActivity TabletThemeManager.onConfigurationChanged')
        with open(sw_p, 'w', encoding='utf-8') as f:
            f.write(sw)

    # 4. GameSettingsActivity NavigationRail / BottomNav dynamic colors (fix inverted active text!)
    gsa_p = os.path.join(classes11, 'GameSettingsActivity.smali')
    with open(gsa_p, 'r', encoding='utf-8') as f:
        gsa = f.read()
    if 'TabletThemeManager;->railBackground' not in gsa:
        gsa = replace_once(
            gsa,
            '    const/16 v0, 0x23\n\n    const/16 v1, 0x1f\n\n    const/16 v2, 0x1e\n\n    invoke-static {v2, v0, v1}, Landroid/graphics/Color;->rgb(III)I\n\n    move-result v0\n\n    invoke-virtual {p1, v0}, Lcom/google/android/material/navigation/NavigationBarView;->setBackgroundColor(I)V',
            '    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railBackground()I\n\n    move-result v0\n\n    invoke-virtual {p1, v0}, Lcom/google/android/material/navigation/NavigationBarView;->setBackgroundColor(I)V',
            'GSA nav rail background theme',
        )
        gsa = replace_once(
            gsa,
            '    const/16 v4, 0xcf\n\n    const/16 v5, 0xe9\n\n    const/16 v6, 0xd6\n\n    invoke-static {v4, v5, v6}, Landroid/graphics/Color;->rgb(III)I\n\n    move-result v4\n\n    const/16 v5, 0xc1\n\n    const/16 v6, 0xc9\n\n    invoke-static {v5, v6, v5}, Landroid/graphics/Color;->rgb(III)I\n\n    move-result v7',
            '    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railIconActive()I\n\n    move-result v4\n\n    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railIconInactive()I\n\n    move-result v7',
            'GSA nav rail icon colors theme',
        )
        gsa = replace_once(
            gsa,
            '    const/16 v3, 0xe1\n\n    const/16 v4, 0xe3\n\n    const/16 v7, 0xdf\n\n    invoke-static {v3, v4, v7}, Landroid/graphics/Color;->rgb(III)I\n\n    move-result v3\n\n    invoke-static {v5, v6, v5}, Landroid/graphics/Color;->rgb(III)I\n\n    move-result v4',
            '    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railTextActive()I\n\n    move-result v3\n\n    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railTextInactive()I\n\n    move-result v4',
            'GSA nav rail text colors theme',
        )
        gsa = replace_once(
            gsa,
            '    const/16 v2, 0xd9\n\n    const/16 v3, 0x9a\n\n    const/16 v4, 0x48\n\n    const/16 v5, 0x81\n\n    invoke-static {v4, v5, v2, v3}, Landroid/graphics/Color;->argb(IIII)I\n\n    move-result v2',
            '    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railRipple()I\n\n    move-result v2',
            'GSA nav rail ripple theme',
        )
        gsa = replace_once(
            gsa,
            '    const/16 v3, 0x4b\n\n    const/16 v4, 0x3b\n\n    const/16 v5, 0x33\n\n    invoke-static {v5, v3, v4}, Landroid/graphics/Color;->rgb(III)I\n\n    move-result v3',
            '    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railIndicator()I\n\n    move-result v3',
            'GSA nav rail indicator theme',
        )
        with open(gsa_p, 'w', encoding='utf-8') as f:
            f.write(gsa)

    # 5. GamePage.smali + GamePage$ActionItemView.smali (visible soft borders on all 4 bottom buttons!)
    gp_p = os.path.join(classes11, 'GamePage.smali')
    with open(gp_p, 'r', encoding='utf-8') as f:
        gp = f.read()
    if 'appendPortraitNoGameGuideIfMissing' not in gp:
        gp = replace_once(
            gp,
            '    const/16 v1, 0xb3\n\n    invoke-static {v1, v0, v0, v0}, Landroid/graphics/Color;->argb(IIII)I\n\n    move-result v1',
            '    sget v1, Lcom/godot/game/GamePage;->COLOR_ON_PRIMARY_CONTAINER:I',
            'GamePage heroSubtitle theme color',
        )
        gp = replace_once(
            gp,
            '    const/16 v3, 0x4d\n\n    invoke-static {v3, v0, v0, v0}, Landroid/graphics/Color;->argb(IIII)I\n\n    move-result v3',
            '    sget v3, Lcom/godot/game/ExtraSettingsUi;->COLOR_MUTED:I',
            'GamePage payloadMissing button text theme',
        )
        gp = replace_once(
            gp,
            '    const/16 v5, 0x14\n\n    invoke-static {v5, v0, v0, v0}, Landroid/graphics/Color;->argb(IIII)I\n\n    move-result v5',
            '    sget v5, Lcom/godot/game/ExtraSettingsUi;->COLOR_SURFACE_VARIANT:I',
            'GamePage payloadMissing button bg theme',
        )
        old_gp_p = '    invoke-static {v0, p1}, Lcom/godot/game/TabletGamePageLayout;->appendPortraitSteamRow(Landroid/content/Context;Landroid/widget/LinearLayout;)V'
        new_gp_p = old_gp_p + '\n\n    invoke-static {v0, p1}, Lcom/godot/game/TabletGamePageLayout;->appendPortraitNoGameGuideIfMissing(Landroid/content/Context;Landroid/widget/LinearLayout;)V'
        gp = replace_once(gp, old_gp_p, new_gp_p, 'GamePage portrait no-game guide')
        with open(gp_p, 'w', encoding='utf-8') as f:
            f.write(gp)

    aiv_p = os.path.join(classes11, 'GamePage$ActionItemView.smali')
    with open(aiv_p, 'r', encoding='utf-8') as f:
        aiv = f.read()
    if 'panelBorderColor()I' not in aiv:
        aiv = replace_once(
            aiv,
            '    const/16 v2, 0xd\n\n    const/16 v3, 0xff\n\n    invoke-static {v2, v3, v3, v3}, Landroid/graphics/Color;->argb(IIII)I\n\n    move-result v2',
            '    invoke-static {}, Lcom/godot/game/TabletThemeManager;->panelBorderColor()I\n\n    move-result v2',
            'GamePage$ActionItemView visible uniform border',
        )
        with open(aiv_p, 'w', encoding='utf-8') as f:
            f.write(aiv)

    # 6. SettingsPage.smali: portrait Appearance card + tintSwitch on addSwitchRow & addSwitchDetailsRow
    sp_p = os.path.join(classes11, 'SettingsPage.smali')
    with open(sp_p, 'r', encoding='utf-8') as f:
        sp = f.read()
    if 'addAppearanceCardIfPortrait' not in sp:
        old_sp = '    :cond_port_sys\n    filled-new-array {v1, v2, v3}, [Landroid/view/View;'
        new_sp = '    :cond_port_sys\n    invoke-static {v4, p2}, Lcom/godot/game/TabletThemeManager;->addAppearanceCardIfPortrait(Landroid/content/Context;Landroid/widget/LinearLayout;)V\n\n    filled-new-array {v1, v2, v3}, [Landroid/view/View;'
        sp = replace_once(sp, old_sp, new_sp, 'SettingsPage portrait Appearance card')
    if 'TabletThemeManager;->tintSwitch' not in sp:
        old_sw_call = '    invoke-virtual {v4, p5}, Lcom/google/android/material/materialswitch/MaterialSwitch;->setChecked(Z)V'
        new_sw_call = old_sw_call + '\n\n    invoke-static {v4}, Lcom/godot/game/TabletThemeManager;->tintSwitch(Lcom/google/android/material/materialswitch/MaterialSwitch;)V'
        assert sp.count(old_sw_call) >= 1
        sp = sp.replace(old_sw_call, new_sw_call)
    with open(sp_p, 'w', encoding='utf-8') as f:
        f.write(sp)

    # 7. Generate 12 complete Theme.Sts2ExtraSettings.* + matching Dialog & BottomSheet overlays
    styles_p = os.path.join(TARGET_BASE, 'res', 'values', 'styles.xml')
    with open(styles_p, 'r', encoding='utf-8') as f:
        st = f.read()
    # Idempotent: strip any previously injected v1.5.0 theme/dialog/sheet styles before re-injecting
    st = re.sub(
        r'\s*<style name="(?:Theme\.Sts2ExtraSettings\.|ThemeOverlay\.Sts2Dialog\.|ThemeOverlay\.Sts2Sheet\.)[^"]+"[^>]*>.*?</style>',
        '',
        st,
        flags=re.DOTALL,
    )
    if True:
        color_keys = ('spire_green', 'ironclad_red', 'silent_emerald', 'defect_gold', 'watcher_violet', 'colorless_blue')
        blocks = []
        for ck in color_keys:
            for dark in (False, True):
                pal = _v150_compute_palette(ck, dark)
                parent = '@style/Theme.Material3.Dark.NoActionBar' if dark else '@style/Theme.Material3.Light.NoActionBar'
                dlg_parent = '@style/ThemeOverlay.Material3.MaterialAlertDialog'
                sheet_parent = '@style/ThemeOverlay.Material3.BottomSheetDialog'
                is_light = 'false' if dark else 'true'
                sfx = f"{ck}.{'dark' if dark else 'light'}"
                name = f"Theme.Sts2ExtraSettings.{sfx}"
                dlg_name = f"ThemeOverlay.Sts2Dialog.{sfx}"
                sheet_name = f"ThemeOverlay.Sts2Sheet.{sfx}"
                blocks.append(f"""    <style name="{dlg_name}" parent="{dlg_parent}">
        <item name="isLightTheme">{is_light}</item>
        <item name="colorPrimary">{_v150_hex(pal['primary'])}</item>
        <item name="colorOnPrimary">{_v150_hex(pal['onPrimary'])}</item>
        <item name="colorPrimaryContainer">{_v150_hex(pal['primaryContainer'])}</item>
        <item name="colorOnPrimaryContainer">{_v150_hex(pal['onPrimaryContainer'])}</item>
        <item name="colorSecondary">{_v150_hex(pal['primary'])}</item>
        <item name="colorSecondaryContainer">{_v150_hex(pal['secondaryContainer'])}</item>
        <item name="colorSurface">{_v150_hex(pal['surface'])}</item>
        <item name="colorSurfaceContainerLowest">{_v150_hex(pal['surfaceContainerLowest'])}</item>
        <item name="colorSurfaceContainerLow">{_v150_hex(pal['surfaceContainerLow'])}</item>
        <item name="colorSurfaceContainer">{_v150_hex(pal['surfaceContainer'])}</item>
        <item name="colorSurfaceContainerHigh">{_v150_hex(pal['surfaceContainerHigh'])}</item>
        <item name="colorSurfaceContainerHighest">{_v150_hex(pal['surfaceContainerHighest'])}</item>
        <item name="colorSurfaceVariant">{_v150_hex(pal['surfaceVariant'])}</item>
        <item name="colorOnSurface">{_v150_hex(pal['onSurface'])}</item>
        <item name="colorOnSurfaceVariant">{_v150_hex(pal['onSurfaceVariant'])}</item>
        <item name="colorOutline">{_v150_hex(pal['outline'])}</item>
        <item name="colorOutlineVariant">{_v150_hex(pal['outlineVariant'])}</item>
        <item name="android:colorBackground">{_v150_hex(pal['surfaceContainerHigh'])}</item>
        <item name="backgroundTint">{_v150_hex(pal['surfaceContainerHigh'])}</item>
    </style>
    <style name="{sheet_name}" parent="{sheet_parent}">
        <item name="isLightTheme">{is_light}</item>
        <item name="colorPrimary">{_v150_hex(pal['primary'])}</item>
        <item name="colorSurface">{_v150_hex(pal['surface'])}</item>
        <item name="colorSurfaceContainerLow">{_v150_hex(pal['surfaceContainerLow'])}</item>
        <item name="colorSurfaceContainer">{_v150_hex(pal['surfaceContainer'])}</item>
        <item name="colorSurfaceContainerHigh">{_v150_hex(pal['surfaceContainerHigh'])}</item>
        <item name="colorOnSurface">{_v150_hex(pal['onSurface'])}</item>
        <item name="colorOnSurfaceVariant">{_v150_hex(pal['onSurfaceVariant'])}</item>
        <item name="android:colorBackground">{_v150_hex(pal['surface'])}</item>
    </style>
    <style name="{name}" parent="{parent}">
        <item name="isLightTheme">{is_light}</item>
        <item name="android:windowBackground">{_v150_hex(pal['background'])}</item>
        <item name="android:colorBackground">{_v150_hex(pal['background'])}</item>
        <item name="android:statusBarColor">{_v150_hex(pal['background'])}</item>
        <item name="android:navigationBarColor">{_v150_hex(pal['surface'])}</item>
        <item name="android:windowLightStatusBar">{is_light}</item>
        <item name="colorError">{_v150_hex(pal['error'])}</item>
        <item name="colorOnError">{_v150_hex(pal['onError'])}</item>
        <item name="colorOnPrimary">{_v150_hex(pal['onPrimary'])}</item>
        <item name="colorOnPrimaryContainer">{_v150_hex(pal['onPrimaryContainer'])}</item>
        <item name="colorOnSecondary">{_v150_hex(pal['onPrimaryContainer'])}</item>
        <item name="colorOnSecondaryContainer">{_v150_hex(pal['onSurface'])}</item>
        <item name="colorOnSurface">{_v150_hex(pal['onSurface'])}</item>
        <item name="colorOnSurfaceVariant">{_v150_hex(pal['onSurfaceVariant'])}</item>
        <item name="colorOutline">{_v150_hex(pal['outline'])}</item>
        <item name="colorOutlineVariant">{_v150_hex(pal['outlineVariant'])}</item>
        <item name="colorPrimary">{_v150_hex(pal['primary'])}</item>
        <item name="colorPrimaryContainer">{_v150_hex(pal['primaryContainer'])}</item>
        <item name="colorSecondary">{_v150_hex(pal['primary'])}</item>
        <item name="colorSecondaryContainer">{_v150_hex(pal['secondaryContainer'])}</item>
        <item name="colorSurface">{_v150_hex(pal['surface'])}</item>
        <item name="colorSurfaceContainerLowest">{_v150_hex(pal['surfaceContainerLowest'])}</item>
        <item name="colorSurfaceContainerLow">{_v150_hex(pal['surfaceContainerLow'])}</item>
        <item name="colorSurfaceContainer">{_v150_hex(pal['surfaceContainer'])}</item>
        <item name="colorSurfaceContainerHigh">{_v150_hex(pal['surfaceContainerHigh'])}</item>
        <item name="colorSurfaceContainerHighest">{_v150_hex(pal['surfaceContainerHighest'])}</item>
        <item name="colorSurfaceVariant">{_v150_hex(pal['surfaceVariant'])}</item>
        <item name="colorControlActivated">{_v150_hex(pal['primary'])}</item>
        <item name="alertDialogTheme">@style/{dlg_name}</item>
        <item name="materialAlertDialogTheme">@style/{dlg_name}</item>
        <item name="bottomSheetDialogTheme">@style/{sheet_name}</item>
    </style>""")
        inject = '\n'.join(blocks) + '\n</resources>'
        st = replace_once(st, '</resources>', inject, 'styles.xml inject 12 Theme + Dialog + Sheet styles')
        with open(styles_p, 'w', encoding='utf-8') as f:
            f.write(st)

    # 8. ExtraSettingsUi.divider() -> dynamic theme subtleDivider() instead of hardcoded dark RGB(0x37,0x3d,0x4c)
    esu_p = os.path.join(classes11, 'ExtraSettingsUi.smali')
    with open(esu_p, 'r', encoding='utf-8') as f:
        esu_c = f.read()
    old_div = """    const/16 v1, 0x3d

    const/16 v2, 0x4c

    const/16 v3, 0x37

    invoke-static {v3, v1, v2}, Landroid/graphics/Color;->rgb(III)I

    move-result v1"""
    new_div = """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->subtleDivider()I

    move-result v1"""
    if 'subtleDivider()I' not in esu_c:
        esu_c = replace_once(esu_c, old_div, new_div, 'ExtraSettingsUi.divider theme subtleDivider')
        with open(esu_p, 'w', encoding='utf-8') as f:
            f.write(esu_c)

    # 9. GameSettingsActivity.showMainShell(I) -> stay on Settings after theme mode/color recreate()
    gsa_p = os.path.join(classes11, 'GameSettingsActivity.smali')
    with open(gsa_p, 'r', encoding='utf-8') as f:
        gsa_c = f.read()
    old_show = """    invoke-direct {p0, p1}, Lcom/godot/game/GameSettingsActivity;->selectNavigationItem(I)V

    .line 284
    invoke-direct {p0}, Lcom/godot/game/GameSettingsActivity;->deliverPendingPickerResult()V"""
    new_show = """    invoke-direct {p0, p1}, Lcom/godot/game/GameSettingsActivity;->selectNavigationItem(I)V

    invoke-static {p0}, Lcom/godot/game/TabletThemeManager;->consumePendingReopenSettings(Landroid/app/Activity;)Z

    .line 284
    invoke-direct {p0}, Lcom/godot/game/GameSettingsActivity;->deliverPendingPickerResult()V"""
    if 'consumePendingReopenSettings' not in gsa_c:
        gsa_c = replace_once(gsa_c, old_show, new_show, 'GameSettingsActivity restore Settings after theme recreate')
        with open(gsa_p, 'w', encoding='utf-8') as f:
            f.write(gsa_c)

    # 10. SettingsPage & GameVersionManagerPage segmented tabs soft border instead of opaque COLOR_OUTLINE
    old_seg = """    sget v1, Lcom/godot/game/ExtraSettingsUi;->COLOR_OUTLINE:I

    invoke-static {v1}, Landroid/content/res/ColorStateList;->valueOf(I)Landroid/content/res/ColorStateList;

    move-result-object v1

    invoke-virtual {v0, v1}, Lcom/google/android/material/button/MaterialButton;->setStrokeColor(Landroid/content/res/ColorStateList;)V"""
    new_seg = """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->panelBorderColor()I

    move-result v1

    invoke-static {v1}, Landroid/content/res/ColorStateList;->valueOf(I)Landroid/content/res/ColorStateList;

    move-result-object v1

    invoke-virtual {v0, v1}, Lcom/google/android/material/button/MaterialButton;->setStrokeColor(Landroid/content/res/ColorStateList;)V"""
    for seg_file in ('SettingsPage.smali', 'GameVersionManagerPage.smali'):
        sp_p = os.path.join(classes11, seg_file)
        with open(sp_p, 'r', encoding='utf-8') as f:
            sp_c = f.read()
        if old_seg in sp_c:
            sp_c = replace_once(sp_c, old_seg, new_seg, f'{seg_file} segmented tab soft border')
            with open(sp_p, 'w', encoding='utf-8') as f:
                f.write(sp_c)

    # 11. Round-2 polish: eliminate ALL hardcoded #48C9EED3 green ripples & #1E3227 dark-green cards
    def _replace_all(path, replacements, label):
        with open(path, 'r', encoding='utf-8') as f:
            txt = f.read()
        changed = 0
        for old_s, new_s in replacements:
            if old_s in txt:
                cnt = txt.count(old_s)
                txt = txt.replace(old_s, new_s)
                changed += cnt
        if changed:
            with open(path, 'w', encoding='utf-8') as f:
                f.write(txt)
            print(f"  [{label}] replaced {changed} hardcoded color block(s)")

    # 11a. GameVersionManagerPage.smali -> green tab ripples #48C9EED3
    _replace_all(
        os.path.join(classes11, 'GameVersionManagerPage.smali'),
        [
            ("""    const/16 v2, 0xee

    const/16 v3, 0xd3

    const/16 v4, 0x48

    const/16 v5, 0xc9

    invoke-static {v4, v5, v2, v3}, Landroid/graphics/Color;->argb(IIII)I

    move-result v2""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railRipple()I

    move-result v2"""),
            ("""    const/16 v1, 0xee

    const/16 v2, 0xd3

    const/16 v3, 0x48

    const/16 v4, 0xc9

    invoke-static {v3, v4, v1, v2}, Landroid/graphics/Color;->argb(IIII)I

    move-result v1""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railRipple()I

    move-result v1"""),
        ],
        'GameVersionManagerPage ripples',
    )

    # 11b. ExtraSettingsUi.smali -> #1E3227 selected fill + #48C9EED3 & #60FFFFFF ripples
    _replace_all(
        os.path.join(classes11, 'ExtraSettingsUi.smali'),
        [
            ("""    const/16 v0, 0x32

    const/16 v1, 0x27

    const/16 v2, 0x1e

    invoke-static {v2, v0, v1}, Landroid/graphics/Color;->rgb(III)I

    move-result v0""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->selectedRowFill()I

    move-result v0"""),
            ("""    const/16 v1, 0xee

    const/16 v3, 0xd3

    const/16 v4, 0x48

    const/16 v5, 0xc9

    invoke-static {v4, v5, v1, v3}, Landroid/graphics/Color;->argb(IIII)I

    move-result v1""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railRipple()I

    move-result v1"""),
            ("""    const/16 v1, 0x60

    const/16 v2, 0xff

    invoke-static {v1, v2, v2, v2}, Landroid/graphics/Color;->argb(IIII)I

    move-result v1""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railRipple()I

    move-result v1"""),
        ],
        'ExtraSettingsUi fills/ripples',
    )

    # 11c. SettingsPage.smali -> #1E3227 black-green preset buttons (画面/操作) + #1CA6D3B7 green tint
    _replace_all(
        os.path.join(classes11, 'SettingsPage.smali'),
        [
            ("""    const/16 v0, 0x32

    const/16 v1, 0x27

    const/16 v2, 0x1e

    invoke-static {v2, v0, v1}, Landroid/graphics/Color;->rgb(III)I

    move-result v0""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->selectedRowFill()I

    move-result v0"""),
            ("""    const/16 v7, 0xd3

    const/16 v8, 0xb7

    const/16 v9, 0x1c

    const/16 v10, 0xa6

    invoke-static {v9, v10, v7, v8}, Landroid/graphics/Color;->argb(IIII)I

    move-result v7""",
             """    const/16 v7, 0x28

    const/16 v8, 0x1e

    invoke-static {v7, v8}, Lcom/godot/game/TabletThemeManager;->primaryTint(II)I

    move-result v7"""),
        ],
        'SettingsPage preset cards & tints',
    )

    # 11d. ModsPage.smali -> #48C9EED3 ripple + dark green/brown/gray/red card fills
    _replace_all(
        os.path.join(classes11, 'ModsPage.smali'),
        [
            ("""    const/16 v1, 0xee

    const/16 v3, 0xd3

    const/16 v4, 0x48

    const/16 v5, 0xc9

    invoke-static {v4, v5, v1, v3}, Landroid/graphics/Color;->argb(IIII)I

    move-result v1""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->railRipple()I

    move-result v1"""),
            ("""    const/16 v0, 0x32

    const/16 v1, 0x27

    const/16 v2, 0x1e

    invoke-static {v2, v0, v1}, Landroid/graphics/Color;->rgb(III)I

    move-result v0""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->enabledModCardFill()I

    move-result v0"""),
            ("""    const/16 v0, 0x28

    const/16 v1, 0x18

    const/16 v2, 0x30

    invoke-static {v2, v0, v1}, Landroid/graphics/Color;->rgb(III)I

    move-result v0""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->warnModCardFill()I

    move-result v0"""),
            ("""    const/16 v1, 0x68

    const/16 v2, 0x54

    const/16 v3, 0x48

    invoke-static {v3, v1, v2}, Landroid/graphics/Color;->rgb(III)I

    move-result v1""",
             """    const/16 v1, 0x68

    const/16 v2, 0x48

    invoke-static {v1, v2}, Lcom/godot/game/TabletThemeManager;->softStroke(II)I

    move-result v1"""),
            ("""    const/16 v8, 0x47

    const/16 v9, 0x4e

    const/16 v12, 0x44

    invoke-static {v12, v8, v9}, Landroid/graphics/Color;->rgb(III)I

    move-result v8""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->subtleDivider()I

    move-result v8"""),
            ("""    const/16 v1, 0x21

    const/16 v3, 0x1f

    const/16 v4, 0x36

    invoke-static {v4, v1, v3}, Landroid/graphics/Color;->rgb(III)I

    move-result v1""",
             """    const/16 v1, 0x36

    const/16 v3, 0x22

    invoke-static {v1, v3}, Lcom/godot/game/TabletThemeManager;->errorTint(II)I

    move-result v1"""),
        ],
        'ModsPage fills/ripples',
    )

    # 11e. GamePage.smali -> #1F81D99A green glow
    _replace_all(
        os.path.join(classes11, 'GamePage.smali'),
        [
            ("""    const/16 v1, 0xd9

    const/16 v2, 0x9a

    const/16 v3, 0x1f

    const/16 v4, 0x81

    invoke-static {v3, v4, v1, v2}, Landroid/graphics/Color;->argb(IIII)I

    move-result v1""",
             """    const/16 v1, 0x22

    const/16 v2, 0x1c

    invoke-static {v1, v2}, Lcom/godot/game/TabletThemeManager;->primaryTint(II)I

    move-result v1"""),
        ],
        'GamePage green glow',
    )

    # 11f. SteamAccountActivity.smali -> full theme adaptation (top bar, gradient, branch cards, badges, borders, onResume)
    sa_p = os.path.join(classes11, 'SteamAccountActivity.smali')
    _replace_all(
        sa_p,
        [
            ("""    const/16 v3, 0x62

    const/16 v4, 0x70

    const/16 v5, 0x5a

    invoke-static {v5, v3, v4}, Landroid/graphics/Color;->rgb(III)I

    move-result v3""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->cardBorderColor()I

    move-result v3"""),
            ("""    const/16 v3, 0x1d

    const/16 v4, 0x26

    const/16 v5, 0xdc

    const/16 v6, 0x19

    invoke-static {v5, v6, v3, v4}, Landroid/graphics/Color;->argb(IIII)I""",
             """    sget v5, Lcom/godot/game/ExtraSettingsUi;->COLOR_SURFACE:I"""),
            ("""    const/16 v13, 0x1f

    const/16 v3, 0x4f

    const/16 v7, 0x31

    invoke-static {v13, v3, v7}, Landroid/graphics/Color;->rgb(III)I""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->heroCardFill()I"""),
            ("""    const/16 v7, 0x1d

    const/16 v13, 0x26

    const/16 v6, 0x19

    invoke-static {v6, v7, v13}, Landroid/graphics/Color;->rgb(III)I

    move-result v6""",
             """    sget v6, Lcom/godot/game/ExtraSettingsUi;->COLOR_SURFACE:I"""),
            ("""    const/16 v13, 0x3d

    move-object/from16 v17, v11

    .end local v11    # "headerParams":Landroid/widget/LinearLayout$LayoutParams;
    .local v17, "headerParams":Landroid/widget/LinearLayout$LayoutParams;
    const/16 v11, 0x2a

    invoke-static {v11, v7, v13}, Landroid/graphics/Color;->rgb(III)I""",
             """    move-object/from16 v17, v11

    .end local v11    # "headerParams":Landroid/widget/LinearLayout$LayoutParams;
    .local v17, "headerParams":Landroid/widget/LinearLayout$LayoutParams;
    sget v7, Lcom/godot/game/ExtraSettingsUi;->COLOR_SURFACE_CONTAINER:I"""),
            ("""    const/16 v10, 0x62

    move-object/from16 v17, v2

    const/16 v2, 0x70

    move-object/from16 v19, v3

    const/16 v3, 0x5a

    :try_start_1
    invoke-static {v3, v10, v2}, Landroid/graphics/Color;->rgb(III)I

    move-result v10""",
             """    move-object/from16 v17, v2

    move-object/from16 v19, v3

    :try_start_1
    invoke-static {}, Lcom/godot/game/TabletThemeManager;->cardBorderColor()I

    move-result v10"""),
            ("""    const/16 v2, 0x32

    const/16 v3, 0x27

    const/16 v10, 0x1e

    invoke-static {v10, v2, v3}, Landroid/graphics/Color;->rgb(III)I

    move-result v2""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->selectedRowFill()I

    move-result v2"""),
            ("""    const/16 v2, 0x1c

    const/16 v3, 0x24

    const/16 v10, 0x18

    invoke-static {v10, v2, v3}, Landroid/graphics/Color;->rgb(III)I

    move-result v2""",
             """    sget v2, Lcom/godot/game/ExtraSettingsUi;->COLOR_SURFACE:I"""),
            ("""    const/16 v2, 0x4f

    const/16 v3, 0x31

    const/16 v4, 0xb4

    const/16 v5, 0x1f

    invoke-static {v4, v5, v2, v3}, Landroid/graphics/Color;->argb(IIII)I""",
             """    sget v4, Lcom/godot/game/ExtraSettingsUi;->COLOR_PRIMARY_CONTAINER:I"""),
            ("""    const/16 v2, 0xd3

    const/16 v3, 0xb7

    const/16 v4, 0x78

    const/16 v5, 0xa6

    invoke-static {v4, v5, v2, v3}, Landroid/graphics/Color;->argb(IIII)I""",
             """    const/16 v4, 0x78

    const/16 v5, 0x60

    invoke-static {v4, v5}, Lcom/godot/game/TabletThemeManager;->primaryTint(II)I"""),
            ("""    const/16 v0, 0x62

    const/16 v1, 0x70

    const/16 v2, 0x5a

    invoke-static {v2, v0, v1}, Landroid/graphics/Color;->rgb(III)I

    move-result v0""",
             """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->cardBorderColor()I

    move-result v0"""),
            ("""    if-eqz p3, :cond_3

    const/16 v2, 0x32

    const/16 v3, 0x27

    const/16 v4, 0x1e

    goto :goto_2

    :cond_3
    const/16 v2, 0x1c

    const/16 v3, 0x24

    const/16 v4, 0x18

    :goto_2
    invoke-static {v4, v2, v3}, Landroid/graphics/Color;->rgb(III)I

    move-result v2""",
             """    if-eqz p3, :cond_3

    invoke-static {}, Lcom/godot/game/TabletThemeManager;->selectedRowFill()I

    move-result v2

    goto :goto_2

    :cond_3
    sget v2, Lcom/godot/game/ExtraSettingsUi;->COLOR_SURFACE:I

    :goto_2"""),
        ],
        'SteamAccountActivity theme colors',
    )
    with open(sa_p, 'r', encoding='utf-8') as f:
        sa_c = f.read()
    # Fix top bar argb replacement register (v5 -> v3 is used by setBackgroundColor? double check below)
    if 'invoke-virtual {v0, v3}, Landroid/widget/LinearLayout;->setBackgroundColor(I)V' in sa_c and 'sget v5, Lcom/godot/game/ExtraSettingsUi;->COLOR_SURFACE:I' in sa_c:
        sa_c = sa_c.replace(
            '    sget v5, Lcom/godot/game/ExtraSettingsUi;->COLOR_SURFACE:I\n\n    move-result v3',
            '    sget v3, Lcom/godot/game/ExtraSettingsUi;->COLOR_SURFACE:I',
        )
    if 'sget v4, Lcom/godot/game/ExtraSettingsUi;->COLOR_PRIMARY_CONTAINER:I\n\n    move-result v2' in sa_c:
        sa_c = sa_c.replace(
            '    sget v4, Lcom/godot/game/ExtraSettingsUi;->COLOR_PRIMARY_CONTAINER:I\n\n    move-result v2',
            '    sget v2, Lcom/godot/game/ExtraSettingsUi;->COLOR_PRIMARY_CONTAINER:I',
        )
    if 'invoke-static {v4, v5}, Lcom/godot/game/TabletThemeManager;->primaryTint(II)I\n\n    move-result v2' in sa_c:
        pass  # valid! move-result v2 directly consumes primaryTint return
    if '    sget v7, Lcom/godot/game/ExtraSettingsUi;->COLOR_SURFACE_CONTAINER:I\n\n    move-result v7' in sa_c:
        sa_c = sa_c.replace(
            '    sget v7, Lcom/godot/game/ExtraSettingsUi;->COLOR_SURFACE_CONTAINER:I\n\n    move-result v7',
            '    sget v7, Lcom/godot/game/ExtraSettingsUi;->COLOR_SURFACE_CONTAINER:I',
        )
    if '    invoke-static {}, Lcom/godot/game/TabletThemeManager;->heroCardFill()I\n\n    move-result v3' in sa_c:
        pass  # valid!
    if '.method protected onResume()V' not in sa_c:
        sa_c += """
.method protected onResume()V
    .locals 0

    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V

    invoke-static {p0}, Lcom/godot/game/TabletThemeManager;->ensureThemeCurrent(Landroid/app/Activity;)Z

    return-void
.end method
"""
    with open(sa_p, 'w', encoding='utf-8') as f:
        f.write(sa_c)

    # 11g. Secondary tool Activities -> integrate TabletThemeManager.apply(this) + ensureThemeCurrent(this)
    sec_files = [
        os.path.join(classes11, 'NexusModsStoreActivity.smali'),
        os.path.join(classes11, 'WorkshopImageViewerActivity.smali'),
        os.path.join(classes11, 'LogFileViewerActivity.smali'),
        os.path.join(classes11, 'FileBrowserActivity.smali'),
        os.path.join(classes11, 'TextEditorActivity.smali'),
        os.path.join(classes11, 'GodotLaunchRetryActivity.smali'),
        os.path.join(classes11, 'loganalysis', 'LogAnalysisActivity.smali'),
    ]
    for sf in sec_files:
        if not os.path.exists(sf):
            continue
        with open(sf, 'r', encoding='utf-8') as f:
            sc = f.read()
        if 'TabletThemeManager;->apply(Landroid/app/Activity;)V' not in sc:
            sc_new = sc.replace(
                '    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onCreate(Landroid/os/Bundle;)V',
                '    invoke-static {p0}, Lcom/godot/game/TabletThemeManager;->apply(Landroid/app/Activity;)V\n\n    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onCreate(Landroid/os/Bundle;)V',
                1,
            )
            if sc_new != sc:
                sc = sc_new
        if 'TabletThemeManager;->ensureThemeCurrent(Landroid/app/Activity;)Z' not in sc:
            if '.method protected onResume()V' in sc:
                sc = sc.replace(
                    '    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V',
                    '    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V\n\n    invoke-static {p0}, Lcom/godot/game/TabletThemeManager;->ensureThemeCurrent(Landroid/app/Activity;)Z',
                    1,
                )
            else:
                sc += """
.method protected onResume()V
    .locals 0

    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V

    invoke-static {p0}, Lcom/godot/game/TabletThemeManager;->ensureThemeCurrent(Landroid/app/Activity;)Z

    return-void
.end method
"""
        with open(sf, 'w', encoding='utf-8') as f:
            f.write(sc)
    # Fix FileBrowserActivity.smali hardcoded #81D99A
    _replace_all(
        os.path.join(classes11, 'FileBrowserActivity.smali'),
        [
            ("""    const/16 v1, 0xd9

    const/16 v2, 0x9a

    const/16 v3, 0x81

    invoke-static {v3, v1, v2}, Landroid/graphics/Color;->rgb(III)I

    move-result v1""",
             """    sget v1, Lcom/godot/game/ExtraSettingsUi;->COLOR_PRIMARY:I"""),
        ],
        'FileBrowserActivity green accent',
    )

    # 11h. Skip redundant startup compat-pack background scan when recreating for theme switch
    with open(gsa_p, 'r', encoding='utf-8') as f:
        gsa_c = f.read()
    old_compat_call = """    const/4 v0, 0x0

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->installBundledCompatPacksInBackground(Z)V"""
    new_compat_call = """    invoke-static {}, Lcom/godot/game/TabletThemeManager;->isThemeRecreating()Z

    move-result v0

    if-nez v0, :cond_skip_compat_recreate

    const/4 v0, 0x0

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->installBundledCompatPacksInBackground(Z)V

    :cond_skip_compat_recreate"""
    if 'cond_skip_compat_recreate' not in gsa_c and old_compat_call in gsa_c:
        gsa_c = replace_once(gsa_c, old_compat_call, new_compat_call, 'GameSettingsActivity skip compat scan on theme recreate')
        with open(gsa_p, 'w', encoding='utf-8') as f:
            f.write(gsa_c)

    # 12a. Round-3: ExtraSettingsUi.showInfoDialog -> lightweight bottom Toast
    with open(esu_p, 'r', encoding='utf-8') as f:
        esu_c = f.read()
    old_info = """.method public static showInfoDialog(Landroid/content/Context;II)V
    .locals 3
    .param p0, "context"    # Landroid/content/Context;
    .param p1, "titleRes"    # I
    .param p2, "messageRes"    # I

    .line 511
    new-instance v0, Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;

    invoke-direct {v0, p0}, Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;-><init>(Landroid/content/Context;)V

    .line 512
    invoke-virtual {v0, p1}, Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;->setTitle(I)Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;

    move-result-object v0

    .line 513
    invoke-virtual {v0, p2}, Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;->setMessage(I)Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;

    move-result-object v0

    .line 514
    const v1, 0x104000a

    const/4 v2, 0x0

    invoke-virtual {v0, v1, v2}, Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;->setPositiveButton(ILandroid/content/DialogInterface$OnClickListener;)Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;

    move-result-object v0

    .line 515
    invoke-virtual {v0}, Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;->show()Landroidx/appcompat/app/AlertDialog;

    .line 516
    return-void
.end method"""
    new_info = """.method public static showInfoDialog(Landroid/content/Context;II)V
    .locals 2
    .param p0, "context"    # Landroid/content/Context;
    .param p1, "titleRes"    # I
    .param p2, "messageRes"    # I

    if-nez p0, :cond_info_ok

    return-void

    :cond_info_ok
    :try_start_info
    invoke-virtual {p0, p2}, Landroid/content/Context;->getString(I)Ljava/lang/String;

    move-result-object v0

    const/4 v1, 0x1

    invoke-static {p0, v0, v1}, Landroid/widget/Toast;->makeText(Landroid/content/Context;Ljava/lang/CharSequence;I)Landroid/widget/Toast;

    move-result-object v0

    invoke-virtual {v0}, Landroid/widget/Toast;->show()V
    :try_end_info
    .catch Ljava/lang/Throwable; {:try_start_info .. :try_end_info} :catch_info

    :catch_info
    return-void
.end method"""
    if old_info in esu_c:
        esu_c = replace_once(esu_c, old_info, new_info, 'ExtraSettingsUi.showInfoDialog -> Toast')
        with open(esu_p, 'w', encoding='utf-8') as f:
            f.write(esu_c)

    # 12b. Round-3: SteamWorkshopActivity.buildDrawerHeader -> concise single-line "创意工坊"
    sw_p = os.path.join(classes11, 'SteamWorkshopActivity.smali')
    with open(sw_p, 'r', encoding='utf-8') as f:
        sw_c = f.read()
    old_ws_title = """    sget v4, Lcom/godot/game/R$string;->workshop_title:I

    invoke-virtual {p0, v4}, Lcom/godot/game/SteamWorkshopActivity;->getString(I)Ljava/lang/String;

    move-result-object v4

    sget v5, Lcom/godot/game/ExtraSettingsUi;->COLOR_ON_SURFACE:I

    const/4 v6, 0x1

    const/high16 v8, 0x41880000    # 17.0f

    invoke-static {p0, v4, v8, v5, v6}, Lcom/godot/game/ExtraSettingsUi;->text(Landroid/content/Context;Ljava/lang/String;FII)Landroid/widget/TextView;

    move-result-object v4

    invoke-virtual {v2, v4}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V"""
    new_ws_title = """    const-string v4, "\\u521b\\u610f\\u5de5\\u574a"

    sget v5, Lcom/godot/game/ExtraSettingsUi;->COLOR_ON_SURFACE:I

    const/4 v6, 0x1

    const/high16 v8, 0x41700000    # 15.0f

    invoke-static {p0, v4, v8, v5, v6}, Lcom/godot/game/ExtraSettingsUi;->text(Landroid/content/Context;Ljava/lang/String;FII)Landroid/widget/TextView;

    move-result-object v4

    invoke-virtual {v4, v6}, Landroid/widget/TextView;->setSingleLine(Z)V

    sget-object v5, Landroid/text/TextUtils$TruncateAt;->END:Landroid/text/TextUtils$TruncateAt;

    invoke-virtual {v4, v5}, Landroid/widget/TextView;->setEllipsize(Landroid/text/TextUtils$TruncateAt;)V

    invoke-virtual {v2, v4}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V"""
    if old_ws_title in sw_c:
        sw_c = replace_once(sw_c, old_ws_title, new_ws_title, 'SteamWorkshopActivity drawer header single-line 创意工坊')
        with open(sw_p, 'w', encoding='utf-8') as f:
            f.write(sw_c)

    # 12c. Round-3: SteamAccountActivity.populateSecurityTab -> compact 1-row 3-col buttons + right-aligned 安全说明
    with open(sa_p, 'r', encoding='utf-8') as f:
        sa_c = f.read()
    old_sa_sec = """    invoke-static {v1, v9}, Lcom/godot/game/ExtraSettingsUi;->addCardSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    .line 1151
    return-void"""
    new_sa_sec = """    invoke-static {v1, v9}, Lcom/godot/game/ExtraSettingsUi;->addCardSpacing(Landroid/widget/LinearLayout;Landroid/view/View;)V

    iget-object v2, v0, Lcom/godot/game/SteamAccountActivity;->loginButton:Lcom/google/android/material/button/MaterialButton;

    iget-object v3, v0, Lcom/godot/game/SteamAccountActivity;->verifyLoginButton:Lcom/google/android/material/button/MaterialButton;

    iget-object v4, v0, Lcom/godot/game/SteamAccountActivity;->logoutButton:Lcom/google/android/material/button/MaterialButton;

    invoke-static {v0, v2, v3, v4, v9}, Lcom/godot/game/TabletSteamCloudEnhancer;->compactSecurityActions(Landroid/content/Context;Landroid/view/View;Landroid/view/View;Landroid/view/View;Landroid/view/View;)V

    .line 1151
    return-void"""
    if 'compactSecurityActions' not in sa_c and old_sa_sec in sa_c:
        sa_c = replace_once(sa_c, old_sa_sec, new_sa_sec, 'SteamAccountActivity compact security buttons')
        with open(sa_p, 'w', encoding='utf-8') as f:
            f.write(sa_c)

    # 13. Round-4: Skip ModInstallReadiness full-screen scan gate during theme recreate + attach old-frame crossfade overlay
    with open(gsa_p, 'r', encoding='utf-8') as f:
        gsa_c4 = f.read()
    old_readiness_block = """    new-instance v1, Lcom/godot/game/GameSettingsActivity$$ExternalSyntheticLambda168;

    invoke-direct {v1, v0}, Lcom/godot/game/GameSettingsActivity$$ExternalSyntheticLambda168;-><init>(Lcom/godot/game/ExtraSettingsRepository;)V

    new-instance v0, Lcom/godot/game/GameSettingsActivity$$ExternalSyntheticLambda169;

    invoke-direct {v0, p0, p1}, Lcom/godot/game/GameSettingsActivity$$ExternalSyntheticLambda169;-><init>(Lcom/godot/game/GameSettingsActivity;Landroid/os/Bundle;)V

    invoke-static {p0, v1, v0}, Lcom/godot/game/ModInstallReadiness;->open(Landroidx/appcompat/app/AppCompatActivity;Lcom/godot/game/ModInstallReadiness$Work;Ljava/lang/Runnable;)V"""
    new_readiness_block = """    new-instance v1, Lcom/godot/game/GameSettingsActivity$$ExternalSyntheticLambda168;

    invoke-direct {v1, v0}, Lcom/godot/game/GameSettingsActivity$$ExternalSyntheticLambda168;-><init>(Lcom/godot/game/ExtraSettingsRepository;)V

    new-instance v0, Lcom/godot/game/GameSettingsActivity$$ExternalSyntheticLambda169;

    invoke-direct {v0, p0, p1}, Lcom/godot/game/GameSettingsActivity$$ExternalSyntheticLambda169;-><init>(Lcom/godot/game/GameSettingsActivity;Landroid/os/Bundle;)V

    invoke-static {}, Lcom/godot/game/TabletThemeManager;->shouldSkipModReadinessOnRecreate()Z

    move-result p1

    if-eqz p1, :cond_run_mod_readiness

    invoke-interface {v0}, Ljava/lang/Runnable;->run()V

    goto :goto_after_mod_readiness

    :cond_run_mod_readiness
    invoke-static {p0, v1, v0}, Lcom/godot/game/ModInstallReadiness;->open(Landroidx/appcompat/app/AppCompatActivity;Lcom/godot/game/ModInstallReadiness$Work;Ljava/lang/Runnable;)V

    :goto_after_mod_readiness"""
    changed_gsa4 = False
    if 'shouldSkipModReadinessOnRecreate' not in gsa_c4 and old_readiness_block in gsa_c4:
        gsa_c4 = replace_once(gsa_c4, old_readiness_block, new_readiness_block, 'GameSettingsActivity.onCreate skip ModInstallReadiness on theme recreate')
        changed_gsa4 = True
    old_setcontent = """    .line 278
    :goto_0
    invoke-virtual {p0, v1}, Lcom/godot/game/GameSettingsActivity;->setContentView(Landroid/view/View;)V"""
    new_setcontent = """    .line 278
    :goto_0
    invoke-virtual {p0, v1}, Lcom/godot/game/GameSettingsActivity;->setContentView(Landroid/view/View;)V

    invoke-static {p0}, Lcom/godot/game/TabletThemeManager;->attachCrossfadeOverlay(Landroid/app/Activity;)V"""
    if 'attachCrossfadeOverlay' not in gsa_c4 and old_setcontent in gsa_c4:
        gsa_c4 = replace_once(gsa_c4, old_setcontent, new_setcontent, 'GameSettingsActivity.showMainShell attachCrossfadeOverlay')
        changed_gsa4 = True
    if changed_gsa4:
        with open(gsa_p, 'w', encoding='utf-8') as f:
            f.write(gsa_c4)

    print("v1.5.0 polish features patched successfully.")


def patch_v152_polish(classes11):
    print("\n=== 14. v1.5.2 polish (status bar, drawer caption, page bg, about header) ===")

    # 14a. GameSettingsActivity: enableEdgeToEdge 之后重新声明系统栏明暗，修复浅色主题状态栏图标不可见
    gsa_path = os.path.join(classes11, 'GameSettingsActivity.smali')
    with open(gsa_path, 'r', encoding='utf-8') as f:
        gsa = f.read()
    if 'TabletThemeManager;->refreshSystemBars' not in gsa:
        anchor_edge = """    .line 130
    invoke-static {p0}, Lcom/godot/game/SystemBarInsetsHelper;->enableEdgeToEdge(Landroid/app/Activity;)V"""
        new_edge = """    .line 130
    invoke-static {p0}, Lcom/godot/game/SystemBarInsetsHelper;->enableEdgeToEdge(Landroid/app/Activity;)V

    invoke-static {p0}, Lcom/godot/game/TabletThemeManager;->refreshSystemBars(Landroid/app/Activity;)V"""
        gsa = replace_once(gsa, anchor_edge, new_edge, 'GameSettingsActivity refreshSystemBars')

    # 14b. openTab: 切页前先把 contentFrame 背景刷成当前主题底色，消除浅色主题切页白闪
    if 'tablet_open_tab_bg' not in gsa:
        old_tab = """    :cond_8
    :goto_0
    iget-object v1, p0, Lcom/godot/game/GameSettingsActivity;->contentFrame:Landroid/widget/FrameLayout;

    invoke-virtual {v1}, Landroid/widget/FrameLayout;->removeAllViews()V"""
        new_tab = """    :cond_8
    :goto_0
    # tablet_open_tab_bg
    iget-object v1, p0, Lcom/godot/game/GameSettingsActivity;->contentFrame:Landroid/widget/FrameLayout;

    sget v2, Lcom/godot/game/ExtraSettingsUi;->COLOR_BACKGROUND:I

    invoke-virtual {v1, v2}, Landroid/widget/FrameLayout;->setBackgroundColor(I)V

    invoke-virtual {v1}, Landroid/widget/FrameLayout;->removeAllViews()V"""
        gsa = replace_once(gsa, old_tab, new_tab, 'GameSettingsActivity.openTab contentFrame background')

    # 14c. 主题原位切换需要访问私有 contentFrame，补一个 public bridge
    if 'tabletContentFrame' not in gsa:
        bridge = """.method public tabletRebuildCurrentPage()V
    .locals 2

    iget v0, p0, Lcom/godot/game/GameSettingsActivity;->currentTabId:I

    const/4 v1, 0x0

    iput-object v1, p0, Lcom/godot/game/GameSettingsActivity;->homePage:Lcom/godot/game/GamePage;

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->openTab(I)V

    return-void
.end method

.method public tabletContentFrame()Landroid/widget/FrameLayout;
    .locals 1

    iget-object v0, p0, Lcom/godot/game/GameSettingsActivity;->contentFrame:Landroid/widget/FrameLayout;

    return-object v0
.end method

.method public refreshCurrentScreen()V"""
        gsa = replace_once(gsa, '.method public refreshCurrentScreen()V', bridge, 'GameSettingsActivity tabletContentFrame bridge')

    # 14c-2. onResume 兜底：跨 Activity 返回时若主题签名变化则重建（与工坊页一致）
    if 'ensureThemeCurrent' not in gsa:
        anchor_resume = """    .line 176
    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V"""
        new_resume = """    .line 176
    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V

    invoke-static {p0}, Lcom/godot/game/TabletThemeManager;->ensureThemeCurrent(Landroid/app/Activity;)Z

    move-result v0

    if-eqz v0, :cond_v152_theme_ok

    return-void

    :cond_v152_theme_ok"""
        gsa = replace_once(gsa, anchor_resume, new_resume, 'GameSettingsActivity onResume ensureThemeCurrent')
    with open(gsa_path, 'w', encoding='utf-8') as f:
        f.write(gsa)
    print("GameSettingsActivity v1.5.2 hooks patched.")

    # 14d. SteamWorkshopActivity: 同样修复状态栏 + 侧栏账号副标题单行省略
    sw_path = os.path.join(classes11, 'SteamWorkshopActivity.smali')
    with open(sw_path, 'r', encoding='utf-8') as f:
        sw = f.read()
    if 'TabletThemeManager;->refreshSystemBars' not in sw:
        anchor_edge_ws = """    .line 194
    invoke-static {p0}, Lcom/godot/game/SystemBarInsetsHelper;->enableEdgeToEdge(Landroid/app/Activity;)V"""
        new_edge_ws = """    .line 194
    invoke-static {p0}, Lcom/godot/game/SystemBarInsetsHelper;->enableEdgeToEdge(Landroid/app/Activity;)V

    invoke-static {p0}, Lcom/godot/game/TabletThemeManager;->refreshSystemBars(Landroid/app/Activity;)V"""
        sw = replace_once(sw, anchor_edge_ws, new_edge_ws, 'SteamWorkshopActivity refreshSystemBars')

    if 'steamStatusText_single_line' not in sw:
        old_caption = """    iput-object v4, p0, Lcom/godot/game/SteamWorkshopActivity;->steamStatusText:Landroid/widget/TextView;"""
        new_caption = """    iput-object v4, p0, Lcom/godot/game/SteamWorkshopActivity;->steamStatusText:Landroid/widget/TextView;

    # steamStatusText_single_line：昵称 · SteamID 单行省略，避免侧栏三行折行
    invoke-virtual {v4, v6}, Landroid/widget/TextView;->setSingleLine(Z)V

    invoke-virtual {v4, v6}, Landroid/widget/TextView;->setMaxLines(I)V

    sget-object v5, Landroid/text/TextUtils$TruncateAt;->END:Landroid/text/TextUtils$TruncateAt;

    invoke-virtual {v4, v5}, Landroid/widget/TextView;->setEllipsize(Landroid/text/TextUtils$TruncateAt;)V

    const/high16 v5, 0x41200000    # 10.0f

    invoke-virtual {v4, v5}, Landroid/widget/TextView;->setTextSize(F)V"""
        sw = replace_once(sw, old_caption, new_caption, 'SteamWorkshopActivity steamStatusText single line')
    with open(sw_path, 'w', encoding='utf-8') as f:
        f.write(sw)
    print("SteamWorkshopActivity v1.5.2 hooks patched.")

    # 14e. AboutPage: 标题改成「‹ 更多 + 标题」顶部行，与设置页一致
    ap_path = os.path.join(classes11, 'AboutPage.smali')
    with open(ap_path, 'r', encoding='utf-8') as f:
        ap = f.read()
    if 'wrapTitleWithBackHeader' not in ap:
        old_title = """    invoke-static {v1, v3}, Lcom/godot/game/ExtraSettingsUi;->title(Landroid/content/Context;I)Landroid/widget/TextView;

    move-result-object v1

    invoke-virtual {v2, v1}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V"""
        new_title = """    invoke-static {v1, v3}, Lcom/godot/game/ExtraSettingsUi;->title(Landroid/content/Context;I)Landroid/widget/TextView;

    move-result-object v1

    invoke-virtual {v2, v1}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V

    invoke-static {v2, v1}, Lcom/godot/game/TabletAboutPageLayout;->wrapTitleWithBackHeader(Landroid/widget/LinearLayout;Landroid/view/View;)V"""
        ap = replace_once(ap, old_title, new_title, 'AboutPage title back header')
    with open(ap_path, 'w', encoding='utf-8') as f:
        f.write(ap)
    print("AboutPage v1.5.2 title header patched.")


def patch_v152_workshop_exit(classes11):
    """必须在 patch_workshop_downloads_refactor 之后调用（tabletOpenModsPage 由该步骤注入）。"""
    print("\n=== 14f. v1.5.2 workshop -> mods delayed exit ===")
    sw_path = os.path.join(classes11, 'SteamWorkshopActivity.smali')
    with open(sw_path, 'r', encoding='utf-8') as f:
        sw = f.read()
    if 'TabletWorkshopExitHelper' in sw:
        print("Already patched.")
        return
    old_mods_page = """    invoke-static {}, Lcom/godot/game/TabletRailDownloadWidget;->requestOpenModsOnResume()V

    invoke-virtual {p0}, Lcom/godot/game/SteamWorkshopActivity;->finish()V

    return-void
.end method"""
    new_mods_page = """    invoke-static {}, Lcom/godot/game/TabletRailDownloadWidget;->requestOpenModsOnResume()V

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopExitHelper;->bringLauncherAndFinish(Lcom/godot/game/SteamWorkshopActivity;)V

    return-void
.end method"""
    sw = replace_once(sw, old_mods_page, new_mods_page, 'SteamWorkshopActivity tabletOpenModsPage delayed finish')
    with open(sw_path, 'w', encoding='utf-8') as f:
        f.write(sw)
    print("Workshop delayed exit patched.")


def patch_v153_workshop_smooth(classes11):
    """根治从工坊切到模组时卡片短暂变成转圈 ProgressBar 与 onPause 阻塞问题。"""
    print("\n=== 15. v1.5.3 smooth workshop -> mods (no pause spinner, zero rebind) ===")
    sw_path = os.path.join(classes11, 'SteamWorkshopActivity.smali')
    with open(sw_path, 'r', encoding='utf-8') as f:
        sw = f.read()

    # 15a. onPause(): 离页切到模组等模块时跳过 invalidateLocalSession()（保留 libraryReady）；
    #      且永不在 onPause() 中调用 refreshLocalControls()（避免重绘已离开界面的卡片成转圈圈）。
    old_pause_tail = """    .line 234
    :cond_2
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->invalidateLocalSession()V

    .line 235
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->invalidateSteamStatus()V

    .line 236
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->refreshLocalControls()V"""
    new_pause_tail = """    .line 234
    :cond_2
    invoke-virtual {p0}, Lcom/godot/game/SteamWorkshopActivity;->isFinishing()Z

    move-result v0

    if-eqz v0, :cond_v153_skip_invalidate

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->invalidateLocalSession()V

    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->invalidateSteamStatus()V

    :cond_v153_skip_invalidate"""
    if 'cond_v153_skip_invalidate' not in sw:
        sw = replace_once(sw, old_pause_tail, new_pause_tail, 'SteamWorkshopActivity.onPause skip spinner rebind')

    # 15b. buildDownloadControl(): 若正处于离页切换中且 libraryReady 暂为 false，返回透明占位而非转圈 ProgressBar
    old_ctrl_loading = """    if-nez v0, :cond_0

    .line 1622
    new-instance v0, Landroid/widget/ProgressBar;"""
    new_ctrl_loading = """    if-nez v0, :cond_0

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->isLeavingForNav(Lcom/godot/game/SteamWorkshopActivity;)Z

    move-result v0

    if-eqz v0, :cond_v153_show_spinner

    new-instance v0, Landroid/view/View;

    invoke-direct {v0, p0}, Landroid/view/View;-><init>(Landroid/content/Context;)V

    new-instance v2, Landroid/widget/LinearLayout$LayoutParams;

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v3

    invoke-static {p0, v1}, Lcom/godot/game/ExtraSettingsUi;->dp(Landroid/content/Context;F)I

    move-result v1

    invoke-direct {v2, v3, v1}, Landroid/widget/LinearLayout$LayoutParams;-><init>(II)V

    invoke-virtual {v0, v2}, Landroid/view/View;->setLayoutParams(Landroid/view/ViewGroup$LayoutParams;)V

    return-object v0

    :cond_v153_show_spinner
    .line 1622
    new-instance v0, Landroid/widget/ProgressBar;"""
    if 'cond_v153_show_spinner' not in sw:
        sw = replace_once(sw, old_ctrl_loading, new_ctrl_loading, 'SteamWorkshopActivity.buildDownloadControl guard leaving spinner')

    with open(sw_path, 'w', encoding='utf-8') as f:
        f.write(sw)
    print("v1.5.3 smooth workshop -> mods patched.")


def patch_v154_features(classes11):
    """v1.5.4: #2 首页状态卡去闪烁缓存、#5 设置页 Tab 视图保活缓存、#6 补给站默认开启、#7 工坊账号只显示账号名、#8 补给站开关实时联动与大白话文案。"""
    print("\n=== 16. v1.5.4 polish (status cache, settings tab cache, supply station UX, account name) ===")

    # --- #2 GamePage.smali: 按 profileId 缓存 mods/saves 文本，重建/切换配置时不闪「加载中…」 ---
    gp_path = os.path.join(classes11, 'GamePage.smali')
    with open(gp_path, 'r', encoding='utf-8') as f:
        gp = f.read()

    old_show_loading = """.method private showProfileLoading()V
    .locals 2

    .line 184
    const/4 v0, 0x0

    sget v1, Lcom/godot/game/R$string;->game_hero_checking:I

    invoke-direct {p0, v0, v1}, Lcom/godot/game/GamePage;->bindHero(Lcom/godot/game/GamePage$HeroState;I)V

    .line 185
    iget-object v0, p0, Lcom/godot/game/GamePage;->modsCard:Lcom/godot/game/GamePage$StatusCardView;

    invoke-static {v0}, Lcom/godot/game/GamePage$StatusCardView;->-$$Nest$fgetvalue(Lcom/godot/game/GamePage$StatusCardView;)Landroid/widget/TextView;

    move-result-object v0

    sget v1, Lcom/godot/game/R$string;->game_dashboard_loading:I

    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(I)V

    .line 186
    iget-object v0, p0, Lcom/godot/game/GamePage;->savesCard:Lcom/godot/game/GamePage$StatusCardView;

    invoke-static {v0}, Lcom/godot/game/GamePage$StatusCardView;->-$$Nest$fgetvalue(Lcom/godot/game/GamePage$StatusCardView;)Landroid/widget/TextView;

    move-result-object v0

    sget v1, Lcom/godot/game/R$string;->game_dashboard_loading:I

    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(I)V

    .line 187
    iget-object v0, p0, Lcom/godot/game/GamePage;->savesCard:Lcom/godot/game/GamePage$StatusCardView;

    invoke-static {v0}, Lcom/godot/game/GamePage$StatusCardView;->-$$Nest$fgetsubtitle(Lcom/godot/game/GamePage$StatusCardView;)Landroid/widget/TextView;

    move-result-object v0

    const-string v1, ""

    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V

    .line 188
    return-void
.end method"""
    new_show_loading = """.method private showProfileLoading()V
    .locals 4

    .line 184
    const/4 v0, 0x0

    sget v1, Lcom/godot/game/R$string;->game_hero_checking:I

    invoke-direct {p0, v0, v1}, Lcom/godot/game/GamePage;->bindHero(Lcom/godot/game/GamePage$HeroState;I)V

    iget-object v0, p0, Lcom/godot/game/GamePage;->profileId:Ljava/lang/String;

    iget-object v1, p0, Lcom/godot/game/GamePage;->modsCard:Lcom/godot/game/GamePage$StatusCardView;

    invoke-static {v1}, Lcom/godot/game/GamePage$StatusCardView;->-$$Nest$fgetvalue(Lcom/godot/game/GamePage$StatusCardView;)Landroid/widget/TextView;

    move-result-object v1

    iget-object v2, p0, Lcom/godot/game/GamePage;->savesCard:Lcom/godot/game/GamePage$StatusCardView;

    invoke-static {v2}, Lcom/godot/game/GamePage$StatusCardView;->-$$Nest$fgetvalue(Lcom/godot/game/GamePage$StatusCardView;)Landroid/widget/TextView;

    move-result-object v2

    iget-object v3, p0, Lcom/godot/game/GamePage;->savesCard:Lcom/godot/game/GamePage$StatusCardView;

    invoke-static {v3}, Lcom/godot/game/GamePage$StatusCardView;->-$$Nest$fgetsubtitle(Lcom/godot/game/GamePage$StatusCardView;)Landroid/widget/TextView;

    move-result-object v3

    invoke-static {v0, v1, v2, v3}, Lcom/godot/game/TabletGamePageLayout;->applyCachedStatusIfPresent(Ljava/lang/String;Landroid/widget/TextView;Landroid/widget/TextView;Landroid/widget/TextView;)Z

    move-result v0

    if-eqz v0, :cond_v154_loading

    return-void

    :cond_v154_loading
    .line 185
    iget-object v0, p0, Lcom/godot/game/GamePage;->modsCard:Lcom/godot/game/GamePage$StatusCardView;

    invoke-static {v0}, Lcom/godot/game/GamePage$StatusCardView;->-$$Nest$fgetvalue(Lcom/godot/game/GamePage$StatusCardView;)Landroid/widget/TextView;

    move-result-object v0

    sget v1, Lcom/godot/game/R$string;->game_dashboard_loading:I

    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(I)V

    .line 186
    iget-object v0, p0, Lcom/godot/game/GamePage;->savesCard:Lcom/godot/game/GamePage$StatusCardView;

    invoke-static {v0}, Lcom/godot/game/GamePage$StatusCardView;->-$$Nest$fgetvalue(Lcom/godot/game/GamePage$StatusCardView;)Landroid/widget/TextView;

    move-result-object v0

    sget v1, Lcom/godot/game/R$string;->game_dashboard_loading:I

    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(I)V

    .line 187
    iget-object v0, p0, Lcom/godot/game/GamePage;->savesCard:Lcom/godot/game/GamePage$StatusCardView;

    invoke-static {v0}, Lcom/godot/game/GamePage$StatusCardView;->-$$Nest$fgetsubtitle(Lcom/godot/game/GamePage$StatusCardView;)Landroid/widget/TextView;

    move-result-object v0

    const-string v1, ""

    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V

    .line 188
    return-void
.end method"""
    if 'applyCachedStatusIfPresent' not in gp:
        gp = replace_once(gp, old_show_loading, new_show_loading, 'GamePage.showProfileLoading cache hit guard')

    old_mods_bind = """    sget v1, Lcom/godot/game/R$string;->unknown:I

    invoke-virtual {p1, v1}, Landroid/content/Context;->getString(I)Ljava/lang/String;

    move-result-object v1

    :goto_0
    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V

    return-void
.end method"""
    new_mods_bind = """    sget v1, Lcom/godot/game/R$string;->unknown:I

    invoke-virtual {p1, v1}, Landroid/content/Context;->getString(I)Ljava/lang/String;

    move-result-object v1

    :goto_0
    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V

    iget-object v0, p0, Lcom/godot/game/GamePage;->profileId:Ljava/lang/String;

    invoke-static {v0, v1}, Lcom/godot/game/TabletGamePageLayout;->cacheModsValue(Ljava/lang/String;Ljava/lang/CharSequence;)V

    return-void
.end method"""
    if 'cacheModsValue' not in gp:
        gp = replace_once(gp, old_mods_bind, new_mods_bind, 'GamePage.lambda$new$4 cache mods value')

    old_saves_bind = """    :goto_1
    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V

    .line 484
    return-void
.end method"""
    new_saves_bind = """    :goto_1
    invoke-virtual {v0, v1}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V

    iget-object v0, p0, Lcom/godot/game/GamePage;->profileId:Ljava/lang/String;

    iget-object v2, p0, Lcom/godot/game/GamePage;->savesCard:Lcom/godot/game/GamePage$StatusCardView;

    invoke-static {v2}, Lcom/godot/game/GamePage$StatusCardView;->-$$Nest$fgetvalue(Lcom/godot/game/GamePage$StatusCardView;)Landroid/widget/TextView;

    move-result-object v2

    invoke-virtual {v2}, Landroid/widget/TextView;->getText()Ljava/lang/CharSequence;

    move-result-object v2

    invoke-static {v0, v2, v1}, Lcom/godot/game/TabletGamePageLayout;->cacheSavesValue(Ljava/lang/String;Ljava/lang/CharSequence;Ljava/lang/CharSequence;)V

    .line 484
    return-void
.end method"""
    if 'cacheSavesValue' not in gp:
        gp = replace_once(gp, old_saves_bind, new_saves_bind, 'GamePage.bindSaveStatus cache saves value')

    with open(gp_path, 'w', encoding='utf-8') as f:
        f.write(gp)

    # --- #5 SettingsPage.smali: 4 个 Tab 视图保活缓存（VISIBLE/GONE，0ms 瞬切） ---
    sp_path = os.path.join(classes11, 'SettingsPage.smali')
    with open(sp_path, 'r', encoding='utf-8') as f:
        sp = f.read()

    old_seg = """    sput-object p1, Lcom/godot/game/SettingsPage;->lastSelectedSegment:Lcom/godot/game/SettingsPage$SettingsSegment;

    .line 231
    invoke-virtual {p2}, Landroid/widget/LinearLayout;->removeAllViews()V"""
    new_seg = """    sput-object p1, Lcom/godot/game/SettingsPage;->lastSelectedSegment:Lcom/godot/game/SettingsPage$SettingsSegment;

    .line 231
    invoke-static {p2, p1}, Lcom/godot/game/TabletSettingsPageLayout;->showCachedSegment(Landroid/widget/LinearLayout;Ljava/lang/Object;)Z

    move-result v0

    if-eqz v0, :cond_v154_build_seg

    return-void

    :cond_v154_build_seg
    invoke-static {p2, p1}, Lcom/godot/game/TabletSettingsPageLayout;->beginSegmentBuild(Landroid/widget/LinearLayout;Ljava/lang/Object;)Landroid/widget/LinearLayout;

    move-result-object p2"""
    if 'showCachedSegment' not in sp:
        sp = replace_once(sp, old_seg, new_seg, 'SettingsPage.showSettingsSegment tab cache')

    with open(sp_path, 'w', encoding='utf-8') as f:
        f.write(sp)

    # --- #6 SteamWorkshopPreferences.smali: 补给站默认开启（免登录开箱即用） ---
    pref_path = os.path.join(classes11, 'SteamWorkshopPreferences.smali')
    with open(pref_path, 'r', encoding='utf-8') as f:
        pref = f.read()
    old_pref = """    const-string v1, "supply_station_enabled"

    const/4 v2, 0x0"""
    new_pref = """    const-string v1, "supply_station_enabled"

    const/4 v2, 0x1"""
    if old_pref in pref:
        pref = replace_once(pref, old_pref, new_pref, 'SteamWorkshopPreferences.isSupplyStationEnabled default true')
        with open(pref_path, 'w', encoding='utf-8') as f:
            f.write(pref)

    # --- #7 工坊侧栏账号名只显示账号名（去掉 · 7656119...） + #8 设置开关回调同步侧栏/下载管理页 ---
    sw_path = os.path.join(classes11, 'SteamWorkshopActivity.smali')
    with open(sw_path, 'r', encoding='utf-8') as f:
        sw = f.read()

    old_drawer_acc = """    .line 725
    sget v3, Lcom/godot/game/R$string;->workshop_steam_logged_in_drawer:I

    iget-object v4, p0, Lcom/godot/game/SteamWorkshopActivity;->steamStatus:Lcom/godot/game/steam/auth/SteamAuthStore$AuthSnapshot;

    iget-object v4, v4, Lcom/godot/game/steam/auth/SteamAuthStore$AuthSnapshot;->accountName:Ljava/lang/String;

    iget-object v5, p0, Lcom/godot/game/SteamWorkshopActivity;->steamStatus:Lcom/godot/game/steam/auth/SteamAuthStore$AuthSnapshot;

    iget-object v5, v5, Lcom/godot/game/steam/auth/SteamAuthStore$AuthSnapshot;->steamId64:Ljava/lang/String;

    invoke-direct {p0, v5}, Lcom/godot/game/SteamWorkshopActivity;->emptyToDash(Ljava/lang/String;)Ljava/lang/String;

    move-result-object v5

    filled-new-array {v4, v5}, [Ljava/lang/Object;

    move-result-object v4

    invoke-virtual {p0, v3, v4}, Lcom/godot/game/SteamWorkshopActivity;->getString(I[Ljava/lang/Object;)Ljava/lang/String;

    move-result-object v3"""
    new_drawer_acc = """    .line 725
    iget-object v3, p0, Lcom/godot/game/SteamWorkshopActivity;->steamStatus:Lcom/godot/game/steam/auth/SteamAuthStore$AuthSnapshot;

    iget-object v3, v3, Lcom/godot/game/steam/auth/SteamAuthStore$AuthSnapshot;->accountName:Ljava/lang/String;

    if-eqz v3, :cond_v154_fb_id

    invoke-virtual {v3}, Ljava/lang/String;->trim()Ljava/lang/String;

    move-result-object v4

    invoke-virtual {v4}, Ljava/lang/String;->isEmpty()Z

    move-result v4

    if-eqz v4, :cond_v154_acc_ok

    :cond_v154_fb_id
    iget-object v3, p0, Lcom/godot/game/SteamWorkshopActivity;->steamStatus:Lcom/godot/game/steam/auth/SteamAuthStore$AuthSnapshot;

    iget-object v3, v3, Lcom/godot/game/steam/auth/SteamAuthStore$AuthSnapshot;->steamId64:Ljava/lang/String;

    invoke-direct {p0, v3}, Lcom/godot/game/SteamWorkshopActivity;->emptyToDash(Ljava/lang/String;)Ljava/lang/String;

    move-result-object v3

    :cond_v154_acc_ok"""
    if 'cond_v154_acc_ok' not in sw:
        sw = replace_once(sw, old_drawer_acc, new_drawer_acc, 'SteamWorkshopActivity drawer accountName only')

    old_sw_cb = """    invoke-static {p0, p1}, Lcom/godot/game/SteamWorkshopPreferences;->setSupplyStationEnabled(Landroid/content/Context;Z)V

    .line 2297
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->showSettings()V"""
    new_sw_cb = """    invoke-static {p0, p1}, Lcom/godot/game/SteamWorkshopPreferences;->setSupplyStationEnabled(Landroid/content/Context;Z)V

    invoke-static {p0}, Lcom/godot/game/TabletWorkshopWorkspaceLayout;->syncSupplyStationUi(Landroid/content/Context;)V

    .line 2297
    invoke-direct {p0}, Lcom/godot/game/SteamWorkshopActivity;->showSettings()V"""
    if 'syncSupplyStationUi' not in sw:
        sw = replace_once(sw, old_sw_cb, new_sw_cb, 'SteamWorkshopActivity sync supply station toggle')

    with open(sw_path, 'w', encoding='utf-8') as f:
        f.write(sw)

    # --- #8 更新中英文补给站文案（大白话，去掉过期的「默认关闭」字样） ---
    zh_path = os.path.join(TARGET_BASE, 'res', 'values-zh', 'strings.xml')
    if os.path.isfile(zh_path):
        with open(zh_path, 'r', encoding='utf-8') as f:
            zh = f.read()
        zh_updates = {
            'workshop_supply_station': '免登录下载（尖塔补给站）',
            'workshop_supply_station_hint': '无需登录 Steam 即可直接下载创意工坊 MOD；部分未收录条目可切回 Steam',
            'workshop_supply_station_about': '关于免登录下载（尖塔补给站）',
            'workshop_supply_station_about_body': '1. 无需登录 Steam，不收集账号、密码或令牌。\\n2. 通过第三方补给站（apricityx）索引 + Steam CDN 加速下载，连接更稳定。\\n3. 并非所有 MOD 都已收录；若下载失败，会自动尝试切换 Steam 通道重试。\\n\\n提示：可在工坊左侧栏底部、下载管理页顶栏或工坊设置中随时开关。',
            'workshop_supply_station_auth_hint': '未登录 Steam 也能直接下载：工坊左侧栏底部的「免登录下载」已默认开启。',
            'workshop_supply_station_disabled_update': '该 MOD 最初来自补给站。开启「免登录下载」可直接更新，也可改走 Steam 通道尝试。',
        }
        for k, v in zh_updates.items():
            zh = re.sub(
                rf'(<string name="{re.escape(k)}">).*?(</string>)',
                rf'\g<1>{v}\g<2>',
                zh,
                count=1,
                flags=re.DOTALL,
            )
        with open(zh_path, 'w', encoding='utf-8') as f:
            f.write(zh)

    en_path = os.path.join(TARGET_BASE, 'res', 'values', 'strings.xml')
    if os.path.isfile(en_path):
        with open(en_path, 'r', encoding='utf-8') as f:
            en = f.read()
        en_updates = {
            'workshop_supply_station': 'No-login downloads (Spire Supply Station)',
            'workshop_supply_station_hint': 'Download Workshop MODs without signing in to Steam; falls back to Steam if unavailable',
            'workshop_supply_station_about': 'About No-login Downloads',
            'workshop_supply_station_about_body': '1. No Steam login required; credentials and tokens are never shared.\\n2. Uses apricityx’s third-party index + Steam CDN for reliable downloads.\\n3. Not every item is indexed; failures fall back to Steam automatically.\\n\\nToggle anytime in the Workshop sidebar footer, Downloads bar, or Settings.',
            'workshop_supply_station_auth_hint': 'You can download MODs without signing in to Steam: No-login downloads in the Workshop sidebar footer is enabled by default.',
            'workshop_supply_station_disabled_update': 'This item was downloaded from Spire Supply Station. Enable No-login downloads to update directly, or switch to Steam.',
        }
        for k, v in en_updates.items():
            en = re.sub(
                rf'(<string name="{re.escape(k)}">).*?(</string>)',
                rf'\g<1>{v}\g<2>',
                en,
                count=1,
                flags=re.DOTALL,
            )
        with open(en_path, 'w', encoding='utf-8') as f:
            f.write(en)

    # --- #4 GameSettingsActivity.smali: 冷启动 showMainShell() 永远先落到游戏首页（不恢复上次退出前保存的 Tab）；热恢复自然停留在当前页 ---
    gsa_path = os.path.join(classes11, 'GameSettingsActivity.smali')
    with open(gsa_path, 'r', encoding='utf-8') as f:
        gsa = f.read()
    old_cold_tab = """    sget v0, Lcom/godot/game/R$id;->nav_game:I

    invoke-static {p0, v0}, Lcom/godot/game/ExtraSettingsPreferences;->getLastSelectedMainTab(Landroid/content/Context;I)I

    move-result v0

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->showMainShell(I)V"""
    new_cold_tab = """    sget v0, Lcom/godot/game/R$id;->nav_game:I

    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->showMainShell(I)V"""
    if 'getLastSelectedMainTab' in gsa and old_cold_tab in gsa:
        gsa = replace_once(gsa, old_cold_tab, new_cold_tab, 'GameSettingsActivity.showMainShell cold start to nav_game')

    # 旋转 / 重建（savedInstanceState 非空）时恢复当前模块页，冷启动仍固定回游戏首页
    old_save_state = """    .line 167
    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onSaveInstanceState(Landroid/os/Bundle;)V"""
    new_save_state = """    .line 167
    invoke-super {p0, p1}, Landroidx/appcompat/app/AppCompatActivity;->onSaveInstanceState(Landroid/os/Bundle;)V

    const-string v0, "tablet_current_tab_id"

    iget v1, p0, Lcom/godot/game/GameSettingsActivity;->currentTabId:I

    invoke-virtual {p1, v0, v1}, Landroid/os/Bundle;->putInt(Ljava/lang/String;I)V"""
    if 'tablet_current_tab_id' not in gsa:
        gsa = replace_once(gsa, old_save_state, new_save_state, 'GameSettingsActivity.onSaveInstanceState save current tab')

    old_open_locals = """.method private openSettings(Landroid/os/Bundle;)V
    .locals 1"""
    new_open_locals = """.method private openSettings(Landroid/os/Bundle;)V
    .locals 2"""
    if old_open_locals in gsa:
        gsa = replace_once(gsa, old_open_locals, new_open_locals, 'GameSettingsActivity.openSettings locals 2')

    old_open_shell = """    .line 153
    :cond_0
    invoke-direct {p0}, Lcom/godot/game/GameSettingsActivity;->showMainShell()V

    .line 154
    invoke-direct {p0, p1}, Lcom/godot/game/GameSettingsActivity;->maybeLaunchGameFromLauncherIntent(Landroid/os/Bundle;)V"""
    new_open_shell = """    .line 153
    :cond_0
    const/4 v0, 0x0

    if-eqz p1, :cond_restore_shell_go

    const-string v0, "tablet_current_tab_id"

    invoke-virtual {p1, v0}, Landroid/os/Bundle;->getInt(Ljava/lang/String;)I

    move-result v0

    :cond_restore_shell_go
    sget v1, Lcom/godot/game/R$id;->nav_game:I

    if-eq v0, v1, :cond_restore_shell_nav_ok

    sget v1, Lcom/godot/game/R$id;->nav_mods:I

    if-eq v0, v1, :cond_restore_shell_nav_ok

    sget v1, Lcom/godot/game/R$id;->nav_versions:I

    if-eq v0, v1, :cond_restore_shell_nav_ok

    sget v1, Lcom/godot/game/R$id;->nav_settings:I

    if-eq v0, v1, :cond_restore_shell_nav_ok

    sget v1, Lcom/godot/game/R$id;->nav_about:I

    if-eq v0, v1, :cond_restore_shell_nav_ok

    if-eqz v0, :cond_restore_shell_game

    sget v0, Lcom/godot/game/R$id;->nav_about:I

    :cond_restore_shell_nav_ok
    invoke-direct {p0, v0}, Lcom/godot/game/GameSettingsActivity;->showMainShell(I)V

    goto :goto_restore_shell_done

    :cond_restore_shell_game
    invoke-direct {p0}, Lcom/godot/game/GameSettingsActivity;->showMainShell()V

    :goto_restore_shell_done
    .line 154
    invoke-direct {p0, p1}, Lcom/godot/game/GameSettingsActivity;->maybeLaunchGameFromLauncherIntent(Landroid/os/Bundle;)V"""
    if ':cond_restore_shell_game' not in gsa:
        gsa = replace_once(gsa, old_open_shell, new_open_shell, 'GameSettingsActivity.openSettings restore tab after recreate')

    with open(gsa_path, 'w', encoding='utf-8') as f:
        f.write(gsa)

    print("v1.5.4 features patched.")




def patch_v155_perf_fixes(classes11):
    """修复快速连点外观误触检查更新、模组<->工坊切换双倍重建停滞、以及工坊回首页后切肤卡顿。"""
    print("\n=== 17. v1.5.5 perf & interaction fixes ===")

    # 1. AndroidManifest.xml: GameSettingsActivity 加 singleTop，杜绝栈内出现多个实例
    manifest_path = os.path.join(TARGET_BASE, 'AndroidManifest.xml')
    with open(manifest_path, 'r', encoding='utf-8') as f:
        manifest = f.read()
    gs_needle = 'android:name="com.godot.game.GameSettingsActivity"'
    idx = manifest.find(gs_needle)
    if idx != -1:
        seg = manifest[max(0, idx - 220):idx + 220]
        if 'android:launchMode=' not in seg:
            manifest = manifest.replace(gs_needle, gs_needle + ' android:launchMode="singleTop"', 1)
            with open(manifest_path, 'w', encoding='utf-8') as f:
                f.write(manifest)
            print("AndroidManifest GameSettingsActivity singleTop patched.")

    # 2. GamePage.smali: bindSteamChip() 同步缓存标签文本（"登录 Steam" / 账号名），防止重建位移
    gp_path = os.path.join(classes11, 'GamePage.smali')
    with open(gp_path, 'r', encoding='utf-8') as f:
        gp = f.read()
    old_bind_tail = """    :goto_6
    invoke-virtual {v2, v3}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V

    .line 327
    return-void
.end method"""
    new_bind_tail = """    :goto_6
    invoke-virtual {v2, v3}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V

    invoke-static {v3}, Lcom/godot/game/TabletGamePageLayout;->cacheSteamChipLabel(Ljava/lang/CharSequence;)V

    .line 327
    return-void
.end method"""
    if 'cacheSteamChipLabel' not in gp:
        gp = replace_once(gp, old_bind_tail, new_bind_tail, 'GamePage.bindSteamChip cacheSteamChipLabel')
        with open(gp_path, 'w', encoding='utf-8') as f:
            f.write(gp)

    # 3. GameSettingsActivity.smali:
    #    - onResume() 先 check ensureThemeCurrent() 再跑 TabletRailDownloadWidget.onResume()
    #    - 当从工坊切回已处理过目标 Tab 时，跳过末尾多余的 refreshCurrentScreen()，杜绝 ModsPage 双倍同步重建
    gsa_path = os.path.join(classes11, 'GameSettingsActivity.smali')
    with open(gsa_path, 'r', encoding='utf-8') as f:
        gsa = f.read()

    old_resume_top = """    .line 176
    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V

    invoke-static {p0}, Lcom/godot/game/TabletRailDownloadWidget;->onResume(Lcom/godot/game/GameSettingsActivity;)V

    invoke-static {p0}, Lcom/godot/game/TabletThemeManager;->ensureThemeCurrent(Landroid/app/Activity;)Z

    move-result v0

    if-eqz v0, :cond_v152_theme_ok

    return-void

    :cond_v152_theme_ok"""
    new_resume_top = """    .line 176
    invoke-super {p0}, Landroidx/appcompat/app/AppCompatActivity;->onResume()V

    invoke-static {p0}, Lcom/godot/game/TabletThemeManager;->ensureThemeCurrent(Landroid/app/Activity;)Z

    move-result v0

    if-eqz v0, :cond_v152_theme_ok

    return-void

    :cond_v152_theme_ok
    invoke-static {p0}, Lcom/godot/game/TabletRailDownloadWidget;->onResume(Lcom/godot/game/GameSettingsActivity;)V"""
    if old_resume_top in gsa:
        gsa = replace_once(gsa, old_resume_top, new_resume_top, 'GameSettingsActivity.onResume ensureThemeCurrent first')

    old_resume_refresh = """    .line 182
    :cond_0
    invoke-virtual {p0}, Lcom/godot/game/GameSettingsActivity;->refreshCurrentScreen()V"""
    new_resume_refresh = """    .line 182
    :cond_0
    invoke-static {p0}, Lcom/godot/game/TabletRailDownloadWidget;->shouldRefreshCurrentScreenOnResume(Lcom/godot/game/GameSettingsActivity;)Z

    move-result v1

    if-eqz v1, :cond_v155_skip_refresh

    invoke-virtual {p0}, Lcom/godot/game/GameSettingsActivity;->refreshCurrentScreen()V

    :cond_v155_skip_refresh"""
    if 'shouldRefreshCurrentScreenOnResume' not in gsa:
        gsa = replace_once(gsa, old_resume_refresh, new_resume_refresh, 'GameSettingsActivity.onResume skip duplicate refreshCurrentScreen')

    with open(gsa_path, 'w', encoding='utf-8') as f:
        f.write(gsa)
    print("v1.5.5 perf & interaction fixes patched.")


def patch_v157_perf_optimizations(classes11, debuggable=False):
    print(f"\n=== v1.5.7 Performance Optimizations (debuggable={debuggable}) ===")

    # 1. AndroidManifest.xml: 正式版默认关闭 debuggable，支持 --debuggable 按需开启
    manifest_path = os.path.join(TARGET_BASE, 'AndroidManifest.xml')
    with open(manifest_path, 'r', encoding='utf-8') as f:
        mf = f.read()
    target_val = 'true' if debuggable else 'false'
    if re.search(r'android:debuggable="(true|false)"', mf):
        mf = re.sub(r'android:debuggable="(true|false)"', f'android:debuggable="{target_val}"', mf, count=1)
    else:
        mf = mf.replace('<application ', f'<application android:debuggable="{target_val}" ', 1)
    with open(manifest_path, 'w', encoding='utf-8') as f:
        f.write(mf)
    print(f"AndroidManifest android:debuggable={target_val}")

    # 2. AndroidRuntimeEnvironment.smali: Mono 启动前按开关应用实验性 MONO_GC_PARAMS
    are_path = os.path.join(classes11, 'AndroidRuntimeEnvironment.smali')
    with open(are_path, 'r', encoding='utf-8') as f:
        are = f.read()
    if 'TabletPerformanceConfig;->applyMonoEnvIfEnabled' not in are:
        are = replace_once(
            are,
            """    const-string v5, "java.io.tmpdir"

    invoke-static {v5, v6}, Ljava/lang/System;->setProperty(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;""",
            """    const-string v5, "java.io.tmpdir"

    invoke-static {v5, v6}, Ljava/lang/System;->setProperty(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;

    invoke-static {p0}, Lcom/godot/game/TabletPerformanceConfig;->applyMonoEnvIfEnabled(Landroid/content/Context;)V""",
            'AndroidRuntimeEnvironment.configure applyMonoEnvIfEnabled',
        )
        with open(are_path, 'w', encoding='utf-8') as f:
            f.write(are)

    # 3. GameLaunchPreparationManager.smali:
    #    - 阶段耗时埋点（logStepBegin / logStepEnd）
    #    - prepareForLaunch 标记开始/dirty
    #    - refreshBundledCompatPacksIfNeeded 按 versionCode 指纹短路
    #    - copyBclAssembliesIfNeeded 按开关跳过 .pdb/.mdb 复制
    glpm_path = os.path.join(classes11, 'GameLaunchPreparationManager.smali')
    with open(glpm_path, 'r', encoding='utf-8') as f:
        glpm = f.read()
    if 'TabletLaunchFastPath;->beginLaunchPrepare' not in glpm:
        glpm = replace_once(
            glpm,
            """    invoke-static {v3, v4}, Lcom/godot/game/AndroidRuntimeEnvironment;->configure(Landroid/content/Context;Ljava/lang/String;)Ljava/lang/String;""",
            """    invoke-static {v3, v4}, Lcom/godot/game/AndroidRuntimeEnvironment;->configure(Landroid/content/Context;Ljava/lang/String;)Ljava/lang/String;

    invoke-static {v3}, Lcom/godot/game/TabletLaunchFastPath;->beginLaunchPrepare(Landroid/content/Context;)V

    invoke-static {v3}, Lcom/godot/game/TabletLaunchFastPath;->markLaunchStarted(Landroid/content/Context;)V""",
            'GameLaunchPreparationManager.prepareForLaunch beginLaunchPrepare',
        )
    if 'TabletLaunchFastPath;->recordStageStart' not in glpm:
        glpm = replace_once(
            glpm,
            """    .line 244
    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    const-string v1, "DIAG step_begin \"""",
            """    .line 244
    invoke-static {p1}, Lcom/godot/game/TabletLaunchFastPath;->recordStageStart(Ljava/lang/String;)V

    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    const-string v1, "DIAG step_begin \"""",
            'GameLaunchPreparationManager.logStepBegin recordStageStart',
        )
    if 'TabletLaunchFastPath;->recordStageEnd' not in glpm:
        glpm = replace_once(
            glpm,
            """    .line 248
    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    const-string v1, "DIAG step_end \"""",
            """    .line 248
    invoke-static {p1}, Lcom/godot/game/TabletLaunchFastPath;->recordStageEnd(Ljava/lang/String;)V

    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    const-string v1, "DIAG step_end \"""",
            'GameLaunchPreparationManager.logStepEnd recordStageEnd',
        )
    if 'TabletLaunchFastPath;->canSkipCompatRefresh' not in glpm:
        glpm = replace_once(
            glpm,
            """    .line 229
    const-string v0, "Sts2LaunchPrep"

    :try_start_0""",
            """    .line 229
    const-string v0, "Sts2LaunchPrep"

    iget-object v2, p0, Lcom/godot/game/GameLaunchPreparationManager;->context:Landroid/content/Context;

    invoke-static {v2}, Lcom/godot/game/TabletLaunchFastPath;->canSkipCompatRefresh(Landroid/content/Context;)Z

    move-result v2

    if-eqz v2, :cond_v157_compat_run

    return-void

    :cond_v157_compat_run
    :try_start_0""",
            'GameLaunchPreparationManager.refreshBundledCompatPacksIfNeeded fast-path',
        )
    if 'TabletLaunchFastPath;->markCompatRefreshCompleted' not in glpm:
        glpm = replace_once(
            glpm,
            """    .line 240
    .end local v1    # "manager":Lcom/godot/game/CompatPackManager;
    .end local v2    # "count":I
    :cond_1
    goto :goto_0""",
            """    .line 240
    .end local v1    # "manager":Lcom/godot/game/CompatPackManager;
    .end local v2    # "count":I
    :cond_1
    iget-object v3, p0, Lcom/godot/game/GameLaunchPreparationManager;->context:Landroid/content/Context;

    invoke-static {v3}, Lcom/godot/game/TabletLaunchFastPath;->markCompatRefreshCompleted(Landroid/content/Context;)V

    goto :goto_0""",
            'GameLaunchPreparationManager.refreshBundledCompatPacksIfNeeded mark complete',
        )
    if 'TabletLaunchFastPath;->shouldSkipAssetCopy' not in glpm:
        glpm = replace_once(
            glpm,
            """    .line 640
    :cond_5
    iget-object v3, v1, Lcom/godot/game/GameLaunchPreparationManager;->assets:Landroid/content/res/AssetManager;""",
            """    .line 640
    :cond_5
    iget-object v3, v1, Lcom/godot/game/GameLaunchPreparationManager;->context:Landroid/content/Context;

    invoke-static {v3, v6}, Lcom/godot/game/TabletLaunchFastPath;->shouldSkipAssetCopy(Landroid/content/Context;Ljava/lang/String;)Z

    move-result v3

    if-eqz v3, :cond_v157_keep_asset

    move-object/from16 v20, v4

    move/from16 v21, v5

    goto :goto_4

    :cond_v157_keep_asset
    iget-object v3, v1, Lcom/godot/game/GameLaunchPreparationManager;->assets:Landroid/content/res/AssetManager;""",
            'GameLaunchPreparationManager.copyBclAssembliesIfNeeded skip pdb',
        )
    with open(glpm_path, 'w', encoding='utf-8') as f:
        f.write(glpm)

    # 4. ExtraSettingsRepository.smali: maintainMods 按目录签名 + 无 journal 短路
    esr_path = os.path.join(classes11, 'ExtraSettingsRepository.smali')
    with open(esr_path, 'r', encoding='utf-8') as f:
        esr = f.read()
    if 'TabletLaunchFastPath;->canSkipMaintainMods' not in esr:
        esr = replace_once(
            esr,
            """    .line 134
    new-instance v0, Lcom/godot/game/ModInstallStore;

    iget-object v1, p0, Lcom/godot/game/ExtraSettingsRepository;->context:Landroid/content/Context;

    invoke-virtual {v1}, Landroid/content/Context;->getFilesDir()Ljava/io/File;

    move-result-object v1

    invoke-direct {v0, v1, p1}, Lcom/godot/game/ModInstallStore;-><init>(Ljava/io/File;Ljava/io/File;)V

    new-instance v1, Lcom/godot/game/ExtraSettingsRepository$$ExternalSyntheticLambda6;

    invoke-direct {v1, p0, p2, p1}, Lcom/godot/game/ExtraSettingsRepository$$ExternalSyntheticLambda6;-><init>(Lcom/godot/game/ExtraSettingsRepository;ZLjava/io/File;)V

    invoke-virtual {v0, v1}, Lcom/godot/game/ModInstallStore;->recover(Lcom/godot/game/ModInstallStore$Maintenance;)V

    .line 142
    return-void""",
            """    .line 134
    iget-object v0, p0, Lcom/godot/game/ExtraSettingsRepository;->context:Landroid/content/Context;

    invoke-static {v0, p1}, Lcom/godot/game/TabletLaunchFastPath;->canSkipMaintainMods(Landroid/content/Context;Ljava/io/File;)Z

    move-result v0

    if-eqz v0, :cond_v157_run_maint

    return-void

    :cond_v157_run_maint
    new-instance v0, Lcom/godot/game/ModInstallStore;

    iget-object v1, p0, Lcom/godot/game/ExtraSettingsRepository;->context:Landroid/content/Context;

    invoke-virtual {v1}, Landroid/content/Context;->getFilesDir()Ljava/io/File;

    move-result-object v1

    invoke-direct {v0, v1, p1}, Lcom/godot/game/ModInstallStore;-><init>(Ljava/io/File;Ljava/io/File;)V

    new-instance v1, Lcom/godot/game/ExtraSettingsRepository$$ExternalSyntheticLambda6;

    invoke-direct {v1, p0, p2, p1}, Lcom/godot/game/ExtraSettingsRepository$$ExternalSyntheticLambda6;-><init>(Lcom/godot/game/ExtraSettingsRepository;ZLjava/io/File;)V

    invoke-virtual {v0, v1}, Lcom/godot/game/ModInstallStore;->recover(Lcom/godot/game/ModInstallStore$Maintenance;)V

    iget-object v0, p0, Lcom/godot/game/ExtraSettingsRepository;->context:Landroid/content/Context;

    invoke-static {v0, p1}, Lcom/godot/game/TabletLaunchFastPath;->markMaintainModsCompleted(Landroid/content/Context;Ljava/io/File;)V

    .line 142
    return-void""",
            'ExtraSettingsRepository.maintainMods fast-path',
        )
        with open(esr_path, 'w', encoding='utf-8') as f:
            f.write(esr)

    # 5. GodotApp.smali:
    #    - 进游戏自动暂停工坊下载，暂停/退出后自动恢复
    #    - 按 TabletPerformanceConfig 过滤 STS2 日志通道
    ga_path = os.path.join(classes11, 'GodotApp.smali')
    with open(ga_path, 'r', encoding='utf-8') as f:
        ga = f.read()
    if 'TabletWorkshopDownloadManager;->notifyGameForeground' not in ga:
        ga = replace_once(
            ga,
            """    const/4 v0, 0x1

    sput-boolean v0, Lcom/godot/game/GodotApp;->currentResumed:Z""",
            """    const/4 v0, 0x1

    sput-boolean v0, Lcom/godot/game/GodotApp;->currentResumed:Z

    invoke-static {p0, v0}, Lcom/godot/game/TabletWorkshopDownloadManager;->notifyGameForeground(Landroid/content/Context;Z)V""",
            'GodotApp.onResume auto-pause downloads',
        )
        ga = replace_once(
            ga,
            """    invoke-direct {p0}, Lcom/godot/game/GodotApp;->disableOrientationEventListener()V

    .line 715
    const/4 v0, 0x0

    sput-boolean v0, Lcom/godot/game/GodotApp;->currentResumed:Z""",
            """    invoke-direct {p0}, Lcom/godot/game/GodotApp;->disableOrientationEventListener()V

    .line 715
    const/4 v0, 0x0

    sput-boolean v0, Lcom/godot/game/GodotApp;->currentResumed:Z

    invoke-static {p0, v0}, Lcom/godot/game/TabletWorkshopDownloadManager;->notifyGameForeground(Landroid/content/Context;Z)V""",
            'GodotApp.onPause auto-resume downloads',
        )
        ga = replace_once(
            ga,
            """    invoke-static {p0}, Lcom/godot/game/TabletSteamPresenceService;->stop(Landroid/content/Context;)V""",
            """    invoke-static {p0}, Lcom/godot/game/TabletSteamPresenceService;->stop(Landroid/content/Context;)V

    const/4 v0, 0x0

    invoke-static {p0, v0}, Lcom/godot/game/TabletWorkshopDownloadManager;->notifyGameForeground(Landroid/content/Context;Z)V""",
            'GodotApp.onDestroy auto-resume downloads',
        )
    if 'TabletModCoverLoader;->setGameForeground' not in ga:
        _fg_call = '    invoke-static {p0, v0}, Lcom/godot/game/TabletWorkshopDownloadManager;->notifyGameForeground(Landroid/content/Context;Z)V'
        _fg_count = ga.count(_fg_call)
        if _fg_count != 3:
            raise RuntimeError(f'Expected 3 notifyGameForeground calls in GodotApp.smali, got {_fg_count}')
        ga = ga.replace(
            _fg_call,
            _fg_call + '\n\n    invoke-static {v0}, Lcom/godot/game/TabletModCoverLoader;->setGameForeground(Z)V',
        )
    if 'TabletPerformanceConfig;->resolveSts2LogChannels' not in ga:
        ga = replace_once(
            ga,
            """    const-string v3, "GameSync"

    const-string v4, "VisualSync"

    const-string v5, "Generic"

    const-string v6, "Network"

    const-string v7, "Actions"

    filled-new-array {v5, v6, v7, v3, v4}, [Ljava/lang/String;

    move-result-object v3""",
            """    invoke-static {p0}, Lcom/godot/game/TabletPerformanceConfig;->resolveSts2LogChannels(Landroid/content/Context;)[Ljava/lang/String;

    move-result-object v3""",
            'GodotApp.appendSts2LogLevelCommandLineArgs resolveSts2LogChannels',
        )
    with open(ga_path, 'w', encoding='utf-8') as f:
        f.write(ga)

    # 6. Sts2LogcatCollector.smali: 定时刷盘间隔 250ms (0xfa) -> 1500ms (0x5dc)，降低 83% 后台唤醒（E/F 仍立即刷盘）
    slc_path = os.path.join(classes11, 'Sts2LogcatCollector.smali')
    with open(slc_path, 'r', encoding='utf-8') as f:
        slc = f.read()
    old_flush = """    const-wide/16 v8, 0xfa

    sget-object v10, Ljava/util/concurrent/TimeUnit;->MILLISECONDS:Ljava/util/concurrent/TimeUnit;

    const-wide/16 v6, 0xfa"""
    new_flush = """    const-wide/16 v8, 0x5dc

    sget-object v10, Ljava/util/concurrent/TimeUnit;->MILLISECONDS:Ljava/util/concurrent/TimeUnit;

    const-wide/16 v6, 0x5dc"""
    if old_flush in slc:
        slc = replace_once(slc, old_flush, new_flush, 'Sts2LogcatCollector flush interval 250ms->1500ms')
        with open(slc_path, 'w', encoding='utf-8') as f:
            f.write(slc)
        print("Sts2LogcatCollector flush interval tuned: 250ms -> 1500ms")

    print("v1.5.7 performance optimizations patched.")


def _sha256_bytes(data: bytes) -> str:
    import hashlib
    return hashlib.sha256(data).hexdigest()


def _repack_compat_zip_with_injector(zip_path: str, injector_dll: str, dotnet_exe: str):
    if not os.path.isfile(zip_path):
        print(f"  [DesktopCompat] skip missing zip: {zip_path}")
        return
    work_dir = os.path.join(BUILD_ROOT, 'compat_inject_work', os.path.basename(zip_path).replace('.zip', ''))
    if os.path.exists(work_dir):
        shutil.rmtree(work_dir)
    os.makedirs(work_dir, exist_ok=True)
    with zipfile.ZipFile(zip_path, 'r') as zf:
        zf.extractall(work_dir)

    injected_count = 0
    for root, _, files in os.walk(work_dir):
        for fn in files:
            if fn == 'STS2Mobile.dll':
                dll_full = os.path.join(root, fn)
                res = subprocess.run([dotnet_exe, injector_dll, dll_full], check=True, capture_output=True, text=True)
                msg = (res.stdout or '').strip()
                if msg:
                    print(f"    {msg}")
                if 'INJECTED_OK' in msg or 'ALREADY_INJECTED' in msg:
                    injected_count += 1

    # Recompute SHA256SUMS for every compat pack root directory
    for root, _, files in os.walk(work_dir):
        if 'SHA256SUMS' in files:
            sha_path = os.path.join(root, 'SHA256SUMS')
            with open(sha_path, 'r', encoding='utf-8') as f:
                old_lines = [ln.rstrip('\r\n') for ln in f if ln.strip()]
            new_lines = []
            for ln in old_lines:
                parts = ln.split(None, 1)
                if len(parts) == 2:
                    rel = parts[1].strip()
                    target_file = os.path.join(root, rel.replace('/', os.sep))
                    if os.path.isfile(target_file):
                        with open(target_file, 'rb') as tf:
                            new_sha = _sha256_bytes(tf.read())
                        new_lines.append(f"{new_sha}  {rel}")
                        continue
                new_lines.append(ln)
            with open(sha_path, 'w', encoding='utf-8', newline='\n') as f:
                f.write('\n'.join(new_lines) + '\n')

    # Repack zip preserving forward slashes & directory entries
    tmp_zip = zip_path + '.tmp'
    with zipfile.ZipFile(tmp_zip, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zout:
        for root, dirs, files in os.walk(work_dir):
            dirs.sort()
            files.sort()
            rel_dir = os.path.relpath(root, work_dir).replace('\\', '/')
            if rel_dir != '.':
                zout.writestr(rel_dir + '/', b'')
            for fn in files:
                full = os.path.join(root, fn)
                rel = os.path.relpath(full, work_dir).replace('\\', '/')
                zout.write(full, rel)
    os.replace(tmp_zip, zip_path)
    print(f"  [DesktopCompat] repacked {os.path.basename(zip_path)} ({injected_count} STS2Mobile.dll variant(s) hooked, SHA256SUMS updated)")


def patch_desktop_compat_runtime():
    print("\n=== Layer A: Staging STS2DesktopCompat.dll & injecting compat packs ===")
    repo_root = os.path.dirname(os.path.abspath(__file__))
    dotnet_exe = r'C:\Program Files\dotnet\dotnet.exe'
    if not os.path.isfile(dotnet_exe):
        dotnet_exe = 'dotnet'
    dc_dll = os.path.join(repo_root, 'desktop-compat', 'bin', 'Release', 'net9.0', 'STS2DesktopCompat.dll')
    injector_dll = os.path.join(repo_root, 'desktop-compat', 'Injector', 'bin', 'Release', 'net9.0', 'CompatInjector.dll')
    if not os.path.isfile(dc_dll) or not os.path.isfile(injector_dll):
        bcl_src = os.path.join(ORIG_UNPACKED, 'assets', 'dotnet_bcl')
        run([dotnet_exe, 'build', os.path.join(repo_root, 'desktop-compat', 'STS2DesktopCompat.csproj'), '-c', 'Release', f'-p:Sts2BclDir={bcl_src}'])
        run([dotnet_exe, 'build', os.path.join(repo_root, 'desktop-compat', 'Injector', 'CompatInjector.csproj'), '-c', 'Release', f'-p:Sts2BclDir={bcl_src}'])

    target_bcl = os.path.join(TARGET_BASE, 'assets', 'dotnet_bcl')
    os.makedirs(target_bcl, exist_ok=True)
    shutil.copy2(dc_dll, os.path.join(target_bcl, 'STS2DesktopCompat.dll'))
    print(f"  [DesktopCompat] copied STS2DesktopCompat.dll ({os.path.getsize(dc_dll)} bytes) -> assets/dotnet_bcl/")

    compat_dir = os.path.join(TARGET_BASE, 'assets', 'compat_packs')
    orig_compat_dir = os.path.join(ORIG_UNPACKED, 'assets', 'compat_packs')
    for zname in ('sts2-android-compat.zip', 'sts2-android-offline-bootstrap.zip'):
        src_z = os.path.join(orig_compat_dir, zname)
        dst_z = os.path.join(compat_dir, zname)
        if os.path.isfile(src_z):
            os.makedirs(compat_dir, exist_ok=True)
            shutil.copy2(src_z, dst_z)
        _repack_compat_zip_with_injector(dst_z, injector_dll, dotnet_exe)

def main():
    global ORIG_UNPACKED, ORIG_BACKUP
    parser = argparse.ArgumentParser()
    parser.add_argument('--mode', choices=['coexist', 'overwrite'], default='overwrite')
    parser.add_argument('--base-dir', default=ORIG_UNPACKED, help='Unpacked upstream HD APK directory to patch onto')
    parser.add_argument('--version-name', default='1.0')
    parser.add_argument('--version-code', type=int, default=1000)
    parser.add_argument('--debuggable', action='store_true', help='Enable android:debuggable="true" for adb run-as debugging (default: false)')
    args = parser.parse_args()

    if args.base_dir != ORIG_UNPACKED:
        ORIG_UNPACKED = os.path.abspath(args.base_dir)
        ORIG_BACKUP = ORIG_UNPACKED + '_orig'

    if args.mode == 'coexist':
        new_pkg = 'com.megacrit.sts2tab'
        app_zh = '杀戮尖塔2 HD 平板预览'
        app_hant = '殺戮尖塔2 HD 平板預覽'
        app_en = 'Slay the Spire 2 HD Tablet Preview'
        tag = 'sts2_tablet_coexist'
        desktop_name = f'杀戮尖塔2-HD-平板预览-v{args.version_name}.apk'
    else:
        new_pkg = 'com.megacrit.sts2pad'
        app_zh = '杀戮尖塔2 HD'
        app_hant = '殺戮尖塔2 HD'
        app_en = 'Slay the Spire 2 HD'
        tag = 'sts2_hd_tablet'
        desktop_name = '杀戮尖塔2 HD.apk'

    generated_smali = compile_tablet_java_to_smali()
    prepare_clean_target_dir()

    classes11 = os.path.join(TARGET_BASE, 'smali_classes11', 'com', 'godot', 'game')
    # 清理历次构建遗留的旧版生成类（非基线 smali），避免已删除/改名的旧类与旧 lambda 残留进新 APK
    orig_pkg_dir = os.path.join(ORIG_UNPACKED, 'smali_classes11', 'com', 'godot', 'game')
    baseline_names = set(fn for fn in os.listdir(orig_pkg_dir) if fn.endswith('.smali'))
    stale_removed = 0
    for fn in os.listdir(classes11):
        if fn.endswith('.smali') and fn not in baseline_names:
            os.remove(os.path.join(classes11, fn))
            stale_removed += 1
    print(f"Removed {stale_removed} stale generated smali files before copying fresh ones.")
    for sf in generated_smali:
        shutil.copy2(sf, os.path.join(classes11, os.path.basename(sf)))
    with open(os.path.join(classes11, 'ModsPage$ModSpanSizeLookup.smali'), 'w', encoding='utf-8') as f:
        f.write(MOD_SPAN_SMALI)
    with open(os.path.join(classes11, 'SteamWorkshopActivity$WorkshopSpanSizeLookup.smali'), 'w', encoding='utf-8') as f:
        f.write(WORKSHOP_SPAN_SMALI)

    patch_extra_settings_ui(classes11)
    patch_game_page(classes11)
    patch_mods_page(classes11)
    patch_version_manager_page(classes11)
    patch_settings_page(classes11)
    patch_about_page(classes11)
    patch_scrollable_bottom_sheet(classes11)
    patch_steam_workshop(classes11)
    patch_batch2_features(classes11)
    patch_v152_polish(classes11)
    patch_update_checker(classes11)
    patch_package_and_strings(new_pkg, app_zh, app_en, app_hant)
    patch_manifest_rotation()
    patch_about_strings()
    patch_version_and_repo(classes11, args.version_name, args.version_code)
    patch_nav_rail_inset()
    patch_v105_features()
    patch_workshop_nav()
    patch_more_diagnostics_nav()
    patch_llm_log_analysis()
    patch_workshop_downloads_refactor(classes11)
    patch_v152_workshop_exit(classes11)
    patch_v153_workshop_smooth(classes11)
    patch_boot_overlay(classes11)
    patch_workshop_workspace(classes11)
    patch_v142_features(classes11)
    patch_v150_features(classes11)
    patch_v154_features(classes11)
    patch_v155_perf_fixes(classes11)
    patch_v157_perf_optimizations(classes11, debuggable=args.debuggable)
    patch_desktop_compat_runtime()
    sanity_checks_and_build(new_pkg, tag, desktop_name)


if __name__ == '__main__':
    main()
