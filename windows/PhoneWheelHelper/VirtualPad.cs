using Nefarius.ViGEm.Client;
using Nefarius.ViGEm.Client.Targets;
using Nefarius.ViGEm.Client.Targets.Xbox360;

namespace PhoneWheelHelper;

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

    public VirtualPad()
    {
        try
        {
            _client = new ViGEmClient();
            _pad = _client.CreateXbox360Controller();
            _pad.AutoSubmitReport = false;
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
    };

    public void Apply(short steer, byte throttle, byte brake, ushort buttons)
    {
        lock (_lock)
        {
            var pad = _pad;
            if (pad == null) return;
            // Steering on the left stick, gas on the right trigger, brake on the left trigger:
            // Forza Horizon 4's default controller layout.
            pad.SetAxisValue(Xbox360Axis.LeftThumbX, steer == short.MinValue ? (short)-32767 : steer);
            pad.SetAxisValue(Xbox360Axis.LeftThumbY, 0);
            pad.SetSliderValue(Xbox360Slider.RightTrigger, throttle);
            pad.SetSliderValue(Xbox360Slider.LeftTrigger, brake);
            foreach (var (bit, button) in Map)
                pad.SetButtonState(button, (buttons & (1 << bit)) != 0);
            pad.SubmitReport();
        }
    }

    /// <summary>Hands off the wheel and pedals: everything centred and released.</summary>
    public void Neutral() => Apply(0, 0, 0, 0);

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
