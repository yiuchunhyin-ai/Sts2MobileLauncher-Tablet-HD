package com.godot.game;

import android.content.Intent;

/**
 * 工坊 → 模组 的跨 Activity 切换：
 * 先把 GameSettingsActivity 拉回前台，让模组页在工坊窗口下方构建完成，
 * 延迟 160ms 再关闭工坊，避免「目标页未就绪 + 源页已消失」造成的空档、卡顿与列表重绑转圈。
 */
public final class TabletWorkshopExitHelper {
    private TabletWorkshopExitHelper() {
    }

    public static void bringLauncherAndFinish(final SteamWorkshopActivity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        try {
            TabletPageTransition.markCrossActivityFrom(3);
            TabletWorkshopWorkspaceLayout.markLeavingForNav(activity);
            Intent intent = new Intent(activity, GameSettingsActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            activity.startActivity(intent);
            activity.overridePendingTransition(0, 0);
            activity.getWindow().getDecorView().postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                            activity.finish();
                            activity.overridePendingTransition(0, 0);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }, 160L);
        } catch (Throwable t) {
            try {
                activity.finish();
            } catch (Throwable ignored) {
            }
        }
    }
}
