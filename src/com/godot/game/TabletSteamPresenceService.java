package com.godot.game;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.json.JSONObject;

/**
 * 独立的 Steam 在线状态与游玩时间同步前台服务（参考 SlayTheAmethystModded SteamGamePresenceService）：
 * - 与 Steam 云存档完全解耦：即使断网/顶号/Token 过期也绝不阻塞游戏启动或破坏本地存档；
 * - 复用 APK 已内置的 JavaSteam 协议栈与 SteamAuthStore 的 RefreshToken；
 * - 游戏启动期间发送 CMsgClientChangeStatus(Online) + CMsgClientGamesPlayed(2868840)，
 *   让 Steam 好友列表显示「正在玩」并真实累计 Steam 游玩时长；
 * - 监听 PlayingSessionStateCallback 检测 PC/其他设备顶号冲突；
 * - 退出游戏时发送空 GamesPlayed 清除状态并累计本地会话时长。
 */
public final class TabletSteamPresenceService extends Service {
    private static final String TAG = "Sts2SteamPresence";
    private static final long STS2_APP_ID = 2868840L;
    private static final String CHANNEL_ID = "sts2_steam_presence";
    private static final int NOTIF_ID = 41208;
    private static final String ACTION_START = "com.godot.game.action.STEAM_PRESENCE_START";
    private static final String ACTION_STOP = "com.godot.game.action.STEAM_PRESENCE_STOP";

    private static final String PREFS = "tablet_steam_presence";
    private static final String KEY_ENABLED = "steam_playtime_sync_enabled";
    private static final String KEY_TOTAL_PLAY_MS = "local_total_play_ms";
    private static final String KEY_LAST_SESSION_MS = "last_session_ms";
    private static final String KEY_LAST_PLAY_AT_MS = "last_play_at_ms";
    private static final String KEY_LAST_STATE = "last_state";
    private static final String KEY_LAST_ERROR = "last_error";
    private static final String KEY_BLOCKED = "playing_session_blocked";

    private static final long[] RETRY_DELAYS_MS = { 10000L, 30000L, 60000L, 120000L, 180000L };

    private final AtomicBoolean stopRequested = new AtomicBoolean(false);
    private volatile Thread workerThread;
    private volatile long sessionStartElapsedMs = 0L;
    private volatile boolean sessionRecorded = false;

    public interface TestCallback {
        void onComplete(boolean success, String message);
    }

    public static final class LocalStats {
        public final boolean enabled;
        public final long totalPlayMs;
        public final long lastSessionMs;
        public final long lastPlayAtMs;
        public final String lastState;
        public final String lastError;
        public final boolean blocked;

        LocalStats(boolean enabled, long totalPlayMs, long lastSessionMs, long lastPlayAtMs,
                   String lastState, String lastError, boolean blocked) {
            this.enabled = enabled;
            this.totalPlayMs = totalPlayMs;
            this.lastSessionMs = lastSessionMs;
            this.lastPlayAtMs = lastPlayAtMs;
            this.lastState = lastState == null ? "IDLE" : lastState;
            this.lastError = lastError == null ? "" : lastError;
            this.blocked = blocked;
        }
    }

