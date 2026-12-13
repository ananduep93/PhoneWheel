using System.Buffers.Binary;
using System.Text;

namespace PhoneWheelHelper;

/// <summary>
/// The messages the phone and this helper exchange over UDP.
/// Must match android/app/src/main/java/com/anandu/phonewheel/Protocol.kt exactly.
/// </summary>
public static class Protocol
{
    public const int DiscoveryPort = 47810;
    public const int ControlPort = 47811;

    public const string Discover = "PW1?DISCOVER";
    public const string Here = "PW1!HERE|";
    public const string Pair = "PW1?PAIR|";
    public const string PairOk = "PW1!OK|";
    public const string PairBad = "PW1!BAD|";
    public const string PairLocked = "PW1!LOCKED";

    public const byte Version = 1;
    public const byte TypeInput = 0x10;
    public const byte TypeAck = 0x11;
    public const byte TypeBye = 0x12;
    public const byte TypeInput2 = 0x13;
    public const int InputSize = 28;
    public const int Input2Size = 36;

    /// <summary>
    /// The protocol this helper speaks. Phones from v1.2 add "|2" to PAIR and get "OK|token|2" back;
    /// older phones send no number, get the old reply and keep sending v1 input, which still works.
    /// </summary>
    public const int ProtocolVersion = 2;

    /// <summary>What kind of app is in front on the laptop, sent to the phone in every ack.</summary>
    public static class GameKind
    {
        public const byte None = 0, Racing = 1, Other = 2;
    }

    /// <summary>The layout the phone shows (sent in v2 input).</summary>
    public static string LayoutName(byte id) => id switch
    {
        1 => "Controller",
        2 => "Tilt",
        3 => "Wheel",
        4 => "Arrows",
        5 => "Slide",
        _ => "",
    };

    /// <summary>Bit positions in the buttons field.</summary>
    public static class Btn
    {
        public const int A = 0, B = 1, X = 2, Y = 3, LB = 4, RB = 5, Back = 6, Start = 7,
            LS = 8, RS = 9, Up = 10, Down = 11, Left = 12, Right = 13, Guide = 14;
    }

    public static bool IsBinary(ReadOnlySpan<byte> d) =>
        d.Length >= 4 && d[0] == (byte)'P' && d[1] == (byte)'W' && d[2] == Version;

    public readonly record struct Input(
        uint Seq, uint PhoneTimeMs, short Steer, byte Throttle, byte Brake, ushort Buttons, ushort RoundTripMs);

    public static bool TryReadInput(ReadOnlySpan<byte> d, out ReadOnlySpan<byte> token, out Input input)
    {
        token = default;
        input = default;
        if (d.Length < InputSize || !IsBinary(d) || d[3] != TypeInput) return false;
        token = d.Slice(4, 8);
        input = new Input(
            BinaryPrimitives.ReadUInt32LittleEndian(d.Slice(12)),
            BinaryPrimitives.ReadUInt32LittleEndian(d.Slice(16)),
            BinaryPrimitives.ReadInt16LittleEndian(d.Slice(20)),
            d[22],
            d[23],
            BinaryPrimitives.ReadUInt16LittleEndian(d.Slice(24)),
            BinaryPrimitives.ReadUInt16LittleEndian(d.Slice(26)));
        return true;
    }

    /// <summary>Input from a v1.2+ phone: both sticks, both triggers, all buttons.</summary>
    public readonly record struct Input2(
        uint Seq, uint PhoneTimeMs, short Lx, short Ly, short Rx, short Ry, byte Lt, byte Rt,
        ushort Buttons, ushort RoundTripMs, byte Layout);

    public static bool TryReadInput2(ReadOnlySpan<byte> d, out ReadOnlySpan<byte> token, out Input2 input)
    {
        token = default;
        input = default;
        if (d.Length < Input2Size || !IsBinary(d) || d[3] != TypeInput2) return false;
        token = d.Slice(4, 8);
        input = new Input2(
            BinaryPrimitives.ReadUInt32LittleEndian(d.Slice(12)),
            BinaryPrimitives.ReadUInt32LittleEndian(d.Slice(16)),
            BinaryPrimitives.ReadInt16LittleEndian(d.Slice(20)),
            BinaryPrimitives.ReadInt16LittleEndian(d.Slice(22)),
            BinaryPrimitives.ReadInt16LittleEndian(d.Slice(24)),
            BinaryPrimitives.ReadInt16LittleEndian(d.Slice(26)),
            d[28],
            d[29],
            BinaryPrimitives.ReadUInt16LittleEndian(d.Slice(30)),
            BinaryPrimitives.ReadUInt16LittleEndian(d.Slice(32)),
            d[34]);
        return true;
    }

    public static bool TryReadBye(ReadOnlySpan<byte> d, out ReadOnlySpan<byte> token)
    {
        token = default;
        if (d.Length < 12 || !IsBinary(d) || d[3] != TypeBye) return false;
        token = d.Slice(4, 8);
        return true;
    }

    /// <summary>
    /// The reply to each input. The first 8 bytes are all an old phone reads; newer phones also read
    /// the game in front, the game's rumble and the game's name (at most 40 bytes, so it fits in 64).
    /// </summary>
    public static byte[] Ack(uint phoneTimeMs, byte gameKind, byte rumbleBig, byte rumbleSmall, string gameName)
    {
        var name = Encoding.UTF8.GetBytes(gameName ?? "");
        if (name.Length > 40)
        {
            // Cut at a character boundary.
            int n = 40;
            while (n > 0 && (name[n] & 0xC0) == 0x80) n--;
            name = name.AsSpan(0, n).ToArray();
        }
        var b = new byte[12 + name.Length];
        b[0] = (byte)'P'; b[1] = (byte)'W'; b[2] = Version; b[3] = TypeAck;
        BinaryPrimitives.WriteUInt32LittleEndian(b.AsSpan(4), phoneTimeMs);
        b[8] = gameKind;
        b[9] = rumbleBig;
        b[10] = rumbleSmall;
        b[11] = (byte)name.Length;
        name.CopyTo(b.AsSpan(12));
        return b;
    }

    public static byte[] Text(string s) => Encoding.UTF8.GetBytes(s);
}
