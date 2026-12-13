using System.Diagnostics;
using System.Net;
using System.Net.Sockets;
using System.Security.Cryptography;
using System.Text;

namespace PhoneWheelHelper;

/// <summary>
/// Listens on your Wi-Fi for the phone: answers "is anyone there?", checks the pairing code,
/// and turns each input message into virtual controller movements.
/// </summary>
public sealed class PhoneServer : IDisposable
{
    private const int MaxWrongCodes = 5;
    /// <summary>If no input arrives for this long, the wheel and pedals are released.</summary>
    private static readonly TimeSpan SignalTimeout = TimeSpan.FromMilliseconds(300);

    private readonly VirtualPad _pad;
    private readonly GameWatcher _games;
    private readonly object _lock = new();
    private readonly CancellationTokenSource _stop = new();
    private UdpClient? _discovery;
    private UdpClient? _control;
    private System.Threading.Timer? _watchdog;

    private byte[]? _token;
    private IPAddress? _phoneIp;
    private uint _lastSeq;
    private bool _haveSeq;
    private int _wrongCodesLeft = MaxWrongCodes;
    private readonly Stopwatch _clock = Stopwatch.StartNew();
    private long _lastInputMs = -1;
    private bool _neutralSent = true;
    private int _packetsThisSecond;
    private long _secondStartMs;

    // Shown in the window (read by the UI thread).
    public string PairingCode { get; private set; } = NewCode();
    public string? PhoneName { get; private set; }
    public volatile int PacketsPerSecond;
    public volatile int RoundTripMs = -1;
    public volatile string? StartupProblem;
    /// <summary>The controller state the phone sent last.</summary>
    public PadState State;
    /// <summary>The layout the phone shows ("" for old phones that don't say).</summary>
    public volatile string PhoneLayout = "";
    /// <summary>True when the phone is v1.1 or older (no layouts, no auto-switch).</summary>
    public volatile bool LegacyPhone;

    public bool Paired => _token != null;
    public bool SignalOk => Paired && _lastInputMs >= 0 && _clock.ElapsedMilliseconds - _lastInputMs < SignalTimeout.TotalMilliseconds;

    public PhoneServer(VirtualPad pad, GameWatcher games)
    {
        _pad = pad;
        _games = games;
    }

    /// <summary>True once both UDP ports are open.</summary>
    public bool Listening => _control != null;

    /// <summary>
    /// Opens the two UDP ports and starts answering the phone. If another program still holds the
    /// ports (for example the old helper that is closing after an update), keeps trying for up to
    /// <paramref name="waitMs"/> milliseconds. Safe to call again after a failure.
    /// </summary>
    public bool Start(int waitMs = 0)
    {
        if (Listening) return true;
        var deadline = Environment.TickCount64 + waitMs;
        while (true)
        {
            UdpClient? discovery = null, control = null;
            try
            {
                discovery = new UdpClient(new IPEndPoint(IPAddress.Any, Protocol.DiscoveryPort)) { EnableBroadcast = true };
                control = new UdpClient(new IPEndPoint(IPAddress.Any, Protocol.ControlPort));
                // Windows reports "connection reset" on UDP sockets after an unreachable reply; ignore that.
                const int SIO_UDP_CONNRESET = -1744830452;
                control.Client.IOControl(SIO_UDP_CONNRESET, new byte[] { 0 }, null);
                discovery.Client.IOControl(SIO_UDP_CONNRESET, new byte[] { 0 }, null);
                _discovery = discovery;
                _control = control;
                StartupProblem = null;
                break;
            }
            catch (SocketException e)
            {
                discovery?.Dispose();
                control?.Dispose();
                if (Environment.TickCount64 < deadline)
                {
                    Thread.Sleep(250);
                    continue;
                }
                StartupProblem = e.SocketErrorCode == SocketError.AddressAlreadyInUse
                    ? "Another copy of PhoneWheel Helper is already open, so this one can't talk to your phone. " +
                      "Press \"Close the other copy\" below, or close the other window yourself."
                    : $"Couldn't listen on UDP ports {Protocol.DiscoveryPort}/{Protocol.ControlPort} ({e.SocketErrorCode}).";
                return false;
            }
        }

        _ = Task.Run(DiscoveryLoop);
        var t = new Thread(ControlLoop) { IsBackground = true, Priority = ThreadPriority.AboveNormal, Name = "PhoneWheel control" };
        t.Start();
        _watchdog = new System.Threading.Timer(_ => Watchdog(), null, 100, 50);
        return true;
    }

