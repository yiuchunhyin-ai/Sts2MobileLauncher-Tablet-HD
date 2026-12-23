using System;
using System.Collections.Concurrent;
using System.Collections.Generic;
using System.Reflection;
using System.Runtime.InteropServices;

namespace STS2DesktopCompat;

/// <summary>
/// 桌面原生 P/Invoke 诊断与别名解析守卫：
/// - 自动监听用户 MOD 程序集加载并挂接 NativeLibrary.SetDllImportResolver；
/// - 映射安全的跨平台库别名（如 zstd.dll -> libzstd.so）；
/// - 对缺失的桌面专属原生库（user32 / kernel32 / winmm / steam_api64 等）记录精确日志，便于归因。
/// </summary>
public static class DesktopNativeImportGuard
{
    private static readonly string[] IgnoredPrefixes =
    {
        "System", "Microsoft", "GodotSharp", "0Harmony", "Mono", "mscorlib",
        "netstandard", "STS2Mobile", "STS2DesktopCompat", "sts2", "SteamKit2", "protobuf-net"
    };

    private static readonly Dictionary<string, string[]> SafeAliases = new Dictionary<string, string[]>(StringComparer.OrdinalIgnoreCase)
    {
        { "zstd", new[] { "libzstd.so", "libworkshop_zstd.so" } },
        { "zstd.dll", new[] { "libzstd.so", "libworkshop_zstd.so" } },
        { "libzstd", new[] { "libzstd.so" } },
        { "libzstd.dll", new[] { "libzstd.so" } },
        { "fmod", new[] { "libfmod.so" } },
        { "fmod.dll", new[] { "libfmod.so" } },
        { "fmodstudio", new[] { "libfmodstudio.so" } },
        { "fmodstudio.dll", new[] { "libfmodstudio.so" } }
    };

    private static readonly ConcurrentDictionary<string, byte> HookedAssemblies = new ConcurrentDictionary<string, byte>(StringComparer.OrdinalIgnoreCase);
    private static readonly ConcurrentDictionary<string, byte> LoggedMisses = new ConcurrentDictionary<string, byte>(StringComparer.OrdinalIgnoreCase);
    private static bool _installed;

    public static void Install()
    {
        if (_installed)
            return;
        _installed = true;
        AppDomain.CurrentDomain.AssemblyLoad += OnAssemblyLoad;
        DesktopCompatLogger.Log("NativeGuard", "Installed user mod DllImport diagnostic guard.");
    }

    public static bool IsUserModAssemblyName(string name)
    {
        if (string.IsNullOrWhiteSpace(name))
            return false;
        foreach (var prefix in IgnoredPrefixes)
        {
            if (name.StartsWith(prefix, StringComparison.OrdinalIgnoreCase))
                return false;
        }
        return true;
    }

    public static string[] LookupAliases(string libraryName)
    {
        if (string.IsNullOrWhiteSpace(libraryName))
            return Array.Empty<string>();
        return SafeAliases.TryGetValue(libraryName.Trim(), out var aliases) ? aliases : Array.Empty<string>();
    }

    private static void OnAssemblyLoad(object sender, AssemblyLoadEventArgs args)
    {
        try
        {
            var asm = args?.LoadedAssembly;
            if (asm == null || asm.IsDynamic)
                return;
            var name = asm.GetName().Name;
            if (!IsUserModAssemblyName(name))
                return;
            if (!HookedAssemblies.TryAdd(name, 1))
                return;
            NativeLibrary.SetDllImportResolver(asm, OnResolveDllImport);
        }
        catch (InvalidOperationException)
        {
            // MOD 已自行注册 DllImportResolver，尊重其行为
        }
        catch (Exception ex)
        {
            DesktopCompatLogger.Log("NativeGuard", $"Hook skipped: {ex.Message}");
        }
    }

    private static IntPtr OnResolveDllImport(string libraryName, Assembly assembly, DllImportSearchPath? searchPath)
    {
        if (string.IsNullOrWhiteSpace(libraryName))
            return IntPtr.Zero;

        var aliases = LookupAliases(libraryName);
        for (int i = 0; i < aliases.Length; i++)
        {
            if (NativeLibrary.TryLoad(aliases[i], assembly, searchPath, out var handle))
            {
                DesktopCompatLogger.Log("NativeGuard", $"Mapped '{libraryName}' -> '{aliases[i]}' for {assembly?.GetName().Name}");
                return handle;
            }
        }

        var key = $"{assembly?.GetName().Name}->{libraryName}";
        if (LoggedMisses.TryAdd(key, 1))
        {
            DesktopCompatLogger.Log("DllImportMiss", $"Mod '{assembly?.GetName().Name}' requested missing native library '{libraryName}'");
        }
        return IntPtr.Zero;
    }
}
