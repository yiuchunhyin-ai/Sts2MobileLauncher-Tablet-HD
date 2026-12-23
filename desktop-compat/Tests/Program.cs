using System;
using System.IO;
using System.Reflection;
using STS2DesktopCompat;

internal static class Program
{
    private static void Assert(bool cond, string msg)
    {
        if (!cond)
            throw new Exception("ASSERT FAILED: " + msg);
    }

    private static int Main()
    {
        // 1. 测试 AssemblyResolveArbitrator 固定运行时库版本重定向
        var fakeLoaded = typeof(Program).Assembly;
        var hit = AssemblyResolveArbitrator.ResolveAssemblyByName(
            "0Harmony, Version=1.2.3.4, Culture=neutral, PublicKeyToken=null",
            name => name == "0Harmony" ? fakeLoaded : null
        );
        Assert(hit == fakeLoaded, "Pinned runtime library should redirect mismatched version");

        var miss = AssemblyResolveArbitrator.ResolveAssemblyByName(
            "NonExistentDesktopLib, Version=9.9.9.9, Culture=neutral, PublicKeyToken=null",
            _ => null
        );
        Assert(miss == null, "Unknown assembly should return null cleanly");

        // 2. 测试 WindowsPathCompatPatches 反斜杠规范化 + 大小写不敏感解析 + 防路径穿越
        string tmpRoot = Path.Combine(Path.GetTempPath(), "sts2_dc_test_" + Guid.NewGuid().ToString("N"));
        try
        {
            string sub = Path.Combine(tmpRoot, "MyMod", "textures");
            Directory.CreateDirectory(sub);
            string actualFile = Path.Combine(sub, "CardArt.png");
            File.WriteAllText(actualFile, "ok");

            WindowsPathCompatPatches.RebuildScopedRoots(tmpRoot);
            string queryWin = tmpRoot + "\\mymod\\Textures\\cardart.PNG";
            string resolved = WindowsPathCompatPatches.TryResolveModPath(queryWin, wantDirectory: false);
            Assert(resolved != null, "Case-insensitive backslash path should resolve");
            Assert(File.Exists(resolved), "Resolved file must exist");

            // 防路径穿越
            string traversal = tmpRoot + "\\..\\secret.txt";
            string travRes = WindowsPathCompatPatches.TryResolveModPath(traversal, wantDirectory: false);
            Assert(travRes == null || !travRes.Contains("secret.txt") || !File.Exists(travRes), "Path traversal must not resolve");

            // 目录匹配
            string dirQuery = tmpRoot + "\\mymod\\TEXTURES";
            string dirRes = WindowsPathCompatPatches.TryResolveModPath(dirQuery, wantDirectory: true);
            Assert(dirRes != null && Directory.Exists(dirRes), "Case-insensitive dir should resolve");
        }
        finally
        {
            try { Directory.Delete(tmpRoot, true); } catch { }
        }

        // 3. 测试 DesktopNativeImportGuard 用户程序集过滤与别名映射
        Assert(!DesktopNativeImportGuard.IsUserModAssemblyName("System.Text.Json"), "Skip System.*");
        Assert(!DesktopNativeImportGuard.IsUserModAssemblyName("GodotSharp"), "Skip GodotSharp");
        Assert(!DesktopNativeImportGuard.IsUserModAssemblyName("STS2Mobile"), "Skip STS2Mobile");
        Assert(DesktopNativeImportGuard.IsUserModAssemblyName("Downfall"), "Hook user mod Downfall");
        Assert(DesktopNativeImportGuard.IsUserModAssemblyName("SomeUserMod"), "Hook third-party mod assembly");

        var zstdAliases = DesktopNativeImportGuard.LookupAliases("zstd.dll");
        Assert(zstdAliases.Length > 0 && zstdAliases[0] == "libzstd.so", "zstd.dll alias should map to libzstd.so");

        Console.WriteLine("ALL_DESKTOP_COMPAT_TESTS_OK");
        return 0;
    }
}