    public static boolean isEnabled(Context context) {
        if (context == null) {
            return false;
        }
        try {
            return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        if (context == null) {
            return;
        }
        try {
            context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply();
        } catch (Throwable ignored) {
        }
    }

    public static LocalStats readStats(Context context) {
        if (context == null) {
            return new LocalStats(false, 0L, 0L, 0L, "IDLE", "", false);
        }
        try {
            SharedPreferences sp = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            return new LocalStats(
                sp.getBoolean(KEY_ENABLED, false),
                sp.getLong(KEY_TOTAL_PLAY_MS, 0L),
                sp.getLong(KEY_LAST_SESSION_MS, 0L),
                sp.getLong(KEY_LAST_PLAY_AT_MS, 0L),
                sp.getString(KEY_LAST_STATE, "IDLE"),
                sp.getString(KEY_LAST_ERROR, ""),
                sp.getBoolean(KEY_BLOCKED, false)
            );
        } catch (Throwable ignored) {
            return new LocalStats(false, 0L, 0L, 0L, "IDLE", "", false);
        }
    }

    public static void recordLocalSession(Context context, long durationMs) {
        if (context == null || durationMs < 5000L) {
            return;
        }
        try {
            SharedPreferences sp = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            long total = sp.getLong(KEY_TOTAL_PLAY_MS, 0L) + durationMs;
            sp.edit()
                .putLong(KEY_TOTAL_PLAY_MS, total)
                .putLong(KEY_LAST_SESSION_MS, durationMs)
                .putLong(KEY_LAST_PLAY_AT_MS, System.currentTimeMillis())
                .apply();
        } catch (Throwable ignored) {
        }
    }

    private static volatile long gameActiveStartElapsedMs = 0L;

    /** GodotApp.onCreate 调用：始终记录本地游玩计时；仅在开关开启且凭证齐全时启动 Steam CM 前台服务。 */
    public static void startIfEnabled(Context context) {
        if (context == null) {
            return;
        }
        final Context appCtx = context.getApplicationContext();
        gameActiveStartElapsedMs = SystemClock.elapsedRealtime();
        if (!isEnabled(appCtx)) {
            writeStatus(appCtx, "DISABLED", "", false);
            return;
        }
        AuthMaterialLite auth = readAuthMaterialReflect(appCtx);
        if (auth == null || TextUtils.isEmpty(auth.accountName) || TextUtils.isEmpty(auth.refreshToken)) {
            writeStatus(appCtx, "SKIPPED_NO_AUTH", "未登录 Steam 或凭证不完整", false);
            return;
        }
        try {
            Intent intent = new Intent(appCtx, TabletSteamPresenceService.class);
            intent.setAction(ACTION_START);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appCtx.startForegroundService(intent);
            } else {
                appCtx.startService(intent);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Failed to start TabletSteamPresenceService", t);
            writeStatus(appCtx, "FAILED", t.getMessage() != null ? t.getMessage() : t.toString(), false);
        }
    }

    /** GodotApp.onDestroy 调用：结算本地游玩时长并安全停止 Steam CM 会话。 */
    public static void stop(Context context) {
        if (context == null) {
            return;
        }
        final Context appCtx = context.getApplicationContext();
        if (gameActiveStartElapsedMs > 0L) {
            long dur = SystemClock.elapsedRealtime() - gameActiveStartElapsedMs;
            gameActiveStartElapsedMs = 0L;
            recordLocalSession(appCtx, dur);
        }
        try {
            appCtx.stopService(new Intent(appCtx, TabletSteamPresenceService.class));
        } catch (Throwable ignored) {
        }
    }

    /** 供游戏页「测试连接」按钮使用：一次性短连测试 Steam CM 登录是否可用（不占用游玩状态）。 */
    public static void testConnectionAsync(final Context context, final TestCallback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        if (context == null) {
            return;
        }
        final Context appCtx = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                AuthMaterialLite auth = readAuthMaterialReflect(appCtx);
                if (auth == null || TextUtils.isEmpty(auth.accountName) || TextUtils.isEmpty(auth.refreshToken)) {
                    writeStatus(appCtx, "TEST_FAILED", "未检测到有效的 Steam 登录凭证", false);
                    main.post(() -> {
                        if (callback != null) {
                            callback.onComplete(false, "未检测到有效的 Steam 登录凭证，请先在 Steam 账号页登录。");
                        }
                    });
                    return;
                }
                JavaSteamBridge bridge = null;
                try {
                    long t0 = SystemClock.elapsedRealtime();
                    bridge = new JavaSteamBridge(auth.accountName, auth.refreshToken);
                    String err = bridge.connectAndLogOn(20000L);
                    long elapsed = SystemClock.elapsedRealtime() - t0;
                    if (err == null) {
                        writeStatus(appCtx, "TEST_OK", "", bridge.playingSessionBlocked);
                        final String msg = "连接 Steam CM 成功（" + elapsed + "ms）\n账号：" + auth.accountName
                            + (bridge.playingSessionBlocked ? "\n提示：检测到其他设备正在游玩 Steam 游戏。" : "\n状态：可正常同步游玩时间。");
                        main.post(() -> {
                            if (callback != null) {
                                callback.onComplete(true, msg);
                            }
                        });
                    } else {
                        writeStatus(appCtx, "TEST_FAILED", err, false);
                        final String msg = "连接失败（" + elapsed + "ms）：\n" + err;
                        main.post(() -> {
                            if (callback != null) {
                                callback.onComplete(false, msg);
                            }
                        });
                    }
                } catch (Throwable t) {
                    String err = t.getMessage() != null ? t.getMessage() : t.toString();
                    writeStatus(appCtx, "TEST_FAILED", err, false);
                    main.post(() -> {
                        if (callback != null) {
                            callback.onComplete(false, "测试异常：\n" + err);
                        }
                    });
                } finally {
                    if (bridge != null) {
                        bridge.closeQuietly(false);
                    }
                }
            }
        }, "sts2-steam-presence-test").start();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : "";
        if (ACTION_STOP.equals(action)) {
            stopRequested.set(true);
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        startForegroundSafe("正在同步 Steam 游玩时间…");
        if (workerThread != null && workerThread.isAlive()) {
            return START_NOT_STICKY;
        }
        stopRequested.set(false);
        sessionStartElapsedMs = SystemClock.elapsedRealtime();
        sessionRecorded = false;
        Thread t = new Thread(this::runLoop, "sts2-steam-presence-svc");
        workerThread = t;
        t.start();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        stopRequested.set(true);
        if (!sessionRecorded && sessionStartElapsedMs > 0L) {
            sessionRecorded = true;
            recordLocalSession(this, SystemClock.elapsedRealtime() - sessionStartElapsedMs);
        }
        Thread t = workerThread;
        if (t != null) {
            t.interrupt();
        }
        super.onDestroy();
    }

    private void runLoop() {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        } catch (Throwable ignored) {
        }
        Context appCtx = getApplicationContext();
        int retryIdx = 0;
        while (!stopRequested.get()) {
            AuthMaterialLite auth = readAuthMaterialReflect(appCtx);
            if (auth == null || TextUtils.isEmpty(auth.accountName) || TextUtils.isEmpty(auth.refreshToken)) {
                writeStatus(appCtx, "SKIPPED_NO_AUTH", "Steam 登录凭证已失效", false);
                break;
            }
            JavaSteamBridge bridge = null;
            try {
                writeStatus(appCtx, "CONNECTING", "", false);
                bridge = new JavaSteamBridge(auth.accountName, auth.refreshToken);
                String err = bridge.connectAndLogOn(25000L);
                if (err != null) {
                    throw new IllegalStateException(err);
                }
                if (stopRequested.get()) {
                    break;
                }
                bridge.setPersonaOnline();
                bridge.sendGamesPlayed(STS2_APP_ID);
                retryIdx = 0;
                writeStatus(appCtx, bridge.playingSessionBlocked ? "BLOCKED" : "RUNNING", "", bridge.playingSessionBlocked);
                updateNotification(bridge.playingSessionBlocked
                    ? "Steam 检测到其他设备正在游玩（已暂停上报）"
                    : "正在同步杀戮尖塔 2 游玩时间");

                long lastKeepAlive = SystemClock.elapsedRealtime();
                while (!stopRequested.get() && !bridge.disconnected) {
                    bridge.pumpCallbacks(1000L);
                    long now = SystemClock.elapsedRealtime();
                    if (now - lastKeepAlive >= 45000L) {
                        lastKeepAlive = now;
                        if (bridge.playingSessionBlocked) {
                            writeStatus(appCtx, "BLOCKED", "检测到其他设备正在游玩 Steam 游戏", true);
                        } else {
                            writeStatus(appCtx, "RUNNING", "", false);
                        }
                    }
                }
            } catch (Throwable t) {
                if (stopRequested.get() || Thread.currentThread().isInterrupted()) {
                    break;
                }
                String msg = t.getMessage() != null ? t.getMessage() : t.toString();
                Log.w(TAG, "Presence loop error: " + msg);
                writeStatus(appCtx, "RETRYING", msg, false);
            } finally {
                if (bridge != null) {
                    bridge.closeQuietly(true);
                }
            }
            if (stopRequested.get()) {
                break;
            }
            long delay = RETRY_DELAYS_MS[Math.min(retryIdx, RETRY_DELAYS_MS.length - 1)];
            retryIdx++;
            try {
                Thread.sleep(delay);
            } catch (InterruptedException ie) {
                break;
            }
        }
        writeStatus(appCtx, "STOPPED", "", false);
        try {
            stopForeground(true);
        } catch (Throwable ignored) {
        }
        stopSelf();
    }

    private void startForegroundSafe(String contentText) {
        try {
            ensureChannel();
            Notification n = buildNotification(contentText);
            startForeground(NOTIF_ID, n);
        } catch (Throwable t) {
            Log.w(TAG, "startForeground failed", t);
        }
    }

    private void updateNotification(String contentText) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.notify(NOTIF_ID, buildNotification(contentText));
            }
        } catch (Throwable ignored) {
        }
    }

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Steam 游玩时间同步", NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("在游戏运行期间同步 Steam 在线状态与游玩时间");
                nm.createNotificationChannel(ch);
            }
        }
    }

    private Notification buildNotification(String text) {
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_sync_24)
            .setContentTitle("杀戮尖塔2 HD")
            .setContentText(text)
            .setOngoing(true);
        return b.build();
    }

    private static void writeStatus(Context context, String state, String error, boolean blocked) {
        if (context == null) {
            return;
        }
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_STATE, state == null ? "IDLE" : state)
                .putString(KEY_LAST_ERROR, error == null ? "" : error)
                .putBoolean(KEY_BLOCKED, blocked)
                .apply();
            File dir = new File(context.getFilesDir(), "steam_presence");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            JSONObject obj = new JSONObject();
            obj.put("state", state);
            obj.put("error", error == null ? "" : error);
            obj.put("blocked", blocked);
            obj.put("updatedAtMs", System.currentTimeMillis());
            File tmp = new File(dir, "status.json.tmp");
            File target = new File(dir, "status.json");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(obj.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (target.exists()) {
                target.delete();
            }
            tmp.renameTo(target);
        } catch (Throwable ignored) {
        }
    }

    private static final class AuthMaterialLite {
        final String accountName;
        final String refreshToken;

        AuthMaterialLite(String accountName, String refreshToken) {
            this.accountName = accountName;
            this.refreshToken = refreshToken;
        }
    }

    private static AuthMaterialLite readAuthMaterialReflect(Context context) {
        try {
            Class<?> store = Class.forName("com.godot.game.steam.auth.SteamAuthStore");
            Method read = store.getMethod("readAuthMaterial", Context.class);
            Object mat = read.invoke(null, context);
            if (mat == null) {
                return null;
            }
            String user = String.valueOf(mat.getClass().getField("accountName").get(mat));
            String token = String.valueOf(mat.getClass().getField("refreshToken").get(mat));
            if ("null".equals(user) || "null".equals(token)) {
                return null;
            }
            return new AuthMaterialLite(user.trim(), token.trim());
        } catch (Throwable t) {
            Log.w(TAG, "readAuthMaterial failed", t);
            return null;
        }
    }

    /** 最小化 JavaSteam 反射桥：零编译期桩依赖，直接调用 APK 已内置的 SteamClient/SteamUser/SteamFriends。 */
    private static final class JavaSteamBridge {
        private final String username;
        private final String refreshToken;

        private Object steamClient;
        private Object steamUser;
        private Object steamFriends;
        private Method getCallbackMethod;
        private Method waitForCallbackMethod;
        private Method sendMethod;
        private Method disconnectMethod;

        volatile boolean connected = false;
        volatile boolean loggedOn = false;
        volatile boolean disconnected = false;
        volatile boolean playingSessionBlocked = false;
        volatile String logOnError = null;

        private Class<?> clsConnected;
        private Class<?> clsDisconnected;
        private Class<?> clsLoggedOn;
        private Class<?> clsPlayingState;

        JavaSteamBridge(String username, String refreshToken) {
            this.username = username;
            this.refreshToken = refreshToken;
        }

        String connectAndLogOn(long timeoutMs) throws Exception {
            Class<?> clsClient = Class.forName("in.dragonbra.javasteam.steam.steamclient.SteamClient");
            Class<?> clsUser = Class.forName("in.dragonbra.javasteam.steam.handlers.steamuser.SteamUser");
            Class<?> clsFriends = Class.forName("in.dragonbra.javasteam.steam.handlers.steamfriends.SteamFriends");
            Class<?> clsIClientMsg = Class.forName("in.dragonbra.javasteam.base.IClientMsg");
            clsConnected = Class.forName("in.dragonbra.javasteam.steam.steamclient.callbacks.ConnectedCallback");
            clsDisconnected = Class.forName("in.dragonbra.javasteam.steam.steamclient.callbacks.DisconnectedCallback");
            clsLoggedOn = Class.forName("in.dragonbra.javasteam.steam.handlers.steamuser.callback.LoggedOnCallback");
            clsPlayingState = Class.forName("in.dragonbra.javasteam.steam.handlers.steamuser.callback.PlayingSessionStateCallback");

            steamClient = clsClient.getConstructor().newInstance();
            Method getHandler = clsClient.getMethod("getHandler", Class.class);
            steamUser = getHandler.invoke(steamClient, clsUser);
            steamFriends = getHandler.invoke(steamClient, clsFriends);
            getCallbackMethod = clsClient.getMethod("getCallback");
            waitForCallbackMethod = clsClient.getMethod("waitForCallback", long.class);
            sendMethod = clsClient.getMethod("send", clsIClientMsg);
            disconnectMethod = clsClient.getMethod("disconnect");

            clsClient.getMethod("connect").invoke(steamClient);
            long deadline = SystemClock.elapsedRealtime() + timeoutMs;
            while (SystemClock.elapsedRealtime() < deadline && !disconnected) {
                pumpCallbacks(500L);
                if (loggedOn) {
                    return null;
                }
                if (logOnError != null) {
                    return logOnError;
                }
            }
            return disconnected ? "连接被 Steam 服务器断开" : "连接 Steam CM 超时";
        }

        void pumpCallbacks(long waitMs) {
            try {
                Object cb = waitForCallbackMethod.invoke(steamClient, waitMs);
                while (cb != null) {
                    handleCallback(cb);
                    cb = getCallbackMethod.invoke(steamClient);
                }
            } catch (Throwable ignored) {
            }
        }

        private void handleCallback(Object cb) {
            if (cb == null) {
                return;
            }
            if (clsConnected.isInstance(cb)) {
                connected = true;
                try {
                    Class<?> clsDetails = Class.forName("in.dragonbra.javasteam.steam.handlers.steamuser.LogOnDetails");
                    Object details = clsDetails.getConstructor().newInstance();
                    clsDetails.getMethod("setUsername", String.class).invoke(details, username);
                    clsDetails.getMethod("setAccessToken", String.class).invoke(details, refreshToken);
                    clsDetails.getMethod("setShouldRememberPassword", boolean.class).invoke(details, false);
                    // 独立 loginID 避免与云存档短连接互相踢下线
                    clsDetails.getMethod("setLoginID", Integer.class).invoke(details, Integer.valueOf(0x53545332));
                    steamUser.getClass().getMethod("logOn", clsDetails).invoke(steamUser, details);
                } catch (Throwable t) {
                    logOnError = "登录请求构建失败：" + (t.getMessage() != null ? t.getMessage() : t.toString());
                }
            } else if (clsDisconnected.isInstance(cb)) {
                disconnected = true;
            } else if (clsLoggedOn.isInstance(cb)) {
                try {
                    Object res = cb.getClass().getMethod("getResult").invoke(cb);
                    String name = String.valueOf(res);
                    if ("OK".equals(name)) {
                        loggedOn = true;
                    } else {
                        logOnError = "Steam 登录返回：" + name;
                    }
                } catch (Throwable t) {
                    logOnError = "解析登录回调失败";
                }
            } else if (clsPlayingState.isInstance(cb)) {
                try {
                    Object blockedObj = cb.getClass().getMethod("getPlayingBlocked").invoke(cb);
                    playingSessionBlocked = Boolean.TRUE.equals(blockedObj);
                } catch (Throwable ignored) {
                }
            }
        }

        void setPersonaOnline() {
            try {
                Class<?> clsPersona = Class.forName("in.dragonbra.javasteam.enums.EPersonaState");
                Object online = clsPersona.getField("Online").get(null);
                steamFriends.getClass().getMethod("setPersonaState", clsPersona).invoke(steamFriends, online);
            } catch (Throwable t) {
                Log.w(TAG, "setPersonaOnline skipped", t);
            }
        }

        void sendGamesPlayed(long appId) throws Exception {
            Class<?> clsEMsg = Class.forName("in.dragonbra.javasteam.enums.EMsg");
            Object emsg = clsEMsg.getField("ClientGamesPlayedWithDataBlob").get(null);
            Class<?> clsMsg = Class.forName("in.dragonbra.javasteam.protobufs.steamclient.SteammessagesClientserver$CMsgClientGamesPlayed");
            Class<?> clsMsgBuilder = Class.forName("in.dragonbra.javasteam.protobufs.steamclient.SteammessagesClientserver$CMsgClientGamesPlayed$Builder");
            Class<?> clsGame = Class.forName("in.dragonbra.javasteam.protobufs.steamclient.SteammessagesClientserver$CMsgClientGamesPlayed$GamePlayed");
            Class<?> clsProto = Class.forName("in.dragonbra.javasteam.base.ClientMsgProtobuf");

            Constructor<?> ctor = clsProto.getConstructor(Class.class, clsEMsg);
            Object packet = ctor.newInstance(clsMsg, emsg);
            Object body = clsProto.getMethod("getBody").invoke(packet);
            if (appId > 0L) {
                Object gameBuilder = clsGame.getMethod("newBuilder").invoke(null);
                gameBuilder.getClass().getMethod("setGameId", long.class).invoke(gameBuilder, appId);
                Object game = gameBuilder.getClass().getMethod("build").invoke(gameBuilder);
                clsMsgBuilder.getMethod("addGamesPlayed", clsGame).invoke(body, game);
            }
            sendMethod.invoke(steamClient, packet);
        }

        void closeQuietly(boolean clearGame) {
            if (clearGame && loggedOn && !disconnected) {
                try {
                    sendGamesPlayed(0L);
                    Thread.sleep(180L);
                } catch (Throwable ignored) {
                }
            }
            try {
                if (disconnectMethod != null && steamClient != null) {
                    disconnectMethod.invoke(steamClient);
                }
            } catch (Throwable ignored) {
            }
        }
    }
}
