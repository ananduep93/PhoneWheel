using Nefarius.ViGEm.Client;
using Nefarius.ViGEm.Client.Targets;
using Nefarius.ViGEm.Client.Targets.Xbox360;

namespace PhoneWheelHelper;

/// <summary>Everything a controller can send at one moment.</summary>
public readonly record struct PadState(short Lx, short Ly, short Rx, short Ry, byte Lt, byte Rt, ushort Buttons)
{
    public static readonly PadState Neutral = default;
}

/// <summary>
/// A virtual Xbox 360 controller made by the ViGEmBus driver. Windows and Forza Horizon 4
/// see it as a real controller plugged in by USB.
/// </summary>
public sealed class VirtualPad : IDisposable
{
    private readonly object _lock = new();
    private ViGEmClient? _client;
    private IXbox360Controller? _pad;

    /// <summary>Null when ready, otherwise a plain explanation of what is missing.</summary>
    public string? Problem { get; private set; }
    public bool Ready => _pad != null;

    // The game's rumble, as the game last asked for it (0..255). Sent back to the phone in each ack.
    private volatile int _rumbleBig, _rumbleSmall;
    public byte RumbleBig => (byte)_rumbleBig;
    public byte RumbleSmall => (byte)_rumbleSmall;

    public VirtualPad()
    {
        try
        {
            _client = new ViGEmClient();
            _pad = _client.CreateXbox360Controller();
            _pad.AutoSubmitReport = false;
            _pad.FeedbackReceived += (_, e) =>
            {
                _rumbleBig = e.LargeMotor;
                _rumbleSmall = e.SmallMotor;
            };
            _pad.Connect();
            Neutral();
        }
        catch (Exception e)
        {
            _pad = null;
            _client?.Dispose();
            _client = null;
            Problem = e.GetType().Name.Contains("NotFound", StringComparison.OrdinalIgnoreCase)
                ? "The ViGEmBus driver isn't installed. Install it (see the README), then reopen this app."
                : "Couldn't create the virtual controller: " + e.Message;
        }
    }

    private static readonly (int bit, Xbox360Button button)[] Map =
    {
        (Protocol.Btn.A, Xbox360Button.A),
        (Protocol.Btn.B, Xbox360Button.B),
        (Protocol.Btn.X, Xbox360Button.X),
        (Protocol.Btn.Y, Xbox360Button.Y),
        (Protocol.Btn.LB, Xbox360Button.LeftShoulder),
        (Protocol.Btn.RB, Xbox360Button.RightShoulder),
        (Protocol.Btn.Back, Xbox360Button.Back),
        (Protocol.Btn.Start, Xbox360Button.Start),
        (Protocol.Btn.LS, Xbox360Button.LeftThumb),
        (Protocol.Btn.RS, Xbox360Button.RightThumb),
        (Protocol.Btn.Up, Xbox360Button.Up),
        (Protocol.Btn.Down, Xbox360Button.Down),
        (Protocol.Btn.Left, Xbox360Button.Left),
        (Protocol.Btn.Right, Xbox360Button.Right),
        (Protocol.Btn.Guide, Xbox360Button.Guide),
    };

    /// <summary>Sends one full controller state to Windows.</summary>
    public void Apply(PadState st)
    {
        lock (_lock)
        {
            var pad = _pad;
            if (pad == null) return;
            pad.SetAxisValue(Xbox360Axis.LeftThumbX, Clamp(st.Lx));
            pad.SetAxisValue(Xbox360Axis.LeftThumbY, Clamp(st.Ly));
            pad.SetAxisValue(Xbox360Axis.RightThumbX, Clamp(st.Rx));
            pad.SetAxisValue(Xbox360Axis.RightThumbY, Clamp(st.Ry));
            pad.SetSliderValue(Xbox360Slider.LeftTrigger, st.Lt);
            pad.SetSliderValue(Xbox360Slider.RightTrigger, st.Rt);
            foreach (var (bit, button) in Map)
                pad.SetButtonState(button, (st.Buttons & (1 << bit)) != 0);
            pad.SubmitReport();
        }
    }

    private static short Clamp(short v) => v == short.MinValue ? (short)-32767 : v;

    /// <summary>
    /// Input from an old phone (v1.1 and earlier): steering on the left stick, gas on the right
    /// trigger, brake on the left trigger, which is Forza Horizon's default controller layout.
    /// </summary>
    public static PadState FromLegacy(short steer, byte throttle, byte brake, ushort buttons) =>
        new(steer, 0, 0, 0, brake, throttle, buttons);

    /// <summary>Hands off everything: sticks centred, triggers and buttons released.</summary>
    public void Neutral()
    {
        Apply(PadState.Neutral);
    }

    public void Dispose()
    {
        lock (_lock)
        {
            try { _pad?.Disconnect(); } catch { /* already gone */ }
            _pad = null;
            _client?.Dispose();
            _client = null;
        }
    }
}
