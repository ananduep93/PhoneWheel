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
    public short Steer;
    public byte Throttle, Brake;
    public ushort Buttons;

    public bool Paired => _token != null;
    public bool SignalOk => Paired && _lastInputMs >= 0 && _clock.ElapsedMilliseconds - _lastInputMs < SignalTimeout.TotalMilliseconds;

    public PhoneServer(VirtualPad pad) => _pad = pad;

    public void Start()
    {
        try
        {
            _discovery = new UdpClient(new IPEndPoint(IPAddress.Any, Protocol.DiscoveryPort)) { EnableBroadcast = true };
            _control = new UdpClient(new IPEndPoint(IPAddress.Any, Protocol.ControlPort));
            // Windows reports "connection reset" on UDP sockets after an unreachable reply; ignore that.
            const int SIO_UDP_CONNRESET = -1744830452;
            _control.Client.IOControl(SIO_UDP_CONNRESET, new byte[] { 0 }, null);
            _discovery.Client.IOControl(SIO_UDP_CONNRESET, new byte[] { 0 }, null);
        }
        catch (SocketException e)
        {
            StartupProblem = $"Couldn't listen on UDP ports {Protocol.DiscoveryPort}/{Protocol.ControlPort} ({e.SocketErrorCode}). " +
                             "Is another copy of PhoneWheel Helper already open?";
            return;
        }

        _ = Task.Run(DiscoveryLoop);
        var t = new Thread(ControlLoop) { IsBackground = true, Priority = ThreadPriority.AboveNormal, Name = "PhoneWheel control" };
        t.Start();
        _watchdog = new System.Threading.Timer(_ => Watchdog(), null, 100, 50);
    }

    private async Task DiscoveryLoop()
    {
        var name = Environment.MachineName.Replace("|", " ");
        var reply = Protocol.Text($"{Protocol.Here}{name}|{Protocol.ControlPort}");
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
        if (Protocol.TryReadInput(data, out var token, out var input))
        {
            lock (_lock)
            {
                if (_token == null || !from.Address.Equals(_phoneIp) || !CryptographicOperations.FixedTimeEquals(token, _token))
                    return;
                // Drop late, out-of-order messages (the sequence number wraps around safely).
                if (_haveSeq && (int)(input.Seq - _lastSeq) <= 0) return;
                _lastSeq = input.Seq;
                _haveSeq = true;
                _lastInputMs = _clock.ElapsedMilliseconds;
                _neutralSent = false;
                Steer = input.Steer; Throttle = input.Throttle; Brake = input.Brake; Buttons = input.Buttons;
                RoundTripMs = input.RoundTripMs == 0 ? RoundTripMs : input.RoundTripMs;
                CountPacket();
            }
            _pad.Apply(input.Steer, input.Throttle, input.Brake, input.Buttons);
            var ack = Protocol.Ack(input.PhoneTimeMs);
            try { _control!.Send(ack, ack.Length, from); } catch (SocketException) { }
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
                    reply = Protocol.PairOk + Convert.ToHexString(_token);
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
                Steer = 0; Throttle = 0; Brake = 0; Buttons = 0;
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
        Steer = 0; Throttle = 0; Brake = 0; Buttons = 0;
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
