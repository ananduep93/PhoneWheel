using System.Drawing.Drawing2D;
using System.Net.NetworkInformation;
using System.Net.Sockets;

namespace PhoneWheelHelper;

/// <summary>The helper's window: pairing code, connection status and live inputs.</summary>
public sealed class MainForm : Form
{
    private static readonly Color Bg = Color.FromArgb(14, 17, 22);
    private static readonly Color Panel = Color.FromArgb(23, 27, 34);
    private static readonly Color Accent = Color.FromArgb(255, 106, 19);
    private static readonly Color Soft = Color.FromArgb(184, 192, 204);
    private static readonly Color Good = Color.FromArgb(46, 204, 113);
    private static readonly Color Bad = Color.FromArgb(231, 76, 60);

    private readonly VirtualPad _pad;
    private readonly PhoneServer _server;
    private readonly GameWatcher _games;
    private readonly Label _game = new();
    private readonly Label _update = new();
    private readonly Button _updateNow;
    private readonly Button _checkUpdates;
    private readonly Button _closeOthers;
    private Updater.Release? _available;
    private bool _updating;
    private readonly Label _code = new();
    private readonly Label _addresses = new();
    private readonly Label _driver = new();
    private readonly Label _phone = new();
    private readonly Label _buttons = new();
    private readonly InputView _inputs = new();
    private readonly System.Windows.Forms.Timer _ui = new() { Interval = 100 };

