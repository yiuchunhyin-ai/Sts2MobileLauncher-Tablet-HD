using System;
using System.Threading;
using HarmonyLib;

namespace STS2DesktopCompat;

/// <summary>
/// 桌面版 MOD 底层运行时兼容增强入口（独立于游戏版本与 sts2.dll）：
/// - 在 STS2Mobile.ModEntry.Apply() / OfflineBootstrap.Apply() 早期通过无硬依赖反射自动拉起；
/// - 可通过 launcher/disable_desktop_compat.flag 一键关闭；
/// - 每个模块独立 try/catch 隔离，任一模块受 ROM 限制不影响游戏启动。
/// </summary>
public static class DesktopCompatBootstrap
{
    private const string KillSwitchFlag = "disable_desktop_compat.flag";
    private const string DisablePathShimFlag = "disable_path_shim.flag";
    private static int _initialized;
    private static Harmony _harmony;

    public static bool IsInitialized => Volatile.Read(ref _initialized) == 1;

    public static void Initialize()
    {
        if (Interlocked.Exchange(ref _initialized, 1) != 0)
            return;

        DesktopCompatLogger.ResetForNewSession();
        if (DesktopCompatLogger.LauncherFlagExists(KillSwitchFlag))
        {
            DesktopCompatLogger.Log("Bootstrap", $"Disabled by launcher/{KillSwitchFlag}.");
            return;
        }

        DesktopCompatLogger.Log("Bootstrap", $"ACTIVE build=v1.6.2-dc filesDir={DesktopCompatLogger.FilesDir}");

        try
        {
            AssemblyResolveArbitrator.Install();
        }
        catch (Exception ex)
        {
            DesktopCompatLogger.Log("Bootstrap", $"AssemblyResolveArbitrator failed: {ex.Message}");
        }

        try
        {
            DesktopNativeImportGuard.Install();
        }
        catch (Exception ex)
        {
            DesktopCompatLogger.Log("Bootstrap", $"DesktopNativeImportGuard failed: {ex.Message}");
        }

        bool wantPathShim = !DesktopCompatLogger.LauncherFlagExists(DisablePathShimFlag);
        if (wantPathShim)
        {
            try
            {
                _harmony = new Harmony("com.sts2pad.desktopcompat");
            }
            catch (Exception ex)
            {
                DesktopCompatLogger.Log("Bootstrap", $"Harmony init failed: {ex.Message}");
            }
        }

        if (_harmony != null && wantPathShim)
        {
            try
            {
                WindowsPathCompatPatches.Apply(_harmony);
            }
            catch (Exception ex)
            {
                DesktopCompatLogger.Log("Bootstrap", $"WindowsPathCompatPatches failed: {ex.Message}");
            }
        }
        else if (!wantPathShim)
        {
            DesktopCompatLogger.Log("Bootstrap", $"Path shim disabled by launcher/{DisablePathShimFlag}.");
        }
    }
}
