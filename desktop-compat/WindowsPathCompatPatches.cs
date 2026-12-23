using System;
using System.Collections.Concurrent;
using System.Collections.Generic;
using System.IO;
using System.Reflection;
using HarmonyLib;

namespace STS2DesktopCompat;

/// <summary>
/// Windows -> Android 透明路径与大小写兼容垫片：
/// - 解决 PC 桌面 MOD 硬编码反斜杠（\）以及大小写不一致（Textures/Card.png vs textures/card.png）的问题；
/// - 极速热路径：空路径、或不含 '\' 且磁盘精确存在时零分配直接放行；
/// - 严格限定作用域：仅对 mods 目录（或测试覆写目录）触发大小写逐级解析与有界缓存。
/// </summary>
public static class WindowsPathCompatPatches
{
    private const int CacheMaxEntries = 4096;
    private static readonly ConcurrentDictionary<string, string> ResolvedCache = new ConcurrentDictionary<string, string>(StringComparer.Ordinal);
    private static readonly List<string> ScopedRoots = new List<string>();
    private static bool _applied;

    [ThreadStatic]
    private static bool _inShim;

    public static void Apply(Harmony harmony, string customRootOverride = null)
    {
        RebuildScopedRoots(customRootOverride);
        if (_applied || harmony == null)
            return;
        _applied = true;

        int patched = 0;
        patched += TryPatch(harmony, typeof(File), "Exists", new[] { typeof(string) }, nameof(FileExistsPrefix));
        patched += TryPatch(harmony, typeof(File), "ReadAllText", new[] { typeof(string) }, nameof(RewriteStringPathPrefix));
        patched += TryPatch(harmony, typeof(File), "ReadAllBytes", new[] { typeof(string) }, nameof(RewriteStringPathPrefix));
        patched += TryPatch(harmony, typeof(File), "OpenRead", new[] { typeof(string) }, nameof(RewriteStringPathPrefix));
        patched += TryPatch(harmony, typeof(Directory), "Exists", new[] { typeof(string) }, nameof(DirExistsPrefix));
        patched += TryPatch(harmony, typeof(Directory), "GetFiles", new[] { typeof(string) }, nameof(RewriteDirPathPrefix));
        patched += TryPatch(harmony, typeof(Directory), "GetDirectories", new[] { typeof(string) }, nameof(RewriteDirPathPrefix));

        DesktopCompatLogger.Log("PathShim", $"Applied {patched}/7 Windows path/case-insensitivity patches.");
    }

    public static void RebuildScopedRoots(string customRootOverride = null)
    {
        lock (ScopedRoots)
        {
            ScopedRoots.Clear();
            ResolvedCache.Clear();
            if (!string.IsNullOrWhiteSpace(customRootOverride))
            {
                ScopedRoots.Add(NormalizeSlashes(customRootOverride).TrimEnd('/'));
                return;
            }
            var filesDir = NormalizeSlashes(DesktopCompatLogger.FilesDir).TrimEnd('/');
            ScopedRoots.Add(filesDir + "/mods");
            ScopedRoots.Add(filesDir + "/instances");
        }
    }

    private static int TryPatch(Harmony harmony, Type targetType, string methodName, Type[] paramTypes, string prefixName)
    {
        try
        {
            var target = targetType.GetMethod(methodName, BindingFlags.Public | BindingFlags.Static, null, paramTypes, null);
            var prefix = typeof(WindowsPathCompatPatches).GetMethod(prefixName, BindingFlags.Public | BindingFlags.Static);
            if (target == null || prefix == null)
                return 0;
            harmony.Patch(target, prefix: new HarmonyMethod(prefix));
            return 1;
        }
        catch (Exception ex)
        {
            DesktopCompatLogger.Log("PathShim", $"Skip patch {targetType.Name}.{methodName}: {ex.Message}");
            return 0;
        }
    }

    public static bool FileExistsPrefix(ref string path, ref bool __result)
    {
        if (_inShim || string.IsNullOrEmpty(path))
            return true;
        if (path.IndexOf('\\') < 0 && !NeedsCaseFallback(path))
            return true;

        var resolved = TryResolveModPath(path, wantDirectory: false);
        if (resolved != null && !string.Equals(resolved, path, StringComparison.Ordinal))
        {
            path = resolved;
        }
        return true;
    }

    public static bool DirExistsPrefix(ref string path, ref bool __result)
    {
        if (_inShim || string.IsNullOrEmpty(path))
            return true;
        if (path.IndexOf('\\') < 0 && !NeedsCaseFallback(path))
            return true;

        var resolved = TryResolveModPath(path, wantDirectory: true);
        if (resolved != null && !string.Equals(resolved, path, StringComparison.Ordinal))
        {
            path = resolved;
        }
        return true;
    }

    public static bool RewriteStringPathPrefix(ref string path)
    {
        if (_inShim || string.IsNullOrEmpty(path))
            return true;
        var resolved = TryResolveModPath(path, wantDirectory: false);
        if (resolved != null)
            path = resolved;
        return true;
    }

