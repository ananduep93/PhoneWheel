using System.Diagnostics;
using System.Net.Http.Headers;
using System.Reflection;
using System.Security.Cryptography;
using System.Text.Json;

namespace PhoneWheelHelper;

/// <summary>
/// Checks the latest GitHub Release of PhoneWheel and, when it is newer, downloads the new
/// PhoneWheelHelper.exe, swaps it in place of this one and restarts. No admin rights are needed
/// as long as the helper sits in a folder you can write to (Downloads, Desktop, Documents).
/// The repository is public, so no GitHub sign-in or token is needed.
/// </summary>
public static class Updater
{
    private const string Repo = "ananduep93/PhoneWheel";
    private const string Latest = "https://api.github.com/repos/" + Repo + "/releases/latest";
    /// <summary>Only files from this repository's own releases are ever downloaded.</summary>
    private const string AllowedPrefix = "https://github.com/" + Repo + "/releases/download/";
    private const string ExeName = "PhoneWheelHelper.exe";
    public const string ReleasesPage = "https://github.com/" + Repo + "/releases/latest";

    public sealed record Release(string Tag, int Code, string Notes, string Url, long Size, string? Sha256);

    /// <summary>The release tag this helper was built from, like "v1.2.0"; empty for dev builds.</summary>
    public static string CurrentTag { get; } =
        typeof(Updater).Assembly.GetCustomAttributes<AssemblyMetadataAttribute>()
            .FirstOrDefault(a => a.Key == "ReleaseTag")?.Value ?? "";

    public static bool IsDevBuild => CodeOf(CurrentTag) is null;
    public static int CurrentCode => CodeOf(CurrentTag) ?? 0;
    public static string CurrentLabel => IsDevBuild ? "dev build" : "v" + CurrentTag.TrimStart('v', 'V');

    private static readonly HttpClient Http = MakeClient();

    private static HttpClient MakeClient()
    {
        var h = new HttpClient { Timeout = TimeSpan.FromMinutes(5) };
        h.DefaultRequestHeaders.UserAgent.Add(new ProductInfoHeaderValue("PhoneWheelHelper", "1"));
        return h;
    }

    /// <summary>"v1.2.3" -> 10203. Null for tags that aren't versions. Same rule as the phone app.</summary>
    public static int? CodeOf(string tag)
    {
        var parts = tag.Trim().TrimStart('v', 'V').Split('.');
        if (parts.Length is 0 or > 3) return null;
        var nums = new int[3];
        for (int i = 0; i < parts.Length; i++)
            if (!int.TryParse(parts[i], out nums[i]) || nums[i] < 0) return null;
        if (nums[1] > 99 || nums[2] > 99) return null;
        return nums[0] * 10000 + nums[1] * 100 + nums[2];
    }

    /// <summary>
    /// Looks for a newer release. Returns it, or null with a reason in <paramref name="problem"/>
    /// (null problem means you're up to date).
    /// </summary>
    public static async Task<(Release? release, string? problem)> CheckAsync()
    {
        try
        {
            using var req = new HttpRequestMessage(HttpMethod.Get, Latest);
            req.Headers.Accept.ParseAdd("application/vnd.github+json");
            using var res = await Http.SendAsync(req);
            if ((int)res.StatusCode == 404) return (null, "No release has been published yet.");
            if (!res.IsSuccessStatusCode) return (null, $"GitHub didn't answer (error {(int)res.StatusCode}). Try again later.");
            using var doc = JsonDocument.Parse(await res.Content.ReadAsStringAsync());
            var root = doc.RootElement;
            if (Bool(root, "draft") || Bool(root, "prerelease")) return (null, null);
            var tag = Str(root, "tag_name");
            var code = CodeOf(tag);
            if (code is null || code <= CurrentCode) return (null, null);
            if (!root.TryGetProperty("assets", out var assets) || assets.ValueKind != JsonValueKind.Array)
                return (null, $"Version {tag} is still being built. Try again in a few minutes.");
            foreach (var a in assets.EnumerateArray())
            {
                var url = Str(a, "browser_download_url");
                if (Str(a, "name") != ExeName || !url.StartsWith(AllowedPrefix, StringComparison.OrdinalIgnoreCase)) continue;
                long size = a.TryGetProperty("size", out var sz) && sz.TryGetInt64(out var n) ? n : 0;
                var digest = Str(a, "digest");
                string? sha = digest.StartsWith("sha256:", StringComparison.OrdinalIgnoreCase) ? digest[7..] : null;
                var notes = Str(root, "body");
                return (new Release(tag, code.Value, notes.Length > 600 ? notes[..600] : notes, url, size, sha), null);
            }
            // Just published: GitHub Actions hasn't attached the files yet.
            return (null, $"Version {tag} is still being built. Try again in a few minutes.");
        }
        catch (Exception)
        {
            return (null, "Couldn't check for updates. Check your internet and try again.");
        }
    }