    private async Task DiscoveryLoop()
    {
        var name = Environment.MachineName.Replace("|", " ");
        var reply = Protocol.Text($"{Protocol.Here}{name}|{Protocol.ControlPort}|{Protocol.ProtocolVersion}");
        while (!_stop.IsCancellationRequested)
        {
            try
            {
                var r = await _discovery!.ReceiveAsync(_stop.Token);
                if (Encoding.UTF8.GetString(r.Buffer) == Protocol.Discover)
                    await _discovery.SendAsync(reply, reply.Length, r.RemoteEndPoint);
            }
            catch (OperationCanceledException) { break; }
            catch (ObjectDisposedException) { break; }
            catch (SocketException) { /* keep listening */ }
        }
    }

    private void ControlLoop()
    {
        var any = new IPEndPoint(IPAddress.Any, 0);
        while (!_stop.IsCancellationRequested)
        {
            byte[] data;
            try
            {
                data = _control!.Receive(ref any);
            }
            catch (ObjectDisposedException) { break; }
            catch (SocketException) { continue; }

            try { Handle(data, any); }
            catch (Exception) { /* a bad message never stops the helper */ }
        }
    }

    private void Handle(byte[] data, IPEndPoint from)
    {
        if (Protocol.TryReadInput2(data, out var token2, out var in2))
        {
            var st = new PadState(in2.Lx, in2.Ly, in2.Rx, in2.Ry, in2.Lt, in2.Rt, in2.Buttons);
            if (!Accept(token2, from, in2.Seq, in2.RoundTripMs, st)) return;
            PhoneLayout = Protocol.LayoutName(in2.Layout);
            LegacyPhone = false;
            _pad.Apply(st);
            SendAck(in2.PhoneTimeMs, from);
            return;
        }

        if (Protocol.TryReadInput(data, out var token, out var input))
        {
            var st = VirtualPad.FromLegacy(input.Steer, input.Throttle, input.Brake, input.Buttons);
            if (!Accept(token, from, input.Seq, input.RoundTripMs, st)) return;
            PhoneLayout = "";
            LegacyPhone = true;
            _pad.Apply(st);
            SendAck(input.PhoneTimeMs, from);
            return;
        }

        if (Protocol.TryReadBye(data, out var byeToken))
        {
            lock (_lock)
            {
                if (_token == null || !from.Address.Equals(_phoneIp) || !CryptographicOperations.FixedTimeEquals(byeToken, _token)) return;
                ForgetPhone();
            }
            _pad.Neutral();
            return;
        }

        var text = Encoding.UTF8.GetString(data);
        if (text.StartsWith(Protocol.Pair, StringComparison.Ordinal))
        {
            var parts = text[Protocol.Pair.Length..].Split('|');
            var code = parts.Length > 0 ? parts[0].Trim() : "";
            var phone = parts.Length > 1 ? parts[1].Trim() : "Phone";
            string reply;
            bool newPhone = false;
            lock (_lock)
            {
                if (CryptographicOperations.FixedTimeEquals(Encoding.ASCII.GetBytes(code.PadRight(6)), Encoding.ASCII.GetBytes(PairingCode)))
                {
                    _token = RandomNumberGenerator.GetBytes(8);
                    _phoneIp = from.Address;
                    _haveSeq = false;
                    _lastInputMs = -1;
                    PhoneName = phone.Length > 40 ? phone[..40] : phone;
                    _wrongCodesLeft = MaxWrongCodes;
                    PairingCode = NewCode(); // a code works once
                    // Only phones that said they speak v2 get the version back; old phones would
                    // misread "token|2" as a bad token.
                    int phoneVersion = parts.Length > 2 && int.TryParse(parts[2].Trim(), out var v) ? v : 1;
                    reply = Protocol.PairOk + Convert.ToHexString(_token) +
                            (phoneVersion >= 2 ? "|" + Protocol.ProtocolVersion : "");
                    newPhone = true;
                }
                else if (--_wrongCodesLeft <= 0)
                {
                    PairingCode = NewCode();
                    _wrongCodesLeft = MaxWrongCodes;
                    reply = Protocol.PairLocked;
                }
                else
                {
                    reply = Protocol.PairBad + _wrongCodesLeft;
                }
            }
            if (newPhone) _pad.Neutral();
            var bytes = Protocol.Text(reply);
            try { _control!.Send(bytes, bytes.Length, from); } catch (SocketException) { }
        }
    }

