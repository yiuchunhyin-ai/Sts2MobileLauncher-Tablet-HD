package com.godot.game;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Keeps Workshop downloads alive in the background when the user navigates away
 * from SteamWorkshopActivity and exposes progress + quick actions in the system shade.
 */
public final class TabletWorkshopDownloadService extends Service
    implements TabletWorkshopDownloadManager.DownloadObserver {

    public static final String EXTRA_OPEN_DOWNLOADS = "open_downloads";
    private static final String ACTION_PAUSE_ALL = "com.godot.game.action.WS_PAUSE_ALL";
    private static final String ACTION_CANCEL_ALL = "com.godot.game.action.WS_CANCEL_ALL";
    private static final String CHANNEL_ID = "workshop_downloads";
    private static final int NOTIFICATION_ID = 0x5753444C;
    private static final int SUMMARY_NOTIFICATION_ID = 0x5753444D;
    private static final long MIN_UPDATE_INTERVAL_MS = 650L;

    private TabletWorkshopDownloadManager manager;
    private NotificationManager notificationManager;
    private boolean foregroundStarted = false;
    private long lastNotificationUpdateMs = 0L;
    private boolean sawActiveWork = false;

    public static void ensureStarted(Context context) {
        if (context == null) {
            return;
        }
        Context app = context.getApplicationContext();
        Intent intent = new Intent(app, TabletWorkshopDownloadService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                app.startForegroundService(intent);
            } else {
                app.startService(intent);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        ensureNotificationChannel();
        manager = TabletWorkshopDownloadManager.getInstance(this);
        promoteForeground(manager.getSnapshot());
        manager.addObserver(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && manager != null) {
            String action = intent.getAction();
            if (ACTION_PAUSE_ALL.equals(action)) {
                manager.pauseAll();
            } else if (ACTION_CANCEL_ALL.equals(action)) {
                manager.cancelAllActive();
            }
        }
        if (manager != null) {
            TabletWorkshopDownloadManager.ManagerSnapshot snap = manager.getSnapshot();
            promoteForeground(snap);
            if (!snap.anyActiveWork) {
                stopServiceCleanly(snap);
            }
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (manager != null) {
            manager.removeObserver(this);
        }
        foregroundStarted = false;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDownloadSnapshotChanged(TabletWorkshopDownloadManager.ManagerSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        if (snapshot.anyActiveWork) {
            sawActiveWork = true;
            long now = System.currentTimeMillis();
            if (!foregroundStarted || (now - lastNotificationUpdateMs >= MIN_UPDATE_INTERVAL_MS)) {
                lastNotificationUpdateMs = now;
                Notification notif = buildProgressNotification(snapshot);
                if (!foregroundStarted) {
                    promoteWithNotification(notif);
                } else if (notificationManager != null) {
                    try {
                        notificationManager.notify(NOTIFICATION_ID, notif);
                    } catch (Exception ignored) {
                    }
                }
            }
        } else {
            stopServiceCleanly(snapshot);
        }
    }

    @Override
    public void onModImported(String publishedFileId, String importedName, String fileNotice) {
    }

    @Override
    public void onDownloadMessage(String message) {
    }

    private void promoteForeground(TabletWorkshopDownloadManager.ManagerSnapshot snapshot) {
        if (foregroundStarted) {
            return;
        }
        promoteWithNotification(buildProgressNotification(snapshot));
    }

    private void promoteWithNotification(Notification notification) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
            foregroundStarted = true;
        } catch (Exception ignored) {
        }
    }

    private void stopServiceCleanly(TabletWorkshopDownloadManager.ManagerSnapshot snapshot) {
        if (sawActiveWork && snapshot != null && (snapshot.completedCount > 0 || snapshot.failedCount > 0 || snapshot.conflictCount > 0)) {
            postCompletionSummary(snapshot);
            sawActiveWork = false;
        }
        try {
            if (Build.VERSION.SDK_INT >= 24) {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
        } catch (Exception ignored) {
        }
        foregroundStarted = false;
        stopSelf();
    }

    private void postCompletionSummary(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
        if (notificationManager == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) {
            return;
        }
        StringBuilder body = new StringBuilder();
        if (snap.completedCount > 0) {
            body.append(TabletUiHelper.tr(this, "已完成 " + snap.completedCount + " 个", "已完成 " + snap.completedCount + " 個", snap.completedCount + " installed"));
        }
        if (snap.conflictCount > 0) {
            if (body.length() > 0) body.append(" · ");
            body.append(TabletUiHelper.tr(this, snap.conflictCount + " 个冲突待处理", snap.conflictCount + " 個衝突待處理", snap.conflictCount + " conflict(s)"));
        }
        if (snap.failedCount > 0) {
            if (body.length() > 0) body.append(" · ");
            body.append(TabletUiHelper.tr(this, snap.failedCount + " 个失败", snap.failedCount + " 個失敗", snap.failedCount + " failed"));
        }
        if (body.length() == 0) {
            return;
        }
        Notification.Builder builder = createBuilder();
        builder.setSmallIcon(R.drawable.ic_download_24)
            .setContentTitle(TabletUiHelper.tr(this, "创意工坊任务已结束", "創意工坊任務已結束", "Workshop downloads finished"))
            .setContentText(body.toString())
            .setAutoCancel(true)
            .setContentIntent(createOpenDownloadsIntent());
        try {
            notificationManager.notify(SUMMARY_NOTIFICATION_ID, builder.build());
        } catch (Exception ignored) {
        }
    }

    private Notification buildProgressNotification(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
        int active = snap != null ? snap.activeCount : 0;
        int queued = snap != null ? snap.queuedCount : 0;
        int total = active + queued;
        String title = total > 0
            ? TabletUiHelper.tr(
                this,
                "创意工坊下载中（活跃 " + active + " / 排队 " + queued + "）",
                "創意工坊下載中（活躍 " + active + " / 排隊 " + queued + "）",
                "Downloading Workshop (" + active + " active / " + queued + " queued)"
            )
            : TabletUiHelper.tr(this, "创意工坊后台同步", "創意工坊背景同步", "Workshop background sync");

        String text = buildPrimaryTaskSummary(snap);
        int overall = snap != null ? snap.overallPercent : 0;
        boolean indeterminate = total == 0 || (snap != null && snap.activeCount > 0 && overall == 0);

        Notification.Builder builder = createBuilder();
        builder.setSmallIcon(R.drawable.ic_download_24)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, overall, indeterminate)
            .setContentIntent(createOpenDownloadsIntent());

        if (total > 0) {
            builder.addAction(
                R.drawable.ic_ms_block_24,
                TabletUiHelper.tr(this, "全部暂停", "全部暫停", "Pause All"),
                createServiceActionIntent(ACTION_PAUSE_ALL, 1)
            );
            builder.addAction(
                R.drawable.ic_close_24,
                TabletUiHelper.tr(this, "全部取消", "全部取消", "Cancel All"),
                createServiceActionIntent(ACTION_CANCEL_ALL, 2)
            );
        }
        return builder.build();
    }

    private String buildPrimaryTaskSummary(TabletWorkshopDownloadManager.ManagerSnapshot snap) {
        if (snap == null || snap.tasks.isEmpty()) {
            return TabletUiHelper.tr(this, "准备任务队列...", "準備任務佇列...", "Preparing queue...");
        }
        TabletWorkshopDownloadManager.TaskSnapshot primary = null;
        for (TabletWorkshopDownloadManager.TaskSnapshot t : snap.tasks) {
            if (t.state.isRunning()) {
                primary = t;
                break;
            }
        }
        if (primary == null) {
            return TabletUiHelper.tr(this, "等待调度...", "等待排程...", "Waiting...");
        }
        StringBuilder sb = new StringBuilder(primary.title);
        if (!primary.indeterminate) {
            sb.append(" · ").append(primary.percent).append("%");
        }
        String speed = TabletWorkshopDownloadManager.formatSpeed(snap.totalBytesPerSec);
        if (!speed.isEmpty()) {
            sb.append(" · ").append(speed);
        }
        return sb.toString();
    }

    @SuppressWarnings("deprecation")
    private Notification.Builder createBuilder() {
        if (Build.VERSION.SDK_INT >= 26) {
            return new Notification.Builder(this, CHANNEL_ID);
        }
        return new Notification.Builder(this);
    }

    private void ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < 26 || notificationManager == null) {
            return;
        }
        NotificationChannel ch = new NotificationChannel(
            CHANNEL_ID,
            TabletUiHelper.tr(this, "创意工坊下载", "創意工坊下載", "Workshop Downloads"),
            NotificationManager.IMPORTANCE_LOW
        );
        ch.setShowBadge(false);
        notificationManager.createNotificationChannel(ch);
    }

    private PendingIntent createOpenDownloadsIntent() {
        Intent i = new Intent(this, SteamWorkshopActivity.class);
        i.putExtra(EXTRA_OPEN_DOWNLOADS, true);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getActivity(this, 100, i, flags);
    }

    private PendingIntent createServiceActionIntent(String action, int reqCode) {
        Intent i = new Intent(this, TabletWorkshopDownloadService.class);
        i.setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getService(this, reqCode, i, flags);
    }
}