    /// <summary>
    /// Downloads the new helper next to this one. Throws with a plain message on failure.
    /// Reports progress from 0 to 1.
    /// </summary>
    public static async Task<string> DownloadAsync(Release r, IProgress<float> progress)
    {
        var current = Environment.ProcessPath ?? throw new InvalidOperationException("Can't find where the helper is.");
        var dir = Path.GetDirectoryName(current)!;
        var temp = Path.Combine(dir, "PhoneWheelHelper.update.tmp");
        try
        {
            // Also checks we can write here before downloading 40 MB.
            await using (var probe = File.Create(temp)) { }
        }
        catch (Exception)
        {
            throw new IOException($"The helper can't update itself in {dir}, because Windows doesn't allow changes there. " +
                                  "Move PhoneWheelHelper.exe to your Desktop or Documents folder, or download the new one from the release page.");
        }

        try
        {
            using var res = await Http.GetAsync(r.Url, HttpCompletionOption.ResponseHeadersRead);
            if (!res.IsSuccessStatusCode) throw new IOException($"Download failed (error {(int)res.StatusCode}).");
            var total = res.Content.Headers.ContentLength ?? r.Size;
            long done = 0;
            using (var sha = SHA256.Create())
            {
                await using (var input = await res.Content.ReadAsStreamAsync())
                await using (var output = File.Create(temp))
                {
                    var buf = new byte[81920];
                    int n;
                    while ((n = await input.ReadAsync(buf)) > 0)
                    {
                        await output.WriteAsync(buf.AsMemory(0, n));
                        sha.TransformBlock(buf, 0, n, null, 0);
                        done += n;
                        if (total > 0) progress.Report((float)done / total);
                    }
                }
                sha.TransformFinalBlock(Array.Empty<byte>(), 0, 0);
                if (r.Size > 0 && done != r.Size) throw new IOException("The download was cut off. Try again.");
                if (r.Sha256 is { } want && !string.Equals(Convert.ToHexString(sha.Hash!), want, StringComparison.OrdinalIgnoreCase))
                    throw new IOException("The download didn't match the release file, so it wasn't used. Try again.");
            }
            if (done < 1_000_000) throw new IOException("The download looks broken (too small). Try again.");
            return temp;
        }
        catch
        {
            TryDelete(temp);
            throw;
        }
    }

    /// <summary>
    /// Puts the downloaded file in place of the running helper and starts it. Windows lets a running
    /// program's file be renamed, so this one moves aside as PhoneWheelHelper.old.exe and is deleted
    /// by the new helper when it starts. The caller must have closed its network ports first.
    /// </summary>
    public static void SwapAndRestart(string downloaded)
    {
        var current = Environment.ProcessPath!;
        var old = Path.Combine(Path.GetDirectoryName(current)!, "PhoneWheelHelper.old.exe");
        TryDelete(old);
        File.Move(current, old);
        try
        {
            File.Move(downloaded, current);
        }
        catch
        {
            // Put the old one back so the helper still opens next time.
            File.Move(old, current);
            throw;
        }
        Process.Start(new ProcessStartInfo(current, $"--after-update {Environment.ProcessId}")
        {
            UseShellExecute = false,
            WorkingDirectory = Path.GetDirectoryName(current)!,
        });
    }

    /// <summary>
    /// Called at start. After an update, waits for the old helper to close (and ends it if it is
    /// stuck), so its network ports are free, then deletes the old file.
    /// </summary>
    public static void AfterStart(string[] args)
    {
        int i = Array.IndexOf(args, "--after-update");
        if (i >= 0 && i + 1 < args.Length && int.TryParse(args[i + 1], out var pid) && pid != Environment.ProcessId)
        {
            try
            {
                using var p = Process.GetProcessById(pid);
                if (IsHelper(p) && !p.WaitForExit(15_000))
                {
                    p.Kill();
                    p.WaitForExit(5_000);
                }
            }
            catch { /* already closed */ }
        }
        var dir = Path.GetDirectoryName(Environment.ProcessPath ?? "") ?? "";
        if (dir.Length == 0) return;
        for (int tries = 0; tries < 10; tries++)
        {
            if (TryDelete(Path.Combine(dir, "PhoneWheelHelper.old.exe"))) break;
            Thread.Sleep(300);
        }
        TryDelete(Path.Combine(dir, "PhoneWheelHelper.update.tmp"));
    }

    /// <summary>How many other PhoneWheel Helper windows are open on this laptop.</summary>
    public static int OtherCopies()
    {
        int n = 0;
        foreach (var p in Process.GetProcesses())
        {
            using (p)
            {
                if (p.Id != Environment.ProcessId && IsHelper(p)) n++;
            }
        }
        return n;
    }

    /// <summary>Closes every other PhoneWheel Helper on this laptop, so this one can use the ports.</summary>
    public static void CloseOtherCopies()
    {
        foreach (var p in Process.GetProcesses())
        {
            using (p)
            {
                if (p.Id == Environment.ProcessId || !IsHelper(p)) continue;
                try
                {
                    // Ask nicely first (like pressing the window's X), then insist.
                    if (!(p.CloseMainWindow() && p.WaitForExit(3_000)))
                    {
                        p.Kill();
                        p.WaitForExit(5_000);
                    }
                }
                catch { /* it closed by itself, or it isn't ours to close */ }
            }
        }
    }

    private static bool IsHelper(Process p)
    {
        try { return p.ProcessName.StartsWith("PhoneWheelHelper", StringComparison.OrdinalIgnoreCase); }
        catch { return false; }
    }

    public static bool JustUpdated(string[] args) => args.Contains("--after-update");

    private static bool TryDelete(string path)
    {
        try
        {
            if (File.Exists(path)) File.Delete(path);
            return true;
        }
        catch
        {
            return false;
        }
    }

    private static string Str(JsonElement e, string name) =>
        e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";

    private static bool Bool(JsonElement e, string name) =>
        e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.True;
}