    public MainForm(bool justUpdated = false)
    {
        Text = "PhoneWheel Helper";
        BackColor = Bg;
        ForeColor = Color.White;
        Font = new Font("Segoe UI", 10f);
        ClientSize = new Size(580, 700);
        MinimumSize = new Size(500, 600);
        StartPosition = FormStartPosition.CenterScreen;

        _pad = new VirtualPad();
        _games = new GameWatcher();
        _server = new PhoneServer(_pad, _games);

        var layout = new TableLayoutPanel
        {
            Dock = DockStyle.Fill,
            ColumnCount = 1,
            Padding = new Padding(20),
            BackColor = Bg,
            AutoScroll = true,
        };
        layout.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100f));
        Controls.Add(layout);

        layout.Controls.Add(MakeLabel("PhoneWheel Helper", 18f, FontStyle.Bold, Accent));

        // Updates: a line that says whether a newer helper is out, with a button to install it.
        var updateRow = new FlowLayoutPanel { AutoSize = true, BackColor = Bg, Margin = new Padding(0, 0, 0, 6), WrapContents = true };
        _update.AutoSize = true;
        _update.MaximumSize = new Size(500, 0);
        _update.ForeColor = Soft;
        _update.Margin = new Padding(0, 6, 10, 4);
        _update.Text = justUpdated ? $"Updated to {Updater.CurrentLabel}. Connect your phone again with the new code."
                                   : $"Version: {Updater.CurrentLabel}";
        if (justUpdated) _update.ForeColor = Good;
        _updateNow = MakeButton("Update now");
        _updateNow.BackColor = Accent;
        _updateNow.Visible = false;
        _updateNow.Click += async (_, _) => await UpdateNow();
        _checkUpdates = MakeButton("Check for updates");
        _checkUpdates.Click += async (_, _) => await CheckUpdates(manual: true);
        updateRow.Controls.Add(_update);
        updateRow.Controls.Add(_updateNow);
        updateRow.Controls.Add(_checkUpdates);
        layout.Controls.Add(updateRow);

        layout.Controls.Add(MakeLabel("Open PhoneWheel on your phone and type this code:", 10f, FontStyle.Regular, Soft));

        _code.Font = new Font("Consolas", 40f, FontStyle.Bold);
        _code.ForeColor = Color.White;
        _code.AutoSize = true;
        _code.Margin = new Padding(0, 4, 0, 4);
        layout.Controls.Add(_code);

        var row = new FlowLayoutPanel { AutoSize = true, BackColor = Bg, Margin = new Padding(0, 0, 0, 8) };
        var newCode = MakeButton("New code");
        newCode.Click += (_, _) => _server.RefreshCode();
        var drop = MakeButton("Disconnect phone");
        drop.Click += (_, _) => _server.DisconnectPhone();
        row.Controls.Add(newCode);
        row.Controls.Add(drop);
        layout.Controls.Add(row);

        foreach (var l in new[] { _addresses, _driver, _phone, _game, _buttons })
        {
            l.AutoSize = true;
            l.MaximumSize = new Size(500, 0);
            l.Margin = new Padding(0, 4, 0, 4);
            l.ForeColor = Soft;
            layout.Controls.Add(l);
        }

        // Shown only when another copy of the helper holds the ports.
        _closeOthers = MakeButton("Close the other copy");
        _closeOthers.BackColor = Accent;
        _closeOthers.Visible = false;
        _closeOthers.Margin = new Padding(0, 0, 0, 8);
        _closeOthers.Click += (_, _) => CloseOthers();
        layout.Controls.Add(_closeOthers);

        // Auto-switch: tell the helper which games are racing games.
        var gameRow = new FlowLayoutPanel { AutoSize = true, BackColor = Bg, Margin = new Padding(0, 0, 0, 4) };
        var racing = MakeButton("Count last game as racing");
        racing.Click += (_, _) => RememberLast("racing");
        var notRacing = MakeButton("Count it as not racing");
        notRacing.Click += (_, _) => RememberLast("game");
        var edit = MakeButton("Edit game list");
        edit.Click += (_, _) => GameWatcher.OpenList();
        gameRow.Controls.Add(racing);
        gameRow.Controls.Add(notRacing);
        gameRow.Controls.Add(edit);
        layout.Controls.Add(gameRow);

        _inputs.Height = 190;
        _inputs.Anchor = AnchorStyles.Left | AnchorStyles.Right;
        _inputs.Width = 500;
        _inputs.Margin = new Padding(0, 10, 0, 0);
        layout.Controls.Add(_inputs);

        _addresses.Text = "This laptop: " + Environment.MachineName + "  ·  " + LocalAddresses();

        // Right after an update the old helper may still be letting go of the ports: give it a few seconds.
        _server.Start(justUpdated ? 8_000 : 1_000);
        _ui.Tick += (_, _) => RefreshView();
        _ui.Start();
        RefreshView();

        // Release builds look for a newer helper when they open. Dev builds only check when asked.
        if (!Updater.IsDevBuild) Shown += async (_, _) => await CheckUpdates(manual: false);
    }

    private async Task CheckUpdates(bool manual)
    {
        if (_updating) return;
        _checkUpdates.Enabled = false;
        if (manual)
        {
            _update.Text = "Checking for updates…";
            _update.ForeColor = Soft;
        }
        var (release, problem) = await Updater.CheckAsync();
        _checkUpdates.Enabled = true;
        if (release != null)
        {
            _available = release;
            _update.Text = $"PhoneWheel Helper {release.Tag} is available (you have {Updater.CurrentLabel}).";
            _update.ForeColor = Accent;
            _updateNow.Visible = true;
        }
        else if (manual)
        {
            _update.Text = problem ?? $"You have the latest helper ({Updater.CurrentLabel}).";
            _update.ForeColor = problem == null ? Good : Color.Orange;
        }
    }

    private async Task UpdateNow()
    {
        var r = _available;
        if (r == null || _updating) return;
        if (_server.Paired && MessageBox.Show(this,
                "Updating restarts the helper, so your phone disconnects. Connect it again with the new code afterwards.\n\nUpdate now?",
                "PhoneWheel", MessageBoxButtons.OKCancel) != DialogResult.OK)
            return;

        _updating = true;
        _updateNow.Enabled = false;
        _checkUpdates.Enabled = false;
        string file;
        try
        {
            var progress = new Progress<float>(f => _update.Text = $"Downloading {r.Tag}… {(int)(f * 100)}%");
            file = await Updater.DownloadAsync(r, progress);
        }
        catch (Exception e)
        {
            _update.Text = e is IOException ? e.Message : "Couldn't download the update. Check your internet and try again.";
            _update.ForeColor = Bad;
            _updating = false;
            _updateNow.Enabled = true;
            _checkUpdates.Enabled = true;
            return;
        }

        _update.Text = "Restarting with the new version…";
        // Let go of the controller and the network ports, so the new helper can take them.
        _ui.Stop();
        _server.Dispose();
        _games.Dispose();
        _pad.Dispose();
        try
        {
            Updater.SwapAndRestart(file);
            // Everything is closed already; leave straight away so nothing keeps this copy running.
            Environment.Exit(0);
        }
        catch (Exception e)
        {
            MessageBox.Show(this, "Couldn't install the update: " + e.Message +
                "\n\nThe helper will close. Open it again, or download the new one from the release page.", "PhoneWheel");
        }
        Close();
    }

    private void CloseOthers()
    {
        _closeOthers.Enabled = false;
        Cursor = Cursors.WaitCursor;
        try
        {
            Updater.CloseOtherCopies();
            _server.Start(3_000);
        }
        finally
        {
            Cursor = Cursors.Default;
            _closeOthers.Enabled = true;
        }
        RefreshView();
    }

    private void RefreshView()
    {
        _code.Text = _server.PairingCode;

        _closeOthers.Visible = !_server.Listening;
        if (_server.StartupProblem is { } p)
        {
            _phone.Text = p;
            _phone.ForeColor = Bad;
        }
        else if (!_server.Paired)
        {
            _phone.Text = "Phone: not connected yet. Both devices need to be on the same Wi-Fi.";
            _phone.ForeColor = Soft;
        }
        else if (_server.SignalOk)
        {
            var rtt = _server.RoundTripMs >= 0 ? $"{_server.RoundTripMs} ms round trip" : "measuring…";
            _phone.Text = $"Phone: {_server.PhoneName} connected  ·  {rtt}  ·  {_server.PacketsPerSecond} updates/s";
            _phone.ForeColor = Good;
        }
        else
        {
            _phone.Text = $"Phone: {_server.PhoneName} paired, but no signal right now (app in background or Wi-Fi drop). Controls released.";
            _phone.ForeColor = Color.Orange;
        }

        if (_pad.Ready)
        {
            _driver.Text = "Virtual Xbox 360 controller: ready. Games see it as a normal controller.";
            _driver.ForeColor = Good;
        }
        else
        {
            _driver.Text = _pad.Problem ?? "Virtual controller not available.";
            _driver.ForeColor = Bad;
        }

        var kind = _games.Kind;
        var front = _games.Name;
        _game.Text = kind switch
        {
            Protocol.GameKind.Racing => $"Game in front: {front} (racing, {_games.Reason}). Phone switches to its racing layout.",
            Protocol.GameKind.Other => $"Game in front: {front} (not racing, {_games.Reason}). Phone switches to the full controller.",
            _ => "Game in front: none. The phone keeps its layout." +
                 (_games.LastApp.Length > 0 ? $"  Last app: {_games.LastApp}." : ""),
        };
        _game.ForeColor = kind == Protocol.GameKind.None ? Soft : Accent;
        if (_server.Paired && _server.PhoneLayout.Length > 0) _game.Text += $"  Phone layout: {_server.PhoneLayout}.";
        if (_server.Paired && _server.LegacyPhone)
            _game.Text += "  This phone has an older PhoneWheel, so it can't switch layouts. Update the app on the phone.";

        var st = _server.State;
        _buttons.Text = "Buttons held: " + ButtonNames(st.Buttons);
        _inputs.Lx = st.Lx / 32767f;
        _inputs.Ly = st.Ly / 32767f;
        _inputs.Rx = st.Rx / 32767f;
        _inputs.Ry = st.Ry / 32767f;
        _inputs.Lt = st.Lt / 255f;
        _inputs.Rt = st.Rt / 255f;
        _inputs.Invalidate();
    }

    private void RememberLast(string kindWord)
    {
        var app = _games.Kind != Protocol.GameKind.None ? _games.Name : _games.LastApp;
        if (string.IsNullOrWhiteSpace(app))
        {
            MessageBox.Show(this, "Open the game first, then come back to this window and press the button.", "PhoneWheel");
            return;
        }
        try
        {
            _games.Remember(app, kindWord);
            MessageBox.Show(this, kindWord == "racing"
                ? $"{app} now counts as a racing game."
                : $"{app} now counts as a game that isn't racing.", "PhoneWheel");
        }
        catch (Exception e)
        {
            MessageBox.Show(this, "Couldn't save the game list: " + e.Message, "PhoneWheel");
        }
    }

    private static string ButtonNames(ushort b)
    {
        var names = new[] { "A", "B", "X", "Y", "LB", "RB", "View", "Menu", "L-stick", "R-stick", "Up", "Down", "Left", "Right", "Xbox" };
        var held = names.Where((_, i) => (b & (1 << i)) != 0).ToArray();
        return held.Length == 0 ? "none" : string.Join(", ", held);
    }

    private static string LocalAddresses()
    {
        try
        {
            var list = NetworkInterface.GetAllNetworkInterfaces()
                .Where(n => n.OperationalStatus == OperationalStatus.Up && n.NetworkInterfaceType != NetworkInterfaceType.Loopback)
                .SelectMany(n => n.GetIPProperties().UnicastAddresses)
                .Where(a => a.Address.AddressFamily == AddressFamily.InterNetwork)
                .Select(a => a.Address.ToString())
                .Distinct()
                .ToList();
            return list.Count == 0 ? "no network" : string.Join(", ", list);
        }
        catch
        {
            return "address unknown";
        }
    }

    private static Label MakeLabel(string text, float size, FontStyle style, Color color) => new()
    {
        Text = text,
        AutoSize = true,
        Font = new Font("Segoe UI", size, style),
        ForeColor = color,
        Margin = new Padding(0, 2, 0, 2),
    };

    private static Button MakeButton(string text) => new()
    {
        Text = text,
        AutoSize = true,
        FlatStyle = FlatStyle.Flat,
        BackColor = Panel,
        ForeColor = Color.White,
        Padding = new Padding(8, 4, 8, 4),
        Margin = new Padding(0, 0, 10, 0),
    };

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        _ui.Stop();
        _server.Dispose();
        _games.Dispose();
        _pad.Dispose();
        base.OnFormClosing(e);
    }

    /// <summary>Draws the sticks and triggers as bars so you can check the phone works before starting the game.</summary>
    private sealed class InputView : Control
    {
        public float Lx, Ly, Rx, Ry, Lt, Rt;

        public InputView()
        {
            DoubleBuffered = true;
            BackColor = Panel;
        }

        protected override void OnPaint(PaintEventArgs e)
        {
            var g = e.Graphics;
            g.SmoothingMode = SmoothingMode.AntiAlias;
            using var soft = new SolidBrush(Soft);
            using var track = new SolidBrush(Color.FromArgb(40, 46, 56));
            using var font = new Font("Segoe UI", 9f);
            int w = Width - 120, x0 = 100;

            void Bar(int y, string label, float value, Color color, bool centred)
            {
                g.DrawString(label, font, soft, 10, y);
                var r = new Rectangle(x0, y + 2, w, 16);
                g.FillRectangle(track, r);
                using var b = new SolidBrush(color);
                if (centred)
                {
                    int mid = x0 + w / 2;
                    int len = (int)(Math.Clamp(value, -1f, 1f) * w / 2);
                    g.FillRectangle(b, len >= 0 ? mid : mid + len, y + 2, Math.Abs(len), 16);
                    g.FillRectangle(Brushes.Gray, mid - 1, y, 2, 20);
                }
                else
                {
                    g.FillRectangle(b, x0, y + 2, (int)(Math.Clamp(value, 0f, 1f) * w), 16);
                }
            }

            Bar(10, "Steer / L ↔", Lx, Accent, true);
            Bar(38, "L stick ↕", Ly, Accent, true);
            Bar(66, "R stick ↔", Rx, Soft, true);
            Bar(94, "R stick ↕", Ry, Soft, true);
            Bar(122, "Gas / RT", Rt, Good, false);
            Bar(150, "Brake / LT", Lt, Bad, false);
        }
    }
}