    public static bool RewriteDirPathPrefix(ref string path)
    {
        if (_inShim || string.IsNullOrEmpty(path))
            return true;
        var resolved = TryResolveModPath(path, wantDirectory: true);
        if (resolved != null)
            path = resolved;
        return true;
    }

    private static bool NeedsCaseFallback(string path)
    {
        return IsInScopedRoot(path);
    }

    /// <summary>纯解析方法（方便单测直接调用验证）。</summary>
    public static string TryResolveModPath(string rawPath, bool wantDirectory)
    {
        if (_inShim || string.IsNullOrEmpty(rawPath))
            return null;

        bool hadBackslash = rawPath.IndexOf('\\') >= 0;
        var normalized = hadBackslash ? NormalizeSlashes(rawPath) : rawPath;

        if (!IsInScopedRoot(normalized))
            return hadBackslash ? normalized : null;

        _inShim = true;
        try
        {
            if (wantDirectory ? Directory.Exists(normalized) : File.Exists(normalized))
                return hadBackslash ? normalized : null;

            if (ResolvedCache.TryGetValue(normalized, out var cached))
            {
                if (wantDirectory ? Directory.Exists(cached) : File.Exists(cached))
                    return cached;
                ResolvedCache.TryRemove(normalized, out _);
            }

            var resolved = ResolveCaseInsensitive(normalized, wantDirectory);
            if (resolved != null)
            {
                if (ResolvedCache.Count > CacheMaxEntries)
                    ResolvedCache.Clear();
                ResolvedCache[normalized] = resolved;
                DesktopCompatLogger.Log("PathShim", $"Mapped '{rawPath}' -> '{resolved}'");
                return resolved;
            }
            return hadBackslash ? normalized : null;
        }
        catch
        {
            return hadBackslash ? normalized : null;
        }
        finally
        {
            _inShim = false;
        }
    }

    private static bool IsInScopedRoot(string path)
    {
        var norm = NormalizeSlashes(path);
        lock (ScopedRoots)
        {
            for (int i = 0; i < ScopedRoots.Count; i++)
            {
                var root = ScopedRoots[i];
                if (norm.StartsWith(root, StringComparison.OrdinalIgnoreCase))
                {
                    if (norm.Length == root.Length || norm[root.Length] == '/')
                        return true;
                }
            }
        }
        return false;
    }

    private static string ResolveCaseInsensitive(string normalizedPath, bool wantDirectory)
    {
        string matchedRoot = null;
        lock (ScopedRoots)
        {
            for (int i = 0; i < ScopedRoots.Count; i++)
            {
                var root = ScopedRoots[i];
                if (normalizedPath.StartsWith(root, StringComparison.OrdinalIgnoreCase)
                    && (normalizedPath.Length == root.Length || normalizedPath[root.Length] == '/'))
                {
                    matchedRoot = root;
                    break;
                }
            }
        }
        if (matchedRoot == null || !Directory.Exists(matchedRoot))
            return null;

        var rel = normalizedPath.Length > matchedRoot.Length
            ? normalizedPath.Substring(matchedRoot.Length).TrimStart('/')
            : string.Empty;
        if (string.IsNullOrEmpty(rel))
            return matchedRoot;

        var segments = rel.Split('/', StringSplitOptions.RemoveEmptyEntries);
        string current = matchedRoot;
        for (int i = 0; i < segments.Length; i++)
        {
            bool isLast = (i == segments.Length - 1);
            var seg = segments[i];
            if (seg == ".")
                continue;
            if (seg == "..")
                return null; // 安全边界：禁止路径穿越

            var exact = Path.Combine(current, seg);
            if (isLast)
            {
                if (wantDirectory ? Directory.Exists(exact) : File.Exists(exact))
                    return exact;
                string match = FindChildIgnoreCase(current, seg, wantDirectory);
                return match;
            }
            if (Directory.Exists(exact))
            {
                current = exact;
                continue;
            }
            string matchedDir = FindChildIgnoreCase(current, seg, isDirectory: true);
            if (matchedDir == null)
                return null;
            current = matchedDir;
        }
        return current;
    }

    private static string FindChildIgnoreCase(string parentDir, string targetName, bool isDirectory)
    {
        try
        {
            var items = isDirectory ? Directory.EnumerateDirectories(parentDir) : Directory.EnumerateFiles(parentDir);
            foreach (var entry in items)
            {
                var name = Path.GetFileName(entry);
                if (string.Equals(name, targetName, StringComparison.OrdinalIgnoreCase))
                    return entry;
            }
        }
        catch
        {
        }
        return null;
    }

    public static string NormalizeSlashes(string path)
    {
        if (string.IsNullOrEmpty(path))
            return path;
        var s = path.Replace('\\', '/');
        while (s.Contains("//"))
            s = s.Replace("//", "/");
        return s;
    }
}