    /// <summary>Checks the message is from the paired phone and newer than the last one, then stores it.</summary>
    private bool Accept(ReadOnlySpan<byte> token, IPEndPoint from, uint seq, ushort rtt, PadState st)
    {
        lock (_lock)
        {
            if (_token == null || !from.Address.Equals(_phoneIp) || !CryptographicOperations.FixedTimeEquals(token, _token))
                return false;
            // Drop late, out-of-order messages (the sequence number wraps around safely).
            if (_haveSeq && (int)(seq - _lastSeq) <= 0) return false;
            _lastSeq = seq;
            _haveSeq = true;
            _lastInputMs = _clock.ElapsedMilliseconds;
            _neutralSent = false;
            State = st;
            RoundTripMs = rtt == 0 ? RoundTripMs : rtt;
            CountPacket();
            return true;
        }
    }

    private void SendAck(uint phoneTimeMs, IPEndPoint from)
    {
        // Old phones read only the first 8 bytes, so the extra game info is harmless to them.
        var ack = Protocol.Ack(phoneTimeMs, _games.Kind, _pad.RumbleBig, _pad.RumbleSmall, _games.Name);
        try { _control!.Send(ack, ack.Length, from); } catch (SocketException) { }
    }

    private void CountPacket()
    {
        var now = _clock.ElapsedMilliseconds;
        if (now - _secondStartMs >= 1000)
        {
            PacketsPerSecond = _packetsThisSecond;
            _packetsThisSecond = 0;
            _secondStartMs = now;
        }
        _packetsThisSecond++;
    }

    private void Watchdog()
    {
        bool release = false;
        lock (_lock)
        {
            var now = _clock.ElapsedMilliseconds;
            if (now - _secondStartMs > 1500) PacketsPerSecond = 0;
            if (!_neutralSent && _lastInputMs >= 0 && now - _lastInputMs > SignalTimeout.TotalMilliseconds)
            {
                // The phone went quiet (Wi-Fi drop, app closed): let go so the car doesn't keep driving.
                _neutralSent = true;
                release = true;
                State = PadState.Neutral;
            }
        }
        if (release) _pad.Neutral();
    }

    private void ForgetPhone()
    {
        _token = null;
        _phoneIp = null;
        PhoneName = null;
        _haveSeq = false;
        _lastInputMs = -1;
        _neutralSent = true;
        RoundTripMs = -1;
        PhoneLayout = "";
        LegacyPhone = false;
        State = PadState.Neutral;
    }

    /// <summary>Drops the current phone; it has to pair again with the new code.</summary>
    public void DisconnectPhone()
    {
        lock (_lock)
        {
            ForgetPhone();
            PairingCode = NewCode();
            _wrongCodesLeft = MaxWrongCodes;
        }
        _pad.Neutral();
    }

    public void RefreshCode()
    {
        lock (_lock)
        {
            PairingCode = NewCode();
            _wrongCodesLeft = MaxWrongCodes;
        }
    }

    private static string NewCode() => RandomNumberGenerator.GetInt32(0, 1_000_000).ToString("D6");

    public void Dispose()
    {
        _stop.Cancel();
        _watchdog?.Dispose();
        _discovery?.Dispose();
        _control?.Dispose();
        _pad.Neutral();
    }
}
