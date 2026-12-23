using System;
using System.Collections.Concurrent;
using System.Collections.Generic;
using System.IO;
using System.Reflection;

namespace STS2DesktopCompat;

/// <summary>
/// 统一托管程序集解析仲裁器：
/// 1) 优先把常见共享库（0Harmony / Mono.Cecil / MonoMod / System.Text.Json / ZstdSharp / GodotSharp 等）
///    的版本不匹配请求重定向到运行时已加载副本，杜绝双版本冲突导致的 FileLoadException / TypeLoadException；
/// 2) 扫描 MOD 目录（含多子包如 Downfall 的 extra_dlls）建立大小写不敏感索引，按需补齐引用程序集；
/// 3) 对确实缺失的桌面专属程序集记录清晰诊断日志。
/// </summary>
public static class AssemblyResolveArbitrator
{
    private static readonly HashSet<string> PinnedRuntimeLibraries = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
    {
        "0Harmony",
        "GodotSharp",
        "Mono.Cecil",
        "Mono.Cecil.Mdb",
        "Mono.Cecil.Pdb",
        "Mono.Cecil.Rocks",
        "MonoMod.Backports",
        "MonoMod.Core",
        "MonoMod.Iced",
        "MonoMod.ILHelpers",
        "MonoMod.Utils",
        "protobuf-net",
        "protobuf-net.Core",
        "SteamKit2",
        "System.Text.Json",
        "ZstdSharp",
        "STS2Mobile",
        "STS2DesktopCompat"
    };

    private static readonly ConcurrentDictionary<string, string> ModDllIndex = new ConcurrentDictionary<string, string>(StringComparer.OrdinalIgnoreCase);
    private static readonly ConcurrentDictionary<string, byte> MissingLogged = new ConcurrentDictionary<string, byte>(StringComparer.OrdinalIgnoreCase);
    private static bool _installed;
    private static bool _indexBuilt;
    private static readonly object IndexLock = new object();
    private static string _customModsRootOverride;

    [ThreadStatic]
    private static bool _inResolve;

    public static void Install(string customModsRootOverride = null)
    {
        if (!string.IsNullOrEmpty(customModsRootOverride))
        {
            _customModsRootOverride = customModsRootOverride;
            _indexBuilt = false;
            ModDllIndex.Clear();
        }
        if (_installed)
            return;
        _installed = true;
        AppDomain.CurrentDomain.AssemblyResolve += OnAssemblyResolve;
        DesktopCompatLogger.Log("AsmResolve", "Installed unified AssemblyResolve arbitrator.");
    }

    public static void ResetIndex()
    {
        lock (IndexLock)
        {
            _indexBuilt = false;
            ModDllIndex.Clear();
        }
    }

    public static Assembly ResolveAssemblyByName(string requestedFullName, Func<string, Assembly> loadedLookup = null)
    {
        if (string.IsNullOrWhiteSpace(requestedFullName))
            return null;

        AssemblyName req;
        try
        {
            req = new AssemblyName(requestedFullName);
        }
        catch
        {
            return null;
        }
        var simpleName = req.Name;
        if (string.IsNullOrWhiteSpace(simpleName))
            return null;

        // 1. 优先复用运行时已加载程序集（尤其是 pinned 核心库，忽略小版本差异）
        var alreadyLoaded = loadedLookup != null ? loadedLookup(simpleName) : FindLoadedAssembly(simpleName);
        if (alreadyLoaded != null)
        {
            if (PinnedRuntimeLibraries.Contains(simpleName))
            {
                return alreadyLoaded;
            }
            var loadedVer = alreadyLoaded.GetName().Version;
            if (req.Version == null || loadedVer == null || loadedVer >= req.Version)
            {
                return alreadyLoaded;
            }
        }

        // 2. 从 MOD 目录大小写不敏感索引查找（兼容 extra_dlls 与子目录依赖）
        EnsureModIndexBuilt();
        if (ModDllIndex.TryGetValue(simpleName, out var dllPath) && File.Exists(dllPath))
        {
            try
            {
                var asm = Assembly.LoadFrom(dllPath);
                DesktopCompatLogger.Log("AsmResolve", $"Resolved '{simpleName}' from mod path: {dllPath}");
                return asm;
            }
            catch (Exception ex)
            {
                DesktopCompatLogger.Log("AsmResolve", $"Failed loading '{dllPath}' for '{simpleName}': {ex.Message}");
            }
        }

        // 3. 记录确实缺失的常见桌面依赖，便于诊断精准归因
        if (MissingLogged.TryAdd(simpleName, 1))
        {
            DesktopCompatLogger.Log("AsmMiss", $"Missing assembly: {requestedFullName}");
        }
        return null;
    }

    private static Assembly OnAssemblyResolve(object sender, ResolveEventArgs args)
    {
        if (_inResolve)
            return null;
        _inResolve = true;
        try
        {
            return ResolveAssemblyByName(args?.Name);
        }
        catch (Exception ex)
        {
            DesktopCompatLogger.Log("AsmResolve", $"Unhandled error resolving '{args?.Name}': {ex.Message}");
            return null;
        }
        finally
        {
            _inResolve = false;
        }
    }

    private static Assembly FindLoadedAssembly(string simpleName)
    {
        try
        {
            foreach (var asm in AppDomain.CurrentDomain.GetAssemblies())
            {
                var n = asm.GetName().Name;
                if (string.Equals(n, simpleName, StringComparison.OrdinalIgnoreCase))
                    return asm;
            }
        }
        catch
        {
        }
        return null;
    }

    private static void EnsureModIndexBuilt()
    {
        if (_indexBuilt)
            return;
        lock (IndexLock)
        {
            if (_indexBuilt)
                return;
            _indexBuilt = true;
            try
            {
                if (!string.IsNullOrEmpty(_customModsRootOverride))
                {
                    ScanDirectory(_customModsRootOverride, 0, 5);
                    return;
                }
                var filesDir = DesktopCompatLogger.FilesDir;
                ScanDirectory(Path.Combine(filesDir, "mods"), 0, 5);
                var instancesDir = Path.Combine(filesDir, "instances");
                if (Directory.Exists(instancesDir))
                {
                    foreach (var inst in Directory.EnumerateDirectories(instancesDir))
                    {
                        ScanDirectory(Path.Combine(inst, "mods"), 0, 5);
                    }
                }
                ScanDirectory(Path.Combine(filesDir, ".godot", "mono", "publish", "arm64"), 0, 1);
            }
            catch (Exception ex)
            {
                DesktopCompatLogger.Log("AsmResolve", $"Index build failed: {ex.Message}");
            }
        }
    }

    private static void ScanDirectory(string dir, int depth, int maxDepth)
    {
        if (depth > maxDepth || string.IsNullOrEmpty(dir) || !Directory.Exists(dir))
            return;
        try
        {
            if ((File.GetAttributes(dir) & FileAttributes.ReparsePoint) != 0)
                return;
            foreach (var file in Directory.EnumerateFiles(dir, "*.dll"))
            {
                var key = Path.GetFileNameWithoutExtension(file);
                if (!string.IsNullOrEmpty(key) && !PinnedRuntimeLibraries.Contains(key))
                {
                    ModDllIndex.TryAdd(key, file);
                }
            }
            if (depth < maxDepth)
            {
                foreach (var sub in Directory.EnumerateDirectories(dir))
                {
                    ScanDirectory(sub, depth + 1, maxDepth);
                }
            }
        }
        catch
        {
        }
    }
}
