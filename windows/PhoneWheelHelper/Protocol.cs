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
    public const int InputSize = 28;

    /// <summary>Bit positions in the buttons field.</summary>
    public static class Btn
    {
        public const int A = 0, B = 1, X = 2, Y = 3, LB = 4, RB = 5, Back = 6, Start = 7,
            LS = 8, RS = 9, Up = 10, Down = 11, Left = 12, Right = 13;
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

    public static bool TryReadBye(ReadOnlySpan<byte> d, out ReadOnlySpan<byte> token)
    {
        token = default;
        if (d.Length < 12 || !IsBinary(d) || d[3] != TypeBye) return false;
        token = d.Slice(4, 8);
        return true;
    }

    public static byte[] Ack(uint phoneTimeMs)
    {
        var b = new byte[8];
        b[0] = (byte)'P'; b[1] = (byte)'W'; b[2] = Version; b[3] = TypeAck;
        BinaryPrimitives.WriteUInt32LittleEndian(b.AsSpan(4), phoneTimeMs);
        return b;
    }

    public static byte[] Text(string s) => Encoding.UTF8.GetBytes(s);
}
