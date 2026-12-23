using System;
using System.IO;
using System.Text;

namespace STS2DesktopCompat;

internal static class DesktopCompatLogger
{
    private const long MaxLogBytes = 2 * 1024 * 1024;
    private static readonly object LockObj = new object();
    private static string _filesDir;
    private static string _logPath;
    private static bool _initialized;

    public static string FilesDir => _filesDir ??= ResolveAndroidFilesDir();

    public static string ResolveAndroidFilesDir()
    {
        try
        {
            var baseDir = AppContext.BaseDirectory;
            if (!string.IsNullOrEmpty(baseDir))
            {
                // Android publish dir: <files>/.godot/mono/publish/arm64/
                var marker = ".godot";
                var idx = baseDir.IndexOf(marker, StringComparison.OrdinalIgnoreCase);
                if (idx > 0)
                {
                    var candidate = baseDir.Substring(0, idx).TrimEnd('/', '\\');
                    if (Directory.Exists(candidate))
                        return candidate;
                }
            }
        }
        catch
        {
        }

        string packageName = "com.megacrit.sts2pad";
        try
        {
            if (File.Exists("/proc/self/cmdline"))
            {
                var raw = Encoding.UTF8.GetString(File.ReadAllBytes("/proc/self/cmdline"));
                var proc = raw.Split('\0')[0].Trim();
                if (!string.IsNullOrWhiteSpace(proc))
                {
                    var colon = proc.IndexOf(':');
                    packageName = colon > 0 ? proc.Substring(0, colon) : proc;
                }
            }
        }
        catch
        {
        }

        foreach (var root in new[] { $"/data/user/0/{packageName}/files", $"/data/data/{packageName}/files" })
        {
            try
            {
                if (Directory.Exists(root))
                    return root;
            }
            catch
            {
            }
        }
        return $"/data/user/0/{packageName}/files";
    }

    public static bool LauncherFlagExists(string flagFileName)
    {
        try
        {
            return File.Exists(Path.Combine(FilesDir, "launcher", flagFileName));
        }
        catch
        {
            return false;
        }
    }

    public static void ResetForNewSession()
    {
        lock (LockObj)
        {
            try
            {
                var logsDir = Path.Combine(FilesDir, "logs");
                Directory.CreateDirectory(logsDir);
                _logPath = Path.Combine(logsDir, "desktop-compat.log");
                File.WriteAllText(_logPath, string.Empty);
                _initialized = true;
            }
            catch
            {
                _initialized = true;
            }
        }
    }

    public static void Log(string category, string message)
    {
        var line = $"[STS2DesktopCompat][{category}] {message}";
        try
        {
            Console.Error.WriteLine(line);
        }
        catch
        {
        }

        lock (LockObj)
        {
            try
            {
                if (!_initialized)
                {
                    var logsDir = Path.Combine(FilesDir, "logs");
                    if (Directory.Exists(logsDir) || Directory.Exists(FilesDir))
                    {
                        Directory.CreateDirectory(logsDir);
                        _logPath = Path.Combine(logsDir, "desktop-compat.log");
                    }
                    _initialized = true;
                }
                if (string.IsNullOrEmpty(_logPath))
                    return;
                var fi = new FileInfo(_logPath);
                if (fi.Exists && fi.Length > MaxLogBytes)
                    return;
                File.AppendAllText(_logPath, $"{DateTime.UtcNow:HH:mm:ss.fff} {line}{Environment.NewLine}");
            }
            catch
            {
            }
        }
    }
}
