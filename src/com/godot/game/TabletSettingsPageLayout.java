package com.godot.game;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.card.MaterialCardView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class TabletSettingsPageLayout {
    // v1.5.4: 4 个设置 Tab 视图保活缓存（切换时 VISIBLE/GONE，0ms 瞬切、保留滚动位置）
    private static final WeakHashMap<LinearLayout, Map<String, LinearLayout>> SEGMENT_CACHE = new WeakHashMap<>();
    private static final Map<String, Object> STATUS_CACHE = new HashMap<>();
    private static final ExecutorService IO_EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private TabletSettingsPageLayout() {
    }

    /** 主题切换后清空设置页缓存，确保下次进入按新配色重建。 */
    public static void clearSegmentCache() {
        synchronized (SEGMENT_CACHE) {
            SEGMENT_CACHE.clear();
        }
    }

    /** 使指定缓存键失效（如快照导入/删除、云同步完成后）。 */
    public static void invalidateStatusCache(String key) {
        if (key == null) {
            return;
        }
        synchronized (STATUS_CACHE) {
            STATUS_CACHE.remove(key);
        }
    }

    public static void invalidateSegment(LinearLayout root, Object segment) {
        if (root == null || segment == null) {
            return;
        }
        String key = segment.toString();
        synchronized (SEGMENT_CACHE) {
            Map<String, LinearLayout> map = SEGMENT_CACHE.get(root);
            if (map != null) {
                LinearLayout old = map.remove(key);
                if (old != null) {
                    root.removeView(old);
                }
            }
        }
    }

    /** 尝试直接显示已缓存的设置 Tab 容器；命中返回 true（无需任何 JSON/磁盘 IO）。 */
    public static boolean showCachedSegment(LinearLayout root, Object segment) {
        if (root == null || segment == null) {
            return false;
        }
        String key = segment.toString();
        LinearLayout hit;
        synchronized (SEGMENT_CACHE) {
            Map<String, LinearLayout> map = SEGMENT_CACHE.get(root);
            hit = map != null ? map.get(key) : null;
            if (hit == null || hit.getParent() != root) {
                return false;
            }
            for (int i = 0; i < root.getChildCount(); i++) {
                View child = root.getChildAt(i);
                child.setVisibility(child == hit ? View.VISIBLE : View.GONE);
            }
        }
        return true;
    }

    /** 开始构建一个新的设置 Tab 容器：隐藏其它 Tab，新增并返回一个空容器供 populate。 */
    public static LinearLayout beginSegmentBuild(LinearLayout root, Object segment) {
        if (root == null) {
            return null;
        }
        Context ctx = root.getContext();
        String key = segment != null ? segment.toString() : "default";
        LinearLayout container = ExtraSettingsUi.vertical(ctx);
        container.setTag("tablet_seg_" + key);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
        synchronized (SEGMENT_CACHE) {
            for (int i = 0; i < root.getChildCount(); i++) {
                View child = root.getChildAt(i);
                child.setVisibility(View.GONE);
            }
            root.addView(container, lp);
            Map<String, LinearLayout> map = SEGMENT_CACHE.get(root);
            if (map == null) {
                map = new HashMap<>();
                SEGMENT_CACHE.put(root, map);
            }
            LinearLayout prev = map.put(key, container);
            if (prev != null && prev != container) {
                root.removeView(prev);
            }
        }
        return container;
    }

    /** 在后台线程执行存档/云同步状态预热，并缓存结果，防止首次切到「存档」卡顿。 */
    public static void runIo(Runnable task) {
        if (task != null) {
            IO_EXEC.execute(task);
        }
    }

    public static void postMain(Runnable task) {
        if (task != null) {
            MAIN_HANDLER.post(task);
        }
    }

    /**
     * 「存档」Tab 异步挂载：先立刻渲染轻量占位，再在后台线程预热 3 项磁盘 IO 状态，
     * 完成后回主线程构建真正卡片并替换，彻底消除点击「存档」时的主线程停滞！
     */
    public static void buildSaveSegmentDeferred(
        final Context context,
        final LinearLayout root,
        final LinearLayout segContainer,
        final Runnable uiBuilder
    ) {
        if (segContainer == null || uiBuilder == null) {
            return;
        }
        // 首次进入无缓存时，先显示轻盈骨架提示，下一帧让 Tab 选中动画先完成
        final TextView loading = ExtraSettingsUi.caption(
            context,
            TabletUiHelper.tr(context, "正在读取存档与云端状态…", "正在讀取存檔與雲端狀態…", "Loading save & cloud status…")
        );
        loading.setGravity(Gravity.CENTER);
        int pad = ExtraSettingsUi.dp(context, 36);
        loading.setPadding(pad, pad, pad, pad);
        segContainer.addView(loading, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        MAIN_HANDLER.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (segContainer.getParent() != root) {
                    return;
                }
                segContainer.removeAllViews();
                uiBuilder.run();
            }
        }, 48L);
    }

    public static void putStatusCache(String key, Object value) {
        if (key == null) {
            return;
        }
        synchronized (STATUS_CACHE) {
            if (value == null) {
                STATUS_CACHE.remove(key);
            } else {
                STATUS_CACHE.put(key, value);
            }
        }
    }

    public static Object getStatusCache(String key) {
        if (key == null) {
            return null;
        }
        synchronized (STATUS_CACHE) {
            return STATUS_CACHE.get(key);
        }
    }

    public static void configureWideHeader(Context context, LinearLayout shell, LinearLayout header, View titleView, View tabsView) {
        int hPad = ExtraSettingsUi.pageHorizontalPadding(context);
        shell.setPadding(0, 0, 0, 0);
        // 顶部让出状态栏高度，避免标题与切换栏压到状态栏
        TabletUiHelper.ensureTopInset(context, shell, 12);

        TabletUiHelper.extractChildren(header);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(hPad, 0, hPad, ExtraSettingsUi.dp(context, 8));

        TabletUiHelper.insertBackToMoreChip(context, header);

        if (titleView instanceof TextView) {
            ((TextView) titleView).setTextSize(24f);
        }
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.setMarginEnd(ExtraSettingsUi.dp(context, 16));
        header.addView(titleView, titleLp);

        int tabsWidth = ExtraSettingsUi.dp(context, TabletUiHelper.isLargeTabletLandscape(context) ? 460 : 380);
        LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(tabsWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        header.addView(tabsView, tabsLp);
    }

    public static void populateGraphics(Context context, LinearLayout root, View presetCardView, View advancedCardView) {
        if (!TabletUiHelper.isLargeTabletLandscape(context)) {
            TabletUiHelper.insertBackToMoreChip(context, root);
        }
        // 1. Re-layout presetCard side-by-side (Render Presets left + Display Presets right)
        if (presetCardView instanceof MaterialCardView) {
            LinearLayout inner = TabletUiHelper.getCardInnerLinear((MaterialCardView) presetCardView);
            if (inner != null && inner.getChildCount() >= 5) {
                List<View> children = TabletUiHelper.extractChildren(inner);
                inner.addView(children.get(0)); // iconTitleRow

                LinearLayout row = ExtraSettingsUi.horizontal(context);
                row.setBaselineAligned(false);
                row.setGravity(Gravity.TOP);

                LinearLayout leftGroup = ExtraSettingsUi.vertical(context);
                leftGroup.addView(children.get(1));
                leftGroup.addView(children.get(2));
                row.addView(leftGroup, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f));

                LinearLayout rightGroup = ExtraSettingsUi.vertical(context);
                rightGroup.addView(children.get(3));
                rightGroup.addView(children.get(4));
                LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
                rightLp.setMarginStart(ExtraSettingsUi.dp(context, 18));
                row.addView(rightGroup, rightLp);

                ExtraSettingsUi.addSmallSpacing(inner, row);
            }
        }
        ExtraSettingsUi.addCardSpacing(root, presetCardView);

        // 2. Split 10 graphics advanced items into 2 balanced cards (5 left + 5 right)
        if (advancedCardView instanceof MaterialCardView) {
            LinearLayout inner = TabletUiHelper.getCardInnerLinear((MaterialCardView) advancedCardView);
            if (inner != null && inner.getChildCount() >= 6) {
                List<View> children = TabletUiHelper.extractChildren(inner);
                View infoBtn = extractTrailingInfoButton(children.get(0));

                MaterialCardView displayCard = TabletUiHelper.buildSectionCard(
                    context,
                    R.drawable.ic_desktop_windows_24,
                    TabletUiHelper.tr(context, "显示与界面", "顯示與介面", "Display & Interface"),
                    TabletUiHelper.tr(context, "纵横比、分辨率、方向与缩放", "縱橫比、解析度、方向與縮放", "Aspect ratio, resolution, rotation & scaling"),
                    null
                );
                MaterialCardView renderCard = TabletUiHelper.buildSectionCard(
                    context,
                    R.drawable.ic_high_quality_24,
                    TabletUiHelper.tr(context, "渲染与画质", "渲染與畫質", "Rendering & Quality"),
                    TabletUiHelper.tr(context, "图形后端、抗锯齿、同步与缓存", "圖形後端、抗鋸齒、同步與快取", "Backend, MSAA, VSync & shader options"),
                    infoBtn
                );

                LinearLayout displayInner = TabletUiHelper.getCardInnerLinear(displayCard);
                LinearLayout renderInner = TabletUiHelper.getCardInnerLinear(renderCard);

                // Indices in buildGraphicsAdvancedCard:
                // 1:aspect, 2:resolution, 3:rotation, 4:renderer, 5:msaa, 6:vsync, 7:scale, 8:font_scale, 9:shader_compat, 10:gles_cache
                int[] displayIndices = {1, 2, 3, 7, 8};
                int[] renderIndices = {4, 5, 6, 9, 10};

                addItemsByIndices(displayInner, children, displayIndices);
                addItemsByIndices(renderInner, children, renderIndices);
                // Any unexpected extra items go into renderInner safely
                for (int i = 11; i < children.size(); i++) {
                    ExtraSettingsUi.addSmallSpacing(renderInner, children.get(i));
                }

                TabletUiHelper.clampSettingsCardItems(displayCard, 2);
                TabletUiHelper.clampSettingsCardItems(renderCard, 2);
                TabletUiHelper.stretchCardToFill(displayCard, false);
                TabletUiHelper.stretchCardToFill(renderCard, false);
                TabletUiHelper.addColumnRow(context, root, displayCard, renderCard, 1f, 1f, 16);
                return;
            }
        }
        ExtraSettingsUi.addCardSpacing(root, advancedCardView);
    }

    public static void populateInput(Context context, LinearLayout root, View presetCardView, View detailsCardView) {
        // 1. Re-layout Input Preset Banner horizontally
        if (presetCardView instanceof MaterialCardView) {
            LinearLayout inner = TabletUiHelper.getCardInnerLinear((MaterialCardView) presetCardView);
            if (inner != null && inner.getChildCount() >= 2) {
                List<View> children = TabletUiHelper.extractChildren(inner);
                LinearLayout row = ExtraSettingsUi.horizontal(context);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBaselineAligned(false);

                LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.95f);
                leftLp.setMarginEnd(ExtraSettingsUi.dp(context, 16));
                row.addView(children.get(0), leftLp);

                LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f);
                row.addView(children.get(1), rightLp);

                inner.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        ExtraSettingsUi.addCardSpacing(root, presetCardView);

        // 2. Split 9 input detail items into 2 balanced cards (5 touch + 4 virtual keyboard/mouse)
        if (detailsCardView instanceof MaterialCardView) {
            LinearLayout inner = TabletUiHelper.getCardInnerLinear((MaterialCardView) detailsCardView);
            if (inner != null && inner.getChildCount() >= 6) {
                List<View> children = TabletUiHelper.extractChildren(inner);

                MaterialCardView touchCard = TabletUiHelper.buildSectionCard(
                    context,
                    R.drawable.ic_touch_app_24,
                    TabletUiHelper.tr(context, "触控与交互手势", "觸控與互動手勢", "Touch & Gestures"),
                    TabletUiHelper.tr(context, "选牌确认、手牌提示与多指手势", "選牌確認、手牌提示與多指手勢", "Selection, card text, preview & inspect gestures"),
                    null
                );
                MaterialCardView virtCard = TabletUiHelper.buildSectionCard(
                    context,
                    R.drawable.ic_keyboard_24,
                    TabletUiHelper.tr(context, "虚拟鼠标与键盘", "虛擬滑鼠與鍵盤", "Virtual Mouse & Keyboard"),
                    TabletUiHelper.tr(context, "悬浮鼠标、内置全键盘与快捷键", "懸浮滑鼠、內建全鍵盤與快捷鍵", "Floating mouse, built-in & floating keyboard"),
                    null
                );

                LinearLayout touchInner = TabletUiHelper.getCardInnerLinear(touchCard);
                LinearLayout virtInner = TabletUiHelper.getCardInnerLinear(virtCard);

                int[] touchIndices = {1, 2, 3, 4, 5};
                int[] virtIndices = {6, 7, 8, 9};
                addItemsByIndices(touchInner, children, touchIndices);
                addItemsByIndices(virtInner, children, virtIndices);

                // 将「局内自定义浮动快捷键条」等扩展行直接并入右侧「虚拟鼠标与键盘」卡片底部，风格完全统一
                for (int i = 10; i < children.size(); i++) {
                    View extra = children.get(i);
                    if (extra instanceof MaterialCardView) {
                        ExtraSettingsUi.addSmallSpacing(virtInner, extra);
                    }
                }

                TabletUiHelper.clampSettingsCardItems(touchCard, 2);
                TabletUiHelper.clampSettingsCardItems(virtCard, 2);
                TabletUiHelper.stretchCardToFill(touchCard, false);
                TabletUiHelper.stretchCardToFill(virtCard, false);
                TabletUiHelper.addColumnRow(context, root, touchCard, virtCard, 1f, 1f, 16);
                return;
            }
        }
        ExtraSettingsUi.addCardSpacing(root, detailsCardView);
    }

    public static void populateSave(
        Context context,
        LinearLayout root,
        View saveCard,
        View snapshotCard,
        View steamCloudCard,
        View webDavCard,
        View fullBackupCard
    ) {
        reformatSaveCardWide(context, saveCard);
        ExtraSettingsUi.addCardSpacing(root, saveCard);

        TabletUiHelper.stretchCardToFill(steamCloudCard, true);
        TabletUiHelper.stretchCardToFill(webDavCard, true);
        TabletUiHelper.addColumnRow(context, root, steamCloudCard, webDavCard, 1f, 1f, 16);

        TabletUiHelper.stretchCardToFill(snapshotCard, true);
        TabletUiHelper.stretchCardToFill(fullBackupCard, true);
        TabletUiHelper.addColumnRow(context, root, snapshotCard, fullBackupCard, 1f, 1f, 16);
    }

    public static void populateSystem(Context context, LinearLayout root, View systemCardView, View lanCard, View logCard) {
        if (systemCardView instanceof MaterialCardView) {
            LinearLayout inner = TabletUiHelper.getCardInnerLinear((MaterialCardView) systemCardView);
            if (inner != null && inner.getChildCount() >= 10) {
                List<View> children = TabletUiHelper.extractChildren(inner);

                MaterialCardView perfDebugCard = TabletUiHelper.buildSectionCard(
                    context,
                    R.drawable.ic_dashboard_24,
                    TabletUiHelper.tr(context, "启动、性能与调试", "啟動、效能與除錯", "Startup, Performance & Debug"),
                    TabletUiHelper.tr(context, "启动行为、浮窗、预加载与调试工具", "啟動行為、懸浮窗、預載與除錯工具", "Launcher behavior, overlay, preload & dev tools"),
                    null
                );
                MaterialCardView gameplayCompatCard = TabletUiHelper.buildSectionCard(
                    context,
                    R.drawable.ic_tune_24,
                    TabletUiHelper.tr(context, "功能开关与兼容性", "功能開關與相容性", "Features & Compatibility"),
                    TabletUiHelper.tr(context, "兼容包、联机、音频与便捷功能", "相容包、連線、音訊與便捷功能", "Compat pack, multiplayer, audio & quick helpers"),
                    null
                );

                LinearLayout perfInner = TabletUiHelper.getCardInnerLinear(perfDebugCard);
                LinearLayout compatInner = TabletUiHelper.getCardInnerLinear(gameplayCompatCard);

                // Indices in v0.1.15 buildSystemCard:
                // 1:startup, 2:perf_overlay, 3:preload, 4:refresh_rate, 5:in_game_overlay, 6:dev_tools, 7:dev_inspector,
                // 8:compat_pack_enabled, 9:lan_multiplayer, 10:clear_texture_cache, 11:audio_compat, 12:emoji, 13:quick_sl, 14:max_mp, 15:view_files
                int[] perfIndices = {1, 2, 3, 4, 5, 6, 7, 10};
                int[] compatIndices = {8, 9, 11, 12, 13, 14, 15};

                addItemsByIndicesWithRefresh(context, perfInner, children, perfIndices);
                addItemsByIndices(compatInner, children, compatIndices);
                for (int i = 16; i < children.size(); i++) {
                    ExtraSettingsUi.addSmallSpacing(compatInner, children.get(i));
                }

                // v1.5.0: 顶部独立「外观」卡片（与全站 buildSectionCard 100% 统一，便于后期扩展）
                MaterialCardView appearanceCard = TabletThemeManager.buildAppearanceCard(context);
                ExtraSettingsUi.addCardSpacing(root, appearanceCard);

                TabletUiHelper.clampSettingsCardItems(perfDebugCard, 2);
                TabletUiHelper.clampSettingsCardItems(gameplayCompatCard, 2);
                TabletUiHelper.stretchCardToFill(perfDebugCard, false);
                TabletUiHelper.stretchCardToFill(gameplayCompatCard, false);
                TabletUiHelper.addColumnRow(context, root, perfDebugCard, gameplayCompatCard, 1f, 1f, 16);

                reformatLanCardWide(context, lanCard);
                ExtraSettingsUi.addCardSpacing(root, lanCard);

                reformatLogCardWide(context, logCard);
                ExtraSettingsUi.addCardSpacing(root, logCard);

                TabletPerformanceConfig.appendSettingsCard(context, root);
                return;
            }
        }

        ExtraSettingsUi.addCardSpacing(root, systemCardView);
        reformatLanCardWide(context, lanCard);
        ExtraSettingsUi.addCardSpacing(root, lanCard);
        reformatLogCardWide(context, logCard);
        ExtraSettingsUi.addCardSpacing(root, logCard);
        TabletPerformanceConfig.appendSettingsCard(context, root);
    }

    private static void reformatSaveCardWide(Context context, View saveCard) {
        if (!(saveCard instanceof MaterialCardView)) {
            return;
        }
        LinearLayout inner = TabletUiHelper.getCardInnerLinear((MaterialCardView) saveCard);
        if (inner == null || inner.getChildCount() < 5) {
            return;
        }
        List<View> children = TabletUiHelper.extractChildren(inner);
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout left = ExtraSettingsUi.vertical(context);
        left.addView(children.get(0));
        ExtraSettingsUi.addSmallSpacing(left, children.get(2)); // unlock_all
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f);
        leftLp.setMarginEnd(ExtraSettingsUi.dp(context, 18));
        row.addView(left, leftLp);

        LinearLayout right = ExtraSettingsUi.vertical(context);
        right.addView(children.get(1), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout transferRow = ExtraSettingsUi.horizontal(context);
        LinearLayout.LayoutParams t1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        transferRow.addView(children.get(3), t1);
        LinearLayout.LayoutParams t2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        t2.setMarginStart(ExtraSettingsUi.dp(context, 10));
        transferRow.addView(children.get(4), t2);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trLp.topMargin = ExtraSettingsUi.dp(context, 10);
        right.addView(transferRow, trLp);

        row.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f));
        inner.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static void reformatLanCardWide(Context context, View lanCard) {
        if (!(lanCard instanceof MaterialCardView)) {
            return;
        }
        LinearLayout inner = TabletUiHelper.getCardInnerLinear((MaterialCardView) lanCard);
        if (inner == null || inner.getChildCount() < 5) {
            return;
        }
        List<View> children = TabletUiHelper.extractChildren(inner);
        inner.addView(children.get(0)); // iconTitleRow

        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setBaselineAligned(false);
        row.setGravity(Gravity.TOP);

        LinearLayout left = ExtraSettingsUi.vertical(context);
        TabletUiHelper.clampSingleSettingItem(children.get(2), 2);
        TabletUiHelper.clampSingleSettingItem(children.get(3), 2);
        left.addView(children.get(2), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams sw2Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sw2Lp.topMargin = ExtraSettingsUi.dp(context, 10);
        left.addView(children.get(3), sw2Lp);
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f);
        leftLp.setMarginEnd(ExtraSettingsUi.dp(context, 16));
        row.addView(left, leftLp);

        LinearLayout right = ExtraSettingsUi.vertical(context);
        right.addView(children.get(4), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.topMargin = ExtraSettingsUi.dp(context, 12);
        right.addView(children.get(1), btnLp);
        row.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f));

        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = ExtraSettingsUi.dp(context, 12);
        inner.addView(row, rowLp);
    }

    private static void reformatLogCardWide(Context context, View logCard) {
        if (!(logCard instanceof MaterialCardView)) {
            return;
        }
        LinearLayout inner = TabletUiHelper.getCardInnerLinear((MaterialCardView) logCard);
        if (inner == null || inner.getChildCount() < 3) {
            return;
        }
        List<View> children = TabletUiHelper.extractChildren(inner);
        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams headLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f);
        headLp.setMarginEnd(ExtraSettingsUi.dp(context, 16));
        row.addView(children.get(0), headLp);

        LinearLayout.LayoutParams spinLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f);
        spinLp.setMarginEnd(ExtraSettingsUi.dp(context, 12));
        row.addView(children.get(1), spinLp);

        row.addView(children.get(2), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        inner.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static void addItemsByIndices(LinearLayout target, List<View> source, int[] indices) {
        if (target == null) {
            return;
        }
        for (int idx : indices) {
            if (idx >= 0 && idx < source.size()) {
                ExtraSettingsUi.addSmallSpacing(target, source.get(idx));
            }
        }
    }

    private static void addItemsByIndicesWithRefresh(Context context, LinearLayout target, List<View> source, int[] indices) {
        if (target == null) {
            return;
        }
        for (int idx : indices) {
            if (idx >= 0 && idx < source.size()) {
                ExtraSettingsUi.addSmallSpacing(target, source.get(idx));
                if (idx == 4) {
                    addForceHighRefreshSwitch(context, target);
                }
            }
        }
    }

    /** 竖屏分支专用：仅在非宽屏模式下紧贴「刷新率」下方插入实验性强制高刷开关，避免打乱横屏子视图索引。 */
    public static void addForceHighRefreshSwitchIfPortrait(Context context, LinearLayout target) {
        if (context == null || target == null || ExtraSettingsUi.isWideLayout(context)) {
            return;
        }
        addForceHighRefreshSwitch(context, target);
    }

    /** 1:1 复刻 SettingsPage.smali#addSwitchRow 的原生卡片开关样式。 */
    public static MaterialCardView buildNativeSwitchCard(
        final Context context,
        int iconRes,
        String titleText,
        String descText,
        boolean checked,
        android.widget.CompoundButton.OnCheckedChangeListener listener
    ) {
        MaterialCardView rowCard = ExtraSettingsUi.clickableCard(context);
        rowCard.setCardBackgroundColor(ExtraSettingsUi.COLOR_SURFACE_VARIANT);
        rowCard.setStrokeWidth(0);
        rowCard.setRadius(ExtraSettingsUi.dp(context, 16));

        LinearLayout content = ExtraSettingsUi.cardContent(context, rowCard);
        int ph = ExtraSettingsUi.dp(context, 14);
        int pv = ExtraSettingsUi.dp(context, 12);
        content.setPadding(ph, pv, ph, pv);

        LinearLayout row = ExtraSettingsUi.horizontal(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(ExtraSettingsUi.icon(context, iconRes, ExtraSettingsUi.COLOR_ON_SURFACE_VARIANT, 22));

        LinearLayout textCol = ExtraSettingsUi.vertical(context);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(ExtraSettingsUi.dp(context, 12));
        tLp.setMarginEnd(ExtraSettingsUi.dp(context, 12));
        row.addView(textCol, tLp);

        textCol.addView(ExtraSettingsUi.text(context, titleText, 15f, ExtraSettingsUi.COLOR_ON_SURFACE, android.graphics.Typeface.BOLD));
        if (descText != null && !descText.isEmpty()) {
            TextView desc = ExtraSettingsUi.caption(context, descText);
            desc.setMaxLines(2);
            textCol.addView(desc);
        }

        final com.google.android.material.materialswitch.MaterialSwitch sw = new com.google.android.material.materialswitch.MaterialSwitch(context);
        sw.setChecked(checked);
        TabletThemeManager.tintSwitch(sw);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(row);
        rowCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.performClick();
            }
        });
        return rowCard;
    }

    public static void addForceHighRefreshSwitch(final Context context, LinearLayout target) {
        if (target == null) {
            return;
        }
        MaterialCardView card = buildNativeSwitchCard(
            context,
            R.drawable.ic_speed_24,
            TabletUiHelper.tr(context, "实验性强制高刷（1px LTPO 保活）", "實驗性強制高刷（1px LTPO 保活）", "Experimental force high refresh rate"),
            TabletUiHelper.tr(
                context,
                "通过底边 1px 透明保活条防止 LTPO 屏幕降频到 60Hz（默认关闭，会增加耗电与发热，建议仅在需要高刷时开启）",
                "透過底邊 1px 透明保活條防止 LTPO 螢幕降頻到 60Hz（預設關閉，會增加耗電與發熱）",
                "Keeps LTPO displays active with a 1px strip (default off; increases power/heat)"
            ),
            TabletDisplayRefreshHelper.isForceHighRefreshEnabled(context),
            new android.widget.CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                    TabletDisplayRefreshHelper.setForceHighRefreshEnabled(context, isChecked);
                    TabletHaptics.vibrateToggle(context);
                }
            }
        );
        ExtraSettingsUi.addSmallSpacing(target, card);
    }

    private static View extractTrailingInfoButton(View iconTitleRow) {
        if (!(iconTitleRow instanceof ViewGroup)) {
            return null;
        }
        ViewGroup row = (ViewGroup) iconTitleRow;
        if (row.getChildCount() >= 3) {
            View last = row.getChildAt(row.getChildCount() - 1);
            row.removeView(last);
            return last;
        }
        return null;
    }
}
