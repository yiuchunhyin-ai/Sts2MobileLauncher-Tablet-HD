package com.godot.game;

import android.content.Context;

public final class SteamWorkshopPreferences {
    public static int getConcurrentChunks(Context context) { return 4; }
    public static String getCustomDownloadBranch(Context context) { return ""; }
    public static String getDownloadBranchMode(Context context) { return ""; }
    public static String getDownloadGroup(Context context) { return ""; }
    public static boolean isAutoCheckUpdatesEnabled(Context context) { return true; }
    public static boolean isDirectAccessEnabled(Context context) { return false; }
    public static boolean isSupplyStationEnabled(Context context) { return true; }
    public static void setSupplyStationEnabled(Context context, boolean enabled) {}
}
